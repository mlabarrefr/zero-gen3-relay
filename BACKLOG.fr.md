# Zero Gen3 Relay – Backlog

Ce qui reste à faire, au 30/12/2026, version 0.12.5. Ce qui est déjà livré est dans [DETAILS.fr.md](DETAILS.fr.md). Ordre validé le 11/12/2026, revu le 28/12/2026. **[English version](BACKLOG.md)**

## 1. À vérifier en réel

- Copie externe (0.12.2) : envoi vers Google Drive essayé avec succès le 28/12. Reste à voir : la mise à jour automatique le lendemain et après un redémarrage du XCover 5.
- Vitesse GPS sur le tableau de bord : toujours « GPS - » le 28/12 au soir (0.12.4), aucune position de la puce GPS reçue. Localisation autorisée « lorsque l'appli est utilisée » : à revoir au prochain trajet avec « Toujours autoriser », et « Mesurer les envois » pour la précision dans le coffre réservoir.
- Localisation (0.12.5) : étape verte avec « Toujours autoriser » sur le XCover 5, orange avec l'autre choix ; ligne « Localisation : toujours autorisée » au journal à la mise du contact.
- Cartes des trajets loin du relais (0.12.5) : tracés visibles sur l'iPhone, fond de carte avec internet.
- Langue et distance (0.12.4) : page passée en anglais ou en miles, le tableau de bord doit suivre au guidage suivant.
- Appli du relais (0.12.4) : nouveaux Réglages en rubriques, jamais vus sur un vrai téléphone.
- Codes défaut : la moto répond à la trame 12 (« aucun code », 28/12). Reste à voir une réponse avec un vrai code, à comparer avec le menu Données → Erreurs de la moto.
- Partage de connexion de l'iPhone : 2 ou 3 sorties avec le contact d'abord, puis le partage. Activé depuis le centre de contrôle, il ne serait visible que peu de temps.
- Fin de charge (règle de la 0.11.10) : la charge du 21/12 rejouée se clôt à 17:53:01, environ 106 min au lieu de 150. Cas non capturé : la moto aurait repris brièvement avant de couper le lien.
- Écran vide et destinations perdues après une sortie de la démo, relais hors de portée (20/12) : non reproduit. Captures Accueil et GPS à faire si cela revient.
- Client Android : installation et page jamais essayées sur un vrai téléphone.

## 2. Petites évolutions (accord avant de coder)

