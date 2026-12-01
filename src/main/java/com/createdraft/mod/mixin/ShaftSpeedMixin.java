package com.createdraft.mod.mixin;

import com.createdraft.mod.logic.ShaftDrive;
import com.createdraft.mod.shaft.ShaftTargets;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A Create shaft reports no generated speed, so the network clears any speed
 * written from outside. While a mob is turning this block, the shaft is the source.
 */
@Mixin(targets = "com.simibubi.create.content.kinetics.base.KineticBlockEntity", remap = false)
public class ShaftSpeedMixin {
    @Inject(method = "getGeneratedSpeed", at = @At("HEAD"), cancellable = true, remap = false)
    private void createdraft$generatedSpeed(CallbackInfoReturnable<Float> callback) {
        Float rpm = createdraft$rpm();
        if (rpm != null) callback.setReturnValue(rpm);
    }

    @Inject(method = "calculateAddedStressCapacity", at = @At("HEAD"), cancellable = true, remap = false)
    private void createdraft$capacity(CallbackInfoReturnable<Float> callback) {
        if (createdraft$rpm() != null) {
            callback.setReturnValue(ShaftDrive.STRESS_CAPACITY * createdraft$crew());
        }
    }

    private Float createdraft$rpm() {
        BlockEntity self = (BlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level == null) return null;
        BlockPos pos = self.getBlockPos();
        ResourceLocation dimension = level.dimension().location();
        return ShaftTargets.INSTANCE.rpm(dimension, pos);
    }

    private int createdraft$crew() {
        BlockEntity self = (BlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level == null) return 1;
        return ShaftTargets.INSTANCE.crew(level.dimension().location(), self.getBlockPos());
    }
}
