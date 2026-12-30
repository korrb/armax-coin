@file:OptIn(ExperimentalFoundationApi::class)

package id.kor.armax

import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Jalankan perubahan tema dengan lingkaran yang melebar dari titik sentuhan. */
val LocalReveal = staticCompositionLocalOf<(() -> Unit) -> Unit> { { change -> change() } }

@Composable
fun ThemeReveal(content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var touch by remember { mutableStateOf(Offset.Zero) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    val radius = remember { Animatable(0f) }
    val reveal: (() -> Unit) -> Unit = { change ->
        scope.launch {
            if (old != null) {
                change()
            } else {
                old = runCatching { layer.toImageBitmap() }.getOrNull()
                radius.snapTo(0f)
                change()
                old?.let {
                    val far = hypot(max(touch.x, it.width - touch.x), max(touch.y, it.height - touch.y))
                    radius.animateTo(far, tween(550, easing = FastOutSlowInEasing))
                }
                old = null
            }
        }
    }
    CompositionLocalProvider(LocalReveal provides reveal, LocalOverscrollConfiguration provides null) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // hanya mencatat posisi sentuhan terakhir
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.let { touch = it.position }
                        }
                    }
                }
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                    old?.let {
                        val hole = Path().apply { addOval(Rect(touch, radius.value)) }
                        clipPath(hole, ClipOp.Difference) { drawImage(it) }
                    }
                },
        ) { content() }
    }
}

/** Tarikan melewati batas atas/bawah melar lalu memantul kembali. Pasang sebelum verticalScroll. */
fun Modifier.elastic(): Modifier = composed {
    var offset by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    var bounce by remember { mutableStateOf<Job?>(null) }
    val limit = with(LocalDensity.current) { 72.dp.toPx() }

    // satu animasi kembali saja; yang baru menggantikan yang lama
    fun settle(velocity: Float = 0f) {
        bounce?.cancel()
        bounce = scope.launch {
            animate(offset, 0f, velocity, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow)) { value, _ ->
                offset = value.coerceIn(-limit, limit)
            }
        }
    }

    val connection = remember(limit) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // geser balik: habiskan dulu tarikannya sebelum menggulir isi
                if (source != NestedScrollSource.UserInput || offset * available.y >= 0f) return Offset.Zero
                val next = offset + available.y
                val used = if (next * offset < 0f) -offset else available.y
                offset += used
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                offset = (offset + available.y * 0.35f).coerceIn(-limit, limit)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (offset == 0f) return Velocity.Zero
                settle()
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y != 0f) settle(available.y * 0.25f)
                return available
            }
        }
    }
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            bounce?.cancel()
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                } while (event.changes.any { it.pressed })
            } finally {
                // jari diangkat atau sentuhan dibatalkan: selalu kembali, walau tanpa fling
                if (offset != 0f) settle()
            }
        }
    }
        .nestedScroll(connection)
        .clipToBounds() // isi yang melar tidak boleh menimpa header
        .graphicsLayer { translationY = offset }
}

/** Harus ditahan sampai penuh; dilepas lebih cepat berarti batal. */
@Composable
fun HoldToConfirm(label: String, onConfirm: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val confirm by rememberUpdatedState(onConfirm)
    val color = MaterialTheme.colorScheme.error
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.2f))
            .drawWithContent {
                drawRect(color, size = size.copy(width = size.width * progress.value))
                drawContent()
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                // pembaca layar tidak bisa menahan; PIN tetap diminta setelah ini
                onClick {
                    confirm()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val fill = scope.launch {
                        progress.animateTo(1f, tween(1500, easing = LinearEasing))
                        confirm()
                    }
                    tryAwaitRelease()
                    if (progress.value < 1f) {
                        fill.cancel()
                        scope.launch { progress.animateTo(0f) }
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = MaterialTheme.colorScheme.onSurface) }
}
