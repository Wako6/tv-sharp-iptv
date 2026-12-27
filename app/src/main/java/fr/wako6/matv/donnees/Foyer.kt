package fr.wako6.matv.donnees

import org.json.JSONArray
import org.json.JSONObject

/** Un fournisseur IPTV enregistré sur la télé. Une seule source sert à la fois. */
data class Source(val id: Int, val nom: String, val acces: Acces)

/** Une personne de la maison : son historique, sa liste et ses préférences de lecture lui sont propres. */
data class Profil(val id: Int, val nom: String, val couleur: Int)

const val MAX_SOURCES = 4
const val MAX_PROFILS = 5

/** Le numéro d'une nouvelle source ou d'un nouveau profil : un de plus que le plus grand déjà pris. */
fun prochainNumero(pris: Collection<Int>): Int = (pris.maxOrNull() ?: -1) + 1

/** « Source 2 », « Profil 3 » : le premier nom de cette forme qui n'est pas déjà porté. */
fun nomParDefaut(mot: String, portes: Collection<String>): String =
    generateSequence(1) { it + 1 }.map { "$mot $it" }.first { nom -> portes.none { it.equals(nom, ignoreCase = true) } }

/** La lettre de la pastille d'un profil. */
fun initiale(nom: String): String = nom.trim().firstOrNull()?.uppercase() ?: "?"

fun sourcesEnTexte(sources: List<Source>): String {
    val tableau = JSONArray()
    for (s in sources) {
        tableau.put(
            JSONObject().put("id", s.id).put("nom", s.nom)
                .put("serveur", s.acces.serveur).put("utilisateur", s.acces.utilisateur).put("mot_de_passe", s.acces.motDePasse),
        )
    }
    return tableau.toString()
}

/** Une entrée illisible, incomplète ou en double est sautée. */
fun sourcesDepuis(texte: String): List<Source> = runCatching {
    val tableau = JSONArray(texte)
    (0 until tableau.length()).mapNotNull { rang ->
        val o = tableau.optJSONObject(rang) ?: return@mapNotNull null
        val id = o.optInt("id", -1)
        val acces = Acces(o.optString("serveur"), o.optString("utilisateur"), o.optString("mot_de_passe"))
        if (id < 0 || !acces.complet) null else Source(id, o.optString("nom").ifBlank { "Source ${id + 1}" }, acces)
    }.distinctBy { it.id }.take(MAX_SOURCES)
}.getOrDefault(emptyList())

/**
 * Les sources au démarrage. Avant les sources multiples, l'application gardait un seul compte : il
 * devient la première source, sans que rien soit à ressaisir.
 */
fun sourcesInitiales(texte: String?, ancien: Acces): List<Source> = when {
    texte != null -> sourcesDepuis(texte)
    ancien.complet -> listOf(Source(0, "Source 1", ancien))
    else -> emptyList()
}

fun profilsEnTexte(profils: List<Profil>): String {
    val tableau = JSONArray()
    for (p in profils) tableau.put(JSONObject().put("id", p.id).put("nom", p.nom).put("couleur", p.couleur))
    return tableau.toString()
}

/** Il y a toujours au moins un profil : sans rien d'enregistré, c'est « Principal ». */
fun profilsDepuis(texte: String): List<Profil> = runCatching {
    val tableau = JSONArray(texte)
    (0 until tableau.length()).mapNotNull { rang ->
        val o = tableau.optJSONObject(rang) ?: return@mapNotNull null
        val id = o.optInt("id", -1)
        val nom = o.optString("nom").trim()
        if (id < 0 || nom.isEmpty()) null else Profil(id, nom, o.optInt("couleur").coerceAtLeast(0))
    }.distinctBy { it.id }.take(MAX_PROFILS)
}.getOrDefault(emptyList()).ifEmpty { listOf(Profil(0, "Principal", 0)) }

/**
 * Où sont gardés l'historique et « Ma liste » : un fichier par profil et par source, car les titres
 * d'un fournisseur ne sont pas ceux d'un autre. Le premier profil sur la première source garde le
 * fichier d'avant les profils.
 */
fun fichierDeMemoire(profil: Int, source: Int): String = if (profil == 0 && source == 0) "memoire" else "memoire-p$profil-s$source"

/** Les préférences de lecture d'un profil. Le premier garde le fichier d'avant les profils. */
fun fichierDeReglages(profil: Int): String = if (profil == 0) "reglages" else "reglages-p$profil"

/** Le catalogue de la recherche gardé pour une source. */
fun fichierDeCatalogue(source: Int): String = if (source == 0) "catalogue.bin" else "catalogue-$source.bin"
