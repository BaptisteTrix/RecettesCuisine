package fr.recettes.cuisine

import android.app.Application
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
import java.time.LocalDate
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
    private var driveRecipes by mutableStateOf(readLibrary())
    private val store = LocalStore(app)
    private var local by mutableStateOf(store.load())
    val recipes by derivedStateOf { driveRecipes + local.map { it.asRecipe() } }

    /** Recette en cours de saisie ; gardée sur le disque pour survivre à une fermeture. */
    var draft by mutableStateOf(prefs.getString("draft", null)?.let { runCatching { LocalRecipe.fromJson(JSONObject(it)) }.getOrNull() })
        private set
    var saving by mutableStateOf(false)
        private set
    var favorites by mutableStateOf(prefs.getStringSet("favorites", emptySet()).orEmpty().toSet())
        private set
    private var opened by mutableStateOf(readOpened())
    var style by mutableStateOf(AppStyle.entries.find { it.name == prefs.getString("style", null) } ?: AppStyle.CARNET)
        private set
    var sort by mutableStateOf(Sort.entries.find { it.name == prefs.getString("sort", null) } ?: Sort.NAME)
        private set

    /** Affichage choisi ; null tant qu'on garde celui du style. */
    private var grid by mutableStateOf(if (prefs.contains("grid")) prefs.getBoolean("grid", false) else null)
    val layout: ListLayout
        get() = when {
            grid == null -> style.layout
            grid == true -> ListLayout.GRID
            style.layout == ListLayout.GRID -> ListLayout.CARDS
            else -> style.layout
        }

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
                val found = LinkedHashMap<String, String>()
                val list = withContext(Dispatchers.IO) { Drive.load(ids, found) }
                if (announce) notice = newFilesMessage(driveRecipes, list)
                replaceArrived(arrivedInDrive(local, driveRecipes, list), list)
                driveRecipes = list
                withContext(Dispatchers.IO) { writeLibrary(list) }
                folders = ids
                categoryFolders = found
                prefs.edit { putString("categoryFolders", JSONObject(found as Map<*, *>).toString()) }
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
                    // Nom unique : la vignette en cache de l'ancienne photo n'est pas réutilisée.
                    val file = File(photoDir, "${r.id}.${System.currentTimeMillis()}.jpg")
                    saveImage(app, uri, file, 1400)
                    local.find { it.id == r.id }?.let { store.writePdf(it, file) }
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
        viewModelScope.launch {
            withContext(Dispatchers.IO) { local.find { it.id == r.id }?.let { store.writePdf(it, null) } }
            dropPhoto(r.id)
        }
    }

    private fun dropPhoto(id: String) {
        photos[id]?.delete()
        photos = photos - id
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

    fun toggleLayout() {
        val next = layout != ListLayout.GRID
        grid = next
        prefs.edit { putBoolean("grid", next) }
    }

    fun changeSort(s: Sort) {
        sort = s
        prefs.edit { putString("sort", s.name) }
    }

    // --- Recettes ajoutées dans l'application ---

    val editCategories get() = (driveRecipes.map { it.category } + categoryFolders.keys).distinct().sorted().ifEmpty { listOf("Autres") }
    val editing get() = local.any { it.id == draft?.id }
    val draftChanged: Boolean
        get() = draft?.let { d -> local.find { it.id == d.id }?.let { it != d } ?: (d.title.isNotBlank() || d.hasContent || d.photos.isNotEmpty() || d.id in photos) } ?: false

    /** Un nom, et au moins un texte ou une photo. */
    val canSave get() = draft?.let { it.title.isNotBlank() && (it.hasContent || it.id in photos) } == true && !saving && !reading

    fun localImage(name: String) = File(store.images, name)

    /** Vignette d'une recette locale : sa première photo. */
    fun cover(r: Recipe): File? =
        photos[r.id] ?: if (r.local) local.find { it.id == r.id }?.photos?.firstOrNull()?.let(::localImage) else null

    fun newRecipe() = updateDraft(
        LocalRecipe(LocalRecipe.PREFIX + System.currentTimeMillis(), category = category?.takeIf { it in editCategories } ?: editCategories.first())
    )

    fun edit(r: Recipe) {
        local.find { it.id == r.id }?.let(::updateDraft)
    }

    fun updateDraft(d: LocalRecipe) {
        draft = d
        prefs.edit { putString("draft", d.toJson().toString()) }
    }

    fun discardDraft() {
        draft?.id?.let { id -> if (local.none { it.id == id }) dropPhoto(id) }
        draft = null
        prefs.edit { remove("draft") }
        store.clean(local, null)
    }

    /** Lecture du texte d'une photo en cours. */
    var reading by mutableStateOf(false)
        private set

    /** Choix entre photos telles quelles et texte recopié. */
    fun setPhotosAsText(asText: Boolean) {
        updateDraft((draft ?: return).copy(asText = asText))
        viewModelScope.launch { readDraftPhotos() }
    }

    private suspend fun readDraftPhotos() {
        if (reading) return
        reading = true
        try {
            while (true) {
                val d = draft?.takeIf { it.asText } ?: break
                val name = d.photos.find { it !in d.read } ?: break
                val lines = try {
                    withContext(Dispatchers.IO) { readLines(app, localImage(name)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList()
                }
                // La saisie a pu changer pendant la lecture.
                val now = draft?.takeIf { it.id == d.id && it.asText && name in it.photos } ?: continue
                if (lines.isEmpty()) notice = "Aucun texte lisible sur cette photo."
                updateDraft(now.withPaperText(lines).copy(read = now.read + name))
            }
        } finally {
            reading = false
        }
    }

    fun addDraftPhotos(uris: List<Uri>) {
        val id = draft?.id
        viewModelScope.launch {
            for (uri in uris) {
                try {
                    val name = "${java.util.UUID.randomUUID()}.jpg"
                    withContext(Dispatchers.IO) { saveImage(app, uri, localImage(name), 2400) }
                    draft?.takeIf { it.id == id }?.let { updateDraft(it.copy(photos = it.photos + name)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    notice = "Impossible de lire cette image."
                }
            }
            readDraftPhotos()
        }
    }

    fun saveDraft() {
        val d = draft?.takeIf { canSave } ?: return
        saving = true
        viewModelScope.launch {
            try {
                // Une recette modifiée doit être renvoyée.
                val saved = d.copy(day = LocalDate.now().toEpochDay(), sent = false, driveId = "")
                val list = local.filter { it.id != d.id } + saved
                withContext(Dispatchers.IO) { store.writePdf(saved, photos[saved.id]); store.save(list) }
                local = list
                discardDraft()
                current = saved.asRecipe()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = "Impossible d'enregistrer la recette."
            } finally {
                saving = false
            }
        }
    }

    fun delete(r: Recipe) {
        current = null
        dropPhoto(r.id)
        if (r.id in favorites) toggleFavorite(r)
        storeLocal(local.filter { it.id != r.id })
    }

    fun wasSent(r: Recipe) = local.any { it.id == r.id && it.sent }

    /** Fichier à envoyer ; la recette sera remplacée par celle du Drive quand elle y apparaîtra. */
    fun fileToSend(r: Recipe): File? = local.find { it.id == r.id }?.let(store::pdf)

    /** Dossier du Drive de chaque catégorie. */
    private var categoryFolders by mutableStateOf(runCatching {
        val o = JSONObject(prefs.getString("categoryFolders", "{}")!!)
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap()))

    /** Lien du programme d'envoi direct (voir drive/envoi.gs), vide s'il n'est pas installé. */
    var sendLink by mutableStateOf(prefs.getString("sendLink", "")!!)
        private set
    var sending by mutableStateOf(false)
        private set

    fun canSendDirectly(r: Recipe) = sendLink.isNotEmpty() && r.category in categoryFolders
    fun isInDrive(r: Recipe) = local.any { it.id == r.id && it.driveId.isNotEmpty() }

    /** Vérifie puis enregistre le lien d'envoi ; un texte vide le retire. */
    fun connectSending(text: String, onError: (String?) -> Unit) {
        val link = if (text.isBlank()) "" else Uploader.findLink(text) ?: return onError("Ce n'est pas un lien d'envoi. Il commence par https://script.google.com/macros/s/ et finit par /exec.")
        if (sending) return
        sending = true
        viewModelScope.launch {
            try {
                if (link.isNotEmpty()) withContext(Dispatchers.IO) { Uploader.test(link) }
                sendLink = link
                prefs.edit { putString("sendLink", link) }
                onError(null)
                notice = if (link.isEmpty()) "Envoi direct désactivé." else "Envoi direct activé."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.message)
            } finally {
                sending = false
            }
        }
    }

    /** Envoie la recette dans le dossier du Drive qui correspond à sa catégorie. */
    fun sendDirectly(r: Recipe) {
        val folder = categoryFolders[r.category] ?: return
        val file = fileToSend(r) ?: return
        if (sending) return
        sending = true
        viewModelScope.launch {
            try {
                val id = withContext(Dispatchers.IO) { Uploader.send(sendLink, folder, r.id, file) }
                storeLocal(local.map { if (it.id == r.id) it.copy(sent = true, driveId = id) else it })
                notice = "Recette envoyée dans « ${r.category} »."
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = e.message ?: "L'envoi a échoué."
            } finally {
                sending = false
            }
        }
    }

    fun markSent(r: Recipe) = storeLocal(local.map { if (it.id == r.id) it.copy(sent = true) else it })

    private fun storeLocal(list: List<LocalRecipe>) {
        store.save(list)
        local = list
        store.clean(list, draft)
    }

    /** Transfère favori, photo et historique vers le fichier du Drive, puis retire la copie locale. */
    private fun replaceArrived(arrived: Map<String, String>, list: List<Recipe>) {
        // Ne pas retirer une recette en cours de modification.
        val done = arrived.filterKeys { it != draft?.id }
        if (done.isEmpty()) return
        done.forEach { (old, new) ->
            if (old in favorites) favorites = favorites - old + new
            opened[old]?.let { opened = opened - old + (new to it) }
            photos[old]?.let { file ->
                val moved = File(photoDir, new + file.name.removePrefix(old))
                if (file.renameTo(moved)) photos = photos - old + (new to moved)
            }
        }
        prefs.edit { putStringSet("favorites", favorites) }
        // Si elle est affichée, montrer désormais celle du Drive.
        done[current?.id]?.let { id -> current = list.find { it.id == id } }
        storeLocal(local.filter { it.id !in done })
    }

    /** Copie locale du fichier : téléchargée une fois, puis disponible hors connexion. */
    suspend fun fileFor(r: Recipe, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        local.find { it.id == r.id }?.let { l -> return@withContext store.pdf(l).takeIf { it.exists() } ?: store.writePdf(l, photos[l.id]) }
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
