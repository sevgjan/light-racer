package io.github.sevgjan.racer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Ticks per second. The race always steps at this rate, whatever the display does. */
const val TPS = 60

enum class Scenery { COAST, DESERT, CITY, MOUNTAIN, MIDNIGHT }

/** One stage of the race. Later stages have more and faster traffic, sharper roads and harder rivals. */
class Leg(
    val name: String,
    val scenery: Scenery,
    val traffic: Int,
    val trafficMin: Float,
    val trafficMax: Float,
    val curve: Float,
    val hill: Float,
    val rivals: Int,
    /** Rival speed as a share of your car's top speed. */
    val rivalPace: Float,
    /** How fast the rival moves across to block you, per tick. */
    val rivalBlock: Float,
    /** Seconds the two checkpoints add. */
    val checkpoints: IntArray,
)

val LEGS = listOf(
    // About 10% harder than 0.1.0: a little more traffic, quicker rivals, less time from checkpoints.
    Leg("COAST ROAD", Scenery.COAST, 8, .42f, .58f, 2.6f, 10f, 1, .86f, .008f, intArrayOf(25, 23)),
    Leg("DESERT", Scenery.DESERT, 9, .44f, .60f, 2.2f, 26f, 1, .90f, .010f, intArrayOf(23, 21)),
    Leg("NIGHT CITY", Scenery.CITY, 12, .40f, .58f, 3.6f, 6f, 1, .92f, .012f, intArrayOf(21, 19)),
    Leg("MOUNTAIN PASS", Scenery.MOUNTAIN, 10, .38f, .55f, 5.6f, 20f, 1, .92f, .013f, intArrayOf(23, 22)),
    Leg("MIDNIGHT RUN", Scenery.MIDNIGHT, 12, .48f, .66f, 3.2f, 10f, 2, .92f, .014f, intArrayOf(20, 16)),
)

enum class RaceEvent { COUNT, GO, PASS, BUMP, CLOSE, CHECKPOINT, RIVAL, PASSED, BOOST, BOOST_EARNED, CLEAR, TIME_UP, BEEP, SHIFT, OFFROAD }

enum class Phase { RACING, CLEAR, TIME_UP }

/** What the player is doing. The UI writes it, [Race.step] reads it. */
class Controls {
    /** Slide steering (the car follows the finger, GAS held) instead of the two pedals. */
    var slide = false
    var left = false
    var right = false
    var keyLeft = false
    var keyRight = false
    var gas = false
    var gasKey = false
    var brakeKey = false
    var dragX = 0f
    var boostPresses = 0
    /** Side-wheel notches waiting to be applied, + right. */
    var wheel = 0

    fun releaseAll() {
        left = false; right = false; keyLeft = false; keyRight = false
        gas = false; gasKey = false; brakeKey = false; dragX = 0f; boostPresses = 0; wheel = 0
    }
}

class Race(val car: Car, val legIndex: Int, startScore: Int, seed: Long) {
    val leg = LEGS[legIndex]
    private val rnd = Random(seed)

    // ---- Track ---------------------------------------------------------------------------------

    private class Prop(val sprite: Sprite, val off: Float, val w: Float, val flip: Boolean = false)

    private val curve = FloatArray(MAX_SEGS)
    private val yEnd = FloatArray(MAX_SEGS)
    private val props = arrayOfNulls<MutableList<Prop>>(MAX_SEGS)
    private var n = 0
    private val baseFinish = LEG_SEGS * SEG

    private fun addSeg(c: Float, y: Float) { curve[n] = c; yEnd[n] = y; n++ }

    private fun road(enter: Int, hold: Int, leave: Int, c: Float, hill: Float) {
        val y0 = if (n > 0) yEnd[n - 1] else 0f
        val y1 = y0 + hill * SEG
        val total = enter + hold + leave
        for (i in 0 until total) {
            if (n >= MAX_SEGS) return
            val cc = when {
                i < enter -> c * (i / enter.toFloat()).let { it * it }
                i < enter + hold -> c
                else -> c * (1 - easeInOut((i - enter - hold) / leave.toFloat()))
            }
            addSeg(cc, y0 + (y1 - y0) * easeInOut((i + 1) / total.toFloat()))
        }
    }

    private fun easeInOut(t: Float) = (-cos(t * PI.toFloat()) / 2 + .5f)

    private fun prop(i: Int, p: Prop) {
        if (i !in 0 until n) return
        (props[i] ?: ArrayList<Prop>(2).also { props[i] = it }) += p
    }

