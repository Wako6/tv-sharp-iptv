package fr.wako6.matv.ecrans

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.wako6.matv.Ecran
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.Tuile
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Accueil(ouvrir: (Ecran) -> Unit) {
    val premiere = remember { FocusRequester() }
    LaunchedEffect(Unit) { premiere.requestFocus() }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Marges.cote, vertical = Marges.haut),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Texte("Ma TV", taille = 22.sp, gras = true)
            Spacer(Modifier.weight(1f))
            Heure()
        }

        Spacer(Modifier.weight(1f))
        Texte("Que voulez-vous regarder ?", taille = 30.sp, gras = true)
        Spacer(Modifier.height(24.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Entree("TV en direct", "Les chaînes et le guide", Couleurs.accent, Modifier.weight(1f).focusRequester(premiere)) {
                ouvrir(Ecran.Direct)
            }
            Entree("Films", "Le catalogue à la demande", Color(0xFFFFB454), Modifier.weight(1f)) {
                ouvrir(Ecran.Films)
            }
            Entree("Séries", "Saisons et épisodes", Color(0xFF6FD08C), Modifier.weight(1f)) {
                ouvrir(Ecran.Series)
            }
        }

        Spacer(Modifier.height(28.dp))
        Tuile(onClick = { ouvrir(Ecran.Compte) }, arrondi = 22.dp) { selection ->
            Texte(
                "Réglages",
                Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                taille = 15.sp,
                couleur = if (selection) Couleurs.surFocus else Couleurs.texteDoux,
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Entree(titre: String, sousTitre: String, teinte: Color, modifier: Modifier, onClick: () -> Unit) {
    Tuile(onClick = onClick, modifier = modifier.height(150.dp)) { selection ->
        Column(Modifier.fillMaxSize().padding(22.dp)) {
            Box(
                Modifier
                    .size(width = 34.dp, height = 6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(teinte),
            )
            Spacer(Modifier.weight(1f))
            Texte(titre, taille = 26.sp, gras = true, couleur = if (selection) Couleurs.surFocus else Couleurs.texte)
            Spacer(Modifier.height(4.dp))
            Texte(sousTitre, taille = 14.sp, couleur = if (selection) Couleurs.surFocus else Couleurs.texteDoux)
        }
    }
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
    Texte(heure, taille = 18.sp, couleur = Couleurs.texteDoux)
}

/** Écran d'attente d'une partie pas encore écrite. */
@Composable
fun Bientot(titre: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Texte(titre, taille = 30.sp, gras = true)
        Spacer(Modifier.height(8.dp))
        Texte("Cette partie arrive bientôt. Appuyez sur Retour.", couleur = Couleurs.texteDoux)
        Spacer(Modifier.width(1.dp))
    }
}
