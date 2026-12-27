package fr.wako6.matv.donnees

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Ce que l'application garde : les sources (les comptes des fournisseurs, sur le stockage privé de
 * l'application, jamais ailleurs), les profils et, en mémoire, les listes déjà lues, pour qu'un retour
 * en arrière ne recharge rien.
 */
object Session {
    private const val FICHIER = "compte"
    private val AUCUN = Acces("", "", "")

    /** Les sources enregistrées, et le numéro de celle qui sert. */
    var sources by mutableStateOf<List<Source>>(emptyList())
        private set
    var sourceActive by mutableStateOf(0)
        private set

    /** Le compte de la source qui sert ; vide tant qu'il n'y en a aucune. */
    var acces by mutableStateOf(AUCUN)
        private set

    /** Les profils de la maison, et le numéro de celui qui regarde. */
    var profils by mutableStateOf(listOf(Profil(0, "Principal", 0)))
        private set
    var profilActif by mutableStateOf(0)
        private set

    val profil: Profil get() = profils.firstOrNull { it.id == profilActif } ?: profils.first()

    /** Listes de la TV en direct déjà lues. */
    var categories by mutableStateOf<List<Categorie>?>(null)
    val chaines = mutableStateMapOf<String, List<Chaine>>()

    /** Le programme d'une chaîne, et l'instant (en secondes) où il a été demandé. */
    class Guide(val programmes: List<Programme>, val lu: Long)

    val guides = mutableStateMapOf<String, Guide>()

    /** Deux demandes de programme à la fois, pas plus : une grille de chaînes en déclenche beaucoup. */
    private val guichet = Semaphore(2)

    private val demandes = mutableSetOf<String>()

    /** Demande le programme d'une chaîne s'il n'est pas déjà connu. Un échec est silencieux : il vaut « pas de programme ». */
    suspend fun lireGuide(chaine: String) {
        if (!demandes.add(chaine)) return     // déjà demandé, la réponse arrive
        try {
            guichet.withPermit {
                val maintenant = System.currentTimeMillis() / 1000
                val connu = guides[chaine]
                if (connu != null && !guidePerime(connu.programmes, connu.lu, maintenant)) return
                val source = fournisseur()
                val lus = try {
                    withContext(Dispatchers.IO) { source.programmes(chaine) }
                } catch (e: Indisponible) {
                    emptyList()
                }
                guides[chaine] = Guide(lus, maintenant)
            }
        } finally {
            demandes.remove(chaine)
        }
    }

    /** Films et séries déjà lus : catégories par genre, titres par « genre:catégorie », fiches, épisodes. */
    val categoriesDe = mutableStateMapOf<Genre, List<Categorie>>()
    val titres = mutableStateMapOf<String, List<Titre>>()
    val fiches = mutableStateMapOf<String, Fiche>()
    val episodes = mutableStateMapOf<String, Map<Int, List<Episode>>>()

    /**
     * Titres ouverts depuis la recherche ou « Ma liste », par « genre:identifiant » : leur fiche s'en
     * sert si la catégorie d'origine ne les contient plus.
     */
    val connus = mutableMapOf<String, Titre>()

    fun connaitre(genre: Genre, titre: Titre) {
        connus["${genre.name}:${titre.id}"] = titre
    }

    // ------------------------------------------------------------------ recherche

    /** Tout ce dans quoi l'on cherche, chaque élément avec sa clé de recherche ; null tant que ce n'est pas lu. */
    var indexChaines by mutableStateOf<List<Pair<String, Chaine>>?>(null)
        private set
    var indexFilms by mutableStateOf<List<Pair<String, Titre>>?>(null)
        private set
    var indexSeries by mutableStateOf<List<Pair<String, Titre>>?>(null)
        private set
    var panneRecherche by mutableStateOf<String?>(null)
        private set

    /** Ce que l'on a tapé dans la recherche, et le résultat que l'on a ouvert, pour y revenir. */
    var recherche = ""
    var retourRecherche: String? = null

    /** Le titre de « Ma liste » que l'on a ouvert, pour y revenir. */
    var retourListe: String? = null

    /** Vrai tant qu'une lecture du catalogue, sur le disque ou chez le fournisseur, est en cours. */
    var preparationEnCours by mutableStateOf(false)
        private set

