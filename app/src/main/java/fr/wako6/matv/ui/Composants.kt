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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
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
    val fond = Color(0xFF070B14)
    val rail = Color(0xFF080C15)
    val surface = Color(0xFF101623)
    val surfaceHaute = Color(0xFF1A2232)
    val focus = Color(0xFFFFFFFF)
    val surFocus = Color(0xFF0A0E17)
    val texte = Color(0xFFF4F1EA)
    val titre = Color(0xFFF6E9D7)        // les grands titres, d'un blanc chaud
    val texteDoux = Color(0xFFA4ACBA)
    val accent = Color(0xFFF5C97A)       // champagne : progression, repères, élément actif
    val trait = Color(0x4DFFFFFF)        // contour des boutons et des pastilles au repos
    val alerte = Color(0xFFFF6B6B)
}

/** Marges qui tiennent le contenu loin des bords de la dalle (surbalayage). */
object Marges {
    val cote = 48.dp        // écrans en pleine largeur
    val contenu = 24.dp     // écrans placés à droite du menu latéral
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
    fort: Boolean = false,
    espacement: TextUnit = TextUnit.Unspecified,
) {
    BasicText(
        text = texte,
        modifier = modifier,
        style = TextStyle(
            color = couleur,
            fontSize = taille,
            fontWeight = if (fort) FontWeight.Bold else if (gras) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = if (centre) TextAlign.Center else TextAlign.Start,
            letterSpacing = espacement,
        ),
        maxLines = lignes,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Le grand titre d'un écran ou d'une œuvre. */
@Composable
fun GrandTitre(texte: String, modifier: Modifier = Modifier, taille: TextUnit = 34.sp, lignes: Int = 1) {
    BasicText(
        text = texte,
        modifier = modifier,
        style = TextStyle(
            color = Couleurs.titre,
            fontSize = taille,
            lineHeight = taille * 1.08f,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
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

/**
 * Un bouton en forme de pilule. Avec la sélection il devient blanc plein ; au repos il n'a qu'un
 * contour, un peu plus marqué pour l'action principale.
 */
@Composable
fun Bouton(
    libelle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icone: Icone? = null,
    principal: Boolean = false,
    onSelection: () -> Unit = {},
) {
    var choisi by remember { mutableStateOf(false) }
    val echelle by animateFloatAsState(if (choisi) 1.06f else 1f, label = "bouton")
    val forme = RoundedCornerShape(10.dp)
    val encre = if (choisi) Couleurs.surFocus else Couleurs.texte
    Row(
        modifier
            .graphicsLayer {
                scaleX = echelle
                scaleY = echelle
            }
            .onFocusChanged {
                if (it.isFocused && !choisi) onSelection()
                choisi = it.isFocused
            }
            .clip(forme)
            .background(if (choisi) Couleurs.focus else if (principal) Color(0x26FFFFFF) else Color.Transparent)
            .border(1.dp, if (choisi) Couleurs.focus else if (principal) Color(0x99FFFFFF) else Couleurs.trait, forme)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) {
            Pictogramme(icone, taille = 14.dp, couleur = encre)
            Spacer(Modifier.width(8.dp))
        }
        Texte(libelle, taille = 14.sp, gras = true, couleur = encre)
    }
}

/**
 * Une pastille de filtre (catégorie, saison). Blanche avec la sélection ; celle qui est active sans
 * avoir la sélection reste marquée, pour que l'on sache toujours quelle liste on regarde.
 */
@Composable
fun Puce(
    libelle: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onSelection: () -> Unit = {},
    onClick: () -> Unit = {},
) {
    var choisi by remember { mutableStateOf(false) }
    val forme = RoundedCornerShape(10.dp)
    Box(
        modifier
            .onFocusChanged {
                if (it.isFocused && !choisi) onSelection()
                choisi = it.isFocused
            }
            .clip(forme)
            .background(if (choisi) Couleurs.focus else if (active) Couleurs.surfaceHaute else Color.Transparent)
            .border(1.dp, if (choisi) Couleurs.focus else if (active) Couleurs.accent else Couleurs.trait, forme)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        Texte(
            libelle,
            Modifier.padding(horizontal = 15.dp, vertical = 6.dp),
            taille = 13.sp,
            gras = choisi || active,
            couleur = if (choisi) Couleurs.surFocus else if (active) Couleurs.titre else Couleurs.texte,
        )
    }
}

/**
 * Une image que l'on peut choisir (affiche, vignette), sa légende dessous. Avec la sélection, l'image
 * s'entoure de blanc et l'ensemble grossit un peu. `rapport` : largeur de l'image sur sa hauteur.
 */
@Composable
fun Carte(
    onClick: () -> Unit,
    rapport: Float,
    modifier: Modifier = Modifier,
    onSelection: () -> Unit = {},
    legende: @Composable ColumnScope.(choisi: Boolean) -> Unit = {},
    image: @Composable BoxScope.() -> Unit,
) {
    var choisi by remember { mutableStateOf(false) }
    val echelle by animateFloatAsState(if (choisi) 1.05f else 1f, label = "carte")
    val forme = RoundedCornerShape(8.dp)
    Column(
        modifier
            .graphicsLayer {
                scaleX = echelle
                scaleY = echelle
            }
            .onFocusChanged {
                if (it.isFocused && !choisi) onSelection()
                choisi = it.isFocused
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(rapport)
                .clip(forme)
                .background(Couleurs.surfaceHaute)
                .border(if (choisi) 2.dp else 1.dp, if (choisi) Couleurs.focus else Color(0x1AFFFFFF), forme),
            contentAlignment = Alignment.Center,
            content = image,
        )
        legende(choisi)
    }
}

/** Le texte à montrer pour une erreur : jamais celui d'une exception inconnue, qui peut contenir une adresse. */
fun messageDe(erreur: Throwable): String = when (erreur) {
    is fr.wako6.matv.donnees.Refus, is fr.wako6.matv.donnees.Indisponible -> erreur.message ?: "Catalogue indisponible pour le moment"
    else -> "Catalogue indisponible pour le moment"
}
