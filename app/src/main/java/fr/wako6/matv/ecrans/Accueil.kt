package fr.wako6.matv.ecrans

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.wako6.matv.Ecran
import fr.wako6.matv.donnees.AVoir
import fr.wako6.matv.donnees.Fiche
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.donnees.Memoire
import fr.wako6.matv.donnees.Reprise
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Titre
import fr.wako6.matv.donnees.categorieDesNouveautes
import fr.wako6.matv.donnees.dureeLisible
import fr.wako6.matv.donnees.etiquettesDe
import fr.wako6.matv.donnees.sansEtiquettes
import fr.wako6.matv.ui.Bouton
import fr.wako6.matv.ui.Carte
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Defilement
import fr.wako6.matv.ui.GrandTitre
import fr.wako6.matv.ui.Icone
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.PageDefilante
import fr.wako6.matv.ui.Rangee
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.messageDe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val NOUVEAUTES = 24        // titres montrés dans une rangée de nouveautés
private const val ESSAIS_UNE = 3         // titres essayés pour trouver une image à mettre à la une
private val HAUTEUR_UNE = 232.dp

/** L'accueil : un film à la une, ce que l'on a commencé, puis les nouveautés. */
@Composable
fun Accueil(ouvrir: (Ecran) -> Unit) {
    if (!Session.acces.complet) {
        Message(
            "Bienvenue",
            bouton = "Ouvrir les réglages",
            detail = "Indiquez le compte de votre fournisseur pour voir vos chaînes, vos films et vos séries.",
        ) { ouvrir(Ecran.Compte) }
        return
    }

    val contexte = LocalContext.current
    // Relevé dès l'ouverture, avant le chargement : qui a déjà bougé dans le menu pendant qu'il durait garde sa sélection.
    val arrivee = remember { SystemClock.uptimeMillis() }
    val reprises = remember { Memoire.reprises(contexte) }
    var erreur by remember { mutableStateOf<String?>(null) }
    var essai by remember { mutableIntStateOf(0) }

    // Les nouveautés de chaque genre, lues l'une après l'autre : le fournisseur n'aime pas la hâte.
    LaunchedEffect(essai) {
        erreur = null
        for (genre in Genre.entries) {
            try {
                val categories = Session.categoriesDe[genre]
                    ?: withContext(Dispatchers.IO) { Session.fournisseur().categories(genre) }.also { Session.categoriesDe[genre] = it }
                val categorie = categorieDesNouveautes(categories) ?: continue
                val cle = Session.cleTitres(genre, categorie.id)
                if (Session.titres[cle] == null) {
                    Session.titres[cle] = withContext(Dispatchers.IO) {
                        if (genre == Genre.FILMS) Session.fournisseur().films(categorie.id) else Session.fournisseur().series(categorie.id)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (genre == Genre.FILMS) erreur = messageDe(e)
            }
        }
    }

    val categorieFilms = Session.categoriesDe[Genre.FILMS]?.let { categorieDesNouveautes(it) }
    val categorieSeries = Session.categoriesDe[Genre.SERIES]?.let { categorieDesNouveautes(it) }
    val films = categorieFilms?.let { Session.titres[Session.cleTitres(Genre.FILMS, it.id)] }?.take(NOUVEAUTES)
    val series = categorieSeries?.let { Session.titres[Session.cleTitres(Genre.SERIES, it.id)] }?.take(NOUVEAUTES)

    // À la une : le film le plus récent qui a une grande image. Sa fiche le dit ; on n'en essaie que quelques-uns.
    var rangUne by remember { mutableIntStateOf(0) }
    val une = films?.getOrNull(rangUne)
    LaunchedEffect(une?.id) {
        val titre = une ?: return@LaunchedEffect
        if (Session.fiches[titre.id] == null) {
            runCatching { withContext(Dispatchers.IO) { Session.fournisseur().ficheFilm(titre.id) } }
                .getOrNull()?.let { Session.fiches[titre.id] = it }
        }
        val sansImage = Session.fiches[titre.id]?.fond.isNullOrEmpty()
        if (sansImage && rangUne < ESSAIS_UNE - 1 && rangUne < (films?.lastIndex ?: 0)) rangUne++
    }

    if (films == null && erreur != null) {
        Message(erreur ?: "", bouton = "Réessayer", detail = "La TV en direct reste accessible par le menu.") { essai++ }
        return
    }
    if (une == null || categorieFilms == null) {
        Message(if (films == null) "Chargement de l'accueil…" else "Le catalogue est vide chez ce fournisseur")
        return
    }

    // La sélection : là d'où l'on revient ; sinon sur « Regarder », sauf si l'on navigue déjà dans le menu.
    val retour = remember { Session.retourAccueil }
    val versDepart = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (retour != null || Session.dernierAppui < arrivee) prendreSelection(versDepart)
    }
    fun repere(nom: String): Modifier = if (nom == (retour ?: "une")) Modifier.focusRequester(versDepart) else Modifier
    val partir = { nom: String, ecran: Ecran ->
        Session.retourAccueil = nom
        ouvrir(ecran)
    }

    val fiche = Session.fiches[une.id]
    val aVoir = {
        AVoir(
            "film:${une.id}", sansEtiquettes(une.titre), if (une.annee > 0) une.annee.toString() else "", "movie", une.id, une.extension,
            image = fiche?.fond.orEmpty().ifEmpty { une.affiche },
        )
    }

    PageDefilante { page ->
        Une(
            titre = une,
            fiche = fiche,
            versRegarder = repere("une"),
            remonter = page::remonter,
            regarder = { partir("une", Ecran.LecteurVod(listOf(aVoir()), 0, false)) },
            details = { partir("une", Ecran.Fiche(Genre.FILMS, categorieFilms.id, une.id)) },
        )

        if (reprises.isNotEmpty()) {
            Rangee("Reprendre la lecture", page) {
                val depart = reprises.indexOfFirst { "reprise:${it.element.cle}" == retour }.coerceAtLeast(0)
                LazyRow(
                    state = rememberLazyListState(initialFirstVisibleItemIndex = depart),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 6.dp, bottom = 4.dp),
                ) {
                    itemsIndexed(reprises, key = { _, r -> r.element.cle }) { _, reprise ->
                        val nom = "reprise:${reprise.element.cle}"
                        CarteReprise(reprise, Modifier.width(196.dp).then(repere(nom))) {
                            partir(nom, Ecran.LecteurVod(listOf(reprise.element), 0, false))
                        }
                    }
                }
            }
        }

        RangeeDAffiches("Films récemment ajoutés", Genre.FILMS, films.orEmpty(), categorieFilms.id, retour, page, ::repere, partir)
        if (categorieSeries != null && !series.isNullOrEmpty()) {
            RangeeDAffiches("Séries récemment ajoutées", Genre.SERIES, series, categorieSeries.id, retour, page, ::repere, partir)
        }
        Spacer(Modifier.height(28.dp))
    }
}

