package com.joinster.core;

import com.google.gson.JsonObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LanTunnelManager {
    private final SocialClient client;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final Map<String, Socket> activeSockets = new ConcurrentHashMap<>();
    private ServerSocket guestProxyServer;

    public LanTunnelManager(SocialClient client) { this.client = client; }

    public void handleIncomingTunnelData(String fromUserId, String connectionId, String dataBase64, int localLanPort) {
        try {
            byte[] bytes = Base64.getDecoder().decode(dataBase64);
            Socket localSocket = activeSockets.computeIfAbsent(connectionId, id -> {
                try {
                    Socket s = new Socket("127.0.0.1", localLanPort);
                    startPump(s, fromUserId, id);
                    return s;
                } catch (Exception e) { throw new RuntimeException(e); }
            });
            OutputStream out = localSocket.getOutputStream();
            out.write(bytes);
            out.flush();
        } catch (Exception e) { closeConnection(connectionId); }
    }

    public int startGuestLocalProxy(String hostUserId) throws Exception {
        if (guestProxyServer != null && !guestProxyServer.isClosed()) guestProxyServer.close();
        guestProxyServer = new ServerSocket(0);
        int assignedPort = guestProxyServer.getLocalPort();
        pool.submit(() -> {
            while (!guestProxyServer.isClosed()) {
                try {
                    Socket mc = guestProxyServer.accept();
                    String id = UUID.randomUUID().toString();
                    activeSockets.put(id, mc);
                    startPump(mc, hostUserId, id);
                } catch (Exception ignored) {}
            }
        });
        return assignedPort;
    }

    public void handleGuestReceiveData(String connectionId, String dataBase64) {
        try {
            Socket s = activeSockets.get(connectionId);
            if (s != null && !s.isClosed()) {
                s.getOutputStream().write(Base64.getDecoder().decode(dataBase64));
                s.getOutputStream().flush();
            }
        } catch (Exception e) { closeConnection(connectionId); }
    }

    private void startPump(Socket socket, String peerUserId, String connectionId) {
        pool.submit(() -> {
            byte[] buffer = new byte[16384];
            try (InputStream in = socket.getInputStream()) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    byte[] slice = new byte[read];
                    System.arraycopy(buffer, 0, slice, 0, read);
                    JsonObject p = new JsonObject();
                    p.addProperty("targetUserId", peerUserId);
                    p.addProperty("connectionId", connectionId);
                    p.addProperty("dataBase64", Base64.getEncoder().encodeToString(slice));
                    client.sendPacket("TUNNEL_DATA", p);
                }
            } catch (Exception ignored) {} finally { closeConnection(connectionId); }
        });
    }

    public void closeConnection(String connectionId) {
        Socket s = activeSockets.remove(connectionId);
        if (s != null) try { s.close(); } catch (Exception ignored) {}
    }
}
