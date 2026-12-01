package com.createdraft.mod.mixin;

import com.createdraft.mod.harness.RollingWheels;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A water wheel on dry land generates nothing, so a wheel used as a cart wheel
 * stays still while the ship moves. While the contraption is moving, the speed
 * is the roll that matches that movement.
 */
@Mixin(targets = "com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity", remap = false)
public class WaterWheelRollMixin {
    @Inject(method = "getGeneratedSpeed", at = @At("RETURN"), cancellable = true, remap = false)
    private void createdraft$roll(CallbackInfoReturnable<Float> callback) {
        float roll = RollingWheels.INSTANCE.rpm((BlockEntity) (Object) this);
        if (roll != 0f) callback.setReturnValue(roll);
    }

    @Inject(method = "tick", at = @At("RETURN"), require = 0, remap = false)
    private void createdraft$show(CallbackInfo callback) {
        createdraft$paint();
    }

    private void createdraft$paint() {
        BlockEntity blockEntity = (BlockEntity) (Object) this;
        Float shown = RollingWheels.INSTANCE.visualRpm(blockEntity);
        if (shown != null) RollingWheels.INSTANCE.show(blockEntity, shown.floatValue());
    }
}
