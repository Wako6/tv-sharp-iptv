package fr.wako6.matv.donnees

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * Le catalogue de la recherche tel qu'il est gardé sur le disque : chaque chaîne, film ou série avec sa
 * clé de recherche, et l'instant (millisecondes depuis 1970) où le fournisseur l'a donné. Le relire
 * prend une seconde ; le redemander au fournisseur, deux minutes.
 *
 * Rien ici ne dépend d'Android : l'écriture et la relecture se testent sur le Mac.
 */
class CatalogueGarde(
    val date: Long,
    val chaines: List<Pair<String, Chaine>>,
    val films: List<Pair<String, Titre>>,
    val series: List<Pair<String, Titre>>,
)

private const val FORMAT = 0x4D545601       // « MTV », puis le numéro du format : à changer si les champs changent
private const val TROP = 2_000_000          // au-delà, le fichier est abîmé
private const val LONGUEUR = 4_000          // writeUTF refuse les textes de plus de 65 535 octets

/**
 * Ce qui distingue un compte d'un autre, sans l'écrire en clair une seconde fois : le catalogue gardé
 * pour un compte ne sert jamais à un autre. Le mot de passe n'y entre pas.
 */
fun empreinteDe(acces: Acces): String =
    MessageDigest.getInstance("SHA-256").digest("${acces.serveur.trim()}\n${acces.utilisateur.trim()}".toByteArray())
        .joinToString("") { "%02x".format(it) }

private fun DataOutputStream.texte(valeur: String) = writeUTF(if (valeur.length > LONGUEUR) valeur.take(LONGUEUR) else valeur)

private fun DataOutputStream.titres(titres: List<Pair<String, Titre>>) {
    writeInt(titres.size)
    for ((cle, t) in titres) {
        texte(cle); texte(t.id); texte(t.titre); writeInt(t.annee); texte(t.affiche)
        writeDouble(t.note); writeLong(t.ajout); texte(t.extension); texte(t.categorie)
    }
}

private fun DataInputStream.nombre(): Int = readInt().also { require(it in 0..TROP) }

private fun DataInputStream.titres(): List<Pair<String, Titre>> {
    val nombre = nombre()
    val titres = ArrayList<Pair<String, Titre>>(nombre)
    repeat(nombre) {
        val cle = readUTF()
        titres += cle to Titre(
            id = readUTF(), titre = readUTF(), annee = readInt(), affiche = readUTF(),
            note = readDouble(), ajout = readLong(), extension = readUTF(), categorie = readUTF(),
        )
    }
    return titres
}

/** Écrit le catalogue ; l'appelant ferme le flux. Seuls les champs que la recherche garde sont écrits. */
fun ecrireCatalogue(sortie: OutputStream, compte: String, catalogue: CatalogueGarde) {
    val flux = DataOutputStream(BufferedOutputStream(sortie, 64 * 1024))
    flux.writeInt(FORMAT)
    flux.writeUTF(compte)
    flux.writeLong(catalogue.date)
    flux.writeInt(catalogue.chaines.size)
    for ((cle, c) in catalogue.chaines) {
        flux.texte(cle); flux.texte(c.id); flux.texte(c.nom); flux.texte(c.logo); flux.texte(c.guide); flux.texte(c.categorie)
    }
    flux.titres(catalogue.films)
    flux.titres(catalogue.series)
    flux.flush()
}

/**
 * Relit un catalogue gardé. Rend null s'il est d'un autre compte, d'un autre format, tronqué ou abîmé :
 * dans tous ces cas, on le redemande au fournisseur.
 */
fun lireCatalogue(entree: InputStream, compte: String): CatalogueGarde? = try {
    val flux = DataInputStream(BufferedInputStream(entree, 64 * 1024))
    if (flux.readInt() != FORMAT || flux.readUTF() != compte) {
        null
    } else {
        val date = flux.readLong()
        val nombre = flux.nombre()
        val chaines = ArrayList<Pair<String, Chaine>>(nombre)
        repeat(nombre) {
            val cle = flux.readUTF()
            chaines += cle to Chaine(id = flux.readUTF(), nom = flux.readUTF(), logo = flux.readUTF(), guide = flux.readUTF(), categorie = flux.readUTF())
        }
        val films = flux.titres()
        val series = flux.titres()
        CatalogueGarde(date, chaines, films, series)
    }
} catch (e: Exception) {
    null
}

/** Vrai si le catalogue gardé est trop vieux pour servir sans être redemandé (ou si l'horloge a reculé). */
fun cataloguePerime(date: Long, maintenant: Long, fraicheur: Long): Boolean = maintenant - date !in 0..fraicheur
