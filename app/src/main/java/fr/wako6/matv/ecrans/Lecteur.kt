package fr.wako6.matv.ecrans

import android.content.Context
import android.graphics.Color as CouleurAndroid
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.Texte
import kotlinx.coroutines.delay

/** Délai avant de demander une chaîne : en zappant vite, seule la dernière est demandée au fournisseur. */
private const val PAUSE_ZAPPING = 350L
private const val DUREE_BANDEAU = 4_000L

/**
 * Lecture d'une chaîne en plein écran. Haut et bas (ou P+ et P-) changent de chaîne dans le bouquet,
 * OK montre le bandeau, Retour revient à la liste.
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
        delay(DUREE_BANDEAU)
        if (erreur == null) bandeau = false
    }

    LaunchedEffect(Unit) { runCatching { touches.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onKeyEvent { evenement ->
                if (evenement.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (evenement.key) {
                    Key.DirectionUp, Key.ChannelUp -> {
                        rang = (rang + 1) % chaines.size
                        true
                    }
                    Key.DirectionDown, Key.ChannelDown -> {
                        rang = (rang - 1 + chaines.size) % chaines.size
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (erreur != null) relance++ else montrer++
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
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = Marges.cote, bottom = Marges.haut + 8.dp)
                    .widthIn(max = 620.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Couleurs.fond.copy(alpha = 0.88f))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Texte((rang + 1).toString(), taille = 30.sp, gras = true, couleur = Couleurs.accent)
                Spacer(Modifier.width(16.dp))
                Logo(chaine.logo, Modifier.size(width = 78.dp, height = 50.dp))
                Spacer(Modifier.width(16.dp))
                Column {
                    Texte(chaine.nom, taille = 22.sp, gras = true)
                    Spacer(Modifier.height(2.dp))
                    Texte(
                        erreur ?: if (attente) "Chargement…" else "En direct",
                        taille = 15.sp,
                        couleur = if (erreur != null) Couleurs.alerte else Couleurs.texteDoux,
                    )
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
    // Quand un titre a plusieurs pistes, la française passe d'abord.
    lecteur.trackSelectionParameters = lecteur.trackSelectionParameters.buildUpon()
        .setPreferredAudioLanguage("fr")
        .build()
    return lecteur
}