- Tracé plus précis pendant un guidage (28/12) : aujourd'hui un point par minute, soit environ 900 m entre deux points. Noter la position du GPS du relais toutes les 10 s, sans rien demander de plus à la moto. À faire une fois ce GPS confirmé sur la moto.
- Assistant iPhone, adresse au choix (28/12) : présenter les valeurs (IP, passerelle, préfixe, DNS) comme des exemples, et passer au vert avec n'importe quelle adresse fixe, pas seulement `172.20.10.14`. À vérifier avant : Android permet-il à l'appli de savoir si l'adresse est fixe.
- Assistant iPhone, adresse fixe nécessaire (28/12) : ne plus écrire « recommandé » ni « étape facultative » ; garder la possibilité de passer si la connexion échoue.
- Carte SIM dans le relais (28/12) : ignorer l'adresse du réseau mobile. Aujourd'hui, elle peut être affichée à la place de celle du partage, et empêcher l'arrêt automatique du guidage.
- Copie externe : phrase d'aide sous « Choisir un fichier… » rappelant que Google Drive doit être installé, activé et connecté à un compte sur le relais.
- Recherche du Wi-Fi forcée au branchement USB, seulement si les essais du partage de l'iPhone échouent encore : recherche et reconnexion immédiates ; rien après 20 s, Wi-Fi coupé puis rallumé une seule fois ; ensuite une recherche toutes les 30 s pendant 2 min. Rien si le Wi-Fi est connecté ou coupé par l'utilisateur. Étapes au journal, sans nom de réseau. À vérifier avant : limites de recherche d'Android 14 en arrière-plan, coupure du Wi-Fi acceptée sur le XCover 5.
- Google Maps en anglais (essai du 26/12 sur des textes écrits à la main, format réel à confirmer) : « 300 yd » lu 300 m, « 1,000 ft » lu 0 m, « 1,250 km » lu 1,25 km. Correction dans `MapsDecoder.java`, fichier figé : accord à demander.
- Radars, Espagne en plus de la France : données officielles de la DGT ; choix des pays à cocher, mise à jour par pays. Aujourd'hui, un fichier importé remplace les radars français : il devra s'y ajouter. À vérifier avant : format, licence et adresse de téléchargement.
- Zones de danger coupées automatiquement en Suisse et en Allemagne : pays d'après la position GPS, sans noter la position au journal. À vérifier avant : textes de loi à jour, détection du pays hors ligne, message affiché.
- Consommation des trajets guidés : pendant un guidage, un seul relevé par minute, donc jamais « mesurée ». Relever plus souvent chargerait la liaison Bluetooth : à décider.
- Tailles, arrondis et marges de la page : en réduire le nombre, écran par écran. Cela se verra : à décider.
- Mode « Sur ce téléphone » (30/12) : mode de test uniquement. Dans l'assistant : « Relais pour un autre téléphone » en premier ; « Sur ce téléphone » en second, marqué « Mode de test », avec une confirmation ; rappel que le relais est un téléphone dédié (compte Google séparé, pas de carte SIM, pas de verrouillage d'écran) ; « Comment veux-tu » remplacé par « Comment voulez-vous ». Jamais testé, la mise en veille du téléphone peut poser problème.
- Modes de conduite hors ligne (29/12) : quand la page passe « Hors ligne », les boutons pour voir les infos des autres modes sont grisés. À laisser utilisables, les données sont déjà sur le téléphone.
- Départ décalé (29/12) : écrire « sans circulation » à côté de « Arrivée vers » ; la durée est la même à toute heure.

## 3. Prochaines versions (dans l'ordre)

### 1. Performance : autres mesures

Départ arrêté livré en 0.11.0 (fonctionnement dans DETAILS). Restent les mesures ci-dessous, avec leur propre réarmement :

| Mesure | km/h | mph | Réarmement |
|---|---|---|---|
| Reprise ville | 50-90 km/h | 30-50 mph | Vitesse stable sous le seuil 2 s |
| Reprise route | 80-120 km/h | 50-75 mph | Vitesse stable sous le seuil 2 s |
| Distance courte | 0-200 m | 1/8 mile (201 m) | 0 km/h |
| Distance | 0-400 m | 1/4 mile (402 m) | 0 km/h |
| Kilomètre départ arrêté | 0-1000 m | 0-1 mile (1 609 m) | 0 km/h |
| Freinage | 100-0 et 50-0 km/h | 60-0 et 30-0 mph | Au-delà de 100 ou 50 km/h |
| Libre | pendant le relevé | pendant le relevé | — |

- Distances : temps et vitesse au passage de la ligne. Freinage maximal en G enregistré avec l'essai.
- Conditions à ajouter à chaque essai : vent (Open-Meteo) de face ou de dos selon le cap, pente d'après l'altitude GPS, peu précise. Essai marqué « non comparable » au-delà d'un seuil à fixer.
- Précision visée : de l'ordre de ±0,1 s, à vérifier sur un vrai essai (GPS 0,9 Hz, accéléromètre 199 Hz sur le XCover 5).

### 2. Batterie : capacité retenue pour les calculs

- Quand la capacité d'après le compteur de la moto passe sous ±5 %, décider laquelle utiliser pour la portée et les Wh/km. Aujourd'hui : capacité mesurée sur les charges, sinon nominale 14,4 kWh.
- Limites : compteur côté batterie ou côté moteur inconnu ; % de batterie estimé par la moto.

