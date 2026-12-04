package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.configuration.ClientConfigurationPacketListener;
import net.minecraft.network.protocol.configuration.ClientboundFinishConfigurationPacket;
import net.minecraft.network.protocol.configuration.ClientboundSelectKnownPacks;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.configuration.ServerboundFinishConfigurationPacket;
import net.minecraft.network.protocol.configuration.ServerboundSelectKnownPacks;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import net.minecraft.network.protocol.login.ClientLoginPacketListener;
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.ClientboundHelloPacket;
import net.minecraft.network.protocol.login.ClientboundLoginCompressionPacket;
import net.minecraft.network.protocol.login.ClientboundLoginDisconnectPacket;
import net.minecraft.network.protocol.login.ClientboundLoginFinishedPacket;
import net.minecraft.network.protocol.login.ServerboundCustomQueryAnswerPacket;
import net.minecraft.network.protocol.login.ServerboundLoginAcknowledgedPacket;

import java.lang.reflect.Proxy;
import java.util.Collections;

/**
 * Lightweight in-process Login & Configuration packet listener for local split-screen players (P2..P4).
 * Completes the handshake with the IntegratedServer over the in-memory Netty channel so the
 * real ServerPlayer spawns in the world ("<name> joined the game") with zero extra JVM/RAM.
 */
public final class InProcessLoginListener implements ClientLoginPacketListener {
    private final Connection connection;
    private final String username;

    public InProcessLoginListener(Connection connection, String username) {
        this.connection = connection;
        this.username = username;
    }

    @Override
    public void handleHello(ClientboundHelloPacket packet) {
        // Local memory channel does not require encryption
    }

    @Override
    public void handleLoginFinished(ClientboundLoginFinishedPacket packet) {
        SplitscreenLanClient.LOGGER.info("In-process player '{}' authenticated with IntegratedServer.", username);
        connection.setupOutboundProtocol(ConfigurationProtocols.SERVERBOUND);
        connection.send(ServerboundLoginAcknowledgedPacket.INSTANCE);
        connection.setupInboundProtocol(
                ConfigurationProtocols.CLIENTBOUND,
                createConfigurationListener(connection, username)
        );
    }

    @Override
    public void handleDisconnect(ClientboundLoginDisconnectPacket packet) {
        SplitscreenLanClient.LOGGER.warn("In-process player '{}' disconnected during login: {}", username, packet.reason());
    }

    @Override
    public void handleCompression(ClientboundLoginCompressionPacket packet) {
        // Local channel does not compress
    }

    @Override
    public void handleCustomQuery(ClientboundCustomQueryPacket packet) {
        connection.send(new ServerboundCustomQueryAnswerPacket(packet.transactionId(), null));
    }

    @Override
    public void handleCookieRequest(ClientboundCookieRequestPacket packet) {
        connection.send(new ServerboundCookieResponsePacket(packet.key(), null));
    }

    @Override
    public void onDisconnect(DisconnectionDetails details) {
        SplitscreenLanClient.LOGGER.info("In-process player '{}' disconnected: {}", username, details.reason().getString());
    }

    @Override
    public boolean isAcceptingMessages() {
        return connection.isConnected();
    }

    private static ClientConfigurationPacketListener createConfigurationListener(Connection connection, String username) {
        return (ClientConfigurationPacketListener) Proxy.newProxyInstance(
                ClientConfigurationPacketListener.class.getClassLoader(),
                new Class<?>[]{ClientConfigurationPacketListener.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("isAcceptingMessages".equals(name)) {
                        return connection.isConnected();
                    }
                    if ("protocol".equals(name)) {
                        return ConfigurationProtocols.CLIENTBOUND.id();
                    }
                    if ("flow".equals(name)) {
                        return ConfigurationProtocols.CLIENTBOUND.flow();
                    }
                    if (args != null && args.length == 1 && args[0] != null) {
                        Object pkt = args[0];
                        if (pkt instanceof ClientboundSelectKnownPacks) {
                            connection.send(new ServerboundSelectKnownPacks(Collections.emptyList()));
                        } else if (pkt instanceof ClientboundFinishConfigurationPacket) {
                            SplitscreenLanClient.LOGGER.info(
                                    "In-process player '{}' finished configuration and is entering world!",
                                    username
                            );
                            connection.send(ServerboundFinishConfigurationPacket.INSTANCE);
                        } else if (pkt instanceof ClientboundKeepAlivePacket keepAlive) {
                            connection.send(new ServerboundKeepAlivePacket(keepAlive.getId()));
                        } else if (pkt instanceof ClientboundPingPacket ping) {
                            connection.send(new ServerboundPongPacket(ping.getId()));
                        } else if (pkt instanceof ClientboundCookieRequestPacket cookie) {
                            connection.send(new ServerboundCookieResponsePacket(cookie.key(), null));
                        }
                    }
                    Class<?> ret = method.getReturnType();
                    if (ret == boolean.class) {
                        return false;
                    }
                    if (ret == int.class) {
                        return 0;
                    }
                    return null;
                }
        );
    }
}
