package io.github.sevgjan.racer

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** All the game's art, drawn for it: three invented cars, traffic and roadside scenery. */
object Art {
    // ---- The three cars from behind (the racing view) ----------------------------------------

    /** ARDESIA: wide and flat, a fine grille across the tail with the lamps glowing at its ends. */
    val ARDESIA_REAR = Sprite.sym(
        ".......#########",
        "......##xxxxxxxx",
        ".....##x+xxxxxxx",
        "....##xxxxxxxxxx",
        "...#############",
        ".###############",
        "##xxxxxxxxxxxxxx",
        "#x##++++++++++++",
        "##xxxxxxxxxxxxxx",
        "#x##++++++++++++",
        "##xxxxxxxxxxxxxx",
        "################",
        "xxxx#########x++",
        "xxxxxxxxxxxxxxxx",
        ".xx.............",
    )

    /** PASSERO: narrow, tall and round, a big tail spoiler and wide hips, one light bar across. */
    val PASSERO_REAR = Sprite.sym(
        "........#######",
        "......##xxxxxxx",
        ".....##xx+xxxxx",
        "....##xx+xxxxxx",
        "....##xxxxxxxxx",
        "....##xxxxxxxxx",
        "....###########",
        "..xxxxxxxxxxxxx",
        "..#############",
        "####xxxxxxxxxxx",
        "#++++++++++++++",
        "##+++++++++++++",
        "###############",
        "###############",
        "xx########x++++",
        "xxxxx##########",
        ".xxxxxxxxxxxxxx",
    )

    /** RAZZO: the widest and lowest, a wing on two struts above the tail, square lamps. */
    val RAZZO_REAR = Sprite.sym(
        "..###############",
        "..xxxxxxxxxxxxxxx",
        ".......#.........",
        ".......#...######",
        ".......#..##xxxxx",
        "....##.#.##x+xxxx",
        "...###.#.#xxxxxxx",
        "..###############",
        ".################",
        "#################",
        "#++#++xxxxxxxxxxx",
        "#++#++x#x#x#x#x#x",
        "#################",
        "x####x#######x##x",
        "xxxxxxxxxxxx#x#x#",
        ".xxxxxxxxxxxxxxxx",
    )

    // ---- Traffic: each in full and in a small version for when it's far away ----

    val SEDAN = Sprite.sym(
        "......#######",
        ".....##xxxxxx",
        "....##xx+xxxx",
        "...##########",
        ".############",
        "#############",
        "#+++#########",
        "#+++######x++",
        "#############",
        "xxxx########x",
        "xxxxxxxxxxxxx",
    )
    val HATCH = Sprite.sym(
        "....######",
        "..###xxxxx",
        ".##xx+xxxx",
        ".##xxxxxxx",
        "##########",
        "++########",
        "++######x+",
        "##########",
        "xxx#######",
        "xxxxxxxxxx",
    )
    val VAN = Sprite.sym(
        "...#########",
        ".###########",
        "##xxxxxxxx##",
        "##xx+xxxxx##",
        "##xxxxxxxx##",
        "############",
        "############",
        "+###########",
        "+###########",
        "+########x++",
        "############",
        "xxx#########",
        "xxxxxxxxxxxx",
    )
    val TRUCK = Sprite.sym(
        "##############",
        "#+++++++++++++",
        "#+############",
        "#+xxxxxxxxxxxx",
        "#+############",
        "#+xxxxxxxxxxxx",
        "#+############",
        "#+xxxxxxxxxxxx",
        "#+############",
        "#+xxxxxxxxxxxx",
        "#+############",
        "#+xxxxxxxxxxxx",
        "##############",
        "#++######x++++",
        ".xxxxxxxxxxxxx",
        "xxxx..........",
    )
    val PICKUP = Sprite.sym(
        ".....########",
        ".....#xxxxxxx",
        ".....#xx+xxxx",
        "#....########",
        "#############",
        "#++##########",
        "#++##########",
        "#############",
        "xx#######x+++",
        "xxxxxxxxxxxxx",
    )
    val SEDAN_FAR = Sprite.sym(
        "...###",
        "..#xxx",
        ".#####",
        "+#####",
        "######",
        "xx....",
    )
    val HATCH_FAR = Sprite.sym(
        "..###",
        ".#xxx",
        "#####",
        "+####",
        "#####",
        "xx...",
    )
    val VAN_FAR = Sprite.sym(
        ".#####",
        "#xxxx#",
        "######",
        "+#####",
        "+#####",
        "######",
        "xx....",
    )
    val TRUCK_FAR = Sprite.sym(
        "#######",
        "#xxxxxx",
        "#######",
        "#xxxxxx",
        "#######",
        "#xxxxxx",
        "#######",
        "+######",
        "xx.....",
    )
    val PICKUP_FAR = Sprite.sym(
        "..####",
        "#.#xxx",
        "######",
        "+#####",
        "######",
        "xx....",
    )

