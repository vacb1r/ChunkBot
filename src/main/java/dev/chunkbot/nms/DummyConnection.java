package dev.chunkbot.nms;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import java.net.InetAddress;
import java.net.InetSocketAddress;

public final class DummyConnection extends Connection {

    private final MinecraftServer server;
    private final EmbeddedChannel embeddedChannel;

    public DummyConnection(MinecraftServer server) {
        super(PacketFlow.SERVERBOUND);
        this.server = server;
        this.embeddedChannel = new EmbeddedChannel(new ChannelInboundHandlerAdapter());
        Connection.configureInMemoryPipeline(this.embeddedChannel.pipeline(), PacketFlow.SERVERBOUND);
        this.configurePacketHandler(this.embeddedChannel.pipeline());
        this.channel = this.embeddedChannel;
        this.address = new InetSocketAddress(InetAddress.getLoopbackAddress(), 0);
    }

    @Override
    public boolean isMemoryConnection() {
        return false;
    }

    @Override
    public boolean isConnected() {
        return this.embeddedChannel.isOpen();
    }

    @Override
    public void send(Packet<?> packet) {
        send(packet, null, true);
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener) {
        send(packet, listener, true);
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        PacketListener packetListener = this.getPacketListener();
        if (packetListener instanceof ServerGamePacketListenerImpl gameListener) {
            if (packet instanceof ClientboundKeepAlivePacket keepAlive) {
                long id = keepAlive.getId();
                server.execute(() -> {
                    if (isConnected()) {
                        gameListener.handleKeepAlive(new ServerboundKeepAlivePacket(id));
                    }
                });
            } else if (packet instanceof ClientboundPlayerPositionPacket posPacket) {
                int teleportId = posPacket.id();
                server.execute(() -> {
                    if (isConnected()) {
                        gameListener.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(teleportId));
                        gameListener.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
                    }
                });
            } else if (packet instanceof ClientboundChunkBatchFinishedPacket) {
                server.execute(() -> {
                    if (isConnected()) {
                        gameListener.handleChunkBatchReceived(new ServerboundChunkBatchReceivedPacket(25.0F));
                        gameListener.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
                    }
                });
            }
        }

        if (listener != null && this.embeddedChannel.isOpen()) {
            try {
                listener.operationComplete(this.embeddedChannel.newSucceededFuture());
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void flushChannel() {
        // Outgoing packets are handled directly without network serialization
    }

    public void closeSilently() {
        try {
            if (this.embeddedChannel.isOpen()) {
                this.embeddedChannel.close();
            }
        } catch (Exception ignored) {
        }
    }
}
