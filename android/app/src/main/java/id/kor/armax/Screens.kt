@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package id.kor.armax

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.draw.alpha
import android.content.*
import android.net.Uri
import android.provider.Settings as Sys
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun Root() {
    val ctx = LocalContext.current
    var address by remember { mutableStateOf(Wallet.address(ctx)) }
    var page by remember { mutableStateOf("home") }
    var banner by remember { mutableStateOf(true) }
    var morph by remember { mutableStateOf(false) }
    val me = address ?: return if (Look.lite) Lite() else Onboarding { address = Wallet.address(ctx) }
    BackHandler(page != "home") { page = "home" }
    val tabs = listOf(
        Triple("home", t("Beranda", "Home"), Icons.Default.Home), Triple("history", t("Riwayat", "History"), Icons.Default.History),
        Triple("mine", "Mining", Icons.Default.Bolt), Triple("net", t("Jaringan", "Network"), Icons.Default.Dns),
        Triple("logs", "Logs", Icons.Default.Terminal),
    )
    // landscape: menu pindah ke samping supaya tinggi layar dipakai untuk isi
    val wide = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        AnimatedVisibility(banner, exit = shrinkVertically() + fadeOut()) {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer).clickable { banner = false }.padding(12.dp)) {
            Text(t("TESTNET — koin tidak bernilai uang", "TESTNET — NO MONETARY VALUE"), Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onTertiaryContainer)
            Icon(Icons.Default.Close, t("Tutup", "Close"), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_fg), null, Modifier.size(36.dp))
            Text("SlopArmax", fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
            if (Live.running) Box(Modifier.padding(start = 8.dp).size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
            Spacer(Modifier.weight(1f))
            if (page != "home") IconButton({ page = "home" }) { Icon(Icons.Default.ArrowBack, null) }
            IconButton({ page = "settings" }, Modifier.bouncy()) { Icon(Icons.Default.Settings, null) }
        }
        PoolSync(me)
        Row(Modifier.weight(1f)) {
        if (wide) PillBar(tabs, page, vertical = true) { morph = false; page = it }
        SharedTransitionLayout(Modifier.weight(1f).fillMaxHeight()) {
            val transition = this
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    fun order(p: String) = tabs.indexOfFirst { it.first == p }
                    val from = order(initialState)
                    val to = order(targetState)
                    // antar tab geser sedikit sesuai arah; halaman lain cukup memudar
                    val dir = if (from < 0 || to < 0) 0 else if (to > from) 1 else -1
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { dir * it / 10 }) togetherWith fadeOut(tween(160))
                },
                label = "page",
            ) { p ->
                CompositionLocalProvider(LocalShared provides (transition to this@AnimatedContent)) {
                    if (p == "mine" && wide) Row(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                            Orb(if (morph) Modifier.shared("act-mine") else Modifier)
                        }
                        Column(Modifier.weight(1f).fillMaxHeight().elastic().verticalScroll(rememberScrollState()).padding(end = 16.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            MiningDetails()
                            PoolSettings()
                        }
                    } else Column(
                        Modifier.fillMaxSize().elastic().verticalScroll(rememberScrollState()).padding(16.dp)
                            .wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        @Composable
                        fun Morph(content: @Composable ColumnScope.() -> Unit) =
                            Column(if (morph) Modifier.fillMaxWidth().shared("act-$p") else Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                        when (p) {
                            "history" -> History(me, 50)
                            "mine" -> {
                                MiningCore(if (morph) Modifier.shared("act-mine") else Modifier)
                                PoolSettings()
                            }
                            "net" -> NetworkPage()
                            "logs" -> Logs()
                            "send" -> Morph { Send() }
                            "receive" -> Morph { Panel(t("Terima", "Receive")) { Receive(me); Address(me) } }
                            "convert" -> Morph { Convert() }
                            "settings" -> { Profile(); Settings(); WalletTab(me) { address = null; page = "home" }; Credits() }
                            else -> HomePage(me) { morph = it != "history"; page = it }
                        }
                    }
                }
            }
        }
        }
        if (!wide) PillBar(tabs, page) { morph = false; page = it }
    }
}

