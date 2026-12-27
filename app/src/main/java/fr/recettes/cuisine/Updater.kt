package fr.recettes.cuisine

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException

data class Update(val build: Int, val version: String, val apkUrl: String)

/** Mise à jour depuis les « Releases » du dépôt GitHub. */
object Updater {
    /** Renvoie la nouvelle version, ou null si l'application est à jour. */
    fun check(current: Int = BuildConfig.VERSION_CODE): Update? {
        val c = Drive.open("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest")
        val json = try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
        return parse(json)?.takeIf { it.build > current }
    }

    fun parse(json: String): Update? {
        val release = JSONObject(json)
        val version = release.getString("tag_name").removePrefix("v")
        val build = version.substringAfterLast('.').toIntOrNull() ?: return null
        val assets = release.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.getString("name").endsWith(".apk")) return Update(build, version, a.getString("browser_download_url"))
        }
        return null
    }

    fun download(context: Context, update: Update, progress: (Float) -> Unit): File {
        val dir = File(context.cacheDir, "updates")
        dir.deleteRecursively()
        val apk = File(dir, "recettes-${update.build}.apk")
        Drive.download(update.apkUrl, apk, progress)
        val info = context.packageManager.getPackageArchiveInfo(apk.path, 0)
        if (info?.packageName != context.packageName) throw IOException("Le fichier de mise à jour est invalide.")
        return apk
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