    init {
        road(10, 70, 10, 0f, 0f)
        var height = 0f
        while (n < MAX_SEGS - 1) {
            val straight = rnd.nextFloat() < .3f
            val c = if (straight) 0f else (if (rnd.nextBoolean()) 1 else -1) * leg.curve * (.45f + rnd.nextFloat() * .55f)
            // Hills wander but come back towards level, so the road never climbs forever.
            val hill = (rnd.nextFloat() * 2 - 1) * leg.hill - height * .5f
            height += hill
            road(10 + rnd.nextInt(20), 20 + rnd.nextInt(50), 10 + rnd.nextInt(20), c, hill)
        }
        // Scenery along both sides.
        var i = 8
        while (i < n) {
            val side = if ((i / 2) % 2 == 0) -1f else 1f
            when (leg.scenery) {
                Scenery.COAST -> {
                    prop(i, Prop(Art.PALM, side * (1.5f + (i % 4) * .15f), 1700f))
                    if (i % 7 == 0) prop(i, Prop(Art.PALM, -side * 2.1f, 1500f))
                }
                Scenery.DESERT -> {
                    prop(i, Prop(Art.CACTUS, side * (1.4f + (i % 5) * .3f), 800f))
                    if (i % 11 == 0) prop(i, Prop(Art.SIGN, -side * 1.3f, 700f))
                }
                Scenery.CITY -> {
                    prop(i, Prop(Art.LAMP, -1.25f, 900f))
                    prop(i, Prop(Art.LAMP, 1.25f, 900f, flip = true))
                }
                Scenery.MOUNTAIN -> {
                    prop(i, Prop(Art.PINE, side * (1.4f + (i % 3) * .35f), 1300f))
                    prop(i + 2, Prop(Art.PINE, -side * (1.6f + (i % 4) * .3f), 1500f))
                }
                Scenery.MIDNIGHT -> {
                    prop(i, Prop(Art.POST, -1.15f, 260f))
                    prop(i, Prop(Art.POST, 1.15f, 260f))
                }
            }
            i += if (leg.scenery == Scenery.MIDNIGHT) 4 else 5 + (i % 3)
        }
        for (k in 1..2) {
            val cp = (LEG_SEGS * k / 3)
            prop(cp, Prop(Art.SIGN, -1.25f, 800f)); prop(cp, Prop(Art.SIGN, 1.25f, 800f))
        }
    }

    // ---- Cars on the road ----------------------------------------------------------------------

    class Vehicle(var z: Float, var off: Float, var v: Float, var sprite: Sprite, var far: Sprite? = null, val name: String? = null)

    private val kinds = when (leg.scenery) {
        Scenery.MIDNIGHT -> listOf(Art.TRUCK_K, Art.SEDAN_K, Art.TRUCK_K, Art.VAN_K, Art.PICKUP_K)
        Scenery.CITY -> listOf(Art.SEDAN_K, Art.HATCH_K, Art.VAN_K, Art.SEDAN_K, Art.TRUCK_K)
        Scenery.DESERT -> listOf(Art.PICKUP_K, Art.TRUCK_K, Art.SEDAN_K, Art.PICKUP_K, Art.VAN_K)
        else -> listOf(Art.SEDAN_K, Art.HATCH_K, Art.VAN_K, Art.PICKUP_K, Art.TRUCK_K)
    }
    private val lanes = floatArrayOf(-.66f, 0f, .66f)
    private val traffic = ArrayList<Vehicle>()
    private val rivalCars = Car.entries.filter { it != car }.let { others -> if (leg.rivals == 2) others else listOf(others[legIndex % 2]) }

    /** A car somewhere from [z] on, never closing off all three lanes at once or tailgating another. */
    private fun place(o: Vehicle?, from: Float): Vehicle {
        val kind = kinds[rnd.nextInt(kinds.size)]
        val v = MAXS * (leg.trafficMin + rnd.nextFloat() * (leg.trafficMax - leg.trafficMin))
        var z = from
        var lane = lanes[rnd.nextInt(3)]
        for (attempt in 0 until 8) {
            val near = traffic.filter { it !== o && abs(it.z - z) < SEG * 14 }
            val sameLane = near.any { it.off == lane && abs(it.z - z) < SEG * 10 }
            val lanesTaken = (near.map { it.off } + lane).toSet().size
            if (!sameLane && lanesTaken < 3) break
            z += SEG * 16
            lane = lanes[rnd.nextInt(3)]
        }
        val car = o ?: Vehicle(z, lane, v, kind.near, kind.far)
        car.z = z; car.off = lane; car.v = v; car.sprite = kind.near; car.far = kind.far
        return car
    }

