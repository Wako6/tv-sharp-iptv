package fr.wako6.matv.ecrans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.wako6.matv.donnees.Categorie
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.Tuile
import kotlinx.coroutines.delay

/**
 * Donne la sélection à un élément qui vient d'arriver à l'écran. L'élément d'une liste n'existe
 * qu'après un premier dessin : on réessaie pendant quelques images.
 */
suspend fun prendreSelection(cible: FocusRequester) {
    repeat(25) {
        withFrameNanos { }
        if (runCatching { cible.requestFocus() }.isSuccess) return
        delay(30)
    }
}

/**
 * Volet de gauche des écrans à deux volets (TV en direct, Films, Séries) : le titre et la liste des
 * catégories. Survoler une catégorie suffit à la montrer à droite ; OK ou Droite y entre.
 */
@Composable
fun ColonneCategories(
    titre: String,
    categories: List<Categorie>,
    visee: String,
    depart: String,
    versDepart: FocusRequester,
    etat: LazyListState,
    onVisee: (String) -> Unit,
) {
    val selection = LocalFocusManager.current
    Column(Modifier.width(250.dp).fillMaxHeight()) {
        Texte(titre, taille = 26.sp, gras = true)
        Spacer(Modifier.height(14.dp))
        LazyColumn(
            state = etat,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 40.dp),
        ) {
            items(categories, key = { it.id }) { categorie ->
                Tuile(
                    onClick = { selection.moveFocus(FocusDirection.Right) },
                    onSelection = { onVisee(categorie.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (categorie.id == depart) Modifier.focusRequester(versDepart) else Modifier),
                    arrondi = 10.dp,
                    grossir = 1.03f,
                    couleur = if (categorie.id == visee) Couleurs.surfaceHaute else Couleurs.fond,
                ) { choisi ->
                    Texte(
                        categorie.nom,
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        taille = 16.sp,
                        gras = categorie.id == visee,
                        couleur = when {
                            choisi -> Couleurs.surFocus
                            categorie.id == visee -> Couleurs.texte
                            else -> Couleurs.texteDoux
                        },
                    )
                }
            }
        }
    }
}
