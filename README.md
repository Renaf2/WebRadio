# WebRadio

Application de webradio pour Android (Kotlin, Jetpack Compose, Media3/ExoPlayer).

- Aucune publicité
- Aucun traceur, aucune analytique, aucun compte
- Aucun envoi de données : l'app ne contacte que les serveurs des flux audio que vous choisissez
- Permissions : Internet, service de lecture en arrière-plan, maintien en éveil pendant l'écoute (WAKE_LOCK), notification de lecture, réveil (alarme exacte, et RECEIVE_BOOT_COMPLETED pour le reprogrammer après un redémarrage)
- Sauvegarde cloud Android désactivée (`allowBackup=false`) ; le service de lecture n'est pas exporté : aucune autre application ne peut lui envoyer d'ordre

## Ouvrir et lancer

1. Android Studio (Ladybug 2024.2 ou plus récent) > **File > Open** > dossier `WebRadio`
2. Laisser la synchronisation Gradle se terminer (connexion Internet nécessaire la première fois)
3. Brancher un téléphone (débogage USB) ou lancer un émulateur, puis **Run**

Si Android Studio propose de mettre à jour le plugin Android Gradle ou Gradle, vous pouvez accepter.

## Dépannage : « The daemon has terminated unexpectedly »

Erreur du compilateur Kotlin (souvent un manque de mémoire), pas une erreur de code. Le fichier
`gradle.properties` du projet contient déjà le correctif (`kotlin.compiler.execution.strategy=in-process`
et plus de mémoire). Si elle persiste :

1. Fermez Android Studio, puis dans le Gestionnaire des tâches (Windows) terminez les processus
   « OpenJDK Platform binary » / « java » restants (anciens daemons Gradle et Kotlin), et rouvrez le projet.
2. **File > Invalidate Caches > Invalidate and Restart**.
3. **Settings > Build, Execution, Deployment > Build Tools > Gradle > Gradle JDK** : choisissez le JDK
   fourni avec Android Studio (jbr-17 ou jbr-21).
4. Fermez les applications lourdes (navigateur, jeux) pendant la compilation, et vérifiez que votre
   antivirus n'isole pas le dossier du projet ni `C:\Users\<vous>\.gradle`.
5. Puis **Build > Clean Project** et **Build > Rebuild Project**.

## Icône de l'application

Radio-cassette rétro (violet, rose, turquoise, orange, jaune) aux formes arrondies et aux contours épais,
dessinée en vecteurs : `res/drawable/ic_launcher_background.xml` et `ic_launcher_foreground.xml`,
assemblées en icône adaptative dans `res/mipmap-anydpi-v26/ic_launcher.xml` (Android 8+).
`icone_radio_512.png`, à la racine du projet, est la même icône en 512 x 512 pour une éventuelle publication.

## Fonctions

- Favoris : touchez le cœur d'une station (ou celui du lecteur en bas) pour la retrouver dans l'onglet
  « ⭐ Favoris », quel que soit son pays, y compris celles de l'onglet Monde. Les favoris restent
  uniquement sur l'appareil. L'app s'ouvre sur Favoris s'il y en a, sinon sur France.
- Interface : thème clair lumineux par défaut (fond blanc bleuté, accent indigo) ; l'interrupteur « Thème sombre » des Paramètres bascule vers un thème sombre « nuit violette » (choix mémorisé). Pastilles de pays,
  cartes de stations, lecteur flottant en bas avec gros bouton lecture/pause et barres animées pendant l'écoute.