    init {
        for (k in 0 until leg.traffic) traffic += place(null, PZ + SEG * (50 + k * 600f / leg.traffic + rnd.nextInt(20)))
    }

    // ---- State ---------------------------------------------------------------------------------

    var phase = Phase.RACING; private set
    var score = startScore; private set
    var overtakes = 0; private set
    var closeCalls = 0; private set
    var rivalsPassed = 0; private set
    var timeBonus = 0; private set
    var boost = 2; private set
    /** Ticks left on the clock. */
    var time = 60 * TPS; private set
    val events = ArrayList<RaceEvent>()

    private var pos = 0f
    var v = 0f; private set
    /** Ticks left in the 3-2-1 countdown; nothing moves until it's done. */
    var countdown = 3 * TPS; private set
    private var goTicks = 0
    private var lv = 0f
    /** Engine revs within the current gear, 0..1, for the engine sound. */
    var rpm = .12f; private set
    private var x = 0f
    private var steer = 0f
    private var sv = 0f
    private var boosting = 0
    private var bump = 0
    private var sky = 0f
    private var t = 0
    private var gear = 0
    private var offroad = false
    private var wheelPush = 0f
    private var rival: Vehicle? = null
    private var rivalsSpawned = 0
    private var rivalWait = 0
    /** You're ahead of the current rival. It can take the lead back, and then the finish closes. */
    private var ahead = false
    private var surge = 0
    private var surgeCool = 0
    private var finishZ = Float.MAX_VALUE
    private val cpHit = BooleanArray(2)
    private var banner: List<String>? = null
    private var bannerTicks = 0
    private class Pop(val text: String, var ticks: Int)
    private val pops = ArrayList<Pop>()

    val speedShare: Float get() = v / (MAXS * car.top)
    val kmh: Int get() = (v / MAXS * 300).roundToInt()
    val started: Boolean get() = countdown == 0
    /** The road's climb under the car: + uphill, - downhill. */
    val slope: Float get() { val i = segIndex(pos + PZ); return (yEnd[i] - yStart(i)) / SEG }
    val boosted: Boolean get() = boosting > 0
    /** How far through the stage, 0..1 (the rival chase can run past 1). */
    val progress: Float get() = ((pos + PZ) / baseFinish).coerceIn(0f, 1f)
    val seconds: Int get() = (time + TPS - 1) / TPS
    val boosting01: Boolean get() = boosting > 0

    init { say(listOf("STAGE ${legIndex + 1}", leg.name), 3 * TPS + 40) }

    private fun say(lines: List<String>, ticks: Int) { banner = lines; bannerTicks = ticks }

    private fun segIndex(z: Float) = (z / SEG).toInt().coerceIn(0, n - 1)

    // ---- Step ----------------------------------------------------------------------------------

