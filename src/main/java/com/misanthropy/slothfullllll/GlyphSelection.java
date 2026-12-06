package com.misanthropy.slothfullllll;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.util.Mth;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class GlyphSelection {
    private static final Map<List<GlyphProvider>, GlyphSelection> READY = new ConcurrentHashMap<>();

    public final Int2ObjectMap<IntList> byWidth;
    public final Set<GlyphProvider> used;

    private GlyphSelection(Int2ObjectMap<IntList> byWidth, Set<GlyphProvider> used) {
        this.byWidth = byWidth;
        this.used = used;
    }

    public static void prepare(List<GlyphProvider> order) {
        IntSet all = new IntOpenHashSet();
        for (GlyphProvider provider : order) {
            all.addAll(provider.getSupportedGlyphs());
        }
        Int2ObjectMap<IntList> byWidth = new Int2ObjectOpenHashMap<>();
        Set<GlyphProvider> used = Collections.newSetFromMap(new IdentityHashMap<>());
        all.forEach((int codepoint) -> {
            for (GlyphProvider provider : order) {
                GlyphInfo info = provider.getGlyph(codepoint);
                if (info != null) {
                    used.add(provider);
                    if (info != SpecialGlyphs.MISSING) {
                        byWidth.computeIfAbsent(Mth.ceil(info.getAdvance(false)), width -> new IntArrayList()).add(codepoint);
                    }
                    break;
                }
            }
        });
        READY.put(List.copyOf(order), new GlyphSelection(byWidth, used));
    }

    public static GlyphSelection take(List<GlyphProvider> order) {
        return READY.isEmpty() ? null : READY.remove(order);
    }
}
