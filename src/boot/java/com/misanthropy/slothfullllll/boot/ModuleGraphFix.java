package com.misanthropy.slothfullllll.boot;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.lang.module.ResolvedModule;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

final class ModuleGraphFix {
    private static final String HOOK = "java/lang/module/SlothfullllllResolverHook";
    private static final String TEMPLATE = "com/misanthropy/slothfullllll/boot/ResolverHook";
    private static final String AGENT = "com.misanthropy.slothfullllll.boot.SlothAgent";
    private static final String COPY = "java/lang/module/SlothfullllllResolver";
    private static final String RESOLVE_AND_BIND = "(Ljava/lang/module/ModuleFinder;Ljava/util/List;Ljava/lang/module/ModuleFinder;Ljava/util/Collection;)Ljava/lang/module/Configuration;";
    private static MethodHandle newResolver;
    private static MethodHandle resolve;
    private static MethodHandle bind;
    private static MethodHandle finish;
    private static MethodHandle targetPlatform;
    private static long parentsAt;
    private static long graphAt;
    private static long modulesAt;
    private static long nameToModuleAt;
    private static long targetPlatformAt;

    private ModuleGraphFix() {
    }

    static void apply() throws Throwable {
        long start = System.nanoTime();
        if (!"retransform".equals(System.getProperty("slothfullllll.moduleGraph")) && copy()) {
            SlothfullllllService.LOGGER.info("Module graph speedup ready in {} ms", (System.nanoTime() - start) / 1_000_000);
            return;
        }
        retransform(start);
    }

