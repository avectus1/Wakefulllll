package com.misanthropy.slothfullllll;

import com.mojang.logging.LogUtils;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.fml.loading.moddiscovery.ModFileInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import org.slf4j.Logger;

public final class ModResources {
   private static final Logger LOGGER = LogUtils.getLogger();

   private ModResources() {
   }

   public static InputStream open(String modId, String name, ClassLoader fallback) {
      ModFileInfo file = LoadingModList.get().getModFileById(modId);
      return file == null ? fallback.getResourceAsStream(name) : open(file.getFile(), name);
   }

   public static Object call(String owner, String method, Object fallback) {
      try {
         return Class.forName(owner, true, ModResources.class.getClassLoader()).getMethod(method).invoke(null);
      } catch (Throwable var4) {
         LOGGER.debug("{}#{} failed, using {}", new Object[]{owner, method, fallback, var4});
         return fallback;
      }
   }

   public static void callOffThread(String owner, String method) {
      CompletableFuture.runAsync(() -> call(owner, method, null));
   }

   private static InputStream open(IModFile file, String name) {
      try {
         return Files.newInputStream(file.findResource(new String[]{name.startsWith("/") ? name.substring(1) : name}));
      } catch (Exception var3) {
         return null;
      }
   }
}
