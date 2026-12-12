package io.github.sevgjan.racer

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RaceTest {
    /** A careful bot clears every stage with every car on the clock, so the stages are fair. Prints the margins. */
    @Test
    fun everyLegCanBeCleared() {
        for (car in Car.entries) for (leg in LEGS.indices) for (seed in 1L..3L) {
            val race = Race(car, leg, 0, seed)
            val c = Controls()
            var ticks = 0
            while (race.phase == Phase.RACING && ticks < 60 * TPS * 4) {
                race.autopilot(c)
                race.step(c)
                race.events.clear()
                ticks++
            }
            println("${car.label} stage ${leg + 1} seed $seed: ${race.phase} after ${ticks / TPS}s, ${race.seconds}s left, rivals ${race.rivalsPassed}, score ${race.score}")
            assertEquals(Phase.CLEAR, race.phase, "${car.label} could not clear stage ${leg + 1} (seed $seed)")
            assertEquals(LEGS[leg].rivals, race.rivalsPassed)
        }
    }

    @Test
    fun standingStillRunsOutOfTime() {
        val race = Race(Car.ARDESIA, 0, 0, 1)
        val c = Controls().apply { brakeKey = true }
        repeat(70 * TPS) { race.step(c) }
        assertEquals(Phase.TIME_UP, race.phase)
        assertTrue(RaceEvent.TIME_UP in race.events)
    }

    /** Writes frames of every stage and the other screens to build/art/ as PGM, for reviewing the art. */
    @Test
    fun sceneSheet() {
        val dir = File("build/art").apply { mkdirs() }
        val frames = ArrayList<Screen>()
        for (leg in LEGS.indices) {
            val race = Race(Car.entries[leg % 3], leg, 0, 7)
            val c = Controls()
            repeat(900) { race.autopilot(c); race.step(c); race.events.clear() }
            frames += Screen(Race.H).also { race.render(it) }
        }
        frames += Screen(Scenes.TITLE_H).also { Scenes.title(it, 30, 12840) }
        for (car in Car.entries) frames += Screen(Scenes.GARAGE_H).also { Scenes.garage(it, car, 0, car == Car.RAZZO) }
        frames += Screen(Scenes.RESULTS_H).also { Scenes.results(it, listOf("STAGE 2", "CLEAR"), listOf(Scenes.Line("TIME LEFT", "12", "1200")), 7430, 99) }
        val cols = 4
        val rows = (frames.size + cols - 1) / cols
        val cellH = Race.H + 4
        val w = cols * (W + 4)
        val h = rows * cellH
        val out = StringBuilder("P2\n$w $h\n255\n")
        for (y in 0 until h) {
            for (x in 0 until w) {
                val f = frames.getOrNull((y / cellH) * cols + x / (W + 4))
                val v = f?.get(x % (W + 4), y % cellH) ?: OFF
                out.append(if (x % (W + 4) >= W || y % cellH >= (f?.h ?: 0)) 40 else when (v) { ON -> 255; DIM -> 110; else -> 0 }).append(' ')
            }
            out.append('\n')
        }
        File(dir, "scenes.pgm").writeText(out.toString())
    }
}
