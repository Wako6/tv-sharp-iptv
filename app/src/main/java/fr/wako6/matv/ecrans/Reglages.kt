package fr.wako6.matv.ecrans

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.wako6.matv.donnees.LangueAudio
import fr.wako6.matv.donnees.Memoire
import fr.wako6.matv.donnees.Ouverture
import fr.wako6.matv.donnees.Preferences
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.SousTitres
import fr.wako6.matv.ui.Bouton
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.GrandTitre
import fr.wako6.matv.ui.Icone
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Pictogramme
import fr.wako6.matv.ui.Puce
import fr.wako6.matv.ui.Texte
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Les parties des réglages, dans l'ordre de la colonne de gauche. */
private enum class Partie(val icone: Icone, val libelle: String) {
    GENERAL(Icone.ACCUEIL, "Général"),
    SOURCE(Icone.DIRECT, "Sources IPTV"),
    LECTURE(Icone.LECTURE, "Lecture"),
    STOCKAGE(Icone.EPISODES, "Stockage et cache"),
    A_PROPOS(Icone.INFOS, "À propos"),
}

/**
 * Les réglages : les parties à gauche, celle que l'on survole à droite. Droite entre dans la partie,
 * Gauche revient à la colonne. Sans source enregistrée, on arrive directement sur la saisie de la première.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Suppress("DEPRECATION")
@Composable
fun EcranReglages() {
    var partie by remember { mutableStateOf(if (Session.acces.complet) Partie.GENERAL else Partie.SOURCE) }
    val versPartie = remember { FocusRequester() }
    // Le premier réglage de la partie affichée : c'est là qu'on arrive en y entrant, quelle que soit la
    // hauteur de son nom dans la colonne.
    val versPremier = remember { FocusRequester() }
    val premier = Modifier.focusRequester(versPremier)
    LaunchedEffect(Unit) { prendreSelection(if (Session.acces.complet) versPartie else versPremier) }

    Column(Modifier.fillMaxSize().padding(start = Marges.contenu, end = 28.dp, top = 12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            GrandTitre("Réglages", taille = 34.sp)
            Spacer(Modifier.weight(1f))
            Heure()
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxSize()) {
            // En revenant de la partie affichée, on retombe sur son nom.
            Column(
                Modifier.width(214.dp).fillMaxHeight().focusRestorer(versPartie).focusGroup(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (entree in Partie.entries) {
                    EntreeDePartie(entree, entree == partie, if (entree == partie) Modifier.focusRequester(versPartie) else Modifier) { partie = entree }
                }
            }
            Spacer(Modifier.width(22.dp))
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    // Droite, depuis la colonne, mène au premier réglage de la partie (« À propos » n'en a aucun).
                    // Seulement Droite : une sélection demandée par l'écran lui-même, comme celle d'un champ
                    // que l'on ouvre, ne doit pas être détournée vers ce premier réglage.
                    .focusProperties {
                        enter = { if (it == FocusDirection.Right && partie != Partie.A_PROPOS) versPremier else FocusRequester.Default }
                    }
                    .focusGroup(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CompositionLocalProvider(VersLaPartie provides versPartie) {
                    key(partie) {
                        when (partie) {
                            Partie.GENERAL -> General(premier)
                            Partie.SOURCE -> PartieSources(versPremier)
                            Partie.LECTURE -> Lecture(premier)
                            Partie.STOCKAGE -> Stockage(versPremier)
                            Partie.A_PROPOS -> APropos()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntreeDePartie(entree: Partie, active: Boolean, modifier: Modifier, onSelection: () -> Unit) {
    var choisi by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .onFocusChanged {
                if (it.isFocused && !choisi) onSelection()
                choisi = it.isFocused
            }
            .clip(RoundedCornerShape(10.dp))
            .background(if (choisi) Couleurs.focus else if (active) Couleurs.surfaceHaute else Couleurs.surface)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onSelection)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val couleur = if (choisi) Couleurs.surFocus else if (active) Couleurs.accent else Couleurs.texte
        Pictogramme(entree.icone, taille = 17.dp, couleur = couleur)
        Spacer(Modifier.width(10.dp))
        Texte(entree.libelle, taille = 14.sp, gras = choisi || active, couleur = if (choisi) Couleurs.surFocus else if (active) Couleurs.titre else Couleurs.texte)
    }
}

/** Le nom de la partie affichée, dans la colonne de gauche : c'est là que Gauche ramène depuis un réglage. */
private val VersLaPartie = staticCompositionLocalOf<FocusRequester?> { null }

