package com.createdraft.mod.client

import com.createdraft.mod.cruise.CruisePayload
import com.createdraft.mod.cruise.VanillaMounts
import com.createdraft.mod.shaft.ModContent
import com.createdraft.mod.shaft.ShaftHitchEntity
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.entity.EntityRenderer
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.resources.ResourceLocation
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.ModContainer
import net.neoforged.neoforge.client.event.ClientTickEvent
import net.neoforged.neoforge.client.event.EntityRenderersEvent
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent
import net.neoforged.neoforge.client.gui.ConfigurationScreen
import net.neoforged.neoforge.client.gui.IConfigScreenFactory
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.network.PacketDistributor

object DraftClient {
    private const val DOUBLE_TAP_MS = 400L
    private var forwardWasDown = false
    private var lastForwardTap = 0L
    private var stickyForward = false
    private var announcedVehicle = Int.MIN_VALUE

    fun init(modBus: IEventBus, container: ModContainer) {
        container.registerExtensionPoint(
            IConfigScreenFactory::class.java,
            IConfigScreenFactory { _, parent -> ConfigurationScreen(container, parent) },
        )
        modBus.addListener(::renderers)
        val bus = NeoForge.EVENT_BUS
        bus.addListener(::onClientTick)
        bus.addListener(::onMovement)
    }

    private fun onClientTick(event: ClientTickEvent.Post) {
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player ?: return
        val vehicle = player.vehicle
        val riding = vehicle != null && VanillaMounts.isVanillaMount(vehicle)
        if (vehicle != null && riding && stickyForward && vehicle.id != announcedVehicle) {
            announcedVehicle = vehicle.id
            PacketDistributor.sendToServer(CruisePayload(true))
        }
        if (!riding) announcedVehicle = Int.MIN_VALUE
        val down = minecraft.options.keyUp.isDown
        val pressed = down && !forwardWasDown
        forwardWasDown = down
        if (!riding) return
        if (minecraft.options.keyDown.isDown && stickyForward) {
            setSticky(false)
            return
        }
        if (!pressed) return
        val now = System.currentTimeMillis()
        if (now - lastForwardTap <= DOUBLE_TAP_MS) {
            setSticky(!stickyForward)
            lastForwardTap = 0L
        } else {
            lastForwardTap = now
        }
    }

    private fun onMovement(event: MovementInputUpdateEvent) {
        if (!stickyForward || event.entity.vehicle == null) return
        event.input.up = true
        if (event.input.forwardImpulse < 1.0f) event.input.forwardImpulse = 1.0f
    }

    private fun setSticky(active: Boolean) {
        stickyForward = active
        PacketDistributor.sendToServer(CruisePayload(active))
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
