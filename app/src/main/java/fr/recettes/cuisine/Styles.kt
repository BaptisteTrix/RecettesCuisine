package fr.recettes.cuisine

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ListLayout { CARDS, GRID, LINES }

private val Lora = FontFamily(Font(R.font.lora), Font(R.font.lora_bold, FontWeight.SemiBold))
private val Nunito = FontFamily(Font(R.font.nunito), Font(R.font.nunito_bold, FontWeight.Bold))
private val Caveat = FontFamily(Font(R.font.caveat_bold, FontWeight.Bold))
private val Playfair = FontFamily(Font(R.font.playfair_bold, FontWeight.Bold))
private val Baloo = FontFamily(Font(R.font.baloo_bold, FontWeight.Bold))
private val Fraunces = FontFamily(Font(R.font.fraunces_bold, FontWeight.Bold))
private val Cormorant = FontFamily(Font(R.font.cormorant_bold, FontWeight.Bold))
private val Plex = FontFamily(Font(R.font.plex), Font(R.font.plex_bold, FontWeight.SemiBold))
private val WorkSans = FontFamily(Font(R.font.work), Font(R.font.work_bold, FontWeight.SemiBold))
private val Architects = FontFamily(Font(R.font.architects, FontWeight.Bold))
private val Satisfy = FontFamily(Font(R.font.satisfy, FontWeight.Bold))
private val Courgette = FontFamily(Font(R.font.courgette, FontWeight.Bold))
private val GreatVibes = FontFamily(Font(R.font.greatvibes, FontWeight.Bold))
private val Cinzel = FontFamily(Font(R.font.cinzel_bold, FontWeight.Bold))
private val IndieFlower = FontFamily(Font(R.font.indieflower, FontWeight.Bold))
private val PtSerif = FontFamily(Font(R.font.ptserif), Font(R.font.ptserif_bold, FontWeight.SemiBold))
private val Baskerville = FontFamily(Font(R.font.baskerville), Font(R.font.baskerville_bold, FontWeight.SemiBold))
private val Spectral = FontFamily(Font(R.font.spectral), Font(R.font.spectral_bold, FontWeight.SemiBold))
private val SourceSerif = FontFamily(Font(R.font.sourceserif), Font(R.font.sourceserif_bold, FontWeight.SemiBold))

/** Les styles proposés : couleurs, écriture, formes et présentation de la liste. */
enum class AppStyle(
    val label: String,
    val description: String,
    val layout: ListLayout,
    val corner: Dp,
    val display: FontFamily,
    val body: FontFamily,
    val displaySize: Int,
    val colors: ColorScheme,
    val dark: Boolean = false,
) {
    CARNET(
        "Carnet de famille", "Papier crème et écriture manuscrite", ListLayout.CARDS, 6.dp, Caveat, Lora, 38,
        light(0xFFA63D22, 0xFFFBF3E2, 0xFFFFFBF1, 0xFFF0E2C6, 0xFF3B2A20, 0xFF735C4A, 0xFFDCC9A6),
    ),
    MARCHE(
        "Marché", "Vert potager, grandes vignettes", ListLayout.GRID, 18.dp, Nunito, Nunito, 30,
        light(0xFF2F6B3A, 0xFFF3F7EC, 0xFFFFFFFF, 0xFFDDEBCF, 0xFF1D2B1C, 0xFF52634F, 0xFFC6D6B9),
    ),
    BISTROT(
        "Bistrot", "Ardoise sombre et doré", ListLayout.CARDS, 2.dp, Playfair, Lora, 30,
        darkColorScheme(
            primary = Color(0xFFE3B75F), onPrimary = Color(0xFF2A1F08),
            background = Color(0xFF1B1E1F), onBackground = Color(0xFFF1ECE0),
            surface = Color(0xFF1B1E1F), onSurface = Color(0xFFF1ECE0),
            surfaceContainer = Color(0xFF272B2C), surfaceContainerHigh = Color(0xFF303536),
            surfaceContainerLow = Color(0xFF222627), surfaceContainerHighest = Color(0xFF383E3F),
            surfaceVariant = Color(0xFF383E3F), onSurfaceVariant = Color(0xFFBDB8AB),
            secondaryContainer = Color(0xFF4A3E22), onSecondaryContainer = Color(0xFFF6DFAE),
            outline = Color(0xFF7D7A70), outlineVariant = Color(0xFF454A4A),
        ),
        dark = true,
    ),
    EPURE(
        "Épuré", "Noir sur blanc, liste compacte", ListLayout.LINES, 10.dp, FontFamily.SansSerif, FontFamily.SansSerif, 28,
        light(0xFF111111, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFEDEDED, 0xFF111111, 0xFF666666, 0xFFE2E2E2),
    ),
    GOURMANDISE(
        "Gourmandise", "Framboise et rondeurs", ListLayout.GRID, 28.dp, Baloo, Nunito, 32,
        light(0xFFB3265E, 0xFFFFF0F3, 0xFFFFFFFF, 0xFFFFD6E0, 0xFF43142A, 0xFF85536A, 0xFFF3BFCE),
    ),
    KRAFT(
        "Papier kraft", "Carton brun et fiches rustiques", ListLayout.GRID, 2.dp, Architects, Lora, 28,
        light(0xFF8A3B12, 0xFFDEC9A8, 0xFFEAD8BC, 0xFFD1B992, 0xFF2C1E14, 0xFF5C4330, 0xFFB0936A),
    ),
    POSTALE(
        "Carte postale", "Timbres sépia et souvenirs de voyage", ListLayout.GRID, 10.dp, Satisfy, PtSerif, 34,
        light(0xFF8C2D2D, 0xFFF5ECD8, 0xFFFBF5E8, 0xFFE7D9BC, 0xFF2D211D, 0xFF614A43, 0xFFCDB896),
    ),
    TORCHON(
        "Torchon brodé", "Lin naturel et fil rouge passé", ListLayout.CARDS, 12.dp, Courgette, Baskerville, 31,
        light(0xFF9E2A2B, 0xFFF3ECE0, 0xFFFAF5EC, 0xFFE5D8C5, 0xFF2B221E, 0xFF5C4D46, 0xFFC9B79F),
    ),
    ALMANACH(
        "Almanach rural", "Pages jaunies et gravures champêtres", ListLayout.LINES, 0.dp, Cormorant, WorkSans, 35,
        light(0xFF6B4E16, 0xFFEFE4C8, 0xFFF8F0DA, 0xFFDFCFA8, 0xFF2B2315, 0xFF5C4D34, 0xFFBFA97E),
    ),
    LAVANDE(
        "Cahier lavande", "Feuilles poudrées et calligraphie douce", ListLayout.GRID, 14.dp, GreatVibes, Spectral, 40,
        light(0xFF5A3E6E, 0xFFF5F0EC, 0xFFFBF8F5, 0xFFE5DDD7, 0xFF29222E, 0xFF584C61, 0xFFC8BCC4),
    ),
    CUIR(
        "Reliure cuir fauve", "Cuir brun chaud et dorure usée", ListLayout.CARDS, 6.dp, Fraunces, Lora, 29,
        night(0xFFE5A95C, 0xFF241710, 0xFF322118, 0xFF452E22, 0xFFF6ECE0, 0xFFD6C3AE, 0xFF694A38),
        dark = true,
    ),
    VIN(
        "Cave à vin", "Bordeaux profond et étiquettes anciennes", ListLayout.GRID, 8.dp, Playfair, SourceSerif, 30,
        night(0xFFE89B90, 0xFF240F15, 0xFF33161E, 0xFF47202B, 0xFFF7ECEE, 0xFFDEC4CA, 0xFF6E3745),
        dark = true,
    ),
    GRIMOIRE(
        "Grimoire nocturne", "Bleu nuit d'encre et reflets chauds", ListLayout.LINES, 4.dp, Cinzel, Plex, 26,
        night(0xFFE3C27D, 0xFF121B29, 0xFF1A273B, 0xFF263852, 0xFFF1F0EA, 0xFFCBD2DC, 0xFF3E5678),
        dark = true,
    ),
    CRAIE(
        "Ardoise craie", "Tableau d'auberge et croquis blancs", ListLayout.GRID, 2.dp, IndieFlower, Nunito, 32,
        night(0xFFF2D08A, 0xFF23211F, 0xFF302D2A, 0xFF423E3A, 0xFFF5F0E6, 0xFFD4CCC0, 0xFF5E5851),
        dark = true,
    ),
}

