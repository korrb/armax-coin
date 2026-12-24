package id.kor.armax

import android.content.Context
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
    var log by mutableStateOf(listOf<String>())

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

/** Seed phrase dan kata sandi keystore dienkripsi dengan Android Keystore. */
object Vault {
    private const val ALIAS = "armax_vault"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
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
    fun address(c: Context): String? =
        if (Bin.walletFile(c).exists()) prefs(c).getString("address", null) else null

    fun phrase(c: Context): String? = prefs(c).getString("phrase", null)?.let { Vault.open(it) }

    /** phrase == null membuat dompet baru, selain itu memulihkan. Mengembalikan pesan error atau null. */
    fun create(c: Context, phrase: String?): String? = runCatching {
        check(!Bin.walletFile(c).exists() || prefs(c).getString("address", null) == null) { "Dompet sudah ada" }
        // file tanpa alamat tersimpan = sisa pembuatan yang gagal
        Bin.walletFile(c).delete()
        val pass = Base64.encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) }, Base64.NO_WRAP)
        val mode = if (phrase == null) "-create" else "-restore-interactive"
        val pb = Bin.builder(c, "armwallet", listOf("-network", "testnet", mode, "-file", Bin.walletFile(c).absolutePath))
        pb.environment()["ARMX_WALLET_PASSPHRASE"] = pass
        val p = pb.start()
        p.outputStream.use { if (phrase != null) it.write((phrase.trim() + "\n").toByteArray()) }
        val out = p.inputStream.bufferedReader().readText()
        check(p.waitFor(60, TimeUnit.SECONDS) && p.exitValue() == 0) {
            out.lineSequence().lastOrNull { it.startsWith("[-]") } ?: "armwallet gagal"
        }
        val address = Regex("(?:Wallet|Restored) Address\\s*:\\s*(\\S+)").find(out)?.groupValues?.get(1)
            ?: error("Alamat tidak terbaca")
        val words = phrase?.trim()?.replace(Regex("\\s+"), " ")
            ?: Regex("\"([a-z]+(?: [a-z]+){11,23})\"").find(out)?.groupValues?.get(1)
            ?: error("Seed phrase tidak terbaca")
        prefs(c).edit()
            .putString("address", address)
            .putString("phrase", Vault.seal(words))
            .putString("pass", Vault.seal(pass))
            .putInt("blocks", 0)
            .apply()
        null
    }.getOrElse { it.message ?: it.toString() }

    fun remove(c: Context) {
        Bin.walletFile(c).delete()
        prefs(c).edit().remove("address").remove("phrase").remove("pass").remove("blocks").apply()
        Live.balance = null
        Live.immature = null
        Live.blocks = 0
    }
}
