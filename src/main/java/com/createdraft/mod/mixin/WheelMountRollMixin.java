package com.createdraft.mod.mixin;

import com.createdraft.mod.harness.RollingWheels;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * An Aeronautics wheel mount spins from the client physics velocity. That
 * velocity stays at zero while the pose of the ship is already moving, so the
 * wheel slides. If the mount added no angle this tick, add the roll ourselves.
 */
@Mixin(targets = "dev.ryanhcode.offroad.content.blocks.wheel_mount.WheelMountBlockEntity", remap = false)
public class WheelMountRollMixin {
    @Shadow(remap = false)
    private double angle;

    @Shadow(remap = false)
    private double lastAngle;

    private double createdraft$before;

    @Inject(method = "tick", at = @At("HEAD"), remap = false)
    private void createdraft$remember(CallbackInfo callback) {
        createdraft$before = angle;
    }

    @Inject(method = "tick", at = @At("RETURN"), remap = false)
    private void createdraft$roll(CallbackInfo callback) {
        if (Math.abs(angle - createdraft$before) > 1.0e-4) return;
        double extra = RollingWheels.INSTANCE.mountRadians((BlockEntity) (Object) this);
        if (extra == 0.0 || !Double.isFinite(extra)) return;
        lastAngle = angle;
        angle += extra;
    }
}