    fun step(c: Controls) {
        val dt = 1f / TPS
        if (phase != Phase.RACING) {
            v = max(0f, v - MAXS / 2.5f * dt)
            pos += v * dt
            if (bannerTicks > 0) bannerTicks--
            pops.forEach { it.ticks-- }; pops.removeAll { it.ticks <= 0 }
            return
        }
        if (countdown > 0) {
            countdown--
            if (countdown > 0 && countdown % TPS == 0) events += RaceEvent.COUNT
            if (countdown == 0) { events += RaceEvent.GO; goTicks = 45 }
            if (bannerTicks > 0) bannerTicks--
            c.dragX = 0f; c.boostPresses = 0; c.wheel = 0
            return
        }
        if (goTicks > 0) goTicks--
        t++
        val sp = v / MAXS
        val here = segIndex(pos + PZ)

        // Steering and pedals.
        val held = (if (c.right || c.keyRight) 1 else 0) - (if (c.left || c.keyLeft) 1 else 0)
        steer = held.toFloat()
        if (c.slide) { x += c.dragX / 45f; c.dragX = 0f }
        if (c.wheel != 0) { wheelPush += c.wheel * .11f; c.wheel = 0 }
        if (wheelPush != 0f) { val d = wheelPush.coerceIn(-.03f, .03f); x += d; wheelPush -= d }
        val both = (c.left || c.keyLeft) && (c.right || c.keyRight)
        val gas = if (c.slide) c.gas || c.gasKey else !(both || c.brakeKey)
        if (c.boostPresses > 0) {
            c.boostPresses = 0
            if (boost > 0 && boosting == 0) { boost--; boosting = BOOST_TICKS; events += RaceEvent.BOOST }
        }
        sv += (steer - sv) * .2f
        // Steering has a little weight: the car eases into a turn instead of jumping sideways.
        val want = if (both) 0f else steer * car.steer * min(1f, sp + .25f)
        lv += (want - lv) * .22f
        x += lv * dt
        x -= dt * 2 * sp * sp * curve[here] * car.slide
        sky += curve[here] * sp * .9f

        // Speed.
        val top = MAXS * car.top * if (boosting > 0) BOOST_GAIN else 1f
        if (boosting > 0) boosting--
        // Five gears: short ones first, each pulling less than the last.
        val share = v / (MAXS * car.top)
        val g = GEAR_TOPS.indexOfFirst { share < it }.let { if (it < 0) GEAR_TOPS.size - 1 else it }
        val lo = if (g == 0) 0f else GEAR_TOPS[g - 1]
        rpm = (.3f + .7f * ((share - lo) / (GEAR_TOPS[g] - lo))).coerceIn(.12f, 1f)
        if (g > gear) events += RaceEvent.SHIFT
        gear = g
        v += if (gas) {
            if (v < top) MAXS / car.accel * GEAR_PULL[g] * dt * (if (boosting > 0) 1.6f else 1f) else -MAXS / 3 * dt
        } else -MAXS / 1.8f * dt
        val off = abs(x) > 1.05f
        if (off && v > MAXS / 3) v -= MAXS / 1.6f * dt
        if (off && !offroad) events += RaceEvent.OFFROAD
        offroad = off
        x = x.coerceIn(-2.2f, 2.2f)
        v = v.coerceIn(0f, top)

        // Move, then everything else.
        val oldZ = pos + PZ
        pos += v * dt
        val myZ = pos + PZ
        val hit = .235f * (1 + car.width)
        val all = if (rival != null) traffic + rival!! else traffic
        for (o in all) {
            val before = o.z - oldZ
            o.z += o.v * dt
            val after = o.z - myZ
            val gap = abs(o.off - x)
            if (after >= 0 && after < SEG * 1.2f && gap < hit && v > o.v) {
                v = o.v * .8f
                pos = o.z - PZ - SEG * 1.3f
                bump = 50
                events += RaceEvent.BUMP
            } else if (before >= 0 && after < 0) {
                overtakes++
                score += 20
                if (gap < .62f) {
                    closeCalls++
                    score += 50
                    pops += Pop("+50", 40)
                    events += RaceEvent.CLOSE
                    if (closeCalls % 5 == 0 && boost < 2) { boost++; events += RaceEvent.BOOST_EARNED }
                }
                if (o === rival) passRival()
            } else if (before >= SEG * 2.5f && after < SEG * 2.5f && gap < 1.4f && v > o.v) {
                // Drawing alongside: the pass-by sound starts now so it peaks next to the car.
                events += RaceEvent.PASS
            } else if (o === rival && before < 0 && after >= 0 && ahead) {
                // It got back past you: race it again.
                ahead = false
                say(listOf("RIVAL AHEAD", o.name ?: ""), 90)
                events += RaceEvent.RIVAL
            }
        }
        for (o in traffic) if (o.z - myZ < -SEG * 6) place(o, myZ + SEG * (110 + rnd.nextInt(420)))

        // The rival: appears near the end, weaves to block you while you're close behind. Traffic
        // keeps clear of the duel, so it's you against it.
        rival?.let { r ->
            for (o in traffic) if (o.z > myZ - SEG * 2 && o.z < r.z + SEG * 30) o.z += SEG * 120
            val dz = r.z - myZ
            // It defends: when you come up close or draw alongside, it puts its foot down for a moment.
            if (surgeCool > 0) surgeCool--
            if (surge > 0) surge--
            // Only until you've beaten it once: after that a second pass is always possible.
            val beaten = (r.name ?: "") in passedNames
            if (!ahead && !beaten && surgeCool == 0 && dz in -SEG * 1.5f..SEG * 4) { surge = SURGE_TICKS; surgeCool = SURGE_TICKS * 3 }
            var pace = MAXS * car.top * leg.rivalPace * if (surge > 0) 1.05f else 1f
            // Never runs off out of sight: far ahead, it waits a little.
            if (dz > SEG * 35) pace *= .85f
            r.v = pace
            // Weaves into your lane while you're behind; once you're alongside it gives up the block.
            if (dz in SEG * 2.5f..SEG * 22) r.off += (x - r.off).coerceIn(-leg.rivalBlock, leg.rivalBlock)
            r.off = r.off.coerceIn(-.8f, .8f)
            // On the last stage the first rival drops away once the second comes.
            if (ahead && rivalsSpawned < leg.rivals && t >= rivalWait) rival = null
        }
        if (rival == null && rivalsSpawned < leg.rivals && myZ > baseFinish * RIVAL_AT && t >= rivalWait) {
            val rc = rivalCars[rivalsSpawned]
            rival = Vehicle(myZ + SEG * 40, 0f, MAXS * car.top * leg.rivalPace, rc.rear, null, rc.label)
            rivalsSpawned++
            ahead = false
            surge = 0; surgeCool = 0
            say(listOf("RIVAL AHEAD", rc.label), 120)
            events += RaceEvent.RIVAL
        }

        // Checkpoints and the finish.
        for (k in 0..1) if (!cpHit[k] && myZ >= baseFinish * (k + 1) / 3f) {
            cpHit[k] = true
            time += leg.checkpoints[k] * TPS
            say(listOf("CHECKPOINT", "+${leg.checkpoints[k]} SEC"), 110)
            events += RaceEvent.CHECKPOINT
        }
        if (myZ >= finishZ && ahead) {
            phase = Phase.CLEAR
            timeBonus = seconds * 100
            score += timeBonus
            say(listOf("STAGE ${legIndex + 1} CLEAR"), 200)
            events += RaceEvent.CLEAR
            return
        }

        // The clock.
        time--
        if (time > 0 && time <= 5 * TPS && time % TPS == 0) events += RaceEvent.BEEP
        if (time <= 0) {
            time = 0
            phase = Phase.TIME_UP
            say(listOf("TIME UP"), 9999)
            events += RaceEvent.TIME_UP
        }
        if (bump > 0) bump--
        pops.forEach { it.ticks-- }; pops.removeAll { it.ticks <= 0 }
        if (bannerTicks > 0) bannerTicks--
    }

