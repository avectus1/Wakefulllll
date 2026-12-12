package com.misanthropy.slothfullllll.boot;

import cpw.mods.jarhandling.SecureJar.ModuleDataProvider;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class RootResourceIndex {
   private static final String LOADER_CLASS = "cpw.mods.cl.ModuleClassLoader";
   private static long rootsOffset = -1L;
   private static long fallbackOffset = -1L;
   private static long jarOffset = -1L;
   private final Map<String, List<ModuleDataProvider>> owners;
   private final List<ModuleDataProvider> unindexed;
   private final ClassLoader fallback;

   private RootResourceIndex(Map<String, List<ModuleDataProvider>> owners, List<ModuleDataProvider> unindexed, ClassLoader fallback) {
      this.owners = owners;
      this.unindexed = unindexed;
      this.fallback = fallback;
   }

   static RootResourceIndex build(ClassLoader loader) {
      try {
         Class<?> type = loader.getClass();

         while (type != null && !"cpw.mods.cl.ModuleClassLoader".equals(type.getName())) {
            type = type.getSuperclass();
         }

         if (type == null) {
            return null;
         } else {
            if (rootsOffset < 0L) {
               rootsOffset = Unsafes.offset(type, "resolvedRoots");
               fallbackOffset = Unsafes.offset(type, "fallbackClassLoader");
            }

            Map<?, ?> roots = (Map<?, ?>)Unsafes.UNSAFE.getObject(loader, rootsOffset);
            ClassLoader fallback = (ClassLoader)Unsafes.UNSAFE.getObject(loader, fallbackOffset);
            Map<String, List<ModuleDataProvider>> owners = new HashMap<>();
            List<ModuleDataProvider> unindexed = new ArrayList<>();

            for (Object reference : roots.values()) {
               if (jarOffset < 0L) {
                  jarOffset = Unsafes.offset(reference.getClass(), "jar");
               }

               ModuleDataProvider jar = (ModuleDataProvider)Unsafes.UNSAFE.getObject(reference, jarOffset);
               URI uri = jar.uri();
               if (uri == null) {
                  // some jars (e.g. ones built from several paths) have no root URI: look them up the slow way
                  unindexed.add(jar);
                  continue;
               }

               Path root;
               try {
                  root = Paths.get(uri);
               } catch (RuntimeException e) {
                  unindexed.add(jar);
                  continue;
               }

               try (DirectoryStream<Path> entries = Files.newDirectoryStream(root)) {
                  for (Path entry : entries) {
                     Path fileName = entry.getFileName();
                     if (fileName != null) {
                        String name = fileName.toString();
                        if (name.endsWith(".json")) {
                           owners.computeIfAbsent(name, k -> new ArrayList<>(1)).add(jar);
                        }
                     }
                  }
               }
            }

            return new RootResourceIndex(owners, unindexed, fallback);
         }
      } catch (Throwable var16) {
         SlothfullllllService.LOGGER.warn("Wakefulllll could not index {}, using the normal lookup", loader, var16);
         return null;
      }
   }

   URL find(String name) {
      List<ModuleDataProvider> jars = this.owners.get(name);
      if (jars != null) {
         for (ModuleDataProvider jar : jars) {
            Optional<URI> uri = jar.findFile(name);
            if (uri.isPresent()) {
               try {
                  return uri.get().toURL();
               } catch (IOException var7) {
               }
            }
         }
      }

      for (ModuleDataProvider jar : this.unindexed) {
         Optional<URI> uri = jar.findFile(name);
         if (uri.isPresent()) {
            try {
               return uri.get().toURL();
            } catch (IOException e) {
            }
         }
      }

      return this.fallback.getResource(name);
   }
}