private fun night(primary: Long, background: Long, card: Long, tint: Long, text: Long, muted: Long, line: Long) =
    darkColorScheme(
        primary = Color(primary), onPrimary = Color(background),
        background = Color(background), onBackground = Color(text),
        surface = Color(background), onSurface = Color(text),
        surfaceContainerLow = Color(card), surfaceContainer = Color(card),
        surfaceContainerHigh = Color(card), surfaceContainerHighest = Color(tint),
        surfaceVariant = Color(tint), onSurfaceVariant = Color(muted),
        secondaryContainer = Color(tint), onSecondaryContainer = Color(text),
        outline = Color(muted), outlineVariant = Color(line),
    )

private fun light(primary: Long, background: Long, card: Long, tint: Long, text: Long, muted: Long, line: Long) =
    lightColorScheme(
        primary = Color(primary), onPrimary = Color.White,
        background = Color(background), onBackground = Color(text),
        surface = Color(background), onSurface = Color(text),
        surfaceContainerLow = Color(card), surfaceContainer = Color(card),
        surfaceContainerHigh = Color(card), surfaceContainerHighest = Color(tint),
        surfaceVariant = Color(tint), onSurfaceVariant = Color(muted),
        secondaryContainer = Color(tint), onSecondaryContainer = Color(text),
        outline = Color(muted), outlineVariant = Color(line),
    )

val LocalStyle = staticCompositionLocalOf { AppStyle.CARNET }

@Composable
fun AppTheme(style: AppStyle, content: @Composable () -> Unit) {
    val base = Typography()
    fun TextStyle.body() = copy(fontFamily = style.body)
    MaterialTheme(
        colorScheme = style.colors,
        shapes = Shapes(
            small = RoundedCornerShape(style.corner / 2),
            medium = RoundedCornerShape(style.corner),
            large = RoundedCornerShape(style.corner),
        ),
        typography = base.copy(
            headlineMedium = TextStyle(
                fontFamily = style.display, fontWeight = FontWeight.Bold,
                fontSize = style.displaySize.sp, lineHeight = (style.displaySize * 1.15).sp,
            ),
            titleLarge = base.titleLarge.copy(fontFamily = style.display, fontWeight = FontWeight.Bold),
            titleMedium = base.titleMedium.body().copy(fontWeight = FontWeight.SemiBold),
            titleSmall = base.titleSmall.body().copy(fontWeight = FontWeight.SemiBold),
            bodyLarge = base.bodyLarge.body(), bodyMedium = base.bodyMedium.body(), bodySmall = base.bodySmall.body(),
            labelLarge = base.labelLarge.body(), labelMedium = base.labelMedium.body(), labelSmall = base.labelSmall.body(),
        ),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalStyle provides style, content = content)
    }
}
