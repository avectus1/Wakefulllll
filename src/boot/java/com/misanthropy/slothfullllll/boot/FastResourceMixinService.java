package com.misanthropy.slothfullllll.boot;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import java.util.Map;
import java.util.WeakHashMap;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.MixinEnvironment.CompatibilityLevel;
import org.spongepowered.asm.mixin.MixinEnvironment.Phase;
import org.spongepowered.asm.service.IClassBytecodeProvider;
import org.spongepowered.asm.service.IClassProvider;
import org.spongepowered.asm.service.IClassTracker;
import org.spongepowered.asm.service.IMixinAuditTrail;
import org.spongepowered.asm.service.IMixinInternal;
import org.spongepowered.asm.service.IMixinService;
import org.spongepowered.asm.service.ITransformerProvider;
import org.spongepowered.asm.util.ReEntranceLock;

/**
 * Public on purpose: other mods (BadOptimizations, ...) reflect on MixinService.getService().getClass()
 * and call its methods, which fails with IllegalAccessException on a package-private class.
 */
public final class FastResourceMixinService implements IMixinService {
   private static final Object MISSING = new Object();
   private final IMixinService delegate;
   private final Map<ClassLoader, Object> indexes = new WeakHashMap<>();

   public FastResourceMixinService(IMixinService delegate) {
      this.delegate = delegate;
   }

   public InputStream getResourceAsStream(String name) {
      if (name.indexOf(47) < 0 && name.endsWith(".json")) {
         ClassLoader loader = Thread.currentThread().getContextClassLoader();
         RootResourceIndex index = loader == null ? null : this.index(loader);
         if (index != null) {
            URL url = index.find(name);
            if (url == null) {
               return null;
            }

            try {
               return url.openStream();
            } catch (IOException var6) {
               return null;
            }
         }
      }

      return this.delegate.getResourceAsStream(name);
   }

   private synchronized RootResourceIndex index(ClassLoader loader) {
      Object index = this.indexes.get(loader);
      if (index == null) {
         index = RootResourceIndex.build(loader);
         this.indexes.put(loader, index == null ? MISSING : index);
      }

      return index instanceof RootResourceIndex root ? root : null;
   }

   public String getName() {
      return this.delegate.getName();
   }

   public boolean isValid() {
      return this.delegate.isValid();
   }

   public void prepare() {
      this.delegate.prepare();
   }

   public Phase getInitialPhase() {
      return this.delegate.getInitialPhase();
   }

   public void offer(IMixinInternal internal) {
      this.delegate.offer(internal);
   }

   public void init() {
      this.delegate.init();
   }

   public void beginPhase() {
      this.delegate.beginPhase();
   }

   public void checkEnv(Object bootSource) {
      this.delegate.checkEnv(bootSource);
   }

   public ReEntranceLock getReEntranceLock() {
      return this.delegate.getReEntranceLock();
   }

   public IClassProvider getClassProvider() {
      return this.delegate.getClassProvider();
   }

   public IClassBytecodeProvider getBytecodeProvider() {
      return this.delegate.getBytecodeProvider();
   }

   public ITransformerProvider getTransformerProvider() {
      return this.delegate.getTransformerProvider();
   }

   public IClassTracker getClassTracker() {
      return this.delegate.getClassTracker();
   }

   public IMixinAuditTrail getAuditTrail() {
      return this.delegate.getAuditTrail();
   }

   public Collection<String> getPlatformAgents() {
      return this.delegate.getPlatformAgents();
   }

   public IContainerHandle getPrimaryContainer() {
      return this.delegate.getPrimaryContainer();
   }

   public Collection<IContainerHandle> getMixinContainers() {
      return this.delegate.getMixinContainers();
   }

   public String getSideName() {
      return this.delegate.getSideName();
   }

   public CompatibilityLevel getMinCompatibilityLevel() {
      return this.delegate.getMinCompatibilityLevel();
   }

   public CompatibilityLevel getMaxCompatibilityLevel() {
      return this.delegate.getMaxCompatibilityLevel();
   }

   public ILogger getLogger(String name) {
      return this.delegate.getLogger(name);
   }
}
