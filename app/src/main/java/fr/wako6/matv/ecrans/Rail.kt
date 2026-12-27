package fr.wako6.matv.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Icone
import fr.wako6.matv.ui.Logo
import fr.wako6.matv.ui.Pictogramme

/** Les grandes parties de l'application, dans l'ordre du menu latéral. */
enum class Section(val icone: Icone, val libelle: String) {
    ACCUEIL(Icone.ACCUEIL, "Accueil"),
    RECHERCHE(Icone.RECHERCHE, "Recherche"),
    FILMS(Icone.FILMS, "Films"),
    SERIES(Icone.SERIES, "Séries"),
    DIRECT(Icone.DIRECT, "TV en direct"),
    LISTE(Icone.LISTE, "Ma liste"),
    REGLAGES(Icone.REGLAGES, "Réglages"),
}

val LARGEUR_RAIL = 66.dp

/**
 * Le cadre des écrans principaux : le menu latéral à gauche, l'écran à droite. Gauche, depuis le bord
 * d'un écran, mène au menu ; OK sur une entrée ouvre sa partie, et sur la pastille du bas le choix du profil.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Suppress("DEPRECATION")
@Composable
fun Cadre(section: Section, aller: (Section) -> Unit, profils: () -> Unit, contenu: @Composable () -> Unit) {
    // En entrant dans le menu, on tombe toujours sur l'entrée de la partie affichée.
    val versActive = remember { FocusRequester() }
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .width(LARGEUR_RAIL)
                .fillMaxHeight()
                .background(Couleurs.rail)
                .padding(top = 16.dp, bottom = 20.dp)
                .focusProperties { enter = { versActive } }
                .focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Logo()
            Spacer(Modifier.height(26.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                for (entree in Section.entries) {
                    EntreeDuRail(entree, entree == section, if (entree == section) Modifier.focusRequester(versActive) else Modifier) { aller(entree) }
                }
            }
            Spacer(Modifier.weight(1f))
            ProfilDuRail(profils)
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0x14FFFFFF)))
        Box(Modifier.weight(1f).fillMaxHeight()) { contenu() }
    }
}

/** Au bas du menu, la pastille du profil qui regarde : OK ouvre « Qui regarde ? ». */
@Composable
private fun ProfilDuRail(onClick: () -> Unit) {
    var choisi by remember { mutableStateOf(false) }
    val profil = Session.profil
    Box(
        Modifier
            .size(38.dp)
            .onFocusChanged { choisi = it.isFocused }
            .clip(CircleShape)
            .background(if (choisi) Couleurs.focus else Color.Transparent)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PastilleDeProfil(profil.nom, profil.couleur, 30.dp)
    }
}

@Composable
private fun EntreeDuRail(entree: Section, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var choisi by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        // le repère de la partie où l'on se trouve
        Box(
            Modifier
                .size(width = 2.dp, height = 30.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(if (active) Couleurs.accent else Color.Transparent),
        )
        Spacer(Modifier.width(6.dp))
        Box(
            modifier
                .size(width = 46.dp, height = 36.dp)
                .onFocusChanged { choisi = it.isFocused }
                .clip(RoundedCornerShape(9.dp))
                .background(if (choisi) Couleurs.focus else if (active) Couleurs.surface else Color.Transparent)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Pictogramme(
                entree.icone,
                taille = 19.dp,
                couleur = if (choisi) Couleurs.surFocus else if (active) Couleurs.accent else Couleurs.texte,
            )
        }
        Spacer(Modifier.width(8.dp))
    }
}
