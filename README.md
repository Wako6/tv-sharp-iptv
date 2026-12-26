# Application IPTV pour la télé Sharp

Même service que la box des parents (TV en direct, films, séries, même abonnement IPTV),
mais installé directement sur une télé Sharp, sans Raspberry Pi.

État au 25 décembre 2026 : démarrage du projet.

- Télé : « Sharp Google TV » (fabricant annoncé : MTC), en Wi-Fi sur le modem Canalbox,
  adresse `192.168.1.9` (attribuée par le modem, elle peut changer).
- Le Mac est derrière un routeur TP-Link (`192.168.0.x`) : il atteint la télé par son adresse,
  mais pas par la découverte automatique (mDNS, SSDP).
- Ports ouverts relevés : 6465 à 6467 (télécommande Android TV), 8008, 8009, 8443 (Google Cast).
- Système : Android 14 (Google TV), puce MediaTek MT9612, **32 bits seulement** (`armeabi-v7a`),
  1,8 Go de mémoire, 4 Go de stockage dont environ 750 Mo libres. Interface en 1920x1080.
- `adb` du Mac : `~/Library/Android/sdk/platform-tools/adb` (hors du PATH). Android Studio est
  installé (SDK 36, build-tools 36.0.0).

## Piloter la télé depuis le Mac

La télé n'ouvre pas le port 5555 : elle utilise le « Débogage sans fil » d'Android. Le Mac a été
associé le 25 décembre 2026 (code affiché par la télé, menu Options pour les développeurs →
Débogage sans fil → Associer l'appareil). Le port de connexion est tiré au hasard par la télé
et change quand le débogage sans fil est relancé : il est affiché sur ce même écran.

```sh
adb connect 192.168.1.9:PORT
adb -s 192.168.1.9:PORT shell input keyevent KEYCODE_HOME      # une touche de télécommande
adb -s 192.168.1.9:PORT exec-out screencap -p > brut.png        # une capture d'écran
```

La capture commence par une ligne de texte parasite (« Init wrapper sys mutex… ») : il faut
couper tout ce qui précède l'en-tête PNG avant de l'ouvrir.

## L'application « Ma TV »

Application Android TV native (`fr.wako6.matv`), en Kotlin et Jetpack Compose, lecture par Media3
(ExoPlayer). Version 0.1.0, installée sur la télé le 25 décembre 2026.

Ce qui existe :
- **Accueil** : TV en direct, Films, Séries, Réglages.
- **Réglages** : adresse du serveur, utilisateur, mot de passe du fournisseur (API Xtream).
  Le compte est vérifié avant d'être enregistré, et reste sur la télé (stockage privé de l'application).
- **TV en direct** : bouquets à gauche (les français d'abord), chaînes à droite avec logo.
- **Lecteur** : plein écran, bandeau avec numéro, logo et nom ; haut et bas (ou P+ et P-) pour zapper,
  OK pour revoir le bandeau, Retour pour revenir à la liste, sur la chaîne que l'on regardait.

Ce qui n'existe pas encore : films, séries, guide des programmes, recherche, reprise, Ma liste,
numérotation personnalisée des chaînes, démarrage direct sur une chaîne.

Plan du code, dans `app/src/main/java/fr/wako6/matv/` :
- `donnees/Xtream.kt` : client du fournisseur, sans dépendance à Android (testé sur le Mac) ;
- `donnees/Session.kt` : compte enregistré et listes déjà lues ;
- `ecrans/` : `Accueil`, `Compte`, `Direct`, `Lecteur` ;
- `ui/Composants.kt` : couleurs, texte, tuile sélectionnable à la télécommande.

### Construire et installer

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:testDebugUnitTest :app:assembleRelease
adb -s 192.168.1.9:PORT install -r app/build/outputs/apk/release/app-release.apk
adb -s 192.168.1.9:PORT shell am start -n fr.wako6.matv/.MainActivity
```

La variante `release` est signée avec la clé de débogage du Mac : c'est elle qu'on installe, elle est
bien plus fluide que `debug` sur cette télé.

### Essayer sans le vrai compte

`outils/faux_serveur.py` imite un fournisseur Xtream (compte `essai` / `essai`). La télé ne voit
pas le Mac directement : on fait passer le port par adb.

```sh
ffmpeg -f lavfi -i "testsrc2=size=1280x720:rate=25" -f lavfi -i "sine=frequency=440:sample_rate=48000" \
  -t 60 -c:v libx264 -preset veryfast -b:v 1500k -pix_fmt yuv420p -g 50 -c:a aac -b:a 96k \
  -f mpegts outils/medias/essai.ts                      # une fois : la mire de test
python3 outils/faux_serveur.py                          # sur le Mac
adb -s 192.168.1.9:PORT reverse tcp:8787 tcp:8787       # la télé le voit en 127.0.0.1:8787
TELE=192.168.1.9:PORT outils/capture.sh accueil         # capture dans captures/accueil.png
```

Dans les réglages de l'application : serveur `127.0.0.1:8787`, utilisateur `essai`, mot de passe `essai`.

## Règles

- Le lien du fournisseur et ses identifiants ne doivent jamais entrer dans ce dépôt (voir `.gitignore`),
  ni dans un journal, ni dans un message d'erreur : les adresses de lecture les contiennent.
- Le vrai compte se saisit sur la télé, dans Réglages. On ne le lit pas depuis le Mac.
- Le fournisseur n'accepte qu'une connexion à la fois : un seul lecteur, arrêté avant chaque
  changement de chaîne et quand l'application passe en arrière-plan.
