import http from 'http';
import { WebSocketServer, WebSocket } from 'ws';
import { v4 as uuidv4 } from 'uuid';
import bcrypt from 'bcryptjs';
import db from './db';

interface ActiveClient {
  ws: WebSocket;
  userId: string;
  username: string;
  status: 'ONLINE' | 'IN_WORLD' | 'ON_SERVER';
  allowJoiningInWorld: boolean;
  worldPrivacy: 'FRIENDS' | 'INVITE_ONLY';
  worldName?: string;
  modInfo?: string;
}

const server = http.createServer((req, res) => { res.writeHead(200); res.end("Joinster Online"); });
const wss = new WebSocketServer({ server });
const onlineUsers = new Map<string, ActiveClient>();

function send(ws: WebSocket, type: string, payload: any) {
  if (ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify({ type, payload }));
  }
}

function sendFriendsList(userId: string) {
  const client = onlineUsers.get(userId);
  if (!client) return;

  const accepted = db.prepare(`
    SELECT u.id as userId, u.username, f.notify_online as notifyOnline
    FROM friendships f JOIN users u ON f.friend_id = u.id
    WHERE f.user_id = ? AND f.status = 'ACCEPTED'
  `).all(userId) as any[];

  const incoming = db.prepare(`
    SELECT u.id as userId, u.username
    FROM friendships f JOIN users u ON f.friend_id = u.id
    WHERE f.friend_id = ? AND f.status = 'PENDING'
  `).all(userId) as any[];

  const list = [
    ...incoming.map(r => ({
      userId: r.userId,
      username: r.username,
      relationStatus: 'PENDING_INCOMING',
      presenceStatus: onlineUsers.has(r.userId) ? 'ONLINE' : 'OFFLINE',
      allowJoiningInWorld: false,
      worldName: null,
      notifyOnline: false
    })),
    ...accepted.map(f => {
      const active = onlineUsers.get(f.userId);
      return {
        userId: f.userId,
        username: f.username,
        relationStatus: 'ACCEPTED',
        presenceStatus: active ? active.status : 'OFFLINE',
        allowJoiningInWorld: active?.allowJoiningInWorld ?? false,
        worldName: active?.worldName ?? null,
        modInfo: active?.modInfo ?? null,
        notifyOnline: Boolean(f.notifyOnline)
      };
    })
  ];

  send(client.ws, 'FRIENDS_LIST', { friends: list });
}

function broadcastPresence(userId: string) {
  const friends = db.prepare(`SELECT friend_id FROM friendships WHERE user_id = ? AND status = 'ACCEPTED'`)
    .all(userId) as { friend_id: string }[];
  for (const f of friends) sendFriendsList(f.friend_id);
}

