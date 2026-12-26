package fr.wako6.matv.donnees

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Accès à un fournisseur de type Xtream. Ce fichier ne dépend pas d'Android (seulement de org.json) :
 * il se teste sur le Mac, avec un faux serveur. La logique des films et des séries reprend celle de
 * la box des parents (xtream.py).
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

enum class Genre(val libelle: String) { FILMS("Films"), SERIES("Séries") }

/** Un film ou une série, tel que les listes du fournisseur le décrivent. */
data class Titre(
    val id: String,
    val titre: String,
    val annee: Int,
    val affiche: String,
    val note: Double,
    val ajout: Long,
    val extension: String = "",     // films seulement
    val fond: String = "",          // les quatre suivants : séries seulement, les films les ont dans leur fiche
    val resume: String = "",
    val genre: String = "",
    val casting: String = "",
)

/** Le détail d'un film, demandé à l'ouverture de sa fiche. */
data class Fiche(
    val resume: String,
    val duree: Int,                 // secondes
    val genre: String,
    val annee: Int,
    val fond: String,
    val realisateur: String,
    val casting: String,
)

data class Episode(
    val id: String,
    val extension: String,
    val saison: Int,
    val numero: Int,
    val titre: String,
    val image: String,
    val resume: String,
    val duree: Int,                 // secondes
)

/** Les catégories dont le nom commence ainsi sont les seules affichées, quand il y en a. */
const val PREFIXE_CATEGORIES = "[FR]"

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

