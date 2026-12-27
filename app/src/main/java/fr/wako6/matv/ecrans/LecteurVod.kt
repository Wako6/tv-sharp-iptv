package fr.wako6.matv.ecrans

import android.graphics.Color as CouleurAndroid
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import fr.wako6.matv.donnees.AVoir
import fr.wako6.matv.donnees.Memoire
import fr.wako6.matv.donnees.Preferences
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.horloge
import fr.wako6.matv.donnees.nomDePiste
import fr.wako6.matv.ui.Bouton
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Icone
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Pictogramme
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.Tuile
import kotlinx.coroutines.delay

private const val DUREE_BARRE = 4_000L
private const val DUREE_BARRE_BOUTONS = 8_000L  // la barre reste plus longtemps quand on est sur ses boutons
private const val PAUSE_AVANT_SAUT = 450L       // en maintenant gauche ou droite, un seul saut est demandé à la fin

/** Les volets qui s'ouvrent à droite, depuis les boutons de la barre. */
private enum class Volet(val titre: String) { EPISODES("Épisodes"), AUDIO("Audio"), SOUS_TITRES("Sous-titres") }

/** Une piste audio ou de sous-titres du titre en cours. */
private class Piste(val nom: String, val langue: String?, val choisie: Boolean, val lisible: Boolean, val groupe: TrackGroup, val rang: Int)

/** Une ligne d'un volet. `active` : peut être choisie. */
private class Ligne(val libelle: String, val choisie: Boolean, val active: Boolean = true)

@OptIn(UnstableApi::class)
private fun pistesDe(pistes: Tracks, genre: Int): List<Piste> {
    val liste = mutableListOf<Piste>()
    for (groupe in pistes.groups) {
        if (groupe.type != genre) continue
        for (rang in 0 until groupe.length) {
            val format = groupe.getTrackFormat(rang)
            liste += Piste(
                nom = nomDePiste(format.language, format.label, if (genre == C.TRACK_TYPE_AUDIO) format.channelCount else 0, liste.size + 1),
                langue = format.language,
                choisie = groupe.isTrackSelected(rang),
                lisible = groupe.isTrackSupported(rang),
                groupe = groupe.mediaTrackGroup,
                rang = rang,
            )
        }
    }
    return liste
}

/**
 * Lecture d'un film, ou d'une suite d'épisodes à partir de `depart`. OK met en pause, gauche et
 * droite reculent et avancent (de plus en plus vite si la touche reste enfoncée), Retour quitte.
 * Bas mène aux boutons de la barre : épisodes, épisode suivant, audio, sous-titres ; Haut en revient.
 * La position est gardée : on la retrouve dans la fiche. À la fin d'un épisode, le suivant démarre.
 */
