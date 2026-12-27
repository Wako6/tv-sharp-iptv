package fr.wako6.matv

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import fr.wako6.matv.ecrans.Accueil
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.donnees.AVoir
import fr.wako6.matv.donnees.Ouverture
import fr.wako6.matv.donnees.Preferences
import fr.wako6.matv.ecrans.Cadre
import fr.wako6.matv.ecrans.Section
import fr.wako6.matv.ecrans.EcranCatalogue
import fr.wako6.matv.ecrans.EcranFiche
import fr.wako6.matv.ecrans.EcranMaListe
import fr.wako6.matv.ecrans.EcranRecherche
import fr.wako6.matv.ecrans.EcranLecteurVod
import fr.wako6.matv.ecrans.EcranReglages
import fr.wako6.matv.ecrans.EcranProfils
import fr.wako6.matv.ecrans.EcranDirect
import fr.wako6.matv.ecrans.EcranLecteur
import fr.wako6.matv.ui.Couleurs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Session.charger(applicationContext)
        Preferences.charger(applicationContext)
        setContent { Application() }
    }
}

/** Les écrans de l'application. La pile ci-dessous dit où l'on est ; Retour en dépile un. */
sealed interface Ecran {
    data object Accueil : Ecran
    data object Direct : Ecran
    data object Recherche : Ecran
    data object Liste : Ecran
    data object Compte : Ecran
    data object Profils : Ecran
    data class Lecteur(val categorie: String, val rang: Int) : Ecran
    data class Catalogue(val genre: Genre) : Ecran
    data class Fiche(val genre: Genre, val categorie: String, val identifiant: String) : Ecran
    data class LecteurVod(val liste: List<AVoir>, val rang: Int, val depuisLeDebut: Boolean) : Ecran
}

/** La partie du menu latéral à laquelle appartient un écran ; null pour un lecteur ou le choix du profil, qui prennent tout l'écran. */
fun sectionDe(ecran: Ecran): Section? = when (ecran) {
    Ecran.Accueil -> Section.ACCUEIL
    Ecran.Direct -> Section.DIRECT
    Ecran.Recherche -> Section.RECHERCHE
    Ecran.Liste -> Section.LISTE
    Ecran.Compte -> Section.REGLAGES
    is Ecran.Catalogue -> if (ecran.genre == Genre.FILMS) Section.FILMS else Section.SERIES
    is Ecran.Fiche -> if (ecran.genre == Genre.FILMS) Section.FILMS else Section.SERIES
    is Ecran.Lecteur, is Ecran.LecteurVod, Ecran.Profils -> null
}

private fun racineDe(section: Section): Ecran = when (section) {
    Section.ACCUEIL -> Ecran.Accueil
    Section.RECHERCHE -> Ecran.Recherche
    Section.LISTE -> Ecran.Liste
    Section.FILMS -> Ecran.Catalogue(Genre.FILMS)
    Section.SERIES -> Ecran.Catalogue(Genre.SERIES)
    Section.DIRECT -> Ecran.Direct
    Section.REGLAGES -> Ecran.Compte
}

/** Les écrans du départ. Ouverture sur la TV en direct, si les réglages le demandent : l'accueil reste dessous, pour Retour. */
private fun depart(): List<Ecran> =
    if (Preferences.ouverture == Ouverture.DIRECT && Session.acces.complet) listOf(Ecran.Accueil, Ecran.Direct) else listOf(Ecran.Accueil)

@Composable
fun Application() {
    val pile = remember {
        mutableStateListOf<Ecran>().apply {
            addAll(depart())
            // À plusieurs, la télé demande d'abord qui regarde. Retour garde le profil de la dernière fois.
            if (Session.profils.size > 1) add(Ecran.Profils)
        }
    }
    val ouvrir: (Ecran) -> Unit = { pile.add(it) }
    val fermer: () -> Unit = { if (pile.size > 1) pile.removeAt(pile.lastIndex) }
    // Le menu latéral ouvre une partie à sa racine ; Retour ramène alors à l'accueil.
    val aller: (Section) -> Unit = { section ->
        val racine = racineDe(section)
        if (pile.last() != racine) {
            Session.retourAccueil = null
            Session.retourRecherche = null
            Session.retourListe = null
            pile.clear()
            pile.add(Ecran.Accueil)
            if (racine != Ecran.Accueil) pile.add(racine)
        }
    }
    BackHandler(enabled = pile.size > 1) { fermer() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Couleurs.fond)
            .onPreviewKeyEvent {
                Session.dernierAppui = SystemClock.uptimeMillis()
                false
            },
    ) {
        val ecran = pile.last()
        val section = sectionDe(ecran)
        if (section == null) {
            when (ecran) {
                is Ecran.Lecteur -> EcranLecteur(ecran.categorie, ecran.rang)
                is Ecran.LecteurVod -> EcranLecteurVod(ecran.liste, ecran.rang, ecran.depuisLeDebut, fermer)
                // Le profil choisi, tout repart du départ : l'accueil et les listes sont les siens.
                Ecran.Profils -> EcranProfils {
                    pile.clear()
                    pile.addAll(depart())
                }
                else -> {}
            }
        } else {
            Cadre(section, aller, { ouvrir(Ecran.Profils) }) {
                // Chaque écran repart de zéro : Films puis Séries ne partagent rien.
                key(ecran) {
                    when (ecran) {
                        Ecran.Accueil -> Accueil(ouvrir)
                        Ecran.Direct -> EcranDirect(ouvrir)
                        Ecran.Recherche -> EcranRecherche(ouvrir)
                        Ecran.Liste -> EcranMaListe(ouvrir)
                        Ecran.Compte -> EcranReglages()
                        is Ecran.Catalogue -> EcranCatalogue(ecran.genre, ouvrir)
                        is Ecran.Fiche -> EcranFiche(ecran.genre, ecran.categorie, ecran.identifiant, ouvrir)
                        else -> {}
                    }
                }
            }
        }
    }
}
