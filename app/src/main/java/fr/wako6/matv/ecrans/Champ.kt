package fr.wako6.matv.ecrans

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.Tuile

/**
 * Un champ de saisie pour la télécommande. Au repos c'est une tuile ; OK ouvre la saisie et le
 * clavier de la télé, « Terminé » ou Retour la referme. Sans cela, traverser un champ avec les
 * flèches ouvrirait le clavier à chaque passage.
 */
@Composable
fun Champ(
    libelle: String,
    valeur: String,
    onValeur: (String) -> Unit,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    clavier: KeyboardType = KeyboardType.Text,
) {
    var edition by remember { mutableStateOf(false) }
    var rendreSelection by remember { mutableStateOf(false) }
    val saisie = remember { FocusRequester() }
    val tuile = remember { FocusRequester() }
    val clavierEcran = LocalSoftwareKeyboardController.current
    val forme = RoundedCornerShape(14.dp)

    if (edition) {
        var champ by remember { mutableStateOf(TextFieldValue(valeur, TextRange(valeur.length))) }
        val fermer = {
            edition = false
            rendreSelection = true
        }
        BackHandler { fermer() }
        LaunchedEffect(Unit) {
            runCatching { saisie.requestFocus() }
            clavierEcran?.show()
        }
        Column(
            modifier
                .fillMaxWidth()
                .clip(forme)
                .background(Couleurs.surfaceHaute)
                .border(2.dp, Couleurs.accent, forme)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Texte(libelle, taille = 13.sp, couleur = Couleurs.accent)
            Spacer(Modifier.height(2.dp))
            BasicTextField(
                value = champ,
                onValueChange = {
                    champ = it
                    onValeur(it.text)
                },
                modifier = Modifier.fillMaxWidth().focusRequester(saisie),
                singleLine = true,
                textStyle = TextStyle(color = Couleurs.texte, fontSize = 19.sp),
                cursorBrush = SolidColor(Couleurs.accent),
                keyboardOptions = KeyboardOptions(keyboardType = clavier, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { fermer() }),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            )
        }
    } else {
        LaunchedEffect(rendreSelection) {
            if (rendreSelection) {
                runCatching { tuile.requestFocus() }
                rendreSelection = false
            }
        }
        Tuile(
            onClick = { edition = true },
            modifier = modifier.fillMaxWidth().focusRequester(tuile),
            grossir = 1.02f,
        ) { selection ->
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                Texte(libelle, taille = 13.sp, couleur = if (selection) Couleurs.surFocus else Couleurs.texteDoux)
                Spacer(Modifier.height(2.dp))
                val montre = when {
                    valeur.isEmpty() -> "Appuyez sur OK pour saisir"
                    secret -> "•".repeat(valeur.length.coerceAtMost(16))
                    else -> valeur
                }
                Texte(
                    montre,
                    taille = 19.sp,
                    couleur = when {
                        selection -> Couleurs.surFocus
                        valeur.isEmpty() -> Couleurs.texteDoux
                        else -> Couleurs.texte
                    },
                )
            }
        }
    }
}
