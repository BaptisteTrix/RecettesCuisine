/**
 * Reçoit les recettes de l'application et les range dans le bon dossier du Drive.
 * À coller dans https://script.google.com puis à déployer en « Application Web »
 * (exécuter en tant que : moi ; accès : tout le monde). Le lien obtenu va dans SEND_LINK (app/build.gradle.kts).
 * Avec ce lien et l'identifiant d'un des dossiers, on peut ajouter des PDF, mais ni lire, ni modifier, ni supprimer.
 * Ne pas publier l'identifiant du dossier.
 */
const DOSSIERS = ['IDENTIFIANT_DU_DOSSIER'];

function doGet() {
  DOSSIERS.forEach(id => DriveApp.getFolderById(id).getName());
  return repondre({ application: 'recettes' });
}

function doPost(e) {
  const verrou = LockService.getScriptLock();
  try {
    verrou.waitLock(30000);
    const envoi = JSON.parse(e.postData.contents);
    const dossier = DriveApp.getFolderById(envoi.dossier);
    if (!autorise(dossier)) return repondre({ erreur: 'Ce dossier ne fait pas partie des recettes.' });

    // Un envoi répété après une coupure ne crée pas de doublon.
    const memes = dossier.getFilesByName(envoi.nom);
    while (memes.hasNext()) {
      const fichier = memes.next();
      if (fichier.getDescription() === envoi.cle) return repondre({ id: fichier.getId() });
    }

    const octets = Utilities.base64Decode(envoi.contenu);
    if (String.fromCharCode(octets[0], octets[1], octets[2], octets[3]) !== '%PDF') {
      return repondre({ erreur: 'Seuls les PDF sont acceptés.' });
    }
    const cree = dossier.createFile(Utilities.newBlob(octets, 'application/pdf', envoi.nom));
    cree.setDescription(envoi.cle);
    return repondre({ id: cree.getId() });
  } catch (err) {
    return repondre({ erreur: 'Google Drive a refusé : ' + err.message });
  } finally {
    verrou.releaseLock();
  }
}

/** Le dossier est l'un des dossiers de recettes, ou se trouve dedans. */
function autorise(dossier) {
  let niveau = [dossier];
  for (let i = 0; i < 10 && niveau.length; i++) {
    if (niveau.some(d => DOSSIERS.includes(d.getId()))) return true;
    const parents = [];
    niveau.forEach(d => { const p = d.getParents(); while (p.hasNext()) parents.push(p.next()); });
    niveau = parents;
  }
  return false;
}

function repondre(objet) {
  return ContentService.createTextOutput(JSON.stringify(objet)).setMimeType(ContentService.MimeType.JSON);
}