/** Une ligne de réglage : ce qu'elle règle à gauche, en deux mots et une phrase ; les choix à droite. */
@OptIn(ExperimentalComposeUiApi::class)
@Suppress("DEPRECATION")
@Composable
internal fun Reglage(titre: String, detail: String? = null, choix: @Composable RowScope.() -> Unit = {}) {
    val versLaPartie = VersLaPartie.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Couleurs.surface).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Texte(titre, taille = 15.sp, gras = true)
            if (detail != null) {
                Spacer(Modifier.height(2.dp))
                Texte(detail, taille = 12.sp, couleur = Couleurs.texteDoux, lignes = 2)
            }
        }
        Spacer(Modifier.width(14.dp))
        // Les lignes n'ont pas toutes la même largeur de choix : sans cela, Gauche depuis le premier choix
        // d'une ligne sauterait dans une ligne voisine au lieu de revenir à la colonne.
        Row(
            Modifier
                .focusProperties { exit = { if (it == FocusDirection.Left && versLaPartie != null) versLaPartie else FocusRequester.Default } }
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = choix,
        )
    }
}

/** Un choix parmi d'autres. Celui qui vaut porte une coche : sous la sélection, toutes les pastilles sont blanches. */
@Composable
private fun Choix(libelle: String, actif: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Puce(if (actif) "✓  $libelle" else libelle, active = actif, modifier = modifier, onClick = onClick)
}

@Composable
private fun General(premier: Modifier) {
    val contexte = LocalContext.current
    Reglage("À l'ouverture", "L'écran sur lequel l'application démarre. Retour ramène toujours à l'accueil.") {
        for (choix in Ouverture.entries) {
            Choix(choix.libelle, Preferences.ouverture == choix, if (choix.ordinal == 0) premier else Modifier) { Preferences.choisir(contexte, choix) }
        }
    }
}

@Composable
private fun Lecture(premier: Modifier) {
    val contexte = LocalContext.current
    Reglage("Épisode suivant", "À la fin d'un épisode, lancer le suivant sans rien demander.") {
        Choix("Automatique", Preferences.enchainer, premier) { Preferences.choisirEnchainement(contexte, true) }
        Choix("À la main", !Preferences.enchainer) { Preferences.choisirEnchainement(contexte, false) }
    }
    Reglage("Langue audio", "La piste choisie quand un titre en a plusieurs. Elle se change aussi pendant la lecture.") {
        for (choix in LangueAudio.entries) {
            Choix(choix.libelle, Preferences.audio == choix) { Preferences.choisir(contexte, choix) }
        }
    }
    Reglage("Sous-titres", "« Selon le titre » ne montre que ceux qu'il impose, comme la traduction d'un passage.") {
        for (choix in SousTitres.entries) {
            Choix(choix.libelle, Preferences.sousTitres == choix) { Preferences.choisir(contexte, choix) }
        }
    }
}

private fun taille(octets: Long): String =
    if (octets >= 1_000_000) "%.1f Mo".format(Locale.FRANCE, octets / 1_000_000.0) else "${(octets / 1000).coerceAtLeast(1)} ko"

