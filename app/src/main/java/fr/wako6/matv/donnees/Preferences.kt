package fr.wako6.matv.donnees

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** L'écran sur lequel l'application s'ouvre. */
enum class Ouverture(val libelle: String) { ACCUEIL("Accueil"), DIRECT("TV en direct") }

/** La piste audio préférée quand un titre en a plusieurs ; `langue` nulle : celle que le titre met en avant. */
enum class LangueAudio(val libelle: String, val langue: String?) {
    FRANCAIS("Français", "fr"),
    ANGLAIS("Anglais", "en"),
    DU_TITRE("Celle du titre", null),
}

/** Les sous-titres au lancement d'un titre : ceux qu'il impose seulement, les français s'il en a, ou aucun. */
enum class SousTitres(val libelle: String) { DU_TITRE("Selon le titre"), FRANCAIS("Français"), AUCUN("Aucun") }

/** Le choix enregistré sous ce nom, ou le choix par défaut si le nom est absent ou n'existe plus. */
inline fun <reified T : Enum<T>> choixDepuis(nom: String?, defaut: T): T = enumValues<T>().firstOrNull { it.name == nom } ?: defaut

/**
 * Les préférences de l'écran Réglages, gardées sur le stockage privé de l'application. Elles se lisent
 * comme des états : un écran qui en montre une se redessine quand elle change. L'écran d'ouverture
 * vaut pour la télé ; les préférences de lecture sont celles du profil qui regarde.
 */
object Preferences {
    private const val FICHIER = "reglages"

    var ouverture by mutableStateOf(Ouverture.ACCUEIL)
        private set
    var enchainer by mutableStateOf(true)
        private set
    var audio by mutableStateOf(LangueAudio.FRANCAIS)
        private set
    var sousTitres by mutableStateOf(SousTitres.DU_TITRE)
        private set

    private fun commun(contexte: Context) = contexte.getSharedPreferences(FICHIER, Context.MODE_PRIVATE)

    private fun fichier(contexte: Context) = contexte.getSharedPreferences(fichierDeReglages(Session.profilActif), Context.MODE_PRIVATE)

    /** À appeler après `Session.charger`, et à chaque changement de profil. */
    fun charger(contexte: Context) {
        ouverture = choixDepuis(commun(contexte).getString("ouverture", null), Ouverture.ACCUEIL)
        val p = fichier(contexte)
        enchainer = p.getBoolean("enchainer", true)
        audio = choixDepuis(p.getString("audio", null), LangueAudio.FRANCAIS)
        sousTitres = choixDepuis(p.getString("sous_titres", null), SousTitres.DU_TITRE)
    }

    fun choisir(contexte: Context, choix: Ouverture) {
        ouverture = choix
        commun(contexte).edit().putString("ouverture", choix.name).apply()
    }

    fun choisirEnchainement(contexte: Context, choix: Boolean) {
        enchainer = choix
        fichier(contexte).edit().putBoolean("enchainer", choix).apply()
    }

    fun choisir(contexte: Context, choix: LangueAudio) {
        audio = choix
        fichier(contexte).edit().putString("audio", choix.name).apply()
    }

    fun choisir(contexte: Context, choix: SousTitres) {
        sousTitres = choix
        fichier(contexte).edit().putString("sous_titres", choix.name).apply()
    }
}
