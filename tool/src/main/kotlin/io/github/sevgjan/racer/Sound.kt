package io.github.sevgjan.racer

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Every sound in the game, synthesised here from plain waveforms like an old sound chip: pulse,
 * triangle, saw and noise. Nothing is sampled; the little tunes were written for the game.
 */
class Sfx(private val rate: Int) {
    private var lfsr = 0x7FFF

    private fun noise(): Float {
        val bit = (lfsr xor (lfsr shr 1)) and 1
        lfsr = (lfsr shr 1) or (bit shl 14)
        return if (lfsr and 1 == 0) 1f else -1f
    }

    private fun buffer(seconds: Float) = FloatArray((rate * seconds).toInt())

    /** One note, sweeping exponentially from [f0] to [f1]. Shapes: pulse duty 0..1, or [SAW], [TRI]. */
    private fun tone(out: FloatArray, at: Float, f0: Float, f1: Float, dur: Float, shape: Float, vol: Float) {
        val start = (at * rate).toInt()
        val n = (dur * rate).toInt()
        var ph = 0.0
        for (i in 0 until n) {
            val k = start + i
            if (k >= out.size) break
            val t = i / n.toFloat()
            val f = f0 * (f1 / f0).pow(t)
            ph = (ph + f / rate) % 1.0
            val p = ph.toFloat()
            val w = when (shape) {
                SAW -> 2 * p - 1
                TRI -> 4 * kotlin.math.abs(p - .5f) - 1
                else -> if (p < shape) 1f else -1f
            }
            val env = if (t < .7f) 1f else (1 - t) / .3f
            out[k] += w * vol * env * min(1f, i / (rate * .003f))
        }
    }

    /** Filtered noise with an exponential fade; [mode] 0 low-pass, 1 band-pass, 2 high-pass. */
    private fun hiss(out: FloatArray, at: Float, dur: Float, f0: Float, f1: Float, vol: Float, mode: Int, q: Float = 1f) {
        val start = (at * rate).toInt()
        val n = (dur * rate).toInt()
        var lp = 0f; var bp = 0f
        for (i in 0 until n) {
            val k = start + i
            if (k >= out.size) break
            val t = i / n.toFloat()
            val fc = f0 * (f1 / f0).pow(t)
            val f = 2 * sin(PI.toFloat() * min(fc, rate / 4f) / rate)
            val x = noise()
            lp += f * bp
            val hp = x - lp - bp / q
            bp += f * hp
            val y = when (mode) { 0 -> lp; 1 -> bp; else -> hp }
            out[k] += y * vol * exp(-t * 6.9f)
        }
    }

    private fun midi(n: Int) = 440f * 2f.pow((n - 69) / 12f)

    private fun tune(out: FloatArray, at: Float, notes: IntArray, step: Float, shape: Float, vol: Float, bass: IntArray = IntArray(0)) {
        notes.forEachIndexed { i, n -> if (n > 0) tone(out, at + i * step, midi(n), midi(n), step * .92f, shape, vol) }
        bass.forEachIndexed { i, n -> if (n > 0) tone(out, at + i * step * 2, midi(n), midi(n), step * 1.9f, TRI, vol * 1.3f) }
    }

    private fun make(seconds: Float, block: (FloatArray) -> Unit) = buffer(seconds).also(block)

