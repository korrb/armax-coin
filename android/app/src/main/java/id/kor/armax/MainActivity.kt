package id.kor.armax

import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.Icons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RELOCK_MS = 60_000L

class MainActivity : ComponentActivity() {
    private var locked by mutableStateOf(true)
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Look.load(this)
        applySecureFlag(this)
        window.decorView.filterTouchesWhenObscured = true
        if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        locked = prefs(this).getBoolean("lock", true) && isSecure(this) && Wallet.address(this) != null
        setContent {
            ArmaxTheme { ThemeReveal {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (locked) LockScreen { locked = false } else Root()
                }
            } }
        }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        if (stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt > RELOCK_MS &&
            prefs(this).getBoolean("lock", true) && isSecure(this) && Wallet.address(this) != null
        ) {
            locked = true
        }
    }
}

private fun isSecure(c: Context) = c.getSystemService(KeyguardManager::class.java).isDeviceSecure

private fun applySecureFlag(a: Activity) {
    if (prefs(a).getBoolean("noShot", true)) {
        a.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        a.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/** Minta PIN/sidik jari HP sebelum menjalankan aksi sensitif. */
@Composable
fun rememberAuth(): (() -> Unit) -> Unit {
    val ctx = LocalContext.current
    var action by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) action?.invoke()
        action = null
    }
    return { ok ->
        @Suppress("DEPRECATION")
        val intent = ctx.getSystemService(KeyguardManager::class.java)
            .createConfirmDeviceCredentialIntent("SlopArmax", t("Konfirmasi identitas", "Confirm identity"))
        if (intent == null) {
            Toast.makeText(ctx, t("Pasang kunci layar (PIN/pola) di HP dulu", "Set a screen lock (PIN/pattern) first"), Toast.LENGTH_LONG).show()
        } else {
            action = ok
            launcher.launch(intent)
        }
    }
}

@Composable
private fun LockScreen(unlock: () -> Unit) {
    val auth = rememberAuth()
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Mark(88)
        Spacer(Modifier.height(24.dp))
        Text(t("Terkunci", "Locked"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(24.dp))
        Button(onClick = { auth(unlock) }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(t("Buka", "Unlock")) }
    }
}

@Composable
private fun Mark(sizeDp: Int) {
    val pop = remember { Animatable(0.3f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessLow)) }
    Box(
        Modifier.size(sizeDp.dp).graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        },
        contentAlignment = Alignment.Center,
    ) {
        // koin di ic_fg hanya 57% dari kanvas ikon, jadi gambarnya diperbesar
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_fg), "SlopArmax", Modifier.requiredSize((sizeDp * 1.76f).dp))
    }
}

