package com.misanthropy.slothfullllll.boot;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFileCandidateLocator;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;

/**
 * Unpacks the nested mod part (mixins) next to the game dir and hands it to FML.
 * The outer jar lives in the service layer, so FML's jar-in-jar locator never looks inside it.
 */
public final class NestedModLocator implements IModFileCandidateLocator {
   private static final String NESTED = "META-INF/jars/wakefulllll-mod.jar";

   @Override
   public void findCandidates(ILaunchContext context, IDiscoveryPipeline pipeline) {
      try {
         Path self = Path.of(NestedModLocator.class.getProtectionDomain().getCodeSource().getLocation().toURI());
         byte[] bytes;
         if (self.getFileSystem() != java.nio.file.FileSystems.getDefault() || Files.isDirectory(self)) {
            // under SecureJarHandler the code source is the root of the (union) jar file system
            bytes = Files.readAllBytes(self.resolve(NESTED));
         } else {
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(self.toFile())) {
               java.util.zip.ZipEntry entry = zip.getEntry(NESTED);
               if (entry == null) {
                  throw new java.io.FileNotFoundException(NESTED);
               }
               try (java.io.InputStream in = zip.getInputStream(entry)) {
                  bytes = in.readAllBytes();
               }
            }
         }

         CRC32 crc = new CRC32();
         crc.update(bytes);
         Path dir = FMLPaths.GAMEDIR.get().resolve(".wakefulllll");
         Path out = dir.resolve("wakefulllll-mod-" + Long.toHexString(crc.getValue()) + ".jar");
         if (!Files.isRegularFile(out) || Files.size(out) != (long)bytes.length) {
            Files.createDirectories(dir);
            Files.write(out, bytes);
         }

         try (Stream<Path> old = Files.list(dir)) {
            old.filter(path -> Files.isRegularFile(path) && !path.equals(out) && path.getFileName().toString().startsWith("wakefulllll-mod-"))
               .forEach(path -> path.toFile().delete());
         }

         pipeline.addPath(out, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.WARN_ALWAYS);
      } catch (Exception e) {
         SlothfullllllService.LOGGER.error("Could not unpack the Wakefulllll mod part, its mixins stay off", e);
      }
   }

   @Override
   public String toString() {
      return "wakefulllll";
   }
}
