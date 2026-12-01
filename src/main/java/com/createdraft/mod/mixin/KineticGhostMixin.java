package com.createdraft.mod.mixin;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A kinetic update sent after the block is already air makes the client draw
 * the block again. That leftover is the phantom cog, shaft, and the other
 * mechanisms on the same removal.
 */
@Mixin(targets = "com.simibubi.create.foundation.blockEntity.SyncedBlockEntity", remap = false)
public abstract class KineticGhostMixin {
    @Inject(method = "sendData", at = @At("HEAD"), cancellable = true, remap = false)
    private void createdraft$skipWhenTheBlockIsGone(CallbackInfo callback) {
        BlockEntity self = (BlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level == null) return;
        BlockState world = level.getBlockState(self.getBlockPos());
        if (self.isRemoved() || world.isAir() || !world.hasBlockEntity()) callback.cancel();
    }
}
