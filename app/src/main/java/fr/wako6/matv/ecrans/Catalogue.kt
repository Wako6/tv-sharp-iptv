package fr.wako6.matv.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.wako6.matv.Ecran
import fr.wako6.matv.donnees.Categorie
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Titre
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.Tuile
import fr.wako6.matv.ui.messageDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val COLONNES = 5

/** Films ou séries : les catégories à gauche, les affiches de la catégorie à droite. */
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
    var erreur by remember { mutableStateOf<String?>(null) }
    var essai by remember { mutableIntStateOf(0) }

    // De retour d'une fiche : on se replace sur l'affiche que l'on avait ouverte.
    val rangTitre = remember {
        Session.titres[Session.cleTitres(genre, depart)]?.indexOfFirst { it.id == retenue?.second } ?: -1
    }
    val rangCategorie = remember { categories.indexOfFirst { it.id == depart }.coerceAtLeast(0) }
    val etatCategories = rememberLazyListState(initialFirstVisibleItemIndex = (rangCategorie - 3).coerceAtLeast(0))
    val versCategorie = remember { FocusRequester() }
    val versTitre = remember { FocusRequester() }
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
            } catch (e: Exception) {
                erreur = messageDe(e)
            }
        }
    }

    Row(
        Modifier
            .fillMaxSize()
            .padding(start = Marges.cote, end = Marges.cote, top = Marges.haut),
    ) {
        ColonneCategories(genre.libelle, categories, visee, depart, versCategorie, etatCategories) { visee = it }
        Spacer(Modifier.width(22.dp))

        Box(Modifier.weight(1f).fillMaxHeight()) {
            val titres = Session.titres[Session.cleTitres(genre, visee)]
            when {
                titres == null && erreur != null -> Message(erreur ?: "", bouton = "Réessayer") { essai++ }
                titres == null -> Message("Chargement…")
                titres.isEmpty() -> Message("Cette catégorie est vide")
                else -> key(visee) {
                    // Chaque catégorie repart du haut, sauf celle que l'on avait quittée.
                    val premiereLigne = if (visee == depart && rangTitre >= 0) rangTitre - rangTitre % COLONNES else 0
                    val etat = rememberLazyGridState(initialFirstVisibleItemIndex = premiereLigne)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(COLONNES),
                        state = etat,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 44.dp, bottom = 40.dp),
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

/** L'affiche d'un titre, son nom dessous. Sans image, le nom tient lieu d'affiche. */
@Composable
fun Affiche(titre: Titre, modifier: Modifier, onClick: () -> Unit) {
    Tuile(onClick = onClick, modifier = modifier, arrondi = 10.dp, grossir = 1.07f) { choisi ->
        Column {
            Box(
                Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Couleurs.surfaceHaute),
                contentAlignment = Alignment.Center,
            ) {
                Texte(titre.titre, Modifier.padding(8.dp), taille = 13.sp, couleur = Couleurs.texteDoux, lignes = 4, centre = true)
                if (titre.affiche.isNotEmpty()) {
                    AsyncImage(
                        model = titre.affiche,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Texte(
                titre.titre,
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                taille = 12.sp,
                gras = choisi,
                couleur = if (choisi) Couleurs.surFocus else Couleurs.texteDoux,
            )
        }
    }
}
