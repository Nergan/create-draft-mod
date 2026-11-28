package com.createdraft.mod.harness

import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.config.DraftServerConfig
import com.createdraft.mod.config.DraftSettings
import com.createdraft.mod.logic.DraftForce
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceLocation
import net.minecraft.tags.TagKey
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.animal.FlyingAnimal
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3

object DraftHarness {
    fun onEntityTick(entity: Entity) {
        if (entity.level().isClientSide || entity !is LivingEntity) return
        val settings = DraftServerConfig.snapshot()
        if (!settings.enabled) return
        val link = HarnessFinder.find(entity) ?: return
        val motion = SableImpulse.worldDisplacement(entity)
        val typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.type).toString()
        HarnessBuffer.put(
            HarnessSample(
                mob = entity,
                subLevel = link.subLevel,
                anchor = link.anchor,
                uuid = entity.uuid,
                flying = entity is FlyingAnimal || entity.isFallFlying,
                inWater = entity.isInWater || entity.isUnderWater,
                typeId = typeId,
                tagIds = matchingTags(entity, settings.rules),
                strengthAmplifier = entity.getEffect(MobEffects.DAMAGE_BOOST)?.amplifier,
                slownessAmplifier = entity.getEffect(MobEffects.MOVEMENT_SLOWDOWN)?.amplifier,
                worldDx = motion.x,
                worldDy = motion.y,
                worldDz = motion.z,
            ),
        )
    }

    fun flush() {
        val samples = HarnessBuffer.drain()
        if (samples.isEmpty()) return
        val settings = DraftServerConfig.snapshot()
        if (!settings.enabled) return
        val byShip = samples.groupBy { it.subLevel.uniqueId }
        for (group in byShip.values) {
            pushShip(group, settings)
        }
    }

    private fun pushShip(group: List<HarnessSample>, settings: DraftSettings) {
        val alive = group.filter { it.mob.isAlive && !it.mob.isRemoved }
        if (alive.isEmpty()) return
        val body = SableImpulse.bodyVelocityBlocksPerTick(alive.first().subLevel)
        val prepared = alive.map { sample -> prepare(sample, body, settings) }
        val restingMatters = settings.fatigueIntervalTicks > 0
        val eligible = prepared.filter { item ->
            item.strength > 0.0 && item.moving && !(restingMatters && item.restTicks > 0)
        }
        val chosen = DraftForce.selectFirst(eligible.map { it.sample.uuid }, settings.maxMobs)
        for (item in prepared) {
            val selected = item.sample.uuid in chosen
            val fatigue = DraftForce.tickFatigue(
                workTicks = item.workTicks,
                restTicks = item.restTicks,
                selectedAndMoving = selected,
                interval = settings.fatigueIntervalTicks,
                restDuration = settings.restDurationTicks,
            )
            item.state.workTicks = fatigue.workTicks
            item.state.restTicks = fatigue.restTicks
            if (fatigue.restStarted) {
                FatigueEffects.beginRest(item.sample.mob, settings.restDurationTicks)
            }
            if (!fatigue.applyForce) continue
            val local = SableImpulse.toLocalDirection(item.sample.subLevel, Vec3(item.dx, item.dy, item.dz))
            val impulse = DraftForce.cappedImpulse(local.x, local.y, local.z, item.strength) ?: continue
            SableImpulse.applyLocalImpulse(
                item.sample.subLevel,
                item.sample.anchor,
                Vec3(impulse.x, impulse.y, impulse.z),
            )
        }
    }

    private fun prepare(sample: HarnessSample, body: Vec3, settings: DraftSettings): Prepared {
        val state = ModAttachments.getOrCreate(sample.mob)
        val relative = DraftForce.relativeMotion(
            sample.worldDx,
            sample.worldDy,
            sample.worldDz,
            body.x,
            body.y,
            body.z,
        )
        val dy = if (sample.flying) relative.y else 0.0
        val base = DraftForce.resolveStrength(sample.typeId, sample.tagIds, settings.rules, settings.defaultStrength)
        val strength = base *
            DraftForce.potionScale(sample.strengthAmplifier, sample.slownessAmplifier, settings.potionMultiplier) *
            DraftForce.environmentScale(sample.inWater, settings.waterMultiplier)
        val moving = DraftForce.speed(relative.x, dy, relative.z) >= DraftForce.MIN_SPEED
        return Prepared(
            sample = sample,
            state = state,
            dx = relative.x,
            dy = dy,
            dz = relative.z,
            strength = strength.coerceAtLeast(0.0),
            moving = moving,
            workTicks = state.workTicks,
            restTicks = state.restTicks,
        )
    }

    private fun matchingTags(entity: Entity, rules: List<DraftForce.StrengthRule>): Set<String> {
        val found = HashSet<String>()
        for (rule in rules) {
            if (!rule.tag) continue
            val id = ResourceLocation.tryParse(rule.id) ?: continue
            val key = TagKey.create(Registries.ENTITY_TYPE, id)
            if (entity.type.`is`(key)) found.add(rule.id)
        }
        return found
    }

    private data class Prepared(
        val sample: HarnessSample,
        val state: com.createdraft.mod.attach.DraftState,
        val dx: Double,
        val dy: Double,
        val dz: Double,
        val strength: Double,
        val moving: Boolean,
        val workTicks: Int,
        val restTicks: Int,
    )
}
