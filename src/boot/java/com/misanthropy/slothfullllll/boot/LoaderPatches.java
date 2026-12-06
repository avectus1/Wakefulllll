package com.misanthropy.slothfullllll.boot;

import java.io.IOException;
import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.security.ProtectionDomain;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

final class LoaderPatches {
    private static final String TEMPLATE_PACKAGE = "com/misanthropy/slothfullllll/boot/";
    private static final String PROVIDER = "cpw/mods/niofs/union/UnionFileSystemProvider";
    private static final String UNION_FS = "cpw/mods/niofs/union/UnionFileSystem";
    private static final String PROCESSOR = "org/spongepowered/asm/mixin/transformer/MixinProcessor";

    private LoaderPatches() {
    }

    static void jarPackages() throws Throwable {
        Class<?> jar = load("cpw.mods.jarhandling.impl.Jar");
        String hook = hook(jar, "PackagesHook");
        install(jar, "Jar package listing", bytes -> prologue(bytes, "getPackages", "()Ljava/util/Set;", hook, "prime"));
    }

    static void unionFsOpen() throws Throwable {
        Class<?> provider = load(PROVIDER.replace('/', '.'));
        String hook = hook(provider, "UnionFsHook");
        install(provider, "Unlocked union file system open", bytes -> provider(bytes, hook));
    }

    static void parallelModScan() throws Throwable {
        Class<?> locator = load("net.minecraftforge.fml.loading.moddiscovery.AbstractJarFileModLocator");
        String hook = hook(locator, "ModScanHook");
        install(locator, "Parallel mod scan", bytes -> locator(bytes, hook));
    }

    static void parallelClassScan() throws Throwable {
        Class<?> handler = load("net.minecraftforge.fml.loading.moddiscovery.BackgroundScanHandler");
        String hook = hook(handler, "ClassScanHook");
        install(handler, "Parallel class scan", bytes -> scanHandler(bytes, hook));
    }

    static void jarReads() throws Throwable {
        Class<?> jar = load("cpw.mods.jarhandling.impl.Jar");
        Class<?> provider = load("cpw.mods.jarhandling.impl.Jar$JarModuleDataProvider");
        String hook = hook(jar, "JarHook");
        // the jar package listing patch already retransforms Jar, so both go into one install
        boolean packages = Config.enabled("jar_packages");
        String packagesHook = packages ? hook(jar, "PackagesHook") : null;
        install(jar, "Unsigned jar verify shortcut", bytes -> {
            byte[] out = packages ? prologue(bytes, "getPackages", "()Ljava/util/Set;", packagesHook, "prime") : bytes;
            return guard(out == null ? bytes : out, "verifyPath", "(Ljava/nio/file/Path;)Lcpw/mods/jarhandling/SecureJar$Status;",
                    hook, "status", "(Lcpw/mods/jarhandling/SecureJar;Ljava/nio/file/Path;)Ljava/lang/Object;", "cpw/mods/jarhandling/SecureJar$Status");
        });
        install(provider, "Direct jar class reads", bytes -> delegate(bytes, "open", "(Ljava/lang/String;)Ljava/util/Optional;",
                "cpw/mods/jarhandling/impl/Jar$JarModuleDataProvider", "jar", "Lcpw/mods/jarhandling/impl/Jar;",
                hook, "open", "(Lcpw/mods/jarhandling/SecureJar;Ljava/lang/String;)Ljava/util/Optional;"));
    }

    static void eventBusGrowth() throws Throwable {
        Class<?> list = load("net.minecraftforge.eventbus.ListenerList");
        String hook = hook(list, "EventBusHook");
        install(list, "Event listener list growth", bytes -> rewrite(bytes, "resize", "(I)V", mv -> new MethodVisitor(Opcodes.ASM9, mv) {
            @Override
            public void visitCode() {
                super.visitCode();
                super.visitVarInsn(Opcodes.ILOAD, 0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "round", "(I)I", false);
                super.visitVarInsn(Opcodes.ISTORE, 0);
            }
        }));
    }

    static void eventBusUnregister() throws Throwable {
        Class<?> inst = load("net.minecraftforge.eventbus.ListenerList$ListenerListInst");
        install(inst, "Event listener unregister", LoaderPatches::unregisterLoop);
    }

