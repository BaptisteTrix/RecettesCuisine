package fr.recettes.cuisine

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SetupScreen(model: AppModel) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text("Nos recettes", style = MaterialTheme.typography.headlineMedium)
        Text("Collez le lien du dossier Google Drive qui contient les recettes. C'est à faire une seule fois.")
        FolderForm(model, "Charger les recettes")
        Text(
            "Le dossier doit être partagé avec « Tous les utilisateurs disposant du lien ». Ses sous-dossiers sont inclus.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FolderForm(model: AppModel, action: String) {
    var text by remember { mutableStateOf(model.folders.joinToString("\n") { "https://drive.google.com/drive/folders/$it" }) }
    var invalid by remember { mutableStateOf(false) }
    val problem = if (invalid) "Ce texte ne contient pas de lien de dossier Google Drive." else model.error
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            text, { text = it; invalid = false }, Modifier.fillMaxWidth(),
            label = { Text("Lien du dossier Drive") },
            supportingText = { Text(problem ?: "Plusieurs liens possibles, un par ligne.") },
            isError = problem != null, enabled = !model.loading, maxLines = 4,
        )
        Button({ invalid = !model.connect(text) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank() && !model.loading) {
            if (model.loading) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Lecture du dossier…")
            } else Text(action)
        }
    }
}

@Composable
private fun SendForm(model: AppModel) {
    var text by remember { mutableStateOf(model.sendLink) }
    var problem by remember { mutableStateOf<String?>(null) }
    Text(
        if (model.sendLink.isEmpty()) "Collez le lien d'envoi pour que les recettes ajoutées aillent directement dans le dossier de leur catégorie."
        else "Activé : les recettes ajoutées vont directement dans le dossier de leur catégorie.",
        style = MaterialTheme.typography.bodyMedium,
    )
    OutlinedTextField(
        text, { text = it; problem = null }, Modifier.fillMaxWidth(), label = { Text("Lien d'envoi") },
        supportingText = { Text(problem ?: "À partager uniquement avec la famille.") },
        isError = problem != null, enabled = !model.sending, maxLines = 4,
    )
    Button(
        { model.connectSending(text) { problem = it } }, Modifier.fillMaxWidth(),
        enabled = !model.sending && text.trim() != model.sendLink,
    ) { Text(if (model.sending) "Vérification…" else "Enregistrer le lien d'envoi") }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(model: AppModel) {
    Scaffold(
        topBar = {
            TopAppBar(
                { Text("Réglages") },
                navigationIcon = {
                    IconButton({ model.showSettings = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Mises à jour", style = MaterialTheme.typography.titleLarge)
            UpdateSection(model)
            Spacer(Modifier.height(12.dp))
            Text("Style", style = MaterialTheme.typography.titleLarge)
            AppStyle.entries.forEach { s -> StyleOption(s, s == model.style) { model.changeStyle(s) } }
            Spacer(Modifier.height(12.dp))
            Text("Dossier Drive", style = MaterialTheme.typography.titleLarge)
            Text(
                "${model.recipes.size} recettes chargées. Les recettes ajoutées au Drive apparaissent au prochain démarrage, ou avec le bouton d'actualisation de l'accueil.",
                style = MaterialTheme.typography.bodyMedium,
            )
            FolderForm(model, "Enregistrer et actualiser")
            Spacer(Modifier.height(12.dp))
            Text("Envoi direct", style = MaterialTheme.typography.titleLarge)
            SendForm(model)
        }
    }
}

@Composable
private fun UpdateSection(model: AppModel) {
    val state = model.update
    Text(
        when (state) {
            UpdateState.UpToDate -> "Vous avez la dernière version (${BuildConfig.VERSION_NAME})."
            is UpdateState.Available -> "La version ${state.update.version} est disponible. Vous avez la ${BuildConfig.VERSION_NAME}."
            is UpdateState.Downloading -> "Téléchargement : ${(state.progress * 100).toInt()} %"
            is UpdateState.Ready -> "Mise à jour téléchargée. Si Android le demande, autorisez l'installation depuis cette application."
            is UpdateState.Failed -> state.message
            else -> "Version installée : ${BuildConfig.VERSION_NAME}"
        },
        color = if (state is UpdateState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
    )
    if (state is UpdateState.Downloading) LinearProgressIndicator({ state.progress }, Modifier.fillMaxWidth())
    Button(
        {
            when (state) {
                is UpdateState.Available -> model.downloadUpdate(state.update)
                is UpdateState.Ready -> model.install(state.apk)
                else -> model.checkUpdate()
            }
        },
        Modifier.fillMaxWidth(),
        enabled = state !is UpdateState.Checking && state !is UpdateState.Downloading,
    ) {
        Text(
            when (state) {
                is UpdateState.Available -> "Télécharger et installer"
                is UpdateState.Ready -> "Installer"
                UpdateState.Checking -> "Vérification…"
                else -> "Rechercher une mise à jour"
            }
        )
    }
}

/** Chaque option est dessinée dans son propre style. */
@Composable
private fun StyleOption(s: AppStyle, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(s.corner)
    Surface(
        Modifier.fillMaxWidth().clip(shape).selectable(selected, role = Role.RadioButton, onClick = onClick),
        shape = shape, color = s.colors.background, contentColor = s.colors.onBackground,
        border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) s.colors.primary else s.colors.outlineVariant),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.label, fontFamily = s.display, fontWeight = FontWeight.Bold, fontSize = (s.displaySize * 0.7).sp)
                Text(s.description, fontFamily = s.body, fontSize = 14.sp, color = s.colors.onSurfaceVariant)
            }
            Surface(Modifier.size(28.dp), shape = shape, color = s.colors.primary) {}
        }
    }
}
