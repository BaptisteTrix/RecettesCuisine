package fr.recettes.cuisine

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Update(val build: Int, val version: String, val apkUrl: String)

/** Mise à jour depuis les « Releases » du dépôt GitHub. */
object Updater {
    /**
     * Renvoie la nouvelle version, ou null si l'application est à jour.
     * L'adresse « latest » redirige vers la dernière version. L'API de GitHub n'est pas utilisée : elle est limitée
     * à 60 demandes par heure et par adresse IP, or les abonnés mobiles d'un opérateur partagent la même.
     */
    fun check(current: Int = BuildConfig.VERSION_CODE): Update? {
        val c = URL("https://github.com/${BuildConfig.GITHUB_REPO}/releases/latest").openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.requestMethod = "HEAD"
        val page = try {
            c.responseCode
            c.getHeaderField("Location")
        } catch (e: IOException) {
            throw IOException("Pas de connexion internet.", e)
        } finally {
            c.disconnect()
        }
        val latest = page?.let(::parse) ?: throw IOException("Vérification impossible pour le moment. Réessayez plus tard.")
        return latest.takeIf { it.build > current }
    }

    /** Déduit la version et le lien de l'APK de l'adresse de la page de version. */
    fun parse(page: String): Update? {
        val (repo, version) = Regex("^(https://github\\.com/[^/]+/[^/]+)/releases/tag/v([\\d.]+)$").find(page)?.destructured ?: return null
        val build = version.substringAfterLast('.').toIntOrNull() ?: return null
        return Update(build, version, "$repo/releases/download/v$version/NosRecettes.apk")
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
