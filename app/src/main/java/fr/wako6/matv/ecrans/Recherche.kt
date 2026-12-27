package fr.wako6.matv.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.wako6.matv.Ecran
import fr.wako6.matv.donnees.Chaine
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Titre
import fr.wako6.matv.donnees.chercher
import fr.wako6.matv.donnees.cleDeRecherche
import fr.wako6.matv.ui.Bouton
import fr.wako6.matv.ui.Carte
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Defilement
import fr.wako6.matv.ui.GrandTitre
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.PageDefilante
import fr.wako6.matv.ui.Rangee
import fr.wako6.matv.ui.Texte
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val MAXIMUM = 30                  // résultats montrés par rangée
private const val LONGUEUR = 40                 // caractères que l'on peut taper
private val TOUCHES = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".chunked(6)
private val LARGEUR_CLAVIER = 270.dp

private class Resultats(val chaines: List<Chaine>, val films: List<Titre>, val series: List<Titre>) {
    val vide get() = chaines.isEmpty() && films.isEmpty() && series.isEmpty()

    fun contient(nom: String) =
        chaines.any { "CHAINE:${it.id}" == nom } || films.any { "FILMS:${it.id}" == nom } || series.any { "SERIES:${it.id}" == nom }
}

/**
 * La recherche : un clavier à gauche, les chaînes, les films et les séries trouvés à droite. On cherche
 * dans tout le catalogue, lu une fois au premier passage ; les résultats suivent la frappe.
 */
