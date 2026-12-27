package fr.recettes.cuisine

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import java.io.File

/** Formulaire d'ajout ou de modification d'une recette. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditScreen(model: AppModel, draft: LocalRecipe) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val leave = { if (model.draftChanged) confirm = true else model.discardDraft() }
    BackHandler { leave() }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { model.addDraftPhotos(it) }
    // Conservé si Android ferme l'application pendant la prise de vue.
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        shot?.let { if (ok) model.addDraftPhotos(listOf(it.toUri())) }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Abandonner cette saisie ?") },
        text = { Text("Ce que vous avez écrit ne sera pas enregistré.") },
        confirmButton = { TextButton({ confirm = false; model.discardDraft() }) { Text("Abandonner") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Continuer") } },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                { Text(if (model.editing) "Modifier la recette" else "Nouvelle recette") },
                navigationIcon = { IconButton({ leave() }) { Icon(Icons.Default.Close, "Fermer") } },
                actions = {
                    TextButton({ model.saveDraft() }, enabled = draft.complete && !model.saving) { Text("Enregistrer") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            OutlinedTextField(
                draft.title, { model.updateDraft(draft.copy(title = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Nom de la recette") }, singleLine = true, keyboardOptions = sentences,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                model.editCategories.forEach { c ->
                    FilterChip(c == draft.category, { model.updateDraft(draft.copy(category = c)) }, { Text(c) })
                }
            }
            Text("Écrivez la recette, ajoutez des photos de la fiche, ou les deux.", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                draft.ingredients, { model.updateDraft(draft.copy(ingredients = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Ingrédients") }, minLines = 4, keyboardOptions = sentences,
            )
            OutlinedTextField(
                draft.steps, { model.updateDraft(draft.copy(steps = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Préparation") }, minLines = 6, keyboardOptions = sentences,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton({
                    val file = File(context.cacheDir, "camera/photo.jpg").apply { parentFile!!.mkdirs() }
                    val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                    shot = uri.toString()
                    runCatching { camera.launch(uri) }.onFailure { model.notice = "Aucun appareil photo disponible." }
                }, Modifier.weight(1f)) { Text("Photographier") }
                OutlinedButton(
                    { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    Modifier.weight(1f),
                ) { Text("Galerie") }
            }
            if (draft.photos.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                    draft.photos.forEachIndexed { i, name ->
                        Box {
                            AsyncImage(
                                model.localImage(name), "Photo ${i + 1}",
                                Modifier.size(120.dp, 160.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop,
                            )
                            FilledTonalIconButton(
                                { model.updateDraft(draft.copy(photos = draft.photos - name)) }, Modifier.align(Alignment.TopEnd),
                            ) { Icon(Icons.Default.Clear, "Retirer la photo ${i + 1}") }
                        }
                    }
                }
            }
            Button({ model.saveDraft() }, Modifier.fillMaxWidth(), enabled = draft.complete && !model.saving) {
                Text(if (model.saving) "Enregistrement…" else "Enregistrer la recette")
            }
        }
    }
}
