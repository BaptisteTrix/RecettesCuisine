package fr.recettes.cuisine

import android.app.Application
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Ouvre de vrais fichiers déjà présents sur l'appareil, donc sans réseau. */
@RunWith(AndroidJUnit4::class)
class ViewerTest {
    @get:Rule val rule = createComposeRule()
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun show(id: String, mime: String, write: (File) -> Unit) {
        val file = File(app.filesDir, "files/$id-1")
        file.parentFile!!.mkdirs()
        write(file)
        val model = AppModel(app)
        rule.setContent { AppTheme(AppStyle.CARNET) { ViewerScreen(model, Recipe(id, "Essai", "Plats", "Plats", mime, 1)) } }
    }

    private fun widthOf(description: String) =
        rule.onNodeWithContentDescription(description).fetchSemanticsNode().size.width

    @OptIn(ExperimentalTestApi::class)
    private fun zoomCheck(description: String) {
        rule.waitUntilAtLeastOneExists(hasContentDescription(description), 10_000)
        rule.onNodeWithContentDescription(description).assertIsDisplayed()
        val initial = widthOf(description)
        rule.onNodeWithContentDescription(description).performTouchInput { doubleClick() }
        rule.waitUntil(5_000) { widthOf(description) > initial * 2 }
        rule.onRoot().performTouchInput {
            val far = Offset(width * 0.4f, 0f)
            pinch(center - far, center - far / 8f, center + far, center + far / 8f)
        }
        rule.waitUntil(5_000) { widthOf(description) == initial }
        // Écarter deux doigts agrandit, et le point visé reste sous les doigts.
        val before = rule.onNodeWithContentDescription(description).fetchSemanticsNode().positionInRoot
        var middle = Offset.Zero
        rule.onRoot().performTouchInput {
            middle = center
            val near = Offset(width * 0.1f, 0f)
            pinch(center - near, center - near * 3f, center + near, center + near * 3f)
        }
        rule.waitUntil(5_000) { widthOf(description) > initial * 2 }
        rule.waitForIdle()
        val node = rule.onNodeWithContentDescription(description).fetchSemanticsNode()
        val factor = node.size.width.toFloat() / initial
        val moved = node.positionInRoot + (middle - before) * factor
        assertTrue("point visé déplacé : $middle -> $moved", (moved - middle).getDistance() < 24f)
    }

