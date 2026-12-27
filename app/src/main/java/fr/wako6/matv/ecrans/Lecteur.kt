package fr.wako6.matv.ecrans

import android.content.Context
import android.graphics.Color as CouleurAndroid
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import fr.wako6.matv.donnees.Preferences
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.SousTitres
import fr.wako6.matv.donnees.enCours
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.Texte
import kotlinx.coroutines.delay

/** Délai avant de demander une chaîne : en zappant vite, seule la dernière est demandée au fournisseur. */
private const val PAUSE_ZAPPING = 350L
private const val DUREE_BANDEAU = 4_000L
private const val DUREE_PARCOURS = 7_000L   // le bandeau reste plus longtemps quand on y parcourt les chaînes
private const val VOISINES = 7              // chaînes montrées dans le bandeau, celle visée au milieu

/**
 * Lecture d'une chaîne en plein écran. Haut et bas (ou P+ et P-) changent de chaîne dans le bouquet,
 * OK montre le bandeau, Retour revient à la liste. Gauche et droite parcourent les chaînes du bouquet
 * dans le bandeau sans quitter celle que l'on regarde ; OK y va.
 *
 * Le fournisseur n'accepte qu'une connexion à la fois : il n'y a qu'un lecteur, arrêté avant chaque
 * changement de chaîne et dès que l'application quitte l'écran.
 */
