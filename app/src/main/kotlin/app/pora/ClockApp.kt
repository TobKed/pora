package app.pora

import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

private val Heros = FontFamily(Font(R.font.heros_regular, FontWeight.Normal), Font(R.font.heros_bold, FontWeight.Bold))

private class Palette(
    val ground: Color, val ink: Color, val muted: Color, val faint: Color,
    val track: Color, val orange: Color, val blue: Color, val onFill: Color,
    /** The parts of the session that are not complete. */
    val dimOrange: Color, val dimBlue: Color, val dimFill: Color,
)

private val Dark = Palette(
    ground = Color(0xFF000000), ink = Color(0xFFF4F4F1), muted = Color(0xFF94948E), faint = Color(0xFF5E5E59),
    track = Color(0xFF2A2A28), orange = Color(0xFFFF6A3D), blue = Color(0xFF5AAEFF), onFill = Color(0xFF000000),
    dimOrange = Color(0xFF4A281C), dimBlue = Color(0xFF1B3A57), dimFill = Color(0x47000000),
)
private val Light = Palette(
    ground = Color(0xFFF5F4F1), ink = Color(0xFF111110), muted = Color(0xFF5F5F5A), faint = Color(0xFF8C8B85),
    track = Color(0xFFDAD8D1), orange = Color(0xFFB83A0B), blue = Color(0xFF1D5FBF), onFill = Color(0xFFFFFFFF),
    dimOrange = Color(0xFFE9CBBE), dimBlue = Color(0xFFBFD3EE), dimFill = Color(0x59FFFFFF),
)

/** How far a finger moves for one minute and for one hour. */
private val MINUTE_STEP = 14.dp
private val HOUR_STEP = 48.dp

/** A finger that starts this near to the top or the bottom wants the phone, not the app. */
private val EDGE = 40.dp

private const val CONTROLS_MS = 4_000L

/** An alert that is later than this is old news, for example when the app was closed. */
private const val FRESH_MS = 5_000L

@Composable
private fun fade(target: Color) = animateColorAsState(target, tween(600), label = "color").value

@Composable
fun ClockApp(load: () -> AppState, save: (AppState) -> Unit, ring: () -> Unit, onControls: (Boolean) -> Unit) {
    var state by remember { mutableStateOf(load()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var controls by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }

    fun update(next: AppState) {
        if (next == state) return
        state = next
        save(next)
    }

    /** Every touch on a control starts the 4 seconds again. */
    fun act(change: (AppState, Long) -> AppState) {
        now = System.currentTimeMillis()
        state = load()
        update(change(state, now))
        controls = true
        touches++
    }

    // One tick each second, and one at the exact moment when a counter reaches zero.
    // Only while the app is on the screen. At other times, the alarm of the phone does this work.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                // The button of the notification and a new clock time change the state from outside.
                val saved = load()
                if (saved != state) {
                    controls = true
                    state = saved
                    break
                }
                val end = state.nextEnd(now)
                val next = state.tick(now)
                if (next != state) {
                    val ended = state.endsNow(now, FRESH_MS)
                    controls = true
                    update(next)
                    if (ended) ring()
                    break
                }
                delay(minOf(1000 - now % 1000, (end ?: Long.MAX_VALUE) - now).coerceAtLeast(1))
            }
        }
    }

    val canHide = state.mode == Mode.Clock || state.run()?.status == Status.Running
    val accessibility = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    LaunchedEffect(touches, canHide, controls) {
        // A screen reader needs the controls, so they stay.
        if (canHide && controls && !accessibility.isTouchExplorationEnabled) {
            // Some people set a longer time to react in the phone.
            delay(
                if (Build.VERSION.SDK_INT < 29) CONTROLS_MS
                else accessibility.getRecommendedTimeoutMillis(CONTROLS_MS.toInt(), AccessibilityManager.FLAG_CONTENT_CONTROLS).toLong()
            )
            controls = false
        }
    }

    LaunchedEffect(controls || !canHide) { onControls(controls || !canHide) }

    // The time moves each second, but the face changes only each minute. Thus the screen is composed only then.
    val face by remember { derivedStateOf { state.face(now) } }

    val density = LocalDensity.current
    // The layout is fixed, so very large system text has a limit here.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
        Screen(
            state = state,
            face = face,
            progress = { state.progress(now) },
            controls = controls || !canHide,
            onTap = { if (canHide) { if (controls) controls = false else act { s, _ -> s } } },
            act = ::act,
        )
    }
}

