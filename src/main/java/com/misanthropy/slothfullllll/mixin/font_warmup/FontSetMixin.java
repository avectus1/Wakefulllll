package com.misanthropy.slothfullllll.mixin.font_warmup;

import com.misanthropy.slothfullllll.GlyphSelection;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FontSet.class)
public abstract class FontSetMixin {
    @Shadow
    @Final
    private Int2ObjectMap<IntList> glyphsByWidth;

    @Inject(method = "selectProviders", at = @At("HEAD"), cancellable = true)
    private void slothfullllll$useSelection(List<GlyphProvider.Conditional> providers, Set<FontOption> options, CallbackInfoReturnable<List<GlyphProvider>> cir) {
        GlyphSelection ready = GlyphSelection.take(providers, options);
        if (ready != null) {
            this.glyphsByWidth.putAll(ready.byWidth);
            cir.setReturnValue(ready.selected);
        }
    }
}
