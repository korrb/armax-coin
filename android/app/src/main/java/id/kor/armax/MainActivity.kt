package id.kor.armax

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
import androidx.compose.animation.core.LinearEasing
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
            ArmaxTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (locked) LockScreen { locked = false } else Root()
                }
            }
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
            .createConfirmDeviceCredentialIntent("Armax Miner", "Konfirmasi identitas")
        if (intent == null) {
            Toast.makeText(ctx, "Pasang kunci layar (PIN/pola) di HP dulu", Toast.LENGTH_LONG).show()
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
        Text(t("Terkunci", "Locked"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Button(onClick = { auth(unlock) }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(t("Buka", "Unlock")) }
    }
}

@Composable
private fun Mark(sizeDp: Int) {
    val a = Accents[Look.accent]
    Box(
        Modifier.size(sizeDp.dp).background(Brush.linearGradient(listOf(a.first, a.second)), RoundedCornerShape((sizeDp / 3).dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text("A", color = Color.White, fontSize = (sizeDp / 2).sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun Root() {
    val ctx = LocalContext.current
    var address by remember { mutableStateOf(Wallet.address(ctx)) }
    var tab by remember { mutableIntStateOf(0) }
    val current = address
    if (current == null) {
        Onboarding { address = Wallet.address(ctx) }
        return
    }
    val tabs = listOf(
        t("Beranda", "Home") to R.drawable.ic_home,
        t("Jaringan", "Network") to R.drawable.ic_net,
        t("Dompet", "Wallet") to R.drawable.ic_wallet,
        "Logs" to R.drawable.ic_net,
        t("Profil", "Profile") to R.drawable.ic_set,
    )
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (tab) {
                0 -> Home()
                1 -> Network()
                2 -> WalletTab(current) {
                    address = null
                    tab = 0
                }
                3 -> Logs()
                else -> {
                    Profile()
                    Settings()
                }
            }
        }
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { i, (label, icon) ->
                NavigationBarItem(
                    selected = tab == i,
                    onClick = { tab = i },
                    icon = { Icon(painterResource(icon), contentDescription = null) },
                    label = { Text(label) },
                )
            }
        }
    }
}

@Composable
private fun Onboarding(done: () -> Unit) {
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
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Mark(96)
        Text("Armax Miner", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
        Text(
            t("Node dan miner testnet di HP kamu. Koin tARMX tidak punya nilai uang.", "Testnet node and miner on your phone. tARMX has no monetary value."),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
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
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        Text(value, style = MidNumberStyle)
    }
}

@Composable
private fun Home() {
    BalanceHero()
    Orb()
    Panel("Mining") {
        Text(status(Live.status), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Sparkline(Live.history, MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth().height(56.dp))
        TempBar(Live.temp)
        Row(Modifier.fillMaxWidth()) {
            Stat(t("Suhu", "Temp"), Live.temp?.let { "%.1f °C".format(it) } ?: "-", Modifier.weight(1f))
            Stat("Thread", Live.threads.toString(), Modifier.weight(1f))
            Stat(t("Blok", "Blocks"), Live.blocks.toString(), Modifier.weight(1f))
        }
    }
    Threads()
}

@Composable
private fun BalanceHero() {
    val ctx = LocalContext.current
    var hidden by remember { mutableStateOf(prefs(ctx).getBoolean("hideBalance", false)) }
    val a = Accents[Look.accent]
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.linearGradient(listOf(a.second, Color(0xFF111014))), RoundedCornerShape(28.dp))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Saldo testnet", "Testnet balance"), color = Color.White, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                hidden = !hidden
                prefs(ctx).edit().putBoolean("hideBalance", hidden).apply()
            }) { Text(if (hidden) t("Tampilkan", "Show") else t("Sembunyikan", "Hide"), color = Color.White) }
        }
        val total = if (hidden) "••••••" else Live.balance ?: "—"
        Text("$total tARMX", style = BigNumberStyle.copy(fontSize = if (total.length > 12) 22.sp else 32.sp), color = Color.White)
        Text(
            "${t("Belum matang", "Immature")}: ${if (hidden) "••••" else Live.immature ?: "—"}",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
        )
    }
}

