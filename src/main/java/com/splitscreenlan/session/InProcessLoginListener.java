package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.configuration.ClientConfigurationPacketListener;
import net.minecraft.network.protocol.configuration.ClientboundFinishConfigurationPacket;
import net.minecraft.network.protocol.configuration.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.configuration.ClientboundPingPacket;
import net.minecraft.network.protocol.configuration.ClientboundRegistryDataPacket;
import net.minecraft.network.protocol.configuration.ClientboundResetChatPacket;
import net.minecraft.network.protocol.configuration.ClientboundSelectKnownPacks;
import net.minecraft.network.protocol.configuration.ClientboundUpdateEnabledFeaturesPacket;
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
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ClientboundServerLinksPacket;
import net.minecraft.network.protocol.common.ClientboundStoreCookiePacket;
import net.minecraft.network.protocol.common.ClientboundTransferPacket;
import net.minecraft.network.protocol.common.ClientboundUpdateTagsPacket;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.network.protocol.common.ClientboundCustomReportDetailsPacket;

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
                new InProcessConfigurationListener(connection, username)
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

    private static final class InProcessConfigurationListener implements ClientConfigurationPacketListener {
        private final Connection connection;
        private final String username;

        private InProcessConfigurationListener(Connection connection, String username) {
            this.connection = connection;
            this.username = username;
        }

        @Override
        public void handleSelectKnownPacks(ClientboundSelectKnownPacks packet) {
            connection.send(new ServerboundSelectKnownPacks(Collections.emptyList()));
        }

        @Override
        public void handleConfigurationFinished(ClientboundFinishConfigurationPacket packet) {
            SplitscreenLanClient.LOGGER.info("In-process player '{}' finished configuration and is entering world!", username);
            connection.send(ServerboundFinishConfigurationPacket.INSTANCE);
        }

        @Override
        public void handleKeepAlive(ClientboundKeepAlivePacket packet) {
            connection.send(new ServerboundKeepAlivePacket(packet.getId()));
        }

        @Override
        public void handlePing(ClientboundPingPacket packet) {
            connection.send(new ServerboundPongPacket(packet.getId()));
        }

        @Override
        public void handleRegistryData(ClientboundRegistryDataPacket packet) {
        }

        @Override
        public void handleEnabledFeatures(ClientboundUpdateEnabledFeaturesPacket packet) {
        }

        @Override
        public void handleResetChat(ClientboundResetChatPacket packet) {
        }

        @Override
        public void handleCustomPayload(ClientboundCustomPayloadPacket packet) {
        }

        @Override
        public void handleDisconnect(ClientboundDisconnectPacket packet) {
            connection.disconnect(packet.reason());
        }

        @Override
        public void handleResourcePackPush(ClientboundResourcePackPushPacket packet) {
        }

        @Override
        public void handleResourcePackPop(ClientboundResourcePackPopPacket packet) {
        }

        @Override
        public void handleUpdateTags(ClientboundUpdateTagsPacket packet) {
        }

        @Override
        public void handleStoreCookie(ClientboundStoreCookiePacket packet) {
        }

        @Override
        public void handleTransfer(ClientboundTransferPacket packet) {
        }

        @Override
        public void handleCustomReportDetails(ClientboundCustomReportDetailsPacket packet) {
        }

        @Override
        public void handleServerLinks(ClientboundServerLinksPacket packet) {
        }

        @Override
        public void handleClearDialog(ClientboundClearDialogPacket packet) {
        }

        @Override
        public void handleShowDialog(ClientboundShowDialogPacket packet) {
        }

        @Override
        public void handleCookieRequest(ClientboundCookieRequestPacket packet) {
            connection.send(new ServerboundCookieResponsePacket(packet.key(), null));
        }

        @Override
        public void onDisconnect(DisconnectionDetails details) {
            SplitscreenLanClient.LOGGER.info("In-process player '{}' left during config: {}", username, details.reason().getString());
        }

        @Override
        public boolean isAcceptingMessages() {
            return connection.isConnected();
        }
    }
}
