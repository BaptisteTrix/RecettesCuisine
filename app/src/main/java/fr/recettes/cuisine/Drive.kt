package fr.recettes.cuisine

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.LocalDate

/** Un fichier de recette du Drive, ou créé dans l'application ([local]). */
data class Recipe(
    val id: String,
    val name: String,
    /** Dossier de premier niveau (« Desserts », « Plats »…). */
    val category: String,
    /** Chemin complet des dossiers. */
    val path: String,
    val mime: String,
    /** Jour de modification (epoch day). */
    val modified: Long,
) {
    val title: String
        get() = name.replace(EXTENSION, "").replace('_', ' ').trim()

    val searchText: String by lazy { normalize("$title $path") }

    /** Pas encore vue dans le Drive. */
    val local get() = id.startsWith(LocalRecipe.PREFIX)

    val kindLabel: String
        get() = when {
            local -> "Pas encore sur le Drive"
            mime.startsWith("image/") -> "Photo"
            mime == "application/pdf" -> "PDF"
            "presentation" in mime || "powerpoint" in mime -> "Diapo"
            "sheet" in mime || "excel" in mime -> "Tableau"
            "document" in mime || "word" in mime -> "Texte"
            else -> "Fichier"
        }

    val viewUrl get() = "https://drive.google.com/file/d/$id/view"
    val previewUrl get() = "https://drive.google.com/file/d/$id/preview"
    val thumbnailUrl get() = "https://drive.google.com/thumbnail?id=$id&sz=w500"

    /** Adresse donnant une image ou un PDF, ou null si seul l'aperçu web de Drive convient. */
    val downloadUrl: String?
        get() = when {
            mime.startsWith("image/") || mime == "application/pdf" ->
                "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t"
            mime == "application/vnd.google-apps.document" || mime == "application/msword" ||
                "wordprocessingml" in mime ->
                "https://docs.google.com/document/d/$id/export?format=pdf"
            mime == "application/vnd.google-apps.presentation" || "powerpoint" in mime ||
                "presentationml" in mime ->
                "https://docs.google.com/presentation/d/$id/export/pdf"
            mime == "application/vnd.google-apps.spreadsheet" || "spreadsheetml" in mime ->
                "https://docs.google.com/spreadsheets/d/$id/export?format=pdf"
            else -> null
        }

    private companion object {
        val EXTENSION = Regex("\\.(jpe?g|png|webp|heic|pdf|docx?|odt|pptx?|odp|xlsx?|ods|txt)$", RegexOption.IGNORE_CASE)
    }
}

private val DIACRITICS = Regex("\\p{Mn}+")

