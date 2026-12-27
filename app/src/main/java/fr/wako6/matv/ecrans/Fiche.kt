package fr.wako6.matv.ecrans

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.wako6.matv.Ecran
import fr.wako6.matv.donnees.AVoir
import fr.wako6.matv.donnees.Episode
import fr.wako6.matv.donnees.Garde
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.donnees.Memoire
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Titre
import fr.wako6.matv.donnees.dureeLisible
import fr.wako6.matv.donnees.etiquettesDe
import fr.wako6.matv.donnees.horloge
import fr.wako6.matv.donnees.initiales
import fr.wako6.matv.donnees.nomsDe
import fr.wako6.matv.donnees.rangAProposer
import fr.wako6.matv.donnees.sansEtiquettes
import fr.wako6.matv.ui.Bouton
import fr.wako6.matv.ui.Carte
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.GrandTitre
import fr.wako6.matv.ui.Icone
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.PageDefilante
import fr.wako6.matv.ui.Pictogramme
import fr.wako6.matv.ui.Puce
import fr.wako6.matv.ui.Rangee
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.messageDe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val VOISINS = 18          // titres montrés sous une fiche de film
private val LARGEUR_TEXTE = 500.dp      // au-delà, le texte mordrait sur la partie claire de l'image

/** La fiche d'un film ou d'une série, ouverte depuis le catalogue ou l'accueil. */
@Composable
fun EcranFiche(genre: Genre, categorie: String, identifiant: String, ouvrir: (Ecran) -> Unit) {
    val cle = Session.cleTitres(genre, categorie)
    // Ouverte depuis la recherche ou « Ma liste », la fiche lit sa catégorie : elle y trouve les titres
    // voisins et, pour une série, le résumé et la grande image que la recherche ne garde pas.
    var illisible by remember { mutableStateOf(false) }
    LaunchedEffect(cle) {
        if (Session.titres[cle] == null) {
            try {
                Session.titres[cle] = withContext(Dispatchers.IO) {
                    if (genre == Genre.FILMS) Session.fournisseur().films(categorie) else Session.fournisseur().series(categorie)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                illisible = true
            }
        }
    }
    val liste = Session.titres[cle]
    val connu = Session.connus["${genre.name}:$identifiant"]
    val enAttente = liste == null && !illisible
    val titre = liste?.firstOrNull { it.id == identifiant }
        ?: connu?.takeIf { genre == Genre.FILMS || !enAttente }      // un film se montre sans attendre sa catégorie
    when {
        titre == null && enAttente -> Message("Chargement…")
        titre == null -> Message("Ce titre n'est plus disponible")
        genre == Genre.FILMS -> FicheFilm(titre, categorie, ouvrir)
        else -> FicheSerie(titre, categorie, ouvrir)
    }
}

/** Ajoute le titre à « Ma liste », ou l'en retire : le bouton dit où il en est. */
@Composable
private fun BoutonListe(genre: Genre, categorie: String, titre: Titre, onSelection: () -> Unit) {
    val contexte = LocalContext.current
    var garde by remember(genre, titre.id) { mutableStateOf(Memoire.dansLaListe(contexte, genre, titre.id)) }
    Bouton(
        if (garde) "Dans ma liste" else "Ma liste",
        { garde = Memoire.basculer(contexte, Garde(genre, categorie, titre)) },
        icone = if (garde) Icone.COCHE else Icone.PLUS,
        onSelection = onSelection,
    )
}

/** '2024  ·  1 h 52  ·  ★ 7,4  ·  Action, Drame' : seuls les éléments connus sont écrits. */
private fun ligneInfos(annee: Int, duree: Int, note: Double, genre: String, suite: String = ""): String = listOf(
    if (annee > 0) annee.toString() else "",
    dureeLisible(duree),
    if (note > 0) "★ " + "%.1f".format(note).replace('.', ',') else "",
    genre.replace("&amp;", "&").split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(3).joinToString(", "),
    suite,
).filter { it.isNotBlank() }.joinToString("  ·  ")

/**
 * Le haut d'une fiche : la grande image du titre sur toute la largeur, fondue dans la page à gauche et
 * en bas, et le texte posé dessus. Sans grande image, l'affiche en tient lieu : très estompée en fond,
 * et entière à droite.
 */
@Composable
private fun EnTete(fond: String, affiche: String, hauteur: Dp, contenu: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = hauteur)) {
        val image = fond.ifEmpty { affiche }
        if (image.isNotEmpty()) {
            AsyncImage(
                model = image,
                contentDescription = null,
                modifier = Modifier.matchParentSize().alpha(if (fond.isEmpty()) 0.3f else 1f),
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0.4f, -0.5f),
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(0f to Couleurs.fond, 0.36f to Couleurs.fond.copy(alpha = 0.84f), 0.78f to Color.Transparent),
            ),
        )
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Couleurs.fond)))
        if (fond.isEmpty() && affiche.isNotEmpty()) {
            AsyncImage(
                model = affiche,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 84.dp)
                    .height(hauteur - 56.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = Marges.contenu, top = 44.dp, bottom = 12.dp),
            content = contenu,
        )
        Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 28.dp)) { Heure() }
    }
}

