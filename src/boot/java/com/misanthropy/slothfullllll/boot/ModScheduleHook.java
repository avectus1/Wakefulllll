package com.misanthropy.slothfullllll.boot;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class ModScheduleHook {
    private static final Logger LOGGER = LogManager.getLogger("Slothfullllll");
    private static final int MAGIC = 0x534C4F54;
    private static final int FORMAT = 1;
    private static final int LIMIT = 1_000_000;
    private static final Path FILE = Path.of(".slothfullllll", "mod-timings.bin").toAbsolutePath();
    private static final Map<String, Long> PREVIOUS = load();
    private static final Map<String, Long> CURRENT = new ConcurrentHashMap<>();
    private static final AtomicBoolean SAVING = new AtomicBoolean();
    private static String lastStage;
    private static long lastStart;

    private ModScheduleHook() {
    }

    public static List<ModContainer> orderForStage(List<ModContainer> mods, Executor executor) {
        if (!(executor instanceof ForkJoinPool) || mods.isEmpty()) {
            return mods;
        }
        String stage = mods.get(0).getCurrentState().name();
        long now = System.nanoTime();
        if (lastStage != null) {
            LOGGER.info("Mod stage {} took {} ms", lastStage, TimeUnit.NANOSECONDS.toMillis(now - lastStart));
        }
        lastStage = stage;
        lastStart = now;
        if (PREVIOUS.isEmpty() || mods.size() < 2) {
            return mods;
        }
        try {
            Map<String, Integer> levels = levels(mods);
            Map<String, Long> costs = new HashMap<>();
            for (ModContainer mod : mods) {
                Long cost = PREVIOUS.get(stage + ':' + mod.getModId());
                costs.put(mod.getModId(), cost == null ? Long.MAX_VALUE : cost);
            }
            List<ModContainer> ordered = new ArrayList<>(mods);
            ordered.sort((a, b) -> {
                int byLevel = Integer.compare(levels.get(a.getModId()), levels.get(b.getModId()));
                return byLevel != 0 ? byLevel : Long.compare(costs.get(b.getModId()), costs.get(a.getModId()));
            });
            return ordered;
        } catch (RuntimeException e) {
            LOGGER.warn("Could not order mods for stage {}, loading in the normal order instead..", stage, e);
            return mods;
        }
    }

    public static Runnable timed(ModContainer mod, Executor executor, Runnable task) {
        if (!(executor instanceof ForkJoinPool)) {
            return task;
        }
        if (SAVING.compareAndSet(false, true)) {
            Runtime.getRuntime().addShutdownHook(new Thread(ModScheduleHook::persist, "Slothfullllll-ModTimings"));
        }
        String key = mod.getCurrentState().name() + ':' + mod.getModId();
        return () -> {
            long start = System.nanoTime();
            try {
                task.run();
            } finally {
                CURRENT.merge(key, System.nanoTime() - start, Math::max);
            }
        };
    }

    private static Map<String, Integer> levels(List<ModContainer> mods) {
        Map<String, ModContainer> byId = new HashMap<>();
        for (ModContainer mod : mods) {
            byId.put(mod.getModId(), mod);
        }
        Map<String, Integer> levels = new HashMap<>();
        Set<String> path = new HashSet<>();
        for (String id : byId.keySet()) {
            level(id, byId, levels, path);
        }
        return levels;
    }

    private static int level(String id, Map<String, ModContainer> byId, Map<String, Integer> levels, Set<String> path) {
        Integer known = levels.get(id);
        if (known != null) {
            return known;
        }
        if (!path.add(id)) {
            return 0;
        }
        int level = 0;
        for (IModInfo.ModVersion dependency : byId.get(id).getModInfo().getDependencies()) {
            String dependencyId = dependency.getModId();
            if (!dependencyId.equals(id) && byId.containsKey(dependencyId)) {
                level = Math.max(level, level(dependencyId, byId, levels, path) + 1);
            }
        }
        path.remove(id);
        levels.put(id, level);
        return level;
    }

    private static Map<String, Long> load() {
        Map<String, Long> values = new HashMap<>();
        if (!Files.isRegularFile(FILE)) {
            return values;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(FILE)))) {
            int count = in.readInt() == MAGIC && in.readInt() == FORMAT ? in.readInt() : -1;
            if (count < 0 || count > LIMIT) {
                return values;
            }
            for (int i = 0; i < count; i++) {
                values.put(in.readUTF(), in.readLong());
            }
        } catch (IOException | RuntimeException e) {
            values.clear();
        }
        return values;
    }

    private static void persist() {
        if (CURRENT.isEmpty()) {
            return;
        }
        Map<String, Long> merged = new HashMap<>(PREVIOUS);
        CURRENT.forEach((key, value) -> merged.merge(key, value, (old, now) -> old / 2 + now / 2));
        Path temp = FILE.resolveSibling("mod-timings.tmp");
        try {
            Files.createDirectories(FILE.getParent());
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
                out.writeInt(MAGIC);
                out.writeInt(FORMAT);
                out.writeInt(merged.size());
                for (Map.Entry<String, Long> entry : merged.entrySet()) {
                    out.writeUTF(entry.getKey());
                    out.writeLong(entry.getValue());
                }
            }
            Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOGGER.warn("Could not write {}", FILE, e);
        }
    }
}
