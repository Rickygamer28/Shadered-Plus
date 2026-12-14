package com.example.skyblocks.compat;

import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/** 1.21's StreamCodec, for the code ported from 1.21.1: how a value is written to a packet and read back. */
public interface StreamCodec<B, V> extends StreamCodec.StreamDecoder<B, V>, StreamCodec.StreamEncoder<B, V> {
    @FunctionalInterface
    interface StreamDecoder<B, V> {
        V decode(B buf);
    }

    @FunctionalInterface
    interface StreamEncoder<B, V> {
        void encode(B buf, V value);
    }

    @FunctionalInterface
    interface StreamMemberEncoder<B, V> {
        void encode(V value, B buf);
    }

    @FunctionalInterface
    interface CodecOperation<B, S, T> {
        StreamCodec<B, T> apply(StreamCodec<B, S> codec);
    }

    static <B, V> StreamCodec<B, V> of(StreamEncoder<B, V> encoder, StreamDecoder<B, V> decoder) {
        return new StreamCodec<>() {
            @Override
            public V decode(B buf) {
                return decoder.decode(buf);
            }

            @Override
            public void encode(B buf, V value) {
                encoder.encode(buf, value);
            }
        };
    }

    static <B, V> StreamCodec<B, V> ofMember(StreamMemberEncoder<B, V> encoder, StreamDecoder<B, V> decoder) {
        return of((buf, v) -> encoder.encode(v, buf), decoder);
    }

    static <B, V> StreamCodec<B, V> unit(V value) {
        return of((buf, v) -> {
        }, buf -> value);
    }

    default <O> StreamCodec<B, O> map(Function<? super V, ? extends O> to, Function<? super O, ? extends V> from) {
        StreamCodec<B, V> self = this;
        return of((buf, o) -> self.encode(buf, from.apply(o)), buf -> to.apply(self.decode(buf)));
    }

    default <S> StreamCodec<B, S> apply(CodecOperation<B, V, S> op) {
        return op.apply(this);
    }

    @SuppressWarnings("unchecked")
    default <S extends B> StreamCodec<S, V> cast() {
        return (StreamCodec<S, V>) this;
    }

    default <U, R> StreamCodec<B, R> dispatch(Function<? super R, ? extends U> type, Function<? super U, ? extends StreamCodec<? super B, ? extends R>> codec) {
        StreamCodec<B, V> self = this;
        return new StreamCodec<>() {
            @SuppressWarnings("unchecked")
            @Override
            public R decode(B buf) {
                V key = self.decode(buf);
                return (R) ((StreamCodec<B, ? extends R>) codec.apply((U) key)).decode(buf);
            }

            @SuppressWarnings("unchecked")
            @Override
            public void encode(B buf, R value) {
                U key = type.apply(value);
                self.encode(buf, (V) key);
                ((StreamCodec<B, R>) codec.apply(key)).encode(buf, value);
            }
        };
    }

    static <B, V> StreamCodec<B, V> recursive(java.util.function.UnaryOperator<StreamCodec<B, V>> f) {
        return new StreamCodec<>() {
            private StreamCodec<B, V> inner;

            private StreamCodec<B, V> get() {
                if (inner == null) inner = f.apply(this);
                return inner;
            }

            @Override
            public V decode(B buf) {
                return get().decode(buf);
            }

            @Override
            public void encode(B buf, V value) {
                get().encode(buf, value);
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static <B, T> T dec(StreamCodec<? super B, T> c, B buf) {
        return ((StreamCodec<B, T>) c).decode(buf);
    }

    @SuppressWarnings("unchecked")
    private static <B, T> void enc(StreamCodec<? super B, T> c, B buf, T v) {
        ((StreamCodec<B, T>) c).encode(buf, v);
    }

    static <B, C, T1> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, Function<T1, C> f) {
        return of((buf, v) -> enc(c1, buf, g1.apply(v)), buf -> f.apply(dec(c1, buf)));
    }

    static <B, C, T1, T2> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2,
            BiFunction<T1, T2, C> f) {
        return of((buf, v) -> {
            enc(c1, buf, g1.apply(v));
            enc(c2, buf, g2.apply(v));
        }, buf -> {
            T1 a = dec(c1, buf);
            T2 b = dec(c2, buf);
            return f.apply(a, b);
        });
    }

    interface F3<A, B2, C2, R> {
        R apply(A a, B2 b, C2 c);
    }

    interface F4<A, B2, C2, D, R> {
        R apply(A a, B2 b, C2 c, D d);
    }

    interface F5<A, B2, C2, D, E2, R> {
        R apply(A a, B2 b, C2 c, D d, E2 e);
    }

    interface F6<A, B2, C2, D, E2, F2, R> {
        R apply(A a, B2 b, C2 c, D d, E2 e, F2 f);
    }

    interface F7<A, B2, C2, D, E2, F2, G, R> {
        R apply(A a, B2 b, C2 c, D d, E2 e, F2 f, G g);
    }

    interface F8<A, B2, C2, D, E2, F2, G, H, R> {
        R apply(A a, B2 b, C2 c, D d, E2 e, F2 f, G g, H h);
    }

    static <B, C, T1, T2, T3> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2,
            StreamCodec<? super B, T3> c3, Function<C, T3> g3, F3<T1, T2, T3, C> f) {
        return of((buf, v) -> {
            enc(c1, buf, g1.apply(v));
            enc(c2, buf, g2.apply(v));
            enc(c3, buf, g3.apply(v));
        }, buf -> {
            T1 a = dec(c1, buf);
            T2 b = dec(c2, buf);
            T3 c = dec(c3, buf);
            return f.apply(a, b, c);
        });
    }