@Composable
private fun Screen(
    state: AppState,
    face: Face,
    /** Read this only while you draw, because it changes each second. */
    progress: () -> Float,
    controls: Boolean,
    onTap: () -> Unit,
    act: ((AppState, Long) -> AppState) -> Unit,
) {
    val p = if (isSystemInDarkTheme()) Dark else Light
    val status = state.run()?.status
    val done = status == Status.Done
    val accent = if (face.isBreak) p.blue else p.orange

    val background = fade(if (done) accent else p.ground)
    val ink = fade(if (done) p.onFill else p.ink)
    val muted = fade(if (done) p.onFill else p.muted)
    val minuteColor = fade(if (done) p.onFill else if (status == Status.Paused) p.muted else p.ink)
    val hourColor = fade(
        when {
            done -> if (face.quietHours) p.onFill.copy(alpha = 0.45f) else p.onFill
            status == Status.Paused -> p.muted
            face.quietHours -> p.faint
            else -> p.ink
        }
    )
    val alpha by animateFloatAsState(if (controls) 1f else 0f, tween(450), label = "controls")

    val tap by rememberUpdatedState(onTap)
    val swipe by rememberUpdatedState { step: Int ->
        val target = Mode.entries.getOrNull(state.mode.ordinal + step)
        if (!done) act { s, _ -> if (target == null) s else s.copy(mode = target) }
    }

    val adjustable by rememberUpdatedState(state.adjustable)
    val haptics = LocalHapticFeedback.current
    val adjust by rememberUpdatedState { minutes: Int ->
        act { s, _ ->
            s.adjust(minutes).also { if (it != s) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(background)
            // Left and right change the mode. Up is more time, down is less.
            // The hours and the minutes each have their half of the screen.
            .pointerInput(Unit) {
                var start = Offset.Zero
                var vertical: Boolean? = null
                var x = 0f
                var unit = 1
                var way = 0f
                detectDragGestures(
                    onDragStart = { at ->
                        start = at
                        vertical = null
                        x = 0f
                        way = 0f
                        val onHours = if (size.width > size.height) at.x < size.width / 2 else at.y < size.height / 2
                        unit = if (onHours) 60 else 1
                    },
                    onDragEnd = { if (vertical == false && abs(x) > 50.dp.toPx()) swipe(if (x < 0) 1 else -1) },
                ) { change, drag ->
                    change.consume()
                    x += drag.x
                    // The first part of the movement decides the direction. A diagonal finger does not change the time.
                    val total = change.position - start
                    if (vertical == null && total.getDistance() > 12.dp.toPx()) vertical = abs(total.y) > 1.5f * abs(total.x)
                    val edge = start.y < EDGE.toPx() || start.y > size.height - EDGE.toPx()
                    if (vertical != true || edge || !adjustable) return@detectDragGestures
                    // A slow finger sets single minutes. A fast finger goes up to four times as far.
                    val speed = abs(drag.y).toDp().value / (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(1)
                    way -= drag.y * if (unit == 1) 1 + (speed * 1.5f).coerceAtMost(3f) else 1f
                    val step = (if (unit == 1) MINUTE_STEP else HOUR_STEP).toPx()
                    val steps = (way / step).toInt()
                    if (steps != 0) {
                        way -= steps * step
                        adjust(steps * unit)
                    }
                }
            }
    ) {
        val f = remember(maxWidth, maxHeight) { Frame(maxWidth.value, maxHeight.value) }
        val tabGap = if (f.wide) 4 else 2
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val tabScale = remember(f, density) {
            fun width(m: Mode, bold: Boolean) = measurer.measure(m.title, labelStyle(p.ink, 16f, bold)).size.width / density.density
            // Only one name is bold, but the size must not depend on the mode.
            val text = Mode.entries.sumOf { width(it, false).toDouble() } + Mode.entries.maxOf { width(it, true) - width(it, false) }
            f.tabScale(text.toFloat(), 4 * 20f + 3 * tabGap)
        }
        val shift by animateFloatAsState(opticalShift(f, face.hours, face.minutes), tween(600), label = "shift")

        Canvas(
            Modifier
                .fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null) { tap() }
                .semantics {
                    contentDescription = "${face.hours}:${face.minutes}"
                    customActions = buildList {
                        if (state.adjustable) {
                            add(CustomAccessibilityAction("One minute more") { adjust(1); true })
                            add(CustomAccessibilityAction("One minute less") { adjust(-1); true })
                        }
                        // Without the names of the modes, a screen reader needs a different way.
                        if (tabScale == 0f && !done) {
                            add(CustomAccessibilityAction("Next mode") { swipe(1); true })
                            add(CustomAccessibilityAction("Previous mode") { swipe(-1); true })
                        }
                    }
                }
        ) {
            drawDigits(f, face.hours, face.minutes, shift, hourColor, minuteColor)
        }

        // Above the digits. Not in the layout when it is invisible, so a hidden button cannot take a touch.
        if (alpha > 0f) Box(Modifier.fillMaxSize().alpha(alpha)) {
            // Before the start, the label is the Pomodoro setup: choose a part, then change it with minus and plus.
            if (state.mode == Mode.Focus && status == Status.Idle) Row(
                Modifier.offset(y = (f.labelTop - 10).dp).fillMaxWidth(),
                Arrangement.Center,
            ) {
                for (phase in Phase.entries) {
                    val on = phase == state.phase
                    val minutes = state.minutes(phase)
                    Press(
                        controls, { act { s, _ -> s.pick(phase) } },
                        Modifier.height(48.dp).semantics { selected = on; contentDescription = "${phase.title}, $minutes minutes" },
                        Role.Tab,
                    ) {
                        Label("${phase.title} $minutes", if (on) p.ink else p.muted, 16, on, Modifier.padding(horizontal = 10.dp))
                    }
                }
            } else Row(
                Modifier.offset(y = f.labelTop.dp).fillMaxWidth().height(28.dp),
                Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                Alignment.CenterVertically,
            ) {
                Label(face.label, muted, 17)
            }

            if (state.mode == Mode.Focus) {
                Session(state, if (done) { -> 1f } else progress, p, Modifier.offset(f.edge.dp, (f.lineTop - 1).dp).size(f.lineWidth.dp, 5.dp))
            } else if (state.mode == Mode.Timer && !done) {
                Canvas(Modifier.offset(f.edge.dp, f.lineTop.dp).size(f.lineWidth.dp, 3.dp)) {
                    val corner = CornerRadius(size.height / 2)
                    drawRoundRect(p.track, cornerRadius = corner)
                    drawRoundRect(accent, size = Size(size.width * progress(), size.height), cornerRadius = corner)
                }
            }

            if (state.mode != Mode.Clock) {
                val place =
                    if (f.wide) {
                        // A small button has empty space around its icon. Move it out, so the icon is in line with the digits.
                        val last = state.mode == Mode.Stopwatch || (done && !(state.mode == Mode.Focus && state.canSkip)) || (state.mode == Mode.Timer && status != Status.Idle)
                        val outset = if (last) 0 else 12
                        Modifier.align(Alignment.BottomEnd).padding(end = (f.edge - outset).coerceAtLeast(0f).dp, bottom = 14.dp)
                    }
                    else Modifier.offset(y = f.controlsTop.dp).fillMaxWidth()
                Controls(state, f.wide, controls, ink, background, muted, act, place)
            }

            if (!done && tabScale > 0f) Row(
                if (f.wide) Modifier.align(Alignment.BottomStart).padding(start = (f.edge - 10).coerceAtLeast(0f).dp, bottom = 16.dp)
                else Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
                Arrangement.spacedBy(tabGap.dp),
            ) {
                for (m in Mode.entries) {
                    val on = m == state.mode
                    val color = if (on) p.ink else if (state.run(m)?.status == Status.Running) p.orange else p.muted
                    Press(controls, { act { s, _ -> s.copy(mode = m) } }, Modifier.height(48.dp).semantics { selected = on }, Role.Tab) {
                        Label(m.title, color, 16, on, Modifier.padding(horizontal = 10.dp), tabScale)
                    }
                }
            }
        }
    }
}

@Composable
private fun Controls(
    state: AppState, wide: Boolean, enabled: Boolean, ink: Color, ground: Color, muted: Color,
    act: ((AppState, Long) -> AppState) -> Unit, modifier: Modifier,
) {
    val mode = state.mode
    val run = state.run() ?: return
    val done = run.status == Status.Done
    val side = if (wide) 48.dp else 56.dp
    val big = if (wide) 52.dp else 72.dp

    @Composable
    fun small(icon: Glyph, name: String, caption: Boolean = false, repeats: Boolean = false, change: (AppState) -> AppState) =
        Press(enabled, { act { s, _ -> change(s) } }, Modifier.size(side).semantics { contentDescription = name }, repeats = repeats) {
            Icon(icon, 24.dp, muted)
            // The word is wider than the button. A screen reader already reads the name of the button.
            if (caption) Label(
                name, muted, 13,
                modifier = Modifier.wrapContentSize(unbounded = true).offset(y = if (wide) 21.dp else 24.dp).clearAndSetSemantics {},
            )
        }

    Row(modifier, Arrangement.spacedBy(if (wide) 10.dp else 32.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        when {
            mode == Mode.Focus && run.status != Status.Idle && !state.sessionOver ->
                small(Glyph.Reset, "Start over", caption = true) { it.startOver() }
            run.started -> small(Glyph.Reset, "Reset") { it.reset() }
            run.status == Status.Idle && mode != Mode.Stopwatch -> small(Glyph.Minus, "Less time", repeats = true) { it.less() }
            !wide -> Spacer(Modifier.width(side))
        }

        val (icon, name) = when {
            run.status == Status.Running -> Glyph.Pause to "Pause"
            done && (mode == Mode.Timer || state.sessionOver) -> Glyph.Check to state.nextAction
            done -> Glyph.Play to state.nextAction
            run.status == Status.Paused -> Glyph.Play to "Continue"
            else -> Glyph.Play to "Start"
        }
        Press(
            enabled, { act { s, now -> s.main(now) } },
            Modifier.size(big).background(ink, CircleShape).semantics { contentDescription = name },
        ) { Icon(icon, 28.dp, ground) }

        when {
            mode == Mode.Focus && state.canSkip ->
                small(Glyph.Skip, if (done) "Skip break" else "Skip", caption = true) { it.skip(System.currentTimeMillis()) }
            mode != Mode.Stopwatch && run.status == Status.Idle -> small(Glyph.Plus, "More time", repeats = true) { it.more() }
            !wide -> Spacer(Modifier.width(side))
        }
    }
}

/** The full session on one line. Each part is as long as its minutes. Orange is focus and blue is a break. */
@Composable
private fun Session(state: AppState, progress: () -> Float, p: Palette, modifier: Modifier) {
    val status = state.focus.status
    val name = if (status == Status.Idle) "$ROUNDS focus rounds with breaks" else "Round ${state.round} of $ROUNDS"
    Canvas(modifier.semantics { contentDescription = name }) {
        val gap = 4.dp.toPx()
        val unit = (size.width - gap * (SESSION.size - 1)) / SESSION.sumOf { state.minutes(it) }
        val corner = CornerRadius(size.height / 2)
        var x = 0f
        SESSION.forEachIndexed { i, phase ->
            val part = Size(unit * state.minutes(phase), size.height)
            val full = when {
                status == Status.Idle || i > state.step -> 0f
                i < state.step -> 1f
                else -> progress()
            }
            val focus = phase == Phase.Focus
            val done = status == Status.Done
            val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset(x, 0f), part), corner)) }
            drawPath(shape, if (done) p.dimFill else if (focus) p.dimOrange else p.dimBlue)
            // The part keeps its round ends while it fills.
            clipPath(shape) {
                drawRect(if (done) p.onFill else if (focus) p.orange else p.blue, Offset(x, 0f), Size(part.width * full, part.height))
            }
            x += part.width + gap
        }
    }
}