@OptIn(UnstableApi::class)
@Composable
fun EcranLecteur(categorie: String, depart: Int) {
    val contexte = LocalContext.current
    val chaines = Session.chaines[categorie].orEmpty()
    if (chaines.isEmpty()) {
        Message("Cette chaîne n'est plus disponible")
        return
    }

    var rang by remember { mutableIntStateOf(depart.coerceIn(chaines.indices)) }
    var bandeau by remember { mutableStateOf(true) }
    var montrer by remember { mutableIntStateOf(0) }      // augmente à chaque demande d'afficher le bandeau
    var erreur by remember { mutableStateOf<String?>(null) }
    var attente by remember { mutableStateOf(true) }
    var relance by remember { mutableIntStateOf(0) }      // augmente pour redemander la même chaîne
    var secours by remember { mutableStateOf(false) }     // deuxième essai, en HLS
    var visee by remember { mutableStateOf<Int?>(null) }  // chaîne montrée du doigt dans le bandeau, sans y être
    val lecteur = remember { creerLecteur(contexte) }
    val touches = remember { FocusRequester() }
    val chaine = chaines[rang]
    val identifiant by rememberUpdatedState(chaine.id)

    DisposableEffect(lecteur) {
        val ecoute = object : Player.Listener {
            override fun onPlaybackStateChanged(etat: Int) {
                attente = etat == Player.STATE_BUFFERING
                if (etat == Player.STATE_READY) erreur = null
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!secours) {
                    // Certains fournisseurs ne servent une chaîne qu'en HLS : un second essai, un seul.
                    secours = true
                    lecteur.stop()
                    lecteur.setMediaItem(MediaItem.fromUri(Session.fournisseur().urlDirect(identifiant, "m3u8")))
                    lecteur.prepare()
                } else {
                    attente = false
                    erreur = "Cette chaîne ne répond pas pour le moment"
                    bandeau = true
                }
            }
        }
        lecteur.addListener(ecoute)
        onDispose {
            lecteur.removeListener(ecoute)
            lecteur.release()
        }
    }

    // Quand l'application passe en arrière-plan, la connexion au fournisseur est rendue.
    val vie = LocalLifecycleOwner.current
    DisposableEffect(vie) {
        var arrete = false
        val observateur = LifecycleEventObserver { _, evenement ->
            if (evenement == Lifecycle.Event.ON_STOP) {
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
        Session.retenirPosition(contexte, categorie, chaine.id)
        erreur = null
        secours = false
        attente = true
        lecteur.stop()
        delay(PAUSE_ZAPPING)
        lecteur.setMediaItem(MediaItem.fromUri(Session.fournisseur().urlDirect(chaine.id)))
        lecteur.prepare()
        lecteur.playWhenReady = true
    }

    LaunchedEffect(rang, montrer) {
        bandeau = true
        delay(if (visee != null) DUREE_PARCOURS else DUREE_BANDEAU)
        visee = null
        if (erreur == null) bandeau = false
    }

    LaunchedEffect(Unit) { runCatching { touches.requestFocus() } }

    // L'émission du moment, pour la chaîne regardée et pour celle que l'on vise dans le bandeau.
    val instant = maintenant()
    val pointee = chaines[visee ?: rang].id
    LaunchedEffect(pointee, bandeau) {
        if (bandeau) {
            delay(400)
            Session.lireGuide(pointee)
        }
    }
    fun emissionDe(id: String) = Session.guides[id]?.let { enCours(it.programmes, instant) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onKeyEvent { evenement ->
                if (evenement.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (evenement.key) {
                    Key.DirectionUp, Key.ChannelUp -> {
                        visee = null
                        rang = (rang + 1) % chaines.size
                        true
                    }
                    Key.DirectionDown, Key.ChannelDown -> {
                        visee = null
                        rang = (rang - 1 + chaines.size) % chaines.size
                        true
                    }
                    Key.DirectionRight, Key.DirectionLeft -> {
                        val pas = if (evenement.key == Key.DirectionRight) 1 else -1
                        // le premier appui ne fait que montrer le bandeau, sur la chaîne en cours
                        visee = if (bandeau || visee != null) ((visee ?: rang) + pas + chaines.size) % chaines.size else rang
                        montrer++
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        val cible = visee
                        visee = null
                        if (cible != null && cible != rang) rang = cible
                        else if (erreur != null) relance++
                        else montrer++
                        true
                    }
                    else -> false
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
        )

        if (bandeau) {
            val montree = visee ?: rang
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to Color.Black.copy(alpha = 0.7f), 1f to Color.Black.copy(alpha = 0.94f)))
                    .padding(start = Marges.cote, end = Marges.cote, top = 64.dp, bottom = Marges.haut - 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(chaine.logo, Modifier.size(width = 84.dp, height = 54.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Texte((rang + 1).toString(), taille = 24.sp, fort = true, couleur = Couleurs.accent)
                            Spacer(Modifier.width(12.dp))
                            Texte(chaine.nom, taille = 24.sp, fort = true, couleur = Couleurs.titre)
                        }
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (erreur == null && !attente) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(Couleurs.alerte))
                                Spacer(Modifier.width(7.dp))
                            }
                            Texte(
                                erreur ?: if (attente) "Chargement…" else "En direct",
                                taille = 14.sp,
                                couleur = if (erreur != null) Couleurs.alerte else Couleurs.texteDoux,
                            )
                            val emission = emissionDe(chaine.id)
                            if (erreur == null && emission != null) {
                                Texte("   ·   ", taille = 14.sp, couleur = Couleurs.texteDoux)
                                Texte(emission.titre, Modifier.weight(1f, fill = false), taille = 14.sp, gras = true)
                                Texte("   ${horaires(emission)}", taille = 14.sp, couleur = Couleurs.texteDoux)
                            }
                        }
                    }
                    Spacer(Modifier.width(20.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        val autre = visee?.takeIf { it != rang }
                        // ce que diffuse la chaîne visée, pour choisir avant d'y aller
                        autre?.let { emissionDe(chaines[it].id) }?.let { emission ->
                            Texte("${emission.titre}   ${horaires(emission)}", Modifier.widthIn(max = 300.dp), taille = 13.sp, gras = true)
                            Spacer(Modifier.height(2.dp))
                        }
                        Texte(
                            if (autre != null) "OK  regarder cette chaîne" else "▲ ▼  chaîne     ◀ ▶  parcourir",
                            taille = 12.sp,
                            couleur = Couleurs.texteDoux,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                // Les chaînes du bouquet autour de celle que l'on vise : contour blanc pour la visée,
                // trait champagne sous celle que l'on regarde.
                val nombre = minOf(VOISINES, chaines.size)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (ecart in 0 until nombre) {
                        val numero = (montree - nombre / 2 + ecart + chaines.size * 2) % chaines.size
                        val voisine = chaines[numero]
                        val pointee = numero == montree
                        Column(Modifier.width(108.dp).alpha(if (pointee) 1f else 0.62f)) {
                            val forme = RoundedCornerShape(8.dp)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .clip(forme)
                                    .background(Couleurs.surface)
                                    .border(2.dp, if (pointee) Couleurs.focus else Color.Transparent, forme)
                                    .padding(6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (voisine.logo.isEmpty()) {
                                    Texte(voisine.nom, taille = 11.sp, couleur = Couleurs.texteDoux, lignes = 2, centre = true)
                                } else {
                                    Logo(voisine.logo, Modifier.fillMaxSize())
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier.align(Alignment.CenterHorizontally).width(26.dp).height(2.dp)
                                    .background(if (numero == rang) Couleurs.accent else Color.Transparent),
                            )
                            Spacer(Modifier.height(3.dp))
                            Texte(
                                "${numero + 1}  ${voisine.nom}",
                                Modifier.fillMaxWidth(),
                                taille = 11.sp,
                                gras = pointee,
                                couleur = if (pointee) Couleurs.texte else Couleurs.texteDoux,
                                centre = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Le seul endroit où un lecteur est fabriqué : mêmes réglages pour le direct et pour les films. */
@OptIn(UnstableApi::class)
internal fun creerLecteur(contexte: Context): ExoPlayer {
    val source = DefaultHttpDataSource.Factory()
        .setUserAgent("Mozilla/5.0")
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(15_000)
    val lecteur = ExoPlayer.Builder(contexte)
        .setMediaSourceFactory(DefaultMediaSourceFactory(contexte).setDataSourceFactory(source))
        .build()
    // Quand un titre a plusieurs pistes, les réglages disent laquelle passe d'abord.
    val reglage = lecteur.trackSelectionParameters.buildUpon().setPreferredAudioLanguage(Preferences.audio.langue)
    when (Preferences.sousTitres) {
        SousTitres.DU_TITRE -> {}
        SousTitres.FRANCAIS -> reglage.setPreferredTextLanguage("fr")
        SousTitres.AUCUN -> reglage.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
    }
    lecteur.trackSelectionParameters = reglage.build()
    return lecteur
}
