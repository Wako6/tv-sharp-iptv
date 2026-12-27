#!/usr/bin/env python3
"""Faux fournisseur Xtream pour essayer l'application sans toucher au vrai compte.

    python3 outils/faux_serveur.py            # écoute sur le port 8787
    adb reverse tcp:8787 tcp:8787             # la télé le voit alors en http://127.0.0.1:8787

Compte accepté : utilisateur « essai », mot de passe « essai ». Tout autre couple est refusé.
Les chaînes lisent toutes outils/medias/essai.ts (mire de 60 secondes, fabriquée par ffmpeg) ; trois sur
quatre ont un programme, des émissions de 40 minutes calées sur l'horloge ;
les films et les épisodes lisent outils/medias/film.mp4 (mire de 3 minutes avec compteur). Un film sur
quatre est annoncé en .mkv et lit outils/medias/film2.mkv s'il existe : la même mire avec deux langues et
deux sous-titres, pour essayer les volets Audio et Sous-titres du lecteur.
Variables : PANNE=1 fait répondre le serveur par une erreur 500 ; MUET=1 rend les flux introuvables.
"""
import base64
import json
import os
import struct
import sys
import time
import zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8787
ICI = os.path.dirname(os.path.abspath(__file__))
FLUX = os.path.join(ICI, "medias", "essai.ts")
FILM = os.path.join(ICI, "medias", "film.mp4")
FILM2 = os.path.join(ICI, "medias", "film2.mkv")

# (identifiant, nom chez le fournisseur, nombre de titres)
CATEGORIES_FILMS = [("100", "[EN] MOVIES", 3), ("110", "[FR] FILMS RECEMMENT AJOUTES", 14), ("120", "[FR] ACTION", 60),
                    ("130", "[FR] COMEDIE", 7), ("140", "[FR] FILMS 4K", 0)]
CATEGORIES_SERIES = [("200", "[FR] SERIES NETFLIX", 9), ("210", "[FR] SERIES RECEMMENT AJOUTEES", 4), ("220", "[DE] SERIEN", 2)]
MOTS = ["Le Dernier", "La Grande", "Un Petit", "Les Nuits de", "Retour à", "L'Affaire", "Opération", "Au Bout du"]
NOMS = ["Voyage", "Évasion", "Pointe-à-Pitre", "Silence", "Monde", "Soleil", "Minuit", "Rivage", "Carnaval"]


def nom_de(numero):
    return "%s %s" % (MOTS[numero % len(MOTS)], NOMS[numero * 7 % len(NOMS)])


def films_de(categorie, nombre, hote):
    films = []
    for rang in range(nombre):
        numero = int(categorie) * 100 + rang
        nom = "FR| %s - %d" % (nom_de(numero), 2000 + numero % 27)
        if rang % 6 == 5:
            nom += " [VOSTFR]"
        films.append({"num": rang + 1, "name": nom, "stream_type": "movie", "stream_id": numero,
                      "stream_icon": "" if rang % 9 == 8 else "http://%s/affiche/%d.png" % (hote, numero),
                      "rating": str(round(4 + numero % 55 / 10, 1)), "added": str(1790000000 - rang * 86400),
                      "category_id": categorie, "container_extension": "mkv" if rang % 4 == 1 else "mp4"})
    return films


def series_de(categorie, nombre, hote):
    series = []
    for rang in range(nombre):
        numero = int(categorie) * 100 + rang
        series.append({"num": rang + 1, "name": "FR| %s (%d)" % (nom_de(numero + 3), 2010 + numero % 16), "series_id": numero,
                       "cover": "http://%s/affiche/%d.png" % (hote, numero), "plot": "Résumé de la série %d. " % numero * 4,
                       "cast": "Actrice Une, Acteur Deux", "genre": "Drame, Policier", "releaseDate": "%d-01-01" % (2010 + numero % 16),
                       "last_modified": str(1790000000 - rang * 86400), "rating": "7.%d" % (numero % 10),
                       "backdrop_path": ["http://%s/fond/%d.png" % (hote, numero)], "category_id": categorie})
    return series


def episodes_de(serie, hote):
    saisons = {}
    for saison in range(1, 3 + serie % 2):
        saisons[str(saison)] = [
            {"id": str(serie * 100 + saison * 20 + numero), "episode_num": numero, "season": saison,
             "title": "Série - S%02dE%02d" % (saison, numero) if numero % 3 == 0 else "Épisode intitulé %d" % numero,
             "container_extension": "mp4",
             "info": {"plot": "Ce qui arrive dans l'épisode %d de la saison %d." % (numero, saison), "duration_secs": 180,
                      "movie_image": "" if numero % 3 == 2 else "http://%s/fond/%d.png" % (hote, serie * 10 + numero)}}
            for numero in range(1, 7)]
    return saisons

EMISSIONS = ["Le journal", "Météo à la carte", "Le grand film du soir", "Questions pour un essai", "Documentaire : les fonds marins",
             "Magazine de la mi-journée avec un titre vraiment très long pour voir la coupe"]