fun sansAccents(texte: String): String =
    Normalizer.normalize(texte, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** 'FR-CAR| GUADELOUPE 1ERE' -> 'GUADELOUPE 1ERE'. */
fun nomDeChaine(nom: String): String {
    val sansPrefixe = nom.replace(Regex("^\\s*[A-Z0-9]{2,4}(-[A-Z0-9]{2,4})?\\s*[|:]\\s*"), "")
    return sansPrefixe.replace(Regex("\\s+"), " ").trim().ifEmpty { nom.trim() }
}

fun nomDeCategorie(nom: String): String = nom.replace(Regex("\\s+"), " ").trim().ifEmpty { "Sans nom" }

/** Les bouquets français d'abord, les autres ensuite, chacun dans l'ordre du fournisseur. */
fun francaisDabord(categories: List<Categorie>): List<Categorie> {
    val francais = Regex("(^|[^A-Z])(FR|FRANCE|FRANCAIS|FRENCH)([^A-Z]|$)")
    val (fr, autres) = categories.partition { francais.containsMatchIn(it.nom.uppercase()) }
    return fr + autres
}

/** '[FR] FILMS 4K' -> 'Films 4K'. */
fun nettoyerCategorie(nom: String): String {
    var propre = nom.trim()
    if (propre.uppercase().startsWith(PREFIXE_CATEGORIES)) propre = propre.substring(PREFIXE_CATEGORIES.length)
    propre = propre.replace(Regex("\\s+"), " ").trim()
    val simple = sansAccents(propre).uppercase()
    if (simple.startsWith("RECEM") && "AJOUT" in simple) return "Récemment ajoutés"
    propre = propre.lowercase().replaceFirstChar { it.uppercase() }
    for (mot in listOf("4K", "VF", "VOSTFR")) {
        propre = propre.replace(Regex("\\b$mot\\b", RegexOption.IGNORE_CASE), mot)
    }
    for ((avant, apres) in listOf(
        "Series" to "Séries", "Tele realite" to "Télé-réalité", "Quebec" to "Québec",
        "Noel" to "Noël", "Theatre" to "Théâtre", "Comedie" to "Comédie", "Francais" to "Français",
        "Recemment" to "Récemment", "Ajoutes" to "Ajoutés", "Ajoutees" to "Ajoutées", "Nouveautes" to "Nouveautés",
    )) {
        propre = propre.replace(Regex("\\b$avant\\b", RegexOption.IGNORE_CASE)) { trouve ->
            if (trouve.value.first().isUpperCase()) apres else apres.lowercase()
        }
    }
    // les marques gardent leur majuscule
    for (marque in listOf("Netflix", "Disney", "Amazon", "Apple", "Canal", "Marvel", "HBO", "OCS", "DC")) {
        propre = propre.replace(Regex("\\b$marque\\b", RegexOption.IGNORE_CASE), marque)
    }
    return propre.ifEmpty { "Sans nom" }
}

/** "FR| L'Odyssée - 2026 [VOSTFR]" -> ("L'Odyssée [VOSTFR]", 2026). */
fun nettoyerTitre(nom: String): Pair<String, Int> {
    var titre = nom.replace(Regex("^\\s*[A-Z]{2,4}(-[A-Z]{2,4})?\\s*\\|\\s*"), "").trim()
    // les étiquettes [MULTI-SUB], [MULTI-SUB-AUDIO]… ne s'affichent pas
    val etiquettes = Regex("\\[[^\\]]*]").findAll(titre).map { it.value }
        .filterNot { Regex("^\\[\\s*MU", RegexOption.IGNORE_CASE).containsMatchIn(it) }.joinToString(" ")
    titre = titre.replace(Regex("\\s*\\[[^\\]]*]"), "").trim()
    var annee = 0
    Regex("\\s*(?:-\\s*|\\()((?:19|20)\\d{2})\\)?\\s*$").find(titre)?.let { trouve ->
        annee = trouve.groupValues[1].toInt()
        titre = titre.substring(0, trouve.range.first).trim()
    }
    if (titre.isEmpty()) titre = nom.trim()
    return (if (etiquettes.isEmpty()) titre else "$titre $etiquettes").trim() to annee
}

/** 'Le Petit [VOSTFR]' -> 'Le Petit'. */
fun sansEtiquettes(titre: String): String = titre.replace(Regex("\\s*\\[[^\\]]*]"), "").trim()

/**
 * Garde une seule entrée par titre et année, dans l'ordre reçu. Entre plusieurs variantes, celle
 * sans étiquette ([VOSTFR], [4K]…) est préférée.
 */
fun sansDoublons(titres: List<Titre>): List<Titre> {
    val choisis = LinkedHashMap<Pair<String, Int>, Titre>()
    for (t in titres) {
        val cle = sansAccents(sansEtiquettes(t.titre)).lowercase() to t.annee
        val deja = choisis[cle]
        if (deja == null || ("[" in deja.titre && "[" !in t.titre)) choisis[cle] = t
    }
    return choisis.values.toList()
}

fun anneeDe(texte: String): Int = Regex("(19|20)\\d{2}").find(texte)?.value?.toInt() ?: 0

/** Texte d'un champ, vide s'il manque ou vaut null. */
private fun JSONObject.texte(cle: String): String {
    val valeur = opt(cle)
    return if (valeur == null || valeur == JSONObject.NULL) "" else valeur.toString().trim()
}

/** Certains champs arrivent en liste, d'autres en texte. */
private fun JSONObject.premier(cle: String): String {
    val valeur = opt(cle)
    if (valeur is JSONArray) return if (valeur.length() > 0) valeur.opt(0)?.toString().orEmpty().trim() else ""
    return texte(cle)
}

private fun JSONObject.entier(cle: String): Long = texte(cle).toLongOrNull() ?: 0

private fun JSONObject.note(cle: String): Double = (texte(cle).toDoubleOrNull() ?: 0.0).coerceIn(0.0, 10.0)

private fun adresseImage(texte: String): String = texte.takeIf { it.startsWith("http") }.orEmpty()

/** Lit une adresse et rend le texte de la réponse. Remplacé par un faux dans les essais. */
fun lireHttp(adresse: String, delai: Int = 20_000): String {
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

    private fun liste(action: String, vararg parametres: Pair<String, String>): List<JSONObject> {
        val brute = try {
            JSONArray(appel(action, *parametres).trim())
        } catch (e: Indisponible) {
            throw e
        } catch (e: Exception) {
            // Un compte refusé rend un objet {"user_info": {"auth": 0}} à la place de la liste.
            throw Indisponible("Catalogue indisponible pour le moment")
        }
        return (0 until brute.length()).mapNotNull { brute.optJSONObject(it) }
    }

    private fun objet(action: String, vararg parametres: Pair<String, String>): JSONObject =
        try {
            JSONObject(appel(action, *parametres).trim())
        } catch (e: Indisponible) {
            throw e
        } catch (e: Exception) {
            throw Indisponible("Catalogue indisponible pour le moment")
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
        if (compte == null || compte.texte("auth") != "1") throw Refus("Identifiants refusés par le fournisseur")
        val etat = compte.texte("status").ifEmpty { "Active" }
        if (!etat.equals("active", ignoreCase = true)) throw Refus("Abonnement inactif chez le fournisseur ($etat)")
        val expiration = compte.texte("exp_date").toLongOrNull()
            ?.let { SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date(it * 1000)) }.orEmpty()
        return Compte(expiration, compte.texte("max_connections"))
    }

    // ------------------------------------------------------------------ TV en direct

    fun categoriesDirect(): List<Categorie> =
        liste("get_live_categories").mapNotNull { c ->
            val id = c.texte("category_id")
            if (id.isEmpty()) null else Categorie(id, nomDeCategorie(c.texte("category_name")))
        }

    fun chaines(categorie: String): List<Chaine> =
        liste("get_live_streams", "category_id" to categorie).mapNotNull { c ->
            val id = c.texte("stream_id")
            if (id.isEmpty()) null
            else Chaine(id, nomDeChaine(c.texte("name")), adresseImage(c.texte("stream_icon")), c.texte("epg_channel_id"))
        }

    /** Adresse de lecture d'une chaîne. Elle contient les identifiants : ne jamais l'afficher. */
    fun urlDirect(identifiant: String, extension: String = "ts"): String = url("live", identifiant, extension)

    // ------------------------------------------------------------------ films et séries

    /** Les catégories [FR] du fournisseur ; toutes, s'il n'en marque aucune ainsi. */
    fun categories(genre: Genre): List<Categorie> {
        val toutes = liste(if (genre == Genre.FILMS) "get_vod_categories" else "get_series_categories")
            .mapNotNull { c ->
                val id = c.texte("category_id")
                if (id.isEmpty()) null else id to c.texte("category_name")
            }
        val francaises = toutes.filter { it.second.uppercase().startsWith(PREFIXE_CATEGORIES) }
        return francaises.ifEmpty { toutes }.map { Categorie(it.first, nettoyerCategorie(it.second)) }
    }

    /** Les films d'une catégorie, du plus récemment ajouté au plus ancien. */
    fun films(categorie: String): List<Titre> =
        sansDoublons(
            liste("get_vod_streams", "category_id" to categorie).mapNotNull { f ->
                val id = f.texte("stream_id")
                if (id.isEmpty()) return@mapNotNull null
                val (titre, annee) = nettoyerTitre(f.texte("name"))
                Titre(
                    id = id, titre = titre, annee = annee, affiche = adresseImage(f.texte("stream_icon")),
                    note = f.note("rating"), ajout = f.entier("added"),
                    extension = f.texte("container_extension").ifEmpty { "mp4" },
                )
            }.sortedByDescending { it.ajout },
        )

    fun series(categorie: String): List<Titre> =
        sansDoublons(
            liste("get_series", "category_id" to categorie).mapNotNull { s ->
                val id = s.texte("series_id")
                if (id.isEmpty()) return@mapNotNull null
                val (titre, annee) = nettoyerTitre(s.texte("name"))
                Titre(
                    id = id, titre = titre, annee = if (annee > 0) annee else anneeDe(s.texte("releaseDate")),
                    affiche = adresseImage(s.texte("cover")), note = s.note("rating"), ajout = s.entier("last_modified"),
                    fond = adresseImage(s.premier("backdrop_path")), resume = s.texte("plot"),
                    genre = s.texte("genre"), casting = s.texte("cast"),
                )
            }.sortedByDescending { it.ajout },
        )

    /** Le détail d'un film, ou null si le fournisseur n'en a pas. */
    fun ficheFilm(identifiant: String): Fiche? {
        val infos = objet("get_vod_info", "vod_id" to identifiant).optJSONObject("info") ?: return null
        if (infos.length() == 0) return null
        return Fiche(
            resume = infos.texte("plot").ifEmpty { infos.texte("description") },
            duree = (infos.entier("duration_secs").takeIf { it > 0 } ?: (infos.entier("episode_run_time") * 60)).toInt(),
            genre = infos.texte("genre"),
            annee = anneeDe(infos.texte("releasedate").ifEmpty { infos.texte("release_date") }),
            fond = adresseImage(infos.premier("backdrop_path")),
            realisateur = infos.texte("director"),
            casting = infos.texte("cast").ifEmpty { infos.texte("actors") },
        )
    }

    /** Les épisodes d'une série, par numéro de saison croissant. */
    fun episodes(serie: String): Map<Int, List<Episode>> {
        val brut = objet("get_series_info", "series_id" to serie).opt("episodes")
        val parSaison = mutableListOf<Pair<String, JSONArray>>()
        when (brut) {
            is JSONObject -> brut.keys().forEach { cle -> brut.optJSONArray(cle)?.let { parSaison += cle to it } }
            // certains serveurs rendent une liste de saisons
            is JSONArray -> (0 until brut.length()).forEach { rang -> brut.optJSONArray(rang)?.let { parSaison += (rang + 1).toString() to it } }
        }
        val saisons = sortedMapOf<Int, MutableList<Episode>>()
        for ((cle, liste) in parSaison) {
            for (rang in 0 until liste.length()) {
                val e = liste.optJSONObject(rang) ?: continue
                val id = e.texte("id")
                if (id.isEmpty()) continue
                val infos = e.optJSONObject("info") ?: JSONObject()
                val saison = e.texte("season").toIntOrNull() ?: cle.toIntOrNull() ?: 1
                var titre = e.texte("title")
                // « S01E02 » n'est pas un titre
                if (Regex("(.* - )?S\\d+\\s*E\\d+", RegexOption.IGNORE_CASE).matches(titre)) titre = ""
                saisons.getOrPut(saison) { mutableListOf() } += Episode(
                    id = id, extension = e.texte("container_extension").ifEmpty { "mp4" }, saison = saison,
                    numero = e.texte("episode_num").toIntOrNull() ?: 0, titre = titre,
                    image = adresseImage(infos.texte("movie_image")), resume = infos.texte("plot"),
                    duree = infos.entier("duration_secs").toInt(),
                )
            }
        }
        return saisons.mapValues { (_, liste) -> liste.sortedBy { it.numero } }
    }

    fun urlFilm(identifiant: String, extension: String): String = url("movie", identifiant, extension)

    fun urlEpisode(identifiant: String, extension: String): String = url("series", identifiant, extension)

    private fun url(dossier: String, identifiant: String, extension: String): String =
        "${acces.serveur}$dossier/${chemin(acces.utilisateur)}/${chemin(acces.motDePasse)}/$identifiant.$extension"

    private fun chemin(texte: String) = URLEncoder.encode(texte, "UTF-8").replace("+", "%20")
}
