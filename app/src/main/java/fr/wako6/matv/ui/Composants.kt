package fr.wako6.matv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Couleurs de l'application. Tout écran les prend ici, jamais en dur. */
object Couleurs {
    val fond = Color(0xFF0B0D12)
    val surface = Color(0xFF171A21)
    val surfaceHaute = Color(0xFF222733)
    val focus = Color(0xFFF2F4F8)
    val surFocus = Color(0xFF0B0D12)
    val texte = Color(0xFFF2F4F8)
    val texteDoux = Color(0xFF9AA3B2)
    val accent = Color(0xFF4F8CFF)
    val alerte = Color(0xFFFF6B6B)
}

/** Marges qui tiennent le contenu loin des bords de la dalle (surbalayage). */
object Marges {
    val cote = 48.dp
    val haut = 27.dp
}

@Composable
fun Texte(
    texte: String,
    modifier: Modifier = Modifier,
    taille: TextUnit = 16.sp,
    couleur: Color = Couleurs.texte,
    gras: Boolean = false,
    lignes: Int = 1,
    centre: Boolean = false,
) {
    BasicText(
        text = texte,
        modifier = modifier,
        style = TextStyle(
            color = couleur,
            fontSize = taille,
            fontWeight = if (gras) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = if (centre) TextAlign.Center else TextAlign.Start,
        ),
        maxLines = lignes,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Élément que la télécommande peut sélectionner. Quand il a la sélection, il s'éclaircit et grossit
 * un peu : c'est le seul repère de l'utilisateur, il doit se voir de loin.
 */
@Composable
fun Tuile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    arrondi: Dp = 14.dp,
    grossir: Float = 1.05f,
    couleur: Color = Couleurs.surface,
    onSelection: () -> Unit = {},
    contenu: @Composable BoxScope.(selection: Boolean) -> Unit,
) {
    var selection by remember { mutableStateOf(false) }
    val echelle by animateFloatAsState(if (selection) grossir else 1f, label = "tuile")
    val forme = RoundedCornerShape(arrondi)
    Box(
        modifier
            .graphicsLayer {
                scaleX = echelle
                scaleY = echelle
            }
            .onFocusChanged {
                if (it.isFocused && !selection) onSelection()
                selection = it.isFocused
            }
            .clip(forme)
            .background(if (selection) Couleurs.focus else couleur)
            .border(2.dp, if (selection) Couleurs.focus else Color.Transparent, forme)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        contenu(selection)
    }
}

/** Un message au milieu de l'écran, avec au plus un bouton. Jamais de texte technique ici. */
@Composable
fun Message(texte: String, bouton: String? = null, detail: String? = null, onClick: () -> Unit = {}) {
    val selection = remember { FocusRequester() }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 120.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Texte(texte, taille = 24.sp, gras = true, lignes = 2, centre = true)
        if (detail != null) {
            Spacer(Modifier.height(8.dp))
            Texte(detail, couleur = Couleurs.texteDoux, lignes = 3, centre = true)
        }
        if (bouton != null) {
            Spacer(Modifier.height(24.dp))
            LaunchedEffect(Unit) { runCatching { selection.requestFocus() } }
            Bouton(bouton, onClick, Modifier.focusRequester(selection))
        }
    }
}

@Composable
fun Bouton(libelle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Tuile(onClick = onClick, modifier = modifier, arrondi = 24.dp) { choisi ->
        Texte(
            libelle,
            Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
            taille = 17.sp,
            gras = true,
            couleur = if (choisi) Couleurs.surFocus else Couleurs.texte,
        )
    }
}

/** Le texte à montrer pour une erreur : jamais celui d'une exception inconnue, qui peut contenir une adresse. */
fun messageDe(erreur: Throwable): String = when (erreur) {
    is fr.wako6.matv.donnees.Refus, is fr.wako6.matv.donnees.Indisponible -> erreur.message ?: "Catalogue indisponible pour le moment"
    else -> "Catalogue indisponible pour le moment"
}
