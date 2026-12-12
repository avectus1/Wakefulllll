package com.misanthropy.slothfullllll;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.util.Mth;

/**
 * Does the work of FontSet#selectProviders off the render thread while fonts load, for the font options in use,
 * so the render thread only copies the result. The steps mirror vanilla exactly, so the outcome is the same.
 */
public final class GlyphSelection {
    private static final Map<Key, GlyphSelection> READY = new ConcurrentHashMap<>();

    public final Int2ObjectMap<IntList> byWidth;
    public final List<GlyphProvider> selected;

    private GlyphSelection(Int2ObjectMap<IntList> byWidth, List<GlyphProvider> selected) {
        this.byWidth = byWidth;
        this.selected = selected;
    }

    public static void prepare(List<GlyphProvider.Conditional> conditionals, Set<FontOption> options) {
        IntSet all = new IntOpenHashSet();
        List<GlyphProvider> active = new ArrayList<>();
        for (GlyphProvider.Conditional conditional : conditionals) {
            if (conditional.filter().apply(options)) {
                active.add(conditional.provider());
                all.addAll(conditional.provider().getSupportedGlyphs());
            }
        }
        Int2ObjectMap<IntList> byWidth = new Int2ObjectOpenHashMap<>();
        Set<GlyphProvider> used = new HashSet<>();
        all.forEach((int codepoint) -> {
            for (GlyphProvider provider : active) {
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
        READY.put(new Key(List.copyOf(conditionals), Set.copyOf(options)), new GlyphSelection(byWidth, active.stream().filter(used::contains).toList()));
    }

    public static GlyphSelection take(List<GlyphProvider.Conditional> conditionals, Set<FontOption> options) {
        return READY.isEmpty() ? null : READY.remove(new Key(List.copyOf(conditionals), Set.copyOf(options)));
    }

    public static void clear() {
        READY.clear();
    }

    private record Key(List<GlyphProvider.Conditional> conditionals, Set<FontOption> options) {
    }
}
