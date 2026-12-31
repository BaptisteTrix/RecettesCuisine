package fr.recettes.cuisine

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Formulaire d'ajout ou de modification d'une recette. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditScreen(model: AppModel, draft: LocalRecipe) {
    var confirm by remember { mutableStateOf(false) }
    val leave = { if (model.draftChanged) confirm = true else model.discardDraft() }
    BackHandler { leave() }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { model.addDraftPhotos(it) }
    val camera = rememberCamera(model) { model.addDraftPhotos(listOf(it)) }
    var dishPhoto by remember { mutableStateOf(false) }
    if (dishPhoto) PhotoDialog(model, draft.asRecipe()) { dishPhoto = false }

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
                    TextButton({ model.saveDraft() }, enabled = model.canSave) { Text("Enregistrer") }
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
            model.photos[draft.id]?.let {
                AsyncImage(
                    it, "Photo du plat", Modifier.fillMaxWidth().height(200.dp).clip(MaterialTheme.shapes.medium),
                    contentScale = ContentScale.Crop,
                )
            }
            FilledTonalButton({ dishPhoto = true }, Modifier.fillMaxWidth()) {
                Text(if (draft.id in model.photos) "Changer la photo du plat" else "Ajouter une photo du plat")
            }
            Text("Recette sur papier ? Prenez la fiche en photo.", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Garder la photo" to false, "Convertir en texte" to true).forEachIndexed { i, (label, asText) ->
                    SegmentedButton(
                        draft.asText == asText, { model.setPhotosAsText(asText) },
                        SegmentedButtonDefaults.itemShape(i, 2, MaterialTheme.shapes.small), icon = {},
                    ) { Text(label, maxLines = 1) }
                }
            }
            Text(
                if (draft.asText) "Le texte de la photo est recopié dans les cases ci-dessous. Vérifiez-le et corrigez-le : seul le texte ira dans le PDF. Marche surtout avec du texte imprimé."
                else "La photo est placée telle quelle dans le PDF.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(camera, Modifier.weight(1f)) { Text("Photographier") }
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
            if (model.reading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Lecture du texte…")
                }
            }
            OutlinedTextField(
                draft.ingredients, { model.updateDraft(draft.copy(ingredients = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Ingrédients") }, minLines = 4, keyboardOptions = sentences,
            )
            OutlinedTextField(
                draft.steps, { model.updateDraft(draft.copy(steps = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Préparation") }, minLines = 6, keyboardOptions = sentences,
            )
            Button({ model.saveDraft() }, Modifier.fillMaxWidth(), enabled = model.canSave) {
                Text(if (model.saving) "Enregistrement…" else "Enregistrer la recette")
            }
        }
    }
}
