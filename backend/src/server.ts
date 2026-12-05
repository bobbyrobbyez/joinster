import http from 'http';
import { WebSocketServer, WebSocket } from 'ws';
import { v4 as uuidv4 } from 'uuid';
import bcrypt from 'bcryptjs';
import db from './db';

interface ActiveClient {
  ws: WebSocket;
  userId: string;
  username: string;
  status: 'ONLINE' | 'IN_WORLD' | 'ON_SERVER' | 'AFK' | 'DND';
  connectedAt: number;
  allowJoiningInWorld: boolean;
  worldPrivacy: 'FRIENDS' | 'PUBLIC';
  worldName?: string;
  richInfo?: string;
  modInfo?: string;
}
interface PartyRoom { id: string; name: string; leaderId: string; leaderName: string; members: Set<string>; ready: Set<string>; }

const server = http.createServer((_, res) => { res.writeHead(200); res.end('Joinster Online'); });
const wss = new WebSocketServer({ server });
const onlineUsers = new Map<string, ActiveClient>();
const parties = new Map<string, PartyRoom>();
const userParty = new Map<string, string>();

function send(ws: WebSocket, type: string, payload: any) {
  if (ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type, payload }));
}

function sendPublicWorlds(ws?: WebSocket) {
  const worlds = Array.from(onlineUsers.values())
    .filter(c => c.allowJoiningInWorld && c.worldPrivacy === 'PUBLIC')
    .map(c => ({ userId: c.userId, username: c.username, worldName: c.worldName || 'Public World', richInfo: c.richInfo || '', modInfo: c.modInfo || '' }));
  if (ws) send(ws, 'PUBLIC_WORLDS', { worlds });
  else for (const [, c] of onlineUsers) send(c.ws, 'PUBLIC_WORLDS', { worlds });
}

function sendFriendsList(userId: string) {
  const client = onlineUsers.get(userId);
  if (!client) return;
  const accepted = db.prepare(`SELECT u.id as userId, u.username, f.notify_online as notifyOnline FROM friendships f JOIN users u ON f.friend_id = u.id WHERE f.user_id = ? AND f.status = 'ACCEPTED'`).all(userId) as any[];
  const incoming = db.prepare(`SELECT u.id as userId, u.username FROM friendships f JOIN users u ON f.user_id = u.id WHERE f.friend_id = ? AND f.status = 'PENDING'`).all(userId) as any[];
  const outgoing = db.prepare(`SELECT u.id as userId, u.username FROM friendships f JOIN users u ON f.friend_id = u.id WHERE f.user_id = ? AND f.status = 'PENDING'`).all(userId) as any[];
  const following = db.prepare(`SELECT u.id as userId, u.username FROM follows fl JOIN users u ON fl.creator_id = u.id WHERE fl.follower_id = ?`).all(userId) as any[];
  const acceptedIds = new Set(accepted.map(a => a.userId));
  const list = [
    ...incoming.map(r => ({ userId: r.userId, username: r.username, relationStatus: 'PENDING_INCOMING', presenceStatus: onlineUsers.has(r.userId) ? 'ONLINE' : 'OFFLINE', allowJoiningInWorld: false })),
    ...outgoing.map(r => ({ userId: r.userId, username: r.username, relationStatus: 'PENDING_OUTGOING', presenceStatus: onlineUsers.has(r.userId) ? 'ONLINE' : 'OFFLINE', allowJoiningInWorld: false })),
    ...accepted.map(f => {
      const a = onlineUsers.get(f.userId);
      return { userId: f.userId, username: f.username, relationStatus: 'ACCEPTED', presenceStatus: a ? a.status : 'OFFLINE', allowJoiningInWorld: a?.allowJoiningInWorld ?? false, worldName: a?.worldName ?? null, richInfo: a?.richInfo ?? '', modInfo: a?.modInfo ?? null, notifyOnline: Boolean(f.notifyOnline) };
    }),
    ...following.filter(fl => !acceptedIds.has(fl.userId)).map(fl => {
      const a = onlineUsers.get(fl.userId);
      const canJoin = Boolean(a?.allowJoiningInWorld && a?.worldPrivacy === 'PUBLIC');
      return { userId: fl.userId, username: fl.username, relationStatus: 'FOLLOWING', presenceStatus: a ? a.status : 'OFFLINE', allowJoiningInWorld: canJoin, worldName: canJoin ? (a?.worldName ?? null) : null, richInfo: a?.richInfo ?? '', modInfo: a?.modInfo ?? null };
    })
  ];
  send(client.ws, 'FRIENDS_LIST', { friends: list });
}

