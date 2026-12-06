package com.misanthropy.slothfullllll.mixin.registry_growth;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraftforge.registries.NamespacedWrapper", remap = false)
public abstract class NamespacedWrapperMixin {
    @Shadow
    @Final
    private ObjectList<Holder.Reference<?>> holdersById;

    // fastutil's size(int) grows the array to the exact size, which copies the whole list on every new id
    @Inject(method = "onAdded", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectList;size(I)V"))
    private void slothfullllll$growGeometrically(@org.spongepowered.asm.mixin.injection.Coerce Object stage, int id, ResourceKey<?> key,
                                                 Object newValue, Object oldValue, CallbackInfoReturnable<?> cir) {
        if (this.holdersById instanceof ObjectArrayList<?> list) {
            int capacity = list.elements().length;
            if (id >= capacity) {
                list.ensureCapacity(Math.max(id + 1, capacity + (capacity >> 1)));
            }
        }
    }
}
