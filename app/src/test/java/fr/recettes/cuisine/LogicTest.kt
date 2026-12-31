package fr.recettes.cuisine

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LogicTest {
    private fun entry(link: String, name: String, mime: String, date: String) =
        """<div class="flip-entry" id="x"><div><a href="$link"><img src="https://x.com/16/type/$mime"/>
           <div class="flip-entry-title">$name</div></a></div><div class="flip-entry-last-modified"><div>$date</div></div></div>"""

    private fun page(vararg entries: String) = "<title>Racine</title><div class=\"flip-entries\">${entries.joinToString("")}</div>"

    private val pages = mapOf(
        "root" to page(
            entry("https://drive.google.com/drive/folders/sweet", "Desserts", "application/vnd.google-apps.folder", "1/2/21"),
            entry("https://drive.google.com/file/d/f0/view", "Notes.pdf", "application/pdf", "1/2/21"),
        ),
        "sweet" to page(
            entry("https://drive.google.com/file/d/f1/view?usp=x", "Cr&#39;me &amp; b&#339;uf.docx", "application/msword", "11/14/21"),
            entry("https://drive.google.com/drive/folders/old", "Archives", "application/vnd.google-apps.folder", "Aug 29"),
        ),
        "old" to page(entry("https://docs.google.com/document/d/f2/edit", "Tarte", "application/vnd.google-apps.document", "3:59 am")),
    )

    @Test fun parcourt_les_sous_dossiers_sans_doublon() {
        val folders = HashMap<String, String>()
        val list = Drive.load(listOf("root", "sweet"), folders) { pages.getValue(it) }
        assertEquals("root", folders["Racine"])
        assertEquals("sweet", folders["Desserts"])
        assertTrue("les sous-dossiers ne sont pas des catégories", "Archives" !in folders)
        assertEquals(listOf("f1", "f2", "f0"), list.map { it.id })
        assertEquals("Cr'me & bœuf", list[0].title)
        assertEquals("Desserts", list[1].category)
        assertEquals("Desserts / Archives", list[1].path)
        assertEquals("Racine", list[2].category)
        assertTrue(list[1].downloadUrl!!.endsWith("format=pdf"))
    }

    @Test fun une_page_de_connexion_est_une_erreur() {
        assertThrows(IOException::class.java) { Drive.load(listOf("a")) { "<html>Sign in</html>" } }
    }

    @Test fun lit_les_dates_de_drive() {
        val today = LocalDate.of(2026, 3, 10)
        assertEquals(LocalDate.of(2021, 11, 14), Drive.date("11/14/21", today))
        assertEquals(LocalDate.of(2026, 2, 3), Drive.date("Feb 3", today))
        assertEquals(LocalDate.of(2025, 12, 3), Drive.date("Dec 3", today))
        assertEquals(today, Drive.date("3:59 am", today))
    }

    @Test fun reconnait_les_liens_colles() {
        val a = "1".repeat(33)
        val b = "2".repeat(33)
        assertEquals(
            listOf(a, b),
            Drive.folderIds("https://drive.google.com/drive/folders/$a?usp=sharing \n https://drive.google.com/drive/u/0/folders/$b"),
        )
        assertTrue(Drive.folderIds("bonjour").isEmpty())
    }

    private fun recipe(id: String, name: String, cat: String, day: Long) = Recipe(id, name, cat, cat, "application/pdf", day)
    private val all = listOf(
        recipe("1", "Tarte.pdf", "Desserts", 3), recipe("2", "Bœuf carottes.pdf", "Plats", 1),
        recipe("3", "Éclairs.pdf", "Desserts", 2), recipe("4", "Zeste.pdf", "Desserts", 4),
    )

    private fun select(q: String = "", c: String? = null, fav: Boolean = false, s: Sort = Sort.NAME) =
        selectRecipes(all, q, c, fav, setOf("2", "3"), mapOf("4" to 9L), s).map { it.id }

    @Test fun cherche_filtre_et_trie() {
        assertEquals(listOf("2", "3", "1", "4"), select())
        assertEquals(listOf("4", "1", "3", "2"), select(s = Sort.NAME_DESC))
        assertEquals(listOf("4", "1", "3", "2"), select(s = Sort.NEWEST))
        assertEquals("4", select(s = Sort.OPENED).first())
        assertEquals(listOf("2"), select("CAROTTE boeuf"))
        assertEquals(listOf("3"), select("eclair"))
        assertEquals(listOf("3"), select(c = "Desserts", fav = true))
    }

    /** Contre le vrai Drive : RECETTES_LIEN=<lien du dossier>. */
    @Test fun lit_le_vrai_drive() {
        val link = System.getenv("RECETTES_LIEN")
        org.junit.Assume.assumeNotNull(link)
        val list = Drive.load(Drive.folderIds(link!!))
        println("REEL ${list.size} " + list.groupingBy { it.category to it.kindLabel }.eachCount())
        println("SANS_TELECHARGEMENT " + list.filter { it.downloadUrl == null }.map { it.name })
        assertTrue(list.isNotEmpty())
        val word = list.first { it.name.endsWith(".docx") }
        val file = java.io.File.createTempFile("recette", "")
        Drive.download(word.downloadUrl!!, file)
        assertEquals("%PDF", file.readText(Charsets.ISO_8859_1).take(4))
    }

    @Test fun seule_une_recette_envoyee_puis_apparue_est_remplacee() {
        val mine = LocalRecipe("local-1", "Crème brûlée", "Desserts", steps = "x", sent = true)
        val twin = recipe("ancien", "Crème brûlée.pdf", "Desserts", 1)
        val new = recipe("nouveau", "Crème brûlée.pdf", "Desserts", 2)
        assertEquals(mapOf("local-1" to "nouveau"), arrivedInDrive(listOf(mine), listOf(twin), listOf(twin, new)))
        assertTrue(arrivedInDrive(listOf(mine), listOf(twin), listOf(twin)).isEmpty())
        assertTrue(arrivedInDrive(listOf(mine.copy(sent = false)), listOf(twin), listOf(twin, new)).isEmpty())
        assertEquals("Porc - ananas.pdf", mine.copy(title = " Porc /: ananas? ".replace("/: ", "- ").trim(' ', '?')).fileName)
        assertEquals("a-b.pdf", mine.copy(title = "a/b").fileName)
    }

    @Test fun le_texte_d_une_fiche_est_range_dans_les_bonnes_cases() {
        val r = LocalRecipe("local-1", asText = true).withPaperText(listOf(
            "TARTE AUX POMMES", "Ingrédients pour 6 personnes :", "- 4 pommes", "200 g de farine", "un peu de sel",
            "Préparation :", "Éplucher les pommes et les", "couper en lamelles.", "Cuire 30 min à 180 °C.",
        ))
        assertEquals("Tarte aux pommes", r.title)
        assertEquals("Pour 6 personnes\n4 pommes\n200 g de farine\nun peu de sel", r.ingredients)
        assertEquals("Éplucher les pommes et les couper en lamelles.\nCuire 30 min à 180 °C.", r.steps)

        // Sans titres de parties, et sans écraser ce qui est déjà écrit.
        val s = LocalRecipe("local-2", "Crêpes", steps = "Déjà écrit.").withPaperText(
            listOf("CRÊPES", "3 oeufs", "1/2 l de lait", "1. Mélanger.", "2. Cuire."))
        assertEquals("Crêpes", s.title)
        assertEquals("3 oeufs\n1/2 l de lait", s.ingredients)
        assertEquals("Déjà écrit.\n1. Mélanger.\n2. Cuire.", s.steps)
        assertEquals(s, LocalRecipe.fromJson(s.toJson()))
        assertTrue(!LocalRecipe("a", photos = listOf("p"), asText = true).hasContent)
        assertTrue(LocalRecipe("a", photos = listOf("p")).hasContent)
    }

    @Test fun trouve_la_vraie_derniere_version() {
        org.junit.Assume.assumeNotNull(System.getenv("RECETTES_LIEN"))
        val update = Updater.check(current = 1)!!
        println("Dernière version : $update")
        val c = Drive.open(update.apkUrl)
        assertTrue(c.contentLengthLong > 1_000_000)
        c.disconnect()
        assertNull(Updater.check(current = update.build))
    }

    /** Faux service d'envoi : comme Google, il répond au POST par une redirection. */
    private fun fakeService(answer: String, use: (link: String, requests: List<String>) -> Unit) {
        val requests = java.util.Collections.synchronizedList(ArrayList<String>())
        java.net.ServerSocket(0).use { server ->
            Thread {
                runCatching {
                    while (true) server.accept().use { s ->
                        val input = s.getInputStream()
                        val head = StringBuilder()
                        while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
                        val size = Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                        requests += head.lines().first() + "\n" + String(input.readNBytes(size))
                        val body = answer.toByteArray()
                        s.getOutputStream().write(
                            if (head.startsWith("POST")) "HTTP/1.1 302 Found\r\nLocation: /reponse\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
                            else "HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray() + body
                        )
                    }
                }
            }.apply { isDaemon = true }.start()
            use("http://localhost:${server.localPort}/exec", requests)
        }
    }

    @Test fun envoie_dans_le_dossier_demande() {
        val file = java.io.File(java.nio.file.Files.createTempDirectory("envoi").toFile(), "Crème brûlée.pdf").apply { writeText("%PDF-1") }
        fakeService("""{"id":"nouveau"}""") { link, requests ->
            assertEquals("nouveau", Uploader.send(link, "dossier-desserts", "local-1", file))
            assertEquals("GET /reponse HTTP/1.1", requests[1].lines().first())
            val sent = org.json.JSONObject(requests[0].substringAfter("\n"))
            assertEquals("dossier-desserts", sent.getString("dossier"))
            assertEquals("Crème brûlée.pdf", sent.getString("nom"))
            assertEquals("%PDF-1", String(java.util.Base64.getDecoder().decode(sent.getString("contenu"))))
            Uploader.send(link, "dossier-desserts", "local-1", file)
            assertEquals("un renvoi porte la même clé", sent.getString("cle"), org.json.JSONObject(requests[2].substringAfter("\n")).getString("cle"))
        }
        fakeService("""{"erreur":"Refusé"}""") { link, _ ->
            assertEquals("Refusé", assertThrows(IOException::class.java) { Uploader.send(link, "d", "local-1", file) }.message)
        }
        fakeService("<html>Connexion</html>") { link, _ -> assertThrows(IOException::class.java) { Uploader.send(link, "d", "local-1", file) } }
    }

    /** Contre le vrai programme, avec un dossier inconnu : rien n'est créé. */
    @Test fun le_vrai_service_refuse_un_dossier_inconnu() {
        org.junit.Assume.assumeNotNull(System.getenv("RECETTES_LIEN"))
        val file = java.io.File.createTempFile("essai", ".pdf").apply { writeText("%PDF-1") }
        val e = assertThrows(IOException::class.java) { Uploader.send(BuildConfig.SEND_LINK, "inexistant", "local-1", file) }
        assertTrue(e.message, "Google Drive a refusé" in e.message!!)
    }

    @Test fun un_envoi_direct_est_reconnu_par_son_identifiant() {
        val mine = LocalRecipe("local-1", "Flan", "Desserts", steps = "x", sent = true, driveId = "new")
        val renamed = recipe("new", "Autre nom.pdf", "Desserts", 1)
        assertEquals(mapOf("local-1" to "new"), arrivedInDrive(listOf(mine), listOf(renamed), listOf(renamed)))
        assertTrue(arrivedInDrive(listOf(mine), emptyList(), listOf(recipe("autre", "Flan.pdf", "Desserts", 1))).isEmpty())
        assertEquals(mine, LocalRecipe.fromJson(mine.toJson()))
    }

    @Test fun annonce_les_nouveaux_fichiers() {
        assertEquals("Aucune nouvelle recette dans le Drive.", newFilesMessage(all, all.drop(1)))
        assertEquals("Nouvelle recette ajoutée : Zeste", newFilesMessage(all.take(3), all))
        assertEquals("4 nouvelles recettes ajoutées.", newFilesMessage(emptyList(), all))
    }

    @Test fun lit_la_derniere_version_github() {
        assertEquals(
            Update(12, "1.12", "https://github.com/a/b/releases/download/v1.12/NosRecettes.apk"),
            Updater.parse("https://github.com/a/b/releases/tag/v1.12"),
        )
        assertNull(Updater.parse("https://github.com/a/b/releases"))
    }
}
