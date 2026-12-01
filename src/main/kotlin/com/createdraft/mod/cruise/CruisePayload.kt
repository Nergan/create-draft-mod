package com.createdraft.mod.cruise

import com.createdraft.mod.CreateDraftMod
import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.logic.DraftForce
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.PathfinderMob
import net.neoforged.neoforge.network.handling.IPayloadContext

class CruisePayload(val active: Boolean) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<CruisePayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<CruisePayload>(
            ResourceLocation.fromNamespaceAndPath(CreateDraftMod.MOD_ID, "cruise"),
        )
        val STREAM: StreamCodec<RegistryFriendlyByteBuf, CruisePayload> = StreamCodec.of(
            { buf, value -> buf.writeBoolean(value.active) },
            { buf -> CruisePayload(buf.readBoolean()) },
        )

        fun handle(payload: CruisePayload, context: IPayloadContext) {
            context.enqueueWork {
                val player = context.player()
                val mount = player.vehicle as? PathfinderMob ?: return@enqueueWork
                if (!VanillaMounts.isVanillaMount(mount)) return@enqueueWork
                val state = ModAttachments.getOrCreate(mount)
                state.cruise = payload.active
                if (!payload.active) return@enqueueWork
                val look = player.lookAngle
                val (x, z) = DraftForce.cruiseDirection(0.0, 0.0, look.x, look.z)
                state.cruiseX = x
                state.cruiseZ = z
            }
        }
    }
}