    class Kind(val near: Sprite, val far: Sprite)

    val SEDAN_K = Kind(SEDAN, SEDAN_FAR)
    val HATCH_K = Kind(HATCH, HATCH_FAR)
    val VAN_K = Kind(VAN, VAN_FAR)
    val TRUCK_K = Kind(TRUCK, TRUCK_FAR)
    val PICKUP_K = Kind(PICKUP, PICKUP_FAR)

    // ---- Scenery -------------------------------------------------------------------------------

    val PALM = Sprite.of(
        ".......+++.....+++....",
        "....+++++++..+++++++..",
        "..+++.....++++.....++.",
        ".++....+++++++++....+.",
        "++...++..++++..++....+",
        "+...+...+.++.+...+....",
        "...+...+..++..+...+...",
        "..+...+...+....+...+..",
        "..+.......+.....+.....",
        "..........++..........",
        "..........++..........",
        "..........++..........",
        "..........++..........",
        "...........++.........",
        "...........++.........",
        "...........++.........",
        "...........++.........",
        "............++........",
        "............++........",
        "............++........",
        "............++........",
        "............++........",
        "...........+++........",
    ).outlined()

    val CACTUS = Sprite.of(
        "....++....",
        "....++....",
        ".+..++....",
        ".+..++..+.",
        ".+..++..+.",
        ".++++...+.",
        "....++..+.",
        "....+++++.",
        "....++....",
        "....++....",
        "....++....",
        "....++....",
        "....++....",
        "....++....",
    ).outlined()

    val LAMP = Sprite.of(
        *(listOf("...+++++++.", "..+.....###", ".+.........") + List(17) { ".+........." } + listOf("++.........")).toTypedArray(),
    ).outlined()

    val PINE = Sprite.of(
        ".....+.....",
        "....+++....",
        "...+++++...",
        "....+++....",
        "...+++++...",
        "..+++++++..",
        "....+++....",
        "..+++++++..",
        ".+++++++++.",
        "...+++++...",
        ".+++++++++.",
        "+++++++++++",
        ".....+.....",
        ".....+.....",
    ).outlined()

    /** A roadside post with a lit reflector, for the dark last leg. */
    val POST = Sprite.of("##", "##", "++", "++", "++", "++", "++", "++", "++").outlined()

    val SIGN = Sprite.of(
        "+++++++++",
        "+.......+",
        "+.+++++.+",
        "+.......+",
        "+++++++++",
        "....+....",
        "....+....",
        "....+....",
        "....+....",
    ).outlined()

    // ---- Small icons ---------------------------------------------------------------------------

    val CLOCK = Sprite.of(".###.", "#.#.#", "#.###", "#...#", ".###.")

    // ---- Side profiles (garage, title) ----------------------------------------------------------

    const val PW = 96
    const val PH = 32
    /** The cars on the title and garage screens, as a share of their drawn size. */
    const val SMALL = .9f
    /** The ground line in a profile sprite. */
    const val GROUND = 30

    class Profile(val sprite: Sprite, val wheels: IntArray, val wheelY: Float, val r: Float, small: (() -> Profile)? = null) {
        /** The same car drawn a little smaller, for the title screen. */
        val small: Profile by lazy { small?.invoke() ?: this }
    }

    private class Pt(val x: Float, val y: Float)

    private fun pts(vararg v: Number): List<Pt> = v.toList().chunked(2) { Pt(it[0].toFloat(), it[1].toFloat()) }

    /** Catmull-Rom through [p], so a roofline is one smooth curve. */
    private fun smooth(p: List<Pt>, n: Int = 8): List<Pt> {
        val out = ArrayList<Pt>()
        for (i in 0 until p.size - 1) {
            val p0 = p[max(0, i - 1)]; val p1 = p[i]; val p2 = p[i + 1]; val p3 = p[minOf(p.size - 1, i + 2)]
            for (k in 0 until n) {
                val t = k / n.toFloat(); val t2 = t * t; val t3 = t2 * t
                fun c(a: Float, b: Float, cc: Float, d: Float) =
                    .5f * (2 * b + (-a + cc) * t + (2 * a - 5 * b + 4 * cc - d) * t2 + (-a + 3 * b - 3 * cc + d) * t3)
                out += Pt(c(p0.x, p1.x, p2.x, p3.x), c(p0.y, p1.y, p2.y, p3.y))
            }
        }
        out += p.last()
        return out
    }

