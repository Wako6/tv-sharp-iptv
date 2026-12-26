package fr.wako6.matv.donnees

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Accès à un fournisseur de type Xtream. Ce fichier ne dépend pas d'Android (seulement de org.json) :
 * il se teste sur le Mac, avec un faux serveur.
 *
 * Règle : une adresse construite ici contient les identifiants. Elle ne doit jamais être écrite dans
 * un journal ni dans un message d'erreur.
 */

/** Le fournisseur ne peut pas être lu pour le moment ; le message est destiné à l'écran. */
class Indisponible(message: String) : Exception(message)

/** Le fournisseur a répondu, et il refuse ; le message est destiné à l'écran. */
class Refus(message: String) : Exception(message)

data class Acces(val serveur: String, val utilisateur: String, val motDePasse: String) {
    val complet: Boolean get() = serveur.isNotBlank() && utilisateur.isNotBlank() && motDePasse.isNotBlank()
}

data class Compte(val expiration: String, val connexions: String)

data class Categorie(val id: String, val nom: String)

data class Chaine(
    val id: String,
    val nom: String,
    val logo: String,
    val guide: String,
)

/** 'serveur.exemple:8080/quelque/chose' -> 'http://serveur.exemple:8080/'. */
fun serveurNormalise(texte: String): String {
    var adresse = texte.trim()
    if (adresse.isEmpty()) throw Refus("Adresse du serveur vide")
    if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(adresse)) adresse = "http://$adresse"
    val morceaux = try {
        URI(adresse)
    } catch (e: Exception) {
        throw Refus("Adresse du serveur invalide")
    }
    val hote = morceaux.rawAuthority.orEmpty()
    if (hote.isEmpty() || " " in hote) throw Refus("Adresse du serveur invalide")
    return "${morceaux.scheme.lowercase()}://$hote/"
}

/** 'FR-CAR| GUADELOUPE 1ERE' -> 'GUADELOUPE 1ERE'. */
fun nomDeChaine(nom: String): String {
    val sansPrefixe = nom.replace(Regex("^\\s*[A-Z0-9]{2,4}(-[A-Z0-9]{2,4})?\\s*[|:]\\s*"), "")
    return sansPrefixe.replace(Regex("\\s+"), " ").trim().ifEmpty { nom.trim() }
}

/** 'FR| SPORTS ' -> 'Sports'. */
fun nomDeCategorie(nom: String): String {
    val propre = nom.replace(Regex("\\s+"), " ").trim()
    return propre.ifEmpty { "Sans nom" }
}

/** Les bouquets français d'abord, les autres ensuite, chacun dans l'ordre du fournisseur. */
fun francaisDabord(categories: List<Categorie>): List<Categorie> {
    val francais = Regex("(^|[^A-Z])(FR|FRANCE|FRANCAIS|FRENCH)([^A-Z]|$)")
    val (fr, autres) = categories.partition { francais.containsMatchIn(it.nom.uppercase()) }
    return fr + autres
}

/** Lit une adresse et rend le texte de la réponse. Remplacé par un faux dans les essais. */
fun lireHttp(adresse: String, delai: Int = 15_000): String {
    val connexion = URL(adresse).openConnection() as HttpURLConnection
    try {
        connexion.connectTimeout = delai
        connexion.readTimeout = delai
        connexion.setRequestProperty("User-Agent", "Mozilla/5.0")
        connexion.instanceFollowRedirects = true
        if (connexion.responseCode !in 200..299) throw Indisponible("Le fournisseur a répondu par une erreur")
        return connexion.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        connexion.disconnect()
    }
}

class Xtream(private val acces: Acces, private val lire: (String) -> String = { lireHttp(it) }) {

    private fun adresse(action: String?, vararg parametres: Pair<String, String>): String {
        fun code(texte: String) = URLEncoder.encode(texte, "UTF-8")
        val champs = mutableListOf("username" to acces.utilisateur, "password" to acces.motDePasse)
        if (action != null) champs += "action" to action
        champs += parametres
        return acces.serveur + "player_api.php?" + champs.joinToString("&") { "${code(it.first)}=${code(it.second)}" }
    }

    /** Appelle le fournisseur. Aucune erreur ne remonte avec l'adresse : elle contient les identifiants. */
    private fun appel(action: String?, vararg parametres: Pair<String, String>): String =
        try {
            lire(adresse(action, *parametres))
        } catch (e: Indisponible) {
            throw e
        } catch (e: Exception) {
            throw Indisponible("Serveur injoignable")
        }

    private fun liste(action: String, vararg parametres: Pair<String, String>): JSONArray {
        val texte = appel(action, *parametres).trim()
        return try {
            JSONArray(texte)
        } catch (e: Exception) {
            // Un compte refusé rend un objet {"user_info": {"auth": 0}} à la place de la liste.
            throw Indisponible("Catalogue indisponible pour le moment")
        }
    }

    /** Demande au fournisseur s'il accepte ces identifiants. */
    fun compte(): Compte {
        val infos = try {
            JSONObject(appel(null))
        } catch (e: Indisponible) {
            throw e
        } catch (e: Exception) {
            throw Refus("Ce serveur ne répond pas comme un fournisseur IPTV")
        }
        val compte = infos.optJSONObject("user_info")
        if (compte == null || compte.opt("auth")?.toString() != "1") throw Refus("Identifiants refusés par le fournisseur")
        val etat = compte.optString("status", "Active")
        if (!etat.equals("active", ignoreCase = true)) throw Refus("Abonnement inactif chez le fournisseur ($etat)")
        val fin = compte.opt("exp_date")?.toString().orEmpty()
        val expiration = fin.toLongOrNull()?.let { SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date(it * 1000)) }.orEmpty()
        val connexions = compte.opt("max_connections")?.toString().orEmpty().takeIf { it != "null" }.orEmpty()
        return Compte(expiration, connexions)
    }

    fun categoriesDirect(): List<Categorie> {
        val brutes = liste("get_live_categories")
        return (0 until brutes.length()).mapNotNull { rang ->
            val c = brutes.optJSONObject(rang) ?: return@mapNotNull null
            val id = c.opt("category_id")?.toString().orEmpty()
            if (id.isEmpty()) null else Categorie(id, nomDeCategorie(c.optString("category_name")))
        }
    }

    fun chaines(categorie: String): List<Chaine> {
        val brutes = liste("get_live_streams", "category_id" to categorie)
        return (0 until brutes.length()).mapNotNull { rang ->
            val c = brutes.optJSONObject(rang) ?: return@mapNotNull null
            val id = c.opt("stream_id")?.toString().orEmpty()
            if (id.isEmpty()) return@mapNotNull null
            Chaine(
                id = id,
                nom = nomDeChaine(c.optString("name")),
                logo = c.optString("stream_icon").takeIf { it.startsWith("http") }.orEmpty(),
                guide = c.optString("epg_channel_id").takeIf { it != "null" }.orEmpty(),
            )
        }
    }

    /** Adresse de lecture d'une chaîne. Elle contient les identifiants : ne jamais l'afficher. */
    fun urlDirect(identifiant: String, extension: String = "ts"): String =
        "${acces.serveur}live/${chemin(acces.utilisateur)}/${chemin(acces.motDePasse)}/$identifiant.$extension"

    private fun chemin(texte: String) = URLEncoder.encode(texte, "UTF-8").replace("+", "%20")
}
