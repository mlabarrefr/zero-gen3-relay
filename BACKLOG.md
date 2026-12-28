# Zero Gen3 Relay – Backlog

Copie du backlog partagé (document « Zero Gen3 Relay – Backlog »), à jour au 28/12/2026, version 0.12.3.
Ordre de réalisation validé le 11/12/2026. Ce qui est livré est dans les notes de version ; les tests à
dérouler sur le XCover 5 et l'iPhone sont dans le document « Zero Gen3 Relay – Tests » ; ce backlog ne
garde que ce qui reste à faire.

## Retouches à inclure dans la prochaine version
- 0.11.12 livrée le 25/12 : consommation mesurée ou estimée, énergie avec deux décimales, codes défaut, écran Affichage en listes, barre du bas et zone de l'heure corrigées.
- 0.11.13 livrée le 25/12 : listes de même largeur pour tous les réglages à choix multiple (page et appli Android), titre qui passait sous l'heure, bouton « Mettre à jour » de la page. Règle : une liste pour un réglage, des boutons pour changer de vue ou lancer une action.
- 0.11.14 livrée le 25/12 : styles de la page rangés en classes et en échelle nommée, sans aucun changement visible (contrainte du 25/12). Les tailles, arrondis et marges différents restent, avec un nom ; les réduire se verrait : à décider un jour, écran par écran.
- 0.11.15 livrée le 27/12 : monnaie au choix (€, £, $, CHF), « Peak / off-peak » en anglais, températures en °F, itinéraire et zones de danger en miles, journal du relais en anglais, Android 8 minimum.
- 0.11.16 livrée le 27/12 : dernière position de la moto suivie en roulant (GPS, arrivée du guidage, destination retenue par le téléphone client), textes du relais dans la langue de la page, traductions oubliées.
- 0.11.17 livrée le 27/12 : code d'accès fixe jusqu'à la dissociation et affiché aussi hors ligne, écran Relais jamais vide à l'ouverture.
- 0.12.0 livrée le 27/12 : Journaux en calendrier (mois, année), détail dans un panneau, export par type et période, 2 000 entrées par type avec alerte à 1 750.
- 0.12.1 livrée le 27/12 : écran Relais en cartes repliables, onglet Relais en avant-dernier, page d'installation selon le téléphone (iPhone ou Android), aide « Paramètre restreint » dans l'assistant.
- 0.12.2 livrée le 27/12 : copie externe facultative de la sauvegarde (Google Drive…), radars facultatifs, carte radars retirée de l'appli du relais sauf en mode autonome.
- 0.12.3 livrée le 28/12 : vitesse GPS du tableau de bord, codes défaut lus toutes les 5 min avec pastille, mesure des envois allégée, texte de l'erreur 133.
- À vérifier en réel (0.12.2) : l'accès au fichier Google Drive tient après un redémarrage du XCover 5, et Drive envoie bien le fichier sur le partage de l'iPhone.
- Copie externe, aide à ajouter dans l'appli du relais (demandé le 28/12, accord avant de coder) : phrase sous « Choisir un fichier… » rappelant que Google Drive doit être installé, activé et connecté à un compte sur le relais.
- En attente d'essais (27/12) : l'iPhone, activé depuis le centre de contrôle, ne serait visible que peu de temps. Essayer 2 ou 3 sorties avec le contact d'abord, puis le partage. À coder seulement si les échecs continuent. Reconnexion automatique déjà activée sur le XCover. Recherche du Wi-Fi forcée au branchement USB du relais (demandé le 27/12, à valider avant de coder) : si le relais n'est pas en Wi-Fi, recherche et reconnexion immédiates ; toujours rien après 20 s, Wi-Fi coupé puis rallumé une seule fois ; ensuite une recherche toutes les 30 s pendant 2 min. Rien si le Wi-Fi est déjà connecté ou coupé par l'utilisateur. Étapes et délais au journal, sans nom de réseau, pour savoir si le blocage vient de l'Android ou du partage de l'iPhone. À vérifier avant : limites de recherche d'Android 14 en arrière-plan, coupure du Wi-Fi acceptée sur le XCover 5, « Reconnexion automatique » activée pour le réseau de l'iPhone.
- Google Maps en anglais (test du 26/12 sur des textes écrits à la main, format réel à confirmer sur le relais) : « 300 yd » lu 300 m, « 1,000 ft » lu 0 m, « 1,250 km » lu 1,25 km. Correction dans `MapsDecoder.java`, fichier figé : accord à demander.
- Radars, Espagne en plus de la France (demandé le 26/12, à valider avant de coder) : données officielles de la DGT ; choix des pays à cocher, mise à jour par pays. Aujourd'hui, un fichier importé remplace les radars français : il devra s'y ajouter. À vérifier avant : format, licence et adresse de téléchargement.
- Zones de danger coupées automatiquement en Suisse et en Allemagne (demandé le 26/12, à valider avant de coder) : pays d'après la position GPS, sans noter la position au journal. À vérifier avant : textes de loi à jour, détection du pays hors ligne, message affiché.
- À vérifier en réel : la moto répond à la trame 12 (« aucun code », 28/12). Reste à voir une réponse avec un vrai code, à comparer avec le menu Données → Erreurs de la moto. Code 8 (échec de mise à jour) cohérent avec un souvenir de l'utilisateur.
- Consommation des trajets guidés : pendant un guidage, un seul relevé par minute, donc jamais « mesurée ». Relever plus souvent chargerait la liaison Bluetooth : à décider.
- À vérifier en réel : fin de charge (règle de la 0.11.10). Charge du 21/12 rejouée avec les trames de la capture : close à 17:53:01, environ 106 min au lieu de 150. La moto avait signalé l'arrêt à 17:52:08, puis sans doute repris brièvement avant de couper le lien (cas non capturé).
- À vérifier : écran vide et destinations perdues après une sortie de la démo, relais hors de portée (20/12) : non reproduit ; captures Accueil et GPS à faire si cela revient.

