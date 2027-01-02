package id.kor.armax

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.material.icons.filled.CheckCircle
import android.content.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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

@Composable
fun Logs() {
    val ctx = LocalContext.current
    Panel("Logs") {
        val (copied, markCopied) = rememberCopied()
        OutlinedButton(onClick = {
            ctx.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("log", Live.log.joinToString("\n")))
            markCopied()
        }) { CopyIcon(copied, null); Text(" " + t("Salin log", "Copy logs")) }
        Text(
            Live.log.joinToString("\n").ifEmpty { t("Belum ada log", "No logs yet") },
            fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 14.sp,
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
    var fee by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    Panel(t("Kirim", "Send")) {
        KV(t("Saldo tersedia", "Spendable"), "${Live.balance ?: "—"} tARMX")
        OutlinedTextField(to, { to = it.trim() }, Modifier.fillMaxWidth(), label = { Text(t("Alamat tujuan", "Recipient")) },
            trailingIcon = { IconButton({ to = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: to }) { Icon(Icons.Default.ContentPaste, null) } })
        OutlinedTextField(amount, { amount = it.replace(',', '.') }, Modifier.fillMaxWidth(), label = { Text(t("Jumlah tARMX", "Amount tARMX")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            trailingIcon = { TextButton({
                val m = (Live.balance?.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO) - (fee.toBigDecimalOrNull() ?: "0.001".toBigDecimal())
                if (m.signum() > 0) amount = m.toPlainString()
            }) { Text("MAX") } })
        OutlinedTextField(fee, { fee = it.replace(',', '.') }, Modifier.fillMaxWidth(), label = { Text(t("Biaya miner (kosong = otomatis)", "Miner fee (blank = auto)")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        KV("Total", ((amount.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO) + (fee.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO)).toPlainString() + if (fee.isEmpty()) t(" + biaya otomatis", " + auto fee") else "")
        KV("Nonce", "#" + (Live.acct?.optString("next_nonce") ?: "—"))
        val ready = Live.synced && Live.running
        Button(
            onClick = { confirm = true },
            enabled = ready && !busy && to.startsWith("armx1") && amount.toBigDecimalOrNull()?.signum() == 1,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) t("Mengirim...", "Sending...") else t("Tinjau & tanda tangani", "Review & sign")) }
        if (!ready) Text(t("Nyalakan mining dan tunggu tersinkron.", "Start mining and wait for sync."))
        AnimatedVisibility(sent, enter = scaleIn(spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessLow)) + fadeIn()) {
            Icon(Icons.Default.CheckCircle, t("Terkirim", "Sent"), Modifier.fillMaxWidth().height(96.dp), tint = MaterialTheme.colorScheme.primary)
        }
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
                        sent = false
                        scope.launch {
                            val (ok, message) = withContext(Dispatchers.IO) { send(ctx.applicationContext, words, to, amount, fee) }
                            sent = ok
                            result = message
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
private fun send(c: Context, words: String, to: String, amount: String, fee: String): Pair<Boolean, String> {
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
        true to run("armsend", listOf("-network", "testnet", "-wallet", file.absolutePath, "-to", to, "-amount", amount,
            "-daemon", Live.rpc, "-datadir", Bin.dataDir(c).absolutePath, "-yes") + (if (fee.isEmpty()) emptyList() else listOf("-fee", fee)), null).takeLast(600)
    } catch (e: Exception) {
        false to (e.message ?: "Error")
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
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(t("Sistem", "System"), "English", "Español", "Русский", "Indonesia").forEachIndexed { i, n ->
                FilterChip(Look.lang == i, { Look.setLang(ctx, i) }, { Text(n) }, Modifier.bouncy(Look.lang == i))
            }
        }
    }
}
