package com.misanthropy.slothfullllll.mixin.lazy_dfu;

import com.misanthropy.slothfullllll.LazyDataFixer;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import java.util.Set;
import net.minecraft.util.datafix.DataFixers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(DataFixers.class)
public abstract class DataFixersMixin {
    @Shadow
    private static DataFixer createFixerUpper(Set<DSL.TypeReference> types) {
        throw new AssertionError();
    }

    @Redirect(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/datafix/DataFixers;createFixerUpper(Ljava/util/Set;)Lcom/mojang/datafixers/DataFixer;"))
    private static DataFixer slothfullllll$buildOnFirstUse(Set<DSL.TypeReference> types) {
        return new LazyDataFixer(() -> createFixerUpper(types));
    }
}
