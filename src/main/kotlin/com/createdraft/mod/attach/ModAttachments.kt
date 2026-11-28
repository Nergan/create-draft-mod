package com.createdraft.mod.attach

import com.createdraft.mod.CreateDraftMod
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.entity.Entity
import net.neoforged.neoforge.attachment.AttachmentType
import net.neoforged.neoforge.attachment.IAttachmentHolder
import net.neoforged.neoforge.attachment.IAttachmentSerializer
import net.neoforged.neoforge.registries.DeferredRegister
import net.neoforged.neoforge.registries.NeoForgeRegistries
import java.util.function.Supplier

object ModAttachments {
    val ATTACHMENT_TYPES: DeferredRegister<AttachmentType<*>> =
        DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, CreateDraftMod.MOD_ID)

    val DRAFT: Supplier<AttachmentType<DraftState>> = ATTACHMENT_TYPES.register(
        "draft",
        Supplier {
            AttachmentType.builder(::DraftState)
                .serialize(object : IAttachmentSerializer<CompoundTag, DraftState> {
                    override fun read(
                        holder: IAttachmentHolder,
                        tag: CompoundTag,
                        provider: HolderLookup.Provider,
                    ): DraftState = DraftState.load(tag)

                    override fun write(attachment: DraftState, provider: HolderLookup.Provider): CompoundTag =
                        attachment.save()
                })
                .build()
        },
    )

    fun peek(entity: Entity): DraftState? {
        val type = DRAFT.get()
        if (!entity.hasData(type)) return null
        return entity.getData(type)
    }

    fun getOrCreate(entity: Entity): DraftState = entity.getData(DRAFT)
}