- Onglets des pays : si l'annuaire est activé (onglet Monde), les radios de l'annuaire pour ce pays (jusqu'à 100, sans doublon) s'affichent à la suite de la liste intégrée. Sans l'annuaire, seule la liste intégrée apparaît (aucune requête).
- Plus de 70 stations publiques classées par pays dans des onglets (drapeau + nom) : France, Royaume-Uni, États-Unis, Allemagne, Suisse, Belgique, Pays-Bas, Italie, Autriche, Suède, Australie, Japon, et un onglet « Mes stations »
- Radios publiques ou indépendantes dont le flux est offert à l'écoute gratuite par leur diffuseur (BBC, Radio France, SRG SSR, RTBF, NPO, RAI, ORF, Sveriges Radio, ABC, Deutschlandfunk, SomaFM, Radio Paradise, KEXP...). « Libre de droits » ne s'applique pas à leur musique : l'app ne fait que lire les flux officiels, sans les copier ni les enregistrer
- Certaines chaînes sont limitées à leur pays (ex. plusieurs chaînes BBC nationales)
- Onglet « 🌍 Monde » (désactivé par défaut) : radios de presque tous les pays via l'annuaire ouvert
  radio-browser.info, avec recherche de pays. Une fois activé, l'app interroge ce service (il voit votre
  adresse IP et le pays consulté, rien d'autre). Les flux `https` sont affichés par défaut ; un interrupteur
  permet d'inclure les flux `http` non chiffrés (plus de stations, moins sécurisé). L'app l'autorise donc
  techniquement (`usesCleartextTraffic="true"`) ; remettez-le à `false` si vous n'utilisez jamais cette option.
  Les stations de l'annuaire sont communautaires : certaines peuvent être hors service.
- Réparer le lien : si un flux ne marche plus (« Flux indisponible »), touchez « Réparer » dans le lecteur. Même sans activer l'annuaire, le bouton est une action volontaire : l'app demande à radio-browser.info les adresses à jour d'UNE station (nom et pays envoyés, rien d'autre), essaie la plus populaire et, si elle joue, la garde sur l'appareil (touchez encore « Réparer » pour tester la suivante).  Rien n'est envoyé tant que vous ne touchez pas « Réparer ». Les flux http ne sont proposés que si l'option http est activée dans les Paramètres.
- Paramètres (icône ⚙️ en haut à droite) : un seul écran, organisé en sections : Apparence (thème clair/sombre), Sources et confidentialité (annuaire mondial, flux http), Logos des stations (afficher, récupérer, vider le cache) et À propos (image, version, lien https://github.com/Renaf2/WebRadio, ouvert dans le navigateur uniquement si vous le touchez). Les options réseau sont désactivées par défaut et chacune explique ce qui est envoyé, et à qui.
- Titre en cours : quand la radio envoie « Artiste - Titre » dans son flux (métadonnées ICY), il s'affiche sous le nom de la station dans le lecteur et dans la notification. Rien n'est cherché sur Internet ; sans métadonnées, l'app affiche « En lecture ».
- Minuteur de sommeil : bouton ⏱ dans le lecteur du bas (15, 30, 45, 60 ou 90 minutes) ; il affiche le temps restant et la radio se met en pause toute seule, même écran éteint. Un autre appui permet de l'annuler.
- Recherche : champ « Rechercher une radio » en haut des listes ; il cherche par nom (sans tenir compte des accents) dans les favoris, les onglets et les pays de l'annuaire déjà chargés.
- Tri des favoris : flèches ▲ ▼ sur chaque favori pour le déplacer, et bouton « Trier de A à Z ».
- Réveil radio (Paramètres > Réveil radio) : heure, jours de répétition (aucun = une seule fois) et radio au choix (favoris en tête). Programmé auprès d'Android (AlarmManager.setAlarmClock ; permissions USE_EXACT_ALARM / SCHEDULE_EXACT_ALARM pour sonner à l'heure exacte), il se relance au redémarrage du téléphone. Si le flux ne répond pas, la sonnerie d'alarme du téléphone prend le relais. Lien « Écouter la radio choisie maintenant » pour vérifier la radio. Sur Xiaomi, Huawei, Samsung… autorisez le démarrage automatique et retirez l'app de l'économie de batterie.
- Logo (ou pastille d'initiales) devant chaque nom
- Lecture en arrière-plan, écran éteint, avec notification et commandes (écran de verrouillage, casque Bluetooth)
- Ajout / suppression de vos propres stations (URL en `https://`), stockées uniquement sur l'appareil

## Lecteur de musique (bouton « Musique » à côté du titre)

Touchez « Musique » près du titre (ou glissez le titre) pour passer en mode musique ; « WebRadio » ramène aux radios.

Lit la musique de votre téléphone : MP3, AAC / M4A, FLAC, OGG, Opus, WAV, AMR, MKA, WebM audio (WMA et AIFF ne sont pas lus par Android).

- « Ajouter un dossier » (sous-dossiers inclus) ou « Ajouter des fichiers » via le sélecteur de fichiers d'Android : aucune permission de stockage, l'app ne voit que ce que vous lui donnez.
- Titres, artistes, albums et durées sont lus dans les étiquettes des fichiers ; la liste est gardée dans un fichier privé de l'app.
- Lecteur : progression, précédent / suivant, aléatoire, répétition (tout / un morceau), recherche, lecture en arrière-plan avec notification.
- « Vider » oublie la liste et rend les accès ; vos fichiers ne sont jamais modifiés. Rien n'est envoyé.

## Fiabilité, réveil, reprise et sauvegarde

- **Reconnexion automatique** : si le réseau coupe (Wi-Fi → 4G, tunnel…), la radio réessaie seule pendant environ 2 minutes (délais croissants), écran éteint compris.
- **Réveil en douceur** (réglable) : le volume monte en 30 s, et le volume « médias » est relevé à 40 % minimum s'il est plus bas. Une notification propose « Répéter 10 min » et « Arrêter ».
- **Reprise** : à la réouverture, la dernière radio est prête dans le lecteur (un appui sur lecture la lance) ; en mode Musique, « Reprendre » relance le dernier morceau là où il s'était arrêté. Ces informations restent sur l'appareil.
- **Sauvegarde** (Paramètres) : favoris, stations ajoutées, réglages et réveil vers un fichier .json de votre choix, et restauration depuis ce fichier. Rien n'est envoyé nulle part.

## Logos des stations

Les logos sont gérés 100 % en local (aucune requête réseau, rien n'est téléchargé) :

- **Logos fournis par les stations (option, désactivée par défaut)** : dans les Paramètres (⚙️), l'interrupteur
  « Logos des stations » affiche pour chaque radio l'icône que son propre site publie
  (indiquée par l'annuaire). Chaque logo est téléchargé une seule fois depuis le site de la radio
  (même destinataire que le flux audio, jamais un service tiers, jamais Google), puis gardé dans le
  cache de l'app ; le bouton « Vider le cache des logos » l'efface. Sans cette option, aucun logo
  n'est téléchargé. Les logos restent la propriété de leurs radios : usage personnel conseillé ; en cas de
  publication de l'app, demandez l'accord des diffuseurs.
- Logos dans les onglets des pays et les favoris : quand l'option est active, l'app retient sur l'appareil les logos
  vus dans l'onglet Monde (par nom de station) et les réutilise partout. Le bouton « Récupérer les logos de mes onglets »
  (Paramètres) charge en une fois les listes des pays de vos onglets. Le bouton « Vider le cache des logos » efface tout.
- Par défaut (ou si aucun logo n'est disponible), chaque station affiche une tuile « app » moderne dessinée en code (`Cartoon.kt`) :
  carré arrondi à la couleur de la station (léger dégradé, ombre douce) et pictogramme plat net avec une touche d'accent, choisi selon le genre (saxophone pour le jazz, guitare pour le rock, violon pour le classique, platine DJ pour l'électro, cassette pour le rétro, radio-cassette pour le hip-hop, journal pour l'info, micro, globe, soleil, lune, piano, vinyle, casque, étoile...). Les règles de choix sont dans `GLYPH_RULES` de `Cartoon.kt`,
  dans la couleur principale de la station. Les couleurs sont approximatives : modifiez-les dans
  la fonction `brandColor` de `Cartoon.kt`.
- Pour afficher le vrai logo d'une station, créez le dossier `app/src/main/res/drawable-nodpi/` et
  déposez-y une image PNG carrée (256x256 conseillé) nommée `logo_<id>.png`, où `<id>` est
  l'identifiant de la station dans `Station.kt` (3e paramètre). Exemples : `logo_france_inter.png`,
  `logo_fip.png`, `logo_nrj.png`, `logo_skyrock.png`.
- Les noms de fichiers doivent être en minuscules, avec chiffres et underscores uniquement.
- Les logos de radios sont des marques déposées : réservez-les à un usage personnel.

## Modifier les stations

Les stations par défaut sont dans `app/src/main/java/fr/webradio/app/Station.kt` (liste `DEFAULT_STATIONS`).
Les onglets sont définis par la liste `TABS` du même fichier : pour ajouter un pays, ajoutez une ligne
dans `TABS` (code ISO + nom) puis ses stations avec le même code (`s("ES", "Nom", "https://...", "id")`).
Les URL de flux peuvent changer : si une station ne fonctionne plus, remplacez son URL.

## Flux en http (non chiffré)

Les stations ajoutées à la main doivent être en `https`. Pour accepter aussi le `http` à cet endroit,
retirez la vérification `https://` dans `AddStationDialog` (`MainActivity.kt`).

## Idées d'évolution

Recherche de stations dans tout l'annuaire, pochettes d'album et navigation par artiste / album dans le lecteur de musique, égaliseur, raccourcis des favoris sur l'icône.

## Licence

MIT, voir le fichier LICENSE. Les logos et noms des radios appartiennent à leurs propriétaires respectifs.