@Composable
private fun Orb() {
    val ctx = LocalContext.current
    val spin = rememberInfiniteTransition(label = "orb")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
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
            Modifier.size(230.dp).clip(CircleShape).clickable {
                if (running) MinerService.stop(ctx) else MinerService.start(ctx)
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                drawCircle(accent.copy(alpha = if (running) 0.14f else 0.06f))
                drawCircle(track, style = Stroke(width = 14.dp.toPx()))
                if (running) drawArc(accent, angle, 100f, false, style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val parts = Live.hashrate.split(" ")
                Text(if (running) parts[0] else "▶", style = BigNumberStyle.copy(fontSize = 44.sp), color = accent)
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
                "Berjalan %02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Sparkline(values: List<Float>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val top = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val step = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val y = size.height * 0.95f - (v / top) * size.height * 0.9f
            if (i == 0) path.moveTo(0f, y) else path.lineTo(i * step, y)
        }
        drawPath(path, color, style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
    LinearProgressIndicator(
        progress = { ((t - 20f) / 30f).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth(),
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

@Composable
private fun Tile(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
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
    var chosen by remember { mutableIntStateOf(prefs(ctx).getInt("threads", 1).coerceIn(1, cores)) }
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
private fun Network() {
    Panel(t("Jaringan", "Network")) {
        Row(Modifier.fillMaxWidth()) {
            Stat(t("Blok", "Blocks"), Live.height.toString(), Modifier.weight(1f))
            Stat("Target", maxOf(Live.bestHeight, Live.height).toString(), Modifier.weight(1f))
            Stat("Peer", Live.peers.toString(), Modifier.weight(1f))
        }
        val best = maxOf(Live.bestHeight, Live.height)
        LinearProgressIndicator(
            progress = { if (best > 0) Live.height.toFloat() / best else 0f },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Text(if (Live.synced) t("Tersinkron", "Synced") else t("Belum tersinkron", "Not synced"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    NetworkInfo()
}

@Composable
private fun WalletTab(address: String, removed: () -> Unit) {
    val ctx = LocalContext.current
    val auth = rememberAuth()
    var phrase by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    Panel(t("Alamat penerima", "Receive")) {
        Receive(address)
        Text(address, fontFamily = FontFamily.Monospace)
        Button(
            onClick = {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("alamat", address))
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(t("Salin alamat", "Copy address")) }
    }
    Send()
    Panel(t("Cadangan", "Backup")) {
        Text(t("Siapa pun yang melihat seed phrase bisa mengambil dompetmu.", "Anyone who sees your seed phrase can take your wallet."), style = MaterialTheme.typography.bodySmall)
        OutlinedButton(
            onClick = {
                auth {
                    phrase = Wallet.phrase(ctx)
                    if (phrase == null) {
                        Toast.makeText(ctx, "Tidak bisa dibuka. Kunci layar mungkin pernah diganti.", Toast.LENGTH_LONG).show()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(t("Lihat seed phrase", "Show seed phrase")) }
    }
    TextButton(onClick = { confirm = true }, enabled = !Live.running, modifier = Modifier.fillMaxWidth()) {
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
                TextButton(onClick = {
                    confirm = false
                    auth {
                        Wallet.remove(ctx)
                        removed()
                    }
                }) { Text(t("Hapus", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("Batal", "Cancel")) } },
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked, onChange)
    }
}

@Composable
private fun Settings() {
    val ctx = LocalContext.current
    val auth = rememberAuth()
    var lock by remember { mutableStateOf(prefs(ctx).getBoolean("lock", true)) }
    var noShot by remember { mutableStateOf(prefs(ctx).getBoolean("noShot", true)) }
    Panel(t("Tema", "Theme")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(t("Sistem", "System"), t("Gelap", "Dark"), t("Terang", "Light"), "AMOLED").forEachIndexed { i, name ->
                Tile(name, Look.theme == i, Modifier.weight(1f)) { Look.setTheme(ctx, i) }
            }
        }
        Accents.indices.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { i ->
                    Box(
                        Modifier.size(if (Look.accent == i) 44.dp else 32.dp)
                            .clip(CircleShape)
                            .background(Accents[i].first)
                            .clickable { Look.setAccent(ctx, i) },
                    )
                }
            }
        }
    }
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
