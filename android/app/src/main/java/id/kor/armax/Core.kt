package id.kor.armax

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Status yang dibaca UI dan ditulis service. */
object Live {
    var stats by mutableStateOf<org.json.JSONObject?>(null)
    @Volatile var rpc = ""
    var acct by mutableStateOf<org.json.JSONObject?>(null)
    var txs by mutableStateOf<org.json.JSONArray?>(null)
    var running by mutableStateOf(false)
    var status by mutableStateOf("Berhenti")
    var hashrate by mutableStateOf("-")
    var threads by mutableStateOf(0)
    var height by mutableStateOf(0L)
    var bestHeight by mutableStateOf(0L)
    var peers by mutableStateOf(0)
    var synced by mutableStateOf(false)
    var balance by mutableStateOf<String?>(null)
    var immature by mutableStateOf<String?>(null)
    var temp by mutableStateOf<Float?>(null)
    var blocks by mutableStateOf(0)
    var shares by mutableStateOf(0)
    var pool by mutableStateOf<org.json.JSONObject?>(null)
    var poolAt by mutableStateOf(0L)
    var poolError by mutableStateOf(false)
    var log by mutableStateOf(listOf<String>())
    var history by mutableStateOf(listOf<Float>())
    var startedAt by mutableStateOf(0L)

    @Synchronized
    fun addLog(line: String) {
        log = (log + line.take(240)).takeLast(80)
    }
}

/** Menjalankan program resmi Armaxcoin yang dikemas di dalam APK. */
object Bin {
    fun dataDir(c: Context) = File(c.filesDir, "node").apply { mkdirs() }
    fun walletFile(c: Context) = File(c.filesDir, "wallet.json")

    fun builder(c: Context, name: String, args: List<String>): ProcessBuilder {
        val exe = File(c.applicationInfo.nativeLibraryDir, "lib$name.so").absolutePath
        val pb = ProcessBuilder(listOf(exe) + args).directory(c.filesDir).redirectErrorStream(true)
        pb.environment()["HOME"] = c.filesDir.absolutePath
        pb.environment()["TMPDIR"] = c.cacheDir.absolutePath
        return pb
    }

    fun stop(p: Process?) {
        if (p == null) return
        p.destroy()
        if (!p.waitFor(8, TimeUnit.SECONDS)) p.destroyForcibly().waitFor(3, TimeUnit.SECONDS)
    }
}

/** Seed phrase dienkripsi dengan kunci Android Keystore yang hanya terbuka setelah PIN/sidik jari. */
object Vault {
    private const val ALIAS = "armax_seed"
    private const val AUTH_SECONDS = 60

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun destroy() = store().deleteEntry(ALIAS)

    private fun key(): SecretKey {
        (store().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
        if (Build.VERSION.SDK_INT >= 30) {
            spec.setUserAuthenticationParameters(
                AUTH_SECONDS,
                KeyProperties.AUTH_DEVICE_CREDENTIAL or KeyProperties.AUTH_BIOMETRIC_STRONG,
            )
        } else {
            @Suppress("DEPRECATION")
            spec.setUserAuthenticationValidityDurationSeconds(AUTH_SECONDS)
        }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(spec.build())
        return g.generateKey()
    }

    fun seal(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = c.iv + c.doFinal(s.toByteArray())
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun open(s: String): String {
        val b = Base64.decode(s, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12))
        return String(c.doFinal(b, 12, b.size - 12))
    }
}

fun prefs(c: Context) = c.getSharedPreferences("armax", Context.MODE_PRIVATE)

object Wallet {
    fun address(c: Context): String? = prefs(c).getString("address", null)

    /** Hanya berhasil tepat setelah pengguna memasukkan PIN/sidik jari. */
    fun phrase(c: Context): String? = runCatching {
        prefs(c).getString("phrase", null)?.let { Vault.open(it) }
    }.getOrNull()

    /** phrase == null membuat dompet baru, selain itu memulihkan. Mengembalikan pesan error atau null. */
    fun create(c: Context, phrase: String?): String? {
        val file = Bin.walletFile(c)
        return runCatching<String?> {
            check(address(c) == null) { t("Dompet sudah ada", "Wallet already exists") }
            file.delete()
            Vault.destroy()
            // kata sandi sekali pakai: file keystore langsung dihapus setelah alamat dibaca
            val pass = Base64.encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) }, Base64.NO_WRAP)
            val mode = if (phrase == null) "-create" else "-restore-interactive"
            val pb = Bin.builder(c, "armwallet", listOf("-network", "testnet", mode, "-file", file.absolutePath))
            pb.environment()["ARMX_WALLET_PASSPHRASE"] = pass
            val p = pb.start()
            val words = phrase?.trim()?.lowercase()?.replace(Regex("\\s+"), " ")
            p.outputStream.use { if (words != null) it.write((words + "\n").toByteArray()) }
            val out = p.inputStream.bufferedReader().readText()
            check(p.waitFor(60, TimeUnit.SECONDS) && p.exitValue() == 0) {
                if (phrase != null) t("Seed phrase tidak valid", "Invalid seed phrase") else t("Gagal membuat dompet", "Could not create wallet")
            }
            val address = Regex("(?:Wallet|Restored) Address\\s*:\\s*(\\S+)").find(out)?.groupValues?.get(1)
                ?: error(t("Alamat tidak terbaca", "Unreadable address"))
            val seed = words
                ?: Regex("\"([a-z]+(?: [a-z]+){11,23})\"").find(out)?.groupValues?.get(1)
                ?: error(t("Seed phrase tidak terbaca", "Unreadable seed phrase"))
            prefs(c).edit()
                .putString("address", address)
                .putString("phrase", Vault.seal(seed))
                .putInt("blocks", 0)
                .apply()
            null
        }.getOrElse { it.message ?: t("Gagal", "Failed") }.also { file.delete() }
    }

    fun remove(c: Context) {
        Bin.walletFile(c).delete()
        c.getSharedPreferences("roll", Context.MODE_PRIVATE).edit().clear().apply()
        prefs(c).edit().remove("address").remove("phrase").remove("blocks").remove("lastBalance").apply()
        Vault.destroy()
        Live.balance = null
        Live.immature = null
        Live.blocks = 0
    }
}
