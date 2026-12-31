# Nos recettes

Application Android qui regroupe les recettes d'un ou plusieurs dossiers Google Drive partagés par lien.

- **Installer** : [télécharger la dernière version](https://github.com/BaptisteTrix/RecettesCuisine/releases/latest/download/NosRecettes.apk), l'ouvrir sur le téléphone, puis coller le lien du dossier Drive au premier lancement.
- Toucher une recette ouvre le fichier d'origine (photo, PDF, Word…). Un fichier déjà ouvert reste lisible hors connexion, sauf les formats affichés par l'aperçu web de Drive (ODT).
- Recherche, tri, filtre par dossier, favoris, onze styles, affichage en liste ou en grille.
- Bouton d'actualisation pour récupérer les nouveaux fichiers du Drive.
- Ajout d'une recette (texte et/ou photos, gardées telles quelles ou converties en texte sur le téléphone), enregistrée en PDF puis envoyée dans le Drive : directement dans le dossier de sa catégorie si `drive/envoi.gs` est installé, sinon par l'application Google Drive.
- Photo du plat : la demande est copiée et Gemini s'ouvre ; l'image obtenue peut devenir la vignette de la recette.
- Réglages → *Rechercher une mise à jour*.

## Compilation

Chaque modification poussée sur `main` ou `claude/**` est testée, compilée et publiée par GitHub Actions (`.github/workflows/android.yml`). En local : `./gradlew :app:assembleRelease`.

La liste vient de la page `embeddedfolderview` de Drive, qui ne demande ni compte ni clé, mais que Google ne documente pas.

La clé de signature (`signing/`) est publique, comme ce dépôt : n'installez que les APK publiés dans les Releases ci-dessus. La remplacer obligerait à désinstaller l'application.
