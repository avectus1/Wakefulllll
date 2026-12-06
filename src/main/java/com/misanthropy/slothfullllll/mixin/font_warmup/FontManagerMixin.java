package com.misanthropy.slothfullllll.mixin.font_warmup;

import com.google.common.collect.Lists;
import com.misanthropy.slothfullllll.GlyphSelection;
import com.mojang.blaze3d.font.GlyphProvider;
import java.util.List;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontManager.class)
public abstract class FontManagerMixin {
    @Inject(method = "finalizeProviderLoading", at = @At("HEAD"), cancellable = true)
    private void slothfullllll$selectGlyphs(List<GlyphProvider> providers, GlyphProvider missing, CallbackInfo ci) {
        providers.add(0, missing);
        GlyphSelection.prepare(Lists.reverse(providers));
        ci.cancel();
    }
}
