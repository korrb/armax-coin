package id.kor.armax

import android.content.*
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

fun t(id: String, en: String) = if (Look.lang == 1) en else id

fun status(s: String) = if (Look.lang == 0) s else mapOf(
    "Berhenti" to "Stopped", "Menyalakan node" to "Starting node", "Mencari peer" to "Finding peers",
    "Sinkronisasi" to "Syncing", "Jeda: terlalu panas" to "Paused: too hot", "HP hangat: 1 thread" to "Phone warm: 1 thread",
    "Node berhenti, lihat log" to "Node stopped, see logs", "Error, lihat log" to "Error, see logs",
)[s] ?: s

@Composable
fun NetworkInfo() {
    val s = Live.stats
    fun v(k: String) = s?.optString(k)?.ifEmpty { null } ?: "—"
    Panel(t("Info jaringan", "Network info")) {
        listOf(
            "Chain" to "ARMX-TESTNET-1",
            t("Kesulitan", "Difficulty") to v("difficulty_formatted"),
            "Hashrate" to v("network_hashrate_formatted"),
            "Algo" to v("pow_algo_name"),
            t("Suplai beredar", "Circulating") to v("circulating_supply"),
            "Mempool" to v("mempool_size"),
            "Total tx" to v("total_tx"),
            t("Target blok", "Block time") to "120 s",
            t("Hadiah blok", "Block reward") to v("block_reward") + " tARMX",
            "Halving" to "1.050.000",
            t("Kematangan", "Maturity") to "10",
            t("Port P2P", "P2P port") to "19335",
        ).forEach { (k, x) ->
            Row(Modifier.fillMaxWidth()) {
                Text(k, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(x)
            }
        }
    }
}

@Composable
fun Logs() {
    val ctx = LocalContext.current
    Panel("Logs") {
        OutlinedButton(onClick = {
            ctx.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("log", Live.log.joinToString("\n")))
        }) { Text(t("Salin log", "Copy logs")) }
        Text(
            Live.log.joinToString("\n").ifEmpty { t("Belum ada log", "No logs yet") },
            fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp,
        )
    }
}

@Composable
fun Receive(address: String) {
    val qr = remember(address) {
        val m = QRCodeWriter().encode(address, BarcodeFormat.QR_CODE, 512, 512)
        Bitmap.createBitmap(IntArray(512 * 512) { if (m[it % 512, it / 512]) -0x1000000 else -1 }, 512, 512, Bitmap.Config.RGB_565).asImageBitmap()
    }
    Image(qr, "QR", Modifier.fillMaxWidth())
}

@Composable
fun Send() {
    val ctx = LocalContext.current
    val auth = rememberAuth()
    val scope = rememberCoroutineScope()
    var to by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    Panel(t("Kirim", "Send")) {
        OutlinedTextField(to, { to = it.trim() }, Modifier.fillMaxWidth(), label = { Text(t("Alamat tujuan", "Recipient")) })
        OutlinedTextField(amount, { amount = it.replace(',', '.') }, Modifier.fillMaxWidth(), label = { Text(t("Jumlah tARMX", "Amount tARMX")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        val ready = Live.synced && Live.running
        Button(
            onClick = { confirm = true },
            enabled = ready && !busy && to.startsWith("armx1") && amount.toBigDecimalOrNull()?.signum() == 1,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) t("Mengirim...", "Sending...") else t("Kirim", "Send")) }
        if (!ready) Text(t("Nyalakan mining dan tunggu tersinkron.", "Start mining and wait for sync."))
        if (result.isNotEmpty()) Text(result, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("${t("Kirim", "Send")} $amount tARMX?") },
        text = { Text(to) },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                auth {
                    val words = Wallet.phrase(ctx)
                    if (words != null) {
                        busy = true
                        scope.launch {
                            result = withContext(Dispatchers.IO) { send(ctx.applicationContext, words, to, amount) }
                            busy = false
                        }
                    }
                }
            }) { Text(t("Kirim", "Send")) }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("Batal", "Cancel")) } },
    )
}

/** Keystore sementara dari seed phrase, dihapus setelah transaksi. */
private fun send(c: Context, words: String, to: String, amount: String): String {
    val file = File(c.filesDir, "send.json")
    val pass = UUID.randomUUID().toString() + "-Aa1!"
    fun run(name: String, args: List<String>, input: String?): String {
        val pb = Bin.builder(c, name, args)
        pb.environment()["ARMX_WALLET_PASSPHRASE"] = pass
        val p = pb.start()
        p.outputStream.use { o -> input?.let { o.write(it.toByteArray()) } }
        val out = p.inputStream.bufferedReader().readText()
        check(p.waitFor(90, TimeUnit.SECONDS) && p.exitValue() == 0) { out.takeLast(400) }
        return out
    }
    return try {
        file.delete()
        run("armwallet", listOf("-network", "testnet", "-restore-interactive", "-file", file.absolutePath), words + "\n")
        run("armsend", listOf("-network", "testnet", "-wallet", file.absolutePath, "-to", to, "-amount", amount,
            "-daemon", Live.rpc, "-datadir", Bin.dataDir(c).absolutePath), null).takeLast(600)
    } catch (e: Exception) {
        e.message ?: "Error"
    } finally {
        file.delete()
    }
}

@Composable
fun Profile() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(prefs(ctx).getString("name", "") ?: "") }
    Panel(t("Profil", "Profile")) {
        OutlinedTextField(name, { name = it.take(30); prefs(ctx).edit().putString("name", name).apply() },
            Modifier.fillMaxWidth(), label = { Text(t("Nama", "Name")) }, singleLine = true)
        Text(Wallet.address(ctx) ?: "", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        Text("${t("Blok ditemukan", "Blocks mined")}: ${prefs(ctx).getInt("blocks", 0)}")
    }
    Panel(t("Bahasa", "Language")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Indonesia", "English").forEachIndexed { i, n ->
                FilterChip(Look.lang == i, { Look.setLang(ctx, i) }, { Text(n) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Material You (Android 12+)", Modifier.weight(1f))
            Switch(Look.dynamic, { Look.setDynamic(ctx, it) })
        }
    }
}
