package com.misanthropy.slothfullllll.mixin.shader_cache;

import com.misanthropy.slothfullllll.ShaderCache;
import com.mojang.blaze3d.shaders.EffectProgram;
import com.mojang.blaze3d.shaders.Shader;
import net.minecraft.client.renderer.EffectInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EffectInstance.class)
public abstract class EffectInstanceMixin {
    @Shadow
    @Final
    private EffectProgram vertexProgram;

    @Shadow
    @Final
    private EffectProgram fragmentProgram;

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/shaders/ProgramManager;linkShader(Lcom/mojang/blaze3d/shaders/Shader;)V"))
    private void slothfullllll$linkFromCache(Shader shader) {
        ShaderCache.link(shader, ((ProgramAccessor) this.vertexProgram).slothfullllll$id(), ((ProgramAccessor) this.fragmentProgram).slothfullllll$id(), "effect");
    }
}
