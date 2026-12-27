package fr.wako6.matv.ecrans

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.wako6.matv.donnees.MAX_PROFILS
import fr.wako6.matv.donnees.Profil
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.initiale
import fr.wako6.matv.donnees.nomParDefaut
import fr.wako6.matv.ui.Bouton
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.GrandTitre
import fr.wako6.matv.ui.Icone
import fr.wako6.matv.ui.Logo
import fr.wako6.matv.ui.Pictogramme
import fr.wako6.matv.ui.Texte

/** Les couleurs des pastilles de profil ; un profil garde le rang de la sienne. */
val COULEURS_DE_PROFIL = listOf(
    Color(0xFFF5C97A), Color(0xFF7CC4F5), Color(0xFF86E0B0), Color(0xFFF59A8E), Color(0xFFC0A8F7), Color(0xFFF2A65A),
)

fun couleurDeProfil(rang: Int): Color = COULEURS_DE_PROFIL[rang.mod(COULEURS_DE_PROFIL.size)]

/** La pastille d'un profil : sa couleur, son initiale. */
@Composable
fun PastilleDeProfil(nom: String, couleur: Int, taille: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(taille).clip(CircleShape).background(couleurDeProfil(couleur)), contentAlignment = Alignment.Center) {
        Texte(initiale(nom), taille = (taille.value * 0.42f).sp, gras = true, couleur = Couleurs.surFocus)
    }
}

private const val NOUVEAU = -1

/**
 * « Qui regarde ? » : le choix du profil, en plein écran. Il s'ouvre au démarrage dès qu'il y a
 * plusieurs profils, et depuis la pastille au bas du menu. « Gérer les profils » fait de chaque
 * pastille une porte vers sa fiche : nom, couleur, retrait.
 */
@Composable
fun EcranProfils(choisi: () -> Unit) {
    val contexte = LocalContext.current
    var gestion by remember { mutableStateOf(false) }
    var ouvert by remember { mutableStateOf<Int?>(null) }
    var vise by remember { mutableStateOf(Session.profilActif) }      // le profil sur lequel la sélection se pose

    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        Logo(Modifier.padding(start = 22.dp, top = 16.dp))
        val numero = ouvert
        if (numero == null) {
            BackHandler(enabled = gestion) { gestion = false }
            ChoixDuProfil(
                gestion,
                vise = Session.profils.firstOrNull { it.id == vise }?.id ?: Session.profils.first().id,
                surGestion = { gestion = !gestion },
                ouvrir = { ouvert = it },
                prendre = {
                    Session.choisirProfil(contexte, it)
                    choisi()
                },
            )
        } else {
            val fermer: (Int?) -> Unit = {
                if (it != null) vise = it
                ouvert = null
            }
            BackHandler { fermer(null) }
            key(numero) { FicheDeProfil(Session.profils.firstOrNull { it.id == numero }, fermer) }
        }
    }
}

@Composable
private fun ChoixDuProfil(gestion: Boolean, vise: Int, surGestion: () -> Unit, ouvrir: (Int) -> Unit, prendre: (Int) -> Unit) {
    val versVise = remember { FocusRequester() }
    LaunchedEffect(Unit) { prendreSelection(versVise) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        GrandTitre(if (gestion) "Gérer les profils" else "Qui regarde ?", taille = 34.sp)
        Spacer(Modifier.height(6.dp))
        Texte(
            if (gestion) "Choisissez le profil à modifier." else "Chacun retrouve son historique, sa liste et ses préférences de lecture.",
            taille = 14.sp,
            couleur = Couleurs.texteDoux,
        )
        Spacer(Modifier.height(34.dp))
        Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            for (profil in Session.profils) {
                Rond(
                    profil.nom,
                    couleurDeProfil(profil.couleur),
                    lettre = initiale(profil.nom),
                    mention = if (gestion) "Modifier" else null,
                    modifier = if (profil.id == vise) Modifier.focusRequester(versVise) else Modifier,
                ) { if (gestion) ouvrir(profil.id) else prendre(profil.id) }
            }
            if (Session.profils.size < MAX_PROFILS) {
                Rond("Ajouter", Couleurs.surfaceHaute, lettre = null, mention = null) { ouvrir(NOUVEAU) }
            }
        }
        Spacer(Modifier.height(34.dp))
        Bouton(if (gestion) "Terminé" else "Gérer les profils", onClick = surGestion)
    }
}