@Composable
fun EcranRecherche(ouvrir: (Ecran) -> Unit) {
    if (!Session.acces.complet) {
        Message(
            "Aucun compte n'est encore enregistré",
            bouton = "Ouvrir les réglages",
            detail = "Indiquez le compte de votre fournisseur pour chercher dans son catalogue.",
        ) { ouvrir(Ecran.Compte) }
        return
    }

    val contexte = LocalContext.current
    val portee = rememberCoroutineScope()
    var demande by remember { mutableStateOf(Session.recherche) }
    var resultats by remember { mutableStateOf<Resultats?>(null) }      // null : moins de deux caractères tapés
    var alerte by remember { mutableStateOf<String?>(null) }
    // De retour d'une fiche ou d'une chaîne : la sélection revient sur le résultat que l'on avait ouvert.
    val retour = remember { Session.retourRecherche }
    var aRendre by remember { mutableStateOf(retour != null) }
    val versClavier = remember { FocusRequester() }
    val versRetour = remember { FocusRequester() }
    var dansLeClavier by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        Session.preparerRecherche()
        if (retour == null) prendreSelection(versClavier)
    }

    val chaines = Session.indexChaines
    val films = Session.indexFilms
    val series = Session.indexSeries
    val cle = remember(demande) { cleDeRecherche(demande) }
    SideEffect { Session.recherche = demande }
    LaunchedEffect(cle, chaines, films, series) {
        if (cle.length < 2) {
            resultats = null
            return@LaunchedEffect
        }
        delay(200)      // on ne cherche pas à chaque lettre d'une frappe rapide
        resultats = withContext(Dispatchers.Default) {
            Resultats(chercher(chaines.orEmpty(), cle, MAXIMUM), chercher(films.orEmpty(), cle, MAXIMUM), chercher(series.orEmpty(), cle, MAXIMUM))
        }
    }
    LaunchedEffect(resultats) {
        val trouves = resultats
        if (aRendre && retour != null && trouves != null) {
            aRendre = false
            Session.retourRecherche = null
            prendreSelection(if (trouves.contient(retour)) versRetour else versClavier)
        }
    }

    fun taper(texte: String) {
        if (demande.length < LONGUEUR) demande = (demande + texte).trimStart()
        alerte = null
    }
    fun effacer() {
        demande = demande.dropLast(1)
        alerte = null
    }
    fun repere(nom: String): Modifier = if (nom == retour) Modifier.focusRequester(versRetour) else Modifier

    val ouvrirTitre = { genre: Genre, titre: Titre ->
        Session.connaitre(genre, titre)
        Session.retourRecherche = "${genre.name}:${titre.id}"
        ouvrir(Ecran.Fiche(genre, titre.categorie, titre.id))
    }
    // Le lecteur zappe dans un bouquet : celui de la chaîne est lu s'il ne l'a pas encore été.
    val ouvrirChaine: (Chaine) -> Unit = { chaine ->
        portee.launch {
            val bouquet = Session.chaines[chaine.categorie] ?: try {
                withContext(Dispatchers.IO) { Session.fournisseur().chaines(chaine.categorie) }.also { Session.chaines[chaine.categorie] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val rang = bouquet?.indexOfFirst { it.id == chaine.id } ?: -1
            if (rang < 0) {
                alerte = "Cette chaîne ne répond pas pour le moment"
            } else {
                Session.retenirPosition(contexte, chaine.categorie, chaine.id)
                Session.retourRecherche = "CHAINE:${chaine.id}"
                ouvrir(Ecran.Lecteur(chaine.categorie, rang))
            }
        }
    }

    Row(
        Modifier
            .fillMaxSize()
            // Un clavier branché sur la télé écrit directement, où que soit la sélection.
            .onPreviewKeyEvent { evenement ->
                val caractere = evenement.nativeKeyEvent.unicodeChar
                val frappe = caractere > 0 && (caractere.toChar().isLetterOrDigit() || caractere == ' '.code)
                val retrait = evenement.key == Key.Backspace || evenement.key == Key.Delete
                if (!frappe && !retrait) return@onPreviewKeyEvent false
                if (evenement.type == KeyEventType.KeyDown) {
                    // le résultat sélectionné peut disparaître avec la frappe : la sélection repasse d'abord au clavier
                    if (!dansLeClavier) runCatching { versClavier.requestFocus() }
                    if (retrait) effacer() else taper(caractere.toChar().uppercase())
                }
                true
            },
    ) {
        Column(
            Modifier
                .width(Marges.contenu + LARGEUR_CLAVIER + 24.dp)
                .fillMaxHeight()
                .onFocusChanged { dansLeClavier = it.hasFocus }
                .padding(start = Marges.contenu, top = 12.dp),
        ) {
            GrandTitre("Recherche", taille = 34.sp)
            Spacer(Modifier.height(10.dp))
            val forme = RoundedCornerShape(10.dp)
            Row(
                Modifier
                    .width(LARGEUR_CLAVIER)
                    .height(40.dp)
                    .clip(forme)
                    .background(Couleurs.surface)
                    .border(1.dp, Couleurs.trait, forme)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (demande.isEmpty()) {
                    Texte("Film, série ou chaîne", taille = 15.sp, couleur = Couleurs.texteDoux)
                } else {
                    Texte(demande, Modifier.weight(1f, fill = false), taille = 16.sp, gras = true)
                    Spacer(Modifier.width(2.dp))
                    Box(Modifier.width(2.dp).height(18.dp).background(Couleurs.accent))
                }
            }
            Spacer(Modifier.height(12.dp))
            Clavier(versClavier, ::taper, ::effacer) {
                demande = ""
                alerte = null
            }
            Spacer(Modifier.height(12.dp))
            EtatDuCatalogue()
        }

        Box(Modifier.weight(1f).fillMaxHeight()) {
            val trouves = resultats
            val complet = chaines != null && films != null && series != null
            when {
                trouves == null -> Message(
                    "Que cherchez-vous ?",
                    detail = "Tapez au moins deux lettres : le nom d'un film, d'une série ou d'une chaîne.",
                )
                trouves.vide && complet -> Message("Aucun résultat pour « ${demande.trim()} »", detail = "Essayez un autre mot, ou moins de lettres.")
                else -> PageDefilante(Modifier.padding(top = 14.dp)) { page ->
                    alerte?.let { Texte(it, Modifier.padding(start = Marges.contenu, bottom = 4.dp), taille = 14.sp, couleur = Couleurs.alerte) }
                    if (chaines == null) EnAttente("Chaînes") else RangeeDeChaines(trouves.chaines, retour, page, ::repere, ouvrirChaine)
                    if (films == null) EnAttente("Films") else RangeeDeTitres("Films", Genre.FILMS, trouves.films, retour, page, ::repere, ouvrirTitre)
                    if (series == null) EnAttente("Séries") else RangeeDeTitres("Séries", Genre.SERIES, trouves.series, retour, page, ::repere, ouvrirTitre)
                    Spacer(Modifier.height(28.dp))
                }
            }
            Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 28.dp)) { Heure() }
        }
    }
}

