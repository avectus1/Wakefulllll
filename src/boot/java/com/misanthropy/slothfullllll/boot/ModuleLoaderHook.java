package com.misanthropy.slothfullllll.boot;

import java.util.function.BooleanSupplier;

public final class ModuleLoaderHook {
    private static final long INTERVAL = 40_000_000L;

    public static volatile BooleanSupplier pump;
    public static volatile Thread main;
    private static boolean active;
    private static long next;

    private ModuleLoaderHook() {
    }

    public static void tick(Object loader) {
        if (Thread.currentThread() != main || active || System.nanoTime() - next < 0L) {
            return;
        }
        active = true;
        try {
            BooleanSupplier supplier = pump;
            if (supplier == null || !supplier.getAsBoolean()) {
                main = null;
            }
        } catch (Throwable t) {
            main = null;
        } finally {
            active = false;
            next = System.nanoTime() + INTERVAL;
        }
    }
}
