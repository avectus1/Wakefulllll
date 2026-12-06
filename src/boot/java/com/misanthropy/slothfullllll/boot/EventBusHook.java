package com.misanthropy.slothfullllll.boot;

public final class EventBusHook {
    private EventBusHook() {
    }

    // every new bus grows every listener list by one slot, rounding up keeps that from copying all lists per bus
    public static int round(int max) {
        return max <= 2 ? max : Integer.highestOneBit(max - 1) << 1;
    }
}
