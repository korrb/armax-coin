package id.kor.armax

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun Credits() {
    Panel(t("Kredit", "Credits")) {
        Person("armaxcoincore", t("Pembuat repo asli", "Original repository"))
        Person("korrb", t("Pembuat aplikasi SlopArmax", "SlopArmax app maker"))
    }
}

private fun download(url: String): ByteArray {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 8000
    c.readTimeout = 8000
    try {
        return c.inputStream.use { it.readBytes() }
    } finally {
        c.disconnect()
    }
}

// Nama dan foto diambil dari profil GitHub; salinan terakhir dipakai saat offline.
private fun refresh(ctx: Context, login: String, photo: File) {
    val user = JSONObject(String(download("https://api.github.com/users/$login")))
    val name = if (user.isNull("name")) login else user.getString("name").ifBlank { login }
    prefs(ctx).edit().putString("credit_$login", name).apply()
    photo.writeBytes(download(user.getString("avatar_url")))
}

@Composable
private fun Person(login: String, role: String) {
    val ctx = LocalContext.current
    val photo = remember { File(ctx.filesDir, "credit_$login.img") }
    fun cachedName() = prefs(ctx).getString("credit_$login", null) ?: login
    fun cachedPhoto() = if (photo.exists()) BitmapFactory.decodeFile(photo.path)?.asImageBitmap() else null
    var name by remember { mutableStateOf(cachedName()) }
    var image by remember { mutableStateOf(cachedPhoto()) }
    LaunchedEffect(login) {
        withContext(Dispatchers.IO) { runCatching { refresh(ctx, login, photo) } }
        name = cachedName()
        image = cachedPhoto()
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val size = Modifier.size(44.dp).clip(CircleShape)
        image?.let { Image(it, null, size) } ?: Box(size)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(name, fontWeight = FontWeight.SemiBold)
            Text(role, style = MaterialTheme.typography.bodySmall)
        }
    }
}
