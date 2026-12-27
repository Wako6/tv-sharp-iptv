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
(ExoPlayer). Version 0.8.0, installée sur la télé le 27 décembre 2026.

L'habillage suit les maquettes « Orbit » : fond bleu nuit, titres blanc chaud, accent champagne,
sélection en blanc plein, menu latéral à icônes.

Ce qui existe :
- **Menu latéral** : Accueil, Recherche, Films, Séries, TV en direct, Ma liste, Réglages. Gauche, depuis le bord d'un écran,
  y mène ; Retour, depuis une partie, ramène à l'accueil. Au bas du menu, la pastille du profil qui regarde.
- **Profils** (cinq au plus) : chacun a son historique, sa liste et ses préférences de lecture. La
  pastille du menu ouvre « Qui regarde ? », qui s'affiche aussi au démarrage dès qu'il y a plusieurs
  profils. « Gérer les profils » donne accès à la fiche de chacun : nom, couleur, retrait (confirmé par
  un second appui, et jamais pour le dernier profil).
- **Accueil** : un film à la une (le plus récent qui a une grande image) avec « Regarder » et
  « Détails », la rangée « Reprendre la lecture » (films et séries commencés, avec leur avancement),
  puis les films et les séries récemment ajoutés.
- **Recherche** : un clavier à l'écran (lettres, chiffres, Espace, Effacer, Vider) à gauche, les chaînes,
  les films et les séries trouvés à droite, dès deux lettres, sans tenir compte des accents ni de la
  casse ; les noms qui commencent par la demande viennent d'abord. Un clavier branché sur la télé écrit
  directement. Le fournisseur n'a pas de recherche : au premier passage, l'application lit tout son
  catalogue (chaînes, puis films, puis séries des catégories montrées dans les catalogues), au fil de
  l'eau pour ne pas saturer la mémoire, et le garde sur le disque de la télé (stockage privé de
  l'application, effacé si le compte change). Les fois suivantes il est relu du disque en quelques
  secondes ; passé douze heures, il est redemandé au fournisseur en fond pendant que l'ancien sert. Un film ou une série ouvre sa
  fiche, une chaîne ouvre le lecteur dans son bouquet ; Retour ramène sur le résultat ouvert.
- **Ma liste** : le bouton « Ma liste » d'une fiche y ajoute le film ou la série (« Dans ma liste » l'en
  retire). L'écran montre les films puis les séries gardés, le dernier ajout d'abord ; la liste reste
  sur la télé.