def programme_de(chaine, nombre):
    """Des émissions de 40 minutes calées sur l'horloge ; une chaîne sur quatre n'a pas de programme."""
    if chaine % 4 == 3:
        return []
    def code(texte):
        return base64.b64encode(texte.encode()).decode()
    pas = 2400
    debut = int(time.time()) // pas * pas - (chaine % 3) * 600
    emissions = []
    for rang in range(nombre):
        a = debut + rang * pas
        titre = EMISSIONS[(chaine + a // pas) % len(EMISSIONS)]
        emissions.append({"id": str(a), "epg_id": "1", "title": code(titre), "lang": "fr",
                          "start": time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(a)),
                          "end": time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(a + pas)),
                          "description": code("" if chaine % 5 == 0 else "Ce que raconte « %s » sur la chaîne %d. " % (titre, chaine) * 3),
                          "channel_id": "c%d" % chaine, "start_timestamp": str(a), "stop_timestamp": str(a + pas)})
    return emissions


BOUQUETS = [
    ("10", "UK| SPORTS", ["SKY SPORTS MAIN EVENT", "SKY SPORTS FOOTBALL", "TNT SPORTS 1"]),
    ("20", "FR| GENERALISTES", ["TF1", "FRANCE 2", "FRANCE 3", "CANAL+", "FRANCE 5", "M6", "ARTE", "C8", "W9", "TMC",
                                 "TFX", "NRJ 12", "LCP", "FRANCE 4", "BFM TV", "CNEWS", "CSTAR", "GULLI"]),
    ("21", "FR-CAR| CARAIBES", ["GUADELOUPE 1ERE", "MARTINIQUE 1ERE", "GUYANE 1ERE", "ATV", "ZOUK TV", "ETV"]),
    ("22", "FR| CINEMA", ["CANAL+ CINEMA", "CINE+ PREMIER", "CINE+ FRISSON", "OCS MAX"]),
    ("30", "DE| VOLLPROGRAMM", ["DAS ERSTE", "ZDF"]),
    ("40", "FR| VIDE", []),
]


def image(rouge, vert, bleu, largeur=160, hauteur=100):
    """Un PNG uni, sans bibliothèque."""
    ligne = b"\x00" + bytes((rouge, vert, bleu)) * largeur
    def bloc(nom, donnees):
        return struct.pack(">I", len(donnees)) + nom + donnees + struct.pack(">I", zlib.crc32(nom + donnees) & 0xFFFFFFFF)
    return (b"\x89PNG\r\n\x1a\n" + bloc(b"IHDR", struct.pack(">IIBBBBB", largeur, hauteur, 8, 2, 0, 0, 0))
            + bloc(b"IDAT", zlib.compress(ligne * hauteur)) + bloc(b"IEND", b""))


