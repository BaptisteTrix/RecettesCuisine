package fr.recettes.cuisine

import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Base64

/** Envoi direct dans un dossier du Drive, par le programme « drive/envoi.gs » installé sur un compte Google. */
object Uploader {
    private val LINK = Regex("https://script\\.google\\.com/macros/s/[\\w-]+/exec")
    private const val MAX_SIZE = 35_000_000L

    fun findLink(text: String): String? = LINK.find(text)?.value

    /** Vérifie que le lien mène bien au programme, et que celui-ci accède aux dossiers. */
    fun test(link: String) {
        if (call(link, null).optString("application") != "recettes") throw IOException("Ce lien n'est pas celui de l'envoi des recettes.")
    }

    /** Renvoie l'identifiant du fichier créé dans le Drive. Répéter le même envoi ne crée pas de doublon. */
    fun send(link: String, folder: String, id: String, file: File): String {
        if (file.length() > MAX_SIZE) throw IOException("Ce PDF est trop lourd pour l'envoi direct. Retirez une photo ou passez par Google Drive.")
        val bytes = file.readBytes()
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).take(8).joinToString("") { "%02x".format(it) }
        val answer = call(
            link,
            JSONObject().put("dossier", folder).put("nom", file.name).put("cle", "$id-$hash")
                .put("contenu", Base64.getEncoder().encodeToString(bytes)),
        )
        return answer.optString("id").ifEmpty { throw IOException("Google Drive n'a pas confirmé l'envoi.") }
    }

    private fun call(link: String, body: JSONObject?): JSONObject {
        val c = URL(link).openConnection() as HttpURLConnection
        val text = try {
            // Google exécute le programme, puis redirige vers sa réponse, à lire avec une simple lecture.
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 120_000
            if (body != null) {
                val data = body.toString().toByteArray()
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.setFixedLengthStreamingMode(data.size)
                c.outputStream.use { it.write(data) }
            }
            when (val code = c.responseCode) {
                200 -> c.inputStream.bufferedReader().readText()
                in 300..399 -> {
                    val answer = Drive.open(URL(URL(link), c.getHeaderField("Location")).toString())
                    try { answer.inputStream.bufferedReader().readText() } finally { answer.disconnect() }
                }
                else -> throw Refused("Le service d'envoi a répondu $code. Vérifiez le lien dans les réglages.")
            }
        } catch (e: Refused) {
            throw e
        } catch (e: IOException) {
            throw IOException("L'envoi n'a pas pu être confirmé. Vérifiez la connexion et réessayez.", e)
        } finally {
            c.disconnect()
        }
        val json = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw IOException("Le service d'envoi ne répond pas correctement. Vérifiez qu'il est déployé avec un accès pour tout le monde.", e)
        }
        json.optString("erreur").takeIf { it.isNotEmpty() }?.let { throw IOException(it) }
        return json
    }

    private class Refused(message: String) : IOException(message)
}