### 3. Trajets : analyse par type et température

- Regroupement selon la vitesse moyenne, tranches à fixer (ex. ville < 35 km/h, mixte 35-60, route 60-90, voie rapide > 90).
- Regroupement par tranche de température, à fixer (ex. de 5 en 5 °C).
- Tableau croisé : nombre de trajets, Wh/km moyen, autonomie estimée ; trajets sans température écartés.

### 4. Prévisions à l'arrivée : batterie et heure

Déjà livré : batterie estimée avant l'envoi d'après l'itinéraire OpenStreetMap (0.11.11) ; durées prévue et réelle notées au journal (0.11.7). Reste :

- Batterie à l'arrivée d'après le trajet de Google Maps, dans le suivi d'envoi et sur l'écran GPS ; « Arr. 32 % » 20 à 30 s au départ sur le tableau de bord.
- Correction des prévisions suivantes par l'écart constaté ; s'appuie sur l'analyse de la version 3. Batterie lue au pourcent près : fiable seulement sur plusieurs pourcents.
- Heure d'arrivée corrigée pour la moto : « Arrivée 17:32 · moto 17:26 environ ». Médiane du rapport durée réelle ÷ durée Maps, par tranche (heures de pointe ou creuses, courte ou longue distance), à partir de 5 trajets par tranche ; trajets écartés si arrivée non détectée ou durée anormale.

### 5. Option API Google

- Clé API Google facultative : tracé fidèle (Routes API) et jusqu'à 3 « passer par ». Masque le choix du fond de carte quand elle est active.

### 6. Changer de mode de conduite depuis la page

- Passer d'un mode à un autre ; les valeurs des modes restent réglées dans l'appli Zero. Condition : vérifier que la moto accepte l'écriture (trames 16, 18 et 21 interdites aujourd'hui).

### 7. Refonte de la page, puis réduction des alertes qualité

- Page découpée par rôle (proposée, reportée) ; retrait des doublons entre « dernier état connu » et mode hors ligne.
- Ensuite baisse des alertes du contrôle qualité (référence 1 580).

### 8. Pression des pneus

- Capteurs Bluetooth sur valve, écoute sans connexion. Choisir un modèle au format connu, version avec appli et sans écran : ZEEPIN TP630, BR, DJTPMS, ou une famille décodée par ZeroLogs (TPMSII, SYTPMS, WODHMIEY / iTPMS, FOBO, HRTPMS, TC.TPMS).
- Sinon rétro-ingénierie : appli du fabricant sur l'Android, relevé des annonces brutes avec nRF Connect, une valeur changée à la fois (pression, température).
- À vérifier : écoute des capteurs sans perturber la liaison moto.

## 4. Idées sans décision

