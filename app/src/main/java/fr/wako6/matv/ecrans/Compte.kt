package fr.wako6.matv.ecrans

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
import fr.wako6.matv.donnees.Acces
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Xtream
import fr.wako6.matv.donnees.serveurNormalise
import fr.wako6.matv.ui.Bouton
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Marges
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.Tuile
import fr.wako6.matv.ui.messageDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Réglages : le compte du fournisseur IPTV. Les trois valeurs restent sur la télé. */
@Composable
fun EcranCompte() {
    val contexte = LocalContext.current
    val portee = rememberCoroutineScope()
    var serveur by remember { mutableStateOf(Session.acces.serveur) }
    var utilisateur by remember { mutableStateOf(Session.acces.utilisateur) }
    var motDePasse by remember { mutableStateOf(Session.acces.motDePasse) }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }   // texte, est-ce une erreur ?
    var enCours by remember { mutableStateOf(false) }
    val premier = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { premier.requestFocus() } }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Marges.cote, vertical = Marges.haut),
    ) {
        Texte("Réglages", taille = 30.sp, gras = true)
        Spacer(Modifier.height(4.dp))
        Texte(
            "Compte de votre fournisseur IPTV. Ces trois informations figurent dans le message qu'il vous a envoyé.",
            couleur = Couleurs.texteDoux,
            lignes = 2,
        )
        Spacer(Modifier.height(20.dp))

        Column(Modifier.width(560.dp)) {
            Champ("Adresse du serveur", serveur, { serveur = it }, Modifier.focusRequester(premier), clavier = KeyboardType.Uri)
            Spacer(Modifier.height(12.dp))
            Champ("Utilisateur", utilisateur, { utilisateur = it })
            Spacer(Modifier.height(12.dp))
            Champ("Mot de passe", motDePasse, { motDePasse = it }, secret = true, clavier = KeyboardType.Password)
        }
        Spacer(Modifier.height(22.dp))

        Bouton(if (enCours) "Vérification…" else "Vérifier et enregistrer", onClick = {
            if (enCours) return@Bouton
            enCours = true
            message = null
            portee.launch {
                val resultat = withContext(Dispatchers.IO) {
                    runCatching {
                        val acces = Acces(serveurNormalise(serveur), utilisateur.trim(), motDePasse.trim())
                        acces to Xtream(acces).compte()
                    }
                }
                enCours = false
                resultat.onSuccess { (acces, compte) ->
                    Session.enregistrer(contexte, acces)
                    serveur = acces.serveur
                    val fin = if (compte.expiration.isNotEmpty()) " Abonnement valable jusqu'au ${compte.expiration}." else ""
                    message = "Compte enregistré.$fin" to false
                }.onFailure {
                    message = messageDe(it).replace("Catalogue indisponible pour le moment", "Vérification impossible pour le moment") to true
                }
            }
        })

        Spacer(Modifier.height(16.dp))
        message?.let { (texte, erreur) ->
            Texte(texte, taille = 17.sp, couleur = if (erreur) Couleurs.alerte else Couleurs.accent, lignes = 2)
        }
    }
}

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