@Composable
fun Onboarding(done: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = rememberAuth()
    var restoring by remember { mutableStateOf(false) }
    var phrase by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun run(words: String?) {
        auth {
            busy = true
            error = null
            scope.launch {
                error = withContext(Dispatchers.IO) { Wallet.create(ctx.applicationContext, words) }
                busy = false
                if (error == null) {
                    phrase = ""
                    done()
                }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().elastic().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Mark(96)
        Text("SlopArmax", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(
            t("Node dan miner testnet di HP kamu. Koin tARMX tidak punya nilai uang.", "Testnet node and miner on your phone. tARMX has no monetary value."),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        if (!restoring) {
            TextButton(onClick = { Look.setLite(ctx, true) }, enabled = !busy) {
                Text(t("Mining saja (tanpa dompet)", "Mining only (no wallet)"))
            }
        }
        if (restoring) {
            OutlinedTextField(
                phrase,
                { phrase = it },
                Modifier.fillMaxWidth(),
                label = { Text(t("Seed phrase 24 kata", "24-word seed phrase")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
                minLines = 3,
            )
            Button(onClick = { run(phrase) }, enabled = !busy && phrase.isNotBlank(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (busy) t("Tunggu...", "Wait...") else t("Pulihkan", "Restore"))
            }
            TextButton(onClick = {
                restoring = false
                phrase = ""
            }) { Text(t("Kembali", "Back")) }
        } else {
            Button(onClick = { run(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (busy) t("Tunggu...", "Wait...") else t("Buat dompet baru", "Create new wallet"))
            }
            OutlinedButton(onClick = { restoring = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(t("Pulihkan dompet", "Restore wallet"))
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
fun Panel(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Rolling("stat_$label", value, MidNumberStyle, MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun MiningCore(orb: Modifier = Modifier) {
    Orb(orb)
    MiningDetails()
}

@Composable
fun MiningDetails() {
    Panel("Mining") {
        AnimatedContent(
            targetState = status(Live.status),
            transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
            label = "status",
        ) { Text(it, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) }
        Sparkline(Live.history, MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth().height(56.dp))
        TempBar(Live.temp)
        Row(Modifier.fillMaxWidth()) {
            Stat(t("Suhu", "Temp"), Live.temp?.let { "%.1f °C".format(java.util.Locale.US, it) } ?: "-", Modifier.weight(1f))
            Stat("Thread", Live.threads.toString(), Modifier.weight(1f))
            if (prefs(LocalContext.current).getBoolean("pool", true)) Stat("Share", Live.shares.toString(), Modifier.weight(1f))
            else Stat(t("Blok", "Blocks"), Live.blocks.toString(), Modifier.weight(1f))
        }
    }
    Threads()
}

@Composable
fun Orb(modifier: Modifier) {
    val ctx = LocalContext.current
    // layar pendek (landscape): orb ikut mengecil
    val diameter = minOf(230, LocalConfiguration.current.screenHeightDp * 55 / 100).dp
    val spin = rememberInfiniteTransition(label = "orb")
    // makin tinggi hashrate, makin cepat; bertingkat supaya animasi tidak terus diulang
    val rate = Live.history.lastOrNull() ?: 0f
    val period = if (rate >= 1_000_000f) 1200 else if (rate >= 300_000f) 1800 else 2600
    val ripple = remember { Animatable(1f) }
    val found = Live.shares + Live.blocks
    var seen by remember { mutableIntStateOf(found) }
    LaunchedEffect(found) {
        if (found > seen) {
            ripple.snapTo(0f)
            seen = found
            ripple.animateTo(1f, tween(700))
        }
        seen = found
    }
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(period, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    val running = Live.running
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier.size(diameter).clip(CircleShape).clickable {
                if (running) MinerService.stop(ctx) else MinerService.start(ctx)
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                Modifier.fillMaxSize().padding(10.dp).graphicsLayer {
                    val beat = if (running) 1f + 0.025f * kotlin.math.sin(Math.toRadians(angle.toDouble())).toFloat() else 1f
                    scaleX = beat
                    scaleY = beat
                },
            ) {
                if (ripple.value < 1f) drawCircle(
                    accent.copy(alpha = 0.6f * (1f - ripple.value)),
                    radius = size.minDimension / 2 * (0.55f + 0.45f * ripple.value),
                    style = Stroke(width = 6.dp.toPx()),
                )
                drawCircle(accent.copy(alpha = if (running) 0.14f else 0.06f))
                drawCircle(track, style = Stroke(width = 14.dp.toPx()))
                if (running) drawArc(accent, angle, 100f, false, style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val parts = Live.hashrate.split(" ")
                if (running) Rolling("orb", parts[0], BigNumberStyle.copy(fontSize = 44.sp), accent)
                else Icon(Icons.Default.PlayArrow, t("Mulai", "Start"), Modifier.size(56.dp), tint = accent)
                if (running && parts.size > 1) Text(parts[1], color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (running) t("Ketuk untuk berhenti", "Tap to stop") else t("Ketuk untuk mulai", "Tap to start"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (running) {
            val s = ((now - Live.startedAt) / 1000).coerceAtLeast(0)
            Text(
                t("Berjalan", "Running") + " %02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Sparkline(values: List<Float>, color: Color, modifier: Modifier) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(values.size >= 2) { if (values.size >= 2) reveal.animateTo(1f, tween(1200)) }
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val top = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val step = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val y = size.height * 0.95f - (v / top) * size.height * 0.9f
            if (i == 0) path.moveTo(0f, y) else path.lineTo(i * step, y)
        }
        clipRect(right = size.width * reveal.value) {
            drawPath(path, color, style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun TempBar(temp: Float?) {
    val t = temp ?: 20f
    val color = when {
        t < 40f -> MaterialTheme.colorScheme.secondary
        t < 43f -> Color(0xFFF59E0B)
        else -> MaterialTheme.colorScheme.error
    }
    val level by animateFloatAsState(((t - 20f) / 30f).coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessVeryLow), label = "temp")
    val shade by animateColorAsState(color, tween(600), label = "heat")
    LinearProgressIndicator(
        progress = { level },
        modifier = Modifier.fillMaxWidth(),
        color = shade,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

@Composable
private fun Tile(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .bouncy(selected)
            .clip(RoundedCornerShape(16.dp))
            .background(animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, label = "tile").value)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Threads() {
    val ctx = LocalContext.current
    val cores = remember { Runtime.getRuntime().availableProcessors() }
    var chosen by remember { mutableIntStateOf(prefs(ctx).getInt("threads", (cores / 2).coerceIn(1, 4)).coerceIn(1, cores)) }
    var pending by remember { mutableStateOf<Int?>(null) }
    var never by remember { mutableStateOf(false) }
    fun choose(n: Int) {
        chosen = n
        prefs(ctx).edit().putInt("threads", n).apply()
    }
    Panel(t("Thread CPU", "CPU threads")) {
        (1..cores).chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { n ->
                    Tile("$n", n == chosen, Modifier.weight(1f)) {
                        if (n > 4 && n != chosen && !prefs(ctx).getBoolean("hideHeat", false)) {
                            pending = n
                        } else {
                            choose(n)
                        }
                    }
                }
            }
        }
    }
    pending?.let { n ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(t("Lebih dari 4 thread", "More than 4 threads")) },
            text = {
                Column {
                    Text(t("HP bisa sangat panas, lag, dan baterai cepat habis. Jangan dipakai sambil dicas.", "Phone may get very hot, lag, and drain fast. Don't use while charging."))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(never, { never = it })
                        Text(t("Jangan tampilkan lagi", "Don't show again"))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (never) prefs(ctx).edit().putBoolean("hideHeat", true).apply()
                    choose(n)
                    pending = null
                }) { Text(t("Lanjut", "Continue")) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(t("Batal", "Cancel")) } },
        )
    }
}

@Composable
fun WalletTab(address: String, removed: () -> Unit) {
    val ctx = LocalContext.current
    val auth = rememberAuth()
    var phrase by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    Panel(t("Cadangan", "Backup")) {
        Text(t("Siapa pun yang melihat seed phrase bisa mengambil dompetmu.", "Anyone who sees your seed phrase can take your wallet."), style = MaterialTheme.typography.bodySmall)
        OutlinedButton(
            onClick = {
                auth {
                    phrase = Wallet.phrase(ctx)
                    if (phrase == null) {
                        Toast.makeText(ctx, t("Tidak bisa dibuka. Kunci layar mungkin pernah diganti.", "Can't open. The screen lock may have changed."), Toast.LENGTH_LONG).show()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().bouncy(),
        ) { Text(t("Lihat seed phrase", "Show seed phrase")) }
    }
    TextButton(onClick = { confirm = true }, enabled = !Live.running, modifier = Modifier.fillMaxWidth().bouncy()) {
        Text(if (Live.running) t("Berhentikan mining untuk keluar", "Stop mining to remove") else t("Keluar dari dompet", "Remove wallet"))
    }
    phrase?.let { words ->
        LaunchedEffect(words) {
            delay(60_000)
            phrase = null
        }
        AlertDialog(
            onDismissRequest = { phrase = null },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Seed phrase (tertutup dalam 60 detik)") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    words.split(" ").chunked(2).forEachIndexed { r, pair ->
                        Row(Modifier.fillMaxWidth()) {
                            pair.forEachIndexed { i, w ->
                                Text("${r * 2 + i + 1}. $w", style = MidNumberStyle, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { phrase = null }) { Text(t("Tutup", "Close")) } },
        )
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(t("Hapus dompet dari HP?", "Delete wallet from phone?")) },
            text = { Text(t("Tanpa catatan seed phrase, dompet ini tidak bisa dipulihkan.", "Without the seed phrase this wallet cannot be recovered.")) },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HoldToConfirm(t("Tahan untuk hapus", "Hold to delete")) {
                        confirm = false
                        auth {
                            Wallet.remove(ctx)
                            removed()
                        }
                    }
                    TextButton(onClick = { confirm = false }, modifier = Modifier.fillMaxWidth()) { Text(t("Batal", "Cancel")) }
                }
            },
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked, onChange, Modifier.bouncy())
    }
}

@Composable
private fun Performance() {
    val ctx = LocalContext.current
    var noHeat by remember { mutableStateOf(prefs(ctx).getBoolean("noHeatLimit", false)) }
    var noBattery by remember { mutableStateOf(prefs(ctx).getBoolean("noBatteryLimit", false)) }
    var noDelay by remember { mutableStateOf(prefs(ctx).getBoolean("noDelay", false)) }
    var confirmHeat by remember { mutableStateOf(false) }
    var boost by remember { mutableStateOf(prefs(ctx).getBoolean("rootBoost", false)) }
    var rootDenied by remember { mutableStateOf(false) }
    fun save(key: String, value: Boolean) = prefs(ctx).edit().putBoolean(key, value).apply()
    Panel(t("Performa mining", "Mining performance")) {
        SwitchRow(t("Abaikan batas suhu", "Ignore temperature limits"), noHeat) { v ->
            if (v) confirmHeat = true else { noHeat = false; save("noHeatLimit", false) }
        }
        SwitchRow(t("Tetap mining saat baterai lemah", "Keep mining on low battery"), noBattery) { v ->
            noBattery = v
            save("noBatteryLimit", v)
        }
        SwitchRow(t("Tanpa jeda", "No delays"), noDelay) { v ->
            noDelay = v
            save("noDelay", v)
        }
        SwitchRow(t("Maksimal di background (root)", "Full power in background (root)"), boost) { v ->
            boost = v
            rootDenied = false
            if (!v) {
                save("rootBoost", false)
            } else {
                kotlin.concurrent.thread {
                    if (RootBoost.available()) {
                        save("rootBoost", true)
                    } else {
                        boost = false
                        rootDenied = true
                    }
                }
            }
        }
        if (rootDenied) Text(t("Akses root ditolak atau HP tidak di-root", "Root access refused, or the phone is not rooted"))
        if (boost) Text(t("HP akan lebih panas dan boros baterai", "The phone will run hotter and use more battery"))
    }
    if (confirmHeat) {
        AlertDialog(
            onDismissRequest = { confirmHeat = false },
            title = { Text(t("Matikan pelindung suhu?", "Turn off heat protection?")) },
            text = { Text(t("HP bisa overheat, baterai bisa rusak atau menggembung. Jangan ditinggal atau dicas saat mining.", "The phone can overheat and the battery can be damaged or swell. Don't leave it unattended or charge it while mining.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmHeat = false
                    noHeat = true
                    save("noHeatLimit", true)
                }) { Text(t("Matikan", "Turn off")) }
            },
            dismissButton = { TextButton(onClick = { confirmHeat = false }) { Text(t("Batal", "Cancel")) } },
        )
    }
}

@Composable
fun Settings() {
    val ctx = LocalContext.current
    val auth = rememberAuth()
    var lock by remember { mutableStateOf(prefs(ctx).getBoolean("lock", true)) }
    var noShot by remember { mutableStateOf(prefs(ctx).getBoolean("noShot", true)) }
    val reveal = LocalReveal.current
    Panel(t("Tema", "Theme")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(t("Sistem", "System"), t("Gelap", "Dark"), t("Terang", "Light"), "AMOLED").forEachIndexed { i, name ->
                Tile(name, Look.theme == i, Modifier.weight(1f)) { reveal { Look.setTheme(ctx, i) } }
            }
        }
        Text(t("Warna aplikasi", "App color"), style = MaterialTheme.typography.bodySmall)
        if (Build.VERSION.SDK_INT >= 31) {
            androidx.compose.material3.FilterChip(Look.dynamic, { reveal { Look.setDynamic(ctx, true) } }, { Text(t("Ikuti wallpaper", "Match wallpaper")) })
        }
        val wallpaper = Look.dynamic && Build.VERSION.SDK_INT >= 31
        Accents.indices.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { i ->
                    Box(
                        Modifier.size(44.dp).bouncy(!wallpaper && Look.accent == i).clip(CircleShape).background(Accents[i].first).clickable { reveal { Look.setAccent(ctx, i) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!wallpaper && Look.accent == i) Icon(Icons.Default.Check, null, tint = Color.Black)
                    }
                }
            }
        }
    }
    Performance()
    Panel(t("Keamanan", "Security")) {
        // mematikan perlindungan harus dengan PIN; menyalakan tidak
        fun set(key: String, value: Boolean, after: () -> Unit) {
            val save = {
                prefs(ctx).edit().putBoolean(key, value).apply()
                after()
            }
            if (value) save() else auth(save)
        }
        SwitchRow(t("Kunci app", "App lock"), lock) { v -> set("lock", v) { lock = v } }
        SwitchRow(t("Blokir screenshot", "Block screenshots"), noShot) { v ->
            set("noShot", v) {
                noShot = v
                applySecureFlag(ctx as Activity)
            }
        }
        if (!isSecure(ctx)) {
            Text(t("HP belum punya kunci layar, jadi kunci app tidak aktif.", "No screen lock set, so app lock is inactive."), color = MaterialTheme.colorScheme.error)
        }
    }
}
