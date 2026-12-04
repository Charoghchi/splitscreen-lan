package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.viewport.LayoutMode;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight localhost UDP coordinator that synchronizes 2-4 local Minecraft instances
 * (slot assignment, layout mode, player count, and LAN port) with zero external dependencies.
 */
public final class SplitscreenUdpCoordinator {
    private static final int BASE_PORT = 47391;
    private static final long PEER_TIMEOUT_MS = 4000L;

    private final String instanceId = UUID.randomUUID().toString().substring(0, 8);
    private final Map<String, PeerInfo> peers = new ConcurrentHashMap<>();

    private volatile int assignedSlot = 0;
    private volatile int discoveredLanPort = -1;
    private volatile boolean running = false;

    private DatagramSocket socket;
    private Thread listenerThread;

    public record PeerInfo(String id, int slot, long lastSeenMs) {
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        try {
            socket = new DatagramSocket(0, InetAddress.getLoopbackAddress());
            socket.setSoTimeout(1000);
            listenerThread = new Thread(this::listenLoop, "Splitscreen-UDP");
            listenerThread.setDaemon(true);
            listenerThread.start();
            SplitscreenLanClient.LOGGER.info("Splitscreen UDP coordinator started (id={}).", instanceId);
        } catch (Throwable t) {
            running = false;
            SplitscreenLanClient.LOGGER.warn("Splitscreen UDP coordinator disabled: {}", t.getMessage());
        }
    }

    public void broadcastHeartbeat(SplitscreenConfig config, int localLanPort) {
        if (!running || socket == null || socket.isClosed()) {
            return;
        }
        pruneStalePeers();
        String payload = "SS|" + instanceId + "|" + assignedSlot + "|"
                + config.getPlayerCount() + "|" + config.getLayoutMode().name() + "|" + localLanPort;
        byte[] data = payload.getBytes(StandardCharsets.UTF_8);
        try {
            InetAddress loopback = InetAddress.getLoopbackAddress();
            for (int offset = 0; offset < 4; offset++) {
                DatagramPacket packet = new DatagramPacket(data, data.length, loopback, BASE_PORT + offset);
                socket.send(packet);
            }
        } catch (Throwable ignored) {
        }
    }

    private void listenLoop() {
        byte[] buf = new byte[256];
        while (running && socket != null && !socket.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                socket.receive(packet);
                String msg = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
                handleMessage(msg);
            } catch (Throwable ignored) {
            }
        }
    }

    private void handleMessage(String msg) {
        if (!msg.startsWith("SS|")) {
            return;
        }
        String[] parts = msg.split("\\|");
        if (parts.length < 6) {
            return;
        }
        String peerId = parts[1];
        if (peerId.equals(instanceId)) {
            return;
        }
        try {
            int peerSlot = Integer.parseInt(parts[2]);
            int lanPort = Integer.parseInt(parts[5]);
            peers.put(peerId, new PeerInfo(peerId, peerSlot, System.currentTimeMillis()));
            if (lanPort > 0) {
                this.discoveredLanPort = lanPort;
            }
            LayoutMode.valueOf(parts[4]); // validate
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void pruneStalePeers() {
        long now = System.currentTimeMillis();
        peers.entrySet().removeIf(e -> (now - e.getValue().lastSeenMs()) > PEER_TIMEOUT_MS);
    }

    public int getAssignedSlot() {
        return assignedSlot;
    }

    public void setAssignedSlot(int assignedSlot) {
        this.assignedSlot = Math.max(0, Math.min(3, assignedSlot));
    }

    public int getDiscoveredLanPort() {
        return discoveredLanPort;
    }

    public int getActivePeerCount() {
        pruneStalePeers();
        return peers.size();
    }

    public void stop() {
        running = false;
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }
}
