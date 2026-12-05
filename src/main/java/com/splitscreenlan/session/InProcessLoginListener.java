package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.network.protocol.configuration.ClientConfigurationPacketListener;
import net.minecraft.network.protocol.configuration.ClientboundFinishConfigurationPacket;
import net.minecraft.network.protocol.configuration.ClientboundSelectKnownPacks;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.configuration.ServerboundFinishConfigurationPacket;
import net.minecraft.network.protocol.configuration.ServerboundSelectKnownPacks;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.login.ClientLoginPacketListener;
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.ClientboundLoginFinishedPacket;
import net.minecraft.network.protocol.login.LoginProtocols;
import net.minecraft.network.protocol.login.ServerboundCustomQueryAnswerPacket;
import net.minecraft.network.protocol.login.ServerboundLoginAcknowledgedPacket;

import java.lang.reflect.Proxy;
import java.util.Collections;

/**
 * Dynamic-proxy Login & Configuration packet listeners for local in-process split-screen players (P2..P4).
 * Completes the handshake with the IntegratedServer over Netty's in-memory channel with zero extra JVM/RAM.
 */
public final class InProcessLoginListener {
    private InProcessLoginListener() {
    }

    public static ClientLoginPacketListener create(Connection connection, String username, RegistryAccess registryAccess) {
        return (ClientLoginPacketListener) Proxy.newProxyInstance(
                ClientLoginPacketListener.class.getClassLoader(),
                new Class<?>[]{ClientLoginPacketListener.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("isAcceptingMessages".equals(name)) {
                        return connection.isConnected();
                    }
                    if ("protocol".equals(name)) {
                        return LoginProtocols.CLIENTBOUND.id();
                    }
                    if ("flow".equals(name)) {
                        return LoginProtocols.CLIENTBOUND.flow();
                    }
                    if (args != null && args.length == 1 && args[0] != null) {
                        Object pkt = args[0];
                        if (pkt instanceof ClientboundLoginFinishedPacket) {
                            SplitscreenLanClient.LOGGER.info("In-process player '{}' authenticated with IntegratedServer.", username);
                            connection.send(ServerboundLoginAcknowledgedPacket.INSTANCE);
                            connection.setupOutboundProtocol(ConfigurationProtocols.SERVERBOUND);
                            connection.send(new ServerboundClientInformationPacket(ClientInformation.createDefault()));
                            connection.setupInboundProtocol(
                                    ConfigurationProtocols.CLIENTBOUND,
                                    createConfigurationListener(connection, username, registryAccess)
                            );
                        } else if (pkt instanceof ClientboundCustomQueryPacket query) {
                            connection.send(new ServerboundCustomQueryAnswerPacket(query.transactionId(), null));
                        } else if (pkt instanceof ClientboundCookieRequestPacket cookie) {
                            connection.send(new ServerboundCookieResponsePacket(cookie.key(), null));
                        }
                    }
                    return defaultReturn(method.getReturnType());
                }
        );
    }

    private static ClientConfigurationPacketListener createConfigurationListener(
            Connection connection,
            String username,
            RegistryAccess registryAccess
    ) {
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
                            transitionToPlayProtocol(connection, registryAccess);
                        } else if (pkt instanceof ClientboundKeepAlivePacket keepAlive) {
                            connection.send(new ServerboundKeepAlivePacket(keepAlive.getId()));
                        } else if (pkt instanceof ClientboundPingPacket ping) {
                            connection.send(new ServerboundPongPacket(ping.getId()));
                        } else if (pkt instanceof ClientboundCookieRequestPacket cookie) {
                            connection.send(new ServerboundCookieResponsePacket(cookie.key(), null));
                        }
                    }
                    return defaultReturn(method.getReturnType());
                }
        );
    }

    @SuppressWarnings("unchecked")
    private static void transitionToPlayProtocol(Connection connection, RegistryAccess registryAccess) {
        try {
            var decorator = RegistryFriendlyByteBuf.decorator(registryAccess);
            Object serverboundPlay = bindTemplate(GameProtocols.SERVERBOUND_TEMPLATE, decorator);
            Object clientboundPlay = bindTemplate(GameProtocols.CLIENTBOUND_TEMPLATE, decorator);
            if (serverboundPlay instanceof net.minecraft.network.ProtocolInfo<?> sbInfo
                    && clientboundPlay instanceof net.minecraft.network.ProtocolInfo<?> cbInfo) {
                connection.setupOutboundProtocol(sbInfo);
                var typedCb = (net.minecraft.network.ProtocolInfo<ClientGamePacketListener>) cbInfo;
                connection.setupInboundProtocol(typedCb, createPlayListener(connection, typedCb));
                SplitscreenLanClient.LOGGER.info("Play protocol active for in-process player!");
            } else {
                SplitscreenLanClient.LOGGER.warn("Play protocol bind returned non-ProtocolInfo: sb={}, cb={}", serverboundPlay, clientboundPlay);
            }
        } catch (Throwable t) {
            SplitscreenLanClient.LOGGER.error("Play protocol transition failed: {}", t.getMessage(), t);
        }
    }

    private static Object bindTemplate(Object template, Object decorator) throws Exception {
        // First prefer exact 1-argument bind(Function)
        for (var m : template.getClass().getMethods()) {
            if ("bind".equals(m.getName()) && m.getParameterCount() == 1) {
                return m.invoke(template, decorator);
            }
        }
        // Otherwise use 2-argument bind(Function, Context)
        for (var m : template.getClass().getMethods()) {
            if ("bind".equals(m.getName()) && m.getParameterCount() == 2) {
                Class<?> ctxType = m.getParameterTypes()[1];
                Object ctx = ctxType.isInterface()
                        ? Proxy.newProxyInstance(
                                ctxType.getClassLoader(),
                                new Class<?>[]{ctxType},
                                (p, meth, a) -> defaultReturn(meth.getReturnType())
                        )
                        : Proxy.newProxyInstance(
                                GameProtocols.Context.class.getClassLoader(),
                                new Class<?>[]{GameProtocols.Context.class},
                                (p, meth, a) -> defaultReturn(meth.getReturnType())
                        );
                return m.invoke(template, decorator, ctx);
            }
        }
        return null;
    }

    private static ClientGamePacketListener createPlayListener(
            Connection connection,
            net.minecraft.network.ProtocolInfo<ClientGamePacketListener> clientboundPlay
    ) {
        return (ClientGamePacketListener) Proxy.newProxyInstance(
                ClientGamePacketListener.class.getClassLoader(),
                new Class<?>[]{ClientGamePacketListener.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("isAcceptingMessages".equals(name)) {
                        return connection.isConnected();
                    }
                    if ("protocol".equals(name)) {
                        return clientboundPlay.id();
                    }
                    if ("flow".equals(name)) {
                        return clientboundPlay.flow();
                    }
                    if (args != null && args.length == 1 && args[0] != null) {
                        Object pkt = args[0];
                        if (pkt instanceof ClientboundKeepAlivePacket keepAlive) {
                            connection.send(new ServerboundKeepAlivePacket(keepAlive.getId()));
                        } else if (pkt instanceof ClientboundPingPacket ping) {
                            connection.send(new ServerboundPongPacket(ping.getId()));
                        }
                    }
                    return defaultReturn(method.getReturnType());
                }
        );
    }

    private static Object defaultReturn(Class<?> ret) {
        if (ret == boolean.class) {
            return false;
        }
        if (ret == int.class) {
            return 0;
        }
        return null;
    }
}
