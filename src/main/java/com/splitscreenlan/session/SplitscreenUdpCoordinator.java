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
 * Deterministic localhost UDP coordinator for 2-4 Minecraft instances.
 * Binds the first free port in [47391..47394] to assign slots P1..P4 automatically
 * and synchronizes layout, enabled state, player count, and LAN port across instances.
 */
public final class SplitscreenUdpCoordinator {
    private static final int BASE_PORT = 47391;
    private static final int MAX_SLOTS = 4;
    private static final long PEER_TIMEOUT_MS = 2500L;

    private final String instanceId = UUID.randomUUID().toString().substring(0, 8);
    private final Map<String, PeerInfo> peers = new ConcurrentHashMap<>();

    private volatile int assignedSlot = 0;
    private volatile int discoveredLanPort = -1;
    private volatile boolean running = false;
    private volatile boolean remoteLayoutDirty = false;
    private volatile boolean localMinimised = false;


    private DatagramSocket socket;
    private Thread listenerThread;

    public record PeerInfo(String id, int slot, long lastSeenMs, boolean minimised) {
    }

    public void start() {
        if (running) {
            return;
        }
        try {
            InetAddress loopback = InetAddress.getLoopbackAddress();
            for (int slot = 0; slot < MAX_SLOTS; slot++) {
                try {
                    socket = new DatagramSocket(BASE_PORT + slot, loopback);
                    socket.setSoTimeout(1000);
                    this.assignedSlot = slot;
                    this.running = true;
                    break;
                } catch (Throwable ignored) {
                    // Port already claimed by another local instance; try next slot
                }
            }
            if (running) {
                listenerThread = new Thread(this::listenLoop, "Splitscreen-UDP-P" + (assignedSlot + 1));
                listenerThread.setDaemon(true);
                listenerThread.start();
                SplitscreenLanClient.LOGGER.info(
                        "Splitscreen UDP coordinator bound to slot P{} (port {}, id={}).",
                        assignedSlot + 1,
                        BASE_PORT + assignedSlot,
                        instanceId
                );
            }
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
                + config.isSplitscreenEnabled() + "|"
                + config.getPlayerCount() + "|"
                + config.getLayoutMode().name() + "|"
                + localLanPort + "|"
                + this.localMinimised;
        byte[] data = payload.getBytes(StandardCharsets.UTF_8);
        try {
            InetAddress loopback = InetAddress.getLoopbackAddress();
            for (int offset = 0; offset < MAX_SLOTS; offset++) {
                if (offset == assignedSlot) {
                    continue;
                }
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
        if (parts.length < 7) {
            return;
        }
        String peerId = parts[1];
        if (peerId.equals(instanceId)) {
            return;
        }
        try {
            int peerSlot = Integer.parseInt(parts[2]);
            boolean hostEnabled = Boolean.parseBoolean(parts[3]);
            int hostPlayerCount = Integer.parseInt(parts[4]);
            LayoutMode hostLayout = LayoutMode.valueOf(parts[5]);
            int lanPort = Integer.parseInt(parts[6]);
            boolean peerDown = parts.length > 7 && Boolean.parseBoolean(parts[7]);

            peers.put(peerId, new PeerInfo(peerId, peerSlot, System.currentTimeMillis(), peerDown));
            if (lanPort > 0) {
                this.discoveredLanPort = lanPort;
            }

            // Non-host instances follow Host (P1) splitscreen state & layout automatically
            if (assignedSlot > 0 && peerSlot == 0) {
                SplitscreenConfig config = SplitscreenLanClient.getConfig();
                if (config.isSplitscreenEnabled() != hostEnabled
                        || config.getPlayerCount() != hostPlayerCount
                        || config.getLayoutMode() != hostLayout) {
                    config.setSplitscreenEnabled(hostEnabled);
                    config.setPlayerCount(hostPlayerCount);
                    config.setLayoutMode(hostLayout);
                    this.remoteLayoutDirty = true;
                }
            }
        } catch (IllegalArgumentException ignored) {
        }
    }

    public boolean consumeRemoteLayoutDirty() {
        if (remoteLayoutDirty) {
            remoteLayoutDirty = false;
            return true;
        }
        return false;
    }

    private void pruneStalePeers() {
        long now = System.currentTimeMillis();
        peers.entrySet().removeIf(e -> (now - e.getValue().lastSeenMs()) > PEER_TIMEOUT_MS);
    }

    public int getAssignedSlot() {
        return assignedSlot;
    }

    public int getDiscoveredLanPort() {
        return discoveredLanPort;
    }

    /**
     * Slots of the peers currently visible on the loopback network, so callers can tell *which*
     * window is missing instead of only how many there are.
     */
    /**
     * Whether the player minimised this window. Broadcast so the whole set follows.
     */
    public void setLocalMinimised(boolean minimised) {
        this.localMinimised = minimised;
    }

    public boolean isLocalMinimised() {
        return localMinimised;
    }

    /**
     * True when any other window is minimised: the host follows this so one window going down takes
     * the whole set down with it.
     */
    public boolean isAnyPeerMinimised() {
        pruneStalePeers();
        for (PeerInfo peer : peers.values()) {
            if (peer.minimised()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Minimised state of the host window (slot P1), which guests follow.
     */
    public boolean isHostMinimised() {
        pruneStalePeers();
        for (PeerInfo peer : peers.values()) {
            if (peer.slot() == 0 && peer.minimised()) {
                return true;
            }
        }
        return false;
    }

    public java.util.Set<Integer> getPeerSlots() {
        pruneStalePeers();
        java.util.Set<Integer> slots = new java.util.HashSet<>();
        for (PeerInfo peer : peers.values()) {
            slots.add(peer.slot());
        }
        return slots;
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
