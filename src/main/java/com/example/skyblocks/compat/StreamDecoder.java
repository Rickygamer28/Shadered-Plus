package com.example.skyblocks.compat;

@FunctionalInterface
public interface StreamDecoder<B, V> {
    V decode(B buf);
}
