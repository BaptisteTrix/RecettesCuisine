package fr.recettes.cuisine

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

/** Lit les lignes d'une photo, sur le téléphone (le modèle est inclus dans l'application). Appel bloquant. */
fun readLines(context: Context, photo: File): List<String> =
    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { reader ->
        Tasks.await(reader.process(InputImage.fromFilePath(context, Uri.fromFile(photo))))
            .textBlocks.flatMap { block -> block.lines.map { it.text } }
    }

private val INGREDIENTS = Regex("^(?:les )?ingredients?\\b(.*)$")
private val STEPS = Regex("^(?:la |les )?(?:preparation|realisation|recette|etapes?|instructions?|methode|deroulement|progression)\\b[\\s:.\\-]*$")
private val BULLET = Regex("^[-–—•·*]\\s*")
private val NUMBERED = Regex("^\\d{1,2}\\s?[.)°]\\s+.*")
private val QUANTITY = Regex("^[\\d½¼¾⅓⅔].*")

/** Répartit les lignes lues entre nom, ingrédients et préparation. Aucune ligne n'est perdue. */
fun LocalRecipe.withPaperText(read: List<String>): LocalRecipe {
    val lines = read.map { it.trim() }.filterTo(ArrayList()) { it.isNotEmpty() }
    fun isIngredient(l: String) = l.length < 60 && !NUMBERED.matches(l) && (BULLET.containsMatchIn(l) || QUANTITY.matches(l))
    fun isHeader(l: String) = normalize(l).let { INGREDIENTS.matches(it) || STEPS.matches(it) }

    var name = title
    val first = lines.firstOrNull()
    if (first != null && !isHeader(first)) {
        if (title.isBlank() && lines.size > 1 && first.length <= 60 && first.any(Char::isLetter) && !isIngredient(first)) {
            name = first.lowercase().replaceFirstChar(Char::titlecase)
            lines.removeAt(0)
        } else if (normalize(first) == normalize(title)) lines.removeAt(0)
    }

    val found = ArrayList<String>()
    val method = StringBuilder()
    var section: ArrayList<String>? = null
    var inSteps = false
    for (line in lines) {
        val plain = normalize(line)
        val header = INGREDIENTS.find(plain)
        when {
            header != null && line.length < 60 -> {
                section = found
                inSteps = false
                // « Ingrédients pour 4 personnes : » garde le nombre de personnes.
                line.substringAfter(' ', "").trim(' ', ':', '(', ')', '.').takeIf { it.any(Char::isLetterOrDigit) }
                    ?.let { found += it.replaceFirstChar(Char::titlecase) }
            }
            STEPS.matches(plain) -> { inSteps = true; section = null }
            section != null || (!inSteps && isIngredient(line)) -> found += line.replace(BULLET, "")
            else -> {
                // Recolle les phrases coupées par la largeur du papier.
                val newParagraph = method.isEmpty() || method.last() in ".!?:" || NUMBERED.matches(line) || BULLET.containsMatchIn(line)
                if (method.endsWith("-") && line.first().isLowerCase()) method.setLength(method.length - 1)
                else if (method.isNotEmpty()) method.append(if (newParagraph) '\n' else ' ')
                method.append(line)
            }
        }
    }
    fun join(old: String, new: String) = listOf(old.trimEnd(), new).filter { it.isNotBlank() }.joinToString("\n")
    return copy(title = name, ingredients = join(ingredients, found.joinToString("\n")), steps = join(steps, method.toString()))
}
