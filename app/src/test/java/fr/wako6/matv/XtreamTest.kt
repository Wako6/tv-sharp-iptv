package fr.wako6.matv

import fr.wako6.matv.donnees.Acces
import fr.wako6.matv.donnees.Categorie
import fr.wako6.matv.donnees.Indisponible
import fr.wako6.matv.donnees.Refus
import fr.wako6.matv.donnees.Xtream
import fr.wako6.matv.donnees.francaisDabord
import fr.wako6.matv.donnees.nomDeChaine
import fr.wako6.matv.donnees.serveurNormalise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamTest {
    private val acces = Acces("http://serveur.exemple:8080/", "moi", "se cret")

    @Test
    fun adresseDuServeur() {
        assertEquals("http://serveur.exemple:8080/", serveurNormalise(" serveur.exemple:8080/get.php?x=1 "))
        assertEquals("https://serveur.exemple/", serveurNormalise("HTTPS://serveur.exemple"))
        assertEquals("http://127.0.0.1:8787/", serveurNormalise("127.0.0.1:8787"))
        assertThrows(Refus::class.java) { serveurNormalise("   ") }
        assertThrows(Refus::class.java) { serveurNormalise("http://") }
    }

    @Test
    fun nomsDesChaines() {
        assertEquals("GUADELOUPE 1ERE", nomDeChaine("FR-CAR| GUADELOUPE 1ERE"))
        assertEquals("TF1", nomDeChaine("FR|  TF1 "))
        assertEquals("CANAL+ 4K", nomDeChaine("4K| CANAL+   4K"))
        assertEquals("ARTE", nomDeChaine("ARTE"))
    }

    @Test
    fun bouquetsFrancaisEnTete() {
        val noms = francaisDabord(listOf("UK| SPORTS", "FR| CINEMA", "AFRICA", "FR-CAR| CARAIBES", "FRANCE 4K").map { Categorie(it, it) }).map { it.nom }
        assertEquals(listOf("FR| CINEMA", "FR-CAR| CARAIBES", "FRANCE 4K", "UK| SPORTS", "AFRICA"), noms)
    }

    @Test
    fun compteAccepteOuRefuse() {
        val accepte = Xtream(acces) { """{"user_info":{"auth":1,"status":"Active","exp_date":"1798761600","max_connections":"1"}}""" }.compte()
        assertEquals("1", accepte.connexions)
        assertTrue(accepte.expiration.matches(Regex("\\d{2}/\\d{2}/\\d{4}")))
        assertThrows(Refus::class.java) { Xtream(acces) { """{"user_info":{"auth":0}}""" }.compte() }
        assertThrows(Refus::class.java) { Xtream(acces) { """{"user_info":{"auth":1,"status":"Expired"}}""" }.compte() }
        assertThrows(Refus::class.java) { Xtream(acces) { "<html>" }.compte() }
    }

    @Test
    fun uneErreurNeMontreJamaisLAdresse() {
        val panne = assertThrows(Indisponible::class.java) {
            Xtream(acces) { adresse -> throw java.io.IOException("échec sur $adresse") }.categoriesDirect()
        }
        assertFalse(panne.message.orEmpty().contains("moi"))
        assertFalse(panne.message.orEmpty().contains("se cret"))
    }

    @Test
    fun chainesEtAdresseDeLecture() {
        var demande = ""
        val fournisseur = Xtream(acces) { adresse ->
            demande = adresse
            """[{"name":"FR| TF1","stream_id":101,"stream_icon":"http://logos/tf1.png","epg_channel_id":"TF1.fr"},
                {"name":"FR| SANS LOGO","stream_id":"102","stream_icon":"","epg_channel_id":null},
                {"name":"cassée"}]"""
        }
        val chaines = fournisseur.chaines("20")
        assertTrue(demande.contains("action=get_live_streams") && demande.contains("category_id=20") && demande.contains("password=se+cret"))
        assertEquals(listOf("TF1", "SANS LOGO"), chaines.map { it.nom })
        assertEquals("", chaines[1].logo)
        assertEquals("", chaines[1].guide)
        assertEquals("http://serveur.exemple:8080/live/moi/se%20cret/101.ts", fournisseur.urlDirect("101"))
        assertThrows(Indisponible::class.java) { Xtream(acces) { """{"user_info":{"auth":0}}""" }.chaines("20") }
    }
}