## 1. Prochaines versions (dans l'ordre)

### 1. Mise à jour de l'APK depuis l'iPhone
- Livré en 0.11.3 : onglet Relais → « Mise à jour de l'appli » ; envoi depuis la page, contrôles (paquet, signature, version supérieure), installation par le système avec confirmation sur l'écran du relais (décision du 18/12) ; refusée si la moto est prête à rouler, pendant un guidage ou une mesure.
- Essai réel réussi le 18/12 : 0.11.5 → 0.11.6 depuis l'iPhone (0.11.3 et 0.11.4 : APK non sélectionnable sur iPhone, corrigé en 0.11.5). Terminé.

### 2. Pression des pneus
- Capteurs Bluetooth sur valve, écoute sans connexion. Choisir un modèle BLE au format connu (ZEEPIN TP630, BR, DJTPMS), version avec appli et sans écran.
- Sinon rétro-ingénierie : appli du fabricant sur l'Android, relevé des annonces brutes avec nRF Connect, variation d'une valeur à la fois (pression, température) pour trouver les octets, comparaison avec les formats connus.
- À vérifier : écoute des capteurs sans perturber la liaison moto.
- Familles de capteurs décodées par l'appli ZeroLogs (17/12) : TPMSII, SYTPMS, WODHMIEY / iTPMS, FOBO, HRTPMS, TC.TPMS. Choisir un capteur de l'une d'elles évite la rétro-ingénierie.

### 3. Option « Performance » (mesures d'accélération)
- Prérequis rempli : étape « Capteurs » mesurée sur le XCover 5 le 16/12/2026 : GPS 0,9 Hz (environ une position par seconde), accéléromètre 199 Hz, gyroscope 199 Hz.
- Conséquence : GPS seul ±0,5 à 1 s sur un 0-100 (≈ 20 % sur 4 s) ; avec l'accéléromètre (≈ 5 ms entre deux mesures) recalé par le GPS, précision visée de l'ordre de ±0,1 s, à vérifier sur un vrai essai. Mesure à faire avec l'accéléromètre, recalé par le GPS.

