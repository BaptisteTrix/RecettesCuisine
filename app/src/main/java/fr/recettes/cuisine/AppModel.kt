package fr.recettes.cuisine

import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Collator
import java.util.Locale

enum class Sort(val label: String) {
    NAME("Nom (A → Z)"),
    NAME_DESC("Nom (Z → A)"),
    NEWEST("Plus récentes"),
    OLDEST("Plus anciennes"),
    OPENED("Dernières ouvertes"),
    CATEGORY("Par catégorie"),
}

/** Filtre et trie ; fonction pure pour pouvoir être testée. */
fun selectRecipes(
    all: List<Recipe>, query: String, category: String?, favoritesOnly: Boolean,
    favorites: Set<String>, opened: Map<String, Long>, sort: Sort,
): List<Recipe> {
    val words = normalize(query).split(' ').filter { it.isNotBlank() }
    val collator = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.PRIMARY }
    val byName = Comparator<Recipe> { a, b -> collator.compare(a.title, b.title) }
    return all.filter { r ->
        (category == null || r.category == category) &&
            (!favoritesOnly || r.id in favorites) &&
            words.all { it in r.searchText }
    }.sortedWith(
        when (sort) {
            Sort.NAME -> byName
            Sort.NAME_DESC -> byName.reversed()
            Sort.NEWEST -> compareByDescending<Recipe> { it.modified }.then(byName)
            Sort.OLDEST -> compareBy<Recipe> { it.modified }.then(byName)
            Sort.OPENED -> compareByDescending<Recipe> { opened[it.id] ?: 0L }.then(byName)
            Sort.CATEGORY -> Comparator<Recipe> { a, b -> collator.compare(a.path, b.path) }.then(byName)
        }
    )
}