    /** A gear change: a soft mechanical clunk as the lever goes in, then a small exhaust pop as the throttle comes back. */
    val shift = make(.2f) {
        tone(it, 0f, 140f, 90f, .03f, TRI, .22f)
        hiss(it, 0f, .02f, 2500f, 1500f, .12f, 1, 2f)
        hiss(it, .11f, .06f, 700f, 250f, .35f, 0)
        tone(it, .11f, 60f, 42f, .05f, .5f, .12f)
    }
    val boost = make(.75f) { hiss(it, 0f, .7f, 300f, 4000f, .8f, 1, 2f); tone(it, 0f, 180f, 720f, .7f, SAW, .12f) }
    val close = make(.15f) { tone(it, 0f, 1320f, 1320f, .05f, .125f, .22f); tone(it, .06f, 1760f, 1760f, .08f, .125f, .22f) }
    val bump = make(.32f) { hiss(it, 0f, .3f, 600f, 80f, 1.2f, 0); tone(it, 0f, 110f, 38f, .22f, .5f, .4f) }
    val skid = make(.5f) { out ->
        val n = out.size
        var ph = 0.0
        for (i in 0 until n) {
            val t = i / rate.toFloat()
            val f = 960f + 70f * sin(2 * PI.toFloat() * 31f * t)
            ph = (ph + f / rate) % 1.0
            out[i] += (if (ph < .5) 1f else -1f) * .1f * (1 - i / n.toFloat())
        }
        hiss(out, 0f, .5f, 3000f, 2000f, .2f, 2)
    }
    val beep = make(.08f) { tone(it, 0f, 880f, 880f, .07f, .5f, .2f) }
    val count = make(.14f) { tone(it, 0f, 660f, 660f, .12f, .5f, .2f) }
    val go = make(.4f) { tone(it, 0f, 1320f, 1320f, .35f, .5f, .2f); tone(it, 0f, 660f, 660f, .35f, Sfx.TRI, .2f) }
    val checkpoint = make(.6f) { tune(it, 0f, intArrayOf(67, 72, 76, 79, 0, 84), .075f, .25f, .2f, intArrayOf(48, 0, 55)) }
    val rival = make(1.1f) { for (i in 0 until 3) { tone(it, i * .36f, 880f, 880f, .16f, .25f, .2f); tone(it, i * .36f + .18f, 659f, 659f, .16f, .25f, .2f) } }
    val passed = make(.6f) { tune(it, 0f, intArrayOf(76, 79, 84, 0, 83, 84), .09f, .5f, .18f, intArrayOf(48, 55, 60)) }
    val clear = make(1.5f) { tune(it, 0f, intArrayOf(72, 74, 76, 79, 0, 81, 79, 76, 79, 81, 84, 0, 84), .11f, .25f, .18f, intArrayOf(48, 52, 55, 57, 53, 55, 48)) }
    val timeUp = make(1.8f) { tune(it, 0f, intArrayOf(72, 71, 70, 69, 0, 0), .22f, TRI, .3f); tone(it, .9f, 110f, 55f, .8f, .5f, .22f) }
    /**
     * A car going past: a low rush that swells as you draw alongside and falls away behind, with the
     * other car's engine note dropping as it goes (the Doppler drop). Peaks about a third of the way in.
     */
    val whoosh = make(.5f) { out ->
        val n = out.size
        var lp = 0f; var bp = 0f
        var ph = 0.0
        for (i in 0 until n) {
            val t = i / n.toFloat()
            val env = if (t < .3f) (t / .3f).let { it * it } else ((1 - t) / .7f).let { it * it }
            val fc = 700f - 350f * t
            val f = 2 * sin(PI.toFloat() * fc / rate)
            val x = noise()
            lp += f * bp; val hp = x - lp - bp / .9f; bp += f * hp
            val hz = if (t < .3f) 150f else 150f - 45f * (t - .3f) / .7f
            ph = (ph + hz / rate) % 1.0
            val tri = 4 * kotlin.math.abs(ph.toFloat() - .5f) - 1
            out[i] += (lp * .16f + tri * .05f) * env
        }
    }
    val tick = make(.03f) { tone(it, 0f, 1500f, 1500f, .025f, .125f, .18f) }
    val race = make(.3f) { tune(it, 0f, intArrayOf(60, 64, 67, 72), .06f, .25f, .2f) }

    companion object {
        const val SAW = -1f
        const val TRI = -2f
    }
}

/**
 * The engine: chip voices at the firing note, a growl that pulses at half that note like cylinders
 * taking turns, intake noise, a filter that opens with the throttle, and a little grit. Runs on the
 * mixer thread; the game only sets [rpm], [load] and [on].
 */
class EngineVoice(private val rate: Int) : Mixer.Source {
    private class Voice(val shape: Float, val mult: Float, val level: Float) { var ph = 0.0 }

    private class Model(val base: Float, val span: Float, val cutLo: Float, val cutHi: Float, val q: Float, val growl: Float, val air: Float, val grit: Float, val whistle: Boolean, val voices: List<Voice>)

    private fun model(car: Car) = when (car) {
        Car.ARDESIA -> Model(44f, 2.3f, 350f, 2200f, 2f, .25f, .06f, 1.5f, false, listOf(Voice(.5f, 1f, .32f), Voice(.33f, 1.007f, .26f), Voice(Sfx.TRI, .5f, .5f)))
        Car.PASSERO -> Model(50f, 2.6f, 450f, 3000f, 4f, .5f, .12f, 3f, true, listOf(Voice(Sfx.SAW, 1f, .3f), Voice(.25f, .5f, .34f)))
        Car.RAZZO -> Model(66f, 2.5f, 600f, 4200f, 5f, .35f, .08f, 2.5f, false, listOf(Voice(Sfx.SAW, 1f, .28f), Voice(.125f, 2f, .12f), Voice(.5f, .5f, .34f)))
    }

    @Volatile var car: Car = Car.ARDESIA
        set(value) { field = value; m = model(value) }
    @Volatile var rpm = 0f
    @Volatile var load = 1f
    /** How much of the engine to hear, 0..1: it settles back while you cruise at top speed. */
    @Volatile var level = 1f
    /** Wind noise, 0..1, rising with speed. */
    @Volatile var wind = 0f
    /** While false the engine fades out, then leaves the mixer. */
    @Volatile var on = false
    /** Set by [shift]; the mixer thread picks it up and plays the throttle lift. */
    @Volatile private var shiftAsked = false
    @Volatile var playing = false
        private set

    private var m = model(car)
    private var shiftLeft = 0
    private var sRpm = 0f
    private var sLoad = 1f
    private var sLevel = 1f
    private var sWind = 0f
    private var wlp = 0f; private var wbp = 0f
    private var gust = 0.0
    private var vol = 0f
    private var lfo = 0.0
    private var whistle = 0.0
    private var lp = 0f; private var bp = 0f
    private var nlp = 0f; private var nbp = 0f
    private var lfsr = 0x7FFF

