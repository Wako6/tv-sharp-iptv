package fr.wako6.matv.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import fr.wako6.matv.donnees.avancementDe
import fr.wako6.matv.donnees.dureeLisible
import fr.wako6.matv.donnees.enCours
import fr.wako6.matv.donnees.ensuite
import fr.wako6.matv.donnees.guidePerime
import fr.wako6.matv.donnees.heureDe
import fr.wako6.matv.ui.Carte
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.GrandTitre
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.Puce
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.messageDe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val COLONNES = 6

/**
 * TV en direct : en haut la chaîne sous la sélection et son émission du moment, puis les bouquets en
 * pastilles et les chaînes du bouquet en cartes.
 */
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
                Session.categories = withContext(Dispatchers.IO) { Session.fournisseur().categoriesDirect() }
            } catch (e: CancellationException) {
                throw e      // l'écran ou la catégorie a changé : ce n'est pas une panne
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
        else -> Chaines(categories, ouvrir)
    }
}

@Composable
private fun Chaines(categories: List<Categorie>, ouvrir: (Ecran) -> Unit) {
    val contexte = LocalContext.current

    val depart = remember {
        Session.categorieCourante?.takeIf { id -> categories.any { it.id == id } } ?: categories.first().id
    }
    var visee by remember { mutableStateOf(depart) }
    var survol by remember { mutableStateOf<String?>(null) }     // la chaîne sous la sélection
    // (bouquet, message) : une panne ne vaut que pour le bouquet qui l'a subie
    var erreur by remember { mutableStateOf<Pair<String, String>?>(null) }
    var essai by remember { mutableIntStateOf(0) }

    // De retour du lecteur : on se replace sur la chaîne que l'on regardait.
    val rangChaine = remember {
        Session.chaines[depart]?.indexOfFirst { it.id == Session.chaineCourante } ?: -1
    }
    val rangCategorie = remember { categories.indexOfFirst { it.id == depart }.coerceAtLeast(0) }
    val etatCategories = rememberLazyListState(initialFirstVisibleItemIndex = (rangCategorie - 1).coerceAtLeast(0))
    val versCategorie = remember { FocusRequester() }
    val versChaine = remember { FocusRequester() }
    val selection = LocalFocusManager.current
    LaunchedEffect(Unit) { prendreSelection(if (rangChaine >= 0) versChaine else versCategorie) }

    LaunchedEffect(visee, essai) {
        if (Session.chaines[visee] == null) {
            erreur = null
            delay(350)   // un bouquet seulement survolé n'est pas demandé au fournisseur
            try {
                Session.chaines[visee] = withContext(Dispatchers.IO) { Session.fournisseur().chaines(visee) }
            } catch (e: CancellationException) {
                throw e      // on a changé de bouquet pendant la lecture : ce n'est pas une panne
            } catch (e: Exception) {
                erreur = visee to messageDe(e)
            }
        }
    }

    val chaines = Session.chaines[visee]
    val panne = erreur?.takeIf { it.first == visee }?.second
    val instant = maintenant()
    // À l'affiche : la chaîne survolée ; avant tout survol, celle que l'on regardait, ou la première du bouquet.
    val rangAffiche = chaines?.let { liste ->
        liste.indexOfFirst { it.id == survol }.takeIf { it >= 0 }
            ?: liste.indexOfFirst { it.id == Session.chaineCourante }.takeIf { it >= 0 }
            ?: 0
    } ?: -1
    val affichee = chaines?.getOrNull(rangAffiche)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = Marges.contenu, end = 28.dp, top = 12.dp)) {
            GrandTitre("TV en direct", taille = 34.sp)
            Spacer(Modifier.weight(1f))
            Heure()
        }
        Spacer(Modifier.height(6.dp))
        ALAffiche(affichee, rangAffiche + 1, categories.firstOrNull { it.id == visee }?.nom.orEmpty(), instant)
        Spacer(Modifier.height(10.dp))

        // Les bouquets : survoler une pastille montre ses chaînes ; OK ou Bas y descend. En remontant
        // de la grille, on retombe sur la pastille du bouquet affiché.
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
            when {
                chaines == null && panne != null -> Message(panne, bouton = "Réessayer") { essai++ }
                chaines == null -> Message("Chargement…")
                chaines.isEmpty() -> Message("Ce bouquet est vide")
                else -> key(visee) {
                    // Chaque bouquet repart du haut, sauf celui que l'on avait quitté.
                    val premiereLigne = if (visee == depart && rangChaine >= 0) rangChaine - rangChaine % COLONNES else 0
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(COLONNES),
                        state = rememberLazyGridState(initialFirstVisibleItemIndex = premiereLigne),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 12.dp, bottom = 40.dp),
                    ) {
                        itemsIndexed(chaines, key = { _, c -> c.id }) { rang, chaine ->
                            CarteChaine(
                                rang + 1,
                                chaine,
                                instant,
                                if (visee == depart && rang == rangChaine) Modifier.focusRequester(versChaine) else Modifier,
                                onSelection = { survol = chaine.id },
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
}

/** Demande le programme d'une chaîne quand il manque ou ne dit plus rien de l'instant présent. */
@Composable
private fun GuideDe(chaine: String, instant: Long, attente: Long) {
    val connu = Session.guides[chaine]
    val aDemander = connu == null || guidePerime(connu.programmes, connu.lu, instant)
    LaunchedEffect(chaine, aDemander) {
        if (aDemander) {
            delay(attente)   // une chaîne seulement traversée n'est pas demandée au fournisseur
            Session.lireGuide(chaine)
        }
    }
}

/** La chaîne mise en avant : son logo, son nom et, quand le fournisseur le donne, l'émission du moment. */
@Composable
private fun ALAffiche(chaine: Chaine?, numero: Int, bouquet: String, instant: Long) {
    val forme = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .padding(start = Marges.contenu, end = 28.dp)
            .fillMaxWidth()
            .height(146.dp)
            .clip(forme)
            .background(Brush.horizontalGradient(0f to Couleurs.surfaceHaute, 1f to Couleurs.surface))
            .border(1.dp, Color(0x14FFFFFF), forme)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chaine == null) {
            // bouquet vide ou pas encore lu : son nom tient la place
            GrandTitre(bouquet, taille = 26.sp)
            return@Row
        }
        GuideDe(chaine.id, instant, attente = 250)
        val guide = Session.guides[chaine.id]
        val emission = guide?.let { enCours(it.programmes, instant) }
        val suivante = guide?.let { ensuite(it.programmes, instant) }

        Box(
            Modifier.size(width = 168.dp, height = 104.dp).clip(RoundedCornerShape(10.dp)).background(Couleurs.fond),
            contentAlignment = Alignment.Center,
        ) {
            if (chaine.logo.isEmpty()) {
                Texte(chaine.nom, Modifier.padding(10.dp), taille = 16.sp, gras = true, couleur = Couleurs.texteDoux, lignes = 2, centre = true)
            } else {
                AsyncImage(chaine.logo, null, Modifier.fillMaxSize().padding(14.dp), contentScale = ContentScale.Fit)
            }
        }
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Couleurs.alerte))
                Spacer(Modifier.width(7.dp))
                Texte("En direct", taille = 13.sp, gras = true)
                Spacer(Modifier.width(12.dp))
                Texte(numero.toString(), taille = 13.sp, fort = true, couleur = Couleurs.accent)
                Spacer(Modifier.width(7.dp))
                Texte(if (emission == null) bouquet else chaine.nom, Modifier.weight(1f), taille = 13.sp, couleur = Couleurs.texteDoux)
                if (suivante != null) {
                    Spacer(Modifier.width(16.dp))
                    Texte("Ensuite  ${heureDe(suivante.debut)}", taille = 12.sp, couleur = Couleurs.texteDoux)
                    Spacer(Modifier.width(7.dp))
                    Texte(suivante.titre, Modifier.width(220.dp), taille = 12.sp, gras = true)
                }
            }
            Spacer(Modifier.height(3.dp))
            GrandTitre(emission?.titre ?: chaine.nom, taille = 26.sp)
            if (emission != null) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Texte(horaires(emission), taille = 13.sp, gras = true)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.width(220.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(avancementDe(emission, instant)).background(Couleurs.accent))
                    }
                    Spacer(Modifier.width(12.dp))
                    Texte("encore ${dureeLisible((emission.fin - instant).toInt())}", taille = 12.sp, couleur = Couleurs.texteDoux)
                }
                Spacer(Modifier.height(6.dp))
                Texte(emission.resume, taille = 13.sp, couleur = Couleurs.texteDoux, lignes = 2)
            } else if (guide != null) {
                // le fournisseur a répondu, et il n'a rien pour cette chaîne
                Spacer(Modifier.height(4.dp))
                Texte("Programme non communiqué", taille = 13.sp, couleur = Couleurs.texteDoux)
            }
        }
    }
}