    private val passedNames = HashSet<String>()

    /** You got past the rival. Points the first time; the finish opens once the last rival is behind you. */
    private fun passRival() {
        val r = rival ?: return
        ahead = true
        val first = passedNames.add(r.name ?: "")
        if (first) { rivalsPassed++; score += 1000 }
        say(listOf(if (first) "PASSED ${r.name}" else "AHEAD AGAIN"), 90)
        events += RaceEvent.PASSED
        if (rivalsSpawned >= leg.rivals) {
            if (finishZ == Float.MAX_VALUE) finishZ = max(baseFinish, pos + PZ + SEG * 30)
        } else rivalWait = t + 240
    }

    /** A careful driver, for the tests (it proves every stage can be cleared on the clock). */
    fun autopilot(c: Controls) {
        val me = pos + PZ
        val all = if (rival != null) traffic + rival!! else traffic
        fun clear(lane: Float, w: Float): Float {
            var d = 60f
            for (o in all) { val dz = o.z - me; if (dz >= 0 && dz < 60 * SEG && abs(o.off - lane) < w) d = min(d, dz / SEG) }
            return d
        }
        var best = target
        var bestScore = -1e9f
        val r = rival?.takeIf { it.z - me < SEG * 16 }
        if (r == null) duelSide = 0f
        for (lane in lanes) {
            val s = min(clear(lane, .62f), 40f) * 3 - abs(lane - x) * 4 + if (lane == target) 4 else 0
            if (s > bestScore) { bestScore = s; best = lane }
        }
        // Against the rival: pick the side away from it once, and commit.
        if (r != null) {
            val arrived = abs(x - duelSide) < .1f
            if (duelSide == 0f || (arrived && abs(r.off - duelSide) < .4f)) duelSide = if (r.off > 0f) -.66f else .66f
            best = duelSide
        }
        // Lean into curves so the road doesn't carry the car off.
        val aim = best + curve[segIndex(me)] * .02f
        target = best
        c.left = aim < x - .05f
        c.right = aim > x + .05f
        val ahead = if (r != null) 60f else clear(x, .55f)
        c.brakeKey = (ahead < 11 && clear(best, .55f) < 11) || ahead < 4
        if (c.brakeKey) { c.left = false; c.right = false }
        if (boost > 0 && boosting == 0 && rival != null) c.boostPresses = 1
    }

