package com.misanthropy.slothfullllll.mixin.shader_cache;

import com.misanthropy.slothfullllll.ShaderCache;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Program;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Program.class)
public abstract class ProgramMixin {
    @Shadow
    protected abstract int getId();

    @Redirect(method = "compileShaderInternal", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/GlStateManager;glShaderSource(ILjava/util/List;)V"))
    private static void slothfullllll$rememberSource(int shader, List<String> lines, Program.Type type) {
        GlStateManager.glShaderSource(shader, lines);
        ShaderCache.source(shader, type.ordinal(), lines);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void slothfullllll$forgetSource(CallbackInfo ci) {
        ShaderCache.forget(this.getId());
    }
}
