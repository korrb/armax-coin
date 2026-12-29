package id.kor.armax

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import kotlin.concurrent.thread

private const val PAUSE_AT = 45f
private const val RESUME_AT = 43f
private const val ONE_THREAD_AT = 42f
private const val FULL_AT = 40f
private const val LOW_BATTERY = 15

class MinerService : Service() {
    @Volatile private var wanted = false
    private var worker: Thread? = null
    @Volatile private var rpc = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == "stop") {
            wanted = false
            worker?.interrupt()
            if (worker?.isAlive != true) stopSelf()
            return START_NOT_STICKY
        }
        foreground()
        if (!wanted) {
            val previous = worker
            wanted = true
            Live.running = true
            worker = thread(name = "armax") {
                runCatching { previous?.join() }
                Thread.interrupted()
                loop()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wanted = false
        worker?.interrupt()
        super.onDestroy()
    }

    private fun foreground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("mine", "Mining", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "mine")
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(t("SlopArmax berjalan", "SlopArmax is running"))
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun pipe(p: Process, miner: Boolean) = thread {
        val rate = Regex("\\| (\\d+) threads \\| ([\\d.]+ [kM]?H/s)")
        val poolRate = Regex("\\[Stratum] ([\\d.]+) H/s")
        runCatching {
            p.inputStream.bufferedReader().forEachLine { line ->
                Live.addLog(line)
                if (miner) {
                    // mode pool: format log stratum berbeda dari mode solo
                    poolRate.find(line)?.let {
                        val hs = it.groupValues[1].toFloatOrNull() ?: 0f
                        Live.hashrate = when {
                            hs >= 1_000_000f -> "%.2f MH/s".format(java.util.Locale.US, hs / 1_000_000f)
                            hs >= 1_000f -> "%.2f kH/s".format(java.util.Locale.US, hs / 1_000f)
                            else -> "%.0f H/s".format(java.util.Locale.US, hs)
                        }
                        Live.history = (Live.history + hs).takeLast(60)
                    }
                    if ("[Stratum Share] Accepted" in line) Live.shares++
                    rate.find(line)?.let {
                        val text = it.groupValues[2]
                        Live.hashrate = text
                        Live.history = (Live.history + toHs(text)).takeLast(60)
                    }
                    if ("[OK ACCEPTED]" in line) {
                        Live.blocks = prefs(this).getInt("blocks", 0) + 1
                        prefs(this).edit().putInt("blocks", Live.blocks).apply()
                    }
                }
            }
        }
    }

    // RPC memberi saldo dalam Armoid (1 tARMX = 100.000.000 Armoid)
    private fun armx(o: JSONObject, key: String) =
        if (o.has(key)) java.math.BigDecimal.valueOf(o.optLong(key), 8).toPlainString() else null

    private fun toHs(s: String): Float {
        val n = s.substringBefore(' ').toFloatOrNull() ?: 0f
        return when {
            s.endsWith("MH/s") -> n * 1_000_000f
            s.endsWith("kH/s") -> n * 1_000f
            else -> n
        }
    }

    private fun get(path: String): JSONObject? = runCatching {
        val c = URL(rpc + path).openConnection() as HttpURLConnection
        c.connectTimeout = 1500
        c.readTimeout = 2500
        try {
            JSONObject(c.inputStream.bufferedReader().readText())
        } finally {
            c.disconnect()
        }
    }.getOrNull()

    private fun loop() {
        val wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "armax:mine")
        wake.acquire()
        var node: Process? = null
        var miner: Process? = null
        var minerThreads = 0
        var cooling = false
        var warm = false
        var lastChange = 0L
        try {
            // Lite: belum ada dompet, hanya alamat penerima; pengaman tidak bisa dimatikan
            val wallet = Wallet.address(this)
            val lite = wallet == null
            val address = wallet ?: prefs(this).getString("liteAddress", null)?.takeIf { validAddress(it) } ?: return
            val useNode = !lite || !prefs(this).getBoolean("pool", true)
            fun unsafe(key: String) = !lite && prefs(this).getBoolean(key, false)
            val dir = Bin.dataDir(this).absolutePath
            Live.blocks = prefs(this).getInt("blocks", 0)
            Live.status = if (useNode) "Menyalakan node" else "Mining"
            Live.history = emptyList()
            Live.shares = 0
            Live.startedAt = System.currentTimeMillis()
            // port RPC acak; RPC dan P2P masuk hanya mendengarkan di HP sendiri
            val port = ServerSocket(0).use { it.localPort }.toString()
            rpc = "http://127.0.0.1:$port"
            Live.rpc = rpc
            java.io.File(dir).walkTopDown().filter { it.name == "debug.log" }.forEach { it.delete() }
            node = if (!useNode) null else Bin.builder(
                this, "armcoind",
                listOf(
                    "-network", "testnet", "-datadir", dir, "-loglevel", "warn",
                    "-rpcbind", "127.0.0.1", "-rpcport", port, "-p2pbind", "127.0.0.1",
                ),
            ).start()
            node?.let { pipe(it, false) }
            while (wanted) {
                if (node != null && !node.isAlive) {
                    Live.addLog("[app] node berhenti dengan kode ${node.exitValue()}")
                    Live.status = "Node berhenti, lihat log"
                    break
                }
                val stats = if (useNode) get("/stats") else null
                if (stats != null) {
                    Live.stats = stats
                    Live.height = stats.optLong("height")
                    Live.bestHeight = stats.optLong("best_peer_height")
                    Live.peers = stats.optInt("peers_active")
                    Live.synced = stats.optBoolean("synced") && Live.peers > 0
                    runCatching { org.json.JSONArray(URL("$rpc/history?address=$address&limit=50").readText()) }.getOrNull()?.let { Live.txs = it }
                    get("/balance?address=$address")?.let {
                        Live.acct = it
                        Live.balance = armx(it, "spendable_balance")
                        Live.immature = armx(it, "immature_balance")
                        if (!lite && Live.synced) Live.balance?.let { b -> prefs(this).edit().putString("lastBalance", b).apply() }
                    }
                } else {
                    Live.synced = false
                }

                val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val t = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                    ?.takeIf { it > 0 }?.let { it / 10f } // sebagian HP melapor 0 = tidak terbaca
                val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
                val charging = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                Live.temp = t
                val noHeatLimit = unsafe("noHeatLimit")
                val noBatteryLimit = unsafe("noBatteryLimit")
                val noDelay = unsafe("noDelay")
                if (t != null) {
                    if (t >= PAUSE_AT) cooling = true else if (t <= RESUME_AT) cooling = false
                    if (t >= ONE_THREAD_AT) warm = true else if (t <= FULL_AT) warm = false
                } else if (Build.VERSION.SDK_INT >= 29) {
                    // cadangan: status panas dari Android
                    val heat = getSystemService(PowerManager::class.java).currentThermalStatus
                    cooling = heat >= PowerManager.THERMAL_STATUS_SEVERE
                    warm = heat >= PowerManager.THERMAL_STATUS_MODERATE
                }

                val chosen = prefs(this).getInt("threads", (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4))
                    .coerceIn(1, Runtime.getRuntime().availableProcessors())
                val (target, reason) = when {
                    cooling && !noHeatLimit -> 0 to "Jeda: terlalu panas"
                    !noBatteryLimit && !charging && level < LOW_BATTERY -> 0 to "Jeda: baterai di bawah $LOW_BATTERY%"
                    !prefs(this).getBoolean("pool", true) && !Live.synced -> 0 to (if (Live.peers == 0) "Mencari peer" else "Sinkronisasi")
                    t == null && Build.VERSION.SDK_INT < 29 && !noHeatLimit -> 1 to "Sensor suhu tidak terbaca: 1 thread"
                    warm && !noHeatLimit -> 1 to "HP hangat: 1 thread"
                    else -> chosen to "Mining"
                }
                Live.status = reason

                if (miner != null && !miner.isAlive) {
                    miner = null
                    minerThreads = 0
                }
                // turun langsung; naik lagi paling cepat tiap 60 detik (kecuali baru mulai)
                val now = System.currentTimeMillis()
                val apply = target != minerThreads &&
                    (target < minerThreads || minerThreads == 0 || noDelay || now - lastChange > 60_000)
                if (apply) {
                    Bin.stop(miner)
                    miner = null
                    if (target > 0) {
                        miner = Bin.builder(
                            this, "armminer",
                            listOf(
                                "-network", "testnet", "-miner", address, "-datadir", dir,
                                "-threads", target.toString(), "-statsinterval", "5",
                                
                            ) + if (prefs(this).getBoolean("pool", true)) listOf(
                                "-pool", (prefs(this).getString("poolUrl", null)?.takeUnless { lite } ?: "stratum+tcp://pool.armax-coin.cloud:3333").replace("stratum+", ""),
                                "-worker", if (lite) "lite" else prefs(this).getString("worker", "phone")!!,
                                "-pass", if (lite) "x" else prefs(this).getString("poolPass", "x")!!,
                            ) else listOf("-daemon", rpc, "-delay", if (noDelay) "100" else "2000"),
                        ).start()
                        pipe(miner, true)
                    }
                    minerThreads = target
                    lastChange = now
                }
                Live.threads = minerThreads
                if (minerThreads == 0) Live.hashrate = "-"
                if (!unsafe("rootBoost")) {
                    RootBoost.stop(this)
                } else if (!RootBoost.start(this)) {
                    Live.addLog("[app] root access refused, background boost turned off")
                    prefs(this).edit().putBoolean("rootBoost", false).apply()
                }
                Thread.sleep(3000)
            }
        } catch (_: InterruptedException) {
            // diminta berhenti
        } catch (e: Exception) {
            Live.addLog("[app] $e")
            Live.status = "Error, lihat log"
        } finally {
            Thread.interrupted()
            Bin.stop(miner)
            Bin.stop(node)
            RootBoost.stop(this)
            if (wake.isHeld) wake.release()
            Live.threads = 0
            Live.hashrate = "-"
            Live.synced = false
            Live.peers = 0
            if (!Live.status.contains("log")) Live.status = "Berhenti"
            // start baru bisa sudah antre di belakang thread ini
            if (worker === Thread.currentThread()) {
                wanted = false
                Live.running = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    companion object {
        fun start(c: Context) = c.startForegroundService(Intent(c, MinerService::class.java).setAction("start"))
        fun stop(c: Context) = c.startService(Intent(c, MinerService::class.java).setAction("stop"))
    }
}
