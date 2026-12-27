package fr.wako6.matv.donnees

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Position à laquelle reprendre : rien avant une minute, rien non plus quand il ne reste que le générique. */
fun reprise(position: Long, duree: Long): Long =
    if (duree > 0 && position >= 60_000 && position < duree * 95 / 100) position else 0

/** Vrai quand il ne reste que le générique : le titre compte comme vu. */
fun termine(position: Long, duree: Long): Boolean = duree > 0 && position >= 60_000 && position >= duree * 95 / 100

/**
 * Le rang de l'épisode à proposer en ouvrant une série : le dernier ouvert, ou le suivant si celui-là
 * a été vu jusqu'au bout ; le premier si rien n'a été commencé.
 */
fun rangAProposer(episodes: List<String>, dernier: String?, vu: Boolean): Int {
    val rang = episodes.indexOf(dernier)
    return when {
        rang < 0 -> 0
        vu && rang < episodes.lastIndex -> rang + 1
        else -> rang
    }
}

/** '4525' -> '1 h 15' ; '300' -> '5 min'. */
fun dureeLisible(secondes: Int): String {
    if (secondes <= 0) return ""
    val minutes = (secondes + 30) / 60
    return if (minutes >= 60) "%d h %02d".format(minutes / 60, minutes % 60) else "${minutes.coerceAtLeast(1)} min"
}