/** Minuscules, sans accents ni ligatures, pour que « boeuf » trouve « Bœuf ». */
fun normalize(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(DIACRITICS, "")
        .lowercase().replace("œ", "oe").replace("æ", "ae").replace('’', '\'')

data class Entry(val id: String, val name: String, val folder: Boolean, val mime: String, val modified: Long)

object Drive {
    private val FOLDER_LINK = Regex("drive\\.google\\.com/\\S*?(?:folders/|[?&]id=)([\\w-]{15,})")
    private val LINK = Regex("href=\"([^\"]+)\"")
    private val FILE_ID = Regex("/(?:folders|d)/([\\w-]+)")
    private val TITLE = Regex("flip-entry-title\">(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
    private val MIME = Regex("/type/([\\w.+-]+/[\\w.+-]+)")
    private val DATE = Regex("last-modified\"><div>([^<]*)")
    private val ENTITY = Regex("&(#x?[0-9a-fA-F]+|amp|lt|gt|quot|apos);")
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** Identifiants de tous les dossiers Drive présents dans un texte collé. */
    fun folderIds(text: String): List<String> = FOLDER_LINK.findAll(text).map { it.groupValues[1] }.distinct().toList()

    /** Parcourt les dossiers et sous-dossiers. Un fichier présent dans deux liens n'apparaît qu'une fois. */
    fun load(
        roots: List<String>,
        /** Rempli avec l'identifiant du dossier de chaque catégorie. */
        categoryFolders: MutableMap<String, String> = HashMap(),
        fetch: (String) -> String = ::fetchFolder,
    ): List<Recipe> {
        val found = LinkedHashMap<String, Recipe>()
        val seen = HashSet<String>()
        fun walk(id: String, path: List<String>) {
            if (path.size > 8 || !seen.add(id)) return
            val html = fetch(id)
            // Une page de connexion ou d'erreur ne doit pas passer pour un dossier vide.
            if ("flip-" !in html) throw IOException("Dossier Drive inaccessible. Vérifiez qu'il est partagé par lien.")
            val here = path.ifEmpty { listOf(folderTitle(html)) }
            if (path.size <= 1) categoryFolders.getOrPut(here.first()) { id }
            for (e in parse(html)) {
                if (e.folder) walk(e.id, path + e.name)
                else found.getOrPut(e.id) {
                    Recipe(e.id, e.name, here.first(), here.joinToString(" / "), e.mime, e.modified)
                }
            }
        }
        roots.forEach { walk(it, emptyList()) }
        return found.values.toList()
    }

    private fun folderTitle(html: String): String =
        Regex("<title>(.*?)</title>").find(html)?.groupValues?.get(1)?.let(::unescape)?.ifBlank { null } ?: "Autres"

    fun parse(html: String, today: LocalDate = LocalDate.now()): List<Entry> =
        html.split("class=\"flip-entry\"").drop(1).mapNotNull { block ->
            val link = LINK.find(block)?.groupValues?.get(1)?.let(::unescape) ?: return@mapNotNull null
            val id = FILE_ID.find(link)?.groupValues?.get(1) ?: return@mapNotNull null
            val name = TITLE.find(block)?.groupValues?.get(1)?.let(::unescape) ?: return@mapNotNull null
            val folder = "/folders/" in link
            val mime = MIME.find(block)?.groupValues?.get(1) ?: when {
                "/document/" in link -> "application/vnd.google-apps.document"
                "/presentation/" in link -> "application/vnd.google-apps.presentation"
                "/spreadsheets/" in link -> "application/vnd.google-apps.spreadsheet"
                else -> ""
            }
            Entry(id, name, folder, mime, date(DATE.find(block)?.groupValues?.get(1).orEmpty(), today).toEpochDay())
        }

    /** Drive écrit « 11/14/21 », « Aug 29 » (année en cours) ou une heure (aujourd'hui). */
    fun date(text: String, today: LocalDate): LocalDate = runCatching {
        val slash = text.trim().split("/")
        if (slash.size == 3) return LocalDate.of(2000 + slash[2].toInt() % 100, slash[0].toInt(), slash[1].toInt())
        val words = text.trim().split(" ")
        val month = MONTHS.indexOf(words[0].take(3).lowercase()) + 1
        if (month == 0) return today
        val d = LocalDate.of(today.year, month, words[1].toInt())
        if (d.isAfter(today)) d.minusYears(1) else d
    }.getOrDefault(today)

    private fun unescape(s: String): String = ENTITY.replace(s) {
        when (val e = it.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> {
                val code = if (e[1] == 'x' || e[1] == 'X') e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull()
                if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else it.value
            }
        }
    }.trim()

    private fun fetchFolder(id: String): String =
        open("https://drive.google.com/embeddedfolderview?id=$id&hl=en").let { c ->
            try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
        }

    fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("Accept-Language", "en")
        val code = try { c.responseCode } catch (e: IOException) {
            c.disconnect()
            throw IOException("Pas de connexion internet.", e)
        }
        if (code != 200) {
            c.disconnect()
            throw IOException("Le serveur a répondu $code.")
        }
        return c
    }

    /** Télécharge via un fichier temporaire, pour ne jamais laisser de fichier incomplet. */
    fun download(url: String, target: File, progress: (Float) -> Unit = {}) {
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        val c = open(url)
        try {
            val total = c.contentLengthLong
            var done = 0L
            c.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
            if (total > 0 && done != total) throw IOException("Téléchargement interrompu.")
            if (!tmp.renameTo(target)) throw IOException("Impossible d'enregistrer le fichier.")
        } finally {
            c.disconnect()
            tmp.delete()
        }
    }
}
