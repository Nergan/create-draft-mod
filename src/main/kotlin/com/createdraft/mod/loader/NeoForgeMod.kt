package com.createdraft.mod.loader

import com.createdraft.mod.CreateDraftMod
import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.client.DraftClient
import com.createdraft.mod.config.DraftServerConfig
import com.createdraft.mod.cruise.CruisePayload
import com.createdraft.mod.shaft.ModContent
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent
import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.ModContainer
import net.neoforged.fml.common.Mod
import net.neoforged.fml.config.ModConfig
import net.neoforged.fml.loading.FMLEnvironment

@Mod(CreateDraftMod.MOD_ID)
class NeoForgeMod(modBus: IEventBus, container: ModContainer) {
    init {
        CreateDraftMod.LOGGER.info("Initializing Create Draft ({})", CreateDraftMod.MOD_ID)
        ModAttachments.ATTACHMENT_TYPES.register(modBus)
        ModContent.ENTITIES.register(modBus)
        container.registerConfig(ModConfig.Type.SERVER, DraftServerConfig.SPEC)
        DraftEvents.register()
        modBus.addListener(::registerPayloads)
        if (FMLEnvironment.dist == Dist.CLIENT) DraftClient.init(modBus, container)
    }

    private fun registerPayloads(event: RegisterPayloadHandlersEvent) {
        event.registrar(CreateDraftMod.MOD_ID).playToServer(
            CruisePayload.TYPE,
            CruisePayload.STREAM,
            CruisePayload::handle,
        )
    }
}