    /** Draws in profile units; [k] scales everything, so a smaller car is drawn from the same shapes. */
    private class Canvas(val k: Float = 1f) {
        val d = ByteArray(PW * PH)

        private fun inside(p: List<Pt>, x: Float, y: Float): Boolean {
            var c = false
            var j = p.size - 1
            for (i in p.indices) {
                val a = p[i]; val b = p[j]
                if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) c = !c
                j = i
            }
            return c
        }

        fun fill(p: List<Pt>, v: Byte) {
            for (y in 0 until PH) for (x in 0 until PW) if (inside(p, (x + .5f) / k, (y + .5f) / k)) d[y * PW + x] = v
        }

        fun disc(cx: Float, cy: Float, r: Float, v: Byte) {
            for (y in 0 until PH) for (x in 0 until PW) if (hypot((x + .5f) / k - cx, (y + .5f) / k - cy) <= r) d[y * PW + x] = v
        }

        fun line(ax: Int, ay: Int, bx: Int, by: Int, v: Byte) {
            val x0 = (ax * k).roundToInt(); val y0 = (ay * k).roundToInt(); val x1 = (bx * k).roundToInt(); val y1 = (by * k).roundToInt()
            val n = max(1, max(kotlin.math.abs(x1 - x0), kotlin.math.abs(y1 - y0)))
            for (i in 0..n) {
                val x = (x0 + (x1 - x0) * i / n.toFloat()).roundToInt()
                val y = (y0 + (y1 - y0) * i / n.toFloat()).roundToInt()
                if (x in 0 until PW && y in 0 until PH) d[y * PW + x] = v
            }
        }

        fun dot(x: Int, y: Int, v: Byte) { d[(y * k).roundToInt() * PW + (x * k).roundToInt()] = v }
    }

    private fun profile(wheels: IntArray, wheelY: Float, r: Float, draw: Canvas.() -> Unit): Profile {
        val c = Canvas().apply(draw)
        return Profile(Sprite(PW, PH, c.d), wheels, wheelY, r) {
            val sc = Canvas(SMALL).apply(draw)
            Profile(Sprite(PW, PH, sc.d), IntArray(wheels.size) { (wheels[it] * SMALL).roundToInt() }, wheelY * SMALL, r * SMALL)
        }
    }

    val ARDESIA_SIDE = profile(intArrayOf(21, 72), 23.5f, 6.5f) {
        fill(pts(0, 11, 28, 9, 37, 6.5, 50, 6, 66, 13, 86, 16.5, 92, 19, 93, 22, 91, 25, 85, 26.5, 2, 26.5, 0, 24), ON)
        fill(pts(39, 7.5, 50, 7.5, 61, 12.5, 41, 12.5), BLK)
        fill(pts(29, 14, 55, 14, 52, 24, 31, 24), BLK)
        fill(pts(0, 13, 1, 13, 1, 21, 0, 21), BLK)
        disc(21f, 24f, 8.2f, BLK); disc(72f, 24f, 8.2f, BLK)
        line(30, 16, 54, 16, ON); line(30, 18, 53, 18, ON); line(31, 20, 53, 20, ON); line(31, 22, 52, 22, ON)
        line(0, 15, 1, 15, ON); line(0, 17, 1, 17, ON); line(0, 19, 1, 19, ON)
        line(79, 15, 84, 16, BLK); line(88, 21, 92, 21, DIM); line(56, 14, 56, 24, BLK)
        dot(58, 7, ON); dot(59, 7, ON); dot(58, 8, ON)
    }

    val PASSERO_SIDE = profile(intArrayOf(25, 69), 23.7f, 6.3f) {
        val top = smooth(pts(3, 18, 4.5, 15.5, 9, 13.2, 17, 10.4, 26, 6.9, 35, 4.3, 43, 3.4, 50, 3.9, 55, 6.2, 59, 9.2, 63, 11.2, 68, 12, 74, 12.6, 80, 13.2, 85, 14, 88.5, 15.2, 91.5, 17.6, 93, 20.5))
        fill(top + pts(93, 23, 91.5, 25.6, 86, 26.5, 5, 26.5, 3, 25), ON)
        fill(pts(0, 9.5, 12, 9.5, 14, 11, 13, 12.5, 0, 12.5), ON)
        fill(pts(29, 12.5, 32, 8.5, 37, 5.8, 45, 4.9, 51, 5.8, 54.5, 8.4, 57.5, 11.2, 59.5, 12.5), BLK)
        fill(pts(3, 18, 4, 18, 4, 21, 3, 21), DIM)
        fill(pts(85, 14, 87.5, 15, 87.5, 16.5, 85, 16.5), DIM)
        disc(25f, 24f, 8.2f, BLK); disc(69f, 24f, 7.6f, BLK)
        line(1, 13, 8, 13, BLK); line(46, 5, 46, 12, ON); line(32, 19, 59, 19, BLK); line(58, 13, 58, 24, BLK); line(90, 20, 92, 20, DIM)
    }

    val RAZZO_SIDE = profile(intArrayOf(18, 70), 23.4f, 6.6f) {
        fill(pts(0, 12, 12, 10, 24, 7.5, 26, 5, 36, 5, 38, 6.5, 48, 6.5, 95, 21.5, 95, 24, 90, 26.5, 0, 26.5), ON)
        fill(pts(39, 8, 49, 8, 62, 13, 37, 13), BLK)
        fill(pts(26, 14, 36, 14, 36, 21, 28, 21), BLK)
        fill(pts(49, 16, 60, 16, 51, 18.5), BLK)
        fill(pts(34, 5.5, 36, 5.5, 36, 7, 34, 7), BLK)
        fill(pts(0, 14, 1, 14, 1, 18, 0, 18), DIM)
        fill(pts(89, 21, 93, 22, 93, 23, 89, 22), DIM)
        fill(pts(8, 27, 11, 16.5, 25, 16.5, 28, 27), BLK)
        fill(pts(61, 27, 64, 17.5, 77, 17.5, 80, 27), BLK)
        line(0, 2, 17, 2, ON); line(0, 3, 17, 3, ON); line(5, 4, 5, 9, ON); line(12, 4, 12, 8, ON)
        line(46, 8, 44, 12, ON); line(27, 16, 35, 16, ON); line(27, 18, 35, 18, ON); line(0, 1, 0, 4, DIM)
    }

    /** A spoked wheel at ([cx], [cy]), turned by [turn] radians. [dim] draws it as background. */
    fun wheel(s: Screen, cx: Float, cy: Float, r: Float, turn: Float, dim: Boolean = false) {
        val ir = r.toInt() + 1
        val fx = cx - floor(cx); val fy = cy - floor(cy)
        for (y in -ir..ir) for (x in -ir..ir) {
            val q = hypot(x + .5f - fx, y + .5f - fy)
            if (q > r + .25f) continue
            var v = when {
                q > r - 1.7f -> DIM
                q > r - 2.6f -> ON
                q < 1.3f -> ON
                cos((atan2(y + .5f, x + .5f) - turn) * 5) > .62f -> ON
                else -> BLK
            }
            if (dim) v = when (v) { ON -> DIM; DIM -> BLK; else -> v }
            s.set(floor(cx).toInt() + x, floor(cy).toInt() + y, v)
        }
    }

    fun drawSide(s: Screen, car: Car, x: Int, y: Int, turn: Float, p: Profile = car.side) {
        s.blit(p.sprite, x, y)
        for (wx in p.wheels) wheel(s, (x + wx).toFloat(), y + p.wheelY, p.r, turn)
    }
}

