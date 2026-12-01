package com.createdraft.mod.client

import com.createdraft.mod.cruise.CruisePayload
import com.createdraft.mod.cruise.VanillaMounts
import com.createdraft.mod.shaft.ModContent
import com.createdraft.mod.shaft.ShaftHitchEntity
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Minecraft
import net.minecraft.client.model.LeashKnotModel
import net.minecraft.client.model.geom.ModelLayers
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.entity.EntityRenderer
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Leashable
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
    private const val DOUBLE_TAP_TICKS = 7
    private var clientTick = 0
    private var forwardWasDown = false
    private var otherWasDown = false
    private var cruiseArmed = false
    private var lastForwardTap = Int.MIN_VALUE / 2
    private var stickyForward = false
    private var announcedVehicle = Int.MIN_VALUE
    private var lastLeashed = false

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
        clientTick++
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player ?: return
        val options = minecraft.options
        val vehicle = player.vehicle
        val riding = vehicle != null && VanillaMounts.canSteer(vehicle)
        if (!riding) {
            if (stickyForward && !lastLeashed) show(false)
            stickyForward = false
            cruiseArmed = false
            announcedVehicle = Int.MIN_VALUE
            forwardWasDown = options.keyUp.isDown
            return
        }
        lastLeashed = vehicle is Leashable && vehicle.isLeashed
        if (stickyForward && vehicle.id != announcedVehicle) {
            announcedVehicle = vehicle.id
            PacketDistributor.sendToServer(CruisePayload(true))
        }
        val forward = options.keyUp.isDown
        val pressedForward = forward && !forwardWasDown
        forwardWasDown = forward
        val other = options.keyDown.isDown || options.keyLeft.isDown || options.keyRight.isDown ||
            options.keyJump.isDown || options.keyShift.isDown
        val pressedOther = other && !otherWasDown
        otherWasDown = other
        if (stickyForward) {
            if (pressedOther || (cruiseArmed && pressedForward)) {
                setSticky(false)
                lastForwardTap = clientTick
                return
            }
            if (!forward) cruiseArmed = true
        }
        if (!pressedForward || stickyForward) return
        if (clientTick - lastForwardTap <= DOUBLE_TAP_TICKS) {
            setSticky(true)
            lastForwardTap = Int.MIN_VALUE / 2
        } else {
            lastForwardTap = clientTick
        }
    }

    private fun onMovement(event: MovementInputUpdateEvent) {
        val vehicle = event.entity.vehicle ?: return
        if (!stickyForward || !VanillaMounts.canSteer(vehicle)) return
        event.input.up = true
        if (event.input.forwardImpulse < 1.0f) event.input.forwardImpulse = 1.0f
    }

    private fun setSticky(active: Boolean) {
        if (stickyForward == active) return
        stickyForward = active
        cruiseArmed = false
        if (active) announcedVehicle = Minecraft.getInstance().player?.vehicle?.id ?: announcedVehicle
        PacketDistributor.sendToServer(CruisePayload(active))
        show(active)
    }

    private fun show(active: Boolean) {
        val player = Minecraft.getInstance().player ?: return
        val key = if (active) "createdraft.cruise.on" else "createdraft.cruise.off"
        player.displayClientMessage(Component.translatable(key), true)
    }

    private fun renderers(event: EntityRenderersEvent.RegisterRenderers) {
        event.registerEntityRenderer(ModContent.SHAFT_HITCH.get(), ::ShaftHitchRenderer)
    }
}

private class ShaftHitchRenderer(context: EntityRendererProvider.Context) : EntityRenderer<ShaftHitchEntity>(context) {
    private val knot = LeashKnotModel<ShaftHitchEntity>(context.bakeLayer(ModelLayers.LEASH_KNOT))

    init {
        shadowRadius = 0f
    }

    override fun render(
        entity: ShaftHitchEntity,
        entityYaw: Float,
        partialTick: Float,
        poseStack: PoseStack,
        buffer: MultiBufferSource,
        packedLight: Int,
    ) {
        val offset = entity.holdOffset()
        poseStack.pushPose()
        // Как у ванильного узла: куб y=-8..0 после отражения сидит центром на точке верёвки.
        poseStack.translate(offset.x, offset.y - 0.25, offset.z)
        poseStack.scale(-1.0f, -1.0f, 1.0f)
        knot.setupAnim(entity, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f)
        val consumer = buffer.getBuffer(knot.renderType(KNOT_TEXTURE))
        knot.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, -1)
        poseStack.popPose()
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight)
    }

    override fun getTextureLocation(entity: ShaftHitchEntity): ResourceLocation = KNOT_TEXTURE

    companion object {
        private val KNOT_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/lead_knot.png")
    }
}
