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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.wako6.matv.Ecran
import fr.wako6.matv.donnees.Categorie
import fr.wako6.matv.donnees.Chaine
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.francaisDabord
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.Tuile
import fr.wako6.matv.ui.messageDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** TV en direct : les bouquets à gauche, les chaînes du bouquet à droite. */
@Composable
fun EcranDirect(ouvrir: (Ecran) -> Unit) {
    if (!Session.acces.complet) {
        Message(
            "Aucun compte n'est encore enregistré",
            bouton = "Ouvrir les réglages",
            detail = "Indiquez le compte de votre fournisseur pour voir les chaînes.",
        ) { ouvrir(Ecran.Compte) }
        return
    }

    var erreur by remember { mutableStateOf<String?>(null) }
    var essai by remember { mutableIntStateOf(0) }
    LaunchedEffect(essai) {
        if (Session.categories == null) {
            erreur = null
            try {
                Session.categories = withContext(Dispatchers.IO) { francaisDabord(Session.fournisseur().categoriesDirect()) }
            } catch (e: Exception) {
                erreur = messageDe(e)
            }
        }
    }

    val categories = Session.categories
    when {
        categories == null && erreur != null ->
            Message(erreur ?: "", bouton = "Réessayer", detail = "La TV en direct ne peut pas être chargée.") { essai++ }
        categories == null -> Message("Chargement des chaînes…")
        categories.isEmpty() -> Message("Aucune chaîne chez ce fournisseur")
        else -> Listes(categories, ouvrir)
    }
}

@Composable
private fun Listes(categories: List<Categorie>, ouvrir: (Ecran) -> Unit) {
    val contexte = LocalContext.current
    val selection = LocalFocusManager.current

    val depart = remember {
        Session.categorieCourante?.takeIf { id -> categories.any { it.id == id } } ?: categories.first().id
    }
    var visee by remember { mutableStateOf(depart) }
    var erreur by remember { mutableStateOf<String?>(null) }
    var essai by remember { mutableIntStateOf(0) }

    // De retour du lecteur : on se replace sur la chaîne que l'on regardait.
    val rangChaine = remember {
        Session.chaines[depart]?.indexOfFirst { it.id == Session.chaineCourante } ?: -1
    }
    val rangCategorie = remember { categories.indexOfFirst { it.id == depart }.coerceAtLeast(0) }
    val etatCategories = rememberLazyListState(initialFirstVisibleItemIndex = (rangCategorie - 3).coerceAtLeast(0))
    val etatChaines = rememberLazyListState(initialFirstVisibleItemIndex = (rangChaine - 3).coerceAtLeast(0))
    val versCategorie = remember { FocusRequester() }
    val versChaine = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        val cible = if (rangChaine >= 0) versChaine else versCategorie
        repeat(20) {
            withFrameNanos { }
            if (runCatching { cible.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(30)
        }
    }

    LaunchedEffect(visee, essai) {
        if (Session.chaines[visee] == null) {
            erreur = null
            delay(350)   // un bouquet seulement survolé n'est pas demandé au fournisseur
            try {
                Session.chaines[visee] = withContext(Dispatchers.IO) { Session.fournisseur().chaines(visee) }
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
        Column(Modifier.width(250.dp).fillMaxHeight()) {
            Texte("TV en direct", taille = 26.sp, gras = true)
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                state = etatCategories,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 40.dp),
            ) {
                items(categories, key = { it.id }) { categorie ->
                    Tuile(
                        onClick = { selection.moveFocus(FocusDirection.Right) },
                        onSelection = { visee = categorie.id },
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (categorie.id == depart) Modifier.focusRequester(versCategorie) else Modifier),
                        arrondi = 10.dp,
                        grossir = 1.03f,
                        couleur = if (categorie.id == visee) Couleurs.surfaceHaute else Couleurs.fond,
                    ) { choisi ->
                        Texte(
                            categorie.nom,
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            taille = 16.sp,
                            gras = categorie.id == visee,
                            couleur = when {
                                choisi -> Couleurs.surFocus
                                categorie.id == visee -> Couleurs.texte
                                else -> Couleurs.texteDoux
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(22.dp))

        Box(Modifier.weight(1f).fillMaxHeight()) {
            val chaines = Session.chaines[visee]
            when {
                chaines == null && erreur != null ->
                    Message(erreur ?: "", bouton = "Réessayer") { essai++ }
                chaines == null -> Message("Chargement…")
                chaines.isEmpty() -> Message("Ce bouquet est vide")
                else -> LazyColumn(
                    state = etatChaines,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 44.dp, bottom = 40.dp),
                ) {
                    itemsIndexed(chaines, key = { _, c -> c.id }) { rang, chaine ->
                        LigneChaine(
                            rang + 1,
                            chaine,
                            if (visee == depart && rang == rangChaine) Modifier.focusRequester(versChaine) else Modifier,
                        ) {
                            Session.retenirPosition(contexte, visee, chaine.id)
                            ouvrir(Ecran.Lecteur(visee, rang))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LigneChaine(numero: Int, chaine: Chaine, modifier: Modifier, onClick: () -> Unit) {
    Tuile(onClick = onClick, modifier = modifier.fillMaxWidth().height(58.dp), arrondi = 10.dp, grossir = 1.02f) { choisi ->
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(
                numero.toString(),
                Modifier.width(44.dp),
                taille = 17.sp,
                couleur = if (choisi) Couleurs.surFocus else Couleurs.texteDoux,
            )
            Logo(chaine.logo, Modifier.size(width = 62.dp, height = 40.dp))
            Spacer(Modifier.width(16.dp))
            Texte(
                chaine.nom,
                Modifier.weight(1f),
                taille = 19.sp,
                gras = choisi,
                couleur = if (choisi) Couleurs.surFocus else Couleurs.texte,
            )
        }
    }
}

/** Le logo d'une chaîne sur un fond sombre : beaucoup de logos sont blancs et transparents. */
@Composable
fun Logo(adresse: String, modifier: Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(6.dp)).background(Couleurs.fond),
        contentAlignment = Alignment.Center,
    ) {
        if (adresse.isNotEmpty()) {
            AsyncImage(
                model = adresse,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(4.dp),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