/** Le film à la une : sa grande image en fond, son titre, et de quoi le lancer. */
@Composable
private fun Une(
    titre: Titre,
    fiche: Fiche?,
    versRegarder: Modifier,
    remonter: () -> Unit,
    regarder: () -> Unit,
    details: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(HAUTEUR_UNE)) {
        val fond = fiche?.fond.orEmpty()
        if (fond.isNotEmpty()) {
            AsyncImage(
                model = fond,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0.4f, -0.5f),
            )
        }
        // Le texte se lit à gauche, l'image se fond dans la page en bas.
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to Couleurs.fond, 0.34f to Couleurs.fond.copy(alpha = 0.82f), 0.72f to Color.Transparent),
            ),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Couleurs.fond)))

        Column(Modifier.padding(start = Marges.contenu, top = 14.dp)) {
            // À plusieurs profils, l'accueil dit à qui il parle.
            Texte(if (Session.profils.size > 1) "${salut()} ${Session.profil.nom}" else salut(), taille = 15.sp)
            Spacer(Modifier.height(12.dp))
            GrandTitre(sansEtiquettes(titre.titre), Modifier.widthIn(max = 420.dp), taille = 31.sp, lignes = 2)
            Spacer(Modifier.height(6.dp))
            Texte(
                listOf(
                    (titre.annee.takeIf { it > 0 } ?: (fiche?.annee ?: 0)).let { if (it > 0) it.toString() else "" },
                    dureeLisible(fiche?.duree ?: 0),
                    fiche?.genre.orEmpty().replace("&amp;", "&").substringBefore(",").trim(),
                    etiquettesDe(titre.titre),
                ).filter { it.isNotBlank() }.joinToString("  ·  "),
                taille = 14.sp,
            )
            Spacer(Modifier.height(5.dp))
            Texte(fiche?.resume.orEmpty(), Modifier.widthIn(max = 380.dp), taille = 14.sp, lignes = 2)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Bouton("Regarder", regarder, versRegarder, icone = Icone.LECTURE, principal = true, onSelection = remonter)
                Bouton("Détails", details, icone = Icone.INFOS, onSelection = remonter)
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 28.dp)) { Heure() }
    }
}

