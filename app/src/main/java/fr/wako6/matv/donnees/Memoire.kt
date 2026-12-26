package fr.wako6.matv.donnees

import android.content.Context

/** Position à laquelle reprendre : rien avant une minute, rien non plus quand il ne reste que le générique. */
fun reprise(position: Long, duree: Long): Long =
    if (duree > 0 && position >= 60_000 && position < duree * 95 / 100) position else 0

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

/**
 * Ce que l'on a commencé à regarder : la position de chaque film et de chaque épisode, et le dernier
 * épisode ouvert de chaque série. Tout reste sur le stockage privé de l'application.
 */
object Memoire {
    private const val FICHIER = "memoire"

    private fun fichier(contexte: Context) = contexte.getSharedPreferences(FICHIER, Context.MODE_PRIVATE)

    /** Position de reprise en millisecondes, 0 s'il n'y a rien à reprendre. */
    fun position(contexte: Context, cle: String): Long {
        val morceaux = fichier(contexte).getString("p:$cle", null)?.split(";") ?: return 0
        return reprise(morceaux.getOrNull(0)?.toLongOrNull() ?: 0, morceaux.getOrNull(1)?.toLongOrNull() ?: 0)
    }

    fun retenir(contexte: Context, cle: String, position: Long, duree: Long) {
        val edition = fichier(contexte).edit()
        if (reprise(position, duree) > 0) edition.putString("p:$cle", "$position;$duree") else if (duree > 0 && position >= 60_000) edition.remove("p:$cle")
        edition.apply()
    }

    fun oublier(contexte: Context, cle: String) = fichier(contexte).edit().remove("p:$cle").apply()

    fun dernierEpisode(contexte: Context, serie: String): String? = fichier(contexte).getString("s:$serie", null)

    fun retenirEpisode(contexte: Context, serie: String, episode: String) =
        fichier(contexte).edit().putString("s:$serie", episode).apply()
}