@OptIn(UnstableApi::class)
@Composable
fun EcranLecteurVod(liste: List<AVoir>, depart: Int, depuisLeDebut: Boolean, fermer: () -> Unit) {
    val contexte = LocalContext.current
    var rang by remember { mutableIntStateOf(depart.coerceIn(liste.indices)) }
    val element = liste[rang]
    val cle by rememberUpdatedState(element.cle)
    val courant by rememberUpdatedState(element)
    val lecteur = remember { creerLecteur(contexte) }
    val touches = remember { FocusRequester() }

    var barre by remember { mutableStateOf(true) }
    var montrer by remember { mutableIntStateOf(0) }       // augmente à chaque demande d'afficher la barre
    var relance by remember { mutableIntStateOf(0) }       // augmente pour redemander le même titre
    var premier by remember { mutableStateOf(true) }
    var erreur by remember { mutableStateOf<String?>(null) }
    var attente by remember { mutableStateOf(true) }
    var enLecture by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duree by remember { mutableLongStateOf(0L) }
    var cible by remember { mutableStateOf<Long?>(null) }  // où l'on va sauter, tant que la touche est enfoncée

    var volet by remember { mutableStateOf<Volet?>(null) }
    var dernierVolet by remember { mutableStateOf<Volet?>(null) }
    var dansBoutons by remember { mutableStateOf(false) }  // la sélection est sur un bouton de la barre
    var versBoutons by remember { mutableIntStateOf(0) }   // augmente pour y envoyer la sélection
    var audios by remember { mutableStateOf(emptyList<Piste>()) }
    var textes by remember { mutableStateOf(emptyList<Piste>()) }
    val boutons = remember { Volet.entries.associateWith { FocusRequester() } }
    val entree = if (liste.size > 1) Volet.EPISODES else Volet.AUDIO

    val retenir = {
        val total = lecteur.duration
        if (total > 0) Memoire.retenirTitre(contexte, courant, lecteur.currentPosition, total)
    }

    DisposableEffect(lecteur) {
        val ecoute = object : Player.Listener {
            override fun onPlaybackStateChanged(etat: Int) {
                attente = etat == Player.STATE_BUFFERING
                if (etat == Player.STATE_READY) erreur = null
                if (etat == Player.STATE_ENDED) {
                    Memoire.terminer(contexte, cle)
                    if (rang < liste.lastIndex && Preferences.enchainer) rang++ else fermer()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                audios = pistesDe(tracks, C.TRACK_TYPE_AUDIO)
                textes = pistesDe(tracks, C.TRACK_TYPE_TEXT)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                enLecture = playWhenReady
            }

            override fun onPlayerError(error: PlaybackException) {
                attente = false
                erreur = "Ce titre ne peut pas être lu pour le moment"
                barre = true
            }
        }
        lecteur.addListener(ecoute)
        onDispose {
            retenir()
            lecteur.removeListener(ecoute)
            lecteur.release()
        }
    }

    // En arrière-plan, la connexion au fournisseur est rendue ; au retour, on reprend où l'on était.
    val vie = LocalLifecycleOwner.current
    DisposableEffect(vie) {
        var arrete = false
        val observateur = LifecycleEventObserver { _, evenement ->
            if (evenement == Lifecycle.Event.ON_STOP) {
                retenir()
                lecteur.stop()
                arrete = true
            } else if (evenement == Lifecycle.Event.ON_START && arrete) {
                arrete = false
                relance++
            }
        }
        vie.lifecycle.addObserver(observateur)
        onDispose { vie.lifecycle.removeObserver(observateur) }
    }

    LaunchedEffect(rang, relance) {
        erreur = null
        attente = true
        cible = null
        val debut = if (premier && depuisLeDebut) 0L else Memoire.position(contexte, element.cle)
        premier = false
        element.serie?.let { Memoire.retenirEpisode(contexte, it, element.id) }
        val fournisseur = Session.fournisseur()
        val adresse = if (element.dossier == "movie") fournisseur.urlFilm(element.id, element.extension)
        else fournisseur.urlEpisode(element.id, element.extension)
        lecteur.stop()
        lecteur.setMediaItem(MediaItem.fromUri(adresse), debut)
        lecteur.prepare()
        lecteur.playWhenReady = true
    }

    LaunchedEffect(Unit) {
        while (true) {
            position = lecteur.currentPosition
            lecteur.duration.takeIf { it > 0 }?.let { duree = it }
            delay(500)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            if (lecteur.isPlaying) retenir()
        }
    }
    LaunchedEffect(cible) {
        val saut = cible ?: return@LaunchedEffect
        delay(PAUSE_AVANT_SAUT)
        lecteur.seekTo(saut)
        position = saut
        cible = null
        montrer++
    }
    // La barre s'efface d'elle-même en lecture ; jamais en pause, ni tant qu'un volet est ouvert.
    LaunchedEffect(rang, montrer, enLecture, volet) {
        barre = true
        if (enLecture && volet == null) {
            delay(DUREE_BARRE)
            if (dansBoutons) delay(DUREE_BARRE_BOUTONS - DUREE_BARRE)
            if (erreur == null && cible == null) {
                if (dansBoutons) runCatching { touches.requestFocus() }
                barre = false
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { touches.requestFocus() } }
    LaunchedEffect(versBoutons) { if (versBoutons > 0) prendreSelection(boutons.getValue(entree)) }
    // Un volet qui se ferme rend la sélection au bouton qui l'avait ouvert.
    LaunchedEffect(volet) {
        val ferme = dernierVolet
        dernierVolet = volet
        if (volet == null && ferme != null) prendreSelection(boutons.getValue(ferme))
    }

    // Retour ferme d'abord le volet ouvert. Sinon la position est gardée avant de quitter : la fiche
    // qui revient à l'écran la lit aussitôt, avant que ce lecteur ne soit démonté.
    val retour = {
        if (volet != null) {
            volet = null
        } else {
            retenir()
            fermer()
        }
    }
    BackHandler { retour() }

    val basculer = {
        if (erreur != null) relance++ else if (lecteur.playWhenReady) lecteur.pause() else lecteur.play()
    }
    val choisirAudio = { piste: Piste ->
        lecteur.trackSelectionParameters = lecteur.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(piste.langue ?: "fr")
            .setOverrideForType(TrackSelectionOverride(piste.groupe, piste.rang))
            .build()
    }
    // Le choix vaut aussi pour les épisodes suivants : la langue voulue est retenue, ou l'absence de sous-titres.
    val choisirTexte = { piste: Piste? ->
        val reglage = lecteur.trackSelectionParameters.buildUpon()
        lecteur.trackSelectionParameters = if (piste == null) {
            reglage.clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        } else {
            reglage.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setPreferredTextLanguage(piste.langue)
                .setOverrideForType(TrackSelectionOverride(piste.groupe, piste.rang))
                .build()
        }
    }

    val sauter = { sens: Int, repetitions: Int ->
        if (duree > 0) {
            val pas = when {
                repetitions > 20 -> 60_000L
                repetitions > 6 -> 30_000L
                else -> 10_000L
            }
            cible = ((cible ?: lecteur.currentPosition) + sens * pas).coerceIn(0L, (duree - 2_000).coerceAtLeast(0L))
            barre = true
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // toute touche remontre la barre
            .onPreviewKeyEvent { evenement ->
                if (evenement.type == KeyEventType.KeyDown) montrer++
                false
            }
            .onKeyEvent { evenement ->
                // Retour est servi ici : sinon, quand la sélection est sur un bouton ou dans un volet,
                // le système s'en sert pour la ramener sur l'image et la touche ne ferme plus rien.
                if (evenement.key == Key.Back || evenement.key == Key.Escape) {
                    if (evenement.type == KeyEventType.KeyUp) retour()
                    return@onKeyEvent true
                }
                if (evenement.type != KeyEventType.KeyDown) return@onKeyEvent false
                val touche = evenement.key
                val repetitions = evenement.nativeKeyEvent.repeatCount
                // les touches de lecture de la télécommande servent partout
                when (touche) {
                    Key.MediaPlayPause -> return@onKeyEvent true.also { basculer() }
                    Key.MediaPlay -> return@onKeyEvent true.also { lecteur.play() }
                    Key.MediaPause -> return@onKeyEvent true.also { lecteur.pause() }
                    Key.MediaFastForward -> return@onKeyEvent true.also { sauter(1, repetitions) }
                    Key.MediaRewind -> return@onKeyEvent true.also { sauter(-1, repetitions) }
                }
                when {
                    // dans un volet : gauche le referme, le reste est à lui
                    volet != null -> if (touche == Key.DirectionLeft) true.also { volet = null } else false
                    // sur les boutons de la barre : haut rend la main à la lecture
                    dansBoutons -> when (touche) {
                        Key.DirectionUp -> true.also { runCatching { touches.requestFocus() } }
                        Key.DirectionDown -> true
                        else -> false
                    }
                    else -> when (touche) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> true.also { basculer() }
                        Key.DirectionRight -> true.also { sauter(1, repetitions) }
                        Key.DirectionLeft -> true.also { sauter(-1, repetitions) }
                        Key.DirectionDown -> true.also {
                            barre = true
                            versBoutons++
                        }
                        Key.DirectionUp -> true
                        else -> false
                    }
                }
            }
            .focusRequester(touches)
            .focusable(),
    ) {
        AndroidView(
            factory = { vue ->
                PlayerView(vue).apply {
                    useController = false
                    player = lecteur
                    keepScreenOn = true
                    isFocusable = false
                    descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    setShutterBackgroundColor(CouleurAndroid.BLACK)
                }
            },
            modifier = Modifier.fillMaxSize(),
            // les sous-titres passent au-dessus de la barre quand elle est là
            update = { vue -> vue.subtitleView?.setBottomPaddingFraction(if (barre) 0.44f else 0.08f) },
        )

        if (!enLecture && !attente && erreur == null) {
            Box(
                Modifier.align(Alignment.Center).size(72.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Pictogramme(Icone.PAUSE, taille = 30.dp)
            }
        }

        if (barre) {
            val montree = cible ?: position
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black.copy(alpha = 0.72f), 1f to Color.Black.copy(alpha = 0.94f)))
                    .padding(start = Marges.cote, end = Marges.cote, top = 70.dp, bottom = Marges.haut - 4.dp),
            ) {
                Texte(element.titre, taille = 25.sp, fort = true, couleur = Couleurs.titre)
                if (element.sousTitre.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Texte(element.sousTitre, taille = 14.sp, couleur = Couleurs.texteDoux)
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.25f)),
                ) {
                    val part = if (duree > 0) (montree.toFloat() / duree).coerceIn(0f, 1f) else 0f
                    Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(Couleurs.accent))
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Texte(horloge(montree), taille = 14.sp)
                    Spacer(Modifier.weight(1f))
                    Texte(
                        erreur ?: when {
                            attente -> "Chargement…"
                            !enLecture -> "En pause"
                            else -> ""
                        },
                        taille = 14.sp,
                        couleur = if (erreur != null) Couleurs.alerte else Couleurs.texteDoux,
                    )
                    Spacer(Modifier.weight(1f))
                    Texte(if (duree > 0) horloge(duree) else "", taille = 14.sp, couleur = Couleurs.texteDoux)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().onFocusChanged { dansBoutons = it.hasFocus },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Texte(
                        if (dansBoutons) "▲  retour à la lecture" else "OK  pause     ◀ ▶  10 s     ▼  options",
                        taille = 12.sp,
                        couleur = Couleurs.texteDoux,
                    )
                    Spacer(Modifier.weight(1f))
                    val ouvrirVolet = { lequel: Volet -> volet = if (volet == lequel) null else lequel }
                    if (liste.size > 1) {
                        Bouton("Épisodes", { ouvrirVolet(Volet.EPISODES) }, Modifier.focusRequester(boutons.getValue(Volet.EPISODES)), icone = Icone.EPISODES)
                    }
                    if (rang < liste.lastIndex) {
                        Bouton(
                            "Épisode suivant",
                            {
                                // la sélection revient d'abord à la lecture : ce bouton disparaît au dernier épisode
                                runCatching { touches.requestFocus() }
                                retenir()
                                rang++
                            },
                            icone = Icone.SUIVANT,
                        )
                    }
                    Bouton("Audio", { ouvrirVolet(Volet.AUDIO) }, Modifier.focusRequester(boutons.getValue(Volet.AUDIO)), icone = Icone.AUDIO)
                    Bouton(
                        "Sous-titres", { ouvrirVolet(Volet.SOUS_TITRES) }, Modifier.focusRequester(boutons.getValue(Volet.SOUS_TITRES)),
                        icone = Icone.SOUS_TITRES,
                    )
                }
            }
        }

        when (volet) {
            Volet.EPISODES -> VoletDuLecteur(
                "Épisodes",
                liste.mapIndexed { numero, episode -> Ligne(episode.sousTitre.ifBlank { episode.titre }, numero == rang) },
            ) { choix ->
                if (choix != rang) {
                    retenir()
                    rang = choix
                }
                volet = null
            }
            Volet.AUDIO -> VoletDuLecteur(
                "Audio",
                audios.map { Ligne(if (it.lisible) it.nom else "${it.nom}  ·  non lisible sur cette télé", it.choisie, it.lisible) }
                    .ifEmpty { listOf(Ligne("Aucune piste audio", choisie = false, active = false)) },
            ) { choix ->
                audios.getOrNull(choix)?.let(choisirAudio)
                volet = null
            }
            Volet.SOUS_TITRES -> VoletDuLecteur(
                "Sous-titres",
                listOf(Ligne("Désactivés", textes.none { it.choisie })) + textes.map { Ligne(it.nom, it.choisie, it.lisible) },
            ) { choix ->
                choisirTexte(textes.getOrNull(choix - 1))
                volet = null
            }
            null -> Unit
        }
    }
}

