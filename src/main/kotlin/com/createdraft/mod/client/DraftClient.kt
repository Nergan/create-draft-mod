package com.createdraft.mod.client

import com.createdraft.mod.shaft.ModContent
import com.createdraft.mod.shaft.ShaftHitchEntity
import net.minecraft.client.renderer.entity.EntityRenderer
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.resources.ResourceLocation
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.ModContainer
import net.neoforged.neoforge.client.event.EntityRenderersEvent
import net.neoforged.neoforge.client.gui.ConfigurationScreen
import net.neoforged.neoforge.client.gui.IConfigScreenFactory

object DraftClient {
    fun init(modBus: IEventBus, container: ModContainer) {
        container.registerExtensionPoint(
            IConfigScreenFactory::class.java,
            IConfigScreenFactory { _, parent -> ConfigurationScreen(container, parent) },
        )
        modBus.addListener(::renderers)
    }

    private fun renderers(event: EntityRenderersEvent.RegisterRenderers) {
        event.registerEntityRenderer(ModContent.SHAFT_HITCH.get(), ::ShaftHitchRenderer)
    }
}

private class ShaftHitchRenderer(context: EntityRendererProvider.Context) : EntityRenderer<ShaftHitchEntity>(context) {
    init {
        shadowRadius = 0f
    }

    override fun getTextureLocation(entity: ShaftHitchEntity): ResourceLocation {
        return ResourceLocation.withDefaultNamespace("textures/misc/white.png")
    }
}
