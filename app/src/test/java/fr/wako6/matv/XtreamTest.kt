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
import fr.wako6.matv.donnees.titreEpisode
import fr.wako6.matv.donnees.sansDoublons
import fr.wako6.matv.donnees.nomDeBouquet
import fr.wako6.matv.donnees.etiquettesDe
import fr.wako6.matv.donnees.estIntertitre
import fr.wako6.matv.donnees.Titre
import fr.wako6.matv.donnees.identifiantYoutube
import fr.wako6.matv.donnees.initiales
import fr.wako6.matv.donnees.nomDePiste
import fr.wako6.matv.donnees.nomsDe
import fr.wako6.matv.donnees.rangAProposer
import fr.wako6.matv.donnees.reprise
import fr.wako6.matv.donnees.termine
import fr.wako6.matv.donnees.serveurNormalise
import fr.wako6.matv.donnees.CatalogueGarde
import fr.wako6.matv.donnees.Chaine
import fr.wako6.matv.donnees.Garde
import fr.wako6.matv.donnees.Profil
import fr.wako6.matv.donnees.Source
import fr.wako6.matv.donnees.fichierDeCatalogue
import fr.wako6.matv.donnees.fichierDeMemoire
import fr.wako6.matv.donnees.fichierDeReglages
import fr.wako6.matv.donnees.initiale
import fr.wako6.matv.donnees.nomParDefaut
import fr.wako6.matv.donnees.prochainNumero
import fr.wako6.matv.donnees.profilsDepuis
import fr.wako6.matv.donnees.profilsEnTexte
import fr.wako6.matv.donnees.sourcesDepuis
import fr.wako6.matv.donnees.sourcesEnTexte
import fr.wako6.matv.donnees.sourcesInitiales
import fr.wako6.matv.donnees.LangueAudio
import fr.wako6.matv.donnees.Ouverture
import fr.wako6.matv.donnees.SousTitres
import fr.wako6.matv.donnees.choixDepuis
import fr.wako6.matv.donnees.cataloguePerime
import fr.wako6.matv.donnees.ecrireCatalogue
import fr.wako6.matv.donnees.empreinteDe
import fr.wako6.matv.donnees.lireCatalogue
import fr.wako6.matv.donnees.chercher
import fr.wako6.matv.donnees.cleDeRecherche
import fr.wako6.matv.donnees.listeBasculee
import fr.wako6.matv.donnees.listeDepuis
import fr.wako6.matv.donnees.listeEnTexte
import fr.wako6.matv.donnees.objetsDe
import fr.wako6.matv.donnees.Programme
import fr.wako6.matv.donnees.avancementDe
import fr.wako6.matv.donnees.enCours
import fr.wako6.matv.donnees.ensuite
import fr.wako6.matv.donnees.guidePerime
import fr.wako6.matv.donnees.heureDe
import fr.wako6.matv.donnees.programmesDepuis
import fr.wako6.matv.donnees.texteDuGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        val noms = francaisDabord(
            listOf("UK| SPORTS", "FR| CINEMA", "AFRICA", "FR-CAR| CARAIBES", "EU | FRANCE SPORTS", "FRANCE 4K").map { Categorie(it, it) },
        ).map { it.nom }
        assertEquals(listOf("FR| CINEMA", "FR-CAR| CARAIBES", "EU | FRANCE SPORTS", "FRANCE 4K", "UK| SPORTS", "AFRICA"), noms)
    }

    @Test
    fun nomsDesBouquets() {
        assertEquals("Générale", nomDeBouquet("EU | FRANCE GENERALE"))
        assertEquals("Divertissement", nomDeBouquet("EU |  FRANCE DIVERTISSEMENT"))
        assertEquals("DOM TOM", nomDeBouquet("EU | FRANCE DOM TOM"))
        assertEquals("Cinéma", nomDeBouquet("FR| CINEMA"))
        assertEquals("Caraïbes", nomDeBouquet("FR-CAR| CARAIBES"))
        assertEquals("4K", nomDeBouquet("FRANCE 4K"))
        assertEquals("France", nomDeBouquet("EU | FRANCE"))
        assertEquals("AR · Rotana", nomDeBouquet("AR | ROTANA"))
        assertEquals("VIP · Ramadan 2026", nomDeBouquet("VIP | RAMADAN 2026"))
        assertEquals("UK · Coupe du Monde TV", nomDeBouquet("UK| COUPE DU MONDE TV"))
        assertEquals("Africa", nomDeBouquet("AFRICA"))
        assertEquals("DAZN S1 Sports", nomDeBouquet("FR | DAZN S1 SPORTS"))
        assertEquals("Sans nom", nomDeBouquet("  "))
    }

    @Test
    fun bouquetsDuFournisseur() {
        val reponse = """[{"category_id":"1","category_name":"AR | ROTANA"},{"category_id":"2","category_name":"EU | FRANCE GENERALE"},
            {"category_id":"3","category_name":"FR| CINEMA"},{"category_name":"sans numéro"}]"""
        assertEquals(
            listOf(Categorie("2", "Générale"), Categorie("3", "Cinéma"), Categorie("1", "AR · Rotana")),
            Xtream(acces) { reponse }.categoriesDirect(),
        )
    }

    @Test
    fun intertitresEcartes() {
        assertTrue(estIntertitre("✦●✦| GENERAL FHD |✦●✦"))
        assertTrue(estIntertitre("✦●✦ |ISLAM| ISLAMIC ✦●✦"))
        assertTrue(estIntertitre("##### SPORT #####"))
        assertTrue(estIntertitre("-----"))
        assertFalse(estIntertitre("TF1 FHD"))
        assertFalse(estIntertitre("FR| CANAL+"))
        assertFalse(estIntertitre("[FR] TF1 [HD]"))
        assertFalse(estIntertitre("C8 (+1)"))
        val reponse = """[{"name":"✦●✦| GENERAL FHD |✦●✦","stream_id":1},{"name":"TF1 FHD","stream_id":2}]"""
        assertEquals(listOf("TF1 FHD"), Xtream(acces) { reponse }.chaines("20").map { it.nom })
    }

    @Test
    fun titresDesEpisodes() {
        assertEquals("The Boy Who Lived", titreEpisode("FR| Harry Potter - S01E01 - The Boy Who Lived"))
        assertEquals("", titreEpisode("Série - S02E01"))
        assertEquals("", titreEpisode("s1 e2"))
        assertEquals("Pilote", titreEpisode("S01E01: Pilote [VOSTFR]"))
        assertEquals("Le retour", titreEpisode("Le retour"))
        assertEquals("Le retour", titreEpisode("FR| Le retour"))
    }

    @Test
    fun doublonsMalgreLaPonctuation() {
        fun titre(id: String, nom: String, annee: Int = 2025) = Titre(id = id, titre = nom, annee = annee, affiche = "", note = 0.0, ajout = 0, extension = "mp4")
        val gardes = sansDoublons(
            listOf(
                titre("1", "Dexter : Résurrection"), titre("2", "Dexter: Resurrection"), titre("3", "Dexter"),
                titre("4", "Dexter", 2006), titre("5", "مسلسل"), titre("6", "فيلم"),
            ),
        )
        assertEquals(listOf("1", "3", "4", "5", "6"), gardes.map { it.id })
        // la version sous-titrée s'efface devant la version française du même titre
        val versions = sansDoublons(listOf(titre("1", nettoyerTitre("Dexter : Résurrection (VOSTFR)").first), titre("2", "Dexter: Resurrection")))
        assertEquals(listOf("2"), versions.map { it.id })
        assertEquals("VOSTFR · 4K", etiquettesDe("Le Petit [VOSTFR] [4K]"))
        assertEquals("", etiquettesDe("Le Petit"))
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
        assertEquals("Dexter : Résurrection [VOSTFR]" to 0, nettoyerTitre("Dexter : Résurrection (VOSTFR)"))
        assertEquals("Le Film [VOSTFR]" to 2024, nettoyerTitre("FR| Le Film (2024) (vostfr)"))
        assertEquals("Le Film (version longue)" to 0, nettoyerTitre("Le Film (version longue)"))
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

    @Test
    fun categorieDesNouveautes() {
        val liste = listOf(Categorie("1", "Action"), Categorie("2", "Films Récemment Ajoutés"), Categorie("3", "Drame"))
        assertEquals("2", fr.wako6.matv.donnees.categorieDesNouveautes(liste)?.id)
        // à défaut, la première du fournisseur
        assertEquals("1", fr.wako6.matv.donnees.categorieDesNouveautes(listOf(Categorie("1", "Action"), Categorie("3", "Drame")))?.id)
        assertEquals(null, fr.wako6.matv.donnees.categorieDesNouveautes(emptyList()))
    }

    private fun aVoir(cle: String, serie: String? = null) =
        fr.wako6.matv.donnees.AVoir(cle, "Titre $cle", "", if (serie == null) "movie" else "series", cle.substringAfter(":"), "mkv", serie, "http://image/$cle.jpg")

    @Test
    fun journalDesReprises() {
        val entree = { cle: String, serie: String? -> fr.wako6.matv.donnees.Reprise(aVoir(cle, serie), 120_000, 3_000_000) }
        var journal = listOf(entree("film:1", null), entree("episode:10", "7"), entree("film:2", null))

        // un titre repris remonte en tête, sans doublon
        journal = fr.wako6.matv.donnees.journalAvec(journal, entree("film:2", null))
        assertEquals(listOf("film:2", "film:1", "episode:10"), journal.map { it.element.cle })

        // une série n'y figure qu'une fois : l'épisode suivant remplace le précédent
        journal = fr.wako6.matv.donnees.journalAvec(journal, entree("episode:11", "7"))
        assertEquals(listOf("episode:11", "film:2", "film:1"), journal.map { it.element.cle })

        // un titre terminé en sort
        assertEquals(listOf("episode:11", "film:1"), fr.wako6.matv.donnees.journalSans(journal, aVoir("film:2")).map { it.element.cle })

        // le journal ne grossit pas sans fin
        var long = emptyList<fr.wako6.matv.donnees.Reprise>()
        for (n in 1..30) long = fr.wako6.matv.donnees.journalAvec(long, entree("film:$n", null))
        assertEquals(fr.wako6.matv.donnees.TAILLE_JOURNAL, long.size)
        assertEquals("film:30", long.first().element.cle)
    }

    @Test
    fun journalEcritPuisRelu() {
        val journal = listOf(
            fr.wako6.matv.donnees.Reprise(aVoir("film:1"), 120_000, 3_000_000),
            fr.wako6.matv.donnees.Reprise(aVoir("episode:10", "7").copy(titre = "L'été « chaud »", sousTitre = "Saison 1  ·  Épisode 2"), 5, 9),
        )
        assertEquals(journal, fr.wako6.matv.donnees.journalDepuis(fr.wako6.matv.donnees.journalEnTexte(journal)))
        // un journal abîmé vaut un journal vide
        assertEquals(emptyList<fr.wako6.matv.donnees.Reprise>(), fr.wako6.matv.donnees.journalDepuis("{pas du json"))
        assertEquals(emptyList<fr.wako6.matv.donnees.Reprise>(), fr.wako6.matv.donnees.journalDepuis(""))
    }

    @Test
    fun bandeAnnonce() {
        assertEquals("dQw4w9WgXcQ", identifiantYoutube("dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", identifiantYoutube("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=3"))
        assertEquals("dQw4w9WgXcQ", identifiantYoutube(" https://youtu.be/dQw4w9WgXcQ "))
        assertEquals("", identifiantYoutube(""))
        assertEquals("", identifiantYoutube("pas une vidéo"))
        val fiche = Xtream(acces) { """{"info":{"plot":"x","youtube_trailer":"dQw4w9WgXcQ"}}""" }.ficheFilm("1")!!
        assertEquals("dQw4w9WgXcQ", fiche.bandeAnnonce)
    }

    @Test
    fun distribution() {
        assertEquals(listOf("Jean Dujardin", "Bérénice Bejo"), nomsDe("Jean Dujardin, Bérénice Bejo, , Jean Dujardin,"))
        assertEquals(2, nomsDe("A B, C D, E F", 2).size)
        assertEquals(emptyList<String>(), nomsDe(""))
        assertEquals("JD", initiales("Jean Dujardin"))
        assertEquals("JT", initiales("Jean-Louis Trintignant"))
        assertEquals("Z", initiales("Zendaya"))
        assertEquals("", initiales(" "))
    }

    @Test
    fun nomsDesPistes() {
        assertEquals("Français  ·  5.1", nomDePiste("fr", null, 6, 1))
        assertEquals("Anglais  ·  stéréo", nomDePiste("eng", "English", 2, 2))
        assertEquals("Français  ·  VFQ  ·  stéréo", nomDePiste("fr-CA", "VFQ", 2, 1))
        assertEquals("Piste 3", nomDePiste(null, "", 0, 3))
        assertEquals("Piste 2  ·  Forced", nomDePiste("und", "Forced", 0, 2))
        assertEquals("Français", nomDePiste("fra", "français", 0, 1))
    }

    @Test
    fun episodeAProposer() {
        val episodes = listOf("a", "b", "c")
        assertEquals(0, rangAProposer(episodes, null, false))
        assertEquals(0, rangAProposer(episodes, "disparu", true))
        assertEquals(1, rangAProposer(episodes, "b", false))
        assertEquals(2, rangAProposer(episodes, "b", true))
        assertEquals(2, rangAProposer(episodes, "c", true))
        assertEquals(0, rangAProposer(emptyList(), "a", true))
    }

    @Test
    fun titreTermine() {
        assertEquals(false, termine(0, 0))
        assertEquals(false, termine(30_000, 31_000))          // trop court pour compter
        assertEquals(false, termine(3_000_000, 6_000_000))
        assertEquals(true, termine(5_800_000, 6_000_000))
        assertEquals(0L, reprise(5_800_000, 6_000_000))        // et plus rien à reprendre
    }

    @Test
    fun texteDuGuide() {
        assertEquals("Journal de 20 heures", texteDuGuide("Sm91cm5hbCBkZSAyMCBoZXVyZXM="))
        assertEquals("Météo à la carte", texteDuGuide("TcOpdMOpbyDDoCBsYSBjYXJ0ZQ=="))
        // un fournisseur qui envoie le texte en clair
        assertEquals("Journal", texteDuGuide("Journal"))
        assertEquals("Le 20 heures", texteDuGuide("  Le 20   heures "))
        assertEquals("", texteDuGuide(""))
    }

    @Test
    fun programmesDuGuide() {
        val reponse = """{"epg_listings":[
            {"title":"TGUgZmlsbQ==","description":"VW4gcsOpc3Vtw6ku","start_timestamp":"2000","stop_timestamp":"3000"},
            {"title":"TGUgam91cm5hbA==","description":"","start_timestamp":"1000","stop_timestamp":"2000"},
            {"title":"","start_timestamp":"3000","stop_timestamp":"4000"},
            {"title":"TGUgam91cm5hbA==","start_timestamp":"5000","stop_timestamp":"5000"}]}"""
        val programmes = programmesDepuis(reponse)
        assertEquals(listOf("Le journal", "Le film"), programmes.map { it.titre })
        assertEquals("Un résumé.", programmes[1].resume)
        assertEquals("Le journal", enCours(programmes, 1500)?.titre)
        assertEquals("Le film", ensuite(programmes, 1500)?.titre)
        assertEquals("Le film", enCours(programmes, 2000)?.titre)
        assertEquals(null, enCours(programmes, 3000))
        assertEquals(null, ensuite(programmes, 2500))
        assertEquals(0.25f, avancementDe(programmes[0], 1250), 0.001f)
        // une chaîne sans programme : liste vide, tableau vide, réponse illisible
        assertTrue(programmesDepuis("""{"epg_listings":[]}""").isEmpty())
        assertTrue(programmesDepuis("[]").isEmpty())
        assertTrue(programmesDepuis("<html>").isEmpty())
    }

    @Test
    fun heureEtFraicheurDuGuide() {
        assertEquals("22:55", heureDe(1_798_322_100, java.util.TimeZone.getTimeZone("Europe/Paris")))
        val programmes = listOf(Programme("Le film", "", 2000, 3000))
        assertFalse(guidePerime(programmes, 100, 2500))        // une émission est en cours
        assertTrue(guidePerime(programmes, 100, 3500))         // plus rien : à redemander
        assertFalse(guidePerime(emptyList(), 3000, 3500))      // pas de programme, demandé il y a peu
        assertTrue(guidePerime(emptyList(), 3000, 3600))
    }

    @Test
    fun guideDemandeAuFournisseur() {
        var demande = ""
        val fournisseur = Xtream(Acces("http://exemple.test/", "moi", "secret")) { adresse ->
            demande = adresse
            """{"epg_listings":[{"title":"TGUgZmlsbQ==","start_timestamp":"2000","stop_timestamp":"3000"}]}"""
        }
        assertEquals("Le film", fournisseur.programmes("42").single().titre)
        assertTrue(demande.contains("action=get_short_epg") && demande.contains("stream_id=42"))
    }

    @Test
    fun objetsLusAuFilDeLEau() {
        val recus = mutableListOf<String>()
        // des accolades et des guillemets dans les textes, un objet dans un objet, un texte hors objet
        val liste = """ [ {"a":"1}","b":{"c":"\\\"{"}}, "perdu", {"d":[{"e":2}]} ,
            {"f":"é"} ] """
        objetsDe(java.io.StringReader(liste)) { recus += it }
        assertEquals(listOf("""{"a":"1}","b":{"c":"\\\"{"}}""", """{"d":[{"e":2}]}""", """{"f":"é"}"""), recus)
        // un lecteur qui ne rend qu'un caractère à la fois donne le même résultat
        val unParUn = mutableListOf<String>()
        val lent = object : java.io.Reader() {
            var rang = 0
            override fun read(tampon: CharArray, debut: Int, longueur: Int): Int {
                if (rang >= liste.length) return -1
                tampon[debut] = liste[rang++]
                return 1
            }
            override fun close() {}
        }
        objetsDe(lent) { unParUn += it }
        assertEquals(recus, unParUn)
        val vide = mutableListOf<String>()
        objetsDe(java.io.StringReader("[]")) { vide += it }
        assertTrue(vide.isEmpty())
        // un compte refusé rend un objet, pas une liste
        assertThrows(IllegalArgumentException::class.java) { objetsDe(java.io.StringReader("""{"user_info":{"auth":0}}""")) {} }
        assertThrows(IllegalArgumentException::class.java) { objetsDe(java.io.StringReader("")) {} }
    }

    @Test
    fun recherche() {
        assertEquals("les miserables 2012", cleDeRecherche("Les Misérables (2012)"))
        assertEquals("canal sport 360", cleDeRecherche("CANAL+ SPORT 360"))
        val noms = listOf("Le Monde de Dune", "Dune", "Dune : deuxième partie", "Les Dunes de sable", "Lune de miel", "Du neuf")
        val index = noms.map { cleDeRecherche(it) to it }
        // d'abord ce qui commence par la demande, puis un mot qui commence par elle, puis le reste
        assertEquals(listOf("Dune", "Dune : deuxième partie", "Le Monde de Dune", "Les Dunes de sable"), chercher(index, "dune", 10))
        assertEquals(listOf("Dune", "Dune : deuxième partie"), chercher(index, "dune", 2))
        assertEquals(listOf("Lune de miel"), chercher(index, cleDeRecherche("MIEL"), 10))
        // plusieurs mots : tous doivent y être, dans n'importe quel ordre
        assertEquals(listOf("Dune : deuxième partie"), chercher(index, cleDeRecherche("partie dune"), 10))
        assertEquals(listOf("Les Dunes de sable"), chercher(index, "un sa", 10))
        assertTrue(chercher(index, "zzz", 10).isEmpty())
        assertTrue(chercher(index, "", 10).isEmpty())
    }

    @Test
    fun catalogueEntierPourLaRecherche() {
        val demandes = mutableListOf<String>()
        val reponses = mapOf(
            "get_vod_streams" to """[{"stream_id":1,"name":"FR| Dune - 2021","category_id":"10","added":"5","container_extension":"mkv"},
                {"stream_id":2,"name":"EN| Dune - 2021","category_id":"99","added":"9"},
                {"stream_id":3,"name":"FR| Dune - 2021 [4K]","category_id":"11","added":"8"},
                {"stream_id":4,"name":"FR| Alien","category_id":"11","added":"7"}, {"name":"sans identifiant","category_id":"10"}]""",
            "get_series" to """[{"series_id":7,"name":"FR| Lupin (2021)","category_id":"20","plot":"Un long résumé","last_modified":"3"}]""",
            "get_live_streams" to """[{"stream_id":30,"name":"FR| TF1","category_id":"5","stream_icon":""},
                {"stream_id":31,"name":"##### SPORT #####","category_id":"5"}, {"stream_id":32,"name":"FR| ARTE","category_id":""}]""",
        )
        val fournisseur = Xtream(Acces("http://exemple.test/", "moi", "secret"), parcourir = { adresse, bloc ->
            demandes += adresse
            bloc(java.io.StringReader(reponses.getValue(Regex("action=([a-z_]+)").find(adresse)!!.groupValues[1])))
        })
        val films = fournisseur.tousLesFilms(setOf("10", "11"))
        // hors catégories voulues : écarté ; deux versions du même film : une seule, celle sans mention,
        // à la place de la plus récente des deux
        assertEquals(listOf("1" to "10", "4" to "11"), films.map { it.id to it.categorie })
        assertEquals("mkv", films[0].extension)
        val series = fournisseur.toutesLesSeries(setOf("20"))
        assertEquals("Lupin", series.single().titre)
        assertEquals("", series.single().resume)          // la recherche n'a pas besoin du résumé
        assertEquals(listOf("TF1" to "5"), fournisseur.toutesLesChaines().map { it.nom to it.categorie })
        assertTrue(demandes.none { "category_id" in it })
        // une réponse qui n'est pas une liste : une erreur sans adresse dedans
        val refus = Xtream(Acces("http://exemple.test/", "moi", "secret"), parcourir = { _, bloc -> bloc(java.io.StringReader("""{"user_info":{"auth":0}}""")) })
        val erreur = assertThrows(Indisponible::class.java) { refus.tousLesFilms(setOf("10")) }
        assertFalse(erreur.message.orEmpty().contains("secret"))
    }

    @Test
    fun maListe() {
        fun titre(id: String) = Titre(id = id, titre = "Titre $id [4K]", annee = 2020, affiche = "http://exemple.test/$id.png", note = 7.5, ajout = 0, categorie = "12")
        val film = Garde(Genre.FILMS, "12", titre("1"))
        val serie = Garde(Genre.SERIES, "12", titre("1"))      // même identifiant, autre genre : un autre titre
        var liste = listeBasculee(emptyList(), film)
        liste = listeBasculee(liste, serie)
        assertEquals(listOf(Genre.SERIES, Genre.FILMS), liste.map { it.genre })
        val relue = listeDepuis(listeEnTexte(liste))
        assertEquals(liste, relue)
        assertEquals(listOf(Genre.SERIES), listeBasculee(relue, film).map { it.genre })
        assertTrue(listeDepuis("pas du json").isEmpty())
        assertTrue(listeDepuis("""[{"genre":"AUTRE","id":"1","categorie":"2"},{"genre":"FILMS","id":"","categorie":"2"}]""").isEmpty())
    }

    @Test
    fun catalogueGardeSurLeDisque() {
        val compte = empreinteDe(Acces("http://exemple.test/", "moi", "secret"))
        // l'empreinte ne dépend pas du mot de passe, ne contient rien du compte, et change avec lui
        assertEquals(compte, empreinteDe(Acces("http://exemple.test/", "moi", "autre")))
        assertFalse(compte.contains("moi") || compte.contains("exemple"))
        assertFalse(compte == empreinteDe(Acces("http://exemple.test/", "toi", "secret")))

        val catalogue = CatalogueGarde(
            date = 1_800_000_000_000,
            chaines = listOf("tf1" to Chaine("30", "TF1", "http://exemple.test/tf1.png", "tf1.fr", categorie = "5")),
            films = listOf(
                "dune" to Titre(id = "1", titre = "Dune [4K]", annee = 2021, affiche = "http://exemple.test/1.jpg", note = 7.9, ajout = 55, extension = "mkv", categorie = "10"),
                "l ete" to Titre(id = "2", titre = "L'Été " + "x".repeat(70_000), annee = 0, affiche = "", note = 0.0, ajout = 0, categorie = "11"),
            ),
            series = listOf("lupin" to Titre(id = "7", titre = "Lupin", annee = 2021, affiche = "", note = 7.5, ajout = 3, categorie = "20")),
        )
        val octets = java.io.ByteArrayOutputStream().also { ecrireCatalogue(it, compte, catalogue) }.toByteArray()
        val relu = lireCatalogue(octets.inputStream(), compte)!!
        assertEquals(catalogue.date, relu.date)
        assertEquals(catalogue.chaines, relu.chaines)
        assertEquals(catalogue.films[0], relu.films[0])
        assertEquals(catalogue.series, relu.series)
        // un titre démesuré est raccourci plutôt que de faire échouer l'écriture
        assertEquals("2", relu.films[1].second.id)
        assertTrue(relu.films[1].second.titre.startsWith("L'Été xxx"))

        // d'un autre compte, tronqué, ou tout autre chose : on fait sans
        assertNull(lireCatalogue(octets.inputStream(), empreinteDe(Acces("http://ailleurs.test/", "moi", "secret"))))
        assertNull(lireCatalogue(octets.copyOf(octets.size - 7).inputStream(), compte))
        assertNull(lireCatalogue("pas un catalogue".toByteArray().inputStream(), compte))
        assertNull(lireCatalogue(ByteArray(0).inputStream(), compte))

        val heure = 3_600_000L
        assertFalse(cataloguePerime(date = 100 * heure, maintenant = 111 * heure, fraicheur = 12 * heure))
        assertTrue(cataloguePerime(date = 100 * heure, maintenant = 113 * heure, fraicheur = 12 * heure))
        assertTrue(cataloguePerime(date = 100 * heure, maintenant = 99 * heure, fraicheur = 12 * heure))     // l'horloge a reculé
        assertTrue(cataloguePerime(date = 0, maintenant = 100 * heure, fraicheur = 12 * heure))            // jamais lu
    }

    @Test
    fun choixDesReglages() {
        assertEquals(Ouverture.DIRECT, choixDepuis("DIRECT", Ouverture.ACCUEIL))
        // rien d'enregistré, ou un choix qui n'existe plus : le choix par défaut
        assertEquals(Ouverture.ACCUEIL, choixDepuis(null, Ouverture.ACCUEIL))
        assertEquals(SousTitres.DU_TITRE, choixDepuis("TOUJOURS", SousTitres.DU_TITRE))
        assertEquals("fr", choixDepuis(null, LangueAudio.FRANCAIS).langue)
        assertNull(choixDepuis("DU_TITRE", LangueAudio.FRANCAIS).langue)
    }

    @Test
    fun sourcesGardees() {
        val a = Source(0, "Maison", Acces("http://exemple.test:8080/", "jean", "p@ss \"é\" \\ & é"))
        val b = Source(3, "Secours", Acces("https://autre.test/", "anne", "x"))
        assertEquals(listOf(a, b), sourcesDepuis(sourcesEnTexte(listOf(a, b))))
        // illisible : aucune source, plutôt qu'un plantage
        assertEquals(emptyList<Source>(), sourcesDepuis("ceci n'est pas une liste"))
        // une entrée incomplète ou en double est sautée, un nom vide est remplacé
        val texte = """[{"id":0,"nom":"","serveur":"http://s/","utilisateur":"u","mot_de_passe":"m"},
            {"id":1,"nom":"Sans mot de passe","serveur":"http://s/","utilisateur":"u","mot_de_passe":""},
            {"id":0,"nom":"Double","serveur":"http://s/","utilisateur":"u","mot_de_passe":"m"}]"""
        assertEquals(listOf(Source(0, "Source 1", Acces("http://s/", "u", "m"))), sourcesDepuis(texte))
    }

    @Test
    fun compteDAvantLesSources() {
        val ancien = Acces("http://exemple.test:8080/", "jean", "secret")
        // l'unique compte d'avant devient la première source
        assertEquals(listOf(Source(0, "Source 1", ancien)), sourcesInitiales(null, ancien))
        // rien d'enregistré avant : aucune source
        assertEquals(emptyList<Source>(), sourcesInitiales(null, Acces("", "", "")))
        // une fois les sources écrites, l'ancien compte ne compte plus, même si la liste est vide
        assertEquals(emptyList<Source>(), sourcesInitiales("[]", ancien))
        val gardees = listOf(Source(2, "Autre", Acces("http://autre.test/", "a", "b")))
        assertEquals(gardees, sourcesInitiales(sourcesEnTexte(gardees), ancien))
    }

    @Test
    fun profilsGardes() {
        val profils = listOf(Profil(0, "Papa", 0), Profil(2, "Léa", 4))
        assertEquals(profils, profilsDepuis(profilsEnTexte(profils)))
        // rien d'enregistré, ou illisible : le profil « Principal »
        assertEquals(listOf(Profil(0, "Principal", 0)), profilsDepuis(""))
        assertEquals(listOf(Profil(0, "Principal", 0)), profilsDepuis("[{\"id\":1,\"nom\":\"  \"}]"))
        assertEquals(0, prochainNumero(emptyList()))
        assertEquals(3, prochainNumero(listOf(0, 2)))
        assertEquals("Profil 2", nomParDefaut("Profil", listOf("Profil 1", "profil 3")))
        assertEquals("Source 1", nomParDefaut("Source", listOf("Maison")))
        assertEquals("L", initiale("  léa"))
        assertEquals("?", initiale(" "))
    }

    @Test
    fun fichiersParProfilEtParSource() {
        // le premier profil sur la première source garde les fichiers d'avant
        assertEquals("memoire", fichierDeMemoire(0, 0))
        assertEquals("reglages", fichierDeReglages(0))
        assertEquals("catalogue.bin", fichierDeCatalogue(0))
        // les autres ont chacun les leurs
        assertEquals("memoire-p0-s1", fichierDeMemoire(0, 1))
        assertEquals("memoire-p2-s0", fichierDeMemoire(2, 0))
        assertEquals("reglages-p2", fichierDeReglages(2))
        assertEquals("catalogue-1.bin", fichierDeCatalogue(1))
    }
}
