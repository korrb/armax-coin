package id.kor.armax

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val BECH32 = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"

/** Alamat testnet: "armx1" + 32 byte Bech32 (BIP-173). Checksum menolak salah ketik. */
fun validAddress(a: String): Boolean {
    if (a.length != 63 || !a.startsWith("armx1")) return false
    val data = a.drop(5).map { BECH32.indexOf(it) }
    if (data.any { it < 0 } || data[51] and 15 != 0) return false
    val hrp = "armx".map { it.code shr 5 } + 0 + "armx".map { it.code and 31 }
    val gen = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
    var chk = 1
    for (v in hrp + data) {
        val top = chk shr 25
        chk = ((chk and 0x1ffffff) shl 5) xor v
        for (i in 0..4) if ((top shr i) and 1 == 1) chk = chk xor gen[i]
    }
    return chk == 1
}

/** Mining tanpa dompet: hanya alamat penerima, tidak ada seed atau kunci. */
@Composable
fun Lite() {
    val ctx = LocalContext.current
    val p = prefs(ctx)
    var address by remember { mutableStateOf(p.getString("liteAddress", "") ?: "") }
    var pool by remember { mutableStateOf(p.getBoolean("pool", true)) }
    val valid = validAddress(address)
    fun set(v: String) {
        address = v.trim().lowercase()
        p.edit().putString("liteAddress", address).apply()
        Live.balance = null
    }
    fun leave() {
        Live.balance = null
        Live.immature = null
        Live.acct = null
        Live.txs = null
        Live.pool = null
        Look.setLite(ctx, false)
    }
    BackHandler(!Live.running) { leave() }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().elastic().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("SlopArmax Lite", fontWeight = FontWeight.SemiBold, fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
        Text(t("TESTNET — koin tidak bernilai uang", "TESTNET — NO MONETARY VALUE"), fontSize = 12.sp)
        Panel(t("Protokol mining", "Mining protocol")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true to "Stratum Pool", false to "Solo (node)").forEach { (v, n) ->
                    FilterChip(pool == v, {
                        pool = v
                        p.edit().putBoolean("pool", v).apply()
                        Live.balance = null
                    }, { Text(n) }, enabled = !Live.running)
                }
            }
            if (pool) Text(t("Koneksi ke pool tidak terenkripsi.", "The pool connection is not encrypted."), fontSize = 12.sp)
        }
        Panel(t("Alamat penerima", "Payout address")) {
            OutlinedTextField(
                address, { set(it) }, Modifier.fillMaxWidth(),
                label = { Text("armx1...") },
                enabled = !Live.running,
                isError = address.isNotEmpty() && !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrect = false),
                trailingIcon = {
                    IconButton(
                        { ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()?.let { set(it) } },
                        enabled = !Live.running,
                    ) { Icon(Icons.Default.ContentPaste, null) }
                },
            )
            if (valid) Text(
                t("Cek lagi awal dan akhirnya: ", "Check the start and end: ") + address.take(10) + " … " + address.takeLast(6),
                fontSize = 12.sp,
            ) else if (address.isNotEmpty()) Text(t("Alamat tidak valid", "Invalid address"), color = MaterialTheme.colorScheme.error)
            Text(t("Jangan pernah masukkan seed phrase di sini.", "Never enter a seed phrase here."), fontSize = 12.sp)
        }
        if (valid) {
            key(pool) { PoolSync(address) }
            Panel(if (pool) t("Saldo pool (belum dibayar)", "Pool balance (unpaid)") else t("Saldo tersedia", "Spendable balance")) {
                val shown = if (pool) Live.pool?.let { coins(it.optLong("pending_balance")) } else Live.balance
                Text("${shown ?: "—"} tARMX", style = MidNumberStyle)
                if (pool) Live.pool?.let { Text("${t("Sudah dibayar", "Paid out")}: ${coins(it.optLong("total_paid"))}", fontSize = 12.sp) }
                if (pool && Live.poolError) Text(t("Data pool gagal diambil, dicoba lagi.", "Could not load pool data, retrying."), fontSize = 12.sp)
                if (!pool && !Live.synced) Text(t("Saldo lengkap setelah node tersinkron.", "Balance is complete once the node has synced."), fontSize = 12.sp)
            }
            MiningCore()
        }
        TextButton({ leave() }, Modifier.fillMaxWidth(), enabled = !Live.running) {
            Text(if (Live.running) t("Berhentikan mining untuk keluar", "Stop mining to remove") else t("Kembali", "Back"))
        }
        Credits()
    }
}
