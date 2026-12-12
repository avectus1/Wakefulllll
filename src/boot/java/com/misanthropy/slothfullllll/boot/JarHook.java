package com.misanthropy.slothfullllll.boot;

import cpw.mods.jarhandling.SecureJar;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Optional;

public final class JarHook {
    private static volatile Object[] access;
    private static volatile boolean broken;

    private JarHook() {
    }

    // an unsigned jar reports every file as UNVERIFIED, so reading the file just to learn that is wasted
    public static Object status(SecureJar jar, Path path) {
        if (jar.hasSecurityData() || path.getFileSystem() != jar.getRootPath().getFileSystem()) {
            return null;
        }
        return SecureJar.Status.UNVERIFIED;
    }

    public static Optional<InputStream> open(SecureJar jar, String name) throws IOException {
        if (!broken) {
            try {
                Object[] a = access(jar);
                Object contents = ((Field) a[3]).get(jar);
                FileSystem fs = (FileSystem) ((Field) a[0]).get(contents);
                Map<?, ?> overrides = (Map<?, ?>) ((Field) a[1]).get(contents);
                Path rel = fs.getPath(name);
                Object version = overrides.isEmpty() ? null : overrides.get(rel);
                if (version != null) {
                    rel = fs.getPath("META-INF", "versions", version.toString()).resolve(rel);
                }
                Path file = ((Path) ((Method) a[2]).invoke(fs)).resolve(rel);
                return Files.exists(file) ? Optional.of(Files.newInputStream(file)) : Optional.empty();
            } catch (ReflectiveOperationException | ClassCastException e) {
                broken = true;
            }
        }
        Optional<URI> uri = jar.moduleDataProvider().findFile(name);
        return uri.isPresent() ? Optional.of(Files.newInputStream(Paths.get(uri.get()))) : Optional.empty();
    }

    private static Object[] access(Object jar) throws ReflectiveOperationException {
        Object[] a = access;
        if (a == null) {
            Field contents = jar.getClass().getDeclaredField("contents");
            contents.setAccessible(true);
            Field fs = contents.getType().getDeclaredField("filesystem");
            Field overrides = contents.getType().getDeclaredField("nameOverrides");
            fs.setAccessible(true);
            overrides.setAccessible(true);
            Method root = fs.getType().getMethod("getRoot");
            a = access = new Object[]{fs, overrides, root, contents};
        }
        return a;
    }
}
