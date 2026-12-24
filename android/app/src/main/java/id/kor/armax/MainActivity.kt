package id.kor.armax

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val accents = listOf(Color(0xFFC2185B), Color(0xFF1E88E5), Color(0xFF00897B), Color(0xFFF57C00))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent { App() }
    }
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    var accent by remember { mutableIntStateOf(prefs(ctx).getInt("accent", 0)) }
    val color = accents[accent.coerceIn(accents.indices)]
    val scheme = if (isSystemInDarkTheme()) darkColorScheme(primary = color) else lightColorScheme(primary = color)
    var address by remember { mutableStateOf(Wallet.address(ctx)) }
    MaterialTheme(colorScheme = scheme) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Armax Miner", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Testnet: koin tARMX tidak punya nilai uang.", style = MaterialTheme.typography.bodySmall)
                val current = address
                if (current == null) {
                    Setup { address = Wallet.address(ctx) }
                } else {
                    Dashboard(current)
                    Threads()
                    WalletCard(current) { address = null }
                    LogCard()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    accents.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(if (i == accent) 36.dp else 28.dp).background(c, CircleShape).clickable {
                                accent = i
                                prefs(ctx).edit().putInt("accent", i).apply()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Setup(done: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var phrase by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun run(words: String?) {
        busy = true
        error = null
        scope.launch {
            error = withContext(Dispatchers.IO) { Wallet.create(ctx.applicationContext, words) }
            busy = false
            if (error == null) done()
        }
    }
    Panel("Dompet") {
        Button(onClick = { run(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Tunggu..." else "Buat dompet baru")
        }
        OutlinedTextField(phrase, { phrase = it }, Modifier.fillMaxWidth(), label = { Text("Atau pulihkan dari seed phrase") })
        OutlinedButton(onClick = { run(phrase) }, enabled = !busy && phrase.isNotBlank()) { Text("Pulihkan") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun Dashboard(address: String) {
    val ctx = LocalContext.current
    Panel("Mining") {
        Text(Live.hashrate, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text(Live.status)
        Text("Thread aktif: ${Live.threads}  |  Suhu: ${Live.temp?.let { "%.1f °C".format(it) } ?: "-"}")
        Text("Blok diterima: ${Live.blocks}")
        Button(
            onClick = { if (Live.running) MinerService.stop(ctx) else MinerService.start(ctx) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (Live.running) "Berhenti" else "Mulai") }
    }
    Panel("Saldo") {
        Text("${Live.balance ?: "-"} tARMX", style = MaterialTheme.typography.headlineSmall)
        Text("Belum matang: ${Live.immature ?: "-"}", style = MaterialTheme.typography.bodySmall)
    }
    Panel("Jaringan") {
        Text("Blok ${Live.height} dari ${maxOf(Live.bestHeight, Live.height)}  |  Peer: ${Live.peers}")
        Text(if (Live.synced) "Tersinkron" else "Belum tersinkron")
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
    Panel("Thread") {
        (1..cores).chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { n ->
                    val pick: () -> Unit = {
                        if (n > 4 && n != chosen && !prefs(ctx).getBoolean("hideHeat", false)) {
                            pending = n
                        } else {
                            choose(n)
                        }
                    }
                    if (n == chosen) {
                        Button(onClick = pick, modifier = Modifier.weight(1f)) { Text("$n") }
                    } else {
                        OutlinedButton(onClick = pick, modifier = Modifier.weight(1f)) { Text("$n") }
                    }
                }
            }
        }
        Text("Jeda di 45 °C, 1 thread di 42 °C.", style = MaterialTheme.typography.bodySmall)
    }
    pending?.let { n ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Lebih dari 4 thread") },
            text = {
                Column {
                    Text("HP bisa sangat panas, lag, dan baterai cepat habis. Jangan dipakai sambil dicas.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(never, { never = it })
                        Text("Jangan tampilkan lagi")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (never) prefs(ctx).edit().putBoolean("hideHeat", true).apply()
                    choose(n)
                    pending = null
                }) { Text("Lanjut") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Batal") } },
        )
    }
}

/** Minta PIN/sidik jari HP sebelum menjalankan aksi sensitif. */
@Composable
private fun rememberAuth(): (() -> Unit) -> Unit {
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
            Toast.makeText(ctx, "Pasang kunci layar dulu", Toast.LENGTH_LONG).show()
        } else {
            action = ok
            launcher.launch(intent)
        }
    }
}

@Composable
private fun WalletCard(address: String, removed: () -> Unit) {
    val ctx = LocalContext.current
    val auth = rememberAuth()
    var phrase by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    Panel("Dompet") {
        Text(address, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("alamat", address))
            }) { Text("Salin alamat") }
            OutlinedButton(onClick = { auth { phrase = Wallet.phrase(ctx) } }) { Text("Seed phrase") }
        }
        TextButton(onClick = { confirm = true }, enabled = !Live.running) { Text("Keluar dari dompet (berhentikan mining dulu)") }
    }
    phrase?.let { words ->
        AlertDialog(
            onDismissRequest = { phrase = null },
            properties = androidx.compose.ui.window.DialogProperties(
                securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn,
            ),
            title = { Text("Seed phrase") },
            text = { Text(words.split(" ").mapIndexed { i, w -> "${i + 1}. $w" }.joinToString("\n"), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { phrase = null }) { Text("Tutup") } },
        )
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Hapus dompet dari HP?") },
            text = { Text("Tanpa catatan seed phrase, dompet ini tidak bisa dipulihkan.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    auth {
                        Wallet.remove(ctx)
                        removed()
                    }
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun LogCard() {
    var open by remember { mutableStateOf(false) }
    Panel("Log") {
        TextButton(onClick = { open = !open }) { Text(if (open) "Sembunyikan" else "Tampilkan") }
        if (open) Text(Live.log.takeLast(30).joinToString("\n"), style = MaterialTheme.typography.bodySmall)
    }
}
