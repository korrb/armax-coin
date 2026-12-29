@file:OptIn(ExperimentalSharedTransitionApi::class)

package id.kor.armax

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import kotlinx.coroutines.delay

val LocalShared = compositionLocalOf<Pair<SharedTransitionScope, AnimatedVisibilityScope>?> { null }

/** Elemen dengan key sama di dua halaman akan berubah bentuk dari satu ke yang lain. */
fun Modifier.shared(key: String): Modifier = composed {
    val scopes = LocalShared.current
    if (scopes == null) {
        this
    } else {
        with(scopes.first) {
            this@composed.sharedBounds(rememberSharedContentState(key), scopes.second)
        }
    }
}

/** Mengecil saat ditekan lalu memantul; item yang dipilih sedikit lebih besar. */
fun Modifier.bouncy(selected: Boolean = true): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (pressed) 0.86f else if (selected) 1f else 0.94f,
        spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "bounce",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.pointerInput(Unit) {
        // hanya mengamati; sentuhan tetap diteruskan ke tombolnya
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            pressed = true
            waitForUpOrCancellation()
            pressed = false
        }
    }
}

private val staggered = HashSet<String>()

/** Muncul bergantian, sekali saja per item selama app hidup supaya pindah halaman tidak berkedip. */
@Composable
fun Stagger(id: String, index: Int, content: @Composable () -> Unit) {
    val a = remember { Animatable(if (index < 8 && staggered.add(id)) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) {
            delay(index * 50L)
            a.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    Column(
        Modifier.graphicsLayer {
            alpha = a.value.coerceIn(0f, 1f)
            translationY = (1f - a.value) * 32.dp.toPx()
        },
    ) { content() }
}

/** Angka bergulir per digit; mulai dari nol saat pertama tampil. Selain digit digambar biasa. */
@Composable
fun Rolling(text: String, style: TextStyle, color: Color) {
    var shown by remember { mutableStateOf(text.map { if (it.isDigit()) '0' else it }.joinToString("")) }
    LaunchedEffect(text) { shown = text }
    Row {
        shown.forEachIndexed { i, c ->
            // key dari kanan supaya digit tetap di tempatnya saat angka bertambah panjang
            key(shown.length - i) {
                if (!c.isDigit()) {
                    Text(c.toString(), style = style, color = color, maxLines = 1, softWrap = false)
                } else {
                    AnimatedContent(
                        targetState = c,
                        transitionSpec = {
                            slideInVertically(spring(dampingRatio = 0.85f, stiffness = 180f)) { it } togetherWith
                                slideOutVertically(spring(stiffness = 180f)) { -it } using SizeTransform(clip = true)
                        },
                        label = "digit",
                    ) { Text(it.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

/** true selama 1,5 detik setelah fungsi keduanya dipanggil. */
@Composable
fun rememberCopied(): Pair<Boolean, () -> Unit> {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500)
            copied = false
        }
    }
    return copied to { copied = true }
}

@Composable
fun CopyIcon(copied: Boolean, description: String?, tint: Color = LocalContentColor.current) {
    AnimatedContent(
        targetState = copied,
        transitionSpec = { (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
        label = "copy",
    ) { done -> Icon(if (done) Icons.Default.Check else Icons.Default.ContentCopy, description, tint = tint) }
}