    static <B, C, T1, T2, T3, T4> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2,
            StreamCodec<? super B, T3> c3, Function<C, T3> g3, StreamCodec<? super B, T4> c4, Function<C, T4> g4, F4<T1, T2, T3, T4, C> f) {
        return of((buf, v) -> {
            enc(c1, buf, g1.apply(v));
            enc(c2, buf, g2.apply(v));
            enc(c3, buf, g3.apply(v));
            enc(c4, buf, g4.apply(v));
        }, buf -> {
            T1 a = dec(c1, buf);
            T2 b = dec(c2, buf);
            T3 c = dec(c3, buf);
            T4 d = dec(c4, buf);
            return f.apply(a, b, c, d);
        });
    }

    static <B, C, T1, T2, T3, T4, T5> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2,
            StreamCodec<? super B, T3> c3, Function<C, T3> g3, StreamCodec<? super B, T4> c4, Function<C, T4> g4, StreamCodec<? super B, T5> c5, Function<C, T5> g5,
            F5<T1, T2, T3, T4, T5, C> f) {
        return of((buf, v) -> {
            enc(c1, buf, g1.apply(v));
            enc(c2, buf, g2.apply(v));
            enc(c3, buf, g3.apply(v));
            enc(c4, buf, g4.apply(v));
            enc(c5, buf, g5.apply(v));
        }, buf -> {
            T1 a = dec(c1, buf);
            T2 b = dec(c2, buf);
            T3 c = dec(c3, buf);
            T4 d = dec(c4, buf);
            T5 e = dec(c5, buf);
            return f.apply(a, b, c, d, e);
        });
    }

    static <B, C, T1, T2, T3, T4, T5, T6> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2,
            Function<C, T2> g2, StreamCodec<? super B, T3> c3, Function<C, T3> g3, StreamCodec<? super B, T4> c4, Function<C, T4> g4, StreamCodec<? super B, T5> c5,
            Function<C, T5> g5, StreamCodec<? super B, T6> c6, Function<C, T6> g6, F6<T1, T2, T3, T4, T5, T6, C> f) {
        return of((buf, v) -> {
            enc(c1, buf, g1.apply(v));
            enc(c2, buf, g2.apply(v));
            enc(c3, buf, g3.apply(v));
            enc(c4, buf, g4.apply(v));
            enc(c5, buf, g5.apply(v));
            enc(c6, buf, g6.apply(v));
        }, buf -> {
            T1 a = dec(c1, buf);
            T2 b = dec(c2, buf);
            T3 c = dec(c3, buf);
            T4 d = dec(c4, buf);
            T5 e = dec(c5, buf);
            T6 g = dec(c6, buf);
            return f.apply(a, b, c, d, e, g);
        });
    }

    static <B, C, T1, T2, T3, T4, T5, T6, T7> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2,
            Function<C, T2> g2, StreamCodec<? super B, T3> c3, Function<C, T3> g3, StreamCodec<? super B, T4> c4, Function<C, T4> g4, StreamCodec<? super B, T5> c5,
            Function<C, T5> g5, StreamCodec<? super B, T6> c6, Function<C, T6> g6, StreamCodec<? super B, T7> c7, Function<C, T7> g7,
            F7<T1, T2, T3, T4, T5, T6, T7, C> f) {
        return of((buf, v) -> {
            enc(c1, buf, g1.apply(v));
            enc(c2, buf, g2.apply(v));
            enc(c3, buf, g3.apply(v));
            enc(c4, buf, g4.apply(v));
            enc(c5, buf, g5.apply(v));
            enc(c6, buf, g6.apply(v));
            enc(c7, buf, g7.apply(v));
        }, buf -> {
            T1 a = dec(c1, buf);
            T2 b = dec(c2, buf);
            T3 c = dec(c3, buf);
            T4 d = dec(c4, buf);
            T5 e = dec(c5, buf);
            T6 g = dec(c6, buf);
            T7 h = dec(c7, buf);
            return f.apply(a, b, c, d, e, g, h);
        });
    }

    static <B, C, T1, T2, T3, T4, T5, T6, T7, T8> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2,
            Function<C, T2> g2, StreamCodec<? super B, T3> c3, Function<C, T3> g3, StreamCodec<? super B, T4> c4, Function<C, T4> g4, StreamCodec<? super B, T5> c5,
            Function<C, T5> g5, StreamCodec<? super B, T6> c6, Function<C, T6> g6, StreamCodec<? super B, T7> c7, Function<C, T7> g7, StreamCodec<? super B, T8> c8,
            Function<C, T8> g8, F8<T1, T2, T3, T4, T5, T6, T7, T8, C> f) {
        return of((buf, v) -> {
            enc(c1, buf, g1.apply(v));
            enc(c2, buf, g2.apply(v));
            enc(c3, buf, g3.apply(v));
            enc(c4, buf, g4.apply(v));
            enc(c5, buf, g5.apply(v));
            enc(c6, buf, g6.apply(v));
            enc(c7, buf, g7.apply(v));
            enc(c8, buf, g8.apply(v));
        }, buf -> {
            T1 a = dec(c1, buf);
            T2 b = dec(c2, buf);
            T3 c = dec(c3, buf);
            T4 d = dec(c4, buf);
            T5 e = dec(c5, buf);
            T6 g = dec(c6, buf);
            T7 h = dec(c7, buf);
            T8 i = dec(c8, buf);
            return f.apply(a, b, c, d, e, g, h, i);
        });
    }

    /** (unused marker: keeps Supplier imported for lazy codecs) */
    static <B, V> StreamCodec<B, V> lazy(Supplier<StreamCodec<B, V>> s) {
        return of((buf, v) -> s.get().encode(buf, v), buf -> s.get().decode(buf));
    }
}
