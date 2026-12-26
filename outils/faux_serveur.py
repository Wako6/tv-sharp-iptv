#!/usr/bin/env python3
"""Faux fournisseur Xtream pour essayer l'application sans toucher au vrai compte.

    python3 outils/faux_serveur.py            # écoute sur le port 8787
    adb reverse tcp:8787 tcp:8787             # la télé le voit alors en http://127.0.0.1:8787

Compte accepté : utilisateur « essai », mot de passe « essai ». Tout autre couple est refusé.
Les chaînes lisent toutes outils/medias/essai.ts (mire de 60 secondes, fabriquée par ffmpeg).
Variables : PANNE=1 fait répondre le serveur par une erreur 500 ; MUET=1 rend les flux introuvables.
"""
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
        sys.stderr.write("%s %s %s\n" % (time.strftime("%H:%M:%S"), chemin.path.rsplit("/", 1)[-1] if "/live/" in chemin.path else chemin.path, action))

    def rendre(self, code, corps, genre="application/json"):
        self.send_response(code)
        self.send_header("Content-Type", genre)
        self.send_header("Content-Length", str(len(corps)))
        self.end_headers()
        self.wfile.write(corps)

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
            return self.rendre(200, b"[]")
        if chemin.path.startswith("/logo/"):
            n = int(chemin.path.rsplit("/", 1)[-1].split(".")[0] or 0)
            return self.rendre(200, image(60 + n * 37 % 180, 60 + n * 59 % 180, 60 + n * 83 % 180), "image/png")
        if chemin.path.startswith("/live/essai/essai/") and chemin.path.endswith(".ts") and not os.environ.get("MUET"):
            with open(FLUX, "rb") as f:
                return self.rendre(200, f.read(), "video/mp2t")
        return self.rendre(404, b"introuvable", "text/plain")


if __name__ == "__main__":
    if not os.path.exists(FLUX):
        sys.exit("Il manque %s : voir le README, « Essayer sans le vrai compte »." % FLUX)
    print("Faux fournisseur sur le port %d (compte essai / essai)" % PORT)
    ThreadingHTTPServer(("127.0.0.1", PORT), Faux).serve_forever()
