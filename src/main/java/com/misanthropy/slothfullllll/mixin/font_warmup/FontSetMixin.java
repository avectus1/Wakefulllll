package com.misanthropy.slothfullllll.mixin.font_warmup;

import com.misanthropy.slothfullllll.GlyphSelection;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontSet.class)
public abstract class FontSetMixin {
    @Shadow
    @Final
    private Int2ObjectMap<IntList> glyphsByWidth;

    @Unique
    private GlyphSelection slothfullllll$ready;

    @Inject(method = "reload", at = @At("HEAD"))
    private void slothfullllll$takeSelection(List<GlyphProvider> providers, CallbackInfo ci) {
        this.slothfullllll$ready = GlyphSelection.take(providers);
    }

    @Redirect(method = "reload", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/font/GlyphProvider;getSupportedGlyphs()Lit/unimi/dsi/fastutil/ints/IntSet;"))
    private IntSet slothfullllll$skipDecode(GlyphProvider provider) {
        return this.slothfullllll$ready != null ? IntSets.EMPTY_SET : provider.getSupportedGlyphs();
    }

    @ModifyArg(method = "reload", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;"))
    private Predicate<GlyphProvider> slothfullllll$useSelection(Predicate<GlyphProvider> used) {
        GlyphSelection ready = this.slothfullllll$ready;
        if (ready == null) {
            return used;
        }
        this.slothfullllll$ready = null;
        this.glyphsByWidth.putAll(ready.byWidth);
        return ready.used::contains;
    }
}