    static void eventBusParentCache() throws Throwable {
        Class<?> transformer = load("net.minecraftforge.eventbus.EventSubclassTransformer");
        String hook = hook(transformer, "EventParentHook");
        install(transformer, "Event parent class cache", bytes -> parentLoads(bytes, hook));
    }

    static void classLoaderHooks(boolean stages, boolean pump) throws Throwable {
        Class<?> loader = load("cpw.mods.cl.ModuleClassLoader");
        String hook = hook(loader, "ModuleLoaderHook");
        boolean pumping = pump && armPump();
        if (!stages && !pumping) {
            return;
        }
        boolean installed = install(loader, "Class loader hooks", bytes -> loaderHooks(bytes, hook, stages, pumping));
        if (!installed) {
            return;
        }
        Class<?> copy = Class.forName(hook.replace('/', '.'), false, loader.getClassLoader());
        MethodHandles.Lookup lookup = ModuleGraphFix.implLookup();
        if (stages) {
            MethodHandle patcher = MethodHandles.lookup().findStatic(ModStagePatcher.class, "patch",
                    MethodType.methodType(byte[].class, Object.class, byte[].class, String.class));
            lookup.findStaticSetter(copy, "patcher", MethodHandle.class).invoke(patcher);
        }
        if (pumping) {
            lookup.findStaticSetter(copy, "pump", BooleanSupplier.class).invoke((BooleanSupplier) new EarlyWindowPump());
            lookup.findStaticSetter(copy, "main", Thread.class).invoke(Thread.currentThread());
        }
    }

    static byte[] loaderHooks(byte[] original, String hook, boolean stages, boolean pumping) {
        byte[] out = original;
        if (pumping) {
            out = prologue(out, "loadClass", "(Ljava/lang/String;Z)Ljava/lang/Class;", hook, "tick");
        }
        if (out != null && stages) {
            out = guard(out, "maybeTransformClassBytes", "([BLjava/lang/String;Ljava/lang/String;)[B",
                    hook, "patch", "(Ljava/lang/Object;[BLjava/lang/String;)Ljava/lang/Object;", "[B");
        }
        return out;
    }

    private static boolean armPump() throws Throwable {
        if (!"main".equals(Thread.currentThread().getName())) {
            SlothfullllllService.LOGGER.info("Early window pump left off, the loader is not starting on the main thread");
            return false;
        }
        Class<?> handler = load("net.minecraftforge.fml.loading.ImmediateWindowHandler");
        String hook = hook(handler, "HandoffHook");
        boolean installed = install(handler, "Early window pump stop", bytes ->
                prologue(bytes, "setupMinecraftWindow", "(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J", hook, "handoff"));
        if (installed) {
            Class<?> copy = Class.forName(hook.replace('/', '.'), false, handler.getClassLoader());
            ModuleGraphFix.implLookup().findStaticSetter(copy, "stop", Runnable.class).invoke((Runnable) EarlyWindowPump::stop);
        }
        return installed;
    }

