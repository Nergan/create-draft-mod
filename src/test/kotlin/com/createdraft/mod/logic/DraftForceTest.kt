package com.createdraft.mod.logic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class DraftForceTest {
    @Test
    fun typeBeatsTagAndTagsTakeTheGreaterValue() {
        val parsed = DraftForce.parseRules(
            listOf(
                "minecraft:horse=140",
                "#minecraft:raiders=30",
                "#minecraft:undead=80",
                "not a rule",
                "// comment",
            ),
        )
        assertEquals(1, parsed.skipped)
        assertEquals(3, parsed.rules.size)
        assertEquals(
            140.0,
            DraftForce.resolveStrength("minecraft:horse", setOf("minecraft:raiders"), parsed.rules, 40.0),
        )
        assertEquals(
            80.0,
            DraftForce.resolveStrength("minecraft:zombie", setOf("minecraft:raiders", "minecraft:undead"), parsed.rules, 40.0),
        )
        assertEquals(40.0, DraftForce.resolveStrength("minecraft:pig", emptySet(), parsed.rules, 40.0))
    }

    @Test
    fun potionAndWaterScaleTheStrength() {
        assertEquals(1.5, DraftForce.potionScale(0, null, 0.5), 1.0e-9)
        assertEquals(2.0, DraftForce.potionScale(1, null, 0.5), 1.0e-9)
        assertEquals(1.0 / 1.5, DraftForce.potionScale(null, 0, 0.5), 1.0e-9)
        assertEquals(1.0, DraftForce.potionScale(0, 0, 0.5), 1.0e-9)
        assertEquals(0.6, DraftForce.environmentScale(true, 0.6))
        assertEquals(1.0, DraftForce.environmentScale(false, 0.6))
    }

    @Test
    fun impulseFollowsMotionAndStopsAtTheStrengthCap() {
        val impulse = DraftForce.cappedImpulse(0.3, 0.0, 0.4, 140.0)
        requireNotNull(impulse)
        assertEquals(140.0, impulse.length(), 1.0e-9)
        assertTrue(impulse.x > 0.0 && impulse.z > 0.0)
        assertNull(DraftForce.cappedImpulse(0.0, 0.0, 0.0, 140.0))
        assertNull(DraftForce.cappedImpulse(1.0, 0.0, 0.0, 0.0))
    }

    @Test
    fun relativeMotionSubtractsTheContraption() {
        val relative = DraftForce.relativeMotion(0.4, 0.1, 0.0, 0.4, 0.0, 0.0)
        assertEquals(0.0, relative.x, 1.0e-9)
        assertEquals(0.1, relative.y, 1.0e-9)
    }

    @Test
    fun onlyTheFirstSortedMobsAreKept() {
        assertEquals(setOf("a", "b"), DraftForce.selectFirst(listOf("c", "a", "b", "a"), 2))
        assertTrue(DraftForce.selectFirst(listOf("a"), 0).isEmpty())
    }

    @Test
    fun fatigueRestsThenWorksAgain() {
        val start = DraftForce.tickFatigue(2, 0, true, 3, 2)
        assertTrue(start.restStarted)
        assertFalse(start.applyForce)
        assertEquals(2, start.restTicks)
        val resting = DraftForce.tickFatigue(0, 1, true, 3, 2)
        assertEquals(0, resting.restTicks)
        assertFalse(resting.applyForce)
        val fresh = DraftForce.tickFatigue(0, 0, true, 3, 2)
        assertTrue(fresh.applyForce)
        assertEquals(1, fresh.workTicks)
        val paused = DraftForce.tickFatigue(1, 0, false, 3, 2)
        assertEquals(1, paused.workTicks)
        assertFalse(paused.applyForce)
    }

    @Test
    fun zeroIntervalDisablesFatigue() {
        val tick = DraftForce.tickFatigue(9, 4, true, 0, 2)
        assertTrue(tick.applyForce)
        assertEquals(0, tick.restTicks)
        assertEquals(0, tick.workTicks)
    }

    @Test
    fun aTautLeadPullsAndASlackLeadDoesNot() {
        assertNull(DraftForce.tensionDeltaV(2.0, 140.0))
        assertNull(DraftForce.tensionDeltaV(3.0, 140.0))
        assertEquals(0.42, DraftForce.tensionDeltaV(7.0, 140.0)!!, 1.0e-9)
        assertEquals(0.06, DraftForce.tensionDeltaV(5.0, 40.0)!!, 1.0e-9)
        assertNull(DraftForce.tensionDeltaV(8.0, 0.0))
    }

    @Test
    fun aStepPullsALittleAndAJumpPullsNothing() {
        assertNull(DraftForce.pullDeltaV(0.01, 140.0))
        assertNull(DraftForce.pullDeltaV(4.0, 140.0))
        assertNull(DraftForce.pullDeltaV(0.2, 0.0))
        assertEquals(0.03, DraftForce.pullDeltaV(0.2, 40.0)!!, 1.0e-9)
        assertEquals(0.105, DraftForce.pullDeltaV(0.3, 140.0)!!, 1.0e-9)
        assertEquals(0.015, DraftForce.pullDeltaV(0.1, 40.0)!!, 1.0e-9)
    }

    @Test
    fun walkingAroundAShaftMakesRpm() {
        val rpm = ShaftDrive.rpm(3.0, 0.0, 0.0, 0.2)
        assertEquals(12.732395, rpm, 1.0e-4)
        assertEquals(0.0, ShaftDrive.rpm(0.2, 0.0, 0.0, 0.2))
        assertEquals(0.0, ShaftDrive.rpm(3.0, 0.0, 0.0, 0.0))
        assertTrue(ShaftDrive.rpm(0.0, 3.0, 0.2, 0.0) < 0.0)
        val ahead = ShaftDrive.orbitOffset(3.0, 0.0, 1)
        assertTrue(ahead.second > 0.0)
        assertEquals(3.0, kotlin.math.hypot(ahead.first, ahead.second), 1.0e-9)
        val back = ShaftDrive.orbitOffset(3.0, 0.0, -1)
        assertTrue(back.second < 0.0)
        assertTrue(ShaftDrive.commandedRpm(3.0, 0.14, -1) < 0.0)
        assertEquals(0.0, ShaftDrive.angleRpm(0.0, 0.0))
        assertEquals(9.5493, ShaftDrive.angleRpm(0.0, 0.05), 1.0e-3)
        assertTrue(ShaftDrive.angleRpm(0.05, 0.0) < 0.0)
        assertEquals(0.0, ShaftDrive.angleRpm(0.0, 2.0))
        val aim = ShaftDrive.orbitAim(3.0, 0.0, 1)
        assertTrue(aim.second > 0.5)
        assertEquals(3.0, kotlin.math.hypot(aim.first, aim.second), 1.0e-6)
        val reverseAim = ShaftDrive.orbitAim(3.0, 0.0, -1)
        assertTrue(reverseAim.second < -0.5)
        val step = ShaftDrive.orbitStep(3.0, 0.0, 1)
        assertTrue(step.second > 0.5)
        assertTrue(kotlin.math.abs(kotlin.math.hypot(step.first, step.second) - 3.0) < 0.25)
        assertEquals(0.0, ShaftDrive.facingYaw(3.0, 0.0, 1), 1.0e-6)
        assertEquals(180.0, kotlin.math.abs(ShaftDrive.facingYaw(3.0, 0.0, -1)), 1.0e-6)
        assertEquals(12.0, ShaftDrive.driveRpm(12.7, 1), 1.0e-6)
        assertEquals(-12.0, ShaftDrive.driveRpm(12.7, -1), 1.0e-6)
        assertEquals(0.0, ShaftDrive.driveRpm(0.4, 1), 1.0e-6)
        assertEquals(ShaftDrive.WALK_RPM, ShaftDrive.driveRpm(80.0, 1), 1.0e-6)
        assertEquals(24.0, ShaftDrive.teamRpm(listOf(12.0, 12.0), 1.0), 1.0e-6)
        assertEquals(24.0, ShaftDrive.teamRpm(listOf(12.0), 2.0), 1.0e-6)
        assertEquals(0.0, ShaftDrive.teamRpm(emptyList(), 1.0), 1.0e-6)
        assertEquals(0.0, ShaftDrive.teamRpm(listOf(12.0), 0.0), 1.0e-6)
        assertEquals(ShaftDrive.TEAM_CAP, ShaftDrive.teamRpm(listOf(40.0, 40.0), 2.0), 1.0e-6)
        assertTrue(ShaftDrive.opposed(listOf(12.0, -12.0)))
        assertTrue(!ShaftDrive.opposed(listOf(12.0, 0.0)))
        assertTrue(!ShaftDrive.opposed(listOf(12.0, 8.0)))
        val roll = ShaftDrive.rollRadians(0, 0.0, 0.0, 0.2, 1.125)
        assertEquals(-0.2 / 1.125, roll, 1.0e-9)
        assertEquals(0.0, ShaftDrive.rollRadians(0, 0.0, 0.0, 0.0, 1.125), 1.0e-9)
    }

    @Test
    fun flyingLeadCancelsWeightOnce() {
        assertEquals(0.0, DraftForce.liftSupport(0.12, 0.0), 1.0e-9)
        assertEquals(0.0, DraftForce.liftSupport(0.12, -1.0), 1.0e-9)
        assertEquals(1.0, DraftForce.liftSupport(DraftForce.TENSION_DELTA, 1.0), 1.0e-9)
        assertEquals(1.0, DraftForce.liftSupport(0.42, 1.0), 1.0e-9)
        assertEquals(0.5, DraftForce.liftSupport(DraftForce.TENSION_DELTA * 0.5, 1.0), 1.0e-9)
        assertEquals(0.5, DraftForce.liftSupport(DraftForce.TENSION_DELTA, 0.5), 1.0e-9)
        assertEquals(1.0, DraftForce.pullScale(1.0), 1.0e-9)
        assertEquals(4.0, DraftForce.pullScale(4.0), 1.0e-9)
        assertEquals(DraftForce.PULL_SCALE_MAX, DraftForce.pullScale(100.0), 1.0e-9)
        assertEquals(0.0, DraftForce.pullScale(0.0), 1.0e-9)
        assertEquals(0.0, DraftForce.pullScale(Double.NaN), 1.0e-9)
    }

    @Test
    fun cruisePrefersMotionThenLook() {
        val moving = DraftForce.cruiseDirection(0.0, 3.0, 1.0, 0.0)
        assertEquals(0.0, moving.first, 1.0e-9)
        assertEquals(1.0, moving.second, 1.0e-9)
        val looking = DraftForce.cruiseDirection(0.0, 0.0, -2.0, 0.0)
        assertEquals(-1.0, looking.first, 1.0e-9)
        assertTrue(abs(looking.second) < 1.0e-9)
        val fallback = DraftForce.cruiseDirection(0.0, 0.0, 0.0, 0.0)
        assertEquals(0.0, fallback.first)
        assertEquals(1.0, fallback.second)
    }
}
