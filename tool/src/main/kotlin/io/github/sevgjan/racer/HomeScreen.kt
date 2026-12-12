package io.github.sevgjan.racer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.audio.DefaultLightAudio
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LocalHapticsEnabled
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import kotlin.math.abs
import kotlin.math.floor

@InitialScreen
class HomeScreen(sealedActivity: SealedLightActivity) : LightScreen<Unit, RacerViewModel>(sealedActivity) {
    private val vibrator = sealedActivity.vibrator
    private val audio = DefaultLightAudio(sealedActivity)

    override val viewModelClass: Class<RacerViewModel>
        get() = RacerViewModel::class.java

    override fun createViewModel() = RacerViewModel(
        ProgressStore(lightContext.dataStore),
        vibrator,
        SoundPlayer(audio.capabilities.sampleRate.takeIf { it > 0 } ?: 44_100),
        VolumeKeys(audio),
    )

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val mode by viewModel.mode.collectAsState()
        viewModel.hapticsEnabled = LocalHapticsEnabled.current

        LaunchedEffect(mode) {
            if (mode == Mode.PAUSED || mode == Mode.SETTINGS) return@LaunchedEffect
            viewModel.resetClock()
            while (true) withFrameNanos(viewModel::onFrame)
        }

        LightTheme(colors = themeColors) {
            val playing = mode == Mode.PLAYING
            var displayBottom by remember { mutableFloatStateOf(0f) }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LightThemeTokens.colors.background)
                    .then(if (playing) Modifier.keepScreenOn().driving(viewModel) { displayBottom } else Modifier),
            ) {
                VolumeBar(viewModel.volume)
                Spacer(Modifier.height(0.5f.gridUnitsAsDp()))
                Box(Modifier.fillMaxWidth().onGloballyPositioned { displayBottom = it.boundsInParent().bottom }) {
                    PixelDisplay(viewModel, Modifier.fillMaxWidth())
                    if (mode == Mode.PAUSED) PauseMenu(Modifier.matchParentSize())
                    if (mode == Mode.GARAGE) LightIcon(
                        LightIcons.BACK,
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 1f.gridUnitsAsDp(), top = 0.5f.gridUnitsAsDp())
                            .lightClickable(onClick = viewModel::garageBack),
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (mode) {
                        Mode.TITLE -> TitleMenu()
                        Mode.GARAGE -> GaragePad()
                        Mode.PLAYING -> DrivePad()
                        Mode.PAUSED -> Unit
                        Mode.CLEAR -> MenuColumn {
                            MenuItem("Next stage", viewModel::nextLeg)
                            MenuItem("Change car", viewModel::changeCar)
                            MenuItem("Main screen", viewModel::quitToTitle)
                        }
                        Mode.OVER -> {
                            val leg by viewModel.legIndex.collectAsState()
                            MenuColumn {
                                MenuItem("Try stage ${leg + 1} again", viewModel::retryLeg)
                                MenuItem("Main screen", viewModel::quitToTitle)
                            }
                        }
                        Mode.DONE -> MenuColumn {
                            MenuItem("Race again", viewModel::newRace)
                            MenuItem("Main screen", viewModel::quitToTitle)
                        }
                        Mode.SETTINGS -> SettingsMenu()
                    }
                }
                if (mode == Mode.SETTINGS) LightBottomBar(listOf(LightBarButton.Text(text = "DONE", onClick = viewModel::closeSettings)))
            }
        }
    }

    @Composable
    private fun TitleMenu() {
        val progress by viewModel.progress.collectAsState()
        MenuColumn {
            progress.checkpointLeg?.takeIf { it > 0 }?.let { leg ->
                MenuItem("Continue · Stage ${leg + 1}", viewModel::continueRace)
            }
            MenuItem("New race", viewModel::newRace)
            MenuItem("Settings", viewModel::openSettings)
            MenuItem("How to play") { navigateTo({ HelpScreen(it) }) }
        }
    }

    @Composable
    private fun SettingsMenu() {
        val p by viewModel.progress.collectAsState()
        MenuColumn {
            SettingRow("Controls", if (p.slide) "Slide" else "Pedals", viewModel::toggleSlide)
            SettingRow("Sound", if (p.sound) "On" else "Off", viewModel::toggleSound)
            SettingRow("Volume keys steer", if (p.volumeSteers) "On" else "Off", viewModel::toggleVolumeSteers)
            SettingRow("Side wheel steers", if (p.wheelSteers) "On" else "Off", viewModel::toggleWheel)
            LightText(
                text = if (p.slide) "Slide anywhere and the car follows your finger. Hold GAS." else "Hold the left or right side of the screen to steer. The gas is always on; hold both sides to brake.",
                variant = LightTextVariant.Detail,
                lighten = true,
                modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp(), bottom = 1f.gridUnitsAsDp()),
            )
        }
    }

    /** Over the faded road. Only the words are targets, so a touch beside them does nothing. */
    @Composable
    private fun PauseMenu(modifier: Modifier) {
        Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            for ((label, action) in listOf("Resume" to viewModel::resume, "Restart stage" to viewModel::retryLeg, "Main screen" to viewModel::quitToTitle)) {
                LightText(
                    text = label,
                    variant = LightTextVariant.Heading,
                    modifier = Modifier.padding(vertical = 0.4f.gridUnitsAsDp()).lightClickable(onClick = action),
                )
            }
        }
    }

    @Composable
    private fun GaragePad() {
        val car by viewModel.garageCar.collectAsState()
        val progress by viewModel.progress.collectAsState()
        val locked = viewModel.isLocked(car, progress)
        val colors = LightThemeTokens.colors
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            LightText(
                // A locked car says how to unlock it on the display; a blank line keeps the arrows from moving.
                text = if (locked) " " else car.blurb,
                variant = LightTextVariant.Detail,
                lighten = true,
                align = TextAlign.Center,
            )
            Row(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 1f.gridUnitsAsDp()),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Arrow(left = true, Modifier.lightClickable { viewModel.garageStep(-1) })
                // In the display's own pixel font, about as thick as the arrows' strokes; faint while locked.
                PixelIcon(
                    RACE_LABEL,
                    pixel = 3.dp,
                    color = if (locked) colors.content.copy(alpha = .2f) else colors.content,
                    modifier = Modifier.lightClickable(onClick = viewModel::garageRace),
                )
                Arrow(left = false, Modifier.lightClickable { viewModel.garageStep(1) })
            }
        }
    }

    @Composable
    private fun DrivePad() {
        val progress by viewModel.progress.collectAsState()
        val boost by viewModel.boostCharges.collectAsState()
        val colors = LightThemeTokens.colors
        Box(Modifier.fillMaxSize()) {
            val boostButton = @Composable { m: Modifier ->
                HoldButton(size = 4.5f.gridUnitsAsDp(), enabled = boost > 0, onPress = viewModel::boost, onRelease = {}, modifier = m) { pressed ->
                    val tint = if (pressed) colors.background else if (boost > 0) colors.content else colors.contentSecondary
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PixelIcon(BOOST_ICON, pixel = 4.dp, color = tint)
                        Spacer(Modifier.height(3.dp))
                        LightText(text = "×$boost", variant = LightTextVariant.Detail, color = tint)
                    }
                }
            }
            if (progress.slide) {
                boostButton(Modifier.align(Alignment.Center))
                HoldButton(
                    size = 6f.gridUnitsAsDp(),
                    onPress = { viewModel.setGas(true) },
                    onRelease = { viewModel.setGas(false) },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 1.5f.gridUnitsAsDp()),
                ) { pressed -> LightText(text = "GAS", variant = LightTextVariant.Button, color = if (pressed) colors.background else colors.content) }
            } else {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Pedal(right = false, Modifier.weight(1f).fillMaxHeight())
                    boostButton(Modifier)
                    Pedal(right = true, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }

    /** The arrow for one side. The whole left or right third of the screen steers; this just shows it. */
    @Composable
    private fun Pedal(right: Boolean, modifier: Modifier) {
        val held by viewModel.pedals.collectAsState()
        val pressed = held and (if (right) 2 else 1) != 0
        val colors = LightThemeTokens.colors
        Box(modifier, contentAlignment = if (right) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(
                Modifier.padding(horizontal = 1.5f.gridUnitsAsDp()).size(4.5f.gridUnitsAsDp()).drawBehind { if (pressed) drawCircle(colors.content) },
                contentAlignment = Alignment.Center,
            ) { Arrow(left = !right, Modifier, if (pressed) colors.background else colors.content) }
        }
    }

    @Composable
    private fun Arrow(left: Boolean, modifier: Modifier, color: Color = LightThemeTokens.colors.content) {
        Canvas(modifier.size(3f.gridUnitsAsDp())) { chevron(left, color) }
    }
}

