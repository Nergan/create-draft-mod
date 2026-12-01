package com.createdraft.mod.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** The shaft mixin targets a Create class. Skip it when Create is not installed. */
public class CreateMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("LeashSpanMixin") || mixinClassName.endsWith("AssemblyLeashMixin")) {
            return true;
        }
        if (mixinClassName.endsWith("GhostVisualMixin")) {
            return present("flywheel", "dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual");
        }
        if (mixinClassName.endsWith("WheelMountRollMixin")) {
            return present("offroad", "dev.ryanhcode.offroad.content.blocks.wheel_mount.WheelMountBlockEntity");
        }
        return present("create", "com.simibubi.create.content.kinetics.base.KineticBlockEntity");
    }

    /**
     * Class.forName here loads the mixin target before Mixin can transform it.
     * KineticBlockEntity pulls in SyncedBlockEntity, and the ghost mixin then
     * reports that the class was loaded too early and never applies.
     */
    private static boolean present(String modId, String binaryName) {
        try {
            if (net.neoforged.fml.ModList.get().isLoaded(modId)) return true;
        } catch (Throwable ignored) {
        }
        String path = binaryName.replace('.', '/') + ".class";
        return CreateMixinPlugin.class.getClassLoader().getResource(path) != null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
