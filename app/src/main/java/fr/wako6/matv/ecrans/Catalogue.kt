package fr.wako6.matv.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import fr.wako6.matv.donnees.sansEtiquettes
import fr.wako6.matv.donnees.etiquettesDe
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.wako6.matv.Ecran
import fr.wako6.matv.donnees.Categorie
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Titre
import fr.wako6.matv.ui.Carte
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.GrandTitre
import fr.wako6.matv.ui.Puce
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.messageDe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val COLONNES = 6

/** Films ou séries : les catégories en pastilles, les affiches de la catégorie dessous. */
@Composable
fun EcranCatalogue(genre: Genre, ouvrir: (Ecran) -> Unit) {
    if (!Session.acces.complet) {
        Message(
            "Aucun compte n'est encore enregistré",
            bouton = "Ouvrir les réglages",
            detail = "Indiquez le compte de votre fournisseur pour voir le catalogue.",
        ) { ouvrir(Ecran.Compte) }
        return
    }

    var erreur by remember { mutableStateOf<String?>(null) }
    var essai by remember { mutableIntStateOf(0) }
    LaunchedEffect(essai) {
        if (Session.categoriesDe[genre] == null) {
            erreur = null
            try {
                Session.categoriesDe[genre] = withContext(Dispatchers.IO) { Session.fournisseur().categories(genre) }
            } catch (e: CancellationException) {
                throw e      // l'écran ou la catégorie a changé : ce n'est pas une panne
            } catch (e: Exception) {
                erreur = messageDe(e)
            }
        }
    }

    val categories = Session.categoriesDe[genre]
    when {
        categories == null && erreur != null ->
            Message(erreur ?: "", bouton = "Réessayer", detail = "La TV en direct reste utilisable.") { essai++ }
        categories == null -> Message("Chargement du catalogue…")
        categories.isEmpty() -> Message("Le catalogue est vide chez ce fournisseur")
        else -> Grille(genre, categories, ouvrir)
    }
}

@Composable
private fun Grille(genre: Genre, categories: List<Categorie>, ouvrir: (Ecran) -> Unit) {
    val retenue = remember { Session.positionCatalogue[genre] }
    val depart = remember { retenue?.first?.takeIf { id -> categories.any { it.id == id } } ?: categories.first().id }
    var visee by remember { mutableStateOf(depart) }
    // (catégorie, message) : une panne ne vaut que pour la catégorie qui l'a subie
    var erreur by remember { mutableStateOf<Pair<String, String>?>(null) }
    var essai by remember { mutableIntStateOf(0) }

    // De retour d'une fiche : on se replace sur l'affiche que l'on avait ouverte.
    val rangTitre = remember {
        Session.titres[Session.cleTitres(genre, depart)]?.indexOfFirst { it.id == retenue?.second } ?: -1
    }
    val rangCategorie = remember { categories.indexOfFirst { it.id == depart }.coerceAtLeast(0) }
    val etatCategories = rememberLazyListState(initialFirstVisibleItemIndex = (rangCategorie - 1).coerceAtLeast(0))
    val versCategorie = remember { FocusRequester() }
    val versTitre = remember { FocusRequester() }
    val selection = LocalFocusManager.current
    LaunchedEffect(Unit) { prendreSelection(if (rangTitre >= 0) versTitre else versCategorie) }

    LaunchedEffect(visee, essai) {
        val cle = Session.cleTitres(genre, visee)
        if (Session.titres[cle] == null) {
            erreur = null
            delay(350)   // une catégorie seulement survolée n'est pas demandée au fournisseur
            try {
                Session.titres[cle] = withContext(Dispatchers.IO) {
                    if (genre == Genre.FILMS) Session.fournisseur().films(visee) else Session.fournisseur().series(visee)
                }
            } catch (e: CancellationException) {
                throw e      // on a changé de catégorie pendant la lecture : ce n'est pas une panne
            } catch (e: Exception) {
                erreur = visee to messageDe(e)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = Marges.contenu, end = 28.dp, top = 12.dp)) {
            GrandTitre(genre.libelle, taille = 34.sp)
            Spacer(Modifier.weight(1f))
            Heure()
        }
        Spacer(Modifier.height(8.dp))

        // Les catégories : survoler une pastille montre ses titres ; OK ou Bas y descend. En remontant
        // de la grille, on retombe sur la pastille de la catégorie affichée, jamais sur sa voisine.
        LazyRow(
            state = etatCategories,
            modifier = Modifier.focusRestorer(versCategorie),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 2.dp, bottom = 2.dp),
        ) {
            items(categories, key = { it.id }) { categorie ->
                Puce(
                    categorie.nom,
                    active = categorie.id == visee,
                    modifier = if (categorie.id == depart) Modifier.focusRequester(versCategorie) else Modifier,
                    onSelection = { visee = categorie.id },
                    onClick = { selection.moveFocus(FocusDirection.Down) },
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val titres = Session.titres[Session.cleTitres(genre, visee)]
            val panne = erreur?.takeIf { it.first == visee }?.second
            when {
                titres == null && panne != null -> Message(panne, bouton = "Réessayer") { essai++ }
                titres == null -> Message("Chargement…")
                titres.isEmpty() -> Message("Cette catégorie est vide")
                else -> key(visee) {
                    // Chaque catégorie repart du haut, sauf celle que l'on avait quittée.
                    val premiereLigne = if (visee == depart && rangTitre >= 0) rangTitre - rangTitre % COLONNES else 0
                    val etat = rememberLazyGridState(initialFirstVisibleItemIndex = premiereLigne)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(COLONNES),
                        state = etat,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 14.dp, bottom = 40.dp),
                    ) {
                        itemsIndexed(titres, key = { _, t -> t.id }) { rang, titre ->
                            Affiche(
                                titre,
                                if (visee == depart && rang == rangTitre) Modifier.focusRequester(versTitre) else Modifier,
                            ) {
                                Session.positionCatalogue[genre] = visee to titre.id
                                ouvrir(Ecran.Fiche(genre, visee, titre.id))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** L'affiche d'un titre ; dessous, son nom, puis son année et sa note. Sans image, le nom tient lieu d'affiche. */
@Composable
fun Affiche(titre: Titre, modifier: Modifier, onClick: () -> Unit) {
    val nom = sansEtiquettes(titre.titre)
    val etiquette = etiquettesDe(titre.titre)
    val infos = listOf(
        if (titre.annee > 0) titre.annee.toString() else "",
        if (titre.note > 0) "★ " + "%.1f".format(titre.note).replace('.', ',') else "",
    ).filter { it.isNotEmpty() }.joinToString("  ·  ")
    Carte(
        onClick = onClick,
        rapport = 2f / 3f,
        modifier = modifier,
        legende = { choisi ->
            Texte(
                nom,
                Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                taille = 12.sp,
                gras = choisi,
                couleur = if (choisi) Couleurs.focus else Couleurs.texte,
            )
            Texte(infos.ifEmpty { " " }, Modifier.padding(horizontal = 2.dp), taille = 11.sp, couleur = Couleurs.texteDoux)
        },
    ) {
        Texte(nom, Modifier.padding(8.dp), taille = 13.sp, couleur = Couleurs.texteDoux, lignes = 4, centre = true)
        if (titre.affiche.isNotEmpty()) {
            AsyncImage(
                model = titre.affiche,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        // [VOSTFR], [4K]… : une pastille sur l'affiche, pour laisser sa place au titre
        if (etiquette.isNotEmpty()) {
            Texte(
                etiquette,
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xD9070B14))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                taille = 10.sp,
                gras = true,
            )
        }
    }
}
