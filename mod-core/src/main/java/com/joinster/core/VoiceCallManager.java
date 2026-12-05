package com.joinster.core;

import com.google.gson.JsonObject;
import javax.sound.sampled.*;
import java.util.Base64;

public class VoiceCallManager {
    private static final AudioFormat FORMAT = new AudioFormat(16000.0f, 16, 1, true, false);
    private final SocialClient client;
    public volatile String activePeerId = null, activePeerName = null, incomingFromId = null, incomingFromName = null;
    public volatile boolean muted = false, deafened = false;
    private volatile boolean running = false;
    private SourceDataLine speaker;

    public VoiceCallManager(SocialClient client) { this.client = client; }

    public void startCall(String peerId, String peerName) {
        if (running) endCall();
        activePeerId = peerId; activePeerName = peerName;
        sendSignal(peerId, "RING");
        client.lastStatusMessage = "Calling " + peerName + "...";
    }

    public void acceptIncomingCall() {
        if (incomingFromId == null) return;
        activePeerId = incomingFromId; activePeerName = incomingFromName;
        incomingFromId = null; incomingFromName = null;
        sendSignal(activePeerId, "ACCEPT");
        beginAudioStreams();
    }

    public void endCall() {
        String peer = activePeerId != null ? activePeerId : incomingFromId;
        if (peer != null) sendSignal(peer, "END");
        stopAudioStreams();
    }
    public void handleSignal(String fromId, String fromName, String signal) {
        if ("RING".equals(signal)) {
            incomingFromId = fromId; incomingFromName = fromName;
            client.lastStatusMessage = "Incoming voice call from " + fromName + "!";
        } else if ("ACCEPT".equals(signal) && fromId.equals(activePeerId)) {
            client.lastStatusMessage = "Connected voice call with " + activePeerName;
            beginAudioStreams();
        } else if ("END".equals(signal)) {
            client.lastStatusMessage = "Voice call ended.";
            stopAudioStreams();
        }
    }

    public void handleIncomingAudio(String fromId, String base64) {
        if (!running || deafened || speaker == null || !fromId.equals(activePeerId)) return;
        byte[] pcm = Base64.getDecoder().decode(base64);
        speaker.write(pcm, 0, pcm.length);
    }

    private void beginAudioStreams() {
        running = true;
        new Thread(() -> {
            try {
                speaker = AudioSystem.getSourceDataLine(FORMAT);
                speaker.open(FORMAT, 4096); speaker.start();
                TargetDataLine mic = AudioSystem.getTargetDataLine(FORMAT);
                mic.open(FORMAT, 2048); mic.start();
                byte[] buf = new byte[640];
                while (running && activePeerId != null) {
                    int n = mic.read(buf, 0, buf.length);
                    if (n > 0 && !muted) {
                        JsonObject p = new JsonObject();
                        p.addProperty("targetUserId", activePeerId);
                        p.addProperty("audioBase64", Base64.getEncoder().encodeToString(buf));
                        client.sendPacket("VOICE_AUDIO", p);
                    }
                }
                mic.stop(); mic.close();
            } catch (Exception e) { client.lastStatusMessage = "Mic/Audio error: " + e.getMessage(); stopAudioStreams(); }
        }, "Joinster-Voice").start();
    }

    private void stopAudioStreams() {
        running = false; activePeerId = null; activePeerName = null; incomingFromId = null; incomingFromName = null;
        if (speaker != null) { try { speaker.stop(); speaker.close(); } catch (Exception ignored) {} speaker = null; }
    }

    private void sendSignal(String targetId, String sig) {
        JsonObject p = new JsonObject(); p.addProperty("targetUserId", targetId); p.addProperty("signal", sig);
        client.sendPacket("VOICE_SIGNAL", p);
    }
}