/** Les lettres et les chiffres, six par ligne ; dessous : espace, effacer un caractère, tout vider. */
@Composable
private fun Clavier(versPremiere: FocusRequester, taper: (String) -> Unit, effacer: () -> Unit, vider: () -> Unit) {
    // En revenant des résultats, on retombe sur la dernière touche utilisée.
    Column(Modifier.focusRestorer(versPremiere).focusGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((ligne, lettres) in TOUCHES.withIndex()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((rang, lettre) in lettres.withIndex()) {
                    Touche(
                        lettre.toString(),
                        Modifier.width(40.dp).then(if (ligne == 0 && rang == 0) Modifier.focusRequester(versPremiere) else Modifier),
                    ) { taper(lettre.toString()) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Touche("Espace", Modifier.width(86.dp)) { taper(" ") }
            Touche("Effacer", Modifier.width(86.dp), onClick = effacer)
            Touche("Vider", Modifier.width(86.dp), onClick = vider)
        }
    }
}

@Composable
private fun Touche(libelle: String, modifier: Modifier, onClick: () -> Unit) {
    var choisi by remember { mutableStateOf(false) }
    val forme = RoundedCornerShape(8.dp)
    Box(
        modifier
            .height(36.dp)
            .onFocusChanged { choisi = it.isFocused }
            .clip(forme)
            .background(if (choisi) Couleurs.focus else Couleurs.surface)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Texte(libelle, taille = if (libelle.length == 1) 16.sp else 13.sp, gras = true, couleur = if (choisi) Couleurs.surFocus else Couleurs.texte)
    }
}

/** Où en est la lecture du catalogue : ce qui manque encore, ou ce dans quoi l'on cherche. */
@Composable
private fun EtatDuCatalogue() {
    val chaines = Session.indexChaines
    val films = Session.indexFilms
    val series = Session.indexSeries
    val panne = Session.panneRecherche
    fun nombre(n: Int) = "%,d".format(Locale.FRANCE, n)
    val texte = when {
        chaines != null && films != null && series != null ->
            "${nombre(films.size)} films  ·  ${nombre(series.size)} séries  ·  ${nombre(chaines.size)} chaînes" +
                if (Session.majRecherche) "\nMise à jour du catalogue en cours…" else ""
        panne != null -> panne
        chaines == null -> "Lecture du catalogue : les chaînes…"
        films == null -> "Lecture du catalogue : les films…"
        else -> "Lecture du catalogue : les séries…"
    }
    Texte(texte, Modifier.width(LARGEUR_CLAVIER), taille = 12.sp, couleur = if (panne != null) Couleurs.alerte else Couleurs.texteDoux, lignes = 2)
    if (panne != null) {
        Spacer(Modifier.height(8.dp))
        Bouton("Réessayer", { Session.preparerRecherche() })
    }
}

/** Le nom de la chaîne, et son logo par-dessus quand il se charge. */
@Composable
private fun BoxScope.VignetteDeChaine(chaine: Chaine) {
    Texte(chaine.nom, Modifier.padding(horizontal = 8.dp), taille = 12.sp, gras = true, couleur = Couleurs.texteDoux, lignes = 2, centre = true)
    if (chaine.logo.isNotEmpty()) Logo(chaine.logo, Modifier.fillMaxSize())
}

/** Une partie du catalogue n'est pas encore lue : on le dit là où ses résultats viendront. */
@Composable
private fun EnAttente(partie: String) {
    Texte(
        if (Session.panneRecherche != null) "$partie : catalogue illisible pour le moment" else "$partie : lecture du catalogue…",
        Modifier.padding(start = Marges.contenu, top = 8.dp, bottom = 8.dp),
        taille = 14.sp,
        couleur = Couleurs.texteDoux,
    )
}

@Composable
private fun RangeeDeChaines(
    chaines: List<Chaine>,
    retour: String?,
    page: Defilement,
    repere: (String) -> Modifier,
    ouvrir: (Chaine) -> Unit,
) {
    if (chaines.isEmpty()) return
    Rangee("Chaînes", page) {
        val depart = chaines.indexOfFirst { "CHAINE:${it.id}" == retour }.coerceAtLeast(0)
        LazyRow(
            state = rememberLazyListState(initialFirstVisibleItemIndex = depart),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 7.dp, bottom = 4.dp),
        ) {
            items(chaines, key = { it.id }) { chaine ->
                val bouquet = Session.categories?.firstOrNull { it.id == chaine.categorie }?.nom.orEmpty()
                Carte(
                    onClick = { ouvrir(chaine) },
                    rapport = 16f / 9f,
                    modifier = Modifier.width(132.dp).then(repere("CHAINE:${chaine.id}")),
                    legende = { choisi ->
                        Spacer(Modifier.height(6.dp))
                        Texte(chaine.nom, Modifier.padding(horizontal = 2.dp), taille = 12.sp, gras = true, couleur = if (choisi) Couleurs.titre else Couleurs.texte)
                        Texte(bouquet.ifEmpty { " " }, Modifier.padding(horizontal = 2.dp), taille = 11.sp, couleur = Couleurs.texteDoux)
                    },
                ) {
                    VignetteDeChaine(chaine)
                }
            }
        }
    }
}

@Composable
private fun RangeeDeTitres(
    nom: String,
    genre: Genre,
    titres: List<Titre>,
    retour: String?,
    page: Defilement,
    repere: (String) -> Modifier,
    ouvrir: (Genre, Titre) -> Unit,
) {
    if (titres.isEmpty()) return
    Rangee(nom, page) {
        val depart = titres.indexOfFirst { "${genre.name}:${it.id}" == retour }.coerceAtLeast(0)
        LazyRow(
            state = rememberLazyListState(initialFirstVisibleItemIndex = depart),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 7.dp, bottom = 4.dp),
        ) {
            items(titres, key = { it.id }) { titre ->
                Affiche(titre, Modifier.width(118.dp).then(repere("${genre.name}:${titre.id}"))) { ouvrir(genre, titre) }
            }
        }
    }
}
