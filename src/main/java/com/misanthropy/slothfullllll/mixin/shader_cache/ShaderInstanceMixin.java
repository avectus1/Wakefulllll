package com.misanthropy.slothfullllll.mixin.shader_cache;

import com.misanthropy.slothfullllll.ShaderCache;
import com.mojang.blaze3d.shaders.Program;
import com.mojang.blaze3d.shaders.Shader;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ShaderInstance.class)
public abstract class ShaderInstanceMixin {
    @Shadow
    @Final
    private Program vertexProgram;

    @Shadow
    @Final
    private Program fragmentProgram;

    @Shadow
    @Final
    private List<String> attributeNames;

    @Shadow
    @Final
    private VertexFormat vertexFormat;

    @Redirect(method = "<init>(Lnet/minecraft/server/packs/resources/ResourceProvider;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/VertexFormat;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/shaders/ProgramManager;linkShader(Lcom/mojang/blaze3d/shaders/Shader;)V"))
    private void slothfullllll$linkFromCache(Shader shader) {
        // attribute locations are bound before linking, so they are part of what the stored program depends on
        String layout = this.attributeNames == null ? "unbound" : "bound:" + String.join(",", this.vertexFormat.getElementAttributeNames());
        ShaderCache.link(shader, ((ProgramAccessor) this.vertexProgram).slothfullllll$id(), ((ProgramAccessor) this.fragmentProgram).slothfullllll$id(), layout);
    }
}
