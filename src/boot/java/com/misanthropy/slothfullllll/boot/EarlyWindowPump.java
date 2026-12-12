package com.misanthropy.slothfullllll.boot;

import java.util.function.BooleanSupplier;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.ImmediateWindowHandler;

final class EarlyWindowPump implements BooleanSupplier {
    private static volatile boolean stopped;

    @Override
    public boolean getAsBoolean() {
        if (stopped) {
            return false;
        }
        try {
            if (FMLLoader.progressWindowTick != null) {
                ImmediateWindowHandler.renderTick();
            }
            return true;
        } catch (Throwable t) {
            SlothfullllllService.LOGGER.warn("Early window pump stopped, the window is only updated by NeoForge from now on..", t);
            return false;
        }
    }

    static void stop() {
        stopped = true;
    }
}
