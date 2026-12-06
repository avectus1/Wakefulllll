package com.misanthropy.slothfullllll.boot;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

final class LambdaFormPins {
    private static final String FORM = "java/lang/invoke/LambdaForm";
    private static final String HOOK = "java/lang/invoke/SlothfullllllLambdaFormPins";
    private static final String TEMPLATE = "com/misanthropy/slothfullllll/boot/LambdaFormPinsHook";
    private static final String PREFIX = "java.lang.invoke.LambdaForm$";
    private static final int CAP = 50_000;
    private static final Set<Class<?>> PINNED = Collections.newSetFromMap(new IdentityHashMap<>());

    private LambdaFormPins() {
    }

    static void apply() throws Throwable {
        if ("exact".equals(System.getProperty("slothfullllll.lambdaFormPins"))) {
            exact();
            return;
        }
        Instrumentation instrumentation = ModuleGraphFix.instrumentation();
        Thread thread = new Thread(() -> scan(instrumentation), "Slothfullllll lambda form pins");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
        SlothfullllllService.LOGGER.info("Lambda form pins installed");
    }

    private static void scan(Instrumentation instrumentation) {
        long start = System.nanoTime();
        int scans = 0;
        try {
            while (PINNED.size() < CAP) {
                Thread.sleep(System.nanoTime() - start < 300_000_000_000L ? 10_000 : 60_000);
                Thread self = Thread.currentThread();
                Class<?>[] all;
                long before = System.nanoTime();
                self.setPriority(Thread.MAX_PRIORITY);
                try {
                    all = instrumentation.getAllLoadedClasses();
                } finally {
                    self.setPriority(Thread.MIN_PRIORITY);
                }
                long listed = System.nanoTime();
                for (Class<?> type : all) {
                    if (type.isHidden() && PINNED.size() < CAP && type.getName().startsWith(PREFIX)) {
                        PINNED.add(type);
                    }
                }
                scans++;
                if (scans == 1 || scans == 30) {
                    SlothfullllllService.LOGGER.info("Lambda form pins: {} pinned, {} classes loaded, listing took {} ms", PINNED.size(), all.length, (listed - before) / 1_000_000L);
                }
            }
        } catch (InterruptedException ignored) {
        } catch (Throwable t) {
            SlothfullllllService.LOGGER.warn("Lambda form pins stopped", t);
        }
    }

    static int pinned() {
        return PINNED.size();
    }

    private static void exact() throws Throwable {
        Class<?> form = Class.forName(FORM.replace('/', '.'), false, null);
        Instrumentation instrumentation = ModuleGraphFix.instrumentation();
        if (!instrumentation.isRetransformClassesSupported()) {
            SlothfullllllService.LOGGER.info("Lambda form pins skipped, this JVM cannot retransform classes");
            return;
        }
        try {
            Class.forName(HOOK.replace('/', '.'), false, null);
        } catch (ClassNotFoundException e) {
            ClassWriter writer = new ClassWriter(0);
            new ClassReader(ModuleGraphFix.class.getResourceAsStream("LambdaFormPinsHook.class").readAllBytes())
                    .accept(new ClassRemapper(writer, new SimpleRemapper(TEMPLATE, HOOK)), 0);
            ModuleGraphFix.implLookup().in(form).defineClass(writer.toByteArray());
        }
        boolean[] patched = new boolean[1];
        ClassFileTransformer transformer = new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
                if (redefined != form) {
                    return null;
                }
                try {
                    byte[] out = patch(bytes);
                    patched[0] = out != null;
                    return out;
                } catch (Throwable t) {
                    SlothfullllllService.LOGGER.warn("Could not patch LambdaForm#compileToBytecode", t);
                    return null;
                }
            }
        };
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(form);
        } finally {
            instrumentation.removeTransformer(transformer);
        }
        SlothfullllllService.LOGGER.info(patched[0] ? "Lambda form pins installed" : "Lambda form pins skipped, LambdaForm#compileToBytecode does not have the expected shape");
    }

    static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("compileToBytecode") || !method.desc.equals("()V")) {
                continue;
            }
            FieldInsnNode store = null;
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD && field.owner.equals(FORM)
                        && field.name.equals("isCompiled") && field.desc.equals("Z")) {
                    if (store != null) {
                        return null;
                    }
                    store = field;
                }
            }
            if (store == null) {
                return null;
            }
            LabelNode skip = new LabelNode();
            InsnList add = new InsnList();
            add.add(new VarInsnNode(Opcodes.ALOAD, 0));
            add.add(new FieldInsnNode(Opcodes.GETFIELD, FORM, "customized", "Ljava/lang/invoke/MethodHandle;"));
            add.add(new JumpInsnNode(Opcodes.IFNONNULL, skip));
            add.add(new VarInsnNode(Opcodes.ALOAD, 0));
            add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "pin", "(Ljava/lang/Object;)V", false));
            add.add(skip);
            add.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            method.instructions.insert(store, add);
            method.maxStack = Math.max(method.maxStack, 2);
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }
}
