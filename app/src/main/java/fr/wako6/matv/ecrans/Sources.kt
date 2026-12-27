package fr.wako6.matv.ecrans

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.wako6.matv.donnees.Acces
import fr.wako6.matv.donnees.Compte
import fr.wako6.matv.donnees.MAX_SOURCES
import fr.wako6.matv.donnees.Session
import fr.wako6.matv.donnees.Source
import fr.wako6.matv.donnees.Xtream
import fr.wako6.matv.donnees.nomParDefaut
import fr.wako6.matv.donnees.serveurNormalise
import fr.wako6.matv.ui.Bouton
import fr.wako6.matv.ui.Couleurs
import fr.wako6.matv.ui.Icone
import fr.wako6.matv.ui.Texte
import fr.wako6.matv.ui.messageDe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NOUVELLE = -1

/**
 * La partie « Sources IPTV » des réglages. D'abord la liste des sources, par leur nom seulement : ni
 * adresse ni identifiant ne s'y lisent. « Modifier » et « Ajouter une source » ouvrent le formulaire,
 * Retour le referme. Sans aucune source, on arrive directement sur le formulaire.
 */
@Composable
fun PartieSources(versPremier: FocusRequester) {
    var ouverte by remember { mutableStateOf<Int?>(if (Session.sources.isEmpty()) NOUVELLE else null) }
    var message by remember { mutableStateOf<String?>(null) }
    // À chaque passage de la liste au formulaire ou l'inverse, la sélection repart du premier élément.
    var passages by remember { mutableIntStateOf(0) }
    LaunchedEffect(passages) { if (passages > 0) prendreSelection(versPremier) }

    val numero = ouverte
    if (numero == null) {
        ListeDesSources(
            versPremier,
            message,
            ouvrir = {
                message = null
                ouverte = it
                passages++
            },
            dire = {
                message = it
                passages++
            },
        )
    } else {
        val fermer: (String?) -> Unit = {
            message = it
            ouverte = if (Session.sources.isEmpty()) NOUVELLE else null
            passages++
        }
        BackHandler(enabled = Session.sources.isNotEmpty()) { fermer(null) }
        key(numero, passages) { FormulaireSource(Session.sources.firstOrNull { it.id == numero }, versPremier, fermer) }
    }
}

