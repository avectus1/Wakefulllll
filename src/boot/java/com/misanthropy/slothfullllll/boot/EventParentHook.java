package com.misanthropy.slothfullllll.boot;

import java.util.concurrent.ConcurrentHashMap;

public final class EventParentHook {
    private static final int LIMIT = 16384;
    private static final ConcurrentHashMap<String, Class<?>> CLASSES = new ConcurrentHashMap<>();
    private static volatile ClassLoader owner;

    private EventParentHook() {
    }

    public static Class<?> load(ClassLoader loader, String name) throws ClassNotFoundException {
        ClassLoader current = owner;
        if (current == null) {
            current = claim(loader);
        }
        if (current != loader) {
            return loader.loadClass(name);
        }
        Class<?> cached = CLASSES.get(name);
        if (cached != null) {
            return cached;
        }
        Class<?> loaded = loader.loadClass(name);
        if (CLASSES.size() < LIMIT) {
            CLASSES.putIfAbsent(name, loaded);
        }
        return loaded;
    }

    private static synchronized ClassLoader claim(ClassLoader loader) {
        if (owner == null) {
            owner = loader;
        }
        return owner;
    }
}
