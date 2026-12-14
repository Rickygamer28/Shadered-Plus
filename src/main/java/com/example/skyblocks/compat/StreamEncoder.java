package com.example.skyblocks.compat;

@FunctionalInterface
public interface StreamEncoder<B, V> {
    void encode(B buf, V value);
}
