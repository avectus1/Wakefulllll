package com.misanthropy.slothfullllll.boot;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

final class ModStagePatcher {
    private static final String EXECUTOR = "Ljava/util/concurrent/Executor;";
    private static final String POOL = "java/util/concurrent/ForkJoinPool";
    private static String hookName;

    private ModStagePatcher() {
    }

    static byte[] patch(Object loader, byte[] bytes, String name) {
        try {
            return switch (name.replace('/', '.')) {
                case "net.minecraftforge.fml.ModWorkManager" -> report("Mod loading pool in FIFO mode", fifo(bytes));
                case "net.minecraftforge.fml.ModList" -> report("Mod stage ordering", order(bytes, hook(loader)));
                case "net.minecraftforge.fml.ModContainer" -> report("Mod stage timing", time(bytes, hook(loader)));
                default -> null;
            };
        } catch (Throwable t) {
            SlothfullllllService.LOGGER.warn("Could not patch {}, mods load the normal way instead..", name, t);
            return null;
        }
    }

    private static byte[] report(String label, byte[] patched) {
        SlothfullllllService.LOGGER.info(patched != null ? "{} installed" : "{} left as is, the Forge class does not have the expected shape", label);
        return patched;
    }

    private static synchronized String hook(Object loader) throws Throwable {
        if (hookName == null) {
            Class<?> anchor = Class.forName("net.minecraftforge.fml.ModLoadingStage", false, (ClassLoader) loader);
            hookName = LoaderPatches.hook(anchor, "ModScheduleHook");
        }
        return hookName;
    }

    private static byte[] fifo(byte[] bytes) {
        ClassNode node = read(bytes);
        int found = 0;
        for (MethodNode method : node.methods) {
            if (!method.name.equals("parallelExecutor") || !method.desc.equals("()Ljava/util/concurrent/Executor;")) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKESPECIAL && insn instanceof MethodInsnNode call && call.owner.equals(POOL)
                        && call.name.equals("<init>")
                        && call.desc.equals("(ILjava/util/concurrent/ForkJoinPool$ForkJoinWorkerThreadFactory;Ljava/lang/Thread$UncaughtExceptionHandler;Z)V")) {
                    AbstractInsnNode flag = previous(call);
                    if (flag != null && flag.getOpcode() == Opcodes.ICONST_0) {
                        method.instructions.set(flag, new InsnNode(Opcodes.ICONST_1));
                        found++;
                    }
                }
            }
        }
        return found == 1 ? write(node) : null;
    }

    private static byte[] order(byte[] bytes, String hook) {
        ClassNode node = read(bytes);
        int found = 0;
        for (MethodNode method : node.methods) {
            if (!method.name.startsWith("lambda$futureVisitor$") || lastArgument(method) < 0) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.GETFIELD && insn instanceof FieldInsnNode field && field.owner.equals("net/minecraftforge/fml/ModList")
                        && field.name.equals("mods") && field.desc.equals("Ljava/util/List;")) {
                    method.instructions.insert(insn, new VarInsnNode(Opcodes.ALOAD, lastArgument(method)));
                    method.instructions.insert(insn.getNext(), new MethodInsnNode(Opcodes.INVOKESTATIC, hook, "orderForStage",
                            "(Ljava/util/List;Ljava/util/concurrent/Executor;)Ljava/util/List;", false));
                    found++;
                }
            }
        }
        return found == 1 ? write(node) : null;
    }

    private static byte[] time(byte[] bytes, String hook) {
        ClassNode node = read(bytes);
        int found = 0;
        for (MethodNode method : node.methods) {
            if (!method.name.equals("buildTransitionHandler") || !method.desc.startsWith("(Lnet/minecraftforge/fml/ModContainer;") || lastArgument(method) < 0) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKESTATIC && insn instanceof MethodInsnNode call && call.owner.equals("java/util/concurrent/CompletableFuture")
                        && call.name.equals("runAsync")
                        && call.desc.equals("(Ljava/lang/Runnable;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;")) {
                    int executor = lastArgument(method);
                    method.instructions.insertBefore(call, new InsnNode(Opcodes.POP));
                    method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
                    method.instructions.insertBefore(call, new InsnNode(Opcodes.SWAP));
                    method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, executor));
                    method.instructions.insertBefore(call, new InsnNode(Opcodes.SWAP));
                    method.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, hook, "timed",
                            "(Lnet/minecraftforge/fml/ModContainer;Ljava/util/concurrent/Executor;Ljava/lang/Runnable;)Ljava/lang/Runnable;", false));
                    method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, executor));
                    found++;
                }
            }
        }
        return found == 1 ? write(node) : null;
    }

    private static int lastArgument(MethodNode method) {
        Type[] arguments = Type.getArgumentTypes(method.desc);
        if (arguments.length == 0 || !arguments[arguments.length - 1].getDescriptor().equals(EXECUTOR)) {
            return -1;
        }
        int slot = (method.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (int i = 0; i < arguments.length - 1; i++) {
            slot += arguments[i].getSize();
        }
        return slot;
    }

    private static AbstractInsnNode previous(AbstractInsnNode insn) {
        AbstractInsnNode before = insn.getPrevious();
        while (before != null && before.getOpcode() < 0) {
            before = before.getPrevious();
        }
        return before;
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