/** Une chaîne : son logo et son numéro ; dessous son nom et, quand il est connu, ce qu'elle diffuse. */
@Composable
private fun CarteChaine(numero: Int, chaine: Chaine, instant: Long, modifier: Modifier, onSelection: () -> Unit, onClick: () -> Unit) {
    GuideDe(chaine.id, instant, attente = 700)
    val emission = Session.guides[chaine.id]?.let { enCours(it.programmes, instant) }
    Carte(
        onClick = onClick,
        rapport = 16f / 9f,
        modifier = modifier,
        onSelection = onSelection,
        legende = { choisi ->
            Spacer(Modifier.height(6.dp))
            Texte(chaine.nom, Modifier.padding(horizontal = 2.dp), taille = 13.sp, gras = true, couleur = if (choisi) Couleurs.titre else Couleurs.texte)
            Texte(emission?.titre.orEmpty(), Modifier.padding(horizontal = 2.dp), taille = 11.sp, couleur = Couleurs.texteDoux)
        },
    ) {
        Box(Modifier.fillMaxSize().background(Couleurs.surface))
        if (chaine.logo.isEmpty()) {
            Texte(chaine.nom, Modifier.padding(horizontal = 10.dp), taille = 13.sp, gras = true, couleur = Couleurs.texteDoux, lignes = 2, centre = true)
        } else {
            AsyncImage(chaine.logo, null, Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 12.dp), contentScale = ContentScale.Fit)
        }
        Texte(
            numero.toString(),
            Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 5.dp),
            taille = 11.sp,
            gras = true,
            couleur = Couleurs.texteDoux,
        )
        if (emission != null) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x26FFFFFF))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(avancementDe(emission, instant)).background(Couleurs.accent))
            }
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
