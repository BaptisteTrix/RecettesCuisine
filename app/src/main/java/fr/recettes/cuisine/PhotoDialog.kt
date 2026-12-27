package fr.recettes.cuisine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage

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

@Composable
fun PhotoDialog(model: AppModel, recipe: Recipe, close: () -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.setPhoto(recipe, uri)
    }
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
                Text("1. Ouvrez Gemini et collez la demande, déjà copiée.\n2. Enregistrez l'image obtenue sur le téléphone.\n3. Revenez ici pour la choisir.")
                Button({ askGemini(context, recipe) }, Modifier.fillMaxWidth()) { Text("Demander à Gemini") }
                OutlinedButton(
                    { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    Modifier.fillMaxWidth(),
                ) { Text(if (photo == null) "Choisir la photo" else "Changer la photo") }
                if (photo != null) {
                    TextButton({ model.removePhoto(recipe) }, Modifier.fillMaxWidth()) { Text("Retirer la photo") }
                }
            }
        },
        confirmButton = { TextButton(close) { Text("Fermer") } },
    )
}
