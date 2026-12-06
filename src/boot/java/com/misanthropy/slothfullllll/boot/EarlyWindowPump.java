package com.misanthropy.slothfullllll.boot;

import java.util.function.BooleanSupplier;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.ImmediateWindowHandler;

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
            SlothfullllllService.LOGGER.warn("Early window pump stopped, the window is only updated by Forge from now on..", t);
            return false;
        }
    }

    static void stop() {
        stopped = true;
    }
}
