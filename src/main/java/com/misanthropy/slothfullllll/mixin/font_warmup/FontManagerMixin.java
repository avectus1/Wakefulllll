package com.misanthropy.slothfullllll.mixin.font_warmup;

import com.google.common.collect.Lists;
import com.misanthropy.slothfullllll.GlyphSelection;
import com.mojang.blaze3d.font.GlyphProvider;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontManager.class)
public abstract class FontManagerMixin {
    @Shadow
    private static Set<FontOption> getFontOptions(Options options) {
        throw new AssertionError();
    }

    // vanilla only warms the glyph lookups here; this also does the provider selection FontSet would redo on the render thread
    @Inject(method = "finalizeProviderLoading", at = @At("HEAD"), cancellable = true)
    private void slothfullllll$selectGlyphs(List<GlyphProvider.Conditional> providers, GlyphProvider.Conditional missing, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        Options options = minecraft == null ? null : minecraft.options;
        if (options == null) {
            return;
        }
        providers.add(0, missing);
        GlyphSelection.prepare(Lists.reverse(providers), getFontOptions(options));
        ci.cancel();
    }

    @Inject(method = "apply", at = @At("TAIL"))
    private void slothfullllll$dropUnused(CallbackInfo ci) {
        GlyphSelection.clear();
    }
}
