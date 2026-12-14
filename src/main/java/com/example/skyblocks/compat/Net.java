package com.example.skyblocks.compat;

import com.example.skyblocks.SkyBlocksMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * 1.21's payloads on 1.20.1: one Forge channel, every payload in one envelope - its number on the list, then its own
 * codec's bytes - handed to the handler registered for it (as 1.21's registrar does).
 */
public final class Net {
    private static final String PROTOCOL = "2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(SkyBlocksMod.MOD_ID, "payloads"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private record Entry<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, StreamCodec<? super FriendlyByteBuf, T> codec,
            IPayloadHandler<T> handler, boolean toServer, boolean toClient, boolean network) {}

    private static final List<Entry<?>> ENTRIES = new ArrayList<>();
    private static final Map<ResourceLocation, Integer> IDS = new HashMap<>();
    private static boolean channelMade;

    /** The envelope sent on the channel. */
    public record Envelope(int id, CustomPacketPayload payload) {}

    private Net() {}

    public static PayloadRegistrar registrar(String version) {
        return new PayloadRegistrar();
    }

    static synchronized <T extends CustomPacketPayload> void add(CustomPacketPayload.Type<T> type, StreamCodec<? super FriendlyByteBuf, T> codec,
            IPayloadHandler<T> handler, boolean toServer, boolean toClient, boolean network) {
        if (IDS.containsKey(type.id())) {
            return;
        }
        IDS.put(type.id(), ENTRIES.size());
        ENTRIES.add(new Entry<>(type, codec, handler, toServer, toClient, network));
        if (!channelMade) {
            channelMade = true;
            CHANNEL.messageBuilder(Envelope.class, 0).encoder(Net::encode).decoder(Net::decode).consumerNetworkThread(Net::handle).add();
        }
    }

    @SuppressWarnings("unchecked")
    private static void encode(Envelope e, FriendlyByteBuf buf) {
        buf.writeVarInt(e.id());
        Entry<CustomPacketPayload> entry = (Entry<CustomPacketPayload>) ENTRIES.get(e.id());
        ((StreamCodec<FriendlyByteBuf, CustomPacketPayload>) entry.codec()).encode(buf, e.payload());
    }

    @SuppressWarnings("unchecked")
    private static Envelope decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        Entry<CustomPacketPayload> entry = (Entry<CustomPacketPayload>) ENTRIES.get(id);
        return new Envelope(id, ((StreamCodec<FriendlyByteBuf, CustomPacketPayload>) entry.codec()).decode(buf));
    }

    @SuppressWarnings("unchecked")
    private static void handle(Envelope e, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.setPacketHandled(true);
        Entry<CustomPacketPayload> entry = (Entry<CustomPacketPayload>) ENTRIES.get(e.id());
        boolean toServer = c.getDirection() == NetworkDirection.PLAY_TO_SERVER;
        if (toServer ? !entry.toServer() : !entry.toClient()) {
            return; // (not one that goes this way)
        }
        IPayloadContext context = new IPayloadContext() {
            @Override
            public Player player() {
                return toServer ? c.getSender() : ClientPlayer.get();
            }

            @Override
            public CompletableFuture<Void> enqueueWork(Runnable work) {
                return c.enqueueWork(work);
            }

            @Override
            public PacketFlow flow() {
                return toServer ? PacketFlow.SERVERBOUND : PacketFlow.CLIENTBOUND;
            }
        };
        // (as 1.21: on the game's thread, unless registered to be handled on the network's)
        if (entry.network()) {
            entry.handler().handle(e.payload(), context);
        } else {
            c.enqueueWork(() -> entry.handler().handle(e.payload(), context));
        }
    }

    static int id(CustomPacketPayload p) {
        Integer id = IDS.get(p.type().id());
        if (id == null) {
            throw new IllegalStateException("Shadered+: payload not registered: " + p.type().id());
        }
        return id;
    }

    /** The client's player, only touched on the client. */
    static final class ClientPlayer {
        static Player get() {
            return FMLEnvironment.dist.isClient() ? Client.player() : null;
        }
    }

    static final class Client {
        static Player player() {
            return net.minecraft.client.Minecraft.getInstance().player;
        }
    }
}
