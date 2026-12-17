package com.micaftic.morpher.core.api.network.forge;

import com.micaftic.morpher.core.api.network.PacketContext;
import com.micaftic.morpher.core.api.network.PacketDirection;
import com.micaftic.morpher.core.api.network.forge.client.YSMChannelClientImpl;
import com.micaftic.morpher.mixin.ServerCommonPacketListenerImplAccessor;
import io.netty.buffer.Unpooled;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class YSMChannelImpl {

    private static final Map<Integer, Codec<?>> CODECS_BY_ID = new HashMap<>();
    private static final Map<Class<?>, Integer> ID_BY_CLASS = new HashMap<>();

    private static ResourceLocation channelId;
    private static SimpleChannel channel;
    private static volatile MinecraftServer currentServer;

    private YSMChannelImpl() {
    }

    private record RawPacket(byte[] bytes) {
    }

    public static void init(ResourceLocation id, String version) {
        if (channel != null) {
            return;
        }
        channelId = id;
        channel = NetworkRegistry.newSimpleChannel(
                id,
                () -> version,
                remote -> true,
                remote -> true
        );
        channel.registerMessage(
                0,
                RawPacket.class,
                (pkt, target) -> target.writeBytes(pkt.bytes()),
                source -> {
                    byte[] bytes = new byte[source.readableBytes()];
                    source.readBytes(bytes);
                    return new RawPacket(bytes);
                },
                YSMChannelImpl::handleRawPacket
        );

        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent e) -> currentServer = e.getServer());
        MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> currentServer = null);
    }

    private static void handleRawPacket(RawPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ServerPlayer sender = ctx.getSender();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(pkt.bytes()));
        if (sender != null) {
            dispatch(buf, new ServerPacketContext(
                    sender.serverLevel().getServer(),
                    sender,
                    ((ServerCommonPacketListenerImplAccessor) sender.connection).ysm$getConnection()
            ));
        } else if (FMLEnvironment.dist == Dist.CLIENT) {
            YSMChannelClientImpl.handleClientPayload(buf, ctx);
        }
        ctx.setPacketHandled(true);
    }

    public static <T> void register(int discriminator, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder,
                                    Function<FriendlyByteBuf, T> decoder, BiConsumer<T, PacketContext> handler,
                                    PacketDirection direction) {
        if ((discriminator & ~0xff) != 0) {
            throw new IllegalArgumentException("Discriminator must fit in an unsigned byte (0-255): " + discriminator);
        }
        Codec<T> codec = new Codec<>(type, encoder, decoder, handler);
        CODECS_BY_ID.put(discriminator & 0xff, codec);
        ID_BY_CLASS.put(type, discriminator & 0xff);
    }

    public static void dispatch(FriendlyByteBuf buf, PacketContext ctx) {
        int discriminator = buf.readUnsignedByte();
        Codec<?> codec = CODECS_BY_ID.get(discriminator);
        if (codec != null) {
            codec.dispatch(buf, ctx);
        }
    }

    public static void sendToServer(Object packet) {
        if (FMLEnvironment.dist != Dist.CLIENT || channel == null) {
            return;
        }
        channel.sendToServer(new RawPacket(encodeBytes(packet)));
    }

    /**
     * 客户端连接是否已协商 SPM channel。
     */
    public static boolean canSendToClient(ServerPlayer player) {
        if (player == null || player.connection == null || channel == null || channelId == null) {
            return false;
        }
        Connection conn = ((ServerCommonPacketListenerImplAccessor) player.connection).ysm$getConnection();
        return conn != null && channel.isRemotePresent(conn);
    }

    public static void sendToClientPlayer(Object packet, ServerPlayer player) {
        if (!canSendToClient(player)) {
            return;
        }
        channel.send(PacketDistributor.PLAYER.with(() -> player), new RawPacket(encodeBytes(packet)));
    }

    public static void sendToAll(Object packet) {
        MinecraftServer server = currentServer;
        if (server == null || channel == null) {
            return;
        }
        byte[] bytes = encodeBytes(packet);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (canSendToClient(player)) {
                channel.send(PacketDistributor.PLAYER.with(() -> player), new RawPacket(bytes));
            }
        }
    }

    public static void sendToTrackingEntity(Object packet, Entity entity) {
        if (channel == null) {
            return;
        }
        safeSend(() -> channel.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), new RawPacket(encodeBytes(packet))));
    }

    public static void sendToTrackingEntityAndSelf(Object packet, Player player) {
        if (channel == null) {
            return;
        }
        if (player instanceof ServerPlayer sp && canSendToClient(sp)) {
            channel.send(PacketDistributor.PLAYER.with(() -> sp), new RawPacket(encodeBytes(packet)));
        }
        safeSend(() -> channel.send(PacketDistributor.TRACKING_ENTITY.with(() -> player), new RawPacket(encodeBytes(packet))));
    }

    private static void safeSend(Runnable send) {
        try {
            send.run();
        } catch (RuntimeException ignored) {
        }
    }

    public static Packet<?> toClientboundPacket(Object packet) {
        return channel.toVanillaPacket(new RawPacket(encodeBytes(packet)), NetworkDirection.PLAY_TO_CLIENT);
    }

    public static Packet<?> toServerboundPacket(Object packet) {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            throw new IllegalStateException("toServerboundPacket can only be invoked from the client environment");
        }
        return channel.toVanillaPacket(new RawPacket(encodeBytes(packet)), NetworkDirection.PLAY_TO_SERVER);
    }

    public static FriendlyByteBuf encode(Object packet) {
        return new FriendlyByteBuf(Unpooled.wrappedBuffer(encodeBytes(packet)));
    }

    private static byte[] encodeBytes(Object packet) {
        Integer id = ID_BY_CLASS.get(packet.getClass());
        if (id == null) {
            throw new IllegalStateException("Packet type not registered: " + packet.getClass());
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeByte(id & 0xff);
            CODECS_BY_ID.get(id).encode(packet, buf);
            byte[] out = new byte[buf.readableBytes()];
            buf.readBytes(out);
            return out;
        } finally {
            buf.release();
        }
    }
}