private fun DrawScope.chevron(left: Boolean, color: Color) {
    val w = size.width
    val h = size.height
    val dir = if (left) -1f else 1f
    val path = Path().apply {
        moveTo(w / 2 - dir * w * .18f, h * .2f)
        lineTo(w / 2 + dir * w * .18f, h / 2)
        lineTo(w / 2 - dir * w * .18f, h * .8f)
    }
    drawPath(path, color, style = Stroke(width = w * .09f, cap = StrokeCap.Square, join = StrokeJoin.Miter))
}

/** "RACE" in the display's 5x7 font, for the garage's start button. */
private val RACE_LABEL: Sprite = Screen(Font5.height).let { s ->
    val w = s.width("RACE", Font5) - 1
    s.text("RACE", 0, 0, Font5, ON)
    Sprite(w, Font5.height, ByteArray(w * Font5.height) { i -> s.pixels[(i / w) * W + i % w] })
}

private val BOOST_ICON = Sprite.of("#..#...", ".#..#..", "..#..#.", ".#..#..", "#..#...")

/**
 * While racing, every finger the buttons don't take: with pedals, a finger on the left or right
 * third of the screen (road or strip) steers that way for as long as it's down; with slide, a
 * finger anywhere steers by sliding. A quick tap in the middle of the road pauses.
 */
