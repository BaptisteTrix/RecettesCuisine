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
private val Grotesk = FontFamily(Font(R.font.grotesk_bold, FontWeight.Bold))
private val DmSerif = FontFamily(Font(R.font.dmserif, FontWeight.Bold))
private val LoraTitle = FontFamily(Font(R.font.lora_bold, FontWeight.Bold))
private val Bricolage = FontFamily(Font(R.font.bricolage_bold, FontWeight.Bold))
private val Merriweather = FontFamily(Font(R.font.merriweather_bold, FontWeight.Bold))
private val EbGaramond = FontFamily(Font(R.font.ebgaramond_bold, FontWeight.Bold))
private val Jakarta = FontFamily(Font(R.font.jakarta), Font(R.font.jakarta_bold, FontWeight.SemiBold))
private val SourceSans = FontFamily(Font(R.font.source), Font(R.font.source_bold, FontWeight.SemiBold))
private val Plex = FontFamily(Font(R.font.plex), Font(R.font.plex_bold, FontWeight.SemiBold))
private val WorkSans = FontFamily(Font(R.font.work), Font(R.font.work_bold, FontWeight.SemiBold))
private val Karla = FontFamily(Font(R.font.karla), Font(R.font.karla_bold, FontWeight.SemiBold))
private val DmSans = FontFamily(Font(R.font.dmsans), Font(R.font.dmsans_bold, FontWeight.SemiBold))
private val OpenSans = FontFamily(Font(R.font.opensans), Font(R.font.opensans_bold, FontWeight.SemiBold))
private val Lato = FontFamily(Font(R.font.lato), Font(R.font.lato_bold, FontWeight.SemiBold))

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
    FAIENCE(
        "Faïence bleue", "Céramique méditerranéenne claire et ensoleillée", ListLayout.GRID, 16.dp, Fraunces, Jakarta, 28,
        light(0xFF155E75, 0xFFF4F8FA, 0xFFFFFFFF, 0xFFE0F2FE, 0xFF0F172A, 0xFF334155, 0xFFBAE6FD),
    ),
    SAFRAN(
        "Épices safran", "Chaleur orientale et fiches détaillées", ListLayout.CARDS, 24.dp, Cormorant, SourceSans, 34,
        light(0xFF9A3412, 0xFFFFFBEB, 0xFFFEF3C7, 0xFFFDE68A, 0xFF1C1917, 0xFF44403C, 0xFFD97706),
    ),
    FONDERIE(
        "Fonderie brute", "Métal sombre et grilles techniques", ListLayout.GRID, 0.dp, Grotesk, Plex, 28,
        night(0xFF67E8F9, 0xFF141619, 0xFF1E2227, 0xFF1A2E35, 0xFFF1F5F9, 0xFFCBD5E1, 0xFF475569),
        dark = true,
    ),
    PASTEL(
        "Pâtisserie pastel", "Douceur sucrée et cartes arrondies", ListLayout.GRID, 28.dp, DmSerif, Nunito, 31,
        light(0xFF6D28D9, 0xFFFAF5FF, 0xFFF3E8FF, 0xFFE9D5FF, 0xFF1E1B4B, 0xFF4C1D95, 0xFFC4B5FD),
    ),
    CACAO(
        "Cacao fumé", "Chocolat noir et menus compacts", ListLayout.LINES, 12.dp, Playfair, WorkSans, 30,
        night(0xFFFDBA74, 0xFF19110E, 0xFF261A15, 0xFF38241C, 0xFFFDF8F6, 0xFFE7D5CD, 0xFF5C4033),
        dark = true,
    ),
    BIO(
        "Marché bio", "Kraft naturel et lecture fluide", ListLayout.CARDS, 8.dp, LoraTitle, Karla, 29,
        light(0xFF166534, 0xFFF5F2EB, 0xFFEAE4D7, 0xFFDCFCE7, 0xFF1A2E22, 0xFF374151, 0xFFA8A29E),
    ),
    AGRUMES(
        "Agrumes pop", "Énergie citronnée et contrastes francs", ListLayout.LINES, 20.dp, Bricolage, DmSans, 30,
        light(0xFF1D4ED8, 0xFFFEFCE8, 0xFFFEF9C3, 0xFFDBEAFE, 0xFF111827, 0xFF374151, 0xFFCA8A04),
    ),
    NORDIQUE(
        "Nordique givré", "Glace minimaliste et aération scandinave", ListLayout.GRID, 6.dp, Merriweather, OpenSans, 27,
        light(0xFF0F4C81, 0xFFF8FAFC, 0xFFEDF2F7, 0xFFE2E8F0, 0xFF0F172A, 0xFF334155, 0xFFCBD5E1),
    ),
    CAVE(
        "Cave bordeaux", "Vin profond et accords chaleureux", ListLayout.CARDS, 18.dp, EbGaramond, Lato, 32,
        night(0xFFFCA5A5, 0xFF1E0B10, 0xFF2D1219, 0xFF451924, 0xFFFFF1F2, 0xFFE2C2C9, 0xFF7F1D1D),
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
