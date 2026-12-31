package fr.recettes.cuisine

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/** Pages d'un PDF. PdfRenderer n'accepte qu'une page ouverte à la fois, d'où le verrou. */
class PdfPages(file: File) {
    private val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try { PdfRenderer(descriptor) } catch (e: Exception) { descriptor.close(); throw e }
    private val lock = Mutex()
    private var closed = false
    val ratios: List<Float> = List(renderer.pageCount) { i -> renderer.openPage(i).use { it.width.toFloat() / it.height } }

    suspend fun render(index: Int, width: Int): Bitmap? = withContext(Dispatchers.IO) {
        lock.withLock {
            if (closed) return@withLock null
            renderer.openPage(index).use { page ->
                val bitmap = Bitmap.createBitmap(width, (width / ratios[index]).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }

    suspend fun close() = lock.withLock {
        if (!closed) { closed = true; renderer.close(); descriptor.close() }
    }
}

private sealed interface Document {
    data class Loading(val progress: Float) : Document
    data class Pdf(val pages: PdfPages) : Document
    data class Picture(val file: File) : Document
    /** Format que seul l'aperçu de Drive sait afficher. */
    data object Web : Document
    data class Failed(val message: String) : Document
}

private suspend fun openDocument(file: File): Document = withContext(Dispatchers.IO) {
    val head = ByteArray(5)
    file.inputStream().use { it.read(head) }
    if (String(head, Charsets.ISO_8859_1) == "%PDF-") return@withContext Document.Pdf(PdfPages(file))
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, size)
    if (size.outWidth > 0) Document.Picture(file) else { file.delete(); Document.Web }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(model: AppModel, recipe: Recipe) {
    val context = LocalContext.current
    val view = LocalView.current
    var attempt by remember { mutableIntStateOf(0) }
    var document by remember { mutableStateOf<Document>(Document.Loading(0f)) }

    var showPhoto by remember { mutableStateOf(false) }
    if (showPhoto) PhotoDialog(model, recipe) { showPhoto = false }

    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Supprimer cette recette ?") },
        text = { Text("Elle sera effacée de ce téléphone. Une copie déjà envoyée sur le Drive y restera.") },
        confirmButton = { TextButton({ confirmDelete = false; model.delete(recipe) }) { Text("Supprimer") } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Annuler") } },
    )

    // L'écran reste allumé pendant qu'on cuisine.
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // Le PDF d'une recette locale contient la photo du plat : le rouvrir quand elle change.
    val cover = if (recipe.local) model.photos[recipe.id] else null
    LaunchedEffect(recipe.id, attempt, cover) {
        document = Document.Loading(0f)
        document = if (recipe.downloadUrl == null) Document.Web else try {
            openDocument(model.fileFor(recipe) { p -> launch { if (document is Document.Loading) document = Document.Loading(p) } })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Document.Failed(e.message ?: "Impossible d'ouvrir ce fichier.")
        }
    }
    (document as? Document.Pdf)?.let { pdf ->
        DisposableEffect(pdf) { onDispose { CoroutineScope(Dispatchers.IO).launch { pdf.pages.close() } } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                { Text(recipe.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton({ model.close() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
                actions = {
                    TextButton({ showPhoto = true }) { Text("Photo") }
                    val favorite = recipe.id in model.favorites
                    IconButton({ model.toggleFavorite(recipe) }) {
                        Icon(
                            if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                            tint = if (favorite) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        )
                    }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Plus d'actions") }
                        DropdownMenu(menu, { menu = false }) {
                            if (recipe.local) {
                                DropdownMenuItem({ Text("Modifier") }, { menu = false; model.edit(recipe) })
                                DropdownMenuItem({ Text("Supprimer") }, { menu = false; confirmDelete = true })
                            } else {
                                DropdownMenuItem({ Text("Ouvrir dans Google Drive") }, {
                                    menu = false
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, recipe.viewUrl.toUri())) }
                                })
                                DropdownMenuItem({ Text("Partager le lien") }, {
                                    menu = false
                                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                        .putExtra(Intent.EXTRA_TEXT, "${recipe.title}\n${recipe.viewUrl}")
                                    context.startActivity(Intent.createChooser(send, null))
                                })
                            }
                        }
                    }
                },
            )
        },
        bottomBar = { if (recipe.local) SendBar(model, recipe) },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
            when (val d = document) {
                is Document.Loading ->
                    if (d.progress > 0f) CircularProgressIndicator({ d.progress }) else CircularProgressIndicator()
                is Document.Pdf -> ZoomablePages(d.pages.ratios.size) { i, width -> PdfPage(d.pages, i, width) }
                is Document.Picture -> ZoomablePages(1) { _, _ -> Picture(d.file, recipe.title) }
                Document.Web -> DrivePreview(recipe.previewUrl)
                is Document.Failed -> Column(
                    Modifier.padding(32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
                ) {
                    Text(d.message, textAlign = TextAlign.Center)
                    Button({ attempt++ }) { Text("Réessayer") }
                }
            }
        }
    }
}

/** Envoi direct dans le dossier de la catégorie s'il est installé, sinon par l'application Google Drive. */
@Composable
private fun SendBar(model: AppModel, recipe: Recipe) {
    val context = LocalContext.current
    val sent = model.wasSent(recipe)
    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            val direct = model.canSendDirectly(recipe)
            val openDrive = {
                val file = model.fileToSend(recipe)
                if (file != null && sendToDrive(context, file)) model.markSent(recipe)
                else model.notice = "Impossible d'ouvrir Google Drive."
            }
            Text(
                when {
                    model.isInDrive(recipe) -> "Cette recette est dans le dossier « ${recipe.category} » du Drive. Elle apparaîtra dans la liste à la prochaine actualisation."
                    direct -> "Elle sera rangée dans le dossier « ${recipe.category} » du Drive."
                    sent -> "Une fois l'envoi terminé, touchez ↻ sur l'accueil : la recette du Drive remplacera celle-ci."
                    else -> "Dans Google Drive, choisissez le dossier « ${recipe.category} », puis validez."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (model.isInDrive(recipe)) {
                Button({ model.refresh() }, Modifier.fillMaxWidth(), enabled = !model.loading) { Text("Actualiser") }
            } else if (direct) {
                Button({ model.sendDirectly(recipe) }, Modifier.fillMaxWidth(), enabled = !model.sending) {
                    Text(if (model.sending) "Envoi en cours…" else "Envoyer dans « ${recipe.category} »", maxLines = 1)
                }
                TextButton(openDrive, Modifier.fillMaxWidth(), enabled = !model.sending) { Text("Choisir un autre dossier") }
            } else {
                Button(openDrive, Modifier.fillMaxWidth()) { Text(if (sent) "Renvoyer sur le Drive" else "Envoyer sur le Drive") }
            }
        }
    }
}

private fun sendToDrive(context: Context, file: File): Boolean {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TITLE, file.name).putExtra(Intent.EXTRA_SUBJECT, file.name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    // Sans l'application Drive, Android propose les autres moyens de partage.
    return runCatching { context.startActivity(Intent(send).setPackage("com.google.android.apps.docs")) }
        .recoverCatching { context.startActivity(Intent.createChooser(send, null)) }
        .isSuccess
}

/**
 * Pages empilées, agrandies avec deux doigts ou un double appui.
 * Pendant le geste, l'image est seulement transformée à l'écran (fluide) ; la mise en page suit au relâchement.
 */
@Composable
private fun ZoomablePages(count: Int, page: @Composable (index: Int, viewportWidth: Int) -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var liveScale by remember { mutableFloatStateOf(1f) }
    var liveOffset by remember { mutableStateOf(Offset.Zero) }
    val vertical = rememberLazyListState()
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val viewport by rememberUpdatedState(Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()))

        fun maxPan() = viewport.width * (zoom - 1f)

        /** Agrandit autour de [from], que le geste amène en [to]. */
        fun transform(change: Float, from: Offset, to: Offset) {
            val scale = (liveScale * change).coerceIn(MIN_ZOOM / zoom, MAX_ZOOM / zoom)
            liveOffset = to - (from - liveOffset) * (scale / liveScale)
            liveScale = scale
        }

        /** Remplace la transformation par une vraie mise en page, sans déplacer le centre de l'écran. */
        fun commit() {
            if (liveScale == 1f && liveOffset == Offset.Zero) return
            val center = Offset(viewport.width / 2, viewport.height / 2)
            val point = (center - liveOffset) / liveScale
            val item = vertical.layoutInfo.visibleItemsInfo.minByOrNull {
                maxOf(it.offset - point.y, point.y - (it.offset + it.size), 0f)
            }
            val target = (zoom * liveScale).let { if (it < 1.03f) 1f else it }
            val factor = target / zoom
            zoom = target
            panX = ((panX + point.x) * factor - center.x).coerceIn(0f, maxPan())
            if (item != null) vertical.requestScrollToItem(item.index, ((point.y - item.offset) * factor - center.y).roundToInt())
            liveScale = 1f
            liveOffset = Offset.Zero
        }

        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var pinching = false
                        var travelled = 0f
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val fingers = event.changes.count { it.pressed && it.previousPressed }
                            if (fingers > 1) {
                                pinching = true
                                transform(event.calculateZoom(), event.calculateCentroid(useCurrent = false), event.calculateCentroid())
                            } else if (fingers == 1 && !pinching && zoom > 1f) {
                                // Le défilement vertical reste géré par la liste ; ici, seulement le côté.
                                val dx = event.calculatePan().x
                                travelled += abs(dx)
                                if (travelled > viewConfiguration.touchSlop) panX = (panX - dx).coerceIn(0f, maxPan())
                            }
                            if (pinching) event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        if (pinching) commit()
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { focus ->
                        scope.launch {
                            val goal = (if (zoom > 1.2f) 1f else 2.5f) / zoom
                            animate(1f, goal, animationSpec = tween(200)) { value, _ -> transform(value / liveScale, focus, focus) }
                            commit()
                        }
                    })
                }
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = liveScale
                    scaleY = liveScale
                    translationX = liveOffset.x
                    translationY = liveOffset.y
                },
        ) {
            LazyColumn(
                Modifier.layout { measurable, c ->
                    val content = measurable.measure(Constraints.fixed((c.maxWidth * zoom).roundToInt(), c.maxHeight))
                    layout(c.maxWidth, c.maxHeight) { content.place(-panX.roundToInt(), 0) }
                },
                vertical,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                items(count) { page(it, viewport.width.roundToInt()) }
            }
        }
    }
}

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 6f

@Composable
private fun PdfPage(pages: PdfPages, index: Int, viewportWidth: Int) {
    // Rendu plus fin que l'écran pour rester net une fois agrandi, sans dépasser la mémoire.
    val target = (viewportWidth * 2).coerceIn(1, 2200)
    val bitmap by produceState<Bitmap?>(null, pages, index, target) { value = pages.render(index, target) }
    Box(Modifier.fillMaxWidth().aspectRatio(pages.ratios[index]).background(androidx.compose.ui.graphics.Color.White)) {
        bitmap?.let { Image(it.asImageBitmap(), "Page ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
    }
}

@Composable
private fun Picture(file: File, title: String) {
    val request = ImageRequest.Builder(LocalContext.current).data(file).size(2600).precision(Precision.INEXACT).build()
    AsyncImage(request, title, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DrivePreview(url: String) {
    AndroidView(
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                webViewClient = WebViewClient()
                loadUrl(url)
            }
        },
        modifier = Modifier.fillMaxSize(),
        onRelease = { it.destroy() },
    )
}