    private var target = 0f
    private var duelSide = 0f



    // ---- Render --------------------------------------------------------------------------------

    private val px1 = FloatArray(DRAW); private val py1 = FloatArray(DRAW); private val pr1 = FloatArray(DRAW); private val pk1 = FloatArray(DRAW)
    private val px2 = FloatArray(DRAW); private val py2 = FloatArray(DRAW); private val pclip = IntArray(DRAW); private val pseg = IntArray(DRAW)

    fun render(s: Screen) {
        s.clear()
        val base = segIndex(pos)
        val bp = (pos - base * SEG) / SEG
        val me = pos + PZ
        val ps = segIndex(me)
        val py = yStart(ps) + (yEnd[ps] - yStart(ps)) * ((me - ps * SEG) / SEG)
        drawSky(s)

        // The road, near to far, one screen row each.
        var maxy = H
        var xx = 0f
        var dx = -(curve[base] * bp)
        val camY = py + CAMH
        var count = 0
        val finishSeg = if (finishZ < Float.MAX_VALUE) (finishZ / SEG).toInt() else -1
        val cpSegs = intArrayOf(LEG_SEGS / 3, LEG_SEGS * 2 / 3)
        for (k in 0 until DRAW) {
            val i = base + k
            if (i >= n) break
            val z1 = i * SEG - pos
            val z2 = (i + 1) * SEG - pos
            val cx1 = x * ROADW - xx
            val cx2 = x * ROADW - xx - dx
            xx += dx; dx += curve[i]
            if (z1 <= DEPTH * 10) continue
            val k1 = DEPTH / z1; val k2 = DEPTH / z2
            val X1 = W / 2f - k1 * cx1 * KX; val Y1 = HY - k1 * (yStart(i) - camY) * KY; val R1 = k1 * ROADW * KX
            val X2 = W / 2f - k2 * cx2 * KX; val Y2 = HY - k2 * (yEnd[i] - camY) * KY; val R2 = k2 * ROADW * KX
            px1[count] = X1; py1[count] = Y1; pr1[count] = R1; pk1[count] = k1; px2[count] = X2; py2[count] = Y2
            pclip[count] = maxy; pseg[count] = i; count++
            if (Y2 >= Y1 || Y2 >= maxy) continue
            val band = (i / RUMB) % 2 == 1
            val line = when (i) { finishSeg, finishSeg + 1 -> 2; cpSegs[0], cpSegs[1] -> 1; else -> 0 }
            val ya = max(TOP, Y2.roundToInt())
            val yb = min(maxy, Y1.roundToInt())
            for (y in ya until yb) {
                val tt = (Y1 - y) / (Y1 - Y2)
                val cx = X1 + (X2 - X1) * tt
                val r = R1 + (R2 - R1) * tt
                val rr = max(1f, r / 7)
                for (px in 0 until W) {
                    val a = abs(px + .5f - cx)
                    val v: Byte = when {
                        a < r -> when {
                            line == 2 -> if (((px + y) / 2) % 2 == 0) ON else OFF
                            line == 1 -> ON
                            band && r > 4 && abs(a - r / 3) < max(.5f, r / 36) -> ON
                            else -> DIM
                        }
                        a < r + rr -> if (band) ON else OFF
                        else -> if (grassDots(band, px, y)) DIM else OFF
                    }
                    s.set(px, y, v)
                }
            }
            maxy = min(maxy, max(TOP, Y2.roundToInt()))
        }

        // Scenery and cars, far to near.
        val all = if (rival != null) traffic + rival!! else traffic
        for (k in count - 1 downTo 0) {
            val i = pseg[k]
            props[i]?.forEach { p ->
                val dw = pk1[k] * p.w * KX
                if (dw < 64) s.blitScaled(p.sprite, px1[k] + pk1[k] * p.off * ROADW * KX, py1[k], dw, pclip[k], TOP, p.flip)
            }
            for (o in all) {
                if (segIndex(o.z) != i || o.z < me - SEG * .5f) continue
                val f = (o.z - i * SEG) / SEG
                val kk = pk1[k] + (DEPTH / ((i + 1) * SEG - pos) - pk1[k]) * f
                val cx = px1[k] + (px2[k] - px1[k]) * f + kk * o.off * ROADW * KX
                val by = py1[k] + (py2[k] - py1[k]) * f
                val w = kk * CARW * KX
                // Sprites are drawn 1:1 at your car's distance (32 px is a car's width there); far
                // away the small version reads better than the big one shrunk.
                val dw = w * o.sprite.w / 32f
                val far = o.far
                s.blitScaled(if (far != null && dw < 15) far else o.sprite, cx, by, dw, pclip[k], TOP)
                if (o.name != null && w > 13) {
                    val ty = (by - w * o.sprite.h / o.sprite.w).roundToInt() - 8
                    val tw = s.width(o.name, Font3)
                    s.fill(cx.roundToInt() - tw / 2 - 1, ty - 1, tw + 3, 7, OFF)
                    s.textCentered(o.name, ty, Font3, ON, 1, cx.roundToInt())
                }
            }
        }

        // Your car.
        val img = if (sv < -.3f) car.leanLeft else if (sv > .3f) car.leanRight else car.rear
        val shake = if (offroad && t % 4 < 2) 1 else 0
        if (!(bump > 0 && t % 6 < 3)) s.blit(img, W / 2 - img.w / 2, H - img.h - 1 + shake)
        if (boosting > 0) for (i in 0 until 6) {
            val y = TOP + 4 + ((i * 23 + t * 3) % 60)
            s.hline(1 + (i % 2) * 2, 6, y, DIM); s.hline(101, 106 - (i % 2) * 2, y, DIM)
        }
        for (p in pops) s.textCentered(p.text, H - 30 - (40 - p.ticks) / 4)

        // Status bar.
        s.fill(0, 0, W, 9, OFF)
        s.blit(Art.CLOCK, 1, 1)
        s.text(seconds.toString().padStart(2, '0'), 8, 1, Font5)
        val prog = (me / baseFinish).coerceIn(0f, 1f)
        s.dots(32, 72, 4, DIM)
        s.fill(32 + (prog * 38).roundToInt(), 3, 3, 3, ON)
        val k = kmh.toString()
        s.text(k, 93 - s.width(k, Font5), 1, Font5)
        s.text("KMH", 95, 3, Font3)
        s.dots(0, W - 1, 9, ON)
        banner?.let { if (bannerTicks > 0) s.banner(it, 13) }
        val big = if (countdown > 0) ((countdown + TPS - 1) / TPS).toString() else if (goTicks > 0 && goTicks % 10 < 7) "GO" else null
        if (big != null) {
            // Cut out of the scene with a black edge, so it reads over the road and the cars.
            for (dy in -2..2) for (dx in -2..2) s.textCentered(big, 44 + dy, Font5, BLK, 3, W / 2 + dx)
            s.textCentered(big, 44, Font5, ON, 3)
        }
    }

