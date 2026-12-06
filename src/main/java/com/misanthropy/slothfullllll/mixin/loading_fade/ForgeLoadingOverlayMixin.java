package com.misanthropy.slothfullllll.mixin.loading_fade;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.loading.ForgeLoadingOverlay;
import net.minecraftforge.fml.earlydisplay.DisplayWindow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ForgeLoadingOverlay.class)
public abstract class ForgeLoadingOverlayMixin {
    @Shadow(remap = false)
    @Final
    private Minecraft minecraft;

    @Shadow(remap = false)
    @Final
    private DisplayWindow displayWindow;

    @Shadow(remap = false)
    private long fadeOutStart;

    // Forge keeps the finished loading screen up for two more seconds before the title screen takes input
    @Inject(method = "render", at = @At("TAIL"))
    private void slothfullllll$closeWhenDone(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this.fadeOutStart != -1L && this.minecraft.getOverlay() == (Object) this) {
            com.misanthropy.slothfullllll.ShaderCache.report();
            this.minecraft.setOverlay(null);
            this.displayWindow.close();
        }
    }
}