class Faux(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, gabarit, *valeurs):
        chemin = urlsplit(self.path)
        action = parse_qs(chemin.query).get("action", [""])[0]
        sys.stderr.write("%s %s %s\n" % (time.strftime("%H:%M:%S"), chemin.path.rsplit("/", 1)[-1] if chemin.path.startswith(("/live/", "/movie/", "/series/")) else chemin.path, action))

    def rendre(self, code, corps, genre="application/json"):
        self.send_response(code)
        self.send_header("Content-Type", genre)
        self.send_header("Content-Length", str(len(corps)))
        self.end_headers()
        self.wfile.write(corps)

    def fichier(self, chemin, genre):
        """Sert un fichier en respectant l'en-tête Range : le lecteur s'en sert pour avancer et reculer."""
        taille = os.path.getsize(chemin)
        debut, fin = 0, taille - 1
        plage = self.headers.get("Range", "")
        if plage.startswith("bytes="):
            a, _, b = plage[6:].partition("-")
            debut = int(a) if a else max(0, taille - int(b or 0))
            fin = min(int(b), taille - 1) if a and b else taille - 1
        if debut > fin:
            self.send_response(416)
            self.send_header("Content-Range", "bytes */%d" % taille)
            self.send_header("Content-Length", "0")
            return self.end_headers()
        self.send_response(206 if plage else 200)
        self.send_header("Content-Type", genre)
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(fin - debut + 1))
        if plage:
            self.send_header("Content-Range", "bytes %d-%d/%d" % (debut, fin, taille))
        self.end_headers()
        with open(chemin, "rb") as f:
            f.seek(debut)
            reste = fin - debut + 1
            try:
                while reste > 0:
                    bloc = f.read(min(65536, reste))
                    if not bloc:
                        break
                    self.wfile.write(bloc)
                    reste -= len(bloc)
            except (BrokenPipeError, ConnectionResetError):
                pass                                    # le lecteur a changé de place ou s'est arrêté

    def do_GET(self):
        chemin = urlsplit(self.path)
        q = {k: v[0] for k, v in parse_qs(chemin.query).items()}
        hote = self.headers.get("Host", "127.0.0.1:%d" % PORT)
        if os.environ.get("PANNE"):
            return self.rendre(500, b"panne")
        if chemin.path == "/player_api.php":
            bon = q.get("username") == "essai" and q.get("password") == "essai"
            action = q.get("action")
            if not bon:
                return self.rendre(200, json.dumps({"user_info": {"auth": 0}}).encode())
            if action is None:
                return self.rendre(200, json.dumps({"user_info": {
                    "auth": 1, "status": "Active", "exp_date": str(int(time.time()) + 200 * 86400),
                    "max_connections": "1"}, "server_info": {}}).encode())
            if action == "get_live_categories":
                return self.rendre(200, json.dumps([{"category_id": i, "category_name": n, "parent_id": 0} for i, n, _ in BOUQUETS]).encode())
            if action == "get_live_streams":
                flux = []
                for i, nom, chaines in BOUQUETS:
                    if q.get("category_id") not in (None, i):
                        continue
                    prefixe = nom.split("|")[0] + "| "
                    for rang, chaine in enumerate(chaines):
                        numero = int(i) * 100 + rang
                        flux.append({"num": len(flux) + 1, "name": prefixe + chaine, "stream_type": "live", "stream_id": numero,
                                     "stream_icon": "" if rang % 5 == 4 else "http://%s/logo/%d.png" % (hote, numero),
                                     "epg_channel_id": None, "category_id": i})
                return self.rendre(200, json.dumps(flux).encode())
            if action == "get_short_epg":
                return self.rendre(200, json.dumps({"epg_listings": programme_de(int(q.get("stream_id") or 0), int(q.get("limit") or 4))}).encode())
            if action in ("get_vod_categories", "get_series_categories"):
                source = CATEGORIES_FILMS if action == "get_vod_categories" else CATEGORIES_SERIES
                return self.rendre(200, json.dumps([{"category_id": i, "category_name": n, "parent_id": 0} for i, n, _ in source]).encode())
            if action in ("get_vod_streams", "get_series"):
                source, fabrique = (CATEGORIES_FILMS, films_de) if action == "get_vod_streams" else (CATEGORIES_SERIES, series_de)
                titres = []
                for i, _, nombre in source:
                    if q.get("category_id") in (None, i):
                        titres += fabrique(i, nombre, hote)
                return self.rendre(200, json.dumps(titres).encode())
            if action == "get_vod_info":
                numero = int(q.get("vod_id") or 0)
                if numero % 10 == 9:                       # un film sans fiche
                    return self.rendre(200, json.dumps({"info": [], "movie_data": {"stream_id": numero}}).encode())
                return self.rendre(200, json.dumps({"info": {
                    "plot": "Résumé du film %d. Une histoire assez longue pour tenir sur plusieurs lignes à l'écran. " % numero * 3,
                    "duration_secs": 180, "genre": "Action, Aventure", "releasedate": "%d-06-15" % (2000 + numero % 27),
                    "backdrop_path": ["http://%s/fond/%d.png" % (hote, numero)], "director": "Une Réalisatrice",
                    "cast": "Actrice Une, Acteur Deux, Actrice Trois, Jean-Louis Quatrième",
                    "youtube_trailer": "aqz-KE-bpKQ" if numero % 2 == 0 else ""},
                    "movie_data": {"stream_id": numero, "container_extension": "mp4"}}).encode())
            if action == "get_series_info":
                return self.rendre(200, json.dumps({"seasons": [], "info": {}, "episodes": episodes_de(int(q.get("series_id") or 0), hote)}).encode())
            return self.rendre(200, b"[]")
        if chemin.path.startswith(("/logo/", "/affiche/", "/fond/")):
            n = int(chemin.path.rsplit("/", 1)[-1].split(".")[0] or 0)
            largeur, hauteur = {"/logo": (160, 100), "/affi": (200, 300), "/fond": (640, 360)}[chemin.path[:5]]
            return self.rendre(200, image(60 + n * 37 % 180, 60 + n * 59 % 180, 60 + n * 83 % 180, largeur, hauteur), "image/png")
        if chemin.path.startswith(("/movie/essai/essai/", "/series/essai/essai/")) and not os.environ.get("MUET"):
            if chemin.path.endswith(".mkv") and os.path.exists(FILM2):
                return self.fichier(FILM2, "video/x-matroska")
            return self.fichier(FILM, "video/mp4")
        if chemin.path.startswith("/live/essai/essai/") and chemin.path.endswith(".ts") and not os.environ.get("MUET"):
            with open(FLUX, "rb") as f:
                return self.rendre(200, f.read(), "video/mp2t")
        return self.rendre(404, b"introuvable", "text/plain")


if __name__ == "__main__":
    for media in (FLUX, FILM):
        if not os.path.exists(media):
            sys.exit("Il manque %s : voir le README, « Essayer sans le vrai compte »." % media)
    print("Faux fournisseur sur le port %d (compte essai / essai)" % PORT)
    ThreadingHTTPServer(("127.0.0.1", PORT), Faux).serve_forever()