- **Réglages**, en cinq parties : à gauche leurs noms, à droite la partie survolée.
  - *Général* : l'écran d'ouverture, accueil ou TV en direct (Retour ramène alors à l'accueil).
  - *Sources IPTV* : jusqu'à quatre fournisseurs (API Xtream), dont un seul sert à la fois. La liste
    ne montre que leurs noms, et pour celui qui sert la fin de l'abonnement et le nombre d'écrans
    permis ; « Utiliser » change de source, « Modifier » ouvre le formulaire (adresse, utilisateur, mot
    de passe, nom affiché, retrait). Un compte est vérifié avant d'être enregistré et reste sur la télé
    (stockage privé de l'application). Chaque source garde son catalogue, et chaque profil y a son
    historique et sa liste. Le compte unique d'avant la 0.8.0 devient « Source 1 » sans rien ressaisir.
  - *Lecture* : épisode suivant automatique ou à la main, langue audio préférée (français, anglais,
    celle du titre), sous-titres (selon le titre, français, aucun). Le choix fait pendant une lecture
    garde le dernier mot.
  - *Stockage et cache* : le catalogue de la recherche (date, poids, « Mettre à jour », « Effacer »),
    l'historique de lecture et « Ma liste ». Tout effacement se confirme par un second appui.
  - *À propos* : version, télé, Android.
- **TV en direct** : les bouquets en pastilles (les français d'abord, sous un nom lisible : « EU | FRANCE
  GENERALE » devient « Générale », « AR | ROTANA » devient « AR · Rotana »), les chaînes du bouquet en
  cartes, six par ligne, avec logo et numéro. En haut, la chaîne sous la sélection : son émission du
  moment, ses horaires, son avancement, son résumé et l'émission suivante, quand le fournisseur donne
  le programme (`get_short_epg`) ; chaque carte montre aussi le titre de l'émission en cours. Les
  intertitres que le fournisseur glisse dans ses listes sont écartés.
- **Lecteur du direct** : plein écran ; le bandeau du bas donne le numéro, le logo et le nom de la chaîne,
  l'émission du moment, puis la bande des chaînes voisines du bouquet. Haut et bas (ou P+ et P-)
  zappent ; gauche et droite parcourent la bande sans quitter la chaîne regardée (l'émission de la
  chaîne visée s'affiche), OK y va ; Retour revient aux chaînes.
- **Films et Séries** : catégories `[FR]` du fournisseur en pastilles (toutes, s'il n'en marque aucune),
  grille de six affiches par ligne dessous, du plus récent au plus ancien, sans doublon. La version ([VOSTFR],
  (VOSTFR), [4K]…) est une pastille sur l'affiche ; entre deux versions d'un même titre, la version
  française est gardée.
- **Fiche d'un film** : la grande image du film en fond (à défaut, son affiche), titre, année, durée,
  note, genres, mentions ([VOSTFR], [4K]…) et « Déjà vu » en pastilles, résumé, réalisateur ; « Regarder »,
  ou « Reprendre à … » et « Depuis le début » ; « Bande-annonce » quand le fournisseur en donne une
  (elle s'ouvre dans YouTube) ; la distribution (initiales, le fournisseur n'a pas de photos) ; puis les
  autres titres de la même catégorie.
- **Fiche d'une série** : même en-tête, avec « Regarder S1 · É1 » ou « Reprendre S2 · É4 » (le dernier
  épisode ouvert, ou le suivant s'il a été vu jusqu'au bout) ; les saisons en pastilles ; les épisodes en
  cartes, avec leur image quand il y en a une, leur avancement ou la coche « vu » ; le résumé de
  l'épisode survolé.
- **Lecteur à la demande** : OK pour la pause, gauche et droite pour reculer et avancer (plus vite si
  la touche reste enfoncée) ; Bas mène aux boutons de la barre : « Épisodes » et « Épisode suivant »
  pour une série, « Audio », « Sous-titres » ; chacun ouvre un volet à droite, que Gauche ou Retour
  referment. La position est gardée, l'épisode suivant s'enchaîne seul, la piste française est
  préférée, et le choix d'une langue ou de sous-titres vaut pour les épisodes suivants.

Ce qui n'existe pas encore, maquettes comprises : les parties des réglages sans rien derrière elles
(apparence, organisation des contenus, guide TV, contrôle parental), images des émissions (le fournisseur n'en donne pas), guide des programmes,
tri des catalogues, numérotation personnalisée des chaînes, chaînes favorites dans
« Ma liste », recherche à la voix, démarrage direct sur une chaîne, cache sur le disque des listes de
l'accueil et des catalogues (seul le catalogue de la recherche y est gardé). Des maquettes des fiches et des
lecteurs, trois choses ne viennent pas du fournisseur et manquent donc : les photos des comédiens, le
choix d'une autre version du même film, le choix de la qualité.

Vérifié avec un vrai compte le 26 décembre 2026 : listes, fiches, une chaîne (HEVC, son AAC) et un
film (H.264, son AAC), avance comprise. Pas encore vérifié : les films dont le son est en AC3 ou DTS,
et les très grosses catégories.

La version 0.4.0 (fiches et lecteurs) a été vérifiée dans l'émulateur du Mac avec le faux fournisseur :
fiches, lecture, volets Audio et Sous-titres sur un film à deux langues, volet Épisodes, épisode
suivant, coche « vu », reprise, bande de chaînes du direct. Puis sur la télé, avec le vrai compte, le
26 décembre 2026 : fiches film et série, une chaîne (image, son, bandeau, bande de chaînes parcourue
sans zapper) et le début d'un film (image, son, barre, volets). Ce film n'avait qu'une piste audio, sans
langue indiquée, et aucun sous-titre : le changement de piste sur un vrai titre reste à voir, comme le
volet Épisodes et la reprise sur la télé.

La version 0.5.0 (TV en direct) a été vérifiée dans l'émulateur avec le faux fournisseur, lecteur
compris, puis sur la télé avec le vrai compte, sans lancer de chaîne : bouquets, cartes, émission du
moment (le fournisseur la donne pour la plupart des chaînes françaises). Le bandeau du lecteur avec
l'émission n'a pas encore tourné sur la télé. Un défaut trouvé sur la télé y a été corrigé : changer
de bouquet ou de catégorie pendant un chargement faisait perdre la sélection.

La version 0.6.0 (recherche et « Ma liste ») a été vérifiée dans l'émulateur avec le faux fournisseur
le 27 décembre 2026 : frappe au clavier de l'écran et au clavier physique, résultats des trois sortes,
fiche d'un film et d'une série ouvertes depuis la recherche, chaîne lancée depuis la recherche, retour
sur le résultat ouvert, ajout et retrait de « Ma liste », fiche ouverte depuis la liste après un
redémarrage. Puis sur la télé, avec le vrai compte, sans rien lancer en lecture : le catalogue entier
(16 405 films, 6 487 séries, 27 586 chaînes) est lu en 2 min 15 environ au premier passage sur la
recherche, les chaînes étant trouvables au bout d'une minute ; mémoire de l'application au plus haut
138 Mo, 109 Mo ensuite. Recherche d'un film, fiche ouverte depuis la recherche, retour sur le résultat,
chaînes trouvées avec leur logo et leur bouquet, ajout puis retrait de « Ma liste ». Pas vérifié sur la
télé : une chaîne lancée depuis la recherche, une fiche de série ouverte depuis la recherche.

La version 0.6.1 garde ce catalogue sur le disque. Dans l'émulateur : après une relance, la recherche
ne redemande au faux fournisseur que les noms des bouquets ; l'horloge avancée de treize heures, elle
redemande tout en fond, puis plus rien à la relance suivante. Sur la télé, avec le vrai compte : premier
passage en 2 min 26, puis, application relancée, catalogue prêt entre 1 et 4 secondes après l'ouverture
de la recherche (mémoire : 78 Mo). La mise à jour en fond d'un catalogue de plus de douze heures n'a pas
été vue sur la télé. Même version : l'accueil ne reprend plus la sélection à qui est déjà parti dans
le menu pendant son chargement (un OK donné à ce moment-là lançait le film à la une).

La version 0.7.0 refait les réglages. Dans l'émulateur, avec le faux fournisseur : saisie du compte
depuis l'écran de bienvenue, état de l'abonnement, choix gardés après relance, ouverture sur la TV en
direct, langue audio « Anglais » retrouvée cochée dans le lecteur sur le film à deux langues, catalogue
mis à jour puis effacé après confirmation. Non essayés : « À la main » en fin d'épisode, « Aucun »
sous-titre, l'effacement de l'historique et celui de « Ma liste ». Sur la télé, l'écran des réglages
n'a pas été ouvert (il montre le vrai compte) : seuls le démarrage, l'accueil et le catalogue des films
y ont été revus.

La version 0.8.0 ajoute les profils et les sources multiples. Dans l'émulateur, avec le faux
fournisseur : mise à jour depuis la 0.7.0 (compte et « Ma liste » conservés, le compte devenu
« Source 1 »), ajout d'une seconde source, passage de l'une à l'autre (chacune retrouve sa liste),
retrait d'une source, création d'un profil, « Qui regarde ? » au démarrage, liste propre à chaque
profil, retrait d'un profil. Non essayés : la modification d'une source existante, les préférences de
lecture propres à un profil, le catalogue de la recherche d'une seconde source. Sur la télé, avec le
vrai compte et sans lecture : l'accueil se charge après la mise à jour et la liste des sources montre
« Source 1 » ; le formulaire, qui affiche le compte, n'y a pas été ouvert. Même version : dans le
formulaire d'une source, OK sur un champ autre que le premier lui donne bien la sélection (la 0.7.0
la renvoyait au premier champ).

Plan du code, dans `app/src/main/java/fr/wako6/matv/` :
- `donnees/Xtream.kt` : client du fournisseur, sans dépendance à Android (testé sur le Mac) ;
- `donnees/Session.kt` : compte enregistré, listes déjà lues, et catalogue entier lu pour la recherche ;
- `donnees/Disque.kt` : écriture et relecture du catalogue de la recherche gardé sur le disque ;
- `donnees/Preferences.kt` : les choix des réglages (ouverture pour la télé ; enchaînement, langue,
  sous-titres pour chaque profil) ;
- `donnees/Foyer.kt` : sources et profils, leur écriture, et le nom des fichiers de chacun ;
- `donnees/Memoire.kt` : positions de reprise, dernier épisode ouvert de chaque série, journal des
  titres commencés (la rangée « Reprendre la lecture ») et « Ma liste » ;
- `ecrans/` : `Rail` (menu latéral et cadre des écrans), `Accueil`, `Recherche`, `Reglages`, `Sources` (liste et
  formulaire des sources), `Profils`, `Champ` (saisie à la télécommande), `Direct`,
  `Lecteur`, `Catalogue`, `Fiche`, `MaListe`, `LecteurVod`, et `Volets` (prise de la sélection, heure courante) ;
- `ui/Composants.kt` : couleurs, texte, bouton, pastille, carte à image ; `ui/Page.kt` : page plus haute
  que l'écran et ses rangées (accueil, fiches) ; `ui/Icones.kt` : pictogrammes (tracés du jeu Feather,
  licence MIT) et emblème.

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
pas le Mac directement : on fait passer le port par adb. Trois de ses chaînes sur quatre ont un
programme, des émissions de 40 minutes calées sur l'horloge.

```sh
ffmpeg -f lavfi -i "testsrc2=size=1280x720:rate=25" -f lavfi -i "sine=frequency=440:sample_rate=48000" \
  -t 60 -c:v libx264 -preset veryfast -b:v 1500k -pix_fmt yuv420p -g 50 -c:a aac -b:a 96k \
  -f mpegts outils/medias/essai.ts                      # une fois : la mire des chaînes
ffmpeg -f lavfi -i "testsrc2=size=1280x720:rate=25" -f lavfi -i "sine=frequency=330:sample_rate=48000" \
  -t 180 -c:v libx264 -preset veryfast -b:v 500k -pix_fmt yuv420p -g 50 -c:a aac -b:a 64k \
  -movflags +faststart outils/medias/film.mp4           # une fois : le film de test
printf '1\n00:00:01,000 --> 00:02:59,000\nSous-titre français\n' > /tmp/fr.srt
printf '1\n00:00:01,000 --> 00:02:59,000\nEnglish subtitle\n' > /tmp/en.srt
ffmpeg -i outils/medias/film.mp4 -f lavfi -i "sine=frequency=880:duration=180" -i /tmp/fr.srt -i /tmp/en.srt \
  -map 0:v -map 0:a -map 1:a -map 2 -map 3 -c:v copy -c:a aac -c:s srt \
  -metadata:s:a:0 language=fra -metadata:s:a:1 language=eng \
  -metadata:s:s:0 language=fra -metadata:s:s:1 language=eng \
  outils/medias/film2.mkv                               # facultatif : deux langues, deux sous-titres
python3 outils/faux_serveur.py                          # sur le Mac
adb -s 192.168.1.9:PORT reverse tcp:8787 tcp:8787       # la télé le voit en 127.0.0.1:8787
TELE=192.168.1.9:PORT outils/capture.sh accueil         # capture dans captures/accueil.png
```

Dans les réglages de l'application : serveur `127.0.0.1:8787`, utilisateur `essai`, mot de passe `essai`.

Sans la télé, l'émulateur du Mac fait l'affaire, réglé à sa taille ; `-read-only` n'y laisse aucune trace :

```sh
~/Library/Android/sdk/emulator/emulator -avd Medium_Phone_API_36.0 -read-only -no-window -no-audio
adb -s emulator-5554 shell wm size 1920x1080 && adb -s emulator-5554 shell wm density 320
adb -s emulator-5554 reverse tcp:8787 tcp:8787
```

## Règles

- Le lien du fournisseur et ses identifiants ne doivent jamais entrer dans ce dépôt (voir `.gitignore`),
  ni dans un journal, ni dans un message d'erreur : les adresses de lecture les contiennent.
- Le vrai compte se saisit sur la télé, dans Réglages. On ne le lit pas depuis le Mac : sur la télé,
  la liste des sources peut s'ouvrir (elle ne montre que des noms), jamais « Modifier ».
- Le fournisseur n'accepte qu'une connexion à la fois : un seul lecteur, arrêté avant chaque
  changement de chaîne et quand l'application passe en arrière-plan.