| Idée | Condition |
|---|---|
| Autonomie calculée par la moto (trame 23 : ville, route, ville et route, voie rapide, ville et voie rapide) | Lecture à essayer |
| Zones de danger : infos de Waze (l'existant suffit sinon) | À tester (faisabilité) |
| Bornes de recharge sur le trajet (Open Charge Map) | Internet |
| Bouton « Rentrer », pictogramme sur l'écran GPS | — |
| Import d'itinéraire GPX avec points de passage | — |
| Télémétrie pour la vidéo : CSV ou GPX par trajet (vitesse, % de batterie, puissance, régénération), pour Telemetry Overlay ou équivalent | Positions enregistrées : même réserve que pour les mesures de performance (infraction, RGPD) ; vidéo calée sur l'heure du téléphone relais |
| Santé de la batterie sur plusieurs mois, rappels d'entretien au kilométrage | — |
| Plusieurs pilotes (pas plusieurs motos) : séparer les trajets de chacun | Voir comment appairer 2 téléphones et identifier le porteur |
| Alerte 90 jours avant l'expiration de l'autorité HTTPS (10 ans) | — |
| Renouvellement de l'autorité HTTPS sans coupure | iOS accepte plusieurs autorités ; à tester le moment venu |
| Déplacement de la moto, détection de mouvement | Peu probable : le relais seul sert peu |

## 5. Repères techniques (trame live de la moto)

- 0-3 compteur (÷10 = km) ; 4-7 énergie en kWh ; 8-9 « efficacité » ; 10-11 vitesse (÷100 = km/h) ; 12-15 angle d'inclinaison (÷10 = degrés) ; 16-17 puissance en kW, sans décimale ; 18-21 couple en N·m ; 22-25 régénération au lever de gaz et 26-29 au freinage, en N·m ; 30-33 longitude et 34-37 latitude (radians × 10⁸), jamais écrites dans le journal ni la capture ; 38 % de batterie. Format d'après l'étude de l'appli ZeroLogs 0.40.0, aucun code repris.
- Relevés des 14, 21, 23 et 28/12 : efficacité et angle toujours à 0 sur cette moto ; aucune température de batterie ou de moteur ; octet 71 de l'état à `a5` surtout en début de connexion, rôle inconnu.
- Énergie récupérée : somme des puissances négatives, en kWh ; les octets 22-29 sont des couples et ne s'additionnent pas en énergie. Relevé toutes les 5 s : un pic peut être manqué, et la puissance sans décimale sous-estime la ville.
- Charge du 21/12 : 90 % affichés dès 17:34, mais 2 kW encore pendant environ 15 min ; en fin de charge, le % ne suit pas l'énergie reçue.

## 6. Décisions prises et pistes écartées

| Sujet | Décision | Raison |
|---|---|---|
| Mode « Sur ce téléphone » (30/12) | Mode de test uniquement ; l'usage prévu est un téléphone dédié sur la moto | L'appli est un relais, comme son nom l'indique ; mode jamais testé en roulant |
| Tracés gardés sur le téléphone (0.12.5) | Les plus récents, 2 Mo au maximum ; export GPX toujours depuis le relais | Une limite en taille s'adapte à la longueur des trajets ; environ 3 Ko pour 20 km |
| Langue, distance et arrêt automatique (0.12.4) | Choisis sur la page seulement ; le relais et le tableau de bord suivent. Mode autonome : dans l'appli | Un seul endroit pour chaque réglage |
| Liaison iPhone ↔ relais | On garde le partage de connexion de l'iPhone (Wi-Fi) | Déjà en place ; le Bluetooth demanderait Bluefy ou une appli iPhone dédiée |
| Détection de chute | Pas dans notre appli : Liberty Rider reste sur l'iPhone | Pas d'interface publique pour la piloter ; son démarrage automatique existe déjà |
| Clé exigée aussi de l'iPhone qui partage sa connexion (27/12) | Écarté : il reste admis sans code | Vol suivi d'une lecture des données peu probable ; risque de se bloquer dehors. À revoir si l'appli est utilisée par beaucoup d'autres personnes |
| Connexion mobile de la moto | Non utilisable par le relais | Le modem de la moto ne parle qu'au service de Zero |
| Appels et SMS de l'iPhone sur le tableau de bord | Écarté | iOS ne laisse pas une page web lire les notifications |
| Distance avant de choisir la destination | Dépassé : depuis la 0.9.19, distance et durée estimées affichées avec le tracé ; la valeur retenue reste celle de Google Maps | Valhalla (serveur FOSSGIS gratuit, profil voiture) ; service d'itinéraire Google payant |
| Inclinaison, G latéraux, chrono de tour | Écarté | Laissé à des applis dédiées |
| Caméra embarquée | Écarté | Téléphone dans le coffre réservoir, chauffe et consommation |
| Téléphone relais | Galaxy XCover 5 (Bluetooth 5.0, Android 14) à la place du Galaxy J5 | Le J5 (Bluetooth 4.1, Android 7.1.1) est refusé par la moto (statut 5), appli Zero comprise |
| Limites de vitesse hors ligne (0.9.33) | Zones par code ISO 3166-2, téléchargées par le relais auprès d'Overpass ; complété en 0.9.37 par Geofabrik (voir « Sources des zones hors ligne ») | Geofabrik sur le relais : 284 Mo à chaque mise à jour et lecteur PBF à écrire ; essai Overpass d'abord (FR-33 : 26 270 tronçons) |
| Recherche d'adresse (0.9.35) | 100 km autour de la position, puis sans limite à la relance (code postal ajouté), un seul bouton, aucun pays imposé | La plupart des trajets font moins de 100 km ; près d'une frontière (France et Espagne), un filtre par pays exclurait des destinations |
| Messages de retour (0.9.35) | Bandeau en haut, un seul à la fois, sur la page et les écrans Android | Choix C, préféré à un encadré sous le champ, pour la cohérence de toute l'appli |
| Navigation (0.10.4, 0.10.5, 0.12.1) | Barre du bas Accueil · GPS · Journaux · Relais · Réglages sur tous les écrans (Relais, plus technique, en avant-dernier depuis la 0.12.1) ; « … » et boutons « ← Accueil » supprimés ; pas d'arrêt du guidage sur l'accueil ; ronds Relais et GPS de l'accueil conservés | Accès direct aux écrans principaux ; les ronds font partie du design |
| Source des mises à jour de l'APK (16/12) | Fichier envoyé depuis la page puis installé ; Google Drive et GitHub écartés | Solution la plus simple : rien à publier ni à configurer |
| Trames Bluetooth envoyées à la moto (17/12) | Lectures (trames vides) seulement, plus le guidage (31) déjà en place. Jamais : 9, 14, 28, 29 (firmware), 15 (CMD_CH), 17 (charge programmée), 20 (horloge), 27 (enregistrement), 33 (déblocage de fonctions), ni 16, 18, 21 avec un contenu (écritures) | La moto ne vérifie pas qui écrit ; une mauvaise écriture peut l'empêcher de démarrer (zerologs.bike, liste de l'appli ZeroLogs) |
| Couleurs (0.10.5) | Couleurs du mode seulement sur l'accueil ; icônes et boutons gris ; rouge pour les actions risquées ; vert pour les interrupteurs | Une seule couleur d'interface ; la couleur de la moto garde son sens |
| Nom (0.10.5) | « Zero Gen3 Relay » partout, « Zero Gen3 Relay Standalone » en mode autonome | Même nom que l'appli Android |
| Détail des trajets et de la capacité (0.10.4) | Affichés sur appui, refermés par un second appui | Cartes courtes par défaut |
| Mesure des capteurs (0.10.3) | Étape « Capteurs » de l'installation, dans l'appli relais seulement : GPS seul 10 s, accéléromètre et gyroscope 5 s chacun ; hors guidage, téléphone immobile | Faite une fois au setup ; durées courtes suffisantes pour la fréquence |
| Liaison iPhone ↔ relais (0.10.0, complète en 0.10.2) | Un seul WebSocket : état poussé, requêtes de l'API, informations du relais et zones poussées quand leur écran est ouvert ; HTTP en secours et pour les fichiers | Plus de connexions et déconnexions répétées ; un seul chemin d'accès (mêmes contrôles que l'API) |
| Sources des zones hors ligne (0.9.37) | Choix sur le téléphone : Geofabrik ou Overpass, avec mises en garde. Geofabrik (0.9.38) : lien collé, téléchargé par le relais avec progression, ou fichier choisi sur le téléphone client (en Wi-Fi, sans forfait) ; pas de recherche automatique de la région ; relais sur batterie : simple information | Overpass en panne 4 fois sur 4 le 13/12 ; Geofabrik fiable mais région entière (298 Mo pour l'Aquitaine) ; relais jamais sur un Wi-Fi, d'où l'envoi depuis le téléphone |
