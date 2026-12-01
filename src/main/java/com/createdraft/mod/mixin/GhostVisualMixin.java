package com.createdraft.mod.mixin;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * A kinetic visual stays on the client when the block is already gone.
 * Flywheel only drops it from the block entity's removal, and a late chunk
 * update can put the visual back on air. If the block at that position is no
 * longer this one, drop the visual.
 */
@Mixin(targets = "dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual", remap = false)
public abstract class GhostVisualMixin {
    private static Method createdraft$getManager;
    private static Method createdraft$blockEntities;
    private static Method createdraft$queueRemove;
    private static boolean createdraft$lookupFailed;

    @Inject(method = "isVisible", at = @At("HEAD"), cancellable = true, remap = false)
    private void createdraft$dropWhenTheBlockIsGone(CallbackInfoReturnable<Boolean> callback) {
        BlockEntity blockEntity = (BlockEntity) createdraft$field(this, "blockEntity");
        BlockState captured = (BlockState) createdraft$field(this, "blockState");
        if (blockEntity == null || captured == null) return;
        Level level = blockEntity.getLevel();
        if (level == null || !level.isClientSide()) return;
        BlockState world = level.getBlockState(blockEntity.getBlockPos());
        if (world.is(captured.getBlock())) return;
        createdraft$remove(level, blockEntity);
        callback.setReturnValue(false);
    }

    private static void createdraft$remove(Level level, BlockEntity blockEntity) {
        if (createdraft$lookupFailed) return;
        try {
            if (createdraft$queueRemove == null) {
                Class<?> managerType = Class.forName("dev.engine_room.flywheel.api.visualization.VisualizationManager");
                createdraft$getManager = managerType.getMethod("get", net.minecraft.world.level.LevelAccessor.class);
                createdraft$blockEntities = managerType.getMethod("blockEntities");
                Class<?> visuals = Class.forName("dev.engine_room.flywheel.api.visualization.VisualManager");
                createdraft$queueRemove = visuals.getMethod("queueRemove", Object.class);
            }
            Object manager = createdraft$getManager.invoke(null, level);
            if (manager == null) return;
            Object blockEntities = createdraft$blockEntities.invoke(manager);
            if (blockEntities == null) return;
            createdraft$queueRemove.invoke(blockEntities, blockEntity);
        } catch (Throwable ignored) {
            createdraft$lookupFailed = true;
        }
    }

    private static Object createdraft$field(Object self, String name) {
        Class<?> type = self.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(self);
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (IllegalAccessException ignored) {
                return null;
            }
        }
        return null;
    }
}
