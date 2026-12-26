package fr.wako6.matv.ecrans

import android.graphics.Color as CouleurAndroid
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.ui.Modifier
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import fr.wako6.matv.donnees.Memoire
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.horloge
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Texte
import kotlinx.coroutines.delay

/** Un film ou un épisode à lire. `dossier` vaut « movie » ou « series », comme chez le fournisseur. */
data class AVoir(
    val cle: String,            // « film:12 » ou « episode:34 » : sous cette clé est gardée la position
    val titre: String,
    val sousTitre: String,
    val dossier: String,
    val id: String,
    val extension: String,
    val serie: String? = null,
)

private const val DUREE_BARRE = 4_000L
private const val PAUSE_AVANT_SAUT = 450L   // en maintenant gauche ou droite, un seul saut est demandé à la fin

/**
 * Lecture d'un film, ou d'une suite d'épisodes à partir de `depart`. OK met en pause, gauche et
 * droite reculent et avancent (de plus en plus vite si la touche reste enfoncée), Retour quitte.
 * La position est gardée : on la retrouve dans la fiche. À la fin d'un épisode, le suivant démarre.
 */
@OptIn(UnstableApi::class)
@Composable
fun EcranLecteurVod(liste: List<AVoir>, depart: Int, depuisLeDebut: Boolean, fermer: () -> Unit) {
    val contexte = LocalContext.current
    var rang by remember { mutableIntStateOf(depart.coerceIn(liste.indices)) }
    val element = liste[rang]
    val cle by rememberUpdatedState(element.cle)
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

    val retenir = {
        val total = lecteur.duration
        if (total > 0) Memoire.retenir(contexte, cle, lecteur.currentPosition, total)
    }

    DisposableEffect(lecteur) {
        val ecoute = object : Player.Listener {
            override fun onPlaybackStateChanged(etat: Int) {
                attente = etat == Player.STATE_BUFFERING
                if (etat == Player.STATE_READY) erreur = null
                if (etat == Player.STATE_ENDED) {
                    Memoire.oublier(contexte, cle)
                    if (rang < liste.lastIndex) rang++ else fermer()
                }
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
    LaunchedEffect(rang, montrer, enLecture) {
        barre = true
        if (enLecture) {
            delay(DUREE_BARRE)
            if (erreur == null && cible == null) barre = false
        }
    }
    LaunchedEffect(Unit) { runCatching { touches.requestFocus() } }

    // La position est gardée avant de quitter : la fiche qui revient à l'écran la lit aussitôt,
    // avant que ce lecteur ne soit démonté.
    BackHandler {
        retenir()
        fermer()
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
            .onKeyEvent { evenement ->
                if (evenement.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (evenement.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause -> {
                        if (erreur != null) relance++ else if (lecteur.playWhenReady) lecteur.pause() else lecteur.play()
                        montrer++
                        true
                    }
                    Key.MediaPlay -> {
                        lecteur.play()
                        montrer++
                        true
                    }
                    Key.MediaPause -> {
                        lecteur.pause()
                        montrer++
                        true
                    }
                    Key.DirectionRight, Key.MediaFastForward -> {
                        sauter(1, evenement.nativeKeyEvent.repeatCount)
                        true
                    }
                    Key.DirectionLeft, Key.MediaRewind -> {
                        sauter(-1, evenement.nativeKeyEvent.repeatCount)
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        montrer++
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

        if (barre) {
            val montree = cible ?: position
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))))
                    .padding(start = Marges.cote, end = Marges.cote, top = 60.dp, bottom = Marges.haut + 6.dp),
            ) {
                Texte(element.titre, taille = 26.sp, gras = true)
                if (element.sousTitre.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Texte(element.sousTitre, taille = 15.sp, couleur = Couleurs.texteDoux)
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.25f)),
                ) {
                    val part = if (duree > 0) (montree.toFloat() / duree).coerceIn(0f, 1f) else 0f
                    Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(Couleurs.accent))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Texte(horloge(montree), taille = 15.sp)
                    Spacer(Modifier.weight(1f))
                    Texte(
                        erreur ?: when {
                            attente -> "Chargement…"
                            !enLecture -> "En pause"
                            else -> ""
                        },
                        taille = 15.sp,
                        couleur = if (erreur != null) Couleurs.alerte else Couleurs.texteDoux,
                    )
                    Spacer(Modifier.weight(1f))
                    Texte(if (duree > 0) horloge(duree) else "", taille = 15.sp, couleur = Couleurs.texteDoux)
                }
            }
        }
    }
}