fun newFilesMessage(before: List<Recipe>, after: List<Recipe>): String {
    val known = before.mapTo(HashSet()) { it.id }
    val added = after.filter { it.id !in known }
    return when (added.size) {
        0 -> "Aucune nouvelle recette dans le Drive."
        1 -> "Nouvelle recette ajoutée : ${added[0].title}"
        else -> "${added.size} nouvelles recettes ajoutées."
    }
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: Update) : UpdateState
    data class Downloading(val progress: Float) : UpdateState
    data class Ready(val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

class AppModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("recettes", 0)
    private val photoDir = File(app.filesDir, "photos")
    private val library = File(app.filesDir, "library.json")

    var folders by mutableStateOf(prefs.getString("folders", "").orEmpty().split(' ').filter { it.isNotEmpty() })
        private set
    var recipes by mutableStateOf(readLibrary())
        private set
    var favorites by mutableStateOf(prefs.getStringSet("favorites", emptySet()).orEmpty().toSet())
        private set
    private var opened by mutableStateOf(readOpened())
    var style by mutableStateOf(AppStyle.entries.find { it.name == prefs.getString("style", null) } ?: AppStyle.CARNET)
        private set
    var sort by mutableStateOf(Sort.entries.find { it.name == prefs.getString("sort", null) } ?: Sort.NAME)
        private set

    var query by mutableStateOf("")
    var category by mutableStateOf<String?>(null)
    var favoritesOnly by mutableStateOf(false)
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Résultat de la dernière actualisation demandée, à afficher une fois. */
    var notice by mutableStateOf<String?>(null)
    /** Photos de plats ajoutées par l'utilisateur, par recette. */
    var photos by mutableStateOf(photoDir.listFiles().orEmpty().filter { it.extension == "jpg" }.associateBy { it.name.substringBefore('.') })
        private set
    var current by mutableStateOf<Recipe?>(null)
        private set
    var showSettings by mutableStateOf(false)
    var update by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    val categories by derivedStateOf { recipes.map { it.category }.distinct().sorted() }
    val visible by derivedStateOf {
        selectRecipes(recipes, query, category, favoritesOnly, favorites, opened, sort)
    }

    fun start() {
        if (folders.isNotEmpty()) refresh()
        checkUpdate(silent = true)
    }

    /** Remplace les dossiers suivis ; renvoie false si le texte ne contient aucun lien valable. */
    fun connect(text: String): Boolean {
        val ids = Drive.folderIds(text)
        if (ids.isEmpty()) return false
        refresh(ids)
        return true
    }

    fun refresh(ids: List<String> = folders, announce: Boolean = false) {
        if (loading) return
        loading = true
        error = null
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) { Drive.load(ids).also(::writeLibrary) }
                if (announce) notice = newFilesMessage(recipes, list)
                recipes = list
                folders = ids
                prefs.edit { putString("folders", ids.joinToString(" ")) }
                if (category !in categories) category = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Une erreur est survenue."
            } finally {
                loading = false
            }
        }
    }

    /** Enregistre une copie réduite de l'image choisie comme photo du plat. */
    fun setPhoto(r: Recipe, uri: Uri) {
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val source = ImageDecoder.createSource(app.contentResolver, uri)
                    val bitmap = ImageDecoder.decodeBitmap(source) { d, info, _ ->
                        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val scale = 1400f / maxOf(info.size.width, info.size.height)
                        if (scale < 1f) d.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                    }
                    photoDir.mkdirs()
                    // Nom unique : la vignette en cache de l'ancienne photo n'est pas réutilisée.
                    val file = File(photoDir, "${r.id}.${System.currentTimeMillis()}.jpg")
                    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    file
                }
                photos[r.id]?.delete()
                photos = photos + (r.id to file)
                notice = "Photo ajoutée à la recette."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = "Impossible de lire cette image."
            }
        }
    }

    fun removePhoto(r: Recipe) {
        photos[r.id]?.delete()
        photos = photos - r.id
    }

    fun toggleFavorite(r: Recipe) {
        favorites = if (r.id in favorites) favorites - r.id else favorites + r.id
        prefs.edit { putStringSet("favorites", favorites) }
    }

    fun open(r: Recipe) {
        current = r
    }

    /** Enregistré à la fermeture, pour que la liste ne bouge pas pendant l'ouverture. */
    fun close() {
        current?.let { r ->
            opened = opened + (r.id to System.currentTimeMillis())
            prefs.edit { putString("opened", JSONObject(opened as Map<*, *>).toString()) }
        }
        current = null
    }

    fun changeStyle(s: AppStyle) {
        style = s
        prefs.edit { putString("style", s.name) }
    }

    fun changeSort(s: Sort) {
        sort = s
        prefs.edit { putString("sort", s.name) }
    }

    /** Copie locale du fichier : téléchargée une fois, puis disponible hors connexion. */
    suspend fun fileFor(r: Recipe, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(app.filesDir, "files")
        val file = File(dir, "${r.id}-${r.modified}")
        if (!file.exists()) {
            Drive.download(checkNotNull(r.downloadUrl), file, progress)
            dir.listFiles { f -> f.name.startsWith("${r.id}-") && f != file }?.forEach { it.delete() }
        }
        file
    }

    fun checkUpdate(silent: Boolean = false) {
        if (update is UpdateState.Checking || update is UpdateState.Downloading) return
        update = UpdateState.Checking
        viewModelScope.launch {
            update = try {
                withContext(Dispatchers.IO) { Updater.check() }?.let { UpdateState.Available(it) }
                    ?: if (silent) UpdateState.Idle else UpdateState.UpToDate
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (silent) UpdateState.Idle else UpdateState.Failed(e.message ?: "Vérification impossible.")
            }
        }
    }

    fun downloadUpdate(u: Update) {
        update = UpdateState.Downloading(0f)
        viewModelScope.launch {
            update = try {
                val apk = withContext(Dispatchers.IO) {
                    Updater.download(app, u) { p -> viewModelScope.launch {
                        if (update is UpdateState.Downloading) update = UpdateState.Downloading(p)
                    } }
                }
                Updater.install(app, apk)
                UpdateState.Ready(apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed(e.message ?: "Mise à jour impossible.")
            }
        }
    }

    fun install(apk: File) = Updater.install(app, apk)

    private fun readOpened(): Map<String, Long> = runCatching {
        val o = JSONObject(prefs.getString("opened", "{}")!!)
        o.keys().asSequence().associateWith { o.getLong(it) }
    }.getOrDefault(emptyMap())

    private fun readLibrary(): List<Recipe> = runCatching {
        val a = JSONArray(library.readText())
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            Recipe(
                o.getString("id"), o.getString("name"), o.getString("category"),
                o.getString("path"), o.getString("mime"), o.getLong("modified"),
            )
        }
    }.getOrDefault(emptyList())

    private fun writeLibrary(list: List<Recipe>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("name", it.name).put("category", it.category)
                    .put("path", it.path).put("mime", it.mime).put("modified", it.modified)
            )
        }
        library.writeText(a.toString())
    }
}
