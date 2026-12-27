package fr.wako6.matv.donnees

import org.json.JSONArray
import org.json.JSONObject
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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
    val categorie: String = "",     // son bouquet ; rempli quand la chaîne vient de la recherche
)

/** Une émission d'une chaîne. Les heures sont en secondes depuis 1970. */
data class Programme(val titre: String, val resume: String, val debut: Long, val fin: Long)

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
    val categorie: String = "",     // la catégorie du fournisseur d'où vient le titre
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
    val bandeAnnonce: String = "",  // identifiant YouTube, vide s'il n'y en a pas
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

private val FRANCAIS = Regex("(^|[^A-Z])(FR|FRANCE|FRANCAIS|FRENCH)([^A-Z]|$)")

fun estFrancais(nom: String): Boolean = FRANCAIS.containsMatchIn(sansAccents(nom).uppercase())

/** Les bouquets français d'abord, les autres ensuite, chacun dans l'ordre du fournisseur. */
fun francaisDabord(categories: List<Categorie>): List<Categorie> {
    val (fr, autres) = categories.partition { estFrancais(it.nom) }
    return fr + autres
}

/** Les mots que les fournisseurs écrivent sans accent. */
private val ACCENTS = listOf(
    "Series" to "Séries", "Tele realite" to "Télé-réalité", "Quebec" to "Québec",
    "Noel" to "Noël", "Theatre" to "Théâtre", "Comedie" to "Comédie", "Francais" to "Français",
    "Recemment" to "Récemment", "Ajoutes" to "Ajoutés", "Ajoutees" to "Ajoutées", "Nouveautes" to "Nouveautés",
    "Generale" to "Générale", "Generales" to "Générales", "Generaliste" to "Généraliste",
    "Generalistes" to "Généralistes", "Cinema" to "Cinéma", "Regional" to "Régional", "Regionale" to "Régionale",
    "Regionales" to "Régionales", "Caraibes" to "Caraïbes", "Decouverte" to "Découverte",
    "Actualites" to "Actualités", "Evenement" to "Événement", "Evenements" to "Événements",
)

private fun avecAccents(texte: String): String {
    var propre = texte
    for ((avant, apres) in ACCENTS) {
        propre = propre.replace(Regex("\\b$avant\\b", RegexOption.IGNORE_CASE)) { trouve ->
            if (trouve.value.first().isUpperCase()) apres else apres.lowercase()
        }
    }
    return propre
}

private val PETITS_MOTS = setOf("de", "du", "des", "la", "le", "les", "et", "en", "au", "aux", "of", "the", "and")

private val SIGLES = setOf("DAZN", "BEIN", "UEFA", "FIFA", "HEVC", "VOSTFR")

/** 'COUPE DE FRANCE TV' -> 'Coupe de France TV' : les sigles et les mots courts restent en capitales. */
private fun enTitre(texte: String): String =
    texte.split(" ").filter { it.isNotEmpty() }.mapIndexed { rang, mot ->
        val bas = mot.lowercase()
        when {
            bas in PETITS_MOTS -> if (rang > 0) bas else bas.replaceFirstChar { it.uppercase() }
            mot.uppercase() in SIGLES -> mot.uppercase()
            mot.length <= 3 || mot.any { it.isDigit() } -> mot.uppercase()
            else -> bas.replaceFirstChar { it.uppercase() }
        }
    }.joinToString(" ")

private val PREFIXE_BOUQUET = Regex("^([A-Z0-9]{2,4}(?:-[A-Z0-9]{2,4})?)\\s*[|:]\\s*(.+)$")

/**
 * Le nom d'un bouquet de chaînes, tel qu'on le lit à l'écran. Un bouquet français perd son préfixe
 * et le mot « France » ; un autre garde son préfixe, qui dit d'où il vient.
 * 'EU | FRANCE GENERALE' -> 'Générale', 'FR-CAR| CARAIBES' -> 'Caraïbes', 'AR | ROTANA' -> 'AR · Rotana'.
 */
