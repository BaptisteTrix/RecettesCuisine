package fr.recettes.cuisine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.StaticLayout
import android.text.TextPaint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Recette écrite dans l'application. Aussi utilisée comme brouillon du formulaire. */
data class LocalRecipe(
    val id: String,
    val title: String = "",
    val category: String = "",
    val ingredients: String = "",
    val steps: String = "",
    /** Noms de fichiers dans [LocalStore.images]. */
    val photos: List<String> = emptyList(),
    /** Vrai : le texte des photos est recopié et elles ne vont pas dans le PDF. Faux : elles y vont telles quelles. */
    val asText: Boolean = false,
    /** Photos dont le texte a déjà été recopié. */
    val read: List<String> = emptyList(),
    val day: Long = 0,
    /** L'envoi vers Drive a été lancé ; sa réussite se constate à l'actualisation. */
    val sent: Boolean = false,
    /** Identifiant du fichier créé par l'envoi direct. */
    val driveId: String = "",
) {
    val pdfPhotos get() = if (asText) emptyList() else photos
    val hasContent get() = ingredients.isNotBlank() || steps.isNotBlank() || pdfPhotos.isNotEmpty()
    val fileName get() = title.trim().replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), "-").take(100).trim('.', ' ').ifEmpty { "Recette" } + ".pdf"

    fun asRecipe() = Recipe(id, fileName, category, category, "application/pdf", day)

    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("category", category)
        .put("ingredients", ingredients).put("steps", steps).put("photos", JSONArray(photos))
        .put("asText", asText).put("read", JSONArray(read))
        .put("day", day).put("sent", sent).put("driveId", driveId)

    companion object {
        const val PREFIX = "local-"

        private fun JSONArray.strings() = List(length()) { getString(it) }

        fun fromJson(o: JSONObject) = LocalRecipe(
            o.getString("id"), o.getString("title"), o.getString("category"), o.getString("ingredients"),
            o.getString("steps"), o.getJSONArray("photos").strings(), o.optBoolean("asText"), o.optJSONArray("read")?.strings().orEmpty(),
            o.getLong("day"), o.getBoolean("sent"), o.optString("driveId"),
        )
    }
}

/**
 * Recettes envoyées qui viennent d'apparaître dans le Drive : identifiant local → identifiant Drive.
 * L'envoi direct donne l'identifiant ; sinon le nom sert de repère. Dans ce cas, seuls les fichiers nouveaux comptent, pour ne jamais effacer une recette à cause d'un homonyme plus ancien.
 */
fun arrivedInDrive(local: List<LocalRecipe>, before: List<Recipe>, after: List<Recipe>): Map<String, String> {
    val known = before.mapTo(HashSet()) { it.id }
    val fresh = after.filterTo(ArrayList()) { it.id !in known }
    return buildMap {
        for (l in local) {
            if (l.driveId.isNotEmpty()) {
                if (after.any { it.id == l.driveId }) put(l.id, l.driveId)
                continue
            }
            if (!l.sent) continue
            val match = fresh.find { normalize(it.title) == normalize(l.asRecipe().title) } ?: continue
            fresh.remove(match)
            put(l.id, match.id)
        }
    }
}

/** Décode une image (orientation comprise) et en enregistre une copie réduite. */
fun saveImage(context: Context, uri: Uri, target: File, max: Int) {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = max.toFloat() / maxOf(info.size.width, info.size.height)
        if (scale < 1f) {
            d.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
    }
    target.parentFile?.mkdirs()
    target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
}

class LocalStore(context: Context) {
    private val root = File(context.filesDir, "local")
    private val index = File(root, "recipes.json")
    val images = File(root, "images")

