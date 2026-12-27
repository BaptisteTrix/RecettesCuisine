package fr.recettes.cuisine

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.io.File

/** Aperçu du fichier ; remplaçable dans les tests. */
val LocalThumbnail = staticCompositionLocalOf<(Recipe) -> Any> { { it.thumbnailUrl } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(model: AppModel, state: LazyGridState) {
    val layout = model.layout
    val list = model.visible
    // Revenir en haut quand on change de recherche, de filtre ou de tri (pas au retour d'une recette).
    val selection = listOf(model.query, model.category, model.favoritesOnly, model.sort)
    var shown by remember { mutableStateOf(selection) }
    LaunchedEffect(selection) {
        if (shown != selection) { shown = selection; state.scrollToItem(0) }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Nos recettes", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            IconButton({ model.refresh(announce = true) }, enabled = !model.loading) {
                if (model.loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, "Chercher les nouvelles recettes du Drive")
            }
            IconButton({ model.showSettings = true }) { Icon(Icons.Default.Settings, "Styles, mises à jour et réglages") }
        }
        SearchBar(model)
        Filters(model)
        PullToRefreshBox(false, { model.refresh(announce = true) }, Modifier.weight(1f)) {
            LazyVerticalGrid(
                columns = if (layout == ListLayout.GRID) GridCells.Adaptive(150.dp) else GridCells.Adaptive(320.dp),
                state = state,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 4.dp,
                    bottom = 96.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(if (layout == ListLayout.LINES) 0.dp else 12.dp),
            ) {
                (model.update as? UpdateState.Available)?.let { u ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Banner("La version ${u.update.version} est disponible.", "Mettre à jour") {
                            model.showSettings = true
                            model.downloadUpdate(u.update)
                        }
                    }
                }
                model.error?.let { message ->
                    item(span = { GridItemSpan(maxLineSpan) }) { Banner(message, "Réessayer") { model.refresh(announce = true) } }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { CountAndSort(model, list.size) }
                if (list.isEmpty() && !model.loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Empty(model) }
                }
                itemsIndexed(list, key = { _, r -> r.id }) { i, r ->
                    val favorite = r.id in model.favorites
                    val open = { model.open(r) }
                    val toggle = { model.toggleFavorite(r) }
                    when (layout) {
                        ListLayout.GRID -> GridCard(r, model.cover(r), favorite, open, toggle)
                        ListLayout.CARDS -> RowCard(r, model.cover(r), favorite, open, toggle)
                        ListLayout.LINES -> Line(r, favorite, i > 0, open, toggle)
                    }
                }
            }
            ExtendedFloatingActionButton(
                { model.newRecipe() }, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primary, shape = MaterialTheme.shapes.large,
            ) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("Ajouter")
            }
        }
    }
}

@Composable
private fun SearchBar(model: AppModel) {
    OutlinedTextField(
        value = model.query,
        onValueChange = { model.query = it },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text("Chercher une recette") },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = {
            if (model.query.isNotEmpty()) IconButton({ model.query = "" }) { Icon(Icons.Default.Clear, "Effacer la recherche") }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}

@Composable
private fun Filters(model: AppModel) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        @Composable
        fun chip(label: String, selected: Boolean, onClick: () -> Unit) = FilterChip(
            selected, onClick, { Text(label) },
            shape = MaterialTheme.shapes.medium,
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            ),
        )
        chip("Toutes", model.category == null && !model.favoritesOnly) {
            model.category = null
            model.favoritesOnly = false
        }
        chip("Favoris", model.favoritesOnly) { model.favoritesOnly = !model.favoritesOnly }
        model.categories.forEach { c ->
            chip(c, model.category == c) { model.category = if (model.category == c) null else c }
        }
    }
}

@Composable
private fun CountAndSort(model: AppModel, count: Int) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (count > 1) "$count recettes" else "$count recette",
            Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Box {
            TextButton({ menu = true }) {
                Text("Trier : ${model.sort.label}")
                Icon(Icons.Default.ArrowDropDown, null)
            }
            DropdownMenu(menu, { menu = false }) {
                Sort.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.label, color = if (s == model.sort) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                        onClick = { model.changeSort(s); menu = false },
                    )
                }
            }
        }
        IconButton({ model.toggleLayout() }) {
            if (model.layout == ListLayout.GRID) Icon(Icons.AutoMirrored.Filled.List, "Afficher en liste")
            else Icon(painterResource(R.drawable.ic_grid), "Afficher en grille")
        }
    }
}

@Composable
private fun Empty(model: AppModel) {
    val filtered = model.category != null || model.favoritesOnly
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when {
                model.query.isNotBlank() -> "Aucune recette ne correspond à « ${model.query.trim()} »."
                model.favoritesOnly -> "Pas encore de favori ici. Touchez le cœur d'une recette pour l'ajouter."
                else -> "Aucune recette dans ce dossier."
            },
            textAlign = TextAlign.Center,
        )
        if (model.query.isNotBlank() && filtered) {
            TextButton({ model.category = null; model.favoritesOnly = false }) { Text("Chercher dans toutes les recettes") }
        }
    }
}

@Composable
private fun Banner(text: String, action: String, onClick: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick) { Text(action) }
        }
    }
}

@Composable
private fun Heart(favorite: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconToggleButton(favorite, { onClick() }, modifier) {
        Icon(
            if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Thumbnail(r: Recipe, photo: File?, modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
        // Reste visible tant que la vignette n'est pas chargée, ou hors connexion.
        Text(
            r.title.take(1).uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalStyle.current.display, fontSize = 28.sp,
        )
        AsyncImage(
            photo ?: LocalThumbnail.current(r), null, Modifier.matchParentSize(),
            contentScale = ContentScale.Crop, alignment = if (photo == null) Alignment.TopCenter else Alignment.Center,
        )
    }
}

@Composable
private fun RowCard(r: Recipe, photo: File?, favorite: Boolean, open: () -> Unit, toggle: () -> Unit) {
    Surface(
        Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = open),
        color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.height(88.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(r, photo, Modifier.width(84.dp).fillMaxHeight())
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${r.path} · ${r.kindLabel}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Heart(favorite, toggle)
        }
    }
}

@Composable
private fun GridCard(r: Recipe, photo: File?, favorite: Boolean, open: () -> Unit, toggle: () -> Unit) {
    Surface(
        Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = open),
        color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium,
    ) {
        Column {
            Thumbnail(r, photo, Modifier.fillMaxWidth().aspectRatio(1.15f))
            Row(Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        r.title, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        if (r.local) r.kindLabel else r.category, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Heart(favorite, toggle)
            }
        }
    }
}

@Composable
private fun Line(r: Recipe, favorite: Boolean, divider: Boolean, open: () -> Unit, toggle: () -> Unit) {
    Column {
        if (divider) HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open).padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "${r.path} · ${r.kindLabel}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Heart(favorite, toggle)
        }
    }
}
