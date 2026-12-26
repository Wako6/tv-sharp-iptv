package fr.wako6.matv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import fr.wako6.matv.ecrans.Accueil
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.ecrans.AVoir
import fr.wako6.matv.ecrans.EcranCatalogue
import fr.wako6.matv.ecrans.EcranFiche
import fr.wako6.matv.ecrans.EcranLecteurVod
import fr.wako6.matv.ecrans.EcranCompte
import fr.wako6.matv.ecrans.EcranDirect
import fr.wako6.matv.ecrans.EcranLecteur
import fr.wako6.matv.ui.Couleurs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Session.charger(applicationContext)
        setContent { Application() }
    }
}

/** Les écrans de l'application. La pile ci-dessous dit où l'on est ; Retour en dépile un. */
sealed interface Ecran {
    data object Accueil : Ecran
    data object Direct : Ecran
    data object Compte : Ecran
    data class Lecteur(val categorie: String, val rang: Int) : Ecran
    data class Catalogue(val genre: Genre) : Ecran
    data class Fiche(val genre: Genre, val categorie: String, val identifiant: String) : Ecran
    data class LecteurVod(val liste: List<AVoir>, val rang: Int, val depuisLeDebut: Boolean) : Ecran
}

@Composable
fun Application() {
    val pile = remember { mutableStateListOf<Ecran>(Ecran.Accueil) }
    val ouvrir: (Ecran) -> Unit = { pile.add(it) }
    val fermer: () -> Unit = { if (pile.size > 1) pile.removeAt(pile.lastIndex) }
    BackHandler(enabled = pile.size > 1) { fermer() }

    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        when (val ecran = pile.last()) {
            Ecran.Accueil -> Accueil(ouvrir)
            Ecran.Direct -> EcranDirect(ouvrir)
            Ecran.Compte -> EcranCompte()
            is Ecran.Lecteur -> EcranLecteur(ecran.categorie, ecran.rang)
            is Ecran.Catalogue -> EcranCatalogue(ecran.genre, ouvrir)
            is Ecran.Fiche -> EcranFiche(ecran.genre, ecran.categorie, ecran.identifiant, ouvrir)
            is Ecran.LecteurVod -> EcranLecteurVod(ecran.liste, ecran.rang, ecran.depuisLeDebut, fermer)
        }
    }
}
