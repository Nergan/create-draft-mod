package com.createdraft.mod.mixin;

import com.createdraft.mod.harness.LeashSpan;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla measures the lead in raw coordinates. A knot that Sable moved into
 * plot space is thousands of blocks from the mob, so the lead snaps on assembly
 * and again when the contraption is taken apart.
 */
@Mixin(Leashable.class)
public interface LeashSpanMixin {
    @Inject(method = "tickLeash", at = @At("HEAD"), cancellable = true)
    private static void createdraft$span(Entity entity, CallbackInfo callback) {
        if (LeashSpan.INSTANCE.redirect(entity)) callback.cancel();
    }
}
