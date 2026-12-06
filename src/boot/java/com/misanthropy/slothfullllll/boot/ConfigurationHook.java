package com.misanthropy.slothfullllll.boot;

import java.lang.invoke.MethodHandle;
import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.util.Collection;
import java.util.List;

public final class ConfigurationHook {
    public static volatile MethodHandle fast;

    private ConfigurationHook() {
    }

    public static Configuration resolveAndBind(ModuleFinder before, List<Configuration> parents, ModuleFinder after, Collection<String> roots) {
        MethodHandle handle = fast;
        if (handle != null) {
            try {
                return (Configuration) handle.invoke(before, parents, after, roots);
            } catch (Throwable t) {
                fast = null;
                System.err.println("Slothfullllll: module graph speedup failed, modules resolve the normal way instead: " + t);
            }
        }
        return Configuration.resolveAndBind(before, parents, after, roots);
    }
}