@Composable
private fun Stockage(versPremier: FocusRequester) {
    val contexte = LocalContext.current
    val premier = Modifier.focusRequester(versPremier)
    // Un bouton qui a servi peut disparaître (plus rien à effacer) : la sélection repart alors du premier.
    var recentrer by remember { mutableIntStateOf(0) }
    LaunchedEffect(recentrer) { if (recentrer > 0) prendreSelection(versPremier) }
    var tic by remember { mutableIntStateOf(0) }                    // augmente après une action, pour relire l'état
    var aConfirmer by remember { mutableStateOf<String?>(null) }    // l'effacement demandé une première fois
    val enCours = Session.preparationEnCours
    val catalogue = remember(tic, enCours) { Session.catalogueGarde() }
    val reprises = remember(tic) { Memoire.reprises(contexte).size }
    val gardes = remember(tic) { Memoire.liste(contexte).size }

    // Le premier bouton de la partie n'est pas toujours le même : il dépend de ce qu'il y a à faire.
    val miseAJour = Session.acces.complet
    val effacable = catalogue != null && !enCours
    val tete = if (miseAJour) "maj" else if (effacable) "catalogue" else "historique"

    // Un effacement se demande deux fois : le bouton change de nom entre les deux.
    @Composable
    fun Effacer(nom: String, libelle: String, agir: () -> Unit) {
        Bouton(if (aConfirmer == nom) "Confirmer" else libelle, modifier = if (tete == nom) premier else Modifier, onClick = {
            if (aConfirmer == nom) {
                agir()
                aConfirmer = null
                tic++
                recentrer++
            } else {
                aConfirmer = nom
            }
        })
    }

    Reglage(
        "Catalogue de la recherche",
        when {
            enCours -> "Lecture chez le fournisseur en cours… Elle continue si vous quittez cet écran."
            catalogue == null -> "Pas encore gardé : il sera lu au premier passage sur la recherche."
            else -> "Gardé le ${SimpleDateFormat("d MMMM 'à' HH:mm", Locale.FRANCE).format(Date(catalogue.first))}  ·  ${taille(catalogue.second)}. " +
                "Remis à jour tout seul après douze heures."
        },
    ) {
        if (miseAJour) {
            // Le bouton reste en place pendant la lecture : la sélection est dessus.
            Bouton(if (enCours) "Lecture en cours…" else "Mettre à jour", modifier = premier, onClick = {
                aConfirmer = null
                if (!enCours) Session.preparerRecherche(forcer = true)
            })
        }
        if (effacable) Effacer("catalogue", "Effacer") { Session.oublierCatalogue() }
    }
    // L'historique et la liste sont ceux du profil qui regarde, chez la source qui sert.
    val deQui = if (Session.profils.size > 1) " de ${Session.profil.nom}" else ""
    Reglage(
        "Historique de lecture$deQui",
        if (reprises == 0) "Positions de reprise, titres vus et rangée « Reprendre la lecture »."
        else "$reprises titre${if (reprises > 1) "s" else ""} à reprendre, positions de reprise et titres vus.",
    ) {
        Effacer("historique", "Effacer") { Memoire.effacerHistorique(contexte) }
    }
    Reglage("Ma liste$deQui", if (gardes == 0) "Votre liste est vide." else "$gardes titre${if (gardes > 1) "s" else ""} gardé${if (gardes > 1) "s" else ""}.") {
        if (gardes > 0) Effacer("liste", "Vider") { Memoire.viderListe(contexte) }
    }
}

@Composable
private fun APropos() {
    val contexte = LocalContext.current
    val version = remember {
        runCatching { contexte.packageManager.getPackageInfo(contexte.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Reglage("Orbit", "Application personnelle pour la télé : chaînes, films et séries d'un fournisseur IPTV.") {
        Texte("Version $version", taille = 14.sp, couleur = Couleurs.accent, gras = true)
    }
    Reglage("Cette télé", "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}") {
        Texte("Android ${Build.VERSION.RELEASE}", taille = 14.sp)
    }
    Reglage("Vos données", "Les sources, les profils, l'historique, « Ma liste » et le catalogue restent sur cette télé, dans le stockage privé de l'application.")
}