    fun load(): List<LocalRecipe> = runCatching {
        val a = JSONArray(index.readText())
        List(a.length()) { LocalRecipe.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun save(list: List<LocalRecipe>) {
        root.mkdirs()
        val tmp = File(root, "recipes.tmp")
        tmp.writeText(JSONArray(list.map { it.toJson() }).toString())
        if (!tmp.renameTo(index)) throw IOException("Impossible d'enregistrer la recette.")
    }

    /** Le nom du fichier est celui que verra Drive. */
    fun pdf(r: LocalRecipe) = File(File(root, r.id), r.fileName)

    fun writePdf(r: LocalRecipe, cover: File?): File {
        val file = pdf(r)
        file.parentFile!!.deleteRecursively()
        file.parentFile!!.mkdirs()
        writeRecipePdf(r, images, cover, file)
        return file
    }

    /** Supprime les fichiers qui n'appartiennent plus à aucune recette ni au brouillon. */
    fun clean(list: List<LocalRecipe>, draft: LocalRecipe?) {
        val photos = (list + listOfNotNull(draft)).flatMapTo(HashSet()) { it.photos }
        images.listFiles()?.filter { it.name !in photos }?.forEach { it.delete() }
        val ids = list.mapTo(HashSet()) { it.id }
        root.listFiles()?.filter { it.name.startsWith(LocalRecipe.PREFIX) && it.name !in ids }?.forEach { it.deleteRecursively() }
    }
}

private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val MARGIN = 48f

/** Photo du plat et texte paginé au format A4 (s'il y en a), puis une page par photo. */
fun writeRecipePdf(r: LocalRecipe, images: File, cover: File?, target: File) {
    val doc = PdfDocument()
    try {
        var number = 0
        fun start(height: Int = PAGE_HEIGHT) = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, height, ++number).create())

        fun writePages() {
            var page = start()
            var y = MARGIN
            fun text(content: String, size: Float, bold: Boolean, color: Int, after: Float) {
                val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
                    textSize = size
                    this.color = color
                    typeface = Typeface.create(Typeface.SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
                }
                val width = (PAGE_WIDTH - 2 * MARGIN).toInt()
                val layout = StaticLayout.Builder.obtain(content, 0, content.length, paint, width).setLineSpacing(0f, 1.25f).build()
                for (line in 0 until layout.lineCount) {
                    val top = layout.getLineTop(line)
                    val height = layout.getLineBottom(line) - top
                    if (y + height > PAGE_HEIGHT - MARGIN) {
                        doc.finishPage(page)
                        page = start()
                        y = MARGIN
                    }
                    val canvas: Canvas = page.canvas
                    canvas.save()
                    canvas.clipRect(0f, y, PAGE_WIDTH.toFloat(), y + height)
                    canvas.translate(MARGIN, y - top)
                    layout.draw(canvas)
                    canvas.restore()
                    y += height
                }
                y += after
            }
            val accent = Color.rgb(0xA6, 0x3D, 0x22)
            text(r.title.trim(), 26f, true, Color.BLACK, 4f)
            text(r.category, 12f, false, Color.DKGRAY, 20f)
            cover?.let { BitmapFactory.decodeFile(it.path) }?.let { bitmap ->
                val scale = minOf((PAGE_WIDTH - 2 * MARGIN) / bitmap.width, 280f / bitmap.height)
                val left = (PAGE_WIDTH - bitmap.width * scale) / 2
                page.canvas.drawBitmap(bitmap, null, RectF(left, y, left + bitmap.width * scale, y + bitmap.height * scale), Paint(Paint.FILTER_BITMAP_FLAG))
                y += bitmap.height * scale + 20f
            }
            if (r.ingredients.isNotBlank()) {
                text("Ingrédients", 16f, true, accent, 6f)
                text(r.ingredients.trim(), 13f, false, Color.BLACK, 20f)
            }
            if (r.steps.isNotBlank()) {
                text("Préparation", 16f, true, accent, 6f)
                text(r.steps.trim(), 13f, false, Color.BLACK, 0f)
            }
            doc.finishPage(page)
        }
        // Une photo gardée telle quelle se suffit : pas de page avec seulement le nom et le dossier.
        if (r.ingredients.isNotBlank() || r.steps.isNotBlank() || cover != null || r.pdfPhotos.isEmpty()) writePages()
        for (name in r.pdfPhotos) {
            val original = BitmapFactory.decodeFile(File(images, name).path) ?: continue
            // Le PDF stocke les pixels sans perte : une taille raisonnable suffit.
            val scale = minOf(1f, 1600f / maxOf(original.width, original.height))
            val bitmap = Bitmap.createScaledBitmap(original, (original.width * scale).toInt().coerceAtLeast(1), (original.height * scale).toInt().coerceAtLeast(1), true)
            val height = (PAGE_WIDTH.toFloat() * bitmap.height / bitmap.width).toInt().coerceAtLeast(1)
            val photo = start(height)
            photo.canvas.drawBitmap(bitmap, null, Rect(0, 0, PAGE_WIDTH, height), null)
            doc.finishPage(photo)
            bitmap.recycle()
        }
        target.outputStream().use(doc::writeTo)
    } finally {
        doc.close()
    }
}
