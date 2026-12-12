package com.misanthropy.slothfullllll.mixin.loading_fade;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay;
import net.neoforged.fml.loading.progress.ProgressMeter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NeoForgeLoadingOverlay.class)
public abstract class NeoForgeLoadingOverlayMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private DisplayWindow displayWindow;

    @Shadow
    @Final
    private ProgressMeter progressMeter;

    @Shadow
    private long fadeOutStart;

    // NeoForge keeps the finished loading screen up for two more seconds before the title screen takes input
    @Inject(method = "render", at = @At("TAIL"))
    private void slothfullllll$closeWhenDone(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this.fadeOutStart != -1L && this.minecraft.getOverlay() == (Object) this) {
            com.misanthropy.slothfullllll.ShaderCache.report();
            this.progressMeter.complete();
            this.minecraft.setOverlay(null);
            this.displayWindow.close();
        }
    }
}
