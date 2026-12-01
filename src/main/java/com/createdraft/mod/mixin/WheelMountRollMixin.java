package com.createdraft.mod.mixin;

import com.createdraft.mod.harness.RollingWheels;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The mount's own tick leaves the angle at zero while the ship pose is already
 * moving. Write the roll after the tick, and again before the renderer reads
 * the angle, so a wheel that is drawn without a tick still turns.
 */
@Mixin(targets = "dev.ryanhcode.offroad.content.blocks.wheel_mount.WheelMountBlockEntity", remap = false)
public class WheelMountRollMixin {
    @Inject(method = "tick", at = @At("RETURN"), remap = false)
    private void createdraft$roll(CallbackInfo callback) {
        RollingWheels.INSTANCE.rollMount((BlockEntity) (Object) this);
    }

    @Inject(method = "getLerpedAngle", at = @At("HEAD"), remap = false)
    private void createdraft$beforeRender(float partialTick, CallbackInfoReturnable<Float> callback) {
        RollingWheels.INSTANCE.rollMount((BlockEntity) (Object) this);
    }
}