/** Les mentions du titre ([VOSTFR], [4K]…) en petites pastilles, et « Déjà vu » le cas échéant. */
@Composable
private fun Pastilles(titre: String, vu: Boolean) {
    val mentions = etiquettesDe(titre).split('·').map { it.trim() }.filter { it.isNotEmpty() }
    if (mentions.isEmpty() && !vu) return
    Spacer(Modifier.height(7.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val forme = RoundedCornerShape(4.dp)
        for (mention in mentions) {
            Texte(
                mention,
                Modifier.border(1.dp, Color(0x80FFFFFF), forme).padding(horizontal = 6.dp, vertical = 1.dp),
                taille = 11.sp,
                gras = true,
            )
        }
        if (vu) {
            Row(
                Modifier.clip(forme).background(Color(0x33F5C97A)).padding(horizontal = 6.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pictogramme(Icone.COCHE, taille = 10.dp, couleur = Couleurs.accent)
                Spacer(Modifier.width(4.dp))
                Texte("Déjà vu", taille = 11.sp, gras = true, couleur = Couleurs.accent)
            }
        }
    }
}

/** Les comédiens : leurs initiales dans un rond, faute de photo chez le fournisseur, puis leur nom. */
@Composable
private fun Distribution(noms: List<String>) {
    Column(Modifier.fillMaxWidth().padding(start = Marges.contenu, end = 28.dp, top = 8.dp, bottom = 8.dp)) {
        Texte("Distribution", taille = 16.sp, fort = true)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            for (nom in noms) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Couleurs.surfaceHaute).border(1.dp, Couleurs.trait, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Texte(initiales(nom), taille = 12.sp, gras = true, couleur = Couleurs.accent)
                    }
                    Spacer(Modifier.width(8.dp))
                    Texte(nom, taille = 13.sp)
                }
            }
        }
    }
}

