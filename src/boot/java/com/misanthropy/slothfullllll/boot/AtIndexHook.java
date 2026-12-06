package com.misanthropy.slothfullllll.boot;

import java.util.HashMap;
import java.util.Map;
import net.minecraftforge.accesstransformer.AccessTransformer;
import net.minecraftforge.accesstransformer.Target;
import net.minecraftforge.accesstransformer.TargetType;
import org.objectweb.asm.Type;

public final class AtIndexHook {
    private static volatile int version;
    private static volatile Object[] cache = new Object[3];

    private AtIndexHook() {
    }

    public static void bump() {
        version++;
    }

    public static boolean contains(Map<Target<?>, AccessTransformer> all, Type type) {
        return index(all).containsKey(type);
    }

    public static Map<TargetType, Map<String, AccessTransformer>> forTarget(Map<Target<?>, AccessTransformer> all, Type type) {
        Map<TargetType, Map<String, AccessTransformer>> found = index(all).get(type);
        Map<TargetType, Map<String, AccessTransformer>> out = new HashMap<>();
        if (found != null) {
            found.forEach((k, v) -> out.put(k, new HashMap<>(v)));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<Type, Map<TargetType, Map<String, AccessTransformer>>> index(Map<Target<?>, AccessTransformer> all) {
        Object[] c = cache;
        int v = version;
        if (c[0] == all && c[1] != null && (int) c[1] == v) {
            return (Map<Type, Map<TargetType, Map<String, AccessTransformer>>>) c[2];
        }
        synchronized (AtIndexHook.class) {
            Map<Type, Map<TargetType, Map<String, AccessTransformer>>> index = new HashMap<>();
            for (Map.Entry<Target<?>, AccessTransformer> e : all.entrySet()) {
                Target<?> target = e.getValue().getTarget();
                index.computeIfAbsent(e.getKey().getASMType(), k -> new HashMap<>())
                        .computeIfAbsent(target.getType(), k -> new HashMap<>())
                        .put(target.targetName(), e.getValue());
            }
            cache = new Object[]{all, v, index};
            return index;
        }
    }
}
