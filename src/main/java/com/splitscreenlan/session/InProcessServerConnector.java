package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;

import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Connects an in-process split-screen player (P2..P4) directly to the local IntegratedServer
 * over Netty's in-memory local channel (zero extra JVM, minimal RAM).
 */
public final class InProcessServerConnector {
    private InProcessServerConnector() {
    }

    public static UUID offlineUuidFor(String username) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8));
    }

    public static Connection connectToIntegratedServer(Minecraft client, String username) {
        if (client == null) {
            return null;
        }
        IntegratedServer server = client.getSingleplayerServer();
        if (server == null) {
            SplitscreenLanClient.LOGGER.warn("Cannot connect in-process player '{}': no IntegratedServer running.", username);
            return null;
        }

        try {
            SocketAddress localAddress = server.getConnection().startMemoryChannel();
            Connection connection = Connection.connectToLocalServer(localAddress);
            UUID uuid = offlineUuidFor(username);
            connection.initiateServerboundPlayConnection(
                    "127.0.0.1",
                    0,
                    InProcessLoginListener.create(connection, username, server.registryAccess())
            );
            connection.send(new ServerboundHelloPacket(username, uuid));
            SplitscreenLanClient.LOGGER.info(
                    "Sent Handshake + Login for in-process split-screen player '{}' (uuid={}).",
                    username,
                    uuid
            );
            return connection;
        } catch (Throwable t) {
            SplitscreenLanClient.LOGGER.error(
                    "Failed to open in-memory channel for player '{}': {}",
                    username,
                    t.getMessage(),
                    t
            );
            return null;
        }
    }

    public static void disconnect(Connection connection, String reason) {
        if (connection != null && connection.isConnected()) {
            try {
                connection.disconnect(Component.literal(reason));
            } catch (Throwable ignored) {
            }
        }
    }
}