    private static boolean copy() {
        try {
            Class<?> resolver = Class.forName("java.lang.module.Resolver", false, null);
            Set<String> fields = new HashSet<>();
            for (Field field : Configuration.class.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    fields.add(field.getName());
                }
            }
            if (!fields.equals(Set.of("parents", "graph", "modules", "nameToModule", "targetPlatform", "allConfigurations"))) {
                return false;
            }
            Class<?> copy;
            try {
                copy = Class.forName(COPY.replace('/', '.'), false, null);
            } catch (ClassNotFoundException e) {
                byte[] bytes;
                try (InputStream in = Object.class.getResourceAsStream("/java/lang/module/Resolver.class")) {
                    if (in == null) {
                        return false;
                    }
                    bytes = in.readAllBytes();
                }
                byte[] patched = patch(bytes);
                if (patched == null) {
                    return false;
                }
                try {
                    Class.forName(HOOK.replace('/', '.'), false, null);
                } catch (ClassNotFoundException missing) {
                    implLookup().in(resolver).defineClass(hookBytes());
                }
                ClassWriter writer = new ClassWriter(0);
                new ClassReader(patched).accept(new ClassRemapper(writer, new SimpleRemapper("java/lang/module/Resolver", COPY)), 0);
                copy = implLookup().in(resolver).defineClass(writer.toByteArray());
            }
            MethodHandles.Lookup lookup = implLookup();
            newResolver = lookup.findConstructor(copy, MethodType.methodType(void.class, ModuleFinder.class, List.class, ModuleFinder.class, PrintStream.class));
            resolve = lookup.findVirtual(copy, "resolve", MethodType.methodType(copy, Collection.class));
            bind = lookup.findVirtual(copy, "bind", MethodType.methodType(copy));
            finish = lookup.findVirtual(copy, "finish", MethodType.methodType(Map.class, Configuration.class));
            targetPlatform = lookup.findVirtual(copy, "targetPlatform", MethodType.methodType(String.class));
            parentsAt = Unsafes.offset(Configuration.class, "parents");
            graphAt = Unsafes.offset(Configuration.class, "graph");
            modulesAt = Unsafes.offset(Configuration.class, "modules");
            nameToModuleAt = Unsafes.offset(Configuration.class, "nameToModule");
            targetPlatformAt = Unsafes.offset(Configuration.class, "targetPlatform");
            Class<?> handler = Class.forName("cpw.mods.modlauncher.ModuleLayerHandler", false, SlothfullllllService.class.getClassLoader());
            String hook = LoaderPatches.hook(handler, "ConfigurationHook");
            MethodHandle fast = MethodHandles.lookup().findStatic(ModuleGraphFix.class, "fast",
                    MethodType.methodType(Configuration.class, ModuleFinder.class, List.class, ModuleFinder.class, Collection.class));
            Class.forName(hook.replace('/', '.'), false, handler.getClassLoader()).getField("fast").set(null, fast);
            return LoaderPatches.install(handler, "Module graph speedup", bytes -> callSite(bytes, hook));
        } catch (Throwable t) {
            SlothfullllllService.LOGGER.warn("Module graph speedup could not use its own resolver, patching the JDK one instead..", t);
            return false;
        }
    }

    static byte[] callSite(byte[] bytes, String hook) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int count = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.equals("java/lang/module/Configuration")
                        && call.name.equals("resolveAndBind") && call.desc.equals(RESOLVE_AND_BIND)) {
                    call.owner = hook;
                    call.itf = false;
                    count++;
                }
            }
        }
        if (count != 1) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    @SuppressWarnings("unchecked")
    static Configuration fast(ModuleFinder before, List<Configuration> parents, ModuleFinder after, Collection<String> roots) throws Throwable {
        Objects.requireNonNull(before);
        Objects.requireNonNull(after);
        Objects.requireNonNull(roots);
        long start = System.nanoTime();
        List<Configuration> parentList = new ArrayList<>(parents);
        if (parentList.isEmpty()) {
            throw new IllegalArgumentException("no parent configurations");
        }
        Object resolver = newResolver.invoke(before, parentList, after, (PrintStream) null);
        resolver = resolve.invoke(resolver, roots);
        resolver = bind.invoke(resolver);
        Configuration cf = (Configuration) Unsafes.UNSAFE.allocateInstance(Configuration.class);
        Map<ResolvedModule, Set<ResolvedModule>> graph = (Map<ResolvedModule, Set<ResolvedModule>>) finish.invoke(resolver, cf);
        Map.Entry<String, ResolvedModule>[] names = (Map.Entry<String, ResolvedModule>[]) new Map.Entry[graph.size()];
        ResolvedModule[] modules = new ResolvedModule[graph.size()];
        int i = 0;
        for (ResolvedModule module : graph.keySet()) {
            modules[i] = module;
            names[i] = Map.entry(module.name(), module);
            i++;
        }
        Unsafes.UNSAFE.putObject(cf, parentsAt, List.copyOf(parentList));
        Unsafes.UNSAFE.putObject(cf, graphAt, graph);
        Unsafes.UNSAFE.putObject(cf, modulesAt, Set.of(modules));
        Unsafes.UNSAFE.putObject(cf, nameToModuleAt, Map.ofEntries(names));
        Unsafes.UNSAFE.putObject(cf, targetPlatformAt, (String) targetPlatform.invoke(resolver));
        Unsafes.UNSAFE.storeFence();
        if (Boolean.getBoolean("slothfullllll.checkModuleGraph")) {
            long middle = System.nanoTime();
            Configuration slow = Configuration.resolveAndBind(before, parents, after, roots);
            long end = System.nanoTime();
            String difference = difference(cf, slow);
            SlothfullllllService.LOGGER.info("Module graph check: {}, {} modules, {} ms here, {} ms in the JDK", difference == null ? "identical" : "DIFFERENT " + difference,
                    cf.modules().size(), (middle - start) / 1_000_000, (end - middle) / 1_000_000);
            if (difference != null) {
                return slow;
            }
        }
        return cf;
    }

    private static String difference(Configuration fast, Configuration slow) {
        if (!fast.parents().equals(slow.parents())) {
            return "parents";
        }
        Map<String, Set<String>> left = reads(fast);
        Map<String, Set<String>> right = reads(slow);
        if (!left.keySet().equals(right.keySet())) {
            return "module names";
        }
        for (Map.Entry<String, Set<String>> entry : left.entrySet()) {
            if (!entry.getValue().equals(right.get(entry.getKey()))) {
                return "reads of " + entry.getKey();
            }
        }
        for (ResolvedModule module : slow.modules()) {
            if (fast.findModule(module.name()).isEmpty()) {
                return "lookup of " + module.name();
            }
        }
        return null;
    }

    private static Map<String, Set<String>> reads(Configuration cf) {
        Map<String, Set<String>> reads = new HashMap<>();
        for (ResolvedModule module : cf.modules()) {
            Set<String> names = new HashSet<>();
            for (ResolvedModule other : module.reads()) {
                if (other == module) {
                    continue;
                }
                names.add(other.name() + (other.configuration() == cf ? "" : "@" + System.identityHashCode(other.configuration())));
            }
            reads.put(module.name() + "|" + module.reference().descriptor().isAutomatic() + "|" + module.reference().location().orElse(null), names);
        }
        return reads;
    }

    private static void retransform(long start) throws Throwable {
        Class<?> resolver = Class.forName("java.lang.module.Resolver", false, null);
        Instrumentation instrumentation = instrumentation();
        if (!instrumentation.isRetransformClassesSupported()) {
            SlothfullllllService.LOGGER.info("Module graph speedup skipped, this JVM cannot retransform classes");
            return;
        }
        try {
            Class.forName(HOOK.replace('/', '.'), false, null);
        } catch (ClassNotFoundException e) {
            implLookup().in(resolver).defineClass(hookBytes());
        }
        boolean[] patched = new boolean[1];
        ClassFileTransformer transformer = new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
                if (redefined != resolver) {
                    return null;
                }
                try {
                    byte[] out = patch(bytes);
                    patched[0] = out != null;
                    return out;
                } catch (Throwable t) {
                    SlothfullllllService.LOGGER.warn("Could not patch Resolver#makeGraph", t);
                    return null;
                }
            }
        };
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(resolver);
        } finally {
            instrumentation.removeTransformer(transformer);
        }
        if (patched[0]) {
            SlothfullllllService.LOGGER.info("Module graph speedup installed in {} ms", (System.nanoTime() - start) / 1_000_000);
        } else {
            SlothfullllllService.LOGGER.info("Module graph speedup skipped, Resolver#makeGraph does not have the expected shape");
        }
    }

    static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("makeGraph")) {
                continue;
            }
            List<MethodInsnNode> calls = new ArrayList<>();
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && call.owner.equals("java/util/Map") && call.name.equals("values")) {
                    calls.add(call);
                }
            }
            if (calls.size() != 3) {
                return null;
            }
            MethodInsnNode closure = calls.get(2);
            if (!(closure.getNext() instanceof MethodInsnNode next) || !next.name.equals("iterator")) {
                return null;
            }
            method.instructions.set(closure, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "nonAutomaticReads", "(Ljava/util/Map;)Ljava/util/Collection;", false));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }

    private static byte[] hookBytes() throws IOException {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(read("ResolverHook.class")).accept(new ClassRemapper(writer, new SimpleRemapper(TEMPLATE, HOOK)), 0);
        return writer.toByteArray();
    }

    static Instrumentation instrumentation() throws Throwable {
        ClassLoader system = ClassLoader.getSystemClassLoader();
        Class<?> agent;
        try {
            agent = Class.forName(AGENT, true, system);
        } catch (ClassNotFoundException e) {
            byte[] bytes = read("SlothAgent.class");
            MethodHandle define = implLookup().findVirtual(ClassLoader.class, "defineClass",
                    MethodType.methodType(Class.class, String.class, byte[].class, int.class, int.class));
            agent = (Class<?>) define.invoke(system, AGENT, bytes, 0, bytes.length);
        }
        Field field = agent.getField("instrumentation");
        if (field.get(null) == null) {
            Path jar = Files.createTempFile("slothfullllll-agent", ".jar");
            try {
                Manifest manifest = new Manifest();
                Attributes attributes = manifest.getMainAttributes();
                attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
                attributes.putValue("Launcher-Agent-Class", AGENT);
                attributes.putValue("Can-Redefine-Classes", "true");
                attributes.putValue("Can-Retransform-Classes", "true");
                new JarOutputStream(Files.newOutputStream(jar), manifest).close();
                MethodHandle load = implLookup().findStatic(Class.forName("sun.instrument.InstrumentationImpl", false, null), "loadAgent",
                        MethodType.methodType(void.class, String.class));
                load.invoke(jar.toString());
            } finally {
                try {
                    Files.deleteIfExists(jar);
                } catch (IOException e) {
                    jar.toFile().deleteOnExit();
                }
            }
        }
        Instrumentation instrumentation = (Instrumentation) field.get(null);
        if (instrumentation == null) {
            throw new IllegalStateException("The agent did not receive an Instrumentation instance");
        }
        return instrumentation;
    }

    static MethodHandles.Lookup implLookup() throws NoSuchFieldException {
        return (MethodHandles.Lookup) Unsafes.getStatic(MethodHandles.Lookup.class, "IMPL_LOOKUP");
    }

    private static byte[] read(String name) throws IOException {
        try (InputStream in = ModuleGraphFix.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IOException("Missing " + name);
            }
            return in.readAllBytes();
        }
    }
}
