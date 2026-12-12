package io.github.sevgjan.racer

import kotlin.math.roundToInt

/** The pixel screens around a race: title, garage, results and settings. */
object Scenes {
    const val TITLE_H = 76
    const val GARAGE_H = 84
    const val RESULTS_H = 80
    const val SETTINGS_H = 30

    /** The cars take turns in front of the sun. */
    fun title(s: Screen, t: Int, best: Int) {
        s.clear()
        for (i in 0 until 20) s.set((i * 37 + 3) % W, 2 + (i * 11) % 22, DIM)
        val x0 = italic(s, "RACER", 7)
        for (i in 0 until 4) s.hline(x0 - 16 + i, x0 - 5 - (i % 2) * 3, 9 + i * 3, ON)
        Sky.sun(s, 78, 54, 22, 26)
        Sky.ridge(s, (t * .1f).roundToInt(), 56, 7, 26, 3.3f)
        s.fill(0, 57, W, 19, OFF)
        for (x in 0 until W) if (((x + t * 2) / 5) % 2 == 1) s.set(x, 61, DIM)
        val car = Car.entries[(t / 240) % 3]
        Art.drawSide(s, car, 11, 34, t * .25f, car.side.small)
        val b = "BEST " + best.toString().padStart(6, '0')
        s.textRight(b, 105, 68, Font3)
    }

    /** A title in the big font, doubled and slanted, like a badge. */
    private fun italic(s: Screen, text: String, y: Int): Int {
        val tmp = Screen(15)
        tmp.text(text, 0, 0, Font5, ON, 2)
        val w = tmp.width(text, Font5, 2)
        val x0 = W / 2 - w / 2 + 2
        for (j in 0 until 15) {
            val sh = (15 - j) / 4
            for (i in 0 until W) if (tmp[i, j] == ON) s.set(x0 + i + sh - 2, y + j, ON)
        }
        return x0
    }

    /** One car, its name and three stats. [go] counts down while it drives off; [leg] names the stage it's for mid-race. */
    fun garage(s: Screen, car: Car, go: Int, locked: Boolean, leg: Int? = null, t: Int = 0) {
        s.clear()
        s.textCentered(if (leg == null) "GARAGE" else "STAGE ${leg + 1}", 2, Font3, DIM)
        s.textCentered(car.label, 9, Font5, if (locked) DIM else ON, 2)
        // The car sits on the same screen row as on the title (the garage is drawn 8 rows down).
        s.hline(0, W - 1, 23 + Art.GROUND, DIM)
        if (locked) {
            // A dim outline of what's to come.
            val p = car.side.small
            s.blit(p.sprite, 11, 26, only = DIM)
            for (wx in p.wheels) Art.wheel(s, (11 + wx).toFloat(), 26 + p.wheelY, p.r, .4f, dim = true)
            s.textCentered("LOCKED", 64, Font5)
            s.textCentered(if (car == Car.PASSERO) "CLEAR STAGE 2" else "CLEAR STAGE 3", 75, Font3, DIM)
            return
        }
        val gx = if (go > 0) 11 + ((40 - go) * (40 - go)) / 12 else 11
        Art.drawSide(s, car, gx, 26, if (go > 0) go * .5f else t * .25f, car.side.small)
        listOf("TOP SPEED", "ACCEL", "GRIP").forEachIndexed { i, l ->
            val y = 62 + i * 8
            s.text(l, 4, y, Font3, DIM)
            for (b in 0 until 5) {
                if (b < car.stats[i]) s.fill(52 + b * 11, y + 1, 10, 3, ON) else s.rect(52 + b * 11, y + 1, 10, 3, DIM)
            }
        }
    }

    class Line(val label: String, val value: String, val points: String)

    /** Leg clear, time up or the end of the race: a heading, a few lines and the score. */
    fun results(s: Screen, heading: List<String>, lines: List<Line>, score: Int, t: Int, note: String? = null) {
        s.clear()
        heading.forEachIndexed { i, h -> s.textCentered(h, 4 + i * 10, Font5) }
        if (note != null && t % 50 < 38) s.textCentered(note, 23, Font3)
        val shown = minOf(lines.size, t / 20 + 1)
        lines.take(shown).forEachIndexed { i, l ->
            val y = 30 + i * 8
            s.text(l.label, 4, y, Font3, DIM)
            s.text(l.value, 58, y, Font3)
            s.textRight(l.points, 104, y, Font3)
        }
        s.dots(4, 104, 63, DIM)
        val tot = score.toString().padStart(6, '0')
        s.text("SCORE", 4, 68, Font3)
        s.text(tot, 105 - s.width(tot, Font5), 66, Font5)
    }

    fun settings(s: Screen) {
        s.clear()
        s.textCentered("SETTINGS", 6, Font5, ON, 2)
        s.dots(0, W - 1, 26, DIM)
    }
}
