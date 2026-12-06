package com.misanthropy.slothfullllll.boot;

import cpw.mods.jarhandling.SecureJar;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.annotation.ElementType;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraftforge.fml.loading.moddiscovery.AbstractJarFileModProvider;
import net.minecraftforge.fml.loading.moddiscovery.ModAnnotation;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.forgespi.locating.IModFile;
import net.minecraftforge.forgespi.language.ModFileScanData;
import org.objectweb.asm.Type;

public final class ScanCacheHook {
    private static final int FORMAT = 1;
    private static final long STALE_MILLIS = TimeUnit.DAYS.toMillis(14);
    private static final long TOUCH_MILLIS = TimeUnit.DAYS.toMillis(1);
    private static final Path DIR = prepare();
    private static volatile Field statusField;

    private ScanCacheHook() {
    }

    public static void scanFile(ModFile file, Consumer<Path> visitor, ModFileScanData result) {
        Path cache = DIR == null ? null : cacheFile(file);
        if (cache == null) {
            file.scanFile(visitor);
            return;
        }
        try {
            if (Files.isRegularFile(cache) && replay(cache, file, result)) {
                touch(cache);
                return;
            }
        } catch (IOException | RuntimeException ignored) {
        }
        int classesBefore = result.getClasses().size();
        int annotationsBefore = result.getAnnotations().size();
        file.scanFile(visitor);
        if (classesBefore == 0 && annotationsBefore == 0) {
            store(cache, file, result);
        }
    }

    private static Path cacheFile(ModFile file) {
        try {
            SecureJar jar = file.getSecureJar();
            Path path = file.getFilePath();
            if (jar == null || jar.hasSecurityData() || path.getFileSystem() != FileSystems.getDefault() || !Files.isRegularFile(path)
                    || file.getProvider().getClass().getMethod("scanFile", IModFile.class, Consumer.class).getDeclaringClass() != AbstractJarFileModProvider.class) {
                return null;
            }
            String identity = FORMAT + "|" + path.toAbsolutePath() + "|" + Files.size(path) + "|" + Files.getLastModifiedTime(path).toMillis();
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(identity.getBytes(StandardCharsets.UTF_8));
            return DIR.resolve(HexFormat.of().formatHex(digest) + ".scan");
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean replay(Path cache, ModFile file, ModFileScanData result) throws IOException {
        ModFileScanData decoded = new ModFileScanData();
        String[] status = new String[1];
        if (!decode(Files.readAllBytes(cache), decoded, status)) {
            return false;
        }
        result.getClasses().addAll(decoded.getClasses());
        result.getAnnotations().addAll(decoded.getAnnotations());
        file.setSecurityStatus(status[0] == null ? null : SecureJar.Status.valueOf(status[0]));
        return true;
    }

    private static void store(Path cache, ModFile file, ModFileScanData result) {
        try {
            Object status = status(file);
            byte[] bytes = encode(status == null ? null : ((Enum<?>) status).name(), result);
            Path temp = Files.createTempFile(DIR, "scan", ".tmp");
            try {
                Files.write(temp, bytes);
                Files.move(temp, cache, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (Exception ignored) {
            // a value this cache cannot write just means the jar is scanned again next launch
        }
    }

    static byte[] encode(String status, ModFileScanData result) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(FORMAT);
            writeString(out, status);
            out.writeInt(result.getClasses().size());
            for (ModFileScanData.ClassData c : result.getClasses()) {
                writeType(out, c.clazz());
                writeType(out, c.parent());
                out.writeInt(c.interfaces().size());
                for (Type t : c.interfaces()) {
                    writeType(out, t);
                }
            }
            out.writeInt(result.getAnnotations().size());
            for (ModFileScanData.AnnotationData a : result.getAnnotations()) {
                writeType(out, a.annotationType());
                writeString(out, a.targetType() == null ? null : a.targetType().name());
                writeType(out, a.clazz());
                writeString(out, a.memberName());
                writeValue(out, a.annotationData());
            }
        }
        return bytes.toByteArray();
    }

    @SuppressWarnings("unchecked")
    static boolean decode(byte[] bytes, ModFileScanData into, String[] status) throws IOException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != FORMAT) {
                return false;
            }
            status[0] = readString(in);
            int classCount = in.readInt();
            for (int i = 0; i < classCount; i++) {
                Type clazz = readType(in);
                Type parent = readType(in);
                int interfaceCount = in.readInt();
                Set<Type> interfaces = new HashSet<>();
                for (int j = 0; j < interfaceCount; j++) {
                    interfaces.add(readType(in));
                }
                into.getClasses().add(new ModFileScanData.ClassData(clazz, parent, interfaces));
            }
            int annotationCount = in.readInt();
            for (int i = 0; i < annotationCount; i++) {
                Type type = readType(in);
                String target = readString(in);
                Type clazz = readType(in);
                String member = readString(in);
                Map<String, Object> values = (Map<String, Object>) readValue(in);
                into.getAnnotations().add(new ModFileScanData.AnnotationData(type, target == null ? null : ElementType.valueOf(target), clazz, member, values));
            }
            return in.read() == -1;
        }
    }

    private static Object status(ModFile file) throws ReflectiveOperationException {
        Field f = statusField;
        if (f == null) {
            f = ModFile.class.getDeclaredField("securityStatus");
            f.setAccessible(true);
            statusField = f;
        }
        return f.get(file);
    }

