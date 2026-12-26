package fr.wako6.matv.donnees

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Ce que l'application garde : le compte du fournisseur (sur le stockage privé de l'application,
 * jamais ailleurs) et, en mémoire, les listes déjà lues, pour qu'un retour en arrière ne recharge rien.
 */
object Session {
    private const val FICHIER = "compte"

    var acces by mutableStateOf(Acces("", "", ""))
        private set

    /** Listes de la TV en direct déjà lues. */
    var categories by mutableStateOf<List<Categorie>?>(null)
    val chaines = mutableStateMapOf<String, List<Chaine>>()

    /** Films et séries déjà lus : catégories par genre, titres par « genre:catégorie », fiches, épisodes. */
    val categoriesDe = mutableStateMapOf<Genre, List<Categorie>>()
    val titres = mutableStateMapOf<String, List<Titre>>()
    val fiches = mutableStateMapOf<String, Fiche>()
    val episodes = mutableStateMapOf<String, Map<Int, List<Episode>>>()

    /** Où l'on en était dans chaque catalogue : (catégorie, titre). */
    val positionCatalogue = mutableMapOf<Genre, Pair<String, String?>>()

    fun cleTitres(genre: Genre, categorie: String) = "${genre.name}:$categorie"

    /** Où l'on en était dans la TV en direct, pour y revenir au même endroit. */
    var categorieCourante by mutableStateOf<String?>(null)
    var chaineCourante by mutableStateOf<String?>(null)

    fun charger(contexte: Context) {
        val p = contexte.getSharedPreferences(FICHIER, Context.MODE_PRIVATE)
        acces = Acces(
            p.getString("serveur", "").orEmpty(),
            p.getString("utilisateur", "").orEmpty(),
            p.getString("mot_de_passe", "").orEmpty(),
        )
        categorieCourante = p.getString("categorie", null)
        chaineCourante = p.getString("chaine", null)
    }

    fun enregistrer(contexte: Context, nouveau: Acces) {
        contexte.getSharedPreferences(FICHIER, Context.MODE_PRIVATE).edit()
            .putString("serveur", nouveau.serveur)
            .putString("utilisateur", nouveau.utilisateur)
            .putString("mot_de_passe", nouveau.motDePasse)
            .apply()
        if (nouveau != acces) oublierListes()
        acces = nouveau
    }

    fun retenirPosition(contexte: Context, categorie: String, chaine: String) {
        categorieCourante = categorie
        chaineCourante = chaine
        contexte.getSharedPreferences(FICHIER, Context.MODE_PRIVATE).edit()
            .putString("categorie", categorie)
            .putString("chaine", chaine)
            .apply()
    }

    private fun oublierListes() {
        categories = null
        chaines.clear()
        categoriesDe.clear()
        titres.clear()
        fiches.clear()
        episodes.clear()
        positionCatalogue.clear()
    }

    fun fournisseur() = Xtream(acces)
}