    /** Vrai pendant que le catalogue gardé sur le disque, déjà utilisable, est redemandé au fournisseur. */
    var majRecherche by mutableStateOf(false)
        private set

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var preparation: Job? = null
    private var dossier: File? = null
    private var dateCatalogue = 0L
    private const val FRAICHEUR = 12 * 3600 * 1000L      // au-delà, le catalogue gardé est redemandé en fond

    private val catalogueComplet get() = indexChaines != null && indexFilms != null && indexSeries != null

    /**
     * Prépare le catalogue entier pour la recherche. Il vient d'abord du disque, s'il y a été gardé pour
     * ce compte : c'est l'affaire d'une seconde. Sinon, ou s'il a plus de douze heures, il est demandé au
     * fournisseur (les chaînes, puis les films, puis les séries, l'un après l'autre) : c'est long, deux
     * minutes chez un gros fournisseur, alors cela continue même si l'on quitte la recherche, et le
     * catalogue gardé sert en attendant.
     */
    fun preparerRecherche(forcer: Boolean = false) {
        if (preparation?.isActive == true) return
        if (!forcer && catalogueComplet && !cataloguePerime(dateCatalogue, System.currentTimeMillis(), FRAICHEUR)) return
        panneRecherche = null
        preparationEnCours = true
        val source = fournisseur()
        val compte = empreinteDe(acces)
        val fichier = fichierCatalogue()
        var moi: Job? = null
        moi = portee.launch {
            try {
                if (!catalogueComplet && fichier != null) {
                    val garde = withContext(Dispatchers.IO) {
                        if (fichier.isFile) fichier.inputStream().use { lireCatalogue(it, compte) } else null
                    }
                    if (garde != null) {
                        indexChaines = garde.chaines
                        indexFilms = garde.films
                        indexSeries = garde.series
                        dateCatalogue = garde.date
                    }
                }
                // Les noms des bouquets, pour les chaînes trouvées : une courte demande, que le disque ne remplace pas.
                if (categories == null) {
                    try {
                        categories = withContext(Dispatchers.IO) { source.categoriesDirect() }
                    } catch (e: Indisponible) {
                        if (!catalogueComplet) throw e
                    }
                }
                if (!forcer && catalogueComplet && !cataloguePerime(dateCatalogue, System.currentTimeMillis(), FRAICHEUR)) return@launch

                // Au fournisseur. Sans catalogue gardé, chaque partie sert dès qu'elle est lue ; avec, tout est remplacé d'un coup à la fin.
                val enFond = catalogueComplet
                majRecherche = enFond
                val chaines = indexChaines?.takeIf { !enFond }
                    ?: withContext(Dispatchers.IO) { source.toutesLesChaines().map { cleDeRecherche(it.nom) to it } }
                if (!enFond) indexChaines = chaines
                val lus = HashMap<Genre, List<Pair<String, Titre>>>()
                for (genre in Genre.entries) {
                    val connu = (if (genre == Genre.FILMS) indexFilms else indexSeries)?.takeIf { !enFond }
                    val index = connu ?: run {
                        val voulues = (categoriesDe[genre] ?: withContext(Dispatchers.IO) { source.categories(genre) }.also { categoriesDe[genre] = it })
                            .map { it.id }.toSet()
                        withContext(Dispatchers.IO) {
                            val titres = if (genre == Genre.FILMS) source.tousLesFilms(voulues) else source.toutesLesSeries(voulues)
                            titres.map { cleDeRecherche(sansEtiquettes(it.titre)) to it }
                        }
                    }
                    lus[genre] = index
                    if (!enFond) {
                        if (genre == Genre.FILMS) indexFilms = index else indexSeries = index
                    }
                }
                val films = lus.getValue(Genre.FILMS)
                val series = lus.getValue(Genre.SERIES)
                if (enFond) {
                    indexChaines = chaines
                    indexFilms = films
                    indexSeries = series
                }
                dateCatalogue = System.currentTimeMillis()
                if (fichier != null) {
                    val catalogue = CatalogueGarde(dateCatalogue, chaines, films, series)
                    withContext(Dispatchers.IO) {
                        // écrit à côté puis mis en place d'un geste : une coupure de courant ne laisse pas un fichier à moitié écrit
                        val brouillon = File(fichier.parentFile, "${fichier.name}.tmp")
                        runCatching {
                            brouillon.outputStream().use { ecrireCatalogue(it, compte, catalogue) }
                            if (!brouillon.renameTo(fichier)) brouillon.delete()
                        }.onFailure { brouillon.delete() }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Une mise à jour manquée ne se dit pas : le catalogue gardé sert toujours, et elle sera retentée.
                // Jamais le message d'une erreur inattendue : il peut contenir l'adresse, donc les identifiants.
                if (!catalogueComplet) panneRecherche = (e as? Indisponible)?.message ?: "Catalogue indisponible pour le moment"
            } finally {
                // Une lecture interrompue (changement de source) ne touche pas à l'état de celle qui l'a remplacée.
                if (preparation === moi || preparation == null) {
                    majRecherche = false
                    preparationEnCours = false
                }
            }
        }
        preparation = moi
    }

    /** Le fichier du catalogue de la source qui sert. */
    private fun fichierCatalogue(): File? = dossier?.let { File(it, fichierDeCatalogue(sourceActive)) }

    /** Le catalogue gardé sur le disque : quand il a été écrit et ce qu'il pèse ; null s'il n'y en a pas. */
    fun catalogueGarde(): Pair<Long, Long>? =
        fichierCatalogue()?.takeIf { it.isFile }?.let { it.lastModified() to it.length() }

    /** Efface le catalogue de la recherche, du disque comme de la mémoire : il sera relu au prochain passage. */
    fun oublierCatalogue() {
        viderCatalogue()
        fichierCatalogue()?.delete()
    }

    /** Oublie le catalogue lu en mémoire ; celui du disque reste. */
    private fun viderCatalogue() {
        preparation?.cancel()
        preparation = null
        dateCatalogue = 0L
        majRecherche = false
        preparationEnCours = false
        indexChaines = null
        indexFilms = null
        indexSeries = null
        panneRecherche = null
    }

    /** Où l'on en était dans chaque catalogue : (catégorie, titre). */
    val positionCatalogue = mutableMapOf<Genre, Pair<String, String?>>()

    fun cleTitres(genre: Genre, categorie: String) = "${genre.name}:$categorie"

    /** L'élément de l'accueil que l'on a ouvert (« une », « reprise:… », « FILMS:… »), pour y revenir. */
    var retourAccueil: String? = null

    /** Moment du dernier appui sur la télécommande : l'accueil ne prend pas la sélection à qui navigue déjà. */
    var dernierAppui = 0L

    /** Où l'on en était dans la TV en direct, pour y revenir au même endroit. */
    var categorieCourante by mutableStateOf<String?>(null)
    var chaineCourante by mutableStateOf<String?>(null)

    private fun fichier(contexte: Context) = contexte.getSharedPreferences(FICHIER, Context.MODE_PRIVATE)

    fun charger(contexte: Context) {
        dossier = contexte.filesDir
        val p = fichier(contexte)
        val texte = p.getString("sources", null)
        val ancien = Acces(
            p.getString("serveur", "").orEmpty(),
            p.getString("utilisateur", "").orEmpty(),
            p.getString("mot_de_passe", "").orEmpty(),
        )
        sources = sourcesInitiales(texte, ancien)
        if (texte == null && sources.isNotEmpty()) {
            // Le compte d'avant les sources multiples est devenu la première source : il n'est plus gardé deux fois.
            p.edit().putString("sources", sourcesEnTexte(sources)).putInt("source", sources.first().id)
                .remove("serveur").remove("utilisateur").remove("mot_de_passe").apply()
        }
        sourceActive = p.getInt("source", 0).takeIf { id -> sources.any { it.id == id } } ?: sources.firstOrNull()?.id ?: 0
        acces = sources.firstOrNull { it.id == sourceActive }?.acces ?: AUCUN
        profils = profilsDepuis(p.getString("profils", "").orEmpty())
        profilActif = p.getInt("profil", 0).takeIf { id -> profils.any { it.id == id } } ?: profils.first().id
        categorieCourante = p.getString("categorie", null)
        chaineCourante = p.getString("chaine", null)
    }

    // ------------------------------------------------------------------ sources

    private fun ecrireSources(contexte: Context) {
        val edition = fichier(contexte).edit().putString("sources", sourcesEnTexte(sources)).putInt("source", sourceActive)
        if (categorieCourante == null) edition.remove("categorie").remove("chaine")
        edition.apply()
    }

    /** Change de source : tout ce qui a été lu chez la précédente est oublié, son catalogue gardé reste sur le disque. */
    private fun servir(source: Source?) {
        oublierListes()
        sourceActive = source?.id ?: 0
        acces = source?.acces ?: AUCUN
        categorieCourante = null
        chaineCourante = null
    }

    /** Ajoute une source (`id` nul) ou change celle-là. La première ajoutée est celle qui sert. Rend son numéro. */
    fun enregistrerSource(contexte: Context, id: Int?, nom: String, nouveau: Acces): Int {
        val numero = id ?: prochainNumero(sources.map { it.id })
        val source = Source(numero, nom, nouveau)
        val premiere = sources.isEmpty()
        sources = if (id == null) sources + source else sources.map { if (it.id == id) source else it }
        if (premiere) servir(source)
        else if (numero == sourceActive && nouveau != acces) {
            oublierListes()
            acces = nouveau
        }
        ecrireSources(contexte)
        return numero
    }

    fun activerSource(contexte: Context, id: Int) {
        val source = sources.firstOrNull { it.id == id } ?: return
        if (id == sourceActive) return
        servir(source)
        ecrireSources(contexte)
    }

    /** Retire une source, avec son catalogue gardé et ce que chaque profil y avait regardé. */
    fun supprimerSource(contexte: Context, id: Int) {
        if (sources.none { it.id == id }) return
        val servait = id == sourceActive
        sources = sources.filterNot { it.id == id }
        if (servait) servir(sources.firstOrNull())
        dossier?.let { File(it, fichierDeCatalogue(id)).delete() }
        for (p in profils) contexte.deleteSharedPreferences(fichierDeMemoire(p.id, id))
        ecrireSources(contexte)
    }

    // ------------------------------------------------------------------ profils

    private fun ecrireProfils(contexte: Context) =
        fichier(contexte).edit().putString("profils", profilsEnTexte(profils)).putInt("profil", profilActif).apply()

    /** Ajoute un profil (`id` nul) ou change celui-là. Rend son numéro. */
    fun enregistrerProfil(contexte: Context, id: Int?, nom: String, couleur: Int): Int {
        val numero = id ?: prochainNumero(profils.map { it.id })
        val nouveau = Profil(numero, nom, couleur)
        profils = if (id == null) profils + nouveau else profils.map { if (it.id == id) nouveau else it }
        ecrireProfils(contexte)
        return numero
    }

    /** Passe la télé à ce profil : son historique, sa liste et ses préférences de lecture. */
    fun choisirProfil(contexte: Context, id: Int) {
        if (profils.none { it.id == id }) return
        profilActif = id
        ecrireProfils(contexte)
        Preferences.charger(contexte)
        recherche = ""
        retourRecherche = null
        retourListe = null
        retourAccueil = null
        positionCatalogue.clear()
    }

    /** Retire un profil avec son historique, sa liste et ses préférences. Le dernier ne se retire pas. */
    fun supprimerProfil(contexte: Context, id: Int) {
        if (profils.size < 2 || profils.none { it.id == id }) return
        profils = profils.filterNot { it.id == id }
        // Les fichiers d'une source retirée sont partis avec elle : il ne reste que ceux des sources d'aujourd'hui.
        for (source in sources) contexte.deleteSharedPreferences(fichierDeMemoire(id, source.id))
        if (id != 0) contexte.deleteSharedPreferences(fichierDeReglages(id))
        if (id == profilActif) choisirProfil(contexte, profils.first().id) else ecrireProfils(contexte)
    }

    fun retenirPosition(contexte: Context, categorie: String, chaine: String) {
        categorieCourante = categorie
        chaineCourante = chaine
        fichier(contexte).edit()
            .putString("categorie", categorie)
            .putString("chaine", chaine)
            .apply()
    }

    private fun oublierListes() {
        viderCatalogue()        // celui du disque porte l'empreinte de son compte : il ne servira à aucun autre
        recherche = ""
        retourRecherche = null
        retourListe = null
        connus.clear()
        categories = null
        chaines.clear()
        guides.clear()
        categoriesDe.clear()
        titres.clear()
        fiches.clear()
        episodes.clear()
        positionCatalogue.clear()
    }

    fun fournisseur() = Xtream(acces)
}