    private fun yStart(i: Int) = if (i > 0) yEnd[i - 1] else 0f

    private fun grassDots(band: Boolean, x: Int, y: Int): Boolean = when (leg.scenery) {
        Scenery.CITY, Scenery.MIDNIGHT -> false
        Scenery.DESERT -> (x + y * 3) % (if (band) 4 else 7) == 0 && y % 2 == 0
        else -> band && x % 2 == 0 && y % 2 == 0
    }

    private fun drawSky(s: Screen) {
        val sh = sky
        when (leg.scenery) {
            Scenery.COAST -> {
                Sky.sun(s, 54 + (sh * .15f).roundToInt(), HY - 2, 17, TOP)
                Sky.ridge(s, (-sh * .35f).roundToInt(), HY + 1, 9, TOP, 1.3f)
                Sky.ridge(s, (-sh * .6f).roundToInt(), HY + 1, 4, TOP, 4.1f)
            }
            Scenery.DESERT -> {
                Sky.sun(s, 60 + (sh * .12f).roundToInt(), HY - 1, 18, TOP)
                Sky.ridge(s, (-sh * .3f).roundToInt(), HY + 1, 10, TOP, 2.7f, mesa = true)
            }
            Scenery.CITY -> {
                Sky.stars(s, (sh * .2f).roundToInt(), TOP, 24)
                Sky.moon(s, 86 + (sh * .2f).roundToInt(), TOP + 7)
                Sky.skyline(s, (-sh * .5f).roundToInt(), HY + 1, TOP)
            }
            Scenery.MOUNTAIN -> {
                Sky.stars(s, (sh * .1f).roundToInt(), TOP, 10)
                Sky.ridge(s, (-sh * .2f).roundToInt(), HY + 1, 18, TOP, .7f, snow = true)
                Sky.ridge(s, (-sh * .45f).roundToInt(), HY + 1, 10, TOP, 3.3f)
            }
            Scenery.MIDNIGHT -> {
                Sky.stars(s, (sh * .2f).roundToInt(), TOP, 30)
                Sky.moon(s, 24 + (sh * .2f).roundToInt(), TOP + 8)
                Sky.ridge(s, (-sh * .4f).roundToInt(), HY + 1, 4, TOP, 5.2f)
            }
        }
    }

