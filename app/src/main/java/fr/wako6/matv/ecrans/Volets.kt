package fr.wako6.matv.ecrans

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import fr.wako6.matv.donnees.Programme
import fr.wako6.matv.donnees.heureDe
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

/** L'instant présent, en secondes depuis 1970 ; il avance deux fois par minute. */
@Composable
fun maintenant(): Long {
    val instant by produceState(System.currentTimeMillis() / 1000) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis() / 1000
        }
    }
    return instant
}

/** '20:55 – 22:40'. */
fun horaires(programme: Programme): String = "${heureDe(programme.debut)} – ${heureDe(programme.fin)}"
