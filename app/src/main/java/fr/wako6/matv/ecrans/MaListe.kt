package fr.wako6.matv.ecrans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.wako6.matv.Ecran
import fr.wako6.matv.donnees.Garde
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.donnees.Memoire
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.ui.GrandTitre
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Message
import fr.wako6.matv.ui.Texte

private const val COLONNES = 6

private fun nomDe(garde: Garde) = "${garde.genre.name}:${garde.titre.id}"

/** « Ma liste » : les films puis les séries que l'on a gardés depuis leur fiche, le dernier ajout d'abord. */
@Composable
fun EcranMaListe(ouvrir: (Ecran) -> Unit) {
    val contexte = LocalContext.current
    val liste = remember { Memoire.liste(contexte) }
    if (liste.isEmpty()) {
        Message(
            "Votre liste est vide",
            detail = "Sur la fiche d'un film ou d'une série, le bouton « Ma liste » l'ajoute ici.",
        )
        return
    }

    // Les lignes de la grille : le nom d'un genre, puis ses titres.
    val lignes: List<Any> = remember {
        Genre.entries.flatMap { genre ->
            val titres = liste.filter { it.genre == genre }
            if (titres.isEmpty()) emptyList() else listOf<Any>(genre.libelle) + titres
        }
    }
    // De retour d'une fiche : on se replace sur le titre que l'on avait ouvert, s'il est toujours dans la liste.
    val depart = remember {
        val retour = Session.retourListe
        lignes.indexOfFirst { it is Garde && nomDe(it) == retour }.takeIf { it >= 0 } ?: lignes.indexOfFirst { it is Garde }
    }
    val versDepart = remember { FocusRequester() }
    LaunchedEffect(Unit) { prendreSelection(versDepart) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = Marges.contenu, end = 28.dp, top = 12.dp)) {
            GrandTitre("Ma liste", taille = 34.sp)
            Spacer(Modifier.weight(1f))
            Heure()
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(COLONNES),
            state = rememberLazyGridState(initialFirstVisibleItemIndex = (depart - COLONNES).coerceAtLeast(0)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = Marges.contenu, end = 28.dp, top = 6.dp, bottom = 40.dp),
        ) {
            items(
                count = lignes.size,
                key = { rang -> lignes[rang].let { if (it is Garde) nomDe(it) else "titre:$it" } },
                span = { rang -> GridItemSpan(if (lignes[rang] is Garde) 1 else maxLineSpan) },
            ) { rang ->
                when (val ligne = lignes[rang]) {
                    is Garde -> Affiche(ligne.titre, if (rang == depart) Modifier.focusRequester(versDepart) else Modifier) {
                        Session.retourListe = nomDe(ligne)
                        Session.connaitre(ligne.genre, ligne.titre)
                        ouvrir(Ecran.Fiche(ligne.genre, ligne.categorie, ligne.titre.id))
                    }
                    else -> Texte(ligne.toString(), Modifier.padding(top = 4.dp), taille = 16.sp, fort = true)
                }
            }
        }
    }
}