    companion object {
        const val H = 100
        const val TOP = 10
        const val HY = 32
        const val KX = 30f
        const val KY = 67f
        const val SEG = 200f
        const val RUMB = 3
        const val ROADW = 2000f
        const val CAMH = 1000f
        const val DEPTH = .84f
        const val DRAW = 84
        const val MAXS = SEG * 52
        const val PZ = CAMH * DEPTH
        const val CARW = 1070f
        /** Segments from a stage's start to its finish, before the rival chase. */
        const val LEG_SEGS = 3600
        const val MAX_SEGS = LEG_SEGS + 2400
        const val RIVAL_AT = .82f
        const val BOOST_TICKS = 120
        const val BOOST_GAIN = 1.18f
        const val SURGE_TICKS = 80
        val GEAR_TOPS = floatArrayOf(.2f, .38f, .56f, .76f, 1.001f)
        val GEAR_PULL = floatArrayOf(1f, .78f, .6f, .46f, .36f)
    }
}

/** Skies and horizons, drawn straight into the screen. */
object Sky {
    /** The striped 80s sun, sitting on the horizon. */
    fun sun(s: Screen, cx: Int, cy: Int, r: Int, top: Int) {
        for (y in cy - r..cy) {
            val k = cy - y
            if (k < 12 && k % (2 + (k shr 2)) == 1) continue
            val half = sqrt(max(0f, (r * r - (y - cy) * (y - cy)).toFloat()))
            for (x in (cx - half).roundToInt()..(cx + half).roundToInt()) if (y >= top) s.set(x, y, DIM)
        }
    }

    fun ridge(s: Screen, off: Int, base: Int, amp: Int, top: Int, seed: Float, mesa: Boolean = false, snow: Boolean = false) {
        for (x in 0 until W) {
            val u = (x + off).toFloat()
            var h = amp * (.55f + .25f * sin(u / 9 + seed) + .2f * sin(u / 3.7f + seed * 2))
            if (mesa) h = (h / 4).roundToInt() * 4f
            val y0 = base - h.roundToInt()
            for (y in max(top, y0)..base) s.set(x, y, if (y == y0 || (snow && y <= y0 + 1 && h > amp * .8f)) DIM else OFF)
        }
    }

    fun stars(s: Screen, off: Int, top: Int, count: Int) {
        for (i in 0 until count) {
            val x = ((i * 41 + 7 + off) % W + W) % W
            s.set(x, top + 2 + (i * 17) % 26, if (i % 3 == 0) ON else DIM)
        }
    }

    fun moon(s: Screen, cx: Int, cy: Int) {
        for (y in -4..4) for (x in -4..4) {
            if (x * x + y * y <= 17 && (x - 2) * (x - 2) + (y + 1) * (y + 1) > 12) s.set(((cx + x) % W + W) % W, cy + y, ON)
        }
    }

    /** Towers with lit windows against the city's glow. */
    fun skyline(s: Screen, off: Int, base: Int, top: Int) {
        for (y in max(top, base - 14) until base) {
            val k = base - y
            val step = if (k < 4) 2 else if (k < 8) 3 else if (k < 12) 5 else 8
            for (x in 0 until W) if ((x + y * 3) % step == 0) s.set(x, y, DIM)
        }
        for (x in 0 until W) {
            val ux = x + off
            val u = Math.floorDiv(ux, 8)
            val lx = ux - u * 8
            if (lx == 7) continue
            val h = 7 + abs(u * 37) % 14 + abs(u * 11) % 6
            for (y in max(top, base - h) until base) {
                val win = lx % 2 == 1 && lx < 6 && (base - y) % 3 == 1 && base - y > 2 && abs(u * 13 + y * 7 + lx * 3) % 4 != 0
                s.set(x, y, if (win) (if (abs(u + y) % 5 == 0) ON else DIM) else OFF)
            }
        }
    }
}
