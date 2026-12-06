package com.misanthropy.slothfullllll;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Shader;
import com.mojang.logging.LogUtils;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.lwjgl.opengl.ARBGetProgramBinary;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL41C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * Keeps linked shader programs on disk and loads them with glProgramBinary instead of linking again.
 * Shaders are still compiled the vanilla way, so compile errors and every other use of a shader stay the same.
 */
public final class ShaderCache {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int FORMAT = 1;
    private static final long STALE_MILLIS = TimeUnit.DAYS.toMillis(14);
    private static final long TOUCH_MILLIS = TimeUnit.DAYS.toMillis(1);
    private static final Map<Integer, String> SOURCES = new HashMap<>();
    private static Path dir;
    private static String driver;
    private static Boolean supported;
    private static boolean core41;
    private static int hits, stored;

    private ShaderCache() {
    }

    public static void source(int shader, int stage, List<String> lines) {
        SOURCES.put(shader, hash(stage + "\0" + String.join("", lines)));
    }

    public static void forget(int shader) {
        SOURCES.remove(shader);
    }

    public static void link(Shader shader, int vertex, int fragment, String layout) {
        String key = supported() ? key(vertex, fragment, layout) : null;
        int program = shader.getId();
        if (key != null && load(program, key)) {
            hits++;
            return;
        }
        if (key != null) {
            if (core41) {
                GL41C.glProgramParameteri(program, GL41C.GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL11C.GL_TRUE);
            } else {
                ARBGetProgramBinary.glProgramParameteri(program, ARBGetProgramBinary.GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL11C.GL_TRUE);
            }
        }
        ProgramManager.linkShader(shader);
        if (key != null && GlStateManager.glGetProgrami(program, GL20C.GL_LINK_STATUS) != 0) {
            store(program, key);
        }
    }

    public static void report() {
        if (hits > 0 || stored > 0) {
            LOGGER.info("Shader cache: {} programs loaded from disk, {} newly stored", hits, stored);
            hits = 0;
            stored = 0;
        }
    }

    private static String key(int vertex, int fragment, String layout) {
        String vs = SOURCES.get(vertex);
        String fs = SOURCES.get(fragment);
        return vs == null || fs == null ? null : hash(FORMAT + "\0" + driver + "\0" + vs + "\0" + fs + "\0" + layout);
    }

    private static boolean load(int program, String key) {
        Path file = dir.resolve(key + ".bin");
        if (!Files.isRegularFile(file)) {
            return false;
        }
        ByteBuffer binary = null;
        try {
            byte[] bytes = Files.readAllBytes(file);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
            int binaryFormat = in.readInt();
            int length = in.readInt();
            if (length <= 0 || length != bytes.length - 8) {
                return false;
            }
            binary = MemoryUtil.memAlloc(length);
            binary.put(bytes, 8, length).flip();
            if (core41) {
                GL41C.glProgramBinary(program, binaryFormat, binary);
            } else {
                ARBGetProgramBinary.glProgramBinary(program, binaryFormat, binary);
            }
            if (GlStateManager.glGetProgrami(program, GL20C.GL_LINK_STATUS) == 0) {
                Files.deleteIfExists(file);
                return false;
            }
            touch(file);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        } finally {
            if (binary != null) {
                MemoryUtil.memFree(binary);
            }
        }
    }

    private static void store(int program, String key) {
        int length = GlStateManager.glGetProgrami(program, GL41C.GL_PROGRAM_BINARY_LENGTH);
        if (length <= 0) {
            return;
        }
        ByteBuffer binary = MemoryUtil.memAlloc(length);
        try {
            int[] written = new int[1];
            int[] binaryFormat = new int[1];
            if (core41) {
                GL41C.glGetProgramBinary(program, written, binaryFormat, binary);
            } else {
                ARBGetProgramBinary.glGetProgramBinary(program, written, binaryFormat, binary);
            }
            if (written[0] <= 0 || written[0] > length) {
                return;
            }
            byte[] data = new byte[written[0]];
            binary.get(0, data);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(data.length + 8);
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeInt(binaryFormat[0]);
                out.writeInt(data.length);
                out.write(data);
            }
            Path temp = Files.createTempFile(dir, "shader", ".tmp");
            try {
                Files.write(temp, bytes.toByteArray());
                Files.move(temp, dir.resolve(key + ".bin"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                stored++;
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | RuntimeException ignored) {
        } finally {
            MemoryUtil.memFree(binary);
        }
    }

    private static boolean supported() {
        if (supported == null) {
            supported = false;
            try {
                GLCapabilities caps = GL.getCapabilities();
                core41 = caps.OpenGL41;
                String vendor = String.valueOf(GL11C.glGetString(GL11C.GL_VENDOR));
                if (vendor.contains("ATI") || vendor.contains("AMD")) {
                    LOGGER.info("Shader cache off: this driver ({}) rebuilds a stored program as slowly as compiling it", vendor);
                } else if ((core41 || caps.GL_ARB_get_program_binary) && GL11C.glGetInteger(GL41C.GL_NUM_PROGRAM_BINARY_FORMATS) > 0) {
                    driver = GL11C.glGetString(GL11C.GL_VENDOR) + "|" + GL11C.glGetString(GL11C.GL_RENDERER) + "|"
                            + GL11C.glGetString(GL11C.GL_VERSION) + "|" + GL11C.glGetString(GL20C.GL_SHADING_LANGUAGE_VERSION);
                    dir = prepare();
                    supported = dir != null;
                }
            } catch (RuntimeException | LinkageError e) {
                supported = false;
            }
        }
        return supported;
    }

    private static Path prepare() {
        try {
            Path d = Path.of(".slothfullllll", "shaders").toAbsolutePath();
            Files.createDirectories(d);
            long now = System.currentTimeMillis();
            try (DirectoryStream<Path> files = Files.newDirectoryStream(d)) {
                for (Path file : files) {
                    try {
                        if (now - Files.getLastModifiedTime(file).toMillis() > STALE_MILLIS) {
                            Files.deleteIfExists(file);
                        }
                    } catch (IOException ignored) {
                    }
                }
            }
            return d;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void touch(Path file) {
        try {
            long now = System.currentTimeMillis();
            if (now - Files.getLastModifiedTime(file).toMillis() > TOUCH_MILLIS) {
                Files.setLastModifiedTime(file, FileTime.fromMillis(now));
            }
        } catch (IOException ignored) {
        }
    }

    private static String hash(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