@Composable
private fun Label(
    text: String, color: Color, size: Int, bold: Boolean = false, modifier: Modifier = Modifier, scale: Float = 1f,
) = BasicText(text, modifier, maxLines = 1, softWrap = false, style = labelStyle(color, size * scale, bold))

private fun labelStyle(color: Color, size: Float, bold: Boolean) =
    TextStyle(color, size.sp, if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = Heros)

/** A touch area. It becomes a little transparent while a finger holds it. With [repeats], a long hold acts again and again. */
@Composable
private fun Press(
    enabled: Boolean, onClick: () -> Unit, modifier: Modifier, role: Role = Role.Button,
    repeats: Boolean = false, content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (pressed) 0.5f else 1f, tween(120), label = "press")
    val action by rememberUpdatedState(onClick)
    var held by remember { mutableStateOf(false) }
    if (repeats) LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        held = false
        delay(450)
        held = true
        while (true) {
            action()
            delay(140)
        }
    }
    Box(
        // This strategy does not cut off a word that is wider than the button.
        Modifier.graphicsLayer { this.alpha = alpha; compositingStrategy = CompositingStrategy.ModulateAlpha }.then(modifier).clickable(source, indication = null, enabled = enabled, role = role) {
            // The end of a long hold is not one more step.
            if (held) held = false else action()
        },
        Alignment.Center,
    ) { content() }
}

@Composable
private fun Icon(icon: Glyph, size: Dp, color: Color) = Canvas(Modifier.size(size)) {
    scale(this.size.width / 24, Offset.Zero) {
        drawPath(icon.path, color, style = if (icon.filled) Fill else Stroke(1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