@Composable
private fun ListeDesSources(versPremier: FocusRequester, message: String?, ouvrir: (Int) -> Unit, dire: (String) -> Unit) {
    val contexte = LocalContext.current
    val premier = Modifier.focusRequester(versPremier)

    // Ce que le fournisseur dit du compte qui sert : la fin de l'abonnement, le nombre d'écrans.
    var etat by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Session.acces) {
        etat = null
        val acces = Session.acces
        if (!acces.complet) return@LaunchedEffect
        etat = try {
            etatDe(withContext(Dispatchers.IO) { Xtream(acces).compte() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    // La sélection arrive sur la source qui sert : un second OK donné par mégarde n'en change pas.
    for (source in Session.sources) {
        val sert = source.id == Session.sourceActive
        Reglage(source.nom, if (sert) listOfNotNull("Utilisée en ce moment", etat).joinToString("  ·  ") else "En réserve") {
            if (!sert) {
                Bouton("Utiliser", onClick = {
                    Session.activerSource(contexte, source.id)
                    dire("« ${source.nom} » est maintenant la source utilisée.")
                })
            }
            Bouton("Modifier", modifier = if (sert) premier else Modifier, onClick = { ouvrir(source.id) })
        }
    }
    if (Session.sources.size < MAX_SOURCES) {
        Reglage("Autre fournisseur", "Jusqu'à $MAX_SOURCES sources. Une seule sert à la fois ; chacune garde son historique et sa liste.") {
            Bouton("Ajouter une source", icone = Icone.PLUS, onClick = { ouvrir(NOUVELLE) })
        }
    }
    message?.let { Texte(it, Modifier.padding(start = 4.dp), taille = 14.sp, couleur = Couleurs.accent) }
}

/** Le compte d'un fournisseur. Les valeurs restent sur la télé ; le mot de passe n'est jamais montré. */
@OptIn(ExperimentalComposeUiApi::class)
@Suppress("DEPRECATION")
@Composable
private fun FormulaireSource(source: Source?, versPremier: FocusRequester, fermer: (String?) -> Unit) {
    val contexte = LocalContext.current
    val portee = rememberCoroutineScope()
    val nomPropose = remember { source?.nom ?: nomParDefaut("Source", Session.sources.map { it.nom }) }
    var nom by remember { mutableStateOf(nomPropose) }
    var serveur by remember { mutableStateOf(source?.acces?.serveur.orEmpty()) }
    var utilisateur by remember { mutableStateOf(source?.acces?.utilisateur.orEmpty()) }
    var motDePasse by remember { mutableStateOf(source?.acces?.motDePasse.orEmpty()) }
    var erreur by remember { mutableStateOf<String?>(null) }
    var enCours by remember { mutableStateOf(false) }
    var aConfirmer by remember { mutableStateOf(false) }
    val versEnregistrer = remember { FocusRequester() }

    Column(Modifier.fillMaxSize()) {
        Texte(if (source == null) "Nouvelle source" else "Modifier « ${source.nom} »", taille = 16.sp, gras = true)
        Texte(
            "L'adresse, l'utilisateur et le mot de passe figurent dans le message de votre fournisseur.",
            Modifier.padding(top = 2.dp),
            taille = 12.sp,
            couleur = Couleurs.texteDoux,
        )
        Spacer(Modifier.height(10.dp))

        Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Champ("Adresse du serveur", serveur, { serveur = it }, Modifier.focusRequester(versPremier), clavier = KeyboardType.Uri)
            Champ("Utilisateur", utilisateur, { utilisateur = it })
            Champ("Mot de passe", motDePasse, { motDePasse = it }, secret = true, clavier = KeyboardType.Password)
            Champ("Nom affiché", nom, { nom = it.take(24) })
        }
        Spacer(Modifier.height(14.dp))

        // Bas, depuis les champs, mène au bouton qui enregistre, pas à celui qui se trouve dessous par hasard.
        Row(
            Modifier.focusProperties { enter = { if (it == FocusDirection.Down) versEnregistrer else FocusRequester.Default } }.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Bouton(if (enCours) "Vérification…" else "Vérifier et enregistrer", modifier = Modifier.focusRequester(versEnregistrer), principal = true, onClick = {
                if (enCours) return@Bouton
                enCours = true
                erreur = null
                aConfirmer = false
                portee.launch {
                    val resultat = withContext(Dispatchers.IO) {
                        runCatching {
                            val acces = Acces(serveurNormalise(serveur), utilisateur.trim(), motDePasse.trim())
                            Xtream(acces).compte()
                            acces
                        }
                    }
                    enCours = false
                    resultat.onSuccess { acces ->
                        Session.enregistrerSource(contexte, source?.id, nom.trim().ifEmpty { nomPropose }, acces)
                        fermer("Source enregistrée.")
                    }.onFailure {
                        erreur = messageDe(it).replace("Catalogue indisponible pour le moment", "Vérification impossible pour le moment")
                    }
                }
            })
            if (Session.sources.isNotEmpty()) Bouton("Annuler", onClick = { fermer(null) })
            if (source != null) {
                // Un retrait se demande deux fois : le bouton change de nom entre les deux.
                Bouton(if (aConfirmer) "Confirmer le retrait" else "Retirer", onClick = {
                    if (aConfirmer) {
                        Session.supprimerSource(contexte, source.id)
                        fermer("« ${source.nom} » a été retirée.")
                    } else {
                        aConfirmer = true
                    }
                })
            }
        }

        Spacer(Modifier.height(10.dp))
        when {
            erreur != null -> Texte(erreur.orEmpty(), taille = 14.sp, couleur = Couleurs.alerte, lignes = 2)
            aConfirmer -> Texte("Son catalogue gardé, et l'historique et la liste de chaque profil chez elle, seront effacés.", taille = 13.sp, couleur = Couleurs.alerte)
        }
    }
}

/** « Abonnement valable jusqu'au 03/09/2027  ·  1 écran à la fois » : seuls les éléments connus sont écrits. */
private fun etatDe(compte: Compte): String? = listOf(
    if (compte.expiration.isNotEmpty()) "Abonnement valable jusqu'au ${compte.expiration}" else "",
    when (val ecrans = compte.connexions.toIntOrNull()) {
        null -> ""
        1 -> "1 écran à la fois"
        else -> "$ecrans écrans à la fois"
    },
).filter { it.isNotEmpty() }.joinToString("  ·  ").ifEmpty { null }
