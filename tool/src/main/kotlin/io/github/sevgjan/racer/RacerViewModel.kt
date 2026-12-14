package io.github.sevgjan.racer

import android.view.KeyEvent
import androidx.compose.runtime.mutableLongStateOf
import androidx.lifecycle.viewModelScope
import com.thelightphone.sdk.LightVibrator
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SimpleLightScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

enum class Mode { TITLE, GARAGE, PLAYING, PAUSED, CLEAR, OVER, DONE, SETTINGS }

class RacerViewModel(
    private val store: ProgressStore,
    private val vibrator: LightVibrator,
    private val sound: SoundPlayer,
    /** The volume keys set the media volume and show a bar, unless they're set to steer in a race. */
    val volume: VolumeKeys,
) : LightViewModel<Unit>() {
    val mode = MutableStateFlow(Mode.TITLE)
    val progress = MutableStateFlow(Progress())
    val garageCar = MutableStateFlow(Car.ARDESIA)
    val boostCharges = MutableStateFlow(2)
    /** The leg shown in menus (1-based when displayed). */
    val legIndex = MutableStateFlow(0)

    private val titleScreen = Screen(Scenes.TITLE_H)
    /** As tall as the road, so the display keeps its size from garage to race; the garage is drawn centred in it. */
    private val garageScreen = Screen(Race.H)
    private val garageArt = Screen(Scenes.GARAGE_H)
    private val roadScreen = Screen(Race.H)
    private val resultsScreen = Screen(Scenes.RESULTS_H)
    private val settingsScreen = Screen(Scenes.SETTINGS_H)
    /** Pedals held, for drawing them: 1 left, 2 right. */
    val pedals = MutableStateFlow(0)
    /** Where Settings goes back to: the title, or the paused race. */
    private var settingsFrom = Mode.TITLE
    /** The screen on display; its height changes between modes. */
    val screen = MutableStateFlow(titleScreen)
    /** Bumped whenever [screen] holds a new picture. */
    val frame = mutableLongStateOf(0L)

    val controls = Controls()
    var hapticsEnabled = false

    private var race: Race? = null
    private var legStartScore = 0
    private val clock = FrameClock()
    private var t = 0
    private var garageGo = 0
    /** Where RACE in the garage starts: stage 1 for a new race, or the next stage when changing car after a clear. */
    private var garageLeg = 0
    private var garageScore = 0
    /** The garage was opened from a cleared stage, so Back returns there. */
    var garageFromClear = false; private set
    /** Ticks the road keeps rolling after the leg ends, before the results come up. */
    private var endTicks = 0
    private var heading = listOf<String>()
    private var lines = listOf<Scenes.Line>()
    private var note: String? = null
    /** Ticks spent flat out at top speed, for the engine to settle back. */
    private var cruise = 0

    fun isLocked(car: Car, p: Progress = progress.value) = p.unlocked and (1 shl car.ordinal) == 0

    init {
        viewModelScope.launch {
            progress.value = store.load()
            garageCar.value = Car.entries[progress.value.car.coerceIn(0, 2)]
            if (progress.value.sound) viewModelScope.launch(Dispatchers.Default) { sound.prepare() }
        }
    }

    override fun onCleared() {
        sound.release()
        volume.release()
        super.onCleared()
    }

    // ---- Frame loop ----------------------------------------------------------------------------

    fun resetClock() = clock.reset()

    fun onFrame(nanos: Long) {
        val steps = clock.advance(nanos)
        repeat(steps) { tick() }
        if (steps > 0) redraw()
    }

    private fun tick() {
        t++
        when (mode.value) {
            Mode.GARAGE -> if (garageGo > 0 && --garageGo == 0) startLeg(garageLeg, garageScore)
            Mode.PAUSED -> Unit
            Mode.PLAYING -> race?.let { r ->
                r.step(controls)
                handleEvents(r)
                updateEngine(r)
                if (r.phase != Phase.RACING && --endTicks == 0) showResults(r)
            }
            else -> Unit
        }
    }

    /** Switches mode and draws its screen at once, so the layout and the picture change in the same frame. */
    private fun enter(m: Mode) {
        mode.value = m
        redraw()
    }

    private fun redraw() {
        val target = when (mode.value) {
            Mode.TITLE -> titleScreen.also { Scenes.title(it, t, progress.value.best) }
            Mode.GARAGE -> garageScreen.also { g ->
                Scenes.garage(garageArt, garageCar.value, garageGo, isLocked(garageCar.value), if (garageLeg > 0) garageLeg else null, t)
                g.clear()
                garageArt.pixels.copyInto(g.pixels, W * ((Race.H - Scenes.GARAGE_H) / 2))
            }
            Mode.PLAYING -> roadScreen.also { race?.render(it) }
            Mode.PAUSED -> roadScreen.also { s -> race?.render(s); s.fade(); s.banner(listOf("PAUSED"), 13) }
            Mode.CLEAR, Mode.OVER, Mode.DONE -> resultsScreen.also { Scenes.results(it, heading, lines, race?.score ?: 0, t, note) }
            Mode.SETTINGS -> settingsScreen.also { Scenes.settings(it) }
        }
        if (screen.value !== target) screen.value = target
        frame.longValue++
    }

    // ---- Race events ---------------------------------------------------------------------------

    private fun handleEvents(r: Race) {
        for (e in r.events) when (e) {
            RaceEvent.COUNT -> sfx { it.count }
            RaceEvent.PASS -> sfx { it.whoosh }
            RaceEvent.GO -> sfx { it.go }
            RaceEvent.BUMP -> { sfx { it.bump }; buzz(40) }
            RaceEvent.CLOSE -> sfx { it.close }
            RaceEvent.CHECKPOINT -> { sfx { it.checkpoint }; buzz(25) }
            RaceEvent.RIVAL -> sfx { it.rival }
            RaceEvent.PASSED -> { sfx { it.passed }; buzz(25) }
            RaceEvent.BOOST -> sfx { it.boost }
            RaceEvent.BOOST_EARNED -> sfx { it.tick }
            RaceEvent.BEEP -> sfx { it.beep }
            RaceEvent.SHIFT -> { sound.engine.shift(); sfx { it.shift } }
            RaceEvent.OFFROAD -> sfx { it.skid }
            RaceEvent.CLEAR -> { sfx { it.clear }; endTicks = 150; controls.releaseAll() }
            RaceEvent.TIME_UP -> { sfx { it.timeUp }; endTicks = 150; controls.releaseAll(); buzz(180) }
        }
        r.events.clear()
        if (boostCharges.value != r.boost) boostCharges.value = r.boost
    }

    private fun updateEngine(r: Race) {
        if (!progress.value.sound) return
        val e = sound.engine
        if (!r.started) { e.rpm = .1f; e.load = .4f; e.level = 1f; e.wind = 0f; cruise = 0; return }
        // Cruising flat out, the engine settles back and the wind takes over; a hill, a boost or
        // lifting brings it forward again. A slow drift keeps the note from sitting still.
        val flatOut = r.speedShare > .97f && !r.boosted
        cruise = if (flatOut) cruise + 1 else maxOf(0, cruise - 4)
        val settle = (cruise / 120f).coerceIn(0f, 1f)
        val drift = .025f * kotlin.math.sin(t / 47f) + .015f * kotlin.math.sin(t / 19f)
        e.rpm = (r.rpm - r.slope * .12f + drift + if (r.boosted) .04f else 0f).coerceIn(.1f, 1f)
        e.level = 1f - .5f * settle
        e.wind = (r.speedShare - .4f).coerceIn(0f, .6f) / .6f
        val c = controls
        val both = (c.left || c.keyLeft) && (c.right || c.keyRight)
        val gas = r.phase == Phase.RACING && if (c.slide) c.gas || c.gasKey else !(both || c.brakeKey)
        sound.engine.load = if (gas) 1f else .25f
    }

    private fun showResults(r: Race) {
        sound.engineOff()
        t = 0
        note = null
        // Clearing stage 2 unlocks PASSERO; clearing stage 3 unlocks RAZZO.
        val unlock = when {
            r.phase != Phase.CLEAR -> null
            r.legIndex == 1 -> Car.PASSERO
            r.legIndex == 2 -> Car.RAZZO
            else -> null
        }?.takeIf { isLocked(it) }
        if (unlock != null) {
            note = "NEW CAR: ${unlock.label}"
            saveProgress { it.copy(unlocked = it.unlocked or (1 shl unlock.ordinal)) }
            sfx { it.passed }
        }
        val leg = r.legIndex
        val best = maxOf(progress.value.best, r.score)
        val rivals = if (r.rivalsPassed > 1) "${r.rivalsPassed}" else "PASSED"
        when {
            r.phase == Phase.TIME_UP -> {
                heading = listOf("TIME UP", "STAGE ${leg + 1}")
                lines = listOf(
                    Scenes.Line("OVERTAKES", "${r.overtakes}", "${r.overtakes * 20}"),
                    Scenes.Line("CLOSE CALLS", "${r.closeCalls}", "${r.closeCalls * 50}"),
                    Scenes.Line("BEST", "", best.toString()),
                )
                saveProgress { it.copy(best = best) }
                enter(Mode.OVER)
            }
            leg == LEGS.size - 1 -> {
                heading = listOf("RACE", "COMPLETE")
                lines = legLines(r, rivals)
                saveProgress { it.copy(best = best, checkpointLeg = null, checkpointScore = 0, completed = true) }
                enter(Mode.DONE)
            }
            else -> {
                heading = listOf("STAGE ${leg + 1}", "CLEAR")
                lines = legLines(r, rivals)
                saveProgress { it.copy(best = best, checkpointLeg = leg + 1, checkpointScore = r.score) }
                enter(Mode.CLEAR)
            }
        }
    }

    private fun legLines(r: Race, rivals: String) = listOf(
        Scenes.Line("TIME LEFT", "${r.timeBonus / 100}", "${r.timeBonus}"),
        Scenes.Line("OVERTAKES", "${r.overtakes}", "${r.overtakes * 20}"),
        Scenes.Line("CLOSE CALLS", "${r.closeCalls}", "${r.closeCalls * 50}"),
        Scenes.Line("RIVAL", rivals, "${r.rivalsPassed * 1000}"),
    )

    private fun sfx(pick: (Sfx) -> FloatArray) {
        if (progress.value.sound) sound.play(pick)
    }

    /** The motor has no amplitude control, only length: full-strength ticks of 25-40 ms read best. */
    private fun buzz(ms: Int) {
        if (hapticsEnabled) viewModelScope.launch(Dispatchers.Default) { vibrator.vibrate(ms.milliseconds) }
    }

    private fun saveProgress(change: (Progress) -> Progress) {
        val next = change(progress.value)
        progress.value = next
        viewModelScope.launch { store.save(next) }
    }

    // ---- Menu actions --------------------------------------------------------------------------

    fun newRace() {
        garageCar.value = Car.entries[progress.value.car.coerceIn(0, 2)].takeIf { !isLocked(it) } ?: Car.ARDESIA
        garageGo = 0
        garageLeg = 0; garageScore = 0; garageFromClear = false
        enter(Mode.GARAGE)
        redraw()
    }

    /** After a cleared stage: pick a car for the next one, starting on a car you've just unlocked. */
    fun changeCar() {
        val r = race ?: return
        garageLeg = r.legIndex + 1; garageScore = r.score; garageFromClear = true
        garageCar.value = Car.entries.firstOrNull { note == "NEW CAR: ${it.label}" } ?: r.car
        garageGo = 0
        enter(Mode.GARAGE)
        redraw()
    }

    /** Back from the garage: to the cleared stage if that's where it opened, else the main screen. */
    fun garageBack() {
        if (garageGo > 0) return
        if (garageFromClear) { garageFromClear = false; enter(Mode.CLEAR) } else quitToTitle()
    }

    fun garageStep(dir: Int) {
        if (garageGo > 0) return
        garageCar.value = Car.entries[(garageCar.value.ordinal + dir + 3) % 3]
        sfx { it.tick }
        redraw()
    }

    fun garageRace() {
        if (garageGo > 0) return
        if (isLocked(garageCar.value)) { buzz(25); return }
        garageGo = 40
        sfx { it.race }
        saveProgress { it.copy(car = garageCar.value.ordinal) }
    }

    fun continueRace() {
        val p = progress.value
        val leg = p.checkpointLeg ?: return newRace()
        // Through the garage, so a car unlocked since can be picked for the rest of the race.
        garageCar.value = Car.entries[p.car.coerceIn(0, 2)].takeIf { !isLocked(it) } ?: Car.ARDESIA
        garageLeg = leg; garageScore = p.checkpointScore; garageFromClear = false
        garageGo = 0
        enter(Mode.GARAGE)
    }

    private fun startLeg(leg: Int, score: Int) {
        legStartScore = score
        legIndex.value = leg
        race = Race(garageCar.value, leg, score, seed = System.nanoTime())
        controls.releaseAll()
        controls.slide = progress.value.slide
        boostCharges.value = 2
        endTicks = 0
        saveProgress { it.copy(checkpointLeg = leg, checkpointScore = score) }
        if (progress.value.sound) {
            viewModelScope.launch(Dispatchers.Default) { sound.prepare() }
            sound.engineOn(garageCar.value)
        }
        resetClock()
        enter(Mode.PLAYING)
    }

    fun nextLeg() { race?.let { startLeg(it.legIndex + 1, it.score) } }

    fun retryLeg() { startLeg(legIndex.value, legStartScore) }

    fun pause() {
        if (mode.value != Mode.PLAYING || race?.phase != Phase.RACING) return
        controls.releaseAll()
        pedals.value = 0
        sound.stop()
        enter(Mode.PAUSED)
        redraw()
    }

    fun resume() {
        if (mode.value != Mode.PAUSED) return
        controls.releaseAll()
        controls.slide = progress.value.slide
        if (progress.value.sound) sound.engineOn(garageCar.value)
        resetClock()
        enter(Mode.PLAYING)
    }

    fun quitToTitle() {
        sound.stop()
        race?.let { r -> saveProgress { it.copy(best = maxOf(it.best, r.score)) } }
        race = null
        controls.releaseAll()
        resetClock()
        enter(Mode.TITLE)
    }

    fun openSettings() {
        settingsFrom = if (mode.value == Mode.PAUSED) Mode.PAUSED else Mode.TITLE
        enter(Mode.SETTINGS)
        redraw()
    }

    fun closeSettings() { enter(settingsFrom) }

    fun toggleVolumeSteers() { saveProgress { it.copy(volumeSteers = !it.volumeSteers) }; sfx { it.tick } }

    fun toggleSlide() { saveProgress { it.copy(slide = !it.slide) }; sfx { it.tick } }

    fun toggleWheel() { saveProgress { it.copy(wheelSteers = !it.wheelSteers) }; sfx { it.tick } }

    fun toggleSound() {
        val on = !progress.value.sound
        saveProgress { it.copy(sound = on) }
        if (on) viewModelScope.launch(Dispatchers.Default) { sound.prepare(); sound.play { it.tick } } else sound.stop()
    }

    // ---- Touch ---------------------------------------------------------------------------------

    fun drag(dx: Float) { if (mode.value == Mode.PLAYING) controls.dragX += dx }

    fun pedal(right: Boolean, down: Boolean) {
        val on = down && mode.value == Mode.PLAYING
        if (right) controls.right = on else controls.left = on
        pedals.value = (if (controls.left) 1 else 0) or (if (controls.right) 2 else 0)
    }

    fun setGas(down: Boolean) { controls.gas = down && mode.value == Mode.PLAYING }

    fun boost() { if (mode.value == Mode.PLAYING) controls.boostPresses++ }

    // ---- Lifecycle and keys --------------------------------------------------------------------

    override fun onScreenHide(screen: SimpleLightScreen<Unit>) = pause()

    override fun onAppPause() = pause()

    override fun onBackPressed(): Boolean = when (mode.value) {
        Mode.PLAYING -> { pause(); true }
        Mode.PAUSED -> { resume(); true }
        Mode.GARAGE -> { garageBack(); true }
        Mode.CLEAR, Mode.OVER, Mode.DONE -> { quitToTitle(); true }
        Mode.SETTINGS -> { closeSettings(); true }
        Mode.TITLE -> false
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = key(keyCode, event, down = true)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = key(keyCode, event, down = false)

    /**
     * The volume keys set the volume (with a bar on top), unless Settings has them steer in a race.
     * While racing a half press of the camera button brakes (pedals) or is GAS (slide), a full press
     * boosts, and the side wheel steers if that's switched on.
     */
    private fun key(keyCode: Int, event: KeyEvent, down: Boolean): Boolean {
        val playing = mode.value == Mode.PLAYING
        if (volume.isVolume(keyCode) && !(playing && progress.value.volumeSteers)) {
            if (down) volume.onKeyDown(keyCode)
            return true
        }
        if (!playing) return mode.value == Mode.PAUSED && keyCode in CAMERA_KEYS
        val c = controls
        val turn = WheelKeys.turn(keyCode)
        if (turn != 0) {
            if (!progress.value.wheelSteers) return false
            if (down) c.wheel += turn
            return true
        }
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_DPAD_LEFT -> c.keyLeft = down
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_DPAD_RIGHT -> c.keyRight = down
            KeyEvent.KEYCODE_FOCUS, KeyEvent.KEYCODE_DPAD_DOWN -> if (c.slide) c.gasKey = down else c.brakeKey = down
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_UP -> c.gasKey = down
            KeyEvent.KEYCODE_CAMERA, KeyEvent.KEYCODE_B -> if (down && event.repeatCount == 0) c.boostPresses++
            else -> return false
        }
        return true
    }

    private companion object {
        val CAMERA_KEYS = setOf(KeyEvent.KEYCODE_CAMERA, KeyEvent.KEYCODE_FOCUS)
    }
}
