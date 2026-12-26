package id.kor.armax

import android.content.Context
import java.io.File

/** "Full power in background": keeps the app, node and miner from being frozen or throttled (needs root). */
object RootBoost {
    private var shell: java.lang.Process? = null

    private fun flag(c: Context) = File(c.filesDir, "rootboost")

    /** Blocks while the root manager asks the user, so call it off the main thread. */
    fun available(): Boolean = runCatching {
        val p = ProcessBuilder("su", "-c", "id -u").redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        p.waitFor() == 0 && out == "0"
    }.getOrDefault(false)

    /** Starts the root shell if it is not running. Returns false if root was refused. */
    @Synchronized
    fun start(c: Context): Boolean = runCatching {
        flag(c).createNewFile()
        val old = shell
        if (old != null) {
            if (old.isAlive) return@runCatching true
            shell = null
            if (old.exitValue() != 0) return@runCatching false
        }
        val head = "APP=${android.os.Process.myPid()}\nFLAG='${flag(c).absolutePath}'\n"
        val script = c.assets.open("rootboost.sh").bufferedReader().use { it.readText() }
        shell = ProcessBuilder("su", "-c", head + script).start()
        true
    }.getOrDefault(false)

    /** The shell notices the missing file within a few seconds and undoes the move. */
    @Synchronized
    fun stop(c: Context) {
        flag(c).delete()
    }
}