fun nomDeBouquet(nom: String): String {
    val brut = nom.replace(Regex("\\s+"), " ").trim()
    if (brut.isEmpty()) return "Sans nom"
    val trouve = PREFIXE_BOUQUET.find(brut)
    val prefixe = trouve?.groupValues?.get(1).orEmpty()
    var reste = trouve?.groupValues?.get(2)?.trim() ?: brut
    if (estFrancais(brut)) {
        val sansPays = reste.replace(Regex("^(FRANCE|FRENCH|FRAN[CÇ]AIS)\\b\\s*[-:|]?\\s*", RegexOption.IGNORE_CASE), "")
        if (sansPays.isNotEmpty()) reste = sansPays
        return avecAccents(enTitre(reste))
    }
    val propre = enTitre(reste)
    return if (prefixe.isEmpty()) propre else "$prefixe · $propre"
}

/** '✦●✦| GENERAL FHD |✦●✦', '##### SPORT #####' : un intertitre du fournisseur, pas une chaîne. */
fun estIntertitre(nom: String): Boolean {
    val brut = nom.trim()
    if (brut.isEmpty()) return false
    if (brut.none { it.isLetterOrDigit() }) return true
    val decor = "[^\\p{L}\\p{N}\\s]"
    return Regex("^(?:$decor\\s*){3,}.*?(?:\\s*$decor){3,}$").matches(brut)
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
    propre = avecAccents(propre)
    // les marques gardent leur majuscule
    for (marque in listOf("Netflix", "Disney", "Amazon", "Apple", "Canal", "Marvel", "HBO", "OCS", "DC")) {
        propre = propre.replace(Regex("\\b$marque\\b", RegexOption.IGNORE_CASE), marque)
    }
    return propre.ifEmpty { "Sans nom" }
}

