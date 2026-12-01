package com.createdraft.mod.mixin;

import com.createdraft.mod.harness.FenceFollow;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sable moves the fence and leaves the lead behind. The hitch stores the block
 * position, so it has to hear both the move into a ship and the move back out.
 */
@Mixin(value = SubLevelAssemblyHelper.class, remap = false)
public abstract class AssemblyLeashMixin {
    @Inject(method = "moveBlocks", at = @At("HEAD"), remap = false)
    private static void createdraft$remember(
            ServerLevel level,
            SubLevelAssemblyHelper.AssemblyTransform transform,
            Iterable<BlockPos> blocks,
            CallbackInfo callback
    ) {
        FenceFollow.INSTANCE.remember(level, blocks);
    }

    @Inject(method = "moveBlocks", at = @At("RETURN"), remap = false)
    private static void createdraft$retarget(
            ServerLevel level,
            SubLevelAssemblyHelper.AssemblyTransform transform,
            Iterable<BlockPos> blocks,
            CallbackInfo callback
    ) {
        FenceFollow.INSTANCE.retarget(transform);
    }
}