    /** The mixer dropped every source (stopAll): the next [start] adds the engine again. */
    fun detached() { playing = false; vol = 0f }

    /** A gear change: the throttle lifts for a moment and the revs glide down to the new gear. */
    fun shift() { shiftAsked = true }

    fun start(mixer: Mixer) {
        on = true
        if (!playing) { playing = true; mixer.add(this) }
    }

    override fun render(out: FloatArray, n: Int): Boolean {
        val mm = m
        val k = 1f - exp(-1f / (rate * .04f))
        val target = if (on) MASTER else 0f
        if (shiftAsked) { shiftAsked = false; shiftLeft = (rate * SHIFT_S).toInt() }
        for (i in 0 until n) {
            // During a shift: off the throttle, a dip in level, and the revs fall slowly instead of snapping.
            val sh = if (shiftLeft > 0) { shiftLeft--; sin(PI.toFloat() * shiftLeft / (rate * SHIFT_S)) } else 0f
            sRpm += (rpm - sRpm) * k * (1 - .8f * sh)
            sLoad += ((if (sh > 0f) 0f else load) - sLoad) * k
            sLevel += (level - sLevel) * k * .1f
            sWind += (wind - sWind) * k * .2f
            vol += (target - vol) * k * .5f
            val hz = mm.base * (1 + sRpm * mm.span)
            var x = 0f
            for (v in mm.voices) {
                v.ph = (v.ph + hz * v.mult / rate) % 1.0
                val p = v.ph.toFloat()
                x += v.level * when (v.shape) {
                    Sfx.SAW -> 2 * p - 1
                    Sfx.TRI -> 4 * kotlin.math.abs(p - .5f) - 1
                    else -> if (p < v.shape) 1f else -1f
                }
            }
            // Intake air: noise band-passed around three times the note.
            val bit = (lfsr xor (lfsr shr 1)) and 1
            lfsr = (lfsr shr 1) or (bit shl 14)
            val nz = if (lfsr and 1 == 0) 1f else -1f
            val nf = 2 * sin(PI.toFloat() * min(hz * 3, rate / 4f) / rate)
            nlp += nf * nbp; val nhp = nz - nlp - nbp / 1.2f; nbp += nf * nhp
            x += nbp * mm.air * (.4f + sLoad)
            // Growl.
            lfo = (lfo + hz / 2 / rate) % 1.0
            x *= 1 + mm.growl * sin(2 * PI * lfo).toFloat()
            // Throttle filter, then grit.
            val fc = mm.cutLo + (mm.cutHi - mm.cutLo) * sRpm * (.35f + .65f * sLoad)
            val f = 2 * sin(PI.toFloat() * min(fc, rate / 4f) / rate)
            lp += f * bp; val hp = x - lp - bp / mm.q; bp += f * hp
            var y = tanh(mm.grit * lp) / tanh(mm.grit)
            if (mm.whistle) {
                whistle = (whistle + (1800 + sRpm * 2600) / rate) % 1.0
                y += sin(2 * PI * whistle).toFloat() * sLoad * sRpm * sRpm * .08f
            }
            // Wind: band-passed noise that swells and eases slowly, so cruising never sits on one note.
            gust = (gust + .13 / rate) % 1.0
            val wf = 2 * sin(PI.toFloat() * (900f + 500f * sin(2 * PI * gust).toFloat()) / rate)
            wlp += wf * wbp; val whp = nz - wlp - wbp / .8f; wbp += wf * whp
            val w = wbp * sWind * WIND * (.75f + .25f * sin(2 * PI * gust * 3).toFloat())
            out[i] += y * vol * sLevel * (.6f + .4f * sLoad) * (1 - .3f * sh) + w * (vol / MASTER)
        }
        if (!on && vol < .001f) { playing = false; return false }
        return true
    }

    private companion object {
        const val MASTER = .1f
        const val WIND = .035f
        const val SHIFT_S = .14f
    }
}

/** Plays the game's sounds through one mixer stream at the phone's media volume, which the volume keys set. */
class SoundPlayer(rate: Int) {
    val mixer = Mixer(rate, android.media.AudioAttributes.USAGE_MEDIA, "racer-audio")
    val engine = EngineVoice(rate)

    @Volatile var sfx: Sfx? = null
        private set
    private val rateHz = rate

    /** Builds the sounds; a fraction of a second, so callers run it in the background. */
    fun prepare() { if (sfx == null) sfx = Sfx(rateHz) }

    fun play(pick: (Sfx) -> FloatArray) { sfx?.let { mixer.play(pick(it)) } }

    fun engineOn(car: Car) { engine.car = car; engine.start(mixer) }

    fun engineOff() { engine.on = false }

    fun stop() { engine.on = false; mixer.stopAll(); engine.detached() }

    fun release() { mixer.release() }
}