/** The three cars you can drive. Stats are 1..5 for the garage; the numbers below drive the physics. */
enum class Car(
    val label: String,
    val rear: Sprite,
    val side: Art.Profile,
    /** Rows of [rear] that lean when steering. */
    val cabin: Int,
    val stats: IntArray,
    val blurb: String,
    /** Top speed as a share of the fastest. */
    val top: Float,
    /** Seconds from standstill to top speed, roughly. */
    val accel: Float,
    /** How hard curves push the car out; lower holds the road better. */
    val slide: Float,
    /** Collision width; 1 is a lane's worth of car. */
    val width: Float,
    val steer: Float,
) {
    ARDESIA("ARDESIA", Art.ARDESIA_REAR, Art.ARDESIA_SIDE, 4, intArrayOf(4, 3, 5), "Steady. Wide and planted, forgives a late turn.",
        top = .96f, accel = 5.2f, slide = .24f, width = 1.0f, steer = 2.5f),
    PASSERO("PASSERO", Art.PASSERO_REAR, Art.PASSERO_SIDE, 6, intArrayOf(3, 5, 4), "Small and quick. Slips through gaps, longest boost.",
        top = .88f, accel = 4.2f, slide = .28f, width = .86f, steer = 2.8f),
    RAZZO("RAZZO", Art.RAZZO_REAR, Art.RAZZO_SIDE, 7, intArrayOf(5, 4, 3), "The fastest, and a handful. Wide, heavy steering.",
        top = 1f, accel = 4.6f, slide = .36f, width = 1.05f, steer = 2.2f),
    ;

    val leanLeft: Sprite = rear.lean(cabin, -1)
    val leanRight: Sprite = rear.lean(cabin, 1)
}
