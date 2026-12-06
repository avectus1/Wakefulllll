package com.misanthropy.slothfullllll.boot;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

public final class ClassScanHook {
    private ClassScanHook() {
    }

    public static ExecutorService executor(ThreadFactory factory) {
        int threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
        return threads == 1 ? Executors.newSingleThreadExecutor(factory) : Executors.newFixedThreadPool(threads, factory);
    }

    public static List<Object> sync(List<Object> list) {
        return Collections.synchronizedList(list);
    }
}
