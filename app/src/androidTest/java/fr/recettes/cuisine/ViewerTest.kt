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