private fun ouvrirBandeAnnonce(contexte: Context, identifiant: String) {
    runCatching {
        contexte.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$identifiant")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Composable
private fun FicheFilm(titre: Titre, categorie: String, ouvrir: (Ecran) -> Unit) {
    val contexte = LocalContext.current
    val cle = "film:${titre.id}"
    val position = remember { Memoire.position(contexte, cle) }
    val vu = remember { Memoire.vu(contexte, cle) }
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
    val categorieLue = Session.titres[Session.cleTitres(Genre.FILMS, categorie)]
    val voisins = remember(categorieLue, titre.id) { categorieLue.orEmpty().filter { it.id != titre.id }.take(VOISINS) }
    val lire = { depuisLeDebut: Boolean ->
        val element = AVoir(
            cle, sansEtiquettes(titre.titre), if (titre.annee > 0) titre.annee.toString() else "", "movie", titre.id, titre.extension,
            image = fiche?.fond.orEmpty().ifEmpty { titre.affiche },
        )
        ouvrir(Ecran.LecteurVod(listOf(element), 0, depuisLeDebut))
    }

    PageDefilante { page ->
        EnTete(fiche?.fond.orEmpty(), titre.affiche, hauteur = 372.dp) {
            GrandTitre(sansEtiquettes(titre.titre), Modifier.widthIn(max = LARGEUR_TEXTE), lignes = 2)
            Spacer(Modifier.height(6.dp))
            Texte(
                ligneInfos(titre.annee.takeIf { it > 0 } ?: (fiche?.annee ?: 0), fiche?.duree ?: 0, titre.note, fiche?.genre.orEmpty()),
                taille = 14.sp,
            )
            Pastilles(titre.titre, vu)
            if (!fiche?.resume.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Texte(fiche?.resume.orEmpty(), Modifier.widthIn(max = LARGEUR_TEXTE), taille = 14.sp, lignes = 4)
            }
            if (!fiche?.realisateur.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Texte("De ${fiche?.realisateur}", taille = 13.sp, couleur = Couleurs.texteDoux)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (position > 0) {
                    Bouton(
                        "Reprendre à ${horloge(position)}", { lire(false) }, Modifier.focusRequester(principal),
                        icone = Icone.LECTURE, principal = true, onSelection = page::remonter,
                    )
                    Bouton("Depuis le début", { lire(true) }, icone = Icone.DEBUT, onSelection = page::remonter)
                } else {
                    Bouton(
                        "Regarder", { lire(true) }, Modifier.focusRequester(principal),
                        icone = Icone.LECTURE, principal = true, onSelection = page::remonter,
                    )
                }
                BoutonListe(Genre.FILMS, categorie, titre, page::remonter)
                val extrait = fiche?.bandeAnnonce.orEmpty()
                if (extrait.isNotEmpty()) {
                    Bouton("Bande-annonce", { ouvrirBandeAnnonce(contexte, extrait) }, icone = Icone.EXTRAIT, onSelection = page::remonter)
                }
            }
        }

        val noms = remember(fiche?.casting) { nomsDe(fiche?.casting.orEmpty(), 6) }
        if (noms.isNotEmpty()) Distribution(noms)

        if (voisins.isNotEmpty()) {
            Rangee("Dans la même catégorie", page) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 7.dp, bottom = 4.dp),
                ) {
                    items(voisins, key = { it.id }) { voisin ->
                        Affiche(voisin, Modifier.width(132.dp)) { ouvrir(Ecran.Fiche(Genre.FILMS, categorie, voisin.id)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun FicheSerie(titre: Titre, categorie: String, ouvrir: (Ecran) -> Unit) {
    val contexte = LocalContext.current
    var erreur by remember { mutableStateOf<String?>(null) }
    var essai by remember { mutableIntStateOf(0) }
    LaunchedEffect(titre.id, essai) {
        if (Session.episodes[titre.id] == null) {
            erreur = null
            try {
                Session.episodes[titre.id] = withContext(Dispatchers.IO) { Session.fournisseur().episodes(titre.id) }
            } catch (e: CancellationException) {
                throw e      // l'écran ou la catégorie a changé : ce n'est pas une panne
            } catch (e: Exception) {
                erreur = messageDe(e)
            }
        }
    }
    val saisons = Session.episodes[titre.id]
    val tous = remember(saisons) { saisons?.values?.flatten().orEmpty() }

    // L'épisode proposé : le dernier ouvert, ou le suivant s'il a été vu jusqu'au bout.
    val propose = remember(tous) {
        val dernier = Memoire.dernierEpisode(contexte, titre.id)
        val fini = dernier != null && Memoire.vu(contexte, "episode:$dernier") && Memoire.position(contexte, "episode:$dernier") == 0L
        tous.getOrNull(rangAProposer(tous.map { it.id }, dernier, fini))
    }
    var saison by remember(propose?.id) { mutableIntStateOf(propose?.saison ?: 1) }
    val principal = remember { FocusRequester() }
    LaunchedEffect(propose?.id) { if (propose != null) prendreSelection(principal) }

    val lire = { episode: Episode ->
        val file = tous.map { e ->
            val nom = e.titre.ifEmpty { "Épisode ${e.numero}" }
            AVoir(
                "episode:${e.id}", sansEtiquettes(titre.titre), "Saison ${e.saison}  ·  Épisode ${e.numero}  ·  $nom", "series", e.id, e.extension, titre.id,
                image = e.image.ifEmpty { titre.fond.ifEmpty { titre.affiche } },
            )
        }
        ouvrir(Ecran.LecteurVod(file, tous.indexOfFirst { it.id == episode.id }.coerceAtLeast(0), false))
    }

    PageDefilante { page ->
        EnTete(titre.fond, titre.affiche, hauteur = 262.dp) {
            GrandTitre(sansEtiquettes(titre.titre), Modifier.widthIn(max = LARGEUR_TEXTE), lignes = 2)
            Spacer(Modifier.height(6.dp))
            val nombre = saisons?.size ?: 0
            Texte(
                ligneInfos(titre.annee, 0, titre.note, titre.genre, if (nombre > 1) "$nombre saisons" else if (nombre == 1) "1 saison" else ""),
                taille = 14.sp,
            )
            Pastilles(titre.titre, vu = false)
            if (titre.resume.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Texte(titre.resume, Modifier.widthIn(max = LARGEUR_TEXTE), taille = 14.sp, lignes = 3)
            }
            val noms = remember(titre.casting) { nomsDe(titre.casting, 4) }
            if (noms.isNotEmpty()) {
                Spacer(Modifier.height(5.dp))
                Texte("Avec ${noms.joinToString(", ")}", Modifier.widthIn(max = LARGEUR_TEXTE), taille = 13.sp, couleur = Couleurs.texteDoux)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (propose != null) {
                    val reprendre = remember(propose.id) { Memoire.position(contexte, "episode:${propose.id}") > 0 }
                    Bouton(
                        "${if (reprendre) "Reprendre" else "Regarder"}  S${propose.saison} · É${propose.numero}",
                        { lire(propose) },
                        Modifier.focusRequester(principal),
                        icone = Icone.LECTURE,
                        principal = true,
                        onSelection = page::remonter,
                    )
                }
                BoutonListe(Genre.SERIES, categorie, titre, page::remonter)
            }
        }

        when {
            saisons == null && erreur != null -> Box(Modifier.fillMaxWidth().height(220.dp)) { Message(erreur ?: "", bouton = "Réessayer") { essai++ } }
            saisons == null -> Texte("Chargement des épisodes…", Modifier.padding(start = Marges.contenu, top = 18.dp), couleur = Couleurs.texteDoux)
            propose == null -> Texte("Aucun épisode pour cette série", Modifier.padding(start = Marges.contenu, top = 18.dp), couleur = Couleurs.texteDoux)
            else -> Rangee(null, page) {
                Episodes(titre, saisons, saison, propose, { saison = it }, lire)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** Les saisons en pastilles, puis les épisodes de la saison choisie en cartes, et le résumé de celui que l'on survole. */
@Composable
private fun Episodes(
    serie: Titre,
    saisons: Map<Int, List<Episode>>,
    saison: Int,
    propose: Episode,
    choisirSaison: (Int) -> Unit,
    lire: (Episode) -> Unit,
) {
    val contexte = LocalContext.current
    val versSaison = remember { FocusRequester() }
    var survole by remember { mutableStateOf<Episode?>(null) }

    // En remontant des épisodes, on retombe sur la saison affichée.
    LazyRow(
        modifier = Modifier.focusRestorer(versSaison),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 2.dp, bottom = 6.dp),
    ) {
        items(saisons.keys.toList(), key = { it }) { numero ->
            Puce(
                "Saison $numero",
                active = numero == saison,
                modifier = if (numero == saison) Modifier.focusRequester(versSaison) else Modifier,
                onSelection = { choisirSaison(numero) },
            )
        }
    }
    key(saison) {
        val episodes = saisons[saison].orEmpty()
        val depart = if (saison == propose.saison) episodes.indexOfFirst { it.id == propose.id }.coerceAtLeast(0) else 0
        LazyRow(
            state = rememberLazyListState(initialFirstVisibleItemIndex = depart),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 8.dp, bottom = 4.dp),
        ) {
            itemsIndexed(episodes, key = { _, e -> e.id }) { _, episode ->
                CarteEpisode(
                    episode = episode,
                    image = episode.image.ifEmpty { serie.fond },
                    avancement = remember(episode.id) { Memoire.avancement(contexte, "episode:${episode.id}") },
                    vu = remember(episode.id) { Memoire.vu(contexte, "episode:${episode.id}") },
                    modifier = Modifier.width(196.dp),
                    onSelection = { survole = episode },
                    onClick = { lire(episode) },
                )
            }
        }
    }
    Texte(
        survole?.takeIf { it.saison == saison }?.resume.orEmpty().ifBlank { " " },
        Modifier.padding(start = Marges.contenu, end = 28.dp, top = 4.dp).widthIn(max = 640.dp).heightIn(min = 36.dp),
        taille = 13.sp,
        couleur = Couleurs.texteDoux,
        lignes = 2,
    )
}

/** Un épisode : son image, l'avancement ou la coche « vu » dessus, puis son numéro, son titre et sa durée. */
@Composable
private fun CarteEpisode(
    episode: Episode,
    image: String,
    avancement: Float,
    vu: Boolean,
    modifier: Modifier,
    onSelection: () -> Unit,
    onClick: () -> Unit,
) {
    Carte(
        onClick = onClick,
        rapport = 16f / 9f,
        modifier = modifier,
        onSelection = onSelection,
        legende = { choisi ->
            Texte(
                "${episode.numero}. ${episode.titre.ifEmpty { "Épisode ${episode.numero}" }}",
                Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                taille = 13.sp,
                gras = true,
                couleur = if (choisi) Couleurs.focus else Couleurs.texte,
            )
            Texte(dureeLisible(episode.duree).ifEmpty { " " }, Modifier.padding(horizontal = 2.dp), taille = 11.sp, couleur = Couleurs.texteDoux)
        },
    ) {
        // Le numéro reste dessous : il tient lieu d'image quand il n'y en a pas, ou qu'elle ne charge pas.
        Texte(episode.numero.toString(), taille = 30.sp, gras = true, couleur = Couleurs.texteDoux)
        if (image.isNotEmpty()) {
            AsyncImage(model = image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        // un épisode vu s'assombrit
        if (vu && avancement == 0f) Box(Modifier.fillMaxSize().background(Color(0x80070B14)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xB3000000))))
        if (avancement > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 9.dp, vertical = 7.dp)
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0x66FFFFFF)),
            ) {
                Box(Modifier.fillMaxWidth(avancement.coerceIn(0.02f, 1f)).height(3.dp).background(Couleurs.accent))
            }
        } else if (vu) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(7.dp).size(20.dp).clip(CircleShape).background(Couleurs.accent),
                contentAlignment = Alignment.Center,
            ) {
                Pictogramme(Icone.COCHE, taille = 12.dp, couleur = Couleurs.surFocus)
            }
        }
    }
}
