package com.createdraft.mod.client

import com.createdraft.mod.shaft.ModContent
import com.createdraft.mod.shaft.ShaftHitchEntity
import net.minecraft.client.renderer.entity.EntityRenderer
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.resources.ResourceLocation
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.client.event.EntityRenderersEvent

object DraftClient {
    fun init(modBus: IEventBus) {
        modBus.addListener(::renderers)
    }

    private fun renderers(event: EntityRenderersEvent.RegisterRenderers) {
        event.registerEntityRenderer(ModContent.SHAFT_HITCH.get(), ::ShaftHitchRenderer)
    }
}

private class ShaftHitchRenderer(context: EntityRendererProvider.Context) : EntityRenderer<ShaftHitchEntity>(context) {
    override fun getTextureLocation(entity: ShaftHitchEntity): ResourceLocation {
        return ResourceLocation.withDefaultNamespace("textures/misc/white.png")
    }
}
