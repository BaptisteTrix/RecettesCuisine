package fr.recettes.cuisine

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.decode.BitmapFactoryDecoder
import coil3.request.allowHardware
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Parcours de l'interface, sans réseau.
 * RECETTES_DEMO=<dossier contenant library.json et thumbs/> remplace les données d'exemple.
 */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi", application = Application::class)
class ScreenTest {
    @get:Rule val rule = createComposeRule()
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val demo = System.getenv("RECETTES_DEMO")?.let(::File)
    private lateinit var model: AppModel

    @Before fun prepare() {
        val library = File(app.filesDir, "library.json")
        if (demo != null) File(demo, "library.json").copyTo(library, true) else {
            val a = JSONArray()
            listOf("Tarte aux pommes" to "Desserts", "Bœuf bourguignon" to "Plats", "Crêpes" to "Desserts").forEachIndexed { i, (n, c) ->
                a.put(JSONObject().put("id", "id$i").put("name", "$n.pdf").put("category", c).put("path", c).put("mime", "application/pdf").put("modified", i))
            }
            library.writeText(a.toString())
        }
        app.getSharedPreferences("recettes", 0).edit().putString("folders", "dossier").commit()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(app).coroutineContext(Dispatchers.Unconfined)
            .allowHardware(false).components { add(BitmapFactoryDecoder.Factory()) }.build()) // ImageDecoder n'existe pas hors Android
        model = AppModel(app)
    }

    private fun show(settings: Boolean = false) = rule.setContent {
        AppTheme(model.style) {
            CompositionLocalProvider(LocalThumbnail provides { r -> demo?.let { File(it, "thumbs/${r.id}") } ?: "" }) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (settings) SettingsScreen(model) else HomeScreen(model, rememberLazyGridState())
                }
            }
        }
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    private fun shot(name: String) {
        // Laisse les vignettes réelles se décoder.
        repeat(if (demo != null) 15 else 1) { rule.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); if (demo != null) Thread.sleep(100) }
        rule.onRoot().captureRoboImage("build/shots/$name.png", RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun tous_les_styles() {
        show()
        model.recipes.take(3).forEach { model.toggleFavorite(it) }
        AppStyle.entries.forEach { s ->
            model.changeStyle(s)
            shot("style-${s.name.lowercase()}")
        }
    }

    @Test fun reglages() {
        show(settings = true)
        rule.onNodeWithText("Rechercher une mise à jour").assertIsDisplayed()
        shot("reglages")
        rule.onNodeWithText("Ardoise craie").performScrollTo().performClick()
        assertEquals(AppStyle.CRAIE, AppModel(app).style)
    }

    @Test fun photo_avec_gemini() {
        val r = model.recipes.first()
        rule.setContent { AppTheme(model.style) { PhotoDialog(model, r) {} } }
        rule.onNodeWithText("Demander à Gemini").performClick()
        val clip = app.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!
        assertEquals(geminiPrompt(r), clip.getItemAt(0).text)
        assertEquals("gemini.google.com", org.robolectric.Shadows.shadowOf(app).nextStartedActivity.data?.host)
    }

    @Test fun zoom_sur_une_photo() {
        val file = File(app.filesDir, "files/z-1").apply { parentFile!!.mkdirs() }
        val bitmap = android.graphics.Bitmap.createBitmap(600, 800, android.graphics.Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 80, it) }
        rule.setContent { AppTheme(model.style) { ViewerScreen(model, Recipe("z", "Essai", "Plats", "Plats", "image/png", 1)) } }
        fun size() = rule.onNodeWithContentDescription("Essai").fetchSemanticsNode().size
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Essai").fetchSemanticsNodes().any { it.size.height > 0 } }
        val initial = size().width
        rule.onNodeWithContentDescription("Essai").performTouchInput { doubleClick() }
        rule.waitUntil(5_000) { size().width > initial * 2 }
        rule.onRoot().performTouchInput {
            val far = androidx.compose.ui.geometry.Offset(width * 0.4f, 0f)
            pinch(center - far, center - far / 8f, center + far, center + far / 8f)
        }
        rule.waitUntil(5_000) { size().width == initial }
    }

    @Test fun saisie_d_une_recette() {
        rule.setContent {
            AppTheme(model.style) {
                val d = model.draft
                if (d != null) EditScreen(model, d) else HomeScreen(model, rememberLazyGridState())
            }
        }
        rule.onNodeWithText("Ajouter").performClick()
        rule.onNodeWithText("Enregistrer").assertIsNotEnabled()
        rule.onNodeWithText("Nom de la recette").performTextInput("Soupe de Mamie")
        rule.onNodeWithText("Plats").performClick()
        rule.onNodeWithText("Ingrédients").performScrollTo().performTextInput("2 poireaux")
        shot("ajout")
        rule.onNodeWithText("Convertir en texte").performScrollTo().performClick()
        assertEquals(true, AppModel(app).draft?.asText)
        shot("ajout-texte")
        rule.onNodeWithText("Ajouter une photo du plat").performScrollTo().performClick()
        rule.onNodeWithText("Appareil photo").assertIsDisplayed()
        rule.onNodeWithText("Fermer").performClick()
        // Une saisie interrompue est retrouvée au redémarrage.
        assertEquals("2 poireaux", AppModel(app).draft?.ingredients)
        rule.onNodeWithText("Enregistrer").assertIsEnabled()
        rule.onNodeWithContentDescription("Fermer").performClick()
        rule.onNodeWithText("Abandonner").performClick()
        assertEquals(null, AppModel(app).draft)
        // L'enregistrement en PDF et l'envoi sont testés sur l'émulateur (ViewerTest).
    }

    @Test fun affichage_en_liste_ou_en_grille() {
        show()
        rule.onNodeWithContentDescription("Afficher en grille").performClick()
        shot("carnet-grille")
        assertEquals(ListLayout.GRID, AppModel(app).layout)
        model.changeStyle(AppStyle.KRAFT)
        rule.onNodeWithContentDescription("Afficher en liste").performClick()
        shot("kraft-liste")
        assertEquals(ListLayout.CARDS, AppModel(app).layout)
    }

    @Test fun recherche_favoris_et_ouverture() {
        org.junit.Assume.assumeTrue(demo == null)
        show()
        rule.onNodeWithText("Chercher une recette").performTextInput("boeuf")
        rule.onNodeWithText("1 recette").assertIsDisplayed()
        rule.onNodeWithContentDescription("Ajouter aux favoris").performClick()
        rule.onNodeWithContentDescription("Effacer la recherche").performClick()
        rule.onNodeWithText("3 recettes").assertIsDisplayed()
        rule.onNodeWithText("Favoris").performClick()
        rule.onNodeWithText("Tarte aux pommes").assertDoesNotExist()
        assertEquals(setOf("id1"), AppModel(app).favorites)
        rule.onNodeWithText("Bœuf bourguignon").performClick()
        assertEquals("id1", model.current?.id)
    }
}
