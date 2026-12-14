package com.example.skyblocks.compat;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

/** 1.21's ByteBufCodecs (the ones Shadered+ uses), for the code ported from 1.21.1. */
public final class ByteBufCodecs {
    private ByteBufCodecs() {}

    private static FriendlyByteBuf f(ByteBuf b) {
        return b instanceof FriendlyByteBuf fb ? fb : new FriendlyByteBuf(b);
    }

    public static final StreamCodec<ByteBuf, Boolean> BOOL = StreamCodec.of((b, v) -> b.writeBoolean(v), ByteBuf::readBoolean);
    public static final StreamCodec<ByteBuf, Byte> BYTE = StreamCodec.of((b, v) -> b.writeByte(v), ByteBuf::readByte);
    public static final StreamCodec<ByteBuf, Short> SHORT = StreamCodec.of((b, v) -> b.writeShort(v), ByteBuf::readShort);
    public static final StreamCodec<ByteBuf, Integer> INT = StreamCodec.of((b, v) -> b.writeInt(v), ByteBuf::readInt);
    public static final StreamCodec<ByteBuf, Integer> VAR_INT = StreamCodec.of((b, v) -> f(b).writeVarInt(v), b -> f(b).readVarInt());
    public static final StreamCodec<ByteBuf, Long> LONG = StreamCodec.of((b, v) -> b.writeLong(v), ByteBuf::readLong);
    public static final StreamCodec<ByteBuf, Long> VAR_LONG = StreamCodec.of((b, v) -> f(b).writeVarLong(v), b -> f(b).readVarLong());
    public static final StreamCodec<ByteBuf, Float> FLOAT = StreamCodec.of((b, v) -> b.writeFloat(v), ByteBuf::readFloat);
    public static final StreamCodec<ByteBuf, Double> DOUBLE = StreamCodec.of((b, v) -> b.writeDouble(v), ByteBuf::readDouble);
    public static final StreamCodec<ByteBuf, String> STRING_UTF8 = stringUtf8(32767);
    public static final StreamCodec<ByteBuf, byte[]> BYTE_ARRAY = StreamCodec.of((b, v) -> f(b).writeByteArray(v), b -> f(b).readByteArray());
    public static final StreamCodec<ByteBuf, CompoundTag> COMPOUND_TAG = StreamCodec.of((b, v) -> f(b).writeNbt(v), b -> {
        CompoundTag t = f(b).readNbt();
        return t == null ? new CompoundTag() : t;
    });
    public static final StreamCodec<ByteBuf, Optional<CompoundTag>> OPTIONAL_COMPOUND_TAG = StreamCodec.of((b, v) -> f(b).writeNbt(v.orElse(null)),
            b -> Optional.ofNullable(f(b).readNbt()));

    public static StreamCodec<ByteBuf, String> stringUtf8(int max) {
        return StreamCodec.of((b, v) -> f(b).writeUtf(v, max), b -> f(b).readUtf(max));
    }

    public static StreamCodec<ByteBuf, byte[]> byteArray(int max) {
        return StreamCodec.of((b, v) -> {
            if (v.length > max) throw new io.netty.handler.codec.EncoderException("ByteArray with size " + v.length + " is bigger than allowed " + max);
            f(b).writeByteArray(v);
        }, b -> f(b).readByteArray(max));
    }

    public static <B extends ByteBuf, V> StreamCodec<B, Optional<V>> optional(StreamCodec<B, V> codec) {
        return StreamCodec.of((b, v) -> {
            b.writeBoolean(v.isPresent());
            v.ifPresent(x -> codec.encode(b, x));
        }, b -> b.readBoolean() ? Optional.of(codec.decode(b)) : Optional.empty());
    }

    /** A Codec through NBT (1.21 reads and writes it as NBT too). */
    public static <T> StreamCodec<ByteBuf, T> fromCodec(Codec<T> codec) {
        return StreamCodec.of((b, v) -> {
            Tag t = codec.encodeStart(NbtOps.INSTANCE, v).getOrThrow(false, e -> {
            });
            CompoundTag wrap = new CompoundTag();
            wrap.put("v", t);
            f(b).writeNbt(wrap);
        }, b -> {
            CompoundTag wrap = f(b).readNbt();
            return codec.parse(NbtOps.INSTANCE, wrap == null ? new CompoundTag() : wrap.get("v")).getOrThrow(false, e -> {
            });
        });
    }

    public static <T> StreamCodec<ByteBuf, T> fromCodecWithRegistries(Codec<T> codec) {
        return fromCodec(codec);
    }

    public static <T> StreamCodec<ByteBuf, T> fromCodecTrusted(Codec<T> codec) {
        return fromCodec(codec);
    }

    public static <B extends ByteBuf, V, C extends Collection<V>> StreamCodec<B, C> collection(IntFunction<C> factory, StreamCodec<? super B, V> codec) {
        return collection(factory, codec, Integer.MAX_VALUE);
    }

    @SuppressWarnings("unchecked")
    public static <B extends ByteBuf, V, C extends Collection<V>> StreamCodec<B, C> collection(IntFunction<C> factory, StreamCodec<? super B, V> codec, int max) {
        StreamCodec<B, V> c = (StreamCodec<B, V>) codec;
        return StreamCodec.of((b, list) -> {
            f(b).writeVarInt(list.size());
            for (V v : list) c.encode(b, v);
        }, b -> {
            int n = f(b).readVarInt();
            if (n > max) throw new io.netty.handler.codec.DecoderException(n + " elements exceeded max size of: " + max);
            C out = factory.apply(Math.min(n, 65536));
            for (int i = 0; i < n; i++) out.add(c.decode(b));
            return out;
        });
    }

    public static <B extends ByteBuf, V> StreamCodec.CodecOperation<B, V, List<V>> list() {
        return codec -> collection(ArrayList::new, codec);
    }

    public static <B extends ByteBuf, V> StreamCodec.CodecOperation<B, V, List<V>> list(int max) {
        return codec -> collection(ArrayList::new, codec, max);
    }

    public static <B extends ByteBuf, K, V, M extends java.util.Map<K, V>> StreamCodec<B, M> map(IntFunction<? extends M> factory, StreamCodec<? super B, K> keys,
            StreamCodec<? super B, V> values) {
        return map(factory, keys, values, Integer.MAX_VALUE);
    }

    @SuppressWarnings("unchecked")
    public static <B extends ByteBuf, K, V, M extends java.util.Map<K, V>> StreamCodec<B, M> map(IntFunction<? extends M> factory, StreamCodec<? super B, K> keys,
            StreamCodec<? super B, V> values, int max) {
        StreamCodec<B, K> kc = (StreamCodec<B, K>) keys;
        StreamCodec<B, V> vc = (StreamCodec<B, V>) values;
        return StreamCodec.of((b, m) -> {
            f(b).writeVarInt(m.size());
            m.forEach((k, v) -> {
                kc.encode(b, k);
                vc.encode(b, v);
            });
        }, b -> {
            int n = f(b).readVarInt();
            M m = factory.apply(Math.min(n, 65536));
            for (int i = 0; i < n; i++) {
                K k = kc.decode(b);
                m.put(k, vc.decode(b));
            }
            return m;
        });
    }

    public static <T> StreamCodec<ByteBuf, T> idMapper(IntFunction<T> byId, java.util.function.ToIntFunction<T> toId) {
        return StreamCodec.of((b, v) -> f(b).writeVarInt(toId.applyAsInt(v)), b -> byId.apply(f(b).readVarInt()));
    }
}