    static void scanCache() throws Throwable {
        Class<?> scanner = load("net.minecraftforge.fml.loading.moddiscovery.Scanner");
        String hook = hook(scanner, "ScanCacheHook");
        int[] count = new int[1];
        install(scanner, "Mod scan cache", bytes -> {
            byte[] out = rewrite(bytes, "scan", "()Lnet/minecraftforge/forgespi/language/ModFileScanData;", mv -> new MethodVisitor(Opcodes.ASM9, mv) {
                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                    if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals("net/minecraftforge/fml/loading/moddiscovery/ModFile")
                            && name.equals("scanFile") && descriptor.equals("(Ljava/util/function/Consumer;)V")) {
                        count[0]++;
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "scanFile",
                                "(Lnet/minecraftforge/fml/loading/moddiscovery/ModFile;Ljava/util/function/Consumer;Lnet/minecraftforge/forgespi/language/ModFileScanData;)V", false);
                        return;
                    }
                    super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                }

                @Override
                public void visitMaxs(int maxStack, int maxLocals) {
                    super.visitMaxs(maxStack + 1, maxLocals);
                }
            });
            return count[0] == 1 ? out : null;
        });
    }

    static void accessTransformerIndex() throws Throwable {
        Class<?> list = load("net.minecraftforge.accesstransformer.parser.AccessTransformerList");
        String hook = hook(list, "AtIndexHook");
        install(list, "Access transformer index", bytes -> atList(bytes, hook));
    }

    static void mixinTargetIndex() throws Throwable {
        Class<?> processor = load(PROCESSOR.replace('/', '.'));
        Class<?> config = load("org.spongepowered.asm.mixin.transformer.MixinConfig");
        ModuleGraphFix.instrumentation().redefineModule(Object.class.getModule(), Set.of(), Map.of(),
                Map.of("java.util", Set.of(processor.getModule())), Set.of(), Map.of());
        String hook = hook(processor, "MixinIndexHook");
        if (install(config, "Mixin config change tracking", bytes -> mappingVersion(bytes, hook))) {
            install(processor, "Mixin target index", bytes -> configCandidates(bytes, hook));
        }
    }

    private static Class<?> load(String name) throws ClassNotFoundException {
        return Class.forName(name, false, SlothfullllllService.class.getClassLoader());
    }

    static String hook(Class<?> target, String template) throws Throwable {
        String name = target.getPackageName().replace('.', '/') + "/Slothfullllll" + template;
        try {
            Class.forName(name.replace('/', '.'), false, target.getClassLoader());
        } catch (ClassNotFoundException e) {
            ClassWriter writer = new ClassWriter(0);
            try (InputStream in = LoaderPatches.class.getResourceAsStream(template + ".class")) {
                if (in == null) {
                    throw new IOException("Missing " + template + ".class");
                }
                new ClassReader(in.readAllBytes()).accept(new ClassRemapper(writer, new SimpleRemapper(TEMPLATE_PACKAGE + template, name)), 0);
            }
            ModuleGraphFix.implLookup().in(target).defineClass(writer.toByteArray());
        }
        return name;
    }

    static boolean install(Class<?> target, String label, UnaryOperator<byte[]> patch) throws Throwable {
        Instrumentation instrumentation = ModuleGraphFix.instrumentation();
        if (!instrumentation.isRetransformClassesSupported()) {
            return false;
        }
        boolean[] patched = new boolean[1];
        ClassFileTransformer transformer = new ClassFileTransformer() {
            @Override
            public byte[] transform(Module module, ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
                if (redefined != target) {
                    return null;
                }
                try {
                    byte[] out = patch.apply(bytes);
                    patched[0] = out != null;
                    return out;
                } catch (Throwable t) {
                    SlothfullllllService.LOGGER.warn("Could not patch {}", target.getName(), t);
                    return null;
                }
            }
        };
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(target);
        } finally {
            instrumentation.removeTransformer(transformer);
        }
        SlothfullllllService.LOGGER.info(patched[0] ? "{} installed" : "{} left as is, {} does not have the expected shape", label, target.getName());
        return patched[0];
    }

    static byte[] prologue(byte[] original, String name, String desc, String hook, String call) {
        return rewrite(original, name, desc, mv -> new MethodVisitor(Opcodes.ASM9, mv) {
            @Override
            public void visitCode() {
                super.visitCode();
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, call, "(Ljava/lang/Object;)V", false);
            }

            @Override
            public void visitMaxs(int maxStack, int maxLocals) {
                super.visitMaxs(Math.max(maxStack, 1), maxLocals);
            }
        });
    }

    static byte[] parentLoads(byte[] original, String hook) {
        int[] count = new int[1];
        byte[] out = rewrite(original, "buildEvents", "(Lorg/objectweb/asm/tree/ClassNode;)Z", mv -> new MethodVisitor(Opcodes.ASM9, mv) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals("java/lang/ClassLoader") && name.equals("loadClass")
                        && descriptor.equals("(Ljava/lang/String;)Ljava/lang/Class;")) {
                    count[0]++;
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "load", "(Ljava/lang/ClassLoader;Ljava/lang/String;)Ljava/lang/Class;", false);
                    return;
                }
                super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
            }
        });
        return count[0] == 1 ? out : null;
    }

    static byte[] unregisterLoop(byte[] original) {
        String owner = "net/minecraftforge/eventbus/ListenerList$ListenerListInst";
        String list = "java/util/ArrayList";
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(reader, 0);
        int[] found = new int[4];
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if (name.equals("priorities") && descriptor.equals("L" + list + ";")) {
                    found[0]++;
                } else if (name.equals("writeLock") && descriptor.equals("Ljava/util/concurrent/Semaphore;")) {
                    found[1]++;
                }
                return super.visitField(access, name, descriptor, signature, value);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (name.equals("forceRebuild") && descriptor.equals("()V")) {
                    found[2]++;
                }
                if (!name.equals("unregister") || !descriptor.equals("(Lnet/minecraftforge/eventbus/api/IEventListener;)V")) {
                    return mv;
                }
                Label loop = new Label();
                Label next = new Label();
                Label done = new Label();
                mv.visitCode();
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitFieldInsn(Opcodes.GETFIELD, owner, "writeLock", "Ljava/util/concurrent/Semaphore;");
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/concurrent/Semaphore", "acquireUninterruptibly", "()V", false);
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitFieldInsn(Opcodes.GETFIELD, owner, "priorities", "L" + list + ";");
                mv.visitVarInsn(Opcodes.ASTORE, 2);
                mv.visitVarInsn(Opcodes.ALOAD, 2);
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, list, "size", "()I", false);
                mv.visitVarInsn(Opcodes.ISTORE, 3);
                mv.visitInsn(Opcodes.ICONST_0);
                mv.visitVarInsn(Opcodes.ISTORE, 4);
                mv.visitLabel(loop);
                mv.visitFrame(Opcodes.F_APPEND, 3, new Object[]{list, Opcodes.INTEGER, Opcodes.INTEGER}, 0, null);
                mv.visitVarInsn(Opcodes.ILOAD, 4);
                mv.visitVarInsn(Opcodes.ILOAD, 3);
                mv.visitJumpInsn(Opcodes.IF_ICMPGE, done);
                mv.visitVarInsn(Opcodes.ALOAD, 2);
                mv.visitVarInsn(Opcodes.ILOAD, 4);
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, list, "get", "(I)Ljava/lang/Object;", false);
                mv.visitTypeInsn(Opcodes.CHECKCAST, list);
                mv.visitVarInsn(Opcodes.ALOAD, 1);
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, list, "remove", "(Ljava/lang/Object;)Z", false);
                mv.visitJumpInsn(Opcodes.IFEQ, next);
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "forceRebuild", "()V", false);
                mv.visitLabel(next);
                mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                mv.visitIincInsn(4, 1);
                mv.visitJumpInsn(Opcodes.GOTO, loop);
                mv.visitLabel(done);
                mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitFieldInsn(Opcodes.GETFIELD, owner, "writeLock", "Ljava/util/concurrent/Semaphore;");
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/concurrent/Semaphore", "release", "()V", false);
                mv.visitInsn(Opcodes.RETURN);
                mv.visitMaxs(3, 5);
                mv.visitEnd();
                found[3]++;
                return null;
            }
        }, 0);
        return found[0] == 1 && found[1] == 1 && found[2] == 1 && found[3] == 1 ? writer.toByteArray() : null;
    }

    static byte[] configCandidates(byte[] original, String hook) {
        int[] count = new int[1];
        byte[] out = rewrite(original, "applyMixins",
                "(Lorg/spongepowered/asm/mixin/MixinEnvironment;Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;)Z",
                mv -> new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                        super.visitFieldInsn(opcode, owner, name, descriptor);
                        if (opcode == Opcodes.GETFIELD && owner.equals(PROCESSOR) && name.equals("configs")) {
                            count[0]++;
                            super.visitVarInsn(Opcodes.ALOAD, 2);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "candidates",
                                    "(Ljava/util/List;Ljava/lang/String;)Ljava/util/List;", false);
                        }
                    }

                    @Override
                    public void visitMaxs(int maxStack, int maxLocals) {
                        super.visitMaxs(maxStack + 1, maxLocals);
                    }
                });
        return count[0] == 2 ? out : null;
    }

    // returns the hook's answer early when it is not null, otherwise runs the original body
    static byte[] guard(byte[] original, String name, String desc, String hook, String call, String callDesc, String returnType) {
        Type[] args = Type.getArgumentTypes(callDesc);
        return rewrite(original, name, desc, mv -> new MethodVisitor(Opcodes.ASM9, mv) {
            @Override
            public void visitCode() {
                super.visitCode();
                for (int i = 0; i < args.length; i++) {
                    super.visitVarInsn(args[i].getOpcode(Opcodes.ILOAD), i);
                }
                Label miss = new Label();
                super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, call, callDesc, false);
                super.visitInsn(Opcodes.DUP);
                super.visitJumpInsn(Opcodes.IFNULL, miss);
                super.visitTypeInsn(Opcodes.CHECKCAST, returnType);
                super.visitInsn(Opcodes.ARETURN);
                super.visitLabel(miss);
                super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[]{"java/lang/Object"});
                super.visitInsn(Opcodes.POP);
            }

            @Override
            public void visitMaxs(int maxStack, int maxLocals) {
                super.visitMaxs(Math.max(maxStack, Math.max(2, args.length)), maxLocals);
            }
        });
    }

    // replaces the body with hook(this.field, args...)
    static byte[] delegate(byte[] original, String name, String desc, String owner, String field, String fieldDesc,
                           String hook, String call, String callDesc) {
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] found = new boolean[1];
        Type[] args = Type.getArgumentTypes(desc);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, n, d, signature, exceptions);
                if (!n.equals(name) || !d.equals(desc)) {
                    return mv;
                }
                found[0] = true;
                mv.visitCode();
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitFieldInsn(Opcodes.GETFIELD, owner, field, fieldDesc);
                int slot = 1;
                for (Type arg : args) {
                    mv.visitVarInsn(arg.getOpcode(Opcodes.ILOAD), slot);
                    slot += arg.getSize();
                }
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, hook, call, callDesc, false);
                mv.visitInsn(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN));
                mv.visitMaxs(slot + 1, slot);
                mv.visitEnd();
                return null;
            }
        }, 0);
        return found[0] ? writer.toByteArray() : null;
    }

    static byte[] scanHandler(byte[] original, String hook) {
        int[] count = new int[2];
        byte[] out = rewrite(original, "<init>", "(Ljava/util/List;)V", mv -> new MethodVisitor(Opcodes.ASM9, mv) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                if (opcode == Opcodes.INVOKESTATIC && owner.equals("java/util/concurrent/Executors") && name.equals("newSingleThreadExecutor")
                        && descriptor.equals("(Ljava/util/concurrent/ThreadFactory;)Ljava/util/concurrent/ExecutorService;")) {
                    count[0]++;
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "executor", descriptor, false);
                    return;
                }
                super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                if (opcode == Opcodes.PUTFIELD && descriptor.equals("Ljava/util/List;")
                        && (name.equals("scannedFiles") || name.equals("pendingFiles") || name.equals("allFiles"))) {
                    count[1]++;
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "sync", "(Ljava/util/List;)Ljava/util/List;", false);
                }
                super.visitFieldInsn(opcode, owner, name, descriptor);
            }
        });
        return count[0] == 1 && count[1] == 3 ? out : null;
    }

    static byte[] atList(byte[] original, String hook) {
        String owner = "net/minecraftforge/accesstransformer/parser/AccessTransformerList";
        String contains = "(Lorg/objectweb/asm/Type;)Z";
        String forTarget = "(Lorg/objectweb/asm/Type;)Ljava/util/Map;";
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(reader, 0);
        int[] found = new int[3];
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                boolean isContains = name.equals("containsClassTarget") && descriptor.equals(contains);
                if (isContains || (name.equals("getTransformersForTarget") && descriptor.equals(forTarget))) {
                    found[isContains ? 0 : 1]++;
                    mv.visitCode();
                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                    mv.visitFieldInsn(Opcodes.GETFIELD, owner, "accessTransformers", "Ljava/util/Map;");
                    mv.visitVarInsn(Opcodes.ALOAD, 1);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, hook, isContains ? "contains" : "forTarget",
                            "(Ljava/util/Map;Lorg/objectweb/asm/Type;)" + (isContains ? "Z" : "Ljava/util/Map;"), false);
                    mv.visitInsn(isContains ? Opcodes.IRETURN : Opcodes.ARETURN);
                    mv.visitMaxs(2, 2);
                    mv.visitEnd();
                    return null;
                }
                if (name.equals("loadFromPath") && descriptor.equals("(Ljava/nio/file/Path;Ljava/lang/String;)V")) {
                    return new MethodVisitor(Opcodes.ASM9, mv) {
                        @Override
                        public void visitInsn(int opcode) {
                            if (opcode == Opcodes.RETURN) {
                                found[2]++;
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "bump", "()V", false);
                            }
                            super.visitInsn(opcode);
                        }
                    };
                }
                return mv;
            }
        }, 0);
        return found[0] == 1 && found[1] == 1 && found[2] > 0 ? writer.toByteArray() : null;
    }

    static byte[] mappingVersion(byte[] original, String hook) {
        int[] count = new int[1];
        byte[] out = rewrite(original, "mixinsFor", "(Ljava/lang/String;)Ljava/util/List;",
                mv -> new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                        if (name.equals("put") && owner.equals("java/util/Map")) {
                            count[0]++;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "bump", "()V", false);
                        }
                        super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                    }
                });
        return count[0] == 1 ? out : null;
    }

    static byte[] locator(byte[] original, String hook) {
        int[] count = new int[1];
        byte[] out = rewrite(original, "scanMods", "()Ljava/util/List;", mv -> new MethodVisitor(Opcodes.ASM9, mv) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                if (opcode == Opcodes.INVOKEINTERFACE && owner.equals("java/util/stream/Stream") && name.equals("map")
                        && descriptor.equals("(Ljava/util/function/Function;)Ljava/util/stream/Stream;")) {
                    count[0]++;
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "map",
                            "(Ljava/util/stream/Stream;Ljava/util/function/Function;)Ljava/util/stream/Stream;", false);
                    return;
                }
                super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
            }
        });
        return count[0] == 1 ? out : null;
    }

    static byte[] provider(byte[] original, String hook) {
        String desc = "(Ljava/lang/String;Ljava/util/function/BiPredicate;[Ljava/nio/file/Path;)L" + UNION_FS + ";";
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] found = new boolean[1];
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!name.equals("newFileSystemInternal") || !descriptor.equals(desc)) {
                    return super.visitMethod(access, name, descriptor, signature, exceptions);
                }
                found[0] = true;
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                mv.visitCode();
                mv.visitVarInsn(Opcodes.ALOAD, 3);
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "normalize", "([Ljava/nio/file/Path;)[Ljava/nio/file/Path;", false);
                mv.visitVarInsn(Opcodes.ASTORE, 4);
                mv.visitTypeInsn(Opcodes.NEW, UNION_FS);
                mv.visitInsn(Opcodes.DUP);
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitVarInsn(Opcodes.ALOAD, 2);
                mv.visitVarInsn(Opcodes.ALOAD, 1);
                mv.visitVarInsn(Opcodes.ALOAD, 4);
                mv.visitMethodInsn(Opcodes.INVOKESPECIAL, UNION_FS, "<init>",
                        "(L" + PROVIDER + ";Ljava/util/function/BiPredicate;Ljava/lang/String;[Ljava/nio/file/Path;)V", false);
                mv.visitVarInsn(Opcodes.ASTORE, 5);
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitFieldInsn(Opcodes.GETFIELD, PROVIDER, "fileSystems", "Ljava/util/Map;");
                mv.visitVarInsn(Opcodes.ALOAD, 1);
                mv.visitVarInsn(Opcodes.ALOAD, 5);
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, hook, "register", "(Ljava/util/Map;Ljava/lang/String;Ljava/lang/Object;)V", false);
                mv.visitVarInsn(Opcodes.ALOAD, 5);
                mv.visitInsn(Opcodes.ARETURN);
                mv.visitMaxs(6, 6);
                mv.visitEnd();
                return null;
            }
        }, 0);
        return found[0] ? writer.toByteArray() : null;
    }

    static byte[] rewrite(byte[] original, String name, String desc, UnaryOperator<MethodVisitor> wrap) {
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] found = new boolean[1];
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, n, d, signature, exceptions);
                if (!n.equals(name) || !d.equals(desc)) {
                    return mv;
                }
                found[0] = true;
                return wrap.apply(mv);
            }
        }, 0);
        return found[0] ? writer.toByteArray() : null;
    }
}