/** Une grande pastille et son nom : un profil, ou « Ajouter » (sans lettre, avec un plus). */
@Composable
private fun Rond(nom: String, couleur: Color, lettre: String?, mention: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var choisi by remember { mutableStateOf(false) }
    val echelle by animateFloatAsState(if (choisi) 1.1f else 1f, label = "profil")
    Column(
        modifier
            .width(116.dp)
            .onFocusChanged { choisi = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .size(92.dp)
                .graphicsLayer {
                    scaleX = echelle
                    scaleY = echelle
                }
                .clip(CircleShape)
                .background(couleur)
                .border(3.dp, if (choisi) Couleurs.focus else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (lettre != null) Texte(lettre, taille = 38.sp, gras = true, couleur = Couleurs.surFocus)
            else Pictogramme(Icone.PLUS, taille = 30.dp, couleur = Couleurs.texte)
        }
        Spacer(Modifier.height(14.dp))
        Texte(nom, taille = 15.sp, gras = choisi, couleur = if (choisi) Couleurs.titre else Couleurs.texteDoux, centre = true)
        Texte(mention.orEmpty(), Modifier.padding(top = 2.dp), taille = 12.sp, couleur = Couleurs.accent)
    }
}

/** La fiche d'un profil, ou d'un profil à créer (`profil` nul) : son nom, sa couleur, son retrait. */
@OptIn(ExperimentalComposeUiApi::class)
@Suppress("DEPRECATION")
@Composable
private fun FicheDeProfil(profil: Profil?, fermer: (Int?) -> Unit) {
    val contexte = LocalContext.current
    var nom by remember { mutableStateOf(profil?.nom.orEmpty()) }
    // Pour un nouveau profil, la première couleur que personne ne porte.
    var couleur by remember {
        mutableStateOf(profil?.couleur ?: COULEURS_DE_PROFIL.indices.firstOrNull { rang -> Session.profils.none { it.couleur == rang } } ?: 0)
    }
    var aConfirmer by remember { mutableStateOf(false) }
    val versNom = remember { FocusRequester() }
    val versEnregistrer = remember { FocusRequester() }
    LaunchedEffect(Unit) { prendreSelection(versNom) }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        GrandTitre(if (profil == null) "Nouveau profil" else "Modifier le profil", taille = 30.sp)
        Spacer(Modifier.height(18.dp))
        PastilleDeProfil(nom, couleur, 78.dp)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.width(400.dp)) {
            Champ("Nom", nom, { nom = it.take(14) }, Modifier.focusRequester(versNom))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            COULEURS_DE_PROFIL.forEachIndexed { rang, teinte -> Teinte(teinte, rang == couleur) { couleur = rang } }
        }
        Spacer(Modifier.height(22.dp))
        // Bas, depuis les couleurs, mène au bouton qui enregistre.
        Row(
            Modifier.focusProperties { enter = { if (it == FocusDirection.Down) versEnregistrer else FocusRequester.Default } }.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Bouton("Enregistrer", modifier = Modifier.focusRequester(versEnregistrer), principal = true, onClick = {
                val propre = nom.trim().ifEmpty { profil?.nom ?: nomParDefaut("Profil", Session.profils.map { it.nom }) }
                fermer(Session.enregistrerProfil(contexte, profil?.id, propre, couleur))
            })
            Bouton("Annuler", onClick = { fermer(null) })
            if (profil != null && Session.profils.size > 1) {
                // Un retrait se demande deux fois : le bouton change de nom entre les deux.
                Bouton(if (aConfirmer) "Confirmer le retrait" else "Retirer", onClick = {
                    if (aConfirmer) {
                        Session.supprimerProfil(contexte, profil.id)
                        fermer(null)
                    } else {
                        aConfirmer = true
                    }
                })
            }
        }
        Texte(
            if (aConfirmer) "Son historique, sa liste et ses préférences de lecture seront effacés." else "",
            Modifier.padding(top = 12.dp),
            taille = 13.sp,
            couleur = Couleurs.alerte,
        )
    }
}

/** Une couleur à choisir ; celle du profil porte une coche. */
@Composable
private fun Teinte(teinte: Color, active: Boolean, onClick: () -> Unit) {
    var choisi by remember { mutableStateOf(false) }
    Box(
        Modifier
            .size(34.dp)
            .onFocusChanged { choisi = it.isFocused }
            .clip(CircleShape)
            .background(teinte)
            .border(3.dp, if (choisi) Couleurs.focus else Color.Transparent, CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (active) Pictogramme(Icone.COCHE, taille = 16.dp, couleur = Couleurs.surFocus)
    }
}