/** '754000' -> '12:34' ; au-delà d'une heure, '1:02:03'. */
fun horloge(millisecondes: Long): String {
    val s = (millisecondes / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Un film ou un épisode à lire. `dossier` vaut « movie » ou « series », comme chez le fournisseur. */
data class AVoir(
    val cle: String,            // « film:12 » ou « episode:34 » : sous cette clé est gardée la position
    val titre: String,
    val sousTitre: String,
    val dossier: String,
    val id: String,
    val extension: String,
    val serie: String? = null,
    val image: String = "",     // en largeur de préférence : c'est la vignette de « Reprendre la lecture »
)

/** Un titre commencé : de quoi le montrer à l'accueil et le relancer. */
data class Reprise(val element: AVoir, val position: Long, val duree: Long)

const val TAILLE_JOURNAL = 12

private fun memeOeuvre(a: AVoir, b: AVoir) = a.cle == b.cle || (a.serie != null && a.serie == b.serie)

/** Le journal sans ce titre. Une série en sort tout entière, quel que soit l'épisode. */
fun journalSans(journal: List<Reprise>, element: AVoir): List<Reprise> = journal.filterNot { memeOeuvre(it.element, element) }

/** Le journal avec `nouvelle` en tête. Une série n'y figure qu'une fois, par son dernier épisode ouvert. */
fun journalAvec(journal: List<Reprise>, nouvelle: Reprise): List<Reprise> =
    (listOf(nouvelle) + journalSans(journal, nouvelle.element)).take(TAILLE_JOURNAL)

fun journalEnTexte(journal: List<Reprise>): String {
    val tableau = JSONArray()
    for (r in journal) {
        val o = JSONObject()
        o.put("cle", r.element.cle).put("titre", r.element.titre).put("sousTitre", r.element.sousTitre)
        o.put("dossier", r.element.dossier).put("id", r.element.id).put("extension", r.element.extension)
        o.put("image", r.element.image).put("position", r.position).put("duree", r.duree)
        r.element.serie?.let { o.put("serie", it) }
        tableau.put(o)
    }
    return tableau.toString()
}

/** Un journal illisible vaut un journal vide : on ne perd que la rangée de l'accueil. */
fun journalDepuis(texte: String): List<Reprise> = runCatching {
    val tableau = JSONArray(texte)
    (0 until tableau.length()).mapNotNull { rang ->
        val o = tableau.optJSONObject(rang) ?: return@mapNotNull null
        val cle = o.optString("cle")
        val id = o.optString("id")
        if (cle.isEmpty() || id.isEmpty()) return@mapNotNull null
        Reprise(
            AVoir(
                cle, o.optString("titre"), o.optString("sousTitre"), o.optString("dossier"), id, o.optString("extension"),
                o.optString("serie").ifEmpty { null }, o.optString("image"),
            ),
            o.optLong("position"), o.optLong("duree"),
        )
    }
}.getOrDefault(emptyList())

/** Un film ou une série gardé dans « Ma liste » : de quoi montrer son affiche et rouvrir sa fiche. */
data class Garde(val genre: Genre, val categorie: String, val titre: Titre)

private fun memeTitre(a: Garde, b: Garde) = a.genre == b.genre && a.titre.id == b.titre.id

/** La liste sans ce titre s'il y était, avec lui en tête sinon. */
fun listeBasculee(liste: List<Garde>, element: Garde): List<Garde> =
    if (liste.any { memeTitre(it, element) }) liste.filterNot { memeTitre(it, element) } else listOf(element) + liste

fun listeEnTexte(liste: List<Garde>): String {
    val tableau = JSONArray()
    for (g in liste) {
        tableau.put(
            JSONObject().put("genre", g.genre.name).put("categorie", g.categorie).put("id", g.titre.id).put("titre", g.titre.titre)
                .put("annee", g.titre.annee).put("affiche", g.titre.affiche).put("note", g.titre.note).put("extension", g.titre.extension),
        )
    }
    return tableau.toString()
}

/** Une liste illisible vaut une liste vide ; une entrée illisible est sautée. */
fun listeDepuis(texte: String): List<Garde> = runCatching {
    val tableau = JSONArray(texte)
    (0 until tableau.length()).mapNotNull { rang ->
        val o = tableau.optJSONObject(rang) ?: return@mapNotNull null
        val genre = Genre.entries.firstOrNull { it.name == o.optString("genre") } ?: return@mapNotNull null
        val id = o.optString("id")
        val categorie = o.optString("categorie")
        if (id.isEmpty() || categorie.isEmpty()) return@mapNotNull null
        Garde(
            genre, categorie,
            Titre(
                id = id, titre = o.optString("titre"), annee = o.optInt("annee"), affiche = o.optString("affiche"),
                note = o.optDouble("note", 0.0), ajout = 0, extension = o.optString("extension"), categorie = categorie,
            ),
        )
    }
}.getOrDefault(emptyList())

/**
 * Ce que l'on a commencé à regarder : la position de chaque film et de chaque épisode, et le dernier
 * épisode ouvert de chaque série. Chaque profil a les siens, source par source. Tout reste sur le
 * stockage privé de l'application.
 */
object Memoire {
    /** Le fichier du profil qui regarde, pour la source qui sert. */
    private fun fichier(contexte: Context) =
        contexte.getSharedPreferences(fichierDeMemoire(Session.profilActif, Session.sourceActive), Context.MODE_PRIVATE)

    /** Position de reprise en millisecondes, 0 s'il n'y a rien à reprendre. */
    fun position(contexte: Context, cle: String): Long {
        val morceaux = fichier(contexte).getString("p:$cle", null)?.split(";") ?: return 0
        return reprise(morceaux.getOrNull(0)?.toLongOrNull() ?: 0, morceaux.getOrNull(1)?.toLongOrNull() ?: 0)
    }

    fun retenir(contexte: Context, cle: String, position: Long, duree: Long) {
        val edition = fichier(contexte).edit()
        if (reprise(position, duree) > 0) edition.putString("p:$cle", "$position;$duree")
        else if (termine(position, duree)) edition.remove("p:$cle").putBoolean("v:$cle", true)
        edition.apply()
    }

    /** Le titre a été lu jusqu'au bout : plus rien à reprendre, et il compte comme vu. */
    fun terminer(contexte: Context, cle: String) {
        val journal = journal(contexte)
        fichier(contexte).edit().remove("p:$cle").putBoolean("v:$cle", true)
            .putString("journal", journalEnTexte(journal.filterNot { it.element.cle == cle }))
            .apply()
    }

    fun vu(contexte: Context, cle: String): Boolean = fichier(contexte).getBoolean("v:$cle", false)

    /** Part de ce qui a été regardé, entre 0 et 1 ; 0 s'il n'y a rien à reprendre. */
    fun avancement(contexte: Context, cle: String): Float {
        val morceaux = fichier(contexte).getString("p:$cle", null)?.split(";") ?: return 0f
        val position = morceaux.getOrNull(0)?.toLongOrNull() ?: 0
        val duree = morceaux.getOrNull(1)?.toLongOrNull() ?: 0
        return if (reprise(position, duree) > 0) position.toFloat() / duree else 0f
    }

    private fun journal(contexte: Context) = journalDepuis(fichier(contexte).getString("journal", "").orEmpty())

    /** Ce qui est à reprendre, du plus récent au plus ancien. */
    fun reprises(contexte: Context): List<Reprise> = journal(contexte).filter { reprise(it.position, it.duree) > 0 }

    /** Garde la position d'un titre et le place en tête de « Reprendre la lecture » ; l'en retire une fois vu. */
    fun retenirTitre(contexte: Context, element: AVoir, position: Long, duree: Long) {
        retenir(contexte, element.cle, position, duree)
        val suite = when {
            reprise(position, duree) > 0 -> journalAvec(journal(contexte), Reprise(element, position, duree))
            termine(position, duree) -> journalSans(journal(contexte), element)
            else -> return
        }
        fichier(contexte).edit().putString("journal", journalEnTexte(suite)).apply()
    }

    /** « Ma liste », le dernier ajout en tête. */
    fun liste(contexte: Context): List<Garde> = listeDepuis(fichier(contexte).getString("liste", "").orEmpty())

    fun dansLaListe(contexte: Context, genre: Genre, identifiant: String): Boolean =
        liste(contexte).any { it.genre == genre && it.titre.id == identifiant }

    /** Ajoute le titre à « Ma liste », ou l'en retire s'il y est. Rend vrai s'il y est désormais. */
    fun basculer(contexte: Context, element: Garde): Boolean {
        val suite = listeBasculee(liste(contexte), element)
        fichier(contexte).edit().putString("liste", listeEnTexte(suite)).apply()
        return suite.any { memeTitre(it, element) }
    }

    fun viderListe(contexte: Context) = fichier(contexte).edit().remove("liste").apply()

    /** Oublie tout ce qui a été regardé : positions de reprise, titres vus, dernier épisode de chaque série, journal. */
    fun effacerHistorique(contexte: Context) {
        val p = fichier(contexte)
        val edition = p.edit()
        for (cle in p.all.keys) {
            if (cle == "journal" || cle.startsWith("p:") || cle.startsWith("v:") || cle.startsWith("s:")) edition.remove(cle)
        }
        edition.apply()
    }

    fun dernierEpisode(contexte: Context, serie: String): String? = fichier(contexte).getString("s:$serie", null)

    fun retenirEpisode(contexte: Context, serie: String, episode: String) =
        fichier(contexte).edit().putString("s:$serie", episode).apply()
}
