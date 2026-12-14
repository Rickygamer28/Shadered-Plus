package com.example.skyblocks.compat;

@FunctionalInterface
public interface IPayloadHandler<T> {
    void handle(T payload, IPayloadContext context);
}