function broadcastPresence(userId: string) {
  const peers = db.prepare(`SELECT friend_id as id FROM friendships WHERE user_id = ? AND status = 'ACCEPTED' UNION SELECT follower_id as id FROM follows WHERE creator_id = ?`).all(userId, userId) as { id: string }[];
  for (const p of peers) sendFriendsList(p.id);
}

function syncParty(room: PartyRoom) {
  const members = Array.from(room.members).map(id => onlineUsers.get(id)?.username || id);
  const ready = Array.from(room.ready).map(id => onlineUsers.get(id)?.username || id);
  for (const mid of room.members) { const m = onlineUsers.get(mid); if (m) send(m.ws, 'PARTY_UPDATE', { partyId: room.id, name: room.name, leaderId: room.leaderId, leaderName: room.leaderName, members, ready }); }
}

wss.on('connection', (ws) => {
  let currentUserId: string | null = null;
  ws.on('message', (rawData) => {
    let msg: { type: string; payload: any };
    try { msg = JSON.parse(rawData.toString()); } catch { return; }
    const { type, payload } = msg;
    if (type === 'AUTH_LOGIN') {
      const { username, password, register, autoRestore } = payload;
      if (!username || !password) return send(ws, 'AUTH_ERROR', { message: 'Enter username & password.' });
      let user = db.prepare('SELECT * FROM users WHERE LOWER(username) = LOWER(?)').get(username) as any;
      if (register || (!user && autoRestore)) {
        if (user) return send(ws, 'AUTH_ERROR', { message: 'Username already taken.' });
        const id = uuidv4();
        db.prepare('INSERT INTO users (id, username, password_hash, created_at) VALUES (?, ?, ?, ?)').run(id, username, bcrypt.hashSync(password, 10), Date.now());
        user = { id, username };
      } else if (!user || !bcrypt.compareSync(password, user.password_hash)) return send(ws, 'AUTH_ERROR', { message: 'Invalid username or password.' });
      currentUserId = user.id;
      onlineUsers.set(user.id, { ws, userId: user.id, username: user.username, status: 'ONLINE', connectedAt: Date.now(), allowJoiningInWorld: false, worldPrivacy: 'FRIENDS' });
      send(ws, 'AUTH_SUCCESS', { userId: user.id, username: user.username }); sendFriendsList(user.id); sendPublicWorlds(ws); broadcastPresence(user.id); return;
    }
    if (!currentUserId) return;
    const me = onlineUsers.get(currentUserId)!;
    if (type === 'GET_FRIENDS') { sendFriendsList(currentUserId); sendPublicWorlds(ws); }
    if (type === 'FRIEND_ACTION') {
      const { action, targetUsername, targetUserId } = payload;
      const target = targetUserId ? db.prepare('SELECT id, username FROM users WHERE id = ?').get(targetUserId) as any : db.prepare('SELECT id, username FROM users WHERE LOWER(username) = LOWER(?)').get(targetUsername) as any;
      if (!target || target.id === currentUserId) return send(ws, 'TOAST_ERROR', { message: 'Player not found.' });
      const now = Date.now();
      if (action === 'REQUEST') {
        db.prepare(`INSERT OR REPLACE INTO friendships (user_id, friend_id, status, updated_at) VALUES (?, ?, 'PENDING', ?)`).run(currentUserId, target.id, now);
        send(ws, 'TOAST_INFO', { message: `Sent request to ${target.username}` });
        const tc = onlineUsers.get(target.id); if (tc) { send(tc.ws, 'FRIEND_REQUEST_RECEIVED', { fromId: currentUserId, fromName: me.username }); sendFriendsList(target.id); }
        sendFriendsList(currentUserId);
      } else if (action === 'ACCEPT') {
        db.prepare(`INSERT OR REPLACE INTO friendships (user_id, friend_id, status, updated_at) VALUES (?, ?, 'ACCEPTED', ?)`).run(currentUserId, target.id, now);
        db.prepare(`INSERT OR REPLACE INTO friendships (user_id, friend_id, status, updated_at) VALUES (?, ?, 'ACCEPTED', ?)`).run(target.id, currentUserId, now);
        send(ws, 'TOAST_INFO', { message: `Friends with ${target.username}!` }); sendFriendsList(currentUserId); sendFriendsList(target.id);
      } else if (action === 'DECLINE' || action === 'CANCEL' || action === 'UNFRIEND') {
        db.prepare(`DELETE FROM friendships WHERE (user_id = ? AND friend_id = ?) OR (user_id = ? AND friend_id = ?)`).run(currentUserId, target.id, target.id, currentUserId);
        sendFriendsList(currentUserId); sendFriendsList(target.id);
      } else if (action === 'FOLLOW') { db.prepare(`INSERT OR IGNORE INTO follows (follower_id, creator_id, created_at) VALUES (?, ?, ?)`).run(currentUserId, target.id, now); send(ws, 'TOAST_INFO', { message: `Following ${target.username}!` }); sendFriendsList(currentUserId); }
      else if (action === 'UNFOLLOW') { db.prepare(`DELETE FROM follows WHERE follower_id = ? AND creator_id = ?`).run(currentUserId, target.id); sendFriendsList(currentUserId); }
      else if (action === 'TOGGLE_NOTIFY') { db.prepare(`UPDATE friendships SET notify_online = CASE WHEN notify_online = 1 THEN 0 ELSE 1 END WHERE user_id = ? AND friend_id = ?`).run(currentUserId, target.id); sendFriendsList(currentUserId); }
    }
    if (type === 'PARTY_ACTION') {
      const act = String(payload?.action || '');
      if (act === 'CREATE') {
        const pid = 'party_' + Date.now();
        const room: PartyRoom = { id: pid, name: `${me.username}'s Party`, leaderId: currentUserId, leaderName: me.username, members: new Set([currentUserId]), ready: new Set([currentUserId]) };
        parties.set(pid, room); userParty.set(currentUserId, pid); syncParty(room);
      } else if (act === 'INVITE') {
        const room = parties.get(userParty.get(currentUserId) || ''); const peer = onlineUsers.get(String(payload?.targetUserId || ''));
        if (room && peer) { send(peer.ws, 'PARTY_INVITE', { partyId: room.id, partyName: room.name, fromName: me.username }); send(ws, 'TOAST_INFO', { message: `Invited ${peer.username}!` }); }
      } else if (act === 'JOIN') {
        const room = parties.get(String(payload?.partyId || ''));
        if (room) { room.members.add(currentUserId); userParty.set(currentUserId, room.id); syncParty(room); }
      } else if (act === 'LEAVE') {
        const room = parties.get(userParty.get(currentUserId) || ''); userParty.delete(currentUserId);
        if (room) { room.members.delete(currentUserId); room.ready.delete(currentUserId); if (room.members.size === 0) parties.delete(room.id); else syncParty(room); }
        send(ws, 'PARTY_LEFT', {});
      } else if (act === 'READY_CHECK') {
        const room = parties.get(userParty.get(currentUserId) || '');
        if (room) { room.ready.clear(); room.ready.add(currentUserId); syncParty(room); for (const mid of room.members) { const m = onlineUsers.get(mid); if (m) send(m.ws, 'PARTY_READY_PROMPT', { leaderName: me.username }); } }
      } else if (act === 'READY_ACK') { const room = parties.get(userParty.get(currentUserId) || ''); if (room) { room.ready.add(currentUserId); syncParty(room); } }
      else if (act === 'WARP') { const room = parties.get(userParty.get(currentUserId) || ''); if (room) for (const mid of room.members) if (mid !== currentUserId) { const m = onlineUsers.get(mid); if (m) send(m.ws, 'PARTY_WARP', { hostUserId: currentUserId, hostName: me.username, target: String(payload?.target || 'LAN') }); } }
      else if (act === 'CHAT') { const room = parties.get(userParty.get(currentUserId) || ''); if (room) for (const mid of room.members) { const m = onlineUsers.get(mid); if (m) send(m.ws, 'PARTY_CHAT', { fromName: me.username, content: String(payload?.content || '').slice(0, 300) }); } }
    }
    if (type === 'SEND_CHAT') {
      const { targetUserId, channel, content } = payload; if (!content || content.length > 500) return;
      const pkt = { id: uuidv4(), channel: channel === 'GLOBAL' ? 'GLOBAL' : 'DM', fromId: currentUserId, fromName: me.username, toId: targetUserId, content, timestamp: Date.now() };
      if (pkt.channel === 'GLOBAL') for (const [, c] of onlineUsers) send(c.ws, 'CHAT_MESSAGE', pkt);
      else { send(ws, 'CHAT_MESSAGE', pkt); const r = onlineUsers.get(targetUserId); if (r) send(r.ws, 'CHAT_MESSAGE', pkt); }
    }
    if (type === 'GET_PROFILE') {
      const u = db.prepare('SELECT id, username, bio, banner_data, playtime_minutes, worlds_hosted FROM users WHERE LOWER(username) = LOWER(?)').get(String(payload?.username || me.username)) as any;
      if (u) {
        const followers = (db.prepare('SELECT COUNT(*) as c FROM follows WHERE creator_id = ?').get(u.id) as any).c;
        const following = (db.prepare('SELECT COUNT(*) as c FROM follows WHERE follower_id = ?').get(u.id) as any).c;
        const friendsCount = (db.prepare(`SELECT COUNT(*) as c FROM friendships WHERE user_id = ? AND status = 'ACCEPTED'`).get(u.id) as any).c;
        const isFollowing = Boolean(db.prepare('SELECT 1 FROM follows WHERE follower_id = ? AND creator_id = ?').get(currentUserId, u.id));
        const a = onlineUsers.get(u.id);
        send(ws, 'PROFILE_DATA', { userId: u.id, username: u.username, bio: u.bio || '', bannerData: u.banner_data || '', followers, following, friendsCount, isFollowing, playtime: u.playtime_minutes || 0, worldsHosted: u.worlds_hosted || 0, status: a ? a.status : 'OFFLINE', modInfo: a?.modInfo || '' });
      }
    }
    if (type === 'UPDATE_PROFILE') {
      if (payload?.bio !== undefined) db.prepare('UPDATE users SET bio = ? WHERE id = ?').run(String(payload.bio).slice(0, 140), currentUserId);
      if (payload?.bannerData !== undefined && String(payload.bannerData).length <= 60000) db.prepare('UPDATE users SET banner_data = ? WHERE id = ?').run(String(payload.bannerData), currentUserId);
      if (payload?.status) { me.status = payload.status; broadcastPresence(currentUserId); }
      send(ws, 'TOAST_INFO', { message: 'Profile saved!' });
    }
    if (type === 'UPDATE_MOD_INFO') { me.modInfo = String(payload.modInfo || '').slice(0, 500); broadcastPresence(currentUserId); }
    if (type === 'UPDATE_WORLD_STATUS') { me.status = payload.status || 'ONLINE'; me.allowJoiningInWorld = Boolean(payload.allowJoiningInWorld); me.worldPrivacy = payload.worldPrivacy === 'PUBLIC' ? 'PUBLIC' : 'FRIENDS'; me.worldName = payload.worldName; me.richInfo = String(payload.richInfo || ''); if (me.allowJoiningInWorld) db.prepare('UPDATE users SET worlds_hosted = worlds_hosted + 1 WHERE id = ?').run(currentUserId); broadcastPresence(currentUserId); sendPublicWorlds(); }
    if (type === 'INVITE_FRIEND') { const tc = onlineUsers.get(payload.targetUserId); if (tc) { send(tc.ws, 'TOAST_INFO', { message: `${me.username} invited you to join` }); send(ws, 'TOAST_INFO', { message: 'Invite sent' }); } }
    if (type === 'UPLOAD_SKIN' && payload?.skinData?.length <= 35000) { const m = payload.skinModel === 'slim' ? 'slim' : 'default'; db.prepare('UPDATE users SET skin_data = ?, skin_model = ? WHERE id = ?').run(payload.skinData, m, currentUserId); for (const [, c] of onlineUsers) send(c.ws, 'SKIN_DATA', { username: me.username, skinData: payload.skinData, skinModel: m }); }
    if (type === 'GET_SKIN') { const r = db.prepare('SELECT username, skin_data, skin_model FROM users WHERE LOWER(username) = LOWER(?)').get(payload.username) as any; if (r?.skin_data) send(ws, 'SKIN_DATA', { username: r.username, skinData: r.skin_data, skinModel: r.skin_model || 'default' }); }
    if (type === 'UPLOAD_CAPE' && payload?.capeData?.length <= 35000) { db.prepare('UPDATE users SET cape_data = ? WHERE id = ?').run(payload.capeData, currentUserId); for (const [, c] of onlineUsers) send(c.ws, 'CAPE_DATA', { username: me.username, capeData: payload.capeData }); }
    if (type === 'GET_CAPE') { const r = db.prepare('SELECT username, cape_data FROM users WHERE LOWER(username) = LOWER(?)').get(payload.username) as any; if (r?.cape_data) send(ws, 'CAPE_DATA', { username: r.username, capeData: r.cape_data }); }
    if (type === 'SEND_FILE_SHARE') { const tc = onlineUsers.get(payload.targetUserId); if (tc) { send(tc.ws, 'RECEIVE_FILE_SHARE', { fromId: currentUserId, fromName: me.username, kind: payload.kind, fileName: payload.fileName, fileBase64: payload.fileBase64 }); send(ws, 'TOAST_INFO', { message: `Sent ${payload.fileName}` }); } }
    if (type === 'VOICE_SIGNAL') { const tc = onlineUsers.get(payload.targetUserId); if (tc) send(tc.ws, 'VOICE_SIGNAL', { fromId: currentUserId, fromName: me.username, signal: payload.signal }); }
    if (type === 'VOICE_AUDIO') { const tc = onlineUsers.get(payload.targetUserId); if (tc) send(tc.ws, 'VOICE_AUDIO', { fromId: currentUserId, audioBase64: payload.audioBase64 }); }
    if (type === 'TUNNEL_DATA') { const p = onlineUsers.get(payload.targetUserId); if (p) send(p.ws, 'TUNNEL_DATA', { fromUserId: currentUserId, connectionId: payload.connectionId, dataBase64: payload.dataBase64 }); }
  });
  ws.on('close', () => { if (currentUserId) { const meClose = onlineUsers.get(currentUserId); if (meClose) { const mins = Math.max(1, Math.round((Date.now() - meClose.connectedAt) / 60000)); db.prepare("UPDATE users SET playtime_minutes = playtime_minutes + ? WHERE id = ?").run(mins, currentUserId); } onlineUsers.delete(currentUserId); broadcastPresence(currentUserId); sendPublicWorlds(); } });
});
server.listen(Number(process.env.PORT) || 8080, '0.0.0.0', () => console.log('Joinster Backend Online'));