/** "FR| L'Odyssée - 2026 [VOSTFR]" -> ("L'Odyssée [VOSTFR]", 2026). */
fun nettoyerTitre(nom: String): Pair<String, Int> {
    var titre = nom.replace(Regex("^\\s*[A-Z]{2,4}(-[A-Z]{2,4})?\\s*\\|\\s*"), "").trim()
    // « (VOSTFR) » dit la même chose que « [VOSTFR] » : une version, pas un morceau du titre
    titre = titre.replace(Regex("\\((VOSTFR|VOST|VFF|VFQ|VF|VO|MULTI|4K|UHD|FHD|HDR|HD|SD)\\)", RegexOption.IGNORE_CASE)) {
        "[${it.groupValues[1].uppercase()}]"
    }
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

/** 'Le Petit [VOSTFR] [4K]' -> 'VOSTFR · 4K'. */
fun etiquettesDe(titre: String): String =
    Regex("\\[([^\\]]*)]").findAll(titre).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.joinToString(" · ")

/** Ce qui fait qu'un titre est le même qu'un autre : ni étiquette, ni accent, ni ponctuation, ni casse. */
private fun cleDeTitre(titre: String): String {
    val simple = sansAccents(sansEtiquettes(titre)).lowercase()
    return simple.replace(Regex("[^\\p{L}\\p{N}]+"), "").ifEmpty { simple }
}

/**
 * Garde une seule entrée par titre et année, dans l'ordre reçu. Entre plusieurs variantes, celle
 * sans étiquette ([VOSTFR], [4K]…) est préférée.
 */
fun sansDoublons(titres: List<Titre>): List<Titre> {
    val choisis = LinkedHashMap<Pair<String, Int>, Titre>()
    for (t in titres) {
        val cle = cleDeTitre(t.titre) to t.annee
        val deja = choisis[cle]
        if (deja == null || ("[" in deja.titre && "[" !in t.titre)) choisis[cle] = t
    }
    return choisis.values.toList()
}

/** La catégorie des nouveautés (« Récemment ajoutés »), à défaut la première du fournisseur. */
fun categorieDesNouveautes(categories: List<Categorie>): Categorie? =
    categories.firstOrNull { c ->
        val nom = sansAccents(c.nom).lowercase()
        "recemment" in nom || "nouveaut" in nom || "ajout" in nom || "recent" in nom
    } ?: categories.firstOrNull()

/**
 * Le titre propre d'un épisode : sans le préfixe du fournisseur, le nom de la série ni le repère
 * de saison. "FR| Série - S01E02 - Le retour" -> "Le retour" ; "Série - S01E02" -> "".
 */
fun titreEpisode(brut: String): String {
    val texte = sansEtiquettes(brut.replace(Regex("\\s+"), " ").trim())
    val repere = Regex("\\bS\\d{1,3}\\s*[.\\- ]?\\s*E\\d{1,4}\\b", RegexOption.IGNORE_CASE).find(texte)
        ?: return texte.replace(Regex("^[A-Z]{2,4}(-[A-Z]{2,4})?\\s*\\|\\s*"), "").trim()
    return texte.substring(repere.range.last + 1).replace(Regex("^[\\s\\-–—:.|]+"), "").trim()
}

/** L'identifiant d'une vidéo YouTube, donné seul ou dans une adresse ; vide si le texte n'en contient pas. */
fun identifiantYoutube(texte: String): String {
    val brut = texte.trim()
    val trouve = Regex("(?:v=|youtu\\.be/|embed/)([A-Za-z0-9_-]{11})").find(brut)?.groupValues?.get(1)
    return trouve ?: brut.takeIf { Regex("[A-Za-z0-9_-]{11}").matches(it) }.orEmpty()
}

/** 'Jean Dujardin, Bérénice Bejo,' -> ['Jean Dujardin', 'Bérénice Bejo'] ; au plus `maximum` noms. */
fun nomsDe(casting: String, maximum: Int = 8): List<String> =
    casting.split(',', ';', '/').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(maximum)

/** 'Jean Dujardin' -> 'JD' ; un nom seul donne une lettre. */
fun initiales(nom: String): String {
    val mots = nom.split(' ', '-').filter { it.isNotBlank() }
    return listOfNotNull(mots.firstOrNull(), mots.lastOrNull()?.takeIf { mots.size > 1 })
        .joinToString("") { it.first().uppercase() }
}

private val LANGUES = mapOf(
    "fr" to "Français", "fra" to "Français", "fre" to "Français",
    "en" to "Anglais", "eng" to "Anglais",
    "es" to "Espagnol", "spa" to "Espagnol",
    "de" to "Allemand", "deu" to "Allemand", "ger" to "Allemand",
    "it" to "Italien", "ita" to "Italien",
    "pt" to "Portugais", "por" to "Portugais",
    "ar" to "Arabe", "ara" to "Arabe",
    "ja" to "Japonais", "jpn" to "Japonais",
    "ko" to "Coréen", "kor" to "Coréen",
    "ru" to "Russe", "rus" to "Russe",
    "tr" to "Turc", "tur" to "Turc",
    "nl" to "Néerlandais", "nld" to "Néerlandais", "dut" to "Néerlandais",
)

private val REDITES = setOf(
    "french", "francais", "english", "anglais", "spanish", "espanol", "german", "deutsch", "italian", "italiano",
    "portuguese", "arabic", "japanese", "korean", "russian", "turkish", "dutch", "und", "undefined", "unknown",
)

/**
 * Le nom montré pour une piste audio ou de sous-titres : sa langue en français, ce que le fichier en dit
 * ('Forced', 'VFQ'…) et, pour le son, 'stéréo' ou '5.1'. Sans langue connue : 'Piste 2'.
 */
fun nomDePiste(langue: String?, etiquette: String?, canaux: Int, rang: Int): String {
    val code = langue.orEmpty().lowercase().substringBefore('-')
    val nom = LANGUES[code] ?: "Piste $rang"
    // ce que le fichier ajoute n'est gardé que s'il apprend quelque chose : pas « English » après « Anglais »
    val precision = etiquette.orEmpty().trim().takeIf {
        it.isNotEmpty() && !it.equals(nom, ignoreCase = true) && !it.equals(code, ignoreCase = true) && sansAccents(it).lowercase() !in REDITES
    }
    val son = when (canaux) {
        1 -> "mono"
        2 -> "stéréo"
        6 -> "5.1"
        8 -> "7.1"
        else -> null
    }
    return listOfNotNull(nom, precision, son).joinToString("  ·  ")
}

/**
 * Le texte d'un champ du guide des programmes. Le fournisseur l'envoie en base64 ; s'il arrive en
 * clair, il est rendu tel quel.
 */
fun texteDuGuide(brut: String): String {
    val propre = brut.trim()
    if (propre.isEmpty()) return ""
    val decode = runCatching {
        val octets = Base64.getDecoder().decode(propre)
        Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(octets)).toString()   // refuse ce qui n'est pas du texte
    }.getOrNull()
    val lisible = decode != null && decode.none { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }
    return (if (lisible) decode!! else propre).replace(Regex("\\s+"), " ").trim()
}