Livré en 0.11.0 : bouton, page, confirmation, départ arrêté complet, journal. Livré en 0.11.1 : % de batterie au départ de chaque essai. Reste pour la version suivante : reprises, distance, freinage, libre (réarmements propres à chaque test).

Fonctionnement validé le 16/12/2026 (maquettes : bouton, page, tableau de bord) :
- Accès : rond avec un damier en haut à droite de l'anneau de batterie, sans texte ; gris = désactivée, vert = mesure en cours.
- Bouton inactif (damier atténué), raison dans le bandeau à l'appui : mesure des capteurs jamais faite sur le relais ; GPS trop lent (plus long intervalle entre deux positions au-delà de 2 s) ; guidage en cours ou en attente. Date et résultat de la mesure des capteurs à ajouter à l'état envoyé par le relais.
- Page « Performance » (« ← Accueil » en haut, hors barre du bas) : type de test (Départ arrêté 0-50 et 0-100 ; Reprises 50-90 et 80-120 ; Distance 0-200, 0-400, 0-1000 m ; Freinage 100-0 et 50-0 ; Libre) ; fin : nombre d'essais (1, 3, 5, 10 ; 3 par défaut) ou durée (5, 10, 20 min ; 10 par défaut) ; conditions ; « Démarrer ».
- Pendant la mesure : test et essai en cours, résultats par essai, texte du tableau de bord, « Arrêter la mesure » (rouge) ; arrêt automatique à la fin.
- Réarmement : 0 km/h (départ arrêté, distance) ; vitesse stable sous le seuil 2 s (reprises) ; au-delà de 100 ou 50 km/h (freinage).
- Tableau de bord : 2 lignes de 19 caractères au plus (38 octets au plus) ; picto « Tout droit », « Arrivée » 30 s à la fin ; « Restez arrêté 3 s / Calibrage en cours », « Départ arrêté / Prêt · essai 1/3 », « Mesure en cours / Essai 1/3 », « 0-50 : 2,6 s / 0-100 : 6,1 s », « Arrêtez-vous / pour l'essai 2/3 », « Meilleur 0-100 / 6,1 s · moy. 6,3 s » ; aucun ordre d'accélérer ou de freiner ; distances à 0 (0.00 km) ; heure d'arrivée affichée 00:00 (23:00 UTC la veille en hiver, 22:00 en été).
- Résultat final : meilleur temps et moyenne. Stockage : onglet « Performances » dans Journaux, export CSV. Plus tard : vent, pente, validité d'un essai.
- Mesures : tableau ci-dessous, en km/h ou en mph selon l'unité choisie dans le relais ; tout est enregistré, le tableau de bord (53 octets) n'en affiche que 3 ou 4 lignes, à choisir.
- Option activée = guidage désactivé : pas de mesure et de guidage en même temps.
- Téléphone relais seul : la moto n'est pas interrogée plus souvent (LiveData reste à 5 s).
- Départ daté par l'accéléromètre du téléphone (plusieurs dizaines de mesures par seconde) ; vitesse et passage des seuils par le GPS du téléphone, instant du passage calculé entre deux positions.
- Limite connue : beaucoup de téléphones ne donnent qu'une position GPS par seconde (2 à 3 valeurs sur un 0-50 de 2,5 s) ; les mesures longues (0-100, reprises, 0-400 m) sont plus fiables.

