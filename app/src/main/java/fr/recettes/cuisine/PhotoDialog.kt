package fr.recettes.cuisine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import java.io.File

private const val GEMINI_APP = "com.google.android.apps.bard"

fun geminiPrompt(r: Recipe): String =
    "Crée une photo réaliste et appétissante du plat terminé pour la recette « ${r.title} » (${r.category}). " +
        "Lumière naturelle, belle assiette sur une table en bois, cadrage carré, sans texte ni personne."

/** Copie la demande puis ouvre Gemini (application, sinon site) avec le compte de l'utilisateur. */
private fun askGemini(context: Context, r: Recipe) {
    context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("Demande pour Gemini", geminiPrompt(r)))
    Toast.makeText(context, "Demande copiée : collez-la dans Gemini.", Toast.LENGTH_LONG).show()
    val intent = context.packageManager.getLaunchIntentForPackage(GEMINI_APP)
        ?: Intent(Intent.ACTION_VIEW, "https://gemini.google.com/app".toUri())
    runCatching { context.startActivity(intent) }
}

/** Renvoie l'action qui ouvre l'appareil photo, puis transmet la photo prise. */
@Composable
fun rememberCamera(model: AppModel, onPhoto: (Uri) -> Unit): () -> Unit {
    val context = LocalContext.current
    // Conservé si Android ferme l'application pendant la prise de vue.
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        shot?.let { if (ok) onPhoto(it.toUri()) }
    }
    return {
        val file = File(context.cacheDir, "camera/${System.currentTimeMillis()}.jpg")
        file.parentFile!!.deleteRecursively()
        file.parentFile!!.mkdirs()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        shot = uri.toString()
        runCatching { camera.launch(uri) }.onFailure { model.notice = "Aucun appareil photo disponible." }
    }
}

@Composable
fun PhotoDialog(model: AppModel, recipe: Recipe, close: () -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.setPhoto(recipe, uri)
    }
    val camera = rememberCamera(model) { model.setPhoto(recipe, it) }
    val photo = model.photos[recipe.id]
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Photo du plat") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                if (photo != null) {
                    AsyncImage(
                        photo, recipe.title, Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.FillWidth,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(camera, Modifier.weight(1f)) { Text("Appareil photo") }
                    Button(
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        Modifier.weight(1f),
                    ) { Text("Galerie") }
                }
                if (photo != null) {
                    TextButton({ model.removePhoto(recipe) }, Modifier.fillMaxWidth()) { Text("Retirer la photo") }
                }
                HorizontalDivider()
                Text("Ou créez-la avec Gemini", style = MaterialTheme.typography.titleSmall)
                Text("1. Ouvrez Gemini et collez la demande, déjà copiée.\n2. Enregistrez l'image obtenue sur le téléphone.\n3. Revenez ici et touchez « Galerie ».")
                OutlinedButton({ askGemini(context, recipe) }, Modifier.fillMaxWidth()) { Text("Demander à Gemini") }
            }
        },
        confirmButton = { TextButton(close) { Text("Fermer") } },
    )
}