private fun heureDuGuide(texte: String): Long = runCatching {
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(texte)!!.time / 1000
}.getOrDefault(0)

/**
 * Les émissions d'une réponse « get_short_epg », de la plus proche à la plus lointaine. Une réponse
 * vide ou illisible donne une liste vide : beaucoup de chaînes n'ont pas de programme.
 */
fun programmesDepuis(texte: String): List<Programme> {
    val liste = runCatching { JSONObject(texte.trim()).optJSONArray("epg_listings") }.getOrNull() ?: return emptyList()
    return (0 until liste.length()).mapNotNull { rang ->
        val e = liste.optJSONObject(rang) ?: return@mapNotNull null
        val titre = texteDuGuide(e.texte("title"))
        val debut = e.entier("start_timestamp").takeIf { it > 0 } ?: heureDuGuide(e.texte("start"))
        val fin = e.entier("stop_timestamp").takeIf { it > 0 } ?: heureDuGuide(e.texte("end"))
        if (titre.isEmpty() || debut <= 0 || fin <= debut) null
        else Programme(titre, texteDuGuide(e.texte("description")), debut, fin)
    }.distinctBy { it.debut }.sortedBy { it.debut }
}

/** L'émission diffusée à cet instant, s'il y en a une de connue. */
fun enCours(programmes: List<Programme>, maintenant: Long): Programme? =
    programmes.firstOrNull { maintenant >= it.debut && maintenant < it.fin }

/** L'émission qui vient après celle de cet instant. */
fun ensuite(programmes: List<Programme>, maintenant: Long): Programme? = programmes.firstOrNull { it.debut > maintenant }

/** Part déjà diffusée d'une émission, entre 0 et 1. */
fun avancementDe(programme: Programme, maintenant: Long): Float =
    ((maintenant - programme.debut).toFloat() / (programme.fin - programme.debut)).coerceIn(0f, 1f)

/** '20:55', à l'heure de la télé. */
fun heureDe(secondes: Long, fuseau: TimeZone = TimeZone.getDefault()): String =
    SimpleDateFormat("HH:mm", Locale.FRANCE).apply { timeZone = fuseau }.format(Date(secondes * 1000))

/**
 * Vrai quand le programme d'une chaîne est à redemander : il ne dit plus rien de l'instant présent, et
 * la dernière demande date d'au moins dix minutes (une chaîne sans programme n'est pas redemandée sans cesse).
 */
fun guidePerime(programmes: List<Programme>, lu: Long, maintenant: Long): Boolean =
    enCours(programmes, maintenant) == null && maintenant - lu >= 600

/**
 * Lit un tableau JSON au fil de l'eau et rend ses objets un par un, en texte. Le catalogue entier d'un
 * fournisseur pèse des dizaines de mégaoctets : il n'est jamais tenu d'un bloc en mémoire.
 * Une réponse qui n'est pas un tableau (compte refusé, page d'erreur) est une erreur.
 */
fun objetsDe(source: Reader, surObjet: (String) -> Unit) {
    val tampon = CharArray(16 * 1024)
    val objet = StringBuilder()
    var profondeur = 0
    var dansTexte = false
    var echappe = false
    var commence = false
    while (true) {
        val lus = source.read(tampon)
        if (lus < 0) break
        for (rang in 0 until lus) {
            val c = tampon[rang]
            if (!commence) {
                if (c.isWhitespace() || c == '\uFEFF') continue
                require(c == '[') { "Ce n'est pas une liste" }
                commence = true
                continue
            }
            if (profondeur > 0) objet.append(c)
            if (dansTexte) {
                if (echappe) echappe = false
                else if (c == '\\') echappe = true
                else if (c == '"') dansTexte = false
            } else when (c) {
                '"' -> dansTexte = true
                '{' -> {
                    if (profondeur == 0) objet.append(c)
                    profondeur++
                }
                '}' -> if (profondeur > 0) {
                    profondeur--
                    if (profondeur == 0) {
                        surObjet(objet.toString())
                        objet.setLength(0)
                    }
                }
            }
        }
    }
    require(commence) { "Réponse vide" }
}

