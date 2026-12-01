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
import net.minecraft.world.entity.FlyingMob
import net.minecraft.world.entity.animal.FlyingAnimal
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3

object DraftHarness {
    fun onEntityTick(entity: Entity) {
        if (entity.level().isClientSide || entity !is LivingEntity) return
        val settings = DraftServerConfig.snapshot()
        if (!settings.enabled) return
        val link = HarnessFinder.find(entity) ?: return
        val mobWorld = SableImpulse.worldPoint(entity.level(), entity.position())
        val offset = mobWorld.subtract(link.anchor)
        // Phantom extends FlyingMob and does not implement FlyingAnimal. That
        // interface is bees and parrots. A ridden phantom was treated as walking,
        // so the lead never asked for an upward pull.
        val flying = entity is FlyingMob || entity is FlyingAnimal || entity.isFallFlying
        val leashY = if (flying) offset.y else 0.0
        val state = ModAttachments.peek(entity)
        val typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.type).toString()
        HarnessBuffer.put(
            HarnessSample(
                mob = entity,
                subLevel = link.subLevel,
                anchor = link.anchor,
                uuid = entity.uuid,
                flying = flying,
                inWater = entity.isInWater || entity.isUnderWater,
                typeId = typeId,
                tagIds = matchingTags(entity, settings.rules),
                strengthAmplifier = entity.getEffect(MobEffects.DAMAGE_BOOST)?.amplifier,
                slownessAmplifier = entity.getEffect(MobEffects.MOVEMENT_SLOWDOWN)?.amplifier,
                leashX = offset.x,
                leashY = leashY,
                leashZ = offset.z,
                leashDistance = DraftForce.speed(offset.x, leashY, offset.z),
                working = entity.controllingPassenger is net.minecraft.world.entity.player.Player || state?.cruise == true,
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
        val prepared = alive.map { sample -> prepare(sample, settings) }
        val restingMatters = settings.fatigueIntervalTicks > 0
        val eligible = prepared.filter { item ->
            item.strength > 0.0 && item.moving && !(restingMatters && item.restTicks > 0)
        }
        val chosen = DraftForce.selectFirst(eligible.map { it.sample.uuid }, settings.maxMobs)
        val pulls = ArrayList<Pull>()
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
            val raw = DraftForce.tensionDeltaV(item.distance, item.strength) ?: continue
            val scale = DraftForce.pullScale(settings.pullMultiplier)
            val upward = if (item.distance > 1.0e-6) item.dy / item.distance else 0.0
            val lift = if (item.sample.flying) DraftForce.liftSupport(raw, upward) * scale else 0.0
            pulls.add(Pull(item, raw * scale, lift, scale))
        }
        var bestLift = 0.0
        var bestIndex = -1
        for (index in pulls.indices) {
            val lift = pulls[index].lift
            if (lift > bestLift) {
                bestLift = lift
                bestIndex = index
            }
        }
        for (index in pulls.indices) {
            val pull = pulls[index]
            val local = SableImpulse.toLocalDirection(
                pull.item.sample.subLevel,
                Vec3(pull.item.dx, pull.item.dy, pull.item.dz),
            )
            val lift = if (index == bestIndex) bestLift else 0.0
            SableImpulse.applyPull(
                pull.item.sample.subLevel,
                pull.item.sample.anchor,
                local,
                pull.deltaV,
                lift,
                DraftForce.PULL_IMPULSE_CAP * pull.scale,
            )
        }
    }

    private fun prepare(sample: HarnessSample, settings: DraftSettings): Prepared {
        val state = ModAttachments.getOrCreate(sample.mob)
        val base = DraftForce.resolveStrength(sample.typeId, sample.tagIds, settings.rules, settings.defaultStrength)
        val strength = base *
            DraftForce.potionScale(sample.strengthAmplifier, sample.slownessAmplifier, settings.potionMultiplier) *
            DraftForce.environmentScale(sample.inWater, settings.waterMultiplier)
        val moving = sample.working && sample.leashDistance > DraftForce.LEASH_SLACK
        return Prepared(
            sample = sample,
            state = state,
            dx = sample.leashX,
            dy = sample.leashY,
            dz = sample.leashZ,
            distance = sample.leashDistance,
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

    private data class Pull(val item: Prepared, val deltaV: Double, val lift: Double, val scale: Double)

    private data class Prepared(
        val sample: HarnessSample,
        val state: com.createdraft.mod.attach.DraftState,
        val dx: Double,
        val dy: Double,
        val dz: Double,
        val distance: Double,
        val strength: Double,
        val moving: Boolean,
        val workTicks: Int,
        val restTicks: Int,
    )
}
