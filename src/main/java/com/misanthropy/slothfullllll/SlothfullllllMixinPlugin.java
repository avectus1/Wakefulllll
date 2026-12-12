package com.misanthropy.slothfullllll;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class SlothfullllllMixinPlugin implements IMixinConfigPlugin {
   private static final String ROOT = "com.misanthropy.slothfullllll.mixin.";
   private static final Map<String, String> MOD_IDS = Map.of(
      "toomanyplayers", "toomanyplayers", "jitl", "jitl", "iceandfire", "iceandfire", "nuclearcraft", "nuclearcraft", "prism", "prism"
   );
   private final Properties config = new Properties();

   public void onLoad(String mixinPackage) {
      try (Reader reader = Files.newBufferedReader(Path.of("config", "wakefulllll.properties"))) {
         this.config.load(reader);
      } catch (IOException var7) {
      }
   }

   public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
      if (!mixinClassName.startsWith("com.misanthropy.slothfullllll.mixin.")) {
         return true;
      } else {
         String feature = mixinClassName.substring(
            "com.misanthropy.slothfullllll.mixin.".length(), mixinClassName.indexOf(46, "com.misanthropy.slothfullllll.mixin.".length())
         );
         if ("false".equalsIgnoreCase(this.config.getProperty(feature, "true").trim())) {
            return false;
         } else {
            String modId = MOD_IDS.get(feature);
            return modId == null || LoadingModList.get().getModFileById(modId) != null;
         }
      }
   }

   public String getRefMapperConfig() {
      return null;
   }

   public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
   }

   public List<String> getMixins() {
      return null;
   }

   public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }

   public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }
}
