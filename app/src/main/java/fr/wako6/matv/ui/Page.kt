package fr.wako6.matv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Le défilement vertical d'une page, tenu à la main : le haut de page ramène tout en haut, une rangée
 * vient entière à l'écran, titre compris. Rien d'autre ne fait bouger la page.
 */
class Defilement internal constructor(private val portee: CoroutineScope) {
    internal val decalage = Animatable(0f)
    internal var hauteurVue by mutableIntStateOf(0)
    internal var hauteurContenu by mutableIntStateOf(0)

    fun remonter() {
        portee.launch { decalage.animateTo(0f) }
    }

    /** Amène à l'écran la bande comprise entre `haut` et `bas`, mesurés depuis le haut de la page. */
    fun montrer(haut: Int, bas: Int) {
        val actuel = decalage.targetValue
        val voulu = when {
            bas - actuel > hauteurVue -> (bas - hauteurVue).toFloat()
            haut < actuel -> haut.toFloat()
            else -> actuel
        }.coerceIn(0f, (hauteurContenu - hauteurVue).coerceAtLeast(0).toFloat())
        portee.launch { decalage.animateTo(voulu) }
    }
}

/** Une page plus haute que l'écran. Ses rangées sont des `Rangee`, placées directement dedans. */
@Composable
fun PageDefilante(modifier: Modifier = Modifier, contenu: @Composable ColumnScope.(Defilement) -> Unit) {
    val portee = rememberCoroutineScope()
    val defilement = remember { Defilement(portee) }
    Box(modifier.fillMaxSize().clipToBounds().onSizeChanged { defilement.hauteurVue = it.height }) {
        Column(
            Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, -defilement.decalage.value.roundToInt()) }
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .onSizeChanged { defilement.hauteurContenu = it.height },
        ) {
            contenu(defilement)
        }
    }
}

/** Une rangée d'une page défilante. Quand la sélection y entre, elle vient entière à l'écran, titre compris. */
@Composable
fun Rangee(titre: String?, defilement: Defilement, modifier: Modifier = Modifier, contenu: @Composable ColumnScope.() -> Unit) {
    var haut by remember { mutableIntStateOf(0) }
    var bas by remember { mutableIntStateOf(0) }
    var dedans by remember { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxWidth()
            .onPlaced {
                haut = it.positionInParent().y.roundToInt()
                bas = haut + it.size.height
            }
            .onFocusChanged {
                if (it.hasFocus && !dedans) defilement.montrer(haut, bas)
                dedans = it.hasFocus
            }
            .padding(top = 8.dp, bottom = 6.dp),
    ) {
        if (titre != null) {
            Texte(titre, Modifier.padding(start = Marges.contenu), taille = 16.sp, fort = true)
            Spacer(Modifier.height(2.dp))
        }
        contenu()
    }
}
