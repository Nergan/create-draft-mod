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
            try {
                Class.forName(
                        "dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual",
                        false,
                        CreateMixinPlugin.class.getClassLoader()
                );
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
        try {
            Class.forName(
                    "com.simibubi.create.content.kinetics.base.KineticBlockEntity",
                    false,
                    CreateMixinPlugin.class.getClassLoader()
            );
            return true;
        } catch (Throwable ignored) {
            return false;
        }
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
