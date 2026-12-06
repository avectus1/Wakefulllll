package com.misanthropy.slothfullllll.boot;

import java.lang.invoke.MethodHandle;
import java.util.function.BooleanSupplier;

public final class ModuleLoaderHook {
    private static final long INTERVAL = 40_000_000L;

    public static volatile MethodHandle patcher;
    public static volatile BooleanSupplier pump;
    public static volatile Thread main;
    private static boolean active;
    private static long next;

    private ModuleLoaderHook() {
    }

    public static Object patch(Object loader, byte[] bytes, String name) {
        MethodHandle handle = patcher;
        if (handle == null || !name.startsWith("net.minecraftforge.fml.Mod")) {
            return null;
        }
        try {
            return (byte[]) handle.invoke(loader, bytes, name);
        } catch (Throwable t) {
            return null;
        }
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
