package id.kor.armax

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.json.JSONObject

/** Kartu ditumpuk seperti toast (yang terbaru di depan); ketuk untuk membuka jadi daftar. */
@Composable
fun CardStack(title: String, items: List<JSONObject>, content: @Composable (JSONObject) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    // tinggi ikut ukuran huruf sistem supaya teks tidak terpotong
    val card = 84.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val step = card + 8.dp
    val peek = 10.dp
    val motion = spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
    val height by animateDpAsState(
        if (open) step * items.size - 8.dp else card + peek * (items.size - 1),
        motion, label = "stack",
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().height(height).clickable(onClickLabel = title) { open = !open }) {
            items.forEachIndexed { i, item ->
                val y by animateDpAsState(if (open) step * i else peek * i, motion, label = "y")
                val width by animateFloatAsState(if (open) 1f else 1f - i * 0.05f, label = "w")
                val shown by animateFloatAsState(if (open || i == 0) 1f else 0f, label = "a")
                Card(
                    Modifier.zIndex((items.size - i).toFloat()).offset(y = y).fillMaxWidth().height(card)
                        .graphicsLayer { scaleX = width },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    // kartu yang tertutup juga disembunyikan dari pembaca layar
                    val hidden = if (open || i == 0) Modifier else Modifier.clearAndSetSemantics {}
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp).alpha(shown).then(hidden),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) { content(item) }
                }
            }
        }
    }
}