private fun Modifier.driving(viewModel: RacerViewModel, displayBottom: () -> Float): Modifier = pointerInput(viewModel) {
    class Finger(val role: Int, val x: Float, val y: Float, val at: Long) { var moved = 0f }
    awaitPointerEventScope {
        val fingers = HashMap<PointerId, Finger>()
        while (true) {
            val event = awaitPointerEvent()
            val gamePixel = size.width / W.toFloat()
            val slide = viewModel.progress.value.slide
            for (change in event.changes) {
                val f = fingers[change.id]
                when {
                    f == null && change.changedToDown() -> {
                        val x = change.position.x
                        val role = when {
                            slide -> DRAG
                            x < size.width * .34f -> LEFT
                            x > size.width * .66f -> RIGHT
                            else -> TAP
                        }
                        if (role == LEFT || role == RIGHT) viewModel.pedal(role == RIGHT, true)
                        fingers[change.id] = Finger(role, x, change.position.y, change.uptimeMillis)
                        change.consume()
                    }
                    f != null && !change.pressed -> {
                        fingers.remove(change.id)
                        if (f.role == LEFT || f.role == RIGHT) viewModel.pedal(f.role == RIGHT, false)
                        val quick = change.uptimeMillis - f.at < 350 && f.moved < 12.dp.toPx()
                        val middle = f.x > size.width * .25f && f.x < size.width * .75f && f.y < displayBottom()
                        if (quick && middle && (f.role == TAP || f.role == DRAG)) viewModel.pause()
                    }
                    f != null -> {
                        val d = change.positionChange()
                        f.moved += abs(d.x) + abs(d.y)
                        if (f.role == DRAG) viewModel.drag(d.x / gamePixel * 1.5f)
                        change.consume()
                    }
                }
            }
        }
    }
}

private const val LEFT = 1
private const val RIGHT = 2
private const val TAP = 3
private const val DRAG = 4