/** Menu berbentuk pil (bawah, atau samping saat landscape); penanda bergeser ke tab yang dipilih. */
@Composable
private fun PillBar(tabs: List<Triple<String, String, ImageVector>>, page: String, vertical: Boolean = false, go: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val selected = tabs.indexOfFirst { it.first == page }
    val shape = if (vertical) Modifier.fillMaxHeight().padding(start = 12.dp, top = 8.dp, bottom = 8.dp).width(76.dp)
    else Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(64.dp)
    BoxWithConstraints(shape.clip(RoundedCornerShape(32.dp)).background(c.surfaceVariant).padding(6.dp)) {
        val width = if (vertical) maxWidth else maxWidth / tabs.size
        val height = if (vertical) maxHeight / tabs.size else maxHeight
        val at by animateDpAsState(
            (if (vertical) height else width) * selected.coerceAtLeast(0),
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "pill",
        )
        if (selected >= 0) Box(
            Modifier.offset(x = if (vertical) 0.dp else at, y = if (vertical) at else 0.dp)
                .size(width, height).clip(CircleShape).background(c.primary),
        )
        tabs.forEachIndexed { i, (id, label, icon) ->
            val tint by animateColorAsState(if (i == selected) c.onPrimary else c.onSurfaceVariant, label = "tab")
            Column(
                Modifier.offset(x = if (vertical) 0.dp else width * i, y = if (vertical) height * i else 0.dp)
                    .size(width, height).clip(CircleShape).clickable { go(id) }.bouncy(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, null, tint = tint)
                Text(label, maxLines = 1, fontSize = 12.sp, color = tint)
            }
        }
    }
}

@Composable
fun KV(k: String, v: String, icon: ImageVector? = null) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    if (icon != null) Icon(icon, null, Modifier.size(16.dp).align(Alignment.CenterVertically), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(k, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(v, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
}

@Composable
private fun RollingKV(k: String, v: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(k, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
        Rolling("kv_$k", v, LocalTextStyle.current, LocalContentColor.current)
    }
}

@Composable
private fun Address(a: String) {
    val ctx = LocalContext.current
    val (copied, markCopied) = rememberCopied()
    Text(a, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton({ ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("address", a)); markCopied() }) {
            CopyIcon(copied, null); Text(" " + t("Salin", "Copy"))
        }
        FilledTonalButton({ ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, a), null)) }) {
            Icon(Icons.Default.Share, null); Text(" " + t("Bagikan", "Share"))
        }
    }
}

@Composable
private fun HomePage(me: String, go: (String) -> Unit) {
    val ctx = LocalContext.current
    var hide by remember { mutableStateOf(prefs(ctx).getBoolean("hideBalance", false)) }
    val c = MaterialTheme.colorScheme
    val isPool = prefs(ctx).getBoolean("pool", true)
    val pool = Live.pool
    val poolError = Live.poolError
    // node mati atau belum sinkron: pakai saldo terakhir yang sudah sinkron
    val cached = prefs(ctx).getString("lastBalance", null)
    val spendable = if (Live.synced) Live.balance ?: cached else cached
    Stagger("home", 0) {
        Column(Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(24.dp)).padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Saldo tersedia", "Spendable balance"), Modifier.weight(1f), color = c.onSurfaceVariant)
                IconButton({ hide = !hide; prefs(ctx).edit().putBoolean("hideBalance", hide).apply() }) {
                    Icon(if (hide) Icons.Default.VisibilityOff else Icons.Default.Visibility, null, tint = c.onSurface)
                }
            }
            val shown = spendable?.toBigDecimalOrNull()?.setScale(8, java.math.RoundingMode.DOWN)?.toPlainString()
            BigBalance(if (hide) "••••••••" else shown ?: "—", c.primary)
            Text("tARMX", color = c.onSurfaceVariant)
            if (!Live.synced) Text(
                if (cached != null) t("Saldo terakhir saat tersinkron", "Last synced balance")
                else t("Mulai mining agar node aktif dan saldo diperbarui.", "Start mining to run the node and update balance."),
                fontSize = 12.sp, color = c.onSurfaceVariant,
            )
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            var full by remember { mutableStateOf(false) }
            val (copied, markCopied) = rememberCopied()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (full) me else me.take(8) + "••••••" + me.takeLast(4),
                    Modifier.weight(1f).clickable { full = !full }, fontSize = 14.sp, color = c.onSurface)
                IconButton({ ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("address", me)); markCopied() }, Modifier.bouncy()) {
                    CopyIcon(copied, t("Salin alamat", "Copy address"), c.onSurface)
                }
            }
            Text(if (full) t("Ketuk alamat untuk menyembunyikan", "Tap address to hide") else t("Ketuk alamat untuk melihat penuh", "Tap address to show in full"),
                fontSize = 12.sp, color = c.onSurfaceVariant)
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            if (isPool) {
                Text(t("Saldo pool (belum dibayar)", "Pool balance (unpaid)"), fontSize = 12.sp, color = c.onSurfaceVariant)
                Rolling("unpaid", if (hide) "••••" else pool?.let { coins(it.optLong("pending_balance")) } ?: "—", MidNumberStyle.copy(fontSize = 22.sp), c.onSurface)
            }
            RollingKV(t("Belum matang", "Immature"), if (hide) "••••" else if (isPool) pool?.let { coins(it.optLong("immature_balance")) } ?: "—" else Live.immature ?: "—")
            if (isPool) {
                pool?.let {
                    RollingKV(t("Sudah dibayar", "Paid out"), if (hide) "••••" else coins(it.optLong("total_paid")))
                    RollingKV("Pool 10m", hs(it.optDouble("hashrate_10m", 0.0)))
                    RollingKV("Share", it.optLong("valid_shares").toString())
                }
                if (poolError) Text(t("Data pool gagal diambil, dicoba lagi.", "Could not load pool data, retrying."), fontSize = 12.sp, color = c.onSurfaceVariant)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf<Triple<String, String, ImageVector>>(
            Triple("send", t("Kirim", "Send"), Icons.Default.ArrowUpward), Triple("receive", t("Terima", "Receive"), Icons.Default.ArrowDownward),
            Triple("convert", t("Tukar", "Convert"), Icons.Default.SwapHoriz), Triple("mine", "Mining", Icons.Default.Bolt),
        ).forEach { (id, label, icon) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledTonalIconButton(
                    { go(id) }, Modifier.shared("act-$id").size(64.dp).bouncy(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (id == "mine") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (id == "mine") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    ),
                ) { Icon(icon, label) }
                Text(label, fontSize = 12.sp)
            }
        }
    }
    History(me, 3)
    TextButton({ go("history") }) { Text(t("Lihat semua", "See all")) }
    Panel(t("Akun & jaringan", "Account & network")) {
        KV("Next nonce", "#" + (Live.acct?.optString("next_nonce") ?: "—"))
        KV("Pending nonce", "#" + (Live.acct?.optString("pending_nonce") ?: "—"))
        KV("Network", "ARMX-TESTNET-1")
        KV("Endpoint", t("Node lokal", "Local node"))
    }
}