@Composable
private fun RangeeDAffiches(
    titre: String,
    genre: Genre,
    titres: List<Titre>,
    categorie: String,
    retour: String?,
    page: Defilement,
    repere: (String) -> Modifier,
    partir: (String, Ecran) -> Unit,
) {
    Rangee(titre, page) {
        val depart = titres.indexOfFirst { "${genre.name}:${it.id}" == retour }.coerceAtLeast(0)
        LazyRow(
            state = rememberLazyListState(initialFirstVisibleItemIndex = depart),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 7.dp, bottom = 4.dp),
        ) {
            itemsIndexed(titres, key = { _, t -> t.id }) { _, element ->
                val nom = "${genre.name}:${element.id}"
                Affiche(element, Modifier.width(132.dp).then(repere(nom))) {
                    partir(nom, Ecran.Fiche(genre, categorie, element.id))
                }
            }
        }
    }
}

/** Un titre commencé : son image, l'avancement dessus, puis son nom et l'épisode. */
@Composable
private fun CarteReprise(reprise: Reprise, modifier: Modifier, onClick: () -> Unit) {
    val element = reprise.element
    Carte(
        onClick = onClick,
        rapport = 196f / 76f,
        modifier = modifier,
        legende = { choisi ->
            Texte(element.titre, Modifier.padding(top = 6.dp, start = 2.dp), taille = 14.sp, gras = true, couleur = if (choisi) Couleurs.focus else Couleurs.texte)
            if (element.sousTitre.isNotBlank()) {
                Texte(element.sousTitre, Modifier.padding(start = 2.dp), taille = 12.sp, couleur = Couleurs.texteDoux)
            }
        },
    ) {
        if (element.image.isNotEmpty()) {
            AsyncImage(
                model = element.image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -0.6f),
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xB3000000))))
        // l'avancement
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 9.dp, vertical = 7.dp)
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0x66FFFFFF)),
        ) {
            val part = if (reprise.duree > 0) (reprise.position.toFloat() / reprise.duree).coerceIn(0.02f, 1f) else 0f
            Box(Modifier.fillMaxWidth(part).height(3.dp).background(Couleurs.accent))
        }
    }
}

private fun salut(): String {
    val heure = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return if (heure >= 18 || heure < 5) "Bonsoir" else "Bonjour"
}

@Composable
fun Heure() {
    val format = remember { SimpleDateFormat("HH:mm", Locale.FRANCE) }
    var heure by remember { mutableStateOf(format.format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            heure = format.format(Date())
            delay(15_000)
        }
    }
    Texte(heure, taille = 15.sp)
}
