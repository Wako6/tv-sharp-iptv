package fr.wako6.matv

import fr.wako6.matv.donnees.Acces
import fr.wako6.matv.donnees.Categorie
import fr.wako6.matv.donnees.Genre
import fr.wako6.matv.donnees.Indisponible
import fr.wako6.matv.donnees.Refus
import fr.wako6.matv.donnees.Xtream
import fr.wako6.matv.donnees.francaisDabord
import fr.wako6.matv.donnees.dureeLisible
import fr.wako6.matv.donnees.horloge
import fr.wako6.matv.donnees.nettoyerCategorie
import fr.wako6.matv.donnees.nettoyerTitre
import fr.wako6.matv.donnees.nomDeChaine
import fr.wako6.matv.donnees.reprise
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

    @Test
    fun nomsDesCategories() {
        assertEquals("Films 4K", nettoyerCategorie("[FR] FILMS  4K"))
        assertEquals("Récemment ajoutés", nettoyerCategorie("[FR] RÉCEMMENT AJOUTÉS"))
        assertEquals("Films récemment ajoutés", nettoyerCategorie("[FR] FILMS RECEMMENT AJOUTES"))
        assertEquals("Séries récemment ajoutées", nettoyerCategorie("[FR] SERIES RECEMMENT AJOUTEES"))
        assertEquals("Séries Netflix", nettoyerCategorie("[FR] SERIES NETFLIX"))
        assertEquals("Films HBO", nettoyerCategorie("[FR] FILMS HBO"))
        assertEquals("Comédie", nettoyerCategorie("[FR] COMEDIE"))
        assertEquals("Action VOSTFR", nettoyerCategorie("[FR] ACTION VOSTFR"))
    }

    @Test
    fun titresNettoyes() {
        assertEquals("L'Odyssée [VOSTFR]" to 2026, nettoyerTitre("FR| L'Odyssée - 2026 [VOSTFR]"))
        assertEquals("Le Film" to 2019, nettoyerTitre("FR| Le Film (2019) [MULTI-SUB]"))
        assertEquals("1917" to 0, nettoyerTitre("1917"))
        assertEquals("Sans année" to 0, nettoyerTitre("FR-CA| Sans année"))
    }

    @Test
    fun categoriesFrancaisesSeulement() {
        val reponse = """[{"category_id":"1","category_name":"[EN] MOVIES"},{"category_id":2,"category_name":"[FR] ACTION"},
            {"category_id":"3","category_name":"[fr] comedie"},{"category_name":"sans numéro"}]"""
        assertEquals(listOf(Categorie("2", "Action"), Categorie("3", "Comédie")), Xtream(acces) { reponse }.categories(Genre.FILMS))
        val sansMarque = """[{"category_id":"1","category_name":"MOVIES"},{"category_id":"2","category_name":"KIDS"}]"""
        assertEquals(2, Xtream(acces) { sansMarque }.categories(Genre.SERIES).size)
    }

    @Test
    fun filmsTriesEtSansDoublons() {
        val reponse = """[
            {"stream_id":1,"name":"FR| Ancien - 2001","stream_icon":"http://a/1.jpg","rating":"7.4","added":"100","container_extension":"mkv"},
            {"stream_id":2,"name":"FR| Récent (2024) [VOSTFR]","stream_icon":null,"rating":"abc","added":"300"},
            {"stream_id":3,"name":"FR| Récent (2024)","stream_icon":"","rating":12,"added":"200"},
            {"name":"sans identifiant"}]"""
        val films = Xtream(acces) { reponse }.films("5")
        assertEquals(listOf("3", "1"), films.map { it.id })                 // la variante sans étiquette l'emporte
        assertEquals(listOf("Récent", "Ancien"), films.map { it.titre })
        assertEquals(10.0, films[0].note, 0.0)
        assertEquals("mp4", films[0].extension)
        assertEquals("mkv", films[1].extension)
        assertEquals("", films[0].affiche)
    }

    @Test
    fun ficheDUnFilm() {
        val fiche = Xtream(acces) {
            """{"info":{"plot":"Un résumé.","duration_secs":6720,"genre":"Action, Drame","releasedate":"2024-03-01",
               "backdrop_path":["http://a/fond.jpg"],"director":"Une Réalisatrice","cast":"A, B"},"movie_data":{"stream_id":1}}"""
        }.ficheFilm("1")!!
        assertEquals(6720, fiche.duree)
        assertEquals(2024, fiche.annee)
        assertEquals("http://a/fond.jpg", fiche.fond)
        assertEquals(null, Xtream(acces) { """{"info":[]}""" }.ficheFilm("1"))
    }

    @Test
    fun episodesParSaison() {
        val enObjet = """{"episodes":{"2":[{"id":"21","episode_num":1,"title":"Série - S02E01","season":2,"info":{"duration_secs":"2400"}}],
            "1":[{"id":"12","episode_num":"2","title":"Le retour","container_extension":"mkv","info":{"plot":"Suite.","movie_image":"http://a/e.jpg"}},
                 {"id":"11","episode_num":1,"title":"Le début","info":[]}]}}"""
        val saisons = Xtream(acces) { enObjet }.episodes("9")
        assertEquals(listOf(1, 2), saisons.keys.toList())
        assertEquals(listOf("11", "12"), saisons.getValue(1).map { it.id })
        assertEquals("", saisons.getValue(2)[0].titre)
        assertEquals(2400, saisons.getValue(2)[0].duree)
        assertEquals("mkv", saisons.getValue(1)[1].extension)
        val enListe = """{"episodes":[[{"id":"1","episode_num":1,"title":"A"}],[{"id":"2","episode_num":1,"title":"B"}]]}"""
        assertEquals(listOf(1, 2), Xtream(acces) { enListe }.episodes("9").keys.toList())
        assertEquals("http://serveur.exemple:8080/series/moi/se%20cret/12.mkv", Xtream(acces) { "" }.urlEpisode("12", "mkv"))
        assertEquals("http://serveur.exemple:8080/movie/moi/se%20cret/3.mp4", Xtream(acces) { "" }.urlFilm("3", "mp4"))
    }

    @Test
    fun repriseEtDurees() {
        assertEquals(0, reprise(30_000, 6_000_000))            // moins d'une minute : on recommence
        assertEquals(600_000, reprise(600_000, 6_000_000))
        assertEquals(0, reprise(5_900_000, 6_000_000))          // le générique : rien à reprendre
        assertEquals(0, reprise(600_000, 0))
        assertEquals("1 h 52", dureeLisible(6720))
        assertEquals("5 min", dureeLisible(300))
        assertEquals("", dureeLisible(0))
        assertEquals("12:34", horloge(754_000))
        assertEquals("1:02:03", horloge(3_723_000))
    }
}