    @Test fun ouvre_et_agrandit_un_pdf() {
        show("pdf", "application/pdf") { f ->
            val doc = PdfDocument()
            repeat(3) { i -> doc.finishPage(doc.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())) }
            f.outputStream().use(doc::writeTo)
            doc.close()
        }
        zoomCheck("Page 1")
    }

    @Test fun ouvre_et_agrandit_une_photo() {
        show("photo", "image/jpeg") { f ->
            val b = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        }
        zoomCheck("Essai")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun une_recette_ajoutee_devient_un_pdf_lisible() {
        val source = File(app.cacheDir, "fiche.png")
        source.outputStream().use { Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val model = AppModel(app)
        rule.runOnUiThread {
            model.newRecipe()
            model.updateDraft(model.draft!!.copy(title = "Soupe / test", steps = "Mélanger puis cuire.\n".repeat(90)))
            model.addDraftPhotos(listOf(android.net.Uri.fromFile(source)))
        }
        rule.waitUntil(10_000) { model.draft!!.photos.size == 1 }
        rule.runOnUiThread { model.setPhoto(model.draft!!.asRecipe(), android.net.Uri.fromFile(source)) }
        rule.waitUntil(10_000) { model.photos.isNotEmpty() }
        rule.runOnUiThread { model.saveDraft() }
        rule.waitUntil(10_000) { model.current != null }
        val recipe = model.current!!
        val pages = PdfPages(model.fileToSend(recipe)!!)
        assertTrue("texte sur plusieurs pages, puis la photo", pages.ratios.size >= 3)
        assertEquals(0.75f, pages.ratios.last(), 0.01f)
        val image = kotlinx.coroutines.runBlocking { pages.render(0, 595)!! }
        val dark = (0 until 595 * 842).count { android.graphics.Color.red(image.getPixel(it % 595, it / 595)) < 100 }
        assertTrue("la page contient du texte", dark > 500)
        rule.setContent { AppTheme(AppStyle.CARNET) { ViewerScreen(model, recipe) } }
        rule.waitUntilAtLeastOneExists(hasContentDescription("Page 1"), 10_000)
        val again = AppModel(app)
        assertTrue(again.recipes.any { it.id == recipe.id && it.name == "Soupe - test.pdf" })
        // Le bouton ouvre Drive, ou le partage Android quand Drive est absent, puis retient l'envoi.
        rule.onNodeWithText("Envoyer sur le Drive").performClick()
        assertTrue(model.wasSent(recipe))
        rule.runOnUiThread { model.delete(recipe) }
        assertTrue(AppModel(app).recipes.none { it.local })
        assertTrue(recipe.id !in AppModel(app).photos)
    }

    @Test fun une_fiche_photographiee_devient_du_texte() {
        val source = File(app.cacheDir, "fiche-texte.png")
        val bitmap = Bitmap.createBitmap(1500, 2000, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bitmap).apply {
            drawColor(android.graphics.Color.WHITE)
            val paint = android.graphics.Paint().apply { textSize = 60f; isAntiAlias = true }
            listOf("Tarte aux pommes", "", "Ingrédients", "4 pommes", "200 g de farine", "", "Préparation", "Éplucher les pommes.", "Cuire au four.")
                .forEachIndexed { i, line -> drawText(line, 120f, 200f + i * 130f, paint) }
        }
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val model = AppModel(app)
        rule.runOnUiThread {
            model.newRecipe()
            model.setPhotosAsText(true)
            model.addDraftPhotos(listOf(android.net.Uri.fromFile(source)))
        }
        rule.waitUntil(30_000) { model.draft!!.read.size == 1 && !model.reading }
        val d = model.draft!!
        assertEquals("Tarte aux pommes", d.title)
        assertTrue(d.ingredients, "pommes" in d.ingredients && "200 g de farine" in d.ingredients)
        assertTrue(d.steps, "plucher les pommes" in d.steps && "Cuire au four" in d.steps)
        rule.runOnUiThread { model.saveDraft() }
        rule.waitUntil(10_000) { model.current != null }
        val recipe = model.current!!
        assertEquals("le PDF ne contient que le texte", 1, PdfPages(model.fileToSend(recipe)!!).ratios.size)

        // Photo gardée telle quelle : aucune page avec seulement le nom et le dossier.
        rule.runOnUiThread {
            model.edit(recipe)
            model.updateDraft(model.draft!!.copy(asText = false, ingredients = "", steps = ""))
            model.close()
            model.saveDraft()
        }
        rule.waitUntil(10_000) { model.current != null }
        val pages = PdfPages(model.fileToSend(recipe)!!).ratios
        assertEquals(1, pages.size)
        assertEquals(0.75f, pages.single(), 0.01f)
        rule.runOnUiThread { model.delete(recipe) }
    }

    @Test fun la_photo_choisie_est_enregistree() {
        val source = File(app.cacheDir, "source.png")
        source.outputStream().use { Bitmap.createBitmap(3000, 2000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val model = AppModel(app)
        val r = Recipe("p", "Essai", "Plats", "Plats", "image/jpeg", 1)
        rule.runOnUiThread { model.setPhoto(r, android.net.Uri.fromFile(source)) }
        rule.waitUntil(10_000) { model.photos["p"] != null }
        assertEquals(1400, android.graphics.BitmapFactory.decodeFile(model.photos["p"]!!.path).width)
        assertTrue(AppModel(app).photos.containsKey("p"))
    }
}
