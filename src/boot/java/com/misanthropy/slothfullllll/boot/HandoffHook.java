package com.misanthropy.slothfullllll.boot;

public final class HandoffHook {
    public static volatile Runnable stop;

    private HandoffHook() {
    }

    public static void handoff(Object ignored) {
        Runnable runnable = stop;
        if (runnable != null) {
            runnable.run();
        }
    }
}