| Relevé | km/h | mph |
|---|---|---|
| Départ arrêté court | 0-50 km/h | 0-30 mph (48 km/h) |
| Départ arrêté | 0-100 km/h | 0-60 mph (97 km/h) |
| Reprise ville | 50-90 km/h | 30-50 mph |
| Reprise route | 80-120 km/h | 50-75 mph |
| Distance courte | 0-200 m | 1/8 mile (201 m) |
| Distance | 0-400 m | 1/4 mile (402 m) |
| Kilomètre départ arrêté | 0-1000 m | 0-1 mile (1 609 m) |
| Freinage | 100-0 et 50-0 km/h | 60-0 et 30-0 mph |
| Vitesse maximale | pendant le relevé | pendant le relevé |

Distances : temps et vitesse au passage de la ligne. Repère à 1 position par seconde : environ 4 % sur un 400 m (12 s), jusqu'à 20-40 % sur un 0-50 (2,5 s).

Calcul :
- Départ (t = 0) daté par l'accéléromètre.
- Passage d'un seuil calculé entre les deux positions GPS qui l'encadrent. Exemple : 2 s → 36 km/h, 3 s → 55 km/h, 50 km/h atteint à 2 + (50 − 36) / (55 − 36) = 2,74 s ; courbe sur tous les points pour lisser.
- Recalage : entre deux positions GPS, vitesse obtenue en cumulant l'accéléromètre, recalée chaque seconde par la vitesse GPS ; pas de vibrations moteur (moto électrique), seul un filtrage léger des vibrations de la route et du support ; retard éventuel de la vitesse GPS mesuré par le test « Fréquence GPS ».
- Valeurs en G (m/s² / 9,81) enregistrées avec chaque essai : accélération maximale, freinage maximal.

Conditions de mesure (rappelées dans la page avant d'activer le mode) :
- Téléphone relais bloqué dans le coffre : s'il bouge, les mesures sont fausses.
- Téléphone orienté vers l'avant de la moto.
- Calibrage à l'arrêt, moto immobile, avant le premier essai : le relais repère l'axe avant et la pesanteur.

Affichage sur le tableau de bord (comme le guidage) :
- Pendant le relevé : picto 1 « Tout droit » ; première ligne à la place de l'adresse « Relevé accélération », deuxième « en cours... » (19 caractères par ligne ; « … » n'est pas accepté par le tableau de bord). Résultats ajoutés dès qu'ils sont atteints, une ligne chacun : « 0-50 : 2,6 s », « 0-100 : 6,1 s » (exemples) ; 53 octets maximum.
- Relevé terminé : le mode s'arrête, picto 44 « Arrivée » avec les résultats pendant 30 s.
- Réarmement : un nouveau relevé seulement après un retour à 0 km/h.
- Décidé le 16/12 : nombre d'essais ou durée choisi sur la page, puis arrêt automatique.

Stockage de chaque essai :
- Numéro d'essai, date et heure, temps obtenus.
- Mode de conduite actif (déjà lu sur la moto : connexion, Actualiser, toutes les 5 min hors guidage).
- Température extérieure (Open-Meteo, déjà récupérée) et température du téléphone (déjà lue). Température batterie ou moteur : non disponible dans les trames lues aujourd'hui.
- Vent (vitesse et direction) : même appel Open-Meteo, variables à ajouter (réseau nécessaire).
- Direction de la moto : cap donné par le GPS du téléphone ; vent de face ou de dos calculé à partir du cap et de la direction du vent.
- Déclivité : altitude GPS du téléphone entre début et fin, peu précise (pas de baromètre sur le XCover 5).
- Validité d'un essai : essai marqué « non comparable » au-delà d'un seuil de pente ou de vent (à fixer).

### 4. Batterie : capacité retenue pour les calculs
- Livré en 0.10.4 : compteur d'énergie de la moto (octets 4-5), consommation depuis la mise en service, capacité d'après le compteur avec sa marge (Journaux → Charges, sur appui).
- Reste : quand la capacité d'après le compteur passe sous ±5 %, décider laquelle utiliser pour la portée et les Wh/km (aujourd'hui : capacité mesurée sur les charges, sinon nominale 14,4 kWh).
- Limites : compteur côté batterie ou côté moteur inconnu ; % de batterie estimé par la moto.

