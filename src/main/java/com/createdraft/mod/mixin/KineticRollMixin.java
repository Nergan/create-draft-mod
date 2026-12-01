package com.createdraft.mod.mixin;

import com.createdraft.mod.harness.RollingWheels;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A water wheel that does not override tick still passes through the generator
 * tick. The client renderer reads the speed field, so write the roll there when
 * the ship pose moved and the wheel's own flow speed is zero.
 */
@Mixin(targets = "com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity", remap = false)
public class KineticRollMixin {
    @Inject(method = "tick", at = @At("RETURN"), require = 0, remap = false)
    private void createdraft$show(CallbackInfo callback) {
        BlockEntity blockEntity = (BlockEntity) (Object) this;
        Float shown = RollingWheels.INSTANCE.visualRpm(blockEntity);
        if (shown != null) RollingWheels.INSTANCE.show(blockEntity, shown.floatValue());
    }
}