    private static void writeValue(DataOutputStream out, Object v) throws IOException {
        if (v == null) {
            out.writeByte(0);
        } else if (v instanceof String s) {
            out.writeByte(1);
            writeString(out, s);
        } else if (v instanceof Integer i) {
            out.writeByte(2);
            out.writeInt(i);
        } else if (v instanceof Long l) {
            out.writeByte(3);
            out.writeLong(l);
        } else if (v instanceof Boolean b) {
            out.writeByte(4);
            out.writeBoolean(b);
        } else if (v instanceof Byte b) {
            out.writeByte(5);
            out.writeByte(b);
        } else if (v instanceof Short s) {
            out.writeByte(6);
            out.writeShort(s);
        } else if (v instanceof Character c) {
            out.writeByte(7);
            out.writeChar(c);
        } else if (v instanceof Float f) {
            out.writeByte(8);
            out.writeFloat(f);
        } else if (v instanceof Double d) {
            out.writeByte(9);
            out.writeDouble(d);
        } else if (v instanceof Type t) {
            out.writeByte(10);
            writeType(out, t);
        } else if (v instanceof ModAnnotation.EnumHolder e) {
            out.writeByte(11);
            writeString(out, e.getDesc());
            writeString(out, e.getValue());
        } else if (v.getClass() == ArrayList.class) {
            List<?> list = (List<?>) v;
            out.writeByte(12);
            out.writeInt(list.size());
            for (Object o : list) {
                writeValue(out, o);
            }
        } else if (v.getClass() == HashMap.class) {
            Map<?, ?> map = (Map<?, ?>) v;
            out.writeByte(13);
            out.writeInt(map.size());
            for (Map.Entry<?, ?> e : map.entrySet()) {
                writeString(out, (String) e.getKey());
                writeValue(out, e.getValue());
            }
        } else if (v.getClass().isArray() && v.getClass().getComponentType().isPrimitive()) {
            out.writeByte(14);
            writeString(out, v.getClass().getComponentType().getName());
            int length = Array.getLength(v);
            out.writeInt(length);
            for (int i = 0; i < length; i++) {
                writeValue(out, Array.get(v, i));
            }
        } else {
            throw new IOException("Unsupported annotation value " + v.getClass());
        }
    }

    private static Object readValue(DataInputStream in) throws IOException {
        int tag = in.readByte();
        return switch (tag) {
            case 0 -> null;
            case 1 -> readString(in);
            case 2 -> in.readInt();
            case 3 -> in.readLong();
            case 4 -> in.readBoolean();
            case 5 -> in.readByte();
            case 6 -> in.readShort();
            case 7 -> in.readChar();
            case 8 -> in.readFloat();
            case 9 -> in.readDouble();
            case 10 -> readType(in);
            case 11 -> new ModAnnotation.EnumHolder(readString(in), readString(in));
            case 12 -> {
                int n = in.readInt();
                ArrayList<Object> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    list.add(readValue(in));
                }
                yield list;
            }
            case 13 -> {
                int n = in.readInt();
                HashMap<String, Object> map = new HashMap<>();
                for (int i = 0; i < n; i++) {
                    map.put(readString(in), readValue(in));
                }
                yield map;
            }
            case 14 -> {
                Class<?> component = switch (readString(in)) {
                    case "int" -> int.class;
                    case "long" -> long.class;
                    case "boolean" -> boolean.class;
                    case "byte" -> byte.class;
                    case "short" -> short.class;
                    case "char" -> char.class;
                    case "float" -> float.class;
                    case "double" -> double.class;
                    default -> throw new IOException("Bad array type");
                };
                int n = in.readInt();
                Object array = Array.newInstance(component, n);
                for (int i = 0; i < n; i++) {
                    Array.set(array, i, readValue(in));
                }
                yield array;
            }
            default -> throw new IOException("Bad tag " + tag);
        };
    }

    private static void writeType(DataOutputStream out, Type t) throws IOException {
        writeString(out, t == null ? null : t.getDescriptor());
    }

    private static Type readType(DataInputStream in) throws IOException {
        String d = readString(in);
        return d == null ? null : Type.getType(d);
    }

    private static void writeString(DataOutputStream out, String s) throws IOException {
        if (s == null) {
            out.writeInt(-1);
            return;
        }
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        out.writeInt(b.length);
        out.write(b);
    }

    private static String readString(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0) {
            return null;
        }
        byte[] b = new byte[n];
        in.readFully(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static void touch(Path cache) {
        try {
            long now = System.currentTimeMillis();
            if (now - Files.getLastModifiedTime(cache).toMillis() > TOUCH_MILLIS) {
                Files.setLastModifiedTime(cache, FileTime.fromMillis(now));
            }
        } catch (IOException ignored) {
        }
    }

    private static Path prepare() {
        try {
            Path dir = Path.of(".slothfullllll", "scan").toAbsolutePath();
            Files.createDirectories(dir);
            long now = System.currentTimeMillis();
            try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
                for (Path file : files) {
                    try {
                        if (now - Files.getLastModifiedTime(file).toMillis() > STALE_MILLIS) {
                            Files.deleteIfExists(file);
                        }
                    } catch (IOException ignored) {
                    }
                }
            }
            return dir;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