/**
 * Un volet de choix, à droite de l'image. La sélection y arrive sur la ligne en cours et n'en sort pas
 * avec les flèches : Gauche ou Retour le referment.
 */
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Suppress("DEPRECATION")
@Composable
private fun BoxScope.VoletDuLecteur(titre: String, lignes: List<Ligne>, choisir: (Int) -> Unit) {
    val depart = lignes.indexOfFirst { it.choisie }.coerceAtLeast(0)
    val versDepart = remember { FocusRequester() }
    LaunchedEffect(Unit) { prendreSelection(versDepart) }
    Column(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .width(340.dp)
            .background(Couleurs.fond.copy(alpha = 0.95f))
            .focusProperties {
                exit = { sens ->
                    when (sens) {
                        FocusDirection.Left, FocusDirection.Right, FocusDirection.Up, FocusDirection.Down -> FocusRequester.Cancel
                        else -> FocusRequester.Default
                    }
                }
            }
            .focusGroup()
            .padding(start = 20.dp, end = 20.dp, top = Marges.haut + 4.dp),
    ) {
        Texte(titre, Modifier.padding(start = 12.dp), taille = 20.sp, fort = true, couleur = Couleurs.titre)
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            state = rememberLazyListState(initialFirstVisibleItemIndex = (depart - 3).coerceAtLeast(0)),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 30.dp),
        ) {
            itemsIndexed(lignes) { rang, ligne ->
                Tuile(
                    onClick = { if (ligne.active) choisir(rang) },
                    modifier = Modifier.fillMaxWidth().then(if (rang == depart) Modifier.focusRequester(versDepart) else Modifier),
                    arrondi = 8.dp,
                    grossir = 1f,
                    couleur = Color.Transparent,
                ) { choisi ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Texte(
                            ligne.libelle,
                            Modifier.weight(1f),
                            taille = 14.sp,
                            gras = ligne.choisie,
                            couleur = if (choisi) Couleurs.surFocus else if (ligne.active) Couleurs.texte else Couleurs.texteDoux,
                            lignes = 2,
                        )
                        if (ligne.choisie) {
                            Spacer(Modifier.width(8.dp))
                            Pictogramme(Icone.COCHE, taille = 14.dp, couleur = if (choisi) Couleurs.surFocus else Couleurs.accent)
                        }
                    }
                }
            }
        }
    }
}
