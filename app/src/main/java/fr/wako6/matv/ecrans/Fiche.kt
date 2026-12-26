package fr.wako6.matv.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.wako6.matv.Ecran
import fr.wako6.matv.donnees.Episode
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.donnees.Memoire
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Titre
import fr.wako6.matv.donnees.dureeLisible
import fr.wako6.matv.donnees.horloge
import fr.wako6.matv.donnees.sansEtiquettes
import fr.wako6.matv.ui.Bouton
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.Tuile
import fr.wako6.matv.ui.messageDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** La fiche d'un film ou d'une série, ouverte depuis le catalogue. */
@Composable
fun EcranFiche(genre: Genre, categorie: String, identifiant: String, ouvrir: (Ecran) -> Unit) {
    val titre = Session.titres[Session.cleTitres(genre, categorie)]?.firstOrNull { it.id == identifiant }
    when {
        titre == null -> Message("Ce titre n'est plus disponible")
        genre == Genre.FILMS -> FicheFilm(titre, ouvrir)
        else -> FicheSerie(titre, ouvrir)
    }
}

/** '2024 · 1 h 52 · Note 7,4 · Action, Drame' : seuls les éléments connus sont écrits. */
private fun ligneInfos(annee: Int, duree: Int, note: Double, genre: String): String = listOf(
    if (annee > 0) annee.toString() else "",
    dureeLisible(duree),
    if (note > 0) "Note %.1f".format(note).replace('.', ',') else "",
    genre.replace("&amp;", "&"),
).filter { it.isNotBlank() }.joinToString("  ·  ")

@Composable
private fun Fond(adresse: String) {
    if (adresse.isNotEmpty()) {
        AsyncImage(
            model = adresse,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().alpha(0.28f),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Couleurs.fond, Couleurs.fond.copy(alpha = 0.35f)))))
    }
}

