package com.misanthropy.slothfullllll.boot;

import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.ITransformationService;
import cpw.mods.modlauncher.api.ITransformer;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import java.util.List;
import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.launch.MixinLaunchPluginLegacy;
import org.spongepowered.asm.service.IMixinService;
import org.spongepowered.asm.service.MixinService;

public final class SlothfullllllService implements ITransformationService {
    static final Logger LOGGER = LogManager.getLogger("Wakefulllll");

    public SlothfullllllService() {
        if (Config.enabled("skip_bytecode_verification")) {
            try {
                VerifierSkip.apply();
            } catch (Throwable t) {
                LOGGER.warn("Class verification skip unavailable, mod classes are verified the normal way instead..", t);
            }
        }
        if (Config.enabled("nested_jar_cache")) {
            try {
                NestedJarFix.apply();
            } catch (Throwable t) {
                LOGGER.warn("Nested jar cache unavailable, nested jars are read into memory the normal way instead..", t);
            }
        }
        if (Config.enabled("module_graph")) {
            try {
                ModuleGraphFix.apply();
            } catch (Throwable t) {
                LOGGER.warn("Module graph speedup unavailable, modules will resolve the normal way instead..", t);
            }
        }
        if (Config.enabled("lambda_form_pins")) {
            try {
                LambdaFormPins.apply();
            } catch (Throwable t) {
                LOGGER.warn("Lambda form pins unavailable, method handle forms are cached the normal way instead..", t);
            }
        }
        if (Config.enabled("event_bus_unregister")) {
            try {
                LoaderPatches.eventBusUnregister();
            } catch (Throwable t) {
                LOGGER.warn("Event listener unregister unavailable, listeners are unregistered the normal way instead..", t);
            }
        }
        // mod_stage_order is not ported: FML 4 already schedules mod tasks by their dependencies
        if (Config.enabled("early_window_pump")) {
            try {
                LoaderPatches.classLoaderHooks(false, true);
            } catch (Throwable t) {
                LOGGER.warn("Early window pump unavailable, the window is only updated by NeoForge instead..", t);
            }
        }
        if (Config.enabled("jar_packages")) {
            try {
                LoaderPatches.jarPackages();
            } catch (Throwable t) {
                LOGGER.warn("Jar package speedup unavailable, packages are listed the normal way instead..", t);
            }
        }
        if (Config.enabled("jar_reads")) {
            try {
                LoaderPatches.jarReads();
            } catch (Throwable t) {
                LOGGER.warn("Faster jar reads unavailable, jar files are read the normal way instead..", t);
            }
        }
        if (Config.enabled("union_fs_open")) {
            try {
                LoaderPatches.unionFsOpen();
            } catch (Throwable t) {
                LOGGER.warn("Unlocked union file system open unavailable, jars open the normal way instead..", t);
            }
        }
        if (Config.enabled("mod_scan_cache")) {
            try {
                LoaderPatches.scanCache();
            } catch (Throwable t) {
                LOGGER.warn("Mod scan cache unavailable, mod classes are scanned every launch instead..", t);
            }
        }
        if (Config.enabled("access_transformer_index")) {
            try {
                LoaderPatches.accessTransformerIndex();
            } catch (Throwable t) {
                LOGGER.warn("Access transformer index unavailable, access transformers are searched the normal way instead..", t);
            }
        }
    }

    @Override
    public String name() {
        return "wakefulllll";
    }

    @Override
    public void initialize(IEnvironment environment) {
        if (Config.enabled("class_prefetch")) {
            try {
                String target = environment.getProperty(IEnvironment.Keys.LAUNCHTARGET.get()).orElse("");
                ClassPrefetch.install(target.contains("server") ? "server" : "client");
            } catch (Throwable t) {
                LOGGER.warn("Class prefetch unavailable, classes load on first use instead..", t);
            }
        }
        if (Config.enabled("mixin_opcode_names")) {
            try {
                MixinOpcodeNamesFix.apply();
            } catch (Throwable t) {
                LOGGER.warn("Could not cache Mixin opcode names, they are looked up the normal way instead..", t);
            }
        }
        if (Config.enabled("mixin_target_index")) {
            try {
                LoaderPatches.mixinTargetIndex();
            } catch (Throwable t) {
                LOGGER.warn("Mixin target index unavailable, every mixin config is checked per class instead..", t);
            }
        }
        if (!Config.enabled("mixin_config_lookup")) {
            return;
        }
        try {
            ILaunchPluginService mixinPlugin = environment.findLaunchPlugin(MixinLaunchPluginLegacy.NAME).orElse(null);
            if (!(mixinPlugin instanceof MixinLaunchPluginLegacy)
                    || Unsafes.UNSAFE.getObject(mixinPlugin, Unsafes.offset(MixinLaunchPluginLegacy.class, "service")) == null) {
                LOGGER.info("Mixin is not the stock ModLauncher one or is not set up yet, mixin config lookup left as is");
                return;
            }
            IMixinService current = MixinService.getService();
            if (current instanceof FastResourceMixinService) {
                return;
            }
            Object holder = Unsafes.getStatic(MixinService.class, "instance");
            long offset = Unsafes.offset(MixinService.class, "service");
            FastResourceMixinService fast = new FastResourceMixinService(current);
            if (!Unsafes.UNSAFE.compareAndSwapObject(holder, offset, current, fast)) {
                LOGGER.warn("The mixin service changed while installing the fast resource lookup, left as is");
                return;
            }
            LOGGER.info("Fast mixin resource lookup installed over {}", current.getClass().getName());
        } catch (Throwable t) {
            LOGGER.warn("Could not install the fast mixin resource lookup, mixin configs load the normal way instead..", t);
        }
    }

    @Override
    public void onLoad(IEnvironment env, Set<String> otherServices) {
    }

    @Override
    public List<? extends ITransformer<?>> transformers() {
        return List.of();
    }
}