### 5. Trajets : énergie et puissance
- Livré en 0.11.1 : par trajet, énergie consommée et récupérée (somme de la puissance, octets 16-17, en kW), puissance max, couple max (octets 18-21) ; par charge, puissance max, durée jusqu'à 80 %, température extérieure. Livré en 0.11.12 : consommation « mesurée » par la puissance (50 km/h de moyenne ou plus, arrêts compris, 90 % du trajet relevé), sinon « d'après le % ».
- Unités confirmées par le relevé des 21 et 23/12 (1 286 lignes : une charge, 36 km) : puissance (16-17) en kW, sans décimale, oscille entre −1 et −2 pendant une charge à 2,0-2,1 kW et suit couple × vitesse en roulant (corrélation 0,99) ; couple (18-21) en N·m, 132 au plus, comme le 14/12 ; récupération en lâchant les gaz (22-25, −18 au plus) et au freinage (26-29, −33 au plus) en N·m, et non en kWh ; compteur d'énergie (4-7) en kWh : 372 → 376, immobile pendant la charge.
- Énergie récupérée : somme des puissances négatives (16-17), en kWh ; les octets 22-29 sont des couples et ne s'additionnent pas en énergie.
- Limite : la puissance sans décimale sous-estime la ville (0,9 kW lu 0). Trajets du 23/12 : route 20 km, 71 Wh/km par la puissance et environ 72 par le % ; ville 16 km, 40 et environ 53 (batterie supposée de 14,4 kWh, à confirmer). Récupéré : 0,12 et 0,21 kWh. Trames toutes les 5 s : un pic peut être manqué.
- Charge du 21/12 : 90 % affichés dès 17:34, mais 2 kW encore pendant environ 15 min ; en fin de charge, le % ne suit pas l'énergie reçue.
- Format de la trame live d'après l'étude de l'appli ZeroLogs 0.40.0 (17/12, aucun code repris) : 0-3 compteur (÷10 = km) ; 4-7 énergie en kWh sur 4 octets (le relais lit 2 octets) ; 8-9 « efficacité » brute ; 10-11 vitesse (÷100 = km/h) ; 12-15 angle d'inclinaison (÷10 = degrés) ; 16-17 puissance brute ; 18-21 couple en N·m ; 22-25 régénération au lever de gaz ; 26-29 régénération au freinage ; 30-33 longitude et 34-37 latitude (radians × 10⁸, déjà lues par le relais pour la position de la moto (météo, recherche d'adresse, zones de danger), jamais écrites dans le journal ni dans la capture) ; 38 % de batterie.
- Vérifié sur la capture du 14/12 (450 lignes en roulant) : puissance signée jusqu'à 19 kW, négative au lever de gaz ; couple cohérent avec puissance ÷ vitesse ; régénérations non nulles seulement au lever de gaz (−2 à −18) et au freinage (−13) ; efficacité et angle toujours à 0 sur cette moto.
- Possible avec ce format : énergie par trajet par la somme des puissances (consommée et récupérée séparées), couple et puissance maximum par trajet et par essai de performance (relevé toutes les 5 s : un pic peut être manqué), part de régénération.

### 6. Trajets, étape 2 : tracé et météo
- Livré en 0.11.1 : trace GPS enregistrée sur le relais si activée (Réglages → Moto → Trajets, désactivée par défaut), export GPX ; enregistrement des trajets désactivable, « Enregistrer ce trajet » à la demande. Livré en 0.11.2 : carte dans le détail du trajet (petit format, couleur selon la vitesse). Livré en 0.11.7 : météo par trajet (pluie, vent, vent de face ou de dos d'après le cap). Terminé.
- Tracé : positions GPS du téléphone du contact mis à la coupure, affichées sur une carte dans Journaux → Trajets (relais alimenté : pas d'impact batterie).
- Réglage de l'enregistrement du tracé : tous les trajets / trajets guidés seulement / aucun.
- Météo par trajet : pluie, vitesse et direction du vent, ajoutées au même appel Open-Meteo ; vent de face ou de dos calculé avec le cap de la moto.

### 7. Trajets, étape 3 : analyse par type de trajet et température
- Regroupement par typologie selon la vitesse moyenne, tranches à fixer (ex. ville < 35 km/h, mixte 35-60, route 60-90, voie rapide > 90).
- Regroupement par tranche de température, tranches à fixer (ex. de 5 en 5 °C).
- Tableau croisé typologie × température : nombre de trajets, Wh/km moyen, autonomie estimée ; trajets sans température écartés.

### 8. Prévisions à l'arrivée : heure corrigée pour la moto et batterie
- iPhone : après le calcul de Google Maps, ligne « Arrivée 4:32 · 18 km · batterie à l'arrivée 32 % » dans le suivi d'envoi et sur l'écran GPS. Tableau de bord : « Arr. 32 % » pendant 20 à 30 s au départ, puis retour à la limite de vitesse.
- Prévision notée au départ, batterie réelle à l'arrivée, l'écart corrige les prévisions suivantes ; s'appuie sur l'analyse de la version 7 (type de trajet, température).
- Livré en 0.11.11 : batterie estimée à l'arrivée sur l'écran GPS avant l'envoi (option, décochée par défaut), d'après l'itinéraire OpenStreetMap et la portée estimée ; « Recharge nécessaire » sous 0 %. Reste : la même prévision d'après le trajet de Google Maps, le tableau de bord et la correction par l'écart constaté.
- Limite connue : batterie lue au pourcent près, consommation fiable seulement sur des tronçons de plusieurs pourcents.
- Heure d'arrivée corrigée (idée du 12/12) : les durées de Google Maps sont calculées pour une voiture. Enregistrement par trajet guidé : durée prévue par Maps au départ, durée réelle jusqu'à l'arrivée détectée (0.9.31), distance, heure de départ, jour.
- Calcul : médiane du rapport durée réelle ÷ durée Maps, par tranche (heures de pointe ou creuses, courte ou longue distance) ; pas de correction sous 5 trajets dans la tranche ; trajets écartés si arrivée non détectée ou durée anormale (arrêt en route).
- Affichage : « Arrivée 17:32 · moto ~17:26 » sur l'écran GPS de l'iPhone, tableau de bord à décider. Même enregistrement que la batterie prévue.
- Livré en 0.11.7 : enregistrement seul (durée Maps au départ, durée réelle, distance, heure, arrivée détectée ou non), noté dans le journal du relais. Reste : calcul et affichage, après au moins 5 trajets par tranche.

### 9. Option API Google (après les tests sur le XCover 5)
- Clé API Google facultative : tracé fidèle (Routes API) et jusqu'à 3 « passer par ».
- Masque le choix du fond de carte quand elle est active.

### 10. Changer de mode de conduite depuis la page
- Passer d'un mode à un autre (les valeurs des modes restent réglées dans l'appli Zero). Condition : vérifier que la moto accepte l'écriture.

### 11. Installation : « Accès aux données d'utilisation » n'est plus un prérequis
- Livré en 0.11.7 : étape facultative (décision du 18/12), hors du total et des « Manque ». Terminé.
- Constat (écran Relais) : « Installation 8/9 OK · Manque : Accès aux données d'utilisation » en rouge, alors que cette autorisation n'est plus nécessaire.
- Usage actuel : vérifier au démarrage du téléphone que Google Maps est au premier plan ; sans l'autorisation, le relais note « Maps non vérifié » et continue.
- À faire : ne plus compter cette étape dans le total de l'installation ni l'afficher en « Manque » (page et appli relais) ; à décider : étape facultative dans l'assistant, ou retirée.

### 12. Refonte de la page iPhone, puis réduction des alertes qualité
- Page découpée par rôle (proposée, reportée) ; retrait des doublons entre « dernier état connu » et mode hors ligne après les tests sur le XCover 5.
- Ensuite baisse des alertes du contrôle qualité (référence 1 703).

## 2. Idées sans décision

| Idée | Condition |
|---|---|
| Codes défaut de la moto affichés sur la page (livré en 0.11.12, réponse de la moto à vérifier) | Trame 12 (codes défaut) : lecture par une trame vide ; réponse = nombre de codes (0 à 256) sur 4 octets, puis un code sur 2 octets chacun (0 ignoré) ; 3 essais au plus (d'après ZeroLogs, 17/12). Avec la trame 23 (autonomie, 5 octets : ville, route, ville et route, voie rapide, ville et voie rapide) |
| Zones de danger : infos de Waze (l'existant suffit sinon) | À tester (faisabilité) |
| Bornes de recharge sur le trajet (Open Charge Map) | Internet |
| Météo sur le trajet, bouton « Rentrer », pictogramme sur l'écran GPS | — |
| Import d'itinéraire GPX avec points de passage | — |
| Export des trajets en GPX (Strava ou autre) | Tracé des trajets (version 6) |
| Télémétrie pour la vidéo : CSV ou GPX par trajet (vitesse, % de batterie, puissance, angle et régénération une fois confirmés), pour Telemetry Overlay ou équivalent ; trame live toutes les 5 s et GPS du téléphone, contre une ligne par minute dans les logs de la moto (zerologs.bike, 17/12) | Tracé des trajets (version 6) ; positions enregistrées : même réserve que pour les mesures de performance (infraction, RGPD) ; vidéo calée sur l'heure du téléphone relais |
| Carnet de bord CSV, santé de la batterie sur plusieurs mois, rappels d'entretien au kilométrage | Historique des trajets et charges |
| Plusieurs pilotes (pas plusieurs motos) : séparer les trajets de chacun | Voir comment appairer 2 téléphones et identifier le porteur |
| Alerte 90 jours avant l'expiration de l'autorité HTTPS (10 ans) | — |
| Renouvellement de l'autorité HTTPS sans coupure | iOS accepte plusieurs autorités ; à tester le moment venu |
| Déplacement de la moto, détection de mouvement | Peu probable : le relais seul sert peu |

## 3. Décisions prises et pistes écartées

| Sujet | Décision | Raison |
|---|---|---|
| Liaison iPhone ↔ relais | On garde le partage de connexion de l'iPhone (Wi-Fi) | Déjà en place ; le Bluetooth demanderait Bluefy ou une appli iPhone dédiée |
| Détection de chute | Pas dans notre appli : Liberty Rider reste sur l'iPhone | Pas d'interface publique pour la piloter ; son démarrage automatique existe déjà |
| Clé exigée aussi de l'iPhone qui partage sa connexion (27/12) | Écarté : il reste admis sans code | Vol suivi d'une lecture des données peu probable ; risque de se bloquer dehors. À revoir si l'appli est utilisée par beaucoup d'autres personnes |
| Connexion mobile de la moto | Non utilisable par le relais | Le modem de la moto ne parle qu'au service de Zero |
| Appels et SMS de l'iPhone sur le tableau de bord | Écarté | iOS ne laisse pas une page web lire les notifications |
| Distance avant de choisir la destination | Dépassé : depuis la 0.9.19, distance et durée estimées affichées avec le tracé ; la valeur retenue reste celle de Google Maps | Valhalla (serveur FOSSGIS gratuit, profil voiture) ; service d'itinéraire Google payant |
| Inclinaison, G latéraux, chrono de tour | Écarté | Laissé à des applis dédiées |
| Caméra embarquée | Écarté | Téléphone dans le coffre, chauffe et consommation |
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