wss.on('connection', (ws) => {
  let currentUserId: string | null = null;

  ws.on('message', (rawData) => {
    let msg: { type: string; payload: any };
    try { msg = JSON.parse(rawData.toString()); } catch { return; }
    const { type, payload } = msg;

    if (type === 'AUTH_LOGIN') {
      const { username, password, register } = payload;
      if (!username || !password) return send(ws, 'AUTH_ERROR', { message: 'Enter username & password.' });
      let user = db.prepare('SELECT * FROM users WHERE username = ?').get(username) as any;

      if (register) {
        if (user) return send(ws, 'AUTH_ERROR', { message: 'Username already taken.' });
        const id = uuidv4();
        const hash = bcrypt.hashSync(password, 10);
        db.prepare('INSERT INTO users (id, username, password_hash, created_at) VALUES (?, ?, ?, ?)')
          .run(id, username, hash, Date.now());
        user = { id, username };
      } else {
        if (!user || !bcrypt.compareSync(password, user.password_hash)) {
          return send(ws, 'AUTH_ERROR', { message: 'Invalid username or password.' });
        }
      }

      currentUserId = user.id;
      onlineUsers.set(user.id, {
        ws, userId: user.id, username: user.username,
        status: 'ONLINE', allowJoiningInWorld: false, worldPrivacy: 'FRIENDS'
      });

      const watchers = db.prepare(`SELECT user_id FROM friendships WHERE friend_id = ? AND status = 'ACCEPTED' AND notify_online = 1`)
        .all(user.id) as { user_id: string }[];
      for (const w of watchers) {
        const wc = onlineUsers.get(w.user_id);
        if (wc) send(wc.ws, 'TOAST_INFO', { message: `${user.username} is now online!` });
      }

      send(ws, 'AUTH_SUCCESS', { userId: user.id, username: user.username });
      sendFriendsList(user.id);
      broadcastPresence(user.id);
      return;
    }

    if (!currentUserId) return send(ws, 'TOAST_ERROR', { message: 'Please log in first!' });
    const me = onlineUsers.get(currentUserId)!;

    if (type === 'GET_FRIENDS') return sendFriendsList(currentUserId);

    if (type === 'FRIEND_ACTION') {
      const { action, targetUsername, targetUserId } = payload;
      const target = targetUserId
        ? db.prepare('SELECT id, username FROM users WHERE id = ?').get(targetUserId) as any
        : db.prepare('SELECT id, username FROM users WHERE username = ?').get(targetUsername) as any;

      if (!target || target.id === currentUserId) return send(ws, 'TOAST_ERROR', { message: 'Player not found.' });
      const now = Date.now();

      if (action === 'REQUEST') {
        const blocked = db.prepare(`SELECT 1 FROM friendships WHERE user_id = ? AND friend_id = ? AND status = 'BLOCKED'`).get(target.id, currentUserId);
        if (blocked) return;
        db.prepare(`INSERT OR REPLACE INTO friendships (user_id, friend_id, status, updated_at) VALUES (?, ?, 'PENDING', ?)`).run(currentUserId, target.id, now);
        send(ws, 'TOAST_INFO', { message: `Sent friend request to ${target.username}` });
        const tc = onlineUsers.get(target.id);
        if (tc) {
          send(tc.ws, 'FRIEND_REQUEST_RECEIVED', { fromId: currentUserId, fromName: me.username });
          sendFriendsList(target.id);
        }
      } else if (action === 'ACCEPT') {
        db.prepare(`INSERT OR REPLACE INTO friendships (user_id, friend_id, status, updated_at) VALUES (?, ?, 'ACCEPTED', ?)`).run(currentUserId, target.id, now);
        db.prepare(`INSERT OR REPLACE INTO friendships (user_id, friend_id, status, updated_at) VALUES (?, ?, 'ACCEPTED', ?)`).run(target.id, currentUserId, now);
        send(ws, 'TOAST_INFO', { message: `You are now friends with ${target.username}!` });
        sendFriendsList(currentUserId);
        sendFriendsList(target.id);
      } else if (action === 'UNFRIEND') {
        db.prepare(`DELETE FROM friendships WHERE (user_id = ? AND friend_id = ?) OR (user_id = ? AND friend_id = ?)`).run(currentUserId, target.id, target.id, currentUserId);
        send(ws, 'TOAST_INFO', { message: `Unfriended ${target.username}.` });
        sendFriendsList(currentUserId);
        sendFriendsList(target.id);
      } else if (action === 'BLOCK') {
        db.prepare(`DELETE FROM friendships WHERE (user_id = ? AND friend_id = ?) OR (user_id = ? AND friend_id = ?)`).run(currentUserId, target.id, target.id, currentUserId);
        db.prepare(`INSERT INTO friendships (user_id, friend_id, status, updated_at) VALUES (?, ?, 'BLOCKED', ?)`).run(currentUserId, target.id, now);
        send(ws, 'TOAST_INFO', { message: `Blocked ${target.username}.` });
        sendFriendsList(currentUserId);
        sendFriendsList(target.id);
      } else if (action === 'TOGGLE_NOTIFY') {
        db.prepare(`UPDATE friendships SET notify_online = CASE WHEN notify_online = 1 THEN 0 ELSE 1 END WHERE user_id = ? AND friend_id = ?`).run(currentUserId, target.id);
        sendFriendsList(currentUserId);
      }
    }

    if (type === 'UPDATE_MOD_INFO') {
      me.modInfo = String(payload.modInfo || '').slice(0, 500);
      broadcastPresence(currentUserId);
    }
    if (type === 'SEND_CHAT') {
      const { targetUserId, channel, content } = payload;
      if (!content || content.length > 500) return;
      const ch = channel === 'GLOBAL' ? 'GLOBAL' : 'DM';
      const msgId = uuidv4();
      const timestamp = Date.now();
      if (ch === 'GLOBAL') {
        db.prepare('INSERT INTO messages (id, sender_id, receiver_id, channel, content, created_at) VALUES (?, ?, NULL, ?, ?, ?)').run(msgId, currentUserId, 'GLOBAL', content, timestamp);
        const pkt = { id: msgId, channel: 'GLOBAL', fromId: currentUserId, fromName: me.username, content, timestamp };
        for (const [, c] of onlineUsers) send(c.ws, 'CHAT_MESSAGE', pkt);
        return;
      }
      const isFriend = db.prepare(`SELECT 1 FROM friendships WHERE user_id = ? AND friend_id = ? AND status = 'ACCEPTED'`).get(currentUserId, targetUserId);
      if (!isFriend) return send(ws, 'TOAST_ERROR', { message: 'Select a friend first!' });
      db.prepare('INSERT INTO messages (id, sender_id, receiver_id, channel, content, created_at) VALUES (?, ?, ?, ?, ?, ?)').run(msgId, currentUserId, targetUserId, 'DM', content, timestamp);
      const chatPacket = { id: msgId, channel: 'DM', fromId: currentUserId, fromName: me.username, toId: targetUserId, content, timestamp };
      send(ws, 'CHAT_MESSAGE', chatPacket);
      const recipient = onlineUsers.get(targetUserId);
      if (recipient) send(recipient.ws, 'CHAT_MESSAGE', chatPacket);
    }

    if (type === 'UPDATE_WORLD_STATUS') {
      me.status = payload.status;
      me.allowJoiningInWorld = Boolean(payload.allowJoiningInWorld);
      me.worldPrivacy = payload.worldPrivacy || 'FRIENDS';
      me.worldName = payload.worldName;
      broadcastPresence(currentUserId);
    }

    if (type === 'INVITE_FRIEND') {
      const tc = onlineUsers.get(payload.targetUserId);
      if (tc) {
        send(tc.ws, 'TOAST_INFO', { message: `${me.username} invited you to join their world!` });
        send(ws, 'TOAST_INFO', { message: 'Invite sent!' });
      }
    }

    if (type === 'GET_STATS') {
      const stats = db.prepare('SELECT id, username, playtime_minutes, worlds_hosted, created_at FROM users WHERE id = ?').get(payload.targetUserId);
      send(ws, 'USER_STATS', stats);
    }

    if (type === 'REPORT_USER') {
      db.prepare('INSERT INTO reports (id, reporter_id, reported_id, reason, evidence, created_at) VALUES (?, ?, ?, ?, ?, ?)').run(uuidv4(), currentUserId, payload.targetUserId, payload.reason, payload.evidence || '', Date.now());
      send(ws, 'TOAST_INFO', { message: 'Report submitted for review.' });
    }

    if (type === 'UPLOAD_SKIN') {
      const { skinData, skinModel } = payload;
      if (!skinData || skinData.length > 35000) return send(ws, 'TOAST_ERROR', { message: 'Skin PNG too large (max 24KB).' });
      const model = skinModel === 'slim' ? 'slim' : 'default';
      db.prepare('UPDATE users SET skin_data = ?, skin_model = ? WHERE id = ?').run(skinData, model, currentUserId);
      send(ws, 'TOAST_INFO', { message: 'Skin updated & synced!' });
      for (const [, c] of onlineUsers) send(c.ws, 'SKIN_DATA', { username: me.username, skinData, skinModel: model });
    }

    if (type === 'GET_SKIN') {
      const row = db.prepare('SELECT username, skin_data, skin_model FROM users WHERE LOWER(username) = LOWER(?)').get(payload.username) as any;
      if (row && row.skin_data) send(ws, 'SKIN_DATA', { username: row.username, skinData: row.skin_data, skinModel: row.skin_model || 'default' });
    }

    if (type === 'SEND_FILE_SHARE') {
      const { targetUserId, kind, fileName, fileBase64 } = payload;
      if (!fileBase64 || fileBase64.length > 15000000) return send(ws, 'TOAST_ERROR', { message: 'File too large (max 10MB).' });
      const tc = onlineUsers.get(targetUserId);
      if (!tc) return send(ws, 'TOAST_ERROR', { message: 'Friend is offline.' });
      send(tc.ws, 'RECEIVE_FILE_SHARE', { fromId: currentUserId, fromName: me.username, kind, fileName, fileBase64 });
      send(ws, 'TOAST_INFO', { message: `Sent ${fileName} to ${tc.username}!` });
    }

    if (type === 'VOICE_SIGNAL') {
      const tc = onlineUsers.get(payload.targetUserId);
      if (!tc) return send(ws, 'TOAST_ERROR', { message: 'Friend is offline.' });
      send(tc.ws, 'VOICE_SIGNAL', { fromId: currentUserId, fromName: me.username, signal: payload.signal });
    }
    if (type === 'VOICE_AUDIO') {
      const tc = onlineUsers.get(payload.targetUserId);
      if (tc) send(tc.ws, 'VOICE_AUDIO', { fromId: currentUserId, audioBase64: payload.audioBase64 });
    }

    if (type === 'TUNNEL_DATA') {
      const peer = onlineUsers.get(payload.targetUserId);
      if (peer) send(peer.ws, 'TUNNEL_DATA', { fromUserId: currentUserId, connectionId: payload.connectionId, dataBase64: payload.dataBase64 });
    }
  });

  ws.on('close', () => {
    if (currentUserId) {
      onlineUsers.delete(currentUserId);
      broadcastPresence(currentUserId);
    }
  });
});

const PORT = Number(process.env.PORT) || 8080;
server.listen(PORT, '0.0.0.0', () => console.log(`Joinster Backend running on port ${PORT}`));