@Composable
private fun Vignette(titre: Titre, modifier: Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(Couleurs.surfaceHaute),
        contentAlignment = Alignment.Center,
    ) {
        Texte(titre.titre, Modifier.padding(8.dp), taille = 13.sp, couleur = Couleurs.texteDoux, lignes = 4, centre = true)
        if (titre.affiche.isNotEmpty()) {
            AsyncImage(model = titre.affiche, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun FicheFilm(titre: Titre, ouvrir: (Ecran) -> Unit) {
    val contexte = LocalContext.current
    val cle = "film:${titre.id}"
    val position = remember { Memoire.position(contexte, cle) }
    val principal = remember { FocusRequester() }
    LaunchedEffect(Unit) { prendreSelection(principal) }

    // La fiche complète le peu que dit la liste. Si elle manque, l'écran reste utilisable.
    LaunchedEffect(titre.id) {
        if (Session.fiches[titre.id] == null) {
            runCatching { withContext(Dispatchers.IO) { Session.fournisseur().ficheFilm(titre.id) } }
                .getOrNull()?.let { Session.fiches[titre.id] = it }
        }
    }
    val fiche = Session.fiches[titre.id]
    val lire = { depuisLeDebut: Boolean ->
        val element = AVoir(cle, sansEtiquettes(titre.titre), if (titre.annee > 0) titre.annee.toString() else "", "movie", titre.id, titre.extension)
        ouvrir(Ecran.LecteurVod(listOf(element), 0, depuisLeDebut))
    }

    Box(Modifier.fillMaxSize()) {
        Fond(fiche?.fond.orEmpty())
        Row(Modifier.fillMaxSize().padding(horizontal = Marges.cote, vertical = Marges.haut + 18.dp)) {
            Vignette(titre, Modifier.size(width = 190.dp, height = 285.dp))
            Spacer(Modifier.width(32.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Texte(titre.titre, taille = 32.sp, gras = true, lignes = 2)
                Spacer(Modifier.height(8.dp))
                Texte(
                    ligneInfos(titre.annee.takeIf { it > 0 } ?: (fiche?.annee ?: 0), fiche?.duree ?: 0, titre.note, fiche?.genre.orEmpty()),
                    taille = 16.sp,
                    couleur = Couleurs.texteDoux,
                )
                Spacer(Modifier.height(16.dp))
                Texte(fiche?.resume.orEmpty(), taille = 16.sp, lignes = 6)
                Spacer(Modifier.height(12.dp))
                if (!fiche?.casting.isNullOrBlank()) Texte("Avec ${fiche?.casting}", taille = 14.sp, couleur = Couleurs.texteDoux)
                if (!fiche?.realisateur.isNullOrBlank()) Texte("De ${fiche?.realisateur}", taille = 14.sp, couleur = Couleurs.texteDoux)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (position > 0) {
                        Bouton("Reprendre à ${horloge(position)}", { lire(false) }, Modifier.focusRequester(principal))
                        Bouton("Depuis le début", { lire(true) })
                    } else {
                        Bouton("Lire", { lire(true) }, Modifier.focusRequester(principal))
                    }
                }
            }
        }
    }
}

@Composable
private fun FicheSerie(titre: Titre, ouvrir: (Ecran) -> Unit) {
    val contexte = LocalContext.current
    var erreur by remember { mutableStateOf<String?>(null) }
    var essai by remember { mutableIntStateOf(0) }
    LaunchedEffect(titre.id, essai) {
        if (Session.episodes[titre.id] == null) {
            erreur = null
            try {
                Session.episodes[titre.id] = withContext(Dispatchers.IO) { Session.fournisseur().episodes(titre.id) }
            } catch (e: Exception) {
                erreur = messageDe(e)
            }
        }
    }
    val saisons = Session.episodes[titre.id]

    Box(Modifier.fillMaxSize()) {
        Fond(titre.fond)
        Row(Modifier.fillMaxSize().padding(start = Marges.cote, end = Marges.cote, top = Marges.haut)) {
            Column(Modifier.width(280.dp).fillMaxHeight()) {
                Vignette(titre, Modifier.size(width = 130.dp, height = 195.dp))
                Spacer(Modifier.height(14.dp))
                Texte(titre.titre, taille = 24.sp, gras = true, lignes = 2)
                Spacer(Modifier.height(6.dp))
                Texte(ligneInfos(titre.annee, 0, titre.note, ""), taille = 14.sp, couleur = Couleurs.texteDoux)
                Texte(titre.genre.replace("&amp;", "&"), taille = 14.sp, couleur = Couleurs.texteDoux)
                Spacer(Modifier.height(10.dp))
                Texte(titre.resume, taille = 14.sp, lignes = 8)
            }
            Spacer(Modifier.width(28.dp))
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when {
                    saisons == null && erreur != null -> Message(erreur ?: "", bouton = "Réessayer") { essai++ }
                    saisons == null -> Message("Chargement des épisodes…")
                    saisons.isEmpty() -> Message("Aucun épisode pour cette série")
                    else -> Episodes(titre, saisons, ouvrir, Memoire.dernierEpisode(contexte, titre.id))
                }
            }
        }
    }
}

@Composable
private fun Episodes(serie: Titre, saisons: Map<Int, List<Episode>>, ouvrir: (Ecran) -> Unit, dernier: String?) {
    val contexte = LocalContext.current
    val tous = remember(saisons) { saisons.values.flatten() }
    // On arrive sur le dernier épisode ouvert ; à défaut, sur le premier.
    val depart = remember(saisons) { tous.firstOrNull { it.id == dernier } ?: tous.first() }
    var saison by remember { mutableIntStateOf(depart.saison) }
    val versDepart = remember { FocusRequester() }
    LaunchedEffect(Unit) { prendreSelection(versDepart) }

    val lire = { episode: Episode ->
        val file = tous.map { e ->
            val nom = e.titre.ifEmpty { "Épisode ${e.numero}" }
            AVoir("episode:${e.id}", sansEtiquettes(serie.titre), "Saison ${e.saison}  ·  Épisode ${e.numero}  ·  $nom", "series", e.id, e.extension, serie.id)
        }
        ouvrir(Ecran.LecteurVod(file, tous.indexOfFirst { it.id == episode.id }.coerceAtLeast(0), false))
    }

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            items(saisons.keys.toList(), key = { it }) { numero ->
                Tuile(
                    onClick = {},
                    onSelection = { saison = numero },
                    arrondi = 20.dp,
                    couleur = if (numero == saison) Couleurs.surfaceHaute else Couleurs.surface,
                ) { choisi ->
                    Texte(
                        "Saison $numero",
                        Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                        taille = 15.sp,
                        gras = numero == saison,
                        couleur = if (choisi) Couleurs.surFocus else Couleurs.texte,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        key(saison) {
            val episodes = saisons[saison].orEmpty()
            val rangDepart = if (saison == depart.saison) episodes.indexOfFirst { it.id == depart.id }.coerceAtLeast(0) else 0
            LazyColumn(
                state = rememberLazyListState(initialFirstVisibleItemIndex = (rangDepart - 2).coerceAtLeast(0)),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 40.dp),
            ) {
                itemsIndexed(episodes, key = { _, e -> e.id }) { rang, episode ->
                    val position = remember(episode.id) { Memoire.position(contexte, "episode:${episode.id}") }
                    Tuile(
                        onClick = { lire(episode) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (saison == depart.saison && rang == rangDepart) Modifier.focusRequester(versDepart) else Modifier),
                        arrondi = 10.dp,
                        grossir = 1.02f,
                    ) { choisi ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Texte(
                                episode.numero.toString(),
                                Modifier.width(36.dp),
                                taille = 20.sp,
                                gras = true,
                                couleur = if (choisi) Couleurs.surFocus else Couleurs.accent,
                            )
                            Column(Modifier.weight(1f)) {
                                Texte(
                                    episode.titre.ifEmpty { "Épisode ${episode.numero}" },
                                    taille = 17.sp,
                                    gras = choisi,
                                    couleur = if (choisi) Couleurs.surFocus else Couleurs.texte,
                                )
                                if (episode.resume.isNotBlank()) {
                                    Texte(episode.resume, taille = 13.sp, couleur = if (choisi) Couleurs.surFocus else Couleurs.texteDoux)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Texte(
                                if (position > 0) "Reprendre à ${horloge(position)}" else dureeLisible(episode.duree),
                                taille = 14.sp,
                                couleur = if (choisi) Couleurs.surFocus else if (position > 0) Couleurs.accent else Couleurs.texteDoux,
                            )
                        }
                    }
                }
            }
        }
    }
}