/** La forme sous laquelle un nom est comparé dans la recherche : 'Les Misérables (2012)' -> 'les miserables 2012'. */
fun cleDeRecherche(texte: String): String =
    sansAccents(texte).lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

/**
 * Les éléments qui répondent à une recherche, les meilleurs d'abord : ceux dont le nom commence par elle,
 * puis ceux dont un mot commence par elle, puis ceux qui en contiennent tous les mots. `demande` et les
 * clés des éléments sont passées par `cleDeRecherche`. Dans chaque groupe, l'ordre reçu est gardé.
 */
fun <T> chercher(elements: List<Pair<String, T>>, demande: String, maximum: Int): List<T> {
    if (demande.isEmpty()) return emptyList()
    val mots = demande.split(' ')
    val groupes = List(3) { ArrayList<T>() }
    for ((cle, element) in elements) {
        val rang = when {
            cle.startsWith(demande) -> 0
            " $demande" in cle -> 1
            mots.size > 1 && mots.all { it in cle } -> 2
            mots.size == 1 && demande in cle -> 2
            else -> continue
        }
        if (groupes[rang].size < maximum) groupes[rang] += element
        if (groupes[0].size >= maximum) break
    }
    return groupes.flatten().take(maximum)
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

/** Ouvre une adresse et donne sa réponse à lire au fil de l'eau. Remplacé par un faux dans les essais. */
fun parcourirHttp(adresse: String, bloc: (Reader) -> Unit, delai: Int = 60_000) {
    val connexion = URL(adresse).openConnection() as HttpURLConnection
    try {
        connexion.connectTimeout = 20_000
        connexion.readTimeout = delai
        connexion.setRequestProperty("User-Agent", "Mozilla/5.0")
        connexion.instanceFollowRedirects = true
        if (connexion.responseCode !in 200..299) throw Indisponible("Le fournisseur a répondu par une erreur")
        connexion.inputStream.bufferedReader(Charsets.UTF_8).use(bloc)
    } finally {
        connexion.disconnect()
    }
}

class Xtream(
    private val acces: Acces,
    private val parcourir: (String, (Reader) -> Unit) -> Unit = { adresse, bloc -> parcourirHttp(adresse, bloc) },
    private val lire: (String) -> String = { lireHttp(it) },
) {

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

    /** Parcourt une liste entière du fournisseur sans la tenir en mémoire ; un objet illisible est sauté. */
    private fun tout(action: String, surObjet: (JSONObject) -> Unit) {
        try {
            parcourir(adresse(action)) { source ->
                objetsDe(source) { texte -> runCatching { JSONObject(texte) }.getOrNull()?.let(surObjet) }
            }
        } catch (e: Indisponible) {
            throw e
        } catch (e: Exception) {
            // jamais le message d'origine : il peut contenir l'adresse, donc les identifiants
            throw Indisponible("Catalogue indisponible pour le moment")
        }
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

    /** Les bouquets, les français d'abord, sous leur nom lisible. */
    fun categoriesDirect(): List<Categorie> =
        liste("get_live_categories").mapNotNull { c ->
            val id = c.texte("category_id")
            if (id.isEmpty()) null else Categorie(id, c.texte("category_name"))
        }.let { brutes -> francaisDabord(brutes).map { it.copy(nom = nomDeBouquet(it.nom)) } }

    private fun chaine(c: JSONObject): Chaine? {
        val id = c.texte("stream_id")
        // les intertitres que le fournisseur glisse dans ses listes ne sont pas des chaînes
        if (id.isEmpty() || estIntertitre(c.texte("name"))) return null
        return Chaine(
            id, nomDeChaine(c.texte("name")), adresseImage(c.texte("stream_icon")), c.texte("epg_channel_id"),
            categorie = c.texte("category_id"),
        )
    }

    fun chaines(categorie: String): List<Chaine> = liste("get_live_streams", "category_id" to categorie).mapNotNull { chaine(it) }

    /** Toutes les chaînes du fournisseur, tous bouquets confondus : c'est dans cette liste que l'on cherche. */
    fun toutesLesChaines(): List<Chaine> {
        val chaines = ArrayList<Chaine>()
        tout("get_live_streams") { c -> chaine(c)?.takeIf { it.categorie.isNotEmpty() }?.let { chaines += it } }
        return chaines
    }

    /** Les émissions en cours et à venir d'une chaîne ; liste vide si le fournisseur n'a pas son programme. */
    fun programmes(chaine: String): List<Programme> =
        programmesDepuis(appel("get_short_epg", "stream_id" to chaine, "limit" to "4"))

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
    private fun film(f: JSONObject, categorie: String): Titre? {
        val id = f.texte("stream_id")
        if (id.isEmpty()) return null
        val (titre, annee) = nettoyerTitre(f.texte("name"))
        return Titre(
            id = id, titre = titre, annee = annee, affiche = adresseImage(f.texte("stream_icon")),
            note = f.note("rating"), ajout = f.entier("added"),
            extension = f.texte("container_extension").ifEmpty { "mp4" }, categorie = categorie,
        )
    }

    /** `complet` : avec le résumé, la distribution et la grande image, dont la fiche a besoin et pas la recherche. */
    private fun serie(s: JSONObject, categorie: String, complet: Boolean): Titre? {
        val id = s.texte("series_id")
        if (id.isEmpty()) return null
        val (titre, annee) = nettoyerTitre(s.texte("name"))
        return Titre(
            id = id, titre = titre, annee = if (annee > 0) annee else anneeDe(s.texte("releaseDate")),
            affiche = adresseImage(s.texte("cover")), note = s.note("rating"), ajout = s.entier("last_modified"),
            fond = if (complet) adresseImage(s.premier("backdrop_path")) else "", resume = if (complet) s.texte("plot") else "",
            genre = if (complet) s.texte("genre") else "", casting = if (complet) s.texte("cast") else "", categorie = categorie,
        )
    }

    fun films(categorie: String): List<Titre> =
        sansDoublons(liste("get_vod_streams", "category_id" to categorie).mapNotNull { film(it, categorie) }.sortedByDescending { it.ajout })

    fun series(categorie: String): List<Titre> =
        sansDoublons(liste("get_series", "category_id" to categorie).mapNotNull { serie(it, categorie, complet = true) }.sortedByDescending { it.ajout })

    /**
     * Tous les films des catégories données, du plus récent au plus ancien et sans doublon : c'est dans
     * cette liste que l'on cherche. Chacun garde sa catégorie, pour rouvrir sa fiche.
     */
    fun tousLesFilms(categories: Set<String>): List<Titre> {
        val films = ArrayList<Titre>()
        tout("get_vod_streams") { f ->
            val categorie = f.texte("category_id")
            if (categorie in categories) film(f, categorie)?.let { films += it }
        }
        return sansDoublons(films.sortedByDescending { it.ajout })
    }

    fun toutesLesSeries(categories: Set<String>): List<Titre> {
        val series = ArrayList<Titre>()
        tout("get_series") { s ->
            val categorie = s.texte("category_id")
            if (categorie in categories) serie(s, categorie, complet = false)?.let { series += it }
        }
        return sansDoublons(series.sortedByDescending { it.ajout })
    }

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
            bandeAnnonce = identifiantYoutube(infos.texte("youtube_trailer")),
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
                val titre = titreEpisode(e.texte("title"))
                saisons.getOrPut(saison) { mutableListOf() } += Episode(
                    id = id, extension = e.texte("container_extension").ifEmpty { "mp4" }, saison = saison,
                    numero = e.texte("episode_num").toIntOrNull() ?: 0, titre = titre,
                    image = adresseImage(infos.texte("movie_image").ifEmpty { infos.texte("cover_big") }), resume = infos.texte("plot"),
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