/** The game's 1-bit screen at a whole-number scale with a faint LCD grid; its height follows the mode. */
@Composable
private fun PixelDisplay(viewModel: RacerViewModel, modifier: Modifier = Modifier) {
    val screen by viewModel.screen.collectAsState()
    val colors = LightThemeTokens.colors
    val h = screen.h
    val bitmap = remember(h) { createBitmap(W, h) }
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val argb = remember(h) { IntArray(W * h) }
    val lit = colors.content.toArgb()
    val unlit = lerp(colors.background, colors.content, 0.07f).toArgb()
    val dim = lerp(colors.background, colors.content, 0.3f).toArgb()
    val gap = colors.background
    Canvas(
        modifier.aspectRatio(W / h.toFloat()).drawWithCache {
            val scale = floor(size.width / W).toInt().coerceAtLeast(1)
            val ox = ((size.width - scale * W) / 2).toInt()
            val oy = ((size.height - scale * h) / 2).toInt()
            val grid = Path()
            if (scale >= 4) {
                for (x in 1 until W) { val l = (ox + x * scale - 1).toFloat(); grid.addRect(Rect(l, oy.toFloat(), l + 1f, (oy + scale * h).toFloat())) }
                for (y in 1 until h) { val tp = (oy + y * scale - 1).toFloat(); grid.addRect(Rect(ox.toFloat(), tp, (ox + scale * W).toFloat(), tp + 1f)) }
            }
            onDrawWithContent { drawContent(); if (scale >= 4) drawPath(grid, gap) }
        },
    ) {
        viewModel.frame.longValue
        val pixels = screen.pixels
        for (i in pixels.indices) argb[i] = when (pixels[i]) { ON -> lit; DIM -> dim; else -> unlit }
        bitmap.setPixels(argb, 0, W, 0, 0, W, h)
        val scale = floor(size.width / W).toInt().coerceAtLeast(1)
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(W, h),
            dstOffset = IntOffset(((size.width - scale * W) / 2).toInt(), ((size.height - scale * h) / 2).toInt()),
            dstSize = IntSize(scale * W, scale * h),
            filterQuality = FilterQuality.None,
        )
    }
}

@Composable
fun PixelIcon(sprite: Sprite, pixel: Dp, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(pixel * sprite.w, pixel * sprite.h)) {
        val p = size.width / sprite.w
        for (y in 0 until sprite.h) for (x in 0 until sprite.w) {
            if (sprite[x, y] == ON) drawRect(color, Offset(x * p, y * p), Size(p - p / 8f, p - p / 8f))
        }
    }
}

/** A round button that reports press and release, filled while pressed (from Spacer). */
@Composable
private fun HoldButton(
    size: Dp,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable (pressed: Boolean) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val colors = LightThemeTokens.colors
    Box(
        modifier = modifier
            .size(size)
            .pointerInput(enabled) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent().changes.firstOrNull { it.changedToDown() } ?: continue
                        down.consume()
                        if (!enabled) continue
                        pressed = true
                        onPress()
                        try {
                            while (true) {
                                val held = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                held.consume()
                                if (!held.pressed) break
                            }
                        } finally {
                            pressed = false
                            onRelease()
                        }
                    }
                }
            }
            .drawBehind {
                val stroke = 2.dp.toPx()
                if (pressed) drawCircle(colors.content)
                else drawCircle(if (enabled) colors.content else colors.contentSecondary, radius = this.size.minDimension / 2 - stroke / 2, style = Stroke(width = stroke))
            },
        contentAlignment = Alignment.Center,
    ) { content(pressed) }
}

@Composable
private fun MenuColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(start = 2f.gridUnitsAsDp(), end = 2f.gridUnitsAsDp(), top = 0.5f.gridUnitsAsDp()),
        verticalArrangement = Arrangement.Top,
    ) { content() }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit) {
    // Only the words are a target, so a touch beside a line does nothing.
    LightText(
        text = text,
        variant = LightTextVariant.Heading,
        modifier = Modifier.padding(vertical = 0.15f.gridUnitsAsDp()).lightClickable(onClick = onClick),
    )
}

@Composable
private fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    // The name and the value switch it; the empty space between them doesn't.
    Row(Modifier.fillMaxWidth().padding(vertical = 0.15f.gridUnitsAsDp()), horizontalArrangement = Arrangement.SpaceBetween) {
        LightText(text = label, variant = LightTextVariant.Heading, modifier = Modifier.lightClickable(onClick = onClick))
        LightText(text = value, variant = LightTextVariant.Heading, lighten = true, modifier = Modifier.lightClickable(onClick = onClick))
    }
}