@Composable
fun PoolSync(me: String) {
    val isPool = prefs(LocalContext.current).getBoolean("pool", true)
    LaunchedEffect(me, isPool) {
        Live.pool = null
        Live.poolError = false
        while (isPool) {
            val result = fetchPool(me)
            if (result != null) {
                Live.pool = result
                Live.poolAt = System.currentTimeMillis()
            }
            Live.poolError = result == null
            kotlinx.coroutines.delay(30_000)
        }
    }
}

private fun org.json.JSONArray?.objects() = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun hs(v: Double) = if (v >= 1_000_000) "%.2f MH/s".format(java.util.Locale.US, v / 1_000_000) else "%.1f kH/s".format(java.util.Locale.US, v / 1_000)

@Composable
private fun History(me: String, max: Int) {
    var filter by remember { mutableStateOf(0) }
    val full = max > 3
    val pool = if (prefs(LocalContext.current).getBoolean("pool", true)) Live.pool else null
    val rewards = pool?.optJSONArray("block_rewards").objects().sortedByDescending { it.optLong("height") }

    if (full && pool != null) {
        Stagger("hist0", 0) {
            Panel(t("Ringkasan pool", "Pool summary")) {
                RollingKV(t("Belum dibayar", "Unpaid"), coins(pool.optLong("pending_balance")) + " tARMX")
                RollingKV(t("Sudah dibayar", "Paid out"), coins(pool.optLong("total_paid")) + " tARMX")
                RollingKV(t("Perkiraan blok berikutnya", "Estimated next block"), coins(pool.optLong("estimated_reward")) + " tARMX")
                RollingKV(t("Porsi ronde ini", "Round share"), "%.2f%%".format(java.util.Locale.US, pool.optDouble("round_share_pct", 0.0)))
                HorizontalDivider()
                RollingKV("Hashrate 10m", hs(pool.optDouble("hashrate_10m", 0.0)))
                RollingKV("Hashrate 1h", hs(pool.optDouble("hashrate_1h", 0.0)))
                RollingKV("Hashrate 24h", hs(pool.optDouble("hashrate_24h", 0.0)))
                RollingKV(t("Share diterima / ditolak", "Shares accepted / rejected"), "${pool.optLong("valid_shares")} / ${pool.optLong("invalid_shares")}")
                RollingKV(t("Worker aktif", "Active workers"), "${pool.optInt("active_workers")}")
                Text(t("Diperbarui", "Updated") + " " + SimpleDateFormat("HH:mm:ss").format(Date(Live.poolAt)), fontSize = 12.sp)
            }
        }
    }
    if (full) {
        Stagger("hist1", 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(t("Semua", "All"), t("Diterima", "Received"), t("Terkirim", "Sent"), "Mined", "Pool").forEachIndexed { i, n ->
                    FilterChip(filter == i, { filter = i }, { Text(n) }, Modifier.bouncy(filter == i))
                }
            }
        }
    }

    Stagger(if (full) "hist2" else "homeHistory", 2) {
        AnimatedContent(
            targetState = filter,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { dir * it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -dir * it / 3 } + fadeOut(tween(90))) using SizeTransform(clip = false)
            },
            label = "filter",
        ) { f ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (rewards.isNotEmpty() && (f == 0 || f == 4)) {
                    val need = pool?.optInt("coinbase_maturity", 10) ?: 10
                    val row: @Composable (org.json.JSONObject) -> Unit = { r ->
                        val orphan = r.optBoolean("orphaned")
                        val state = when {
                            orphan -> t("Yatim, tidak dibayar", "Orphaned, not paid")
                            r.optBoolean("mature") -> t("Matang", "Mature")
                            else -> t("Menunggu", "Maturing") + " ${r.optLong("confirmations")}/$need"
                        }
                        KV("#${r.optLong("height")}", (if (orphan) "" else "+") + coins(r.optLong("reward")) + " tARMX", Icons.Default.Bolt)
                        Text(state, fontSize = 12.sp, color = if (orphan) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                    if (full) Panel(t("Reward pool", "Pool rewards")) {
                        rewards.take(50).forEachIndexed { i, r ->
                            Stagger("reward${r.optLong("height")}", i) { row(r) }
                        }
                    } else CardStack(t("Reward pool", "Pool rewards"), rewards.take(3), row)
                }
                if (f == 4) {
                    if (rewards.isEmpty()) Panel("Pool") { Text(t("Belum ada reward pool", "No pool rewards yet")) }
                } else {
                    val rows = Live.txs.objects().mapNotNull {
                        val tx = it.optJSONObject("tx") ?: return@mapNotNull null
                        val kind = if (tx.optString("sender") == me) 2 else if (!tx.optString("sender").startsWith("armx1")) 3 else 1
                        Triple(kind, tx, it)
                    }.filter { f == 0 || it.first == f }.sortedByDescending { it.third.optLong("timestamp") }.take(max)
                    Panel(t("Transaksi dompet", "Wallet transactions")) {
                        if (rows.isEmpty()) Text(
                            if (Live.txs == null) t("Mulai mining agar node aktif dan riwayat dimuat.", "Start mining so the node can load history.")
                            else t("Belum ada transaksi. Aktivitas muncul setelah kamu kirim atau terima tARMX.", "No transactions yet. Activity appears once you send or receive tARMX.")
                        )
                        rows.forEachIndexed { i, (kind, tx, r) ->
                            Stagger("tx${r.optLong("timestamp")}-$i", i) {
                                KV(listOf("", t("Diterima", "Received"), t("Terkirim", "Sent"), "Mined")[kind],
                                    coins(tx.optLong("amount")) + " tARMX",
                                    listOf(null, Icons.Default.ArrowDownward, Icons.Default.ArrowUpward, Icons.Default.Bolt)[kind])
                                Text(SimpleDateFormat("dd MMM HH:mm").format(Date(r.optLong("timestamp") * 1000)) + " • " + r.optString("status"), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkPage() {
    val ctx = LocalContext.current
    val s = Live.stats
    fun v(k: String) = s?.optString(k)?.ifEmpty { null } ?: "—"
    Stagger("net0", 0) {
        Panel {
            val syncing = Live.running && !Live.synced
            val blink = if (syncing) rememberInfiniteTransition(label = "sync").animateFloat(
                1f, 0.2f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "blink",
            ).value else 1f
            Row {
                Text(if (Live.synced || syncing) "● " else "○ ", Modifier.alpha(blink), color = MaterialTheme.colorScheme.primary)
                Text(if (Live.synced) t("Tersinkron", "Synced") else t("Belum tersinkron", "Not synced"))
            }
            KV("Network", "ARMX-TESTNET-1")
        }
    }
    Stagger("net1", 1) {
        Panel("Chain & Consensus") {
            KV("Block height", "#${Live.height}")
            KV("Difficulty", v("difficulty_formatted"))
            KV("Hashrate", v("network_hashrate_formatted"))
            KV("Algo", v("pow_algo_name"))
            KV("Mempool", v("mempool_size"))
            KV("Target", "120 s / block")
        }
    }
    Stagger("net2", 2) {
        Panel("Tokenomics & Supply") {
            val now = s?.optDouble("circulating_supply", 0.0) ?: 0.0
            KV(t("Beredar", "Circulating"), "${v("circulating_supply")} tARMX")
            LinearProgressIndicator(progress = { (now / 126_000_000).toFloat() }, modifier = Modifier.fillMaxWidth())
            KV("Max cap", "126,000,000")
        }
    }
    Stagger("net3", 3) {
        Panel("Block Reward & Halving") {
            val left = 1_050_000 - Live.height % 1_050_000
            KV(t("Hadiah blok", "Block reward"), v("block_reward") + " tARMX")
            KV(t("Blok ke halving", "Blocks to halving"), "$left")
            KV(t("Perkiraan", "Estimate"), "~${left / 720} " + t("hari", "days"))
            KV(t("Irama harian", "Daily cadence"), "720 blocks")
        }
    }
    Stagger("net4", 4) {
        Panel("P2P Mesh Network") {
            KV(t("Peer aktif", "Active peers"), "${Live.peers}")
            KV(t("Peer dikenal", "Known peers"), v("peers_known"))
        }
    }
    Stagger("net5", 5) {
        Panel("App & Engine") {
            KV(t("Versi app", "App version"), ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "—")
            KV("Crypto", "Native CGO (ARM64)")
        }
    }
    Button({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://testnet.explorer.armax-coin.cloud/explorer"))) }, Modifier.fillMaxWidth()) { Text("Armaxcoin Explorer") }
}

@Composable
private fun PoolSettings() {
    val ctx = LocalContext.current
    val p = prefs(ctx)
    var pool by remember { mutableStateOf(p.getBoolean("pool", true)) }
    Panel(t("Protokol mining", "Mining protocol")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(true to "Stratum Pool", false to "Solo (node)").forEach { (v, n) ->
                FilterChip(pool == v, { pool = v; p.edit().putBoolean("pool", v).apply() }, { Text(n) }, enabled = !Live.running)
            }
        }
        if (pool) listOf(Triple("poolUrl", "Endpoint", "stratum+tcp://pool.armax-coin.cloud:3333"), Triple("worker", "Worker ID", "phone"), Triple("poolPass", "Pool pass", "x")).forEach { (k, n, d) ->
            var x by remember { mutableStateOf(p.getString(k, d) ?: d) }
            OutlinedTextField(x, { x = it.trim(); p.edit().putString(k, x).apply() }, Modifier.fillMaxWidth(), label = { Text(n) }, singleLine = true, enabled = !Live.running)
        }
    }
    Panel(t("Latar belakang & baterai", "Background & battery")) {
        Text(t("Matikan pembatasan baterai agar mining tetap jalan saat layar mati. Xiaomi/Redmi: aktifkan juga Autostart.", "Disable battery restrictions so mining continues with screen off. Xiaomi/Redmi: also enable Autostart."), fontSize = 12.sp)
        OutlinedButton({ ctx.startActivity(Intent(Sys.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))) }) { Text(t("Buka info app", "Open app info")) }
    }
}

@Composable
private fun Convert() {
    Panel(t("Tukar tARMX → ARMX", "Convert tARMX → ARMX")) {
        Text(t("Fitur dalam pengembangan", "Feature under development"), fontWeight = FontWeight.SemiBold)
        Text(t("tARMX adalah koin uji tanpa nilai uang. Proses konversi resmi akan diumumkan setelah Mainnet diluncurkan.", "tARMX are test coins without monetary value. An official conversion process will be announced after Mainnet launches."))
        KV("Protocol", "Testnet Burn & Claim")
        KV("Security", "ML-DSA-65")
        Button({}, Modifier.fillMaxWidth(), enabled = false) { Text(t("Tukar (belum tersedia)", "Convert (unavailable)")) }
    }
}

@Composable
private fun BigBalance(v: String, color: Color) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val size = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth / (v.length * 0.62f)).toSp() }
        Rolling(
            "spendable",
            v,
            androidx.compose.ui.text.TextStyle(
                fontSize = if (size.value > 48f) 48.sp else size,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            ),
            color,
        )
    }
}


private suspend fun fetchPool(address: String): org.json.JSONObject? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
        val c = java.net.URL("https://pool.armax-coin.cloud/api/miner/$address").openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        try {
            org.json.JSONObject(c.inputStream.bufferedReader().readText())
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}

fun coins(armoids: Long) = java.math.BigDecimal.valueOf(armoids, 8).toPlainString()
