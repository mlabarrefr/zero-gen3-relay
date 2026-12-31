# Zero Gen3 Relay – fonctionnement détaillé et historique des versions

Détail technique et changements de chaque version. Une fonction ancienne a pu changer ensuite : la version la plus récente fait foi. Présentation, installation et compilation : voir [README.md](README.md). **[English version](DETAILS.md)**

## Premières versions (0.2 à 0.4)

Gardées comme trace des choix de conception. Plusieurs points ont changé depuis, par exemple l'accès en HTTPS et le client Android. Fonctionnement actuel : [README.md](README.md).

- **Liaison moto** : connexion BLE permanente, avec reconnexion automatique. Il interroge l'état (Status + LiveData) **toutes les 5 s** sur alimentation hors guidage (60 s sur batterie ou pendant le guidage), le mode de conduite et la charge max à la connexion puis toutes les 5 min hors guidage (charge max : moto à l'arrêt seulement).
- **Page pour l'iPhone** : `http://<IP de l'Android>:8080`, à ouvrir dans Safari (pas besoin de Bluefy). Accès protégé par un code à 4 chiffres, affiché sur l'Android et dans sa notification.
- **Guidage** : sur l'iPhone, on saisit une adresse, on choisit le bon résultat et on valide. L'Android lance Google Maps, puis traduit ses notifications de guidage en pictogrammes sur le tableau de bord (trame type 31).
- **Libérer la moto** : coupe la liaison à la demande.
- **Limite de vitesse** (v0.2) : le relais lit la limite de la route actuelle dans OpenStreetMap (étiquette `maxspeed`, via Overpass), à partir du GPS du téléphone, ou de celui de la moto à défaut. Il la relit tous les 150 m, seulement relais alimenté. Pendant un guidage, elle s'affiche en fin de texte du tableau de bord (`Limit. : 50 km/h`), et peut être désactivée depuis la page. Elle demande internet (partage de connexion de l'iPhone). La couverture d'OpenStreetMap est incomplète : sans limite connue, le tableau de bord affiche `Limit. : – km/h` (v0.9.25). Serveurs, position et ligne d'état : voir v0.9.23 et v0.9.24.
- **Énergie** (v0.2) : comme les prises USB de la moto ne sont alimentées que contact mis, le relais fonctionne selon quatre modes :
  - *plein régime* (alimenté) : lecture toutes les 5 s ;
  - *éco* (sur batterie, moto joignable, par exemple en charge) : lecture toutes les 60 s ;
  - *veille* (moto injoignable depuis 2 min) : une tentative de 90 s toutes les 5 min, téléphone endormi entre deux ;
  - *arrêt* (batterie du téléphone sous 20 %) : plus rien jusqu'au prochain contact.

  La page affiche le niveau et la température de la batterie du téléphone, en rouge au-delà de 45 °C.
- **Texte du tableau de bord** (v0.3) : réglé d'après les essais sur la moto. Mise en page sur plusieurs lignes : rue (ramenée à une ligne d'environ 19 caractères) / ligne vide / alerte éventuelle / limite (« Limit. : 50 km/h »). Sans limite connue : « Limit. : – km/h » (v0.9.25) ; case de la limite décochée : la rue seule. Accents, « · », « – » et « ! » sont gardés ; les autres symboles sont retirés (⚠ en tête faisait disparaître tout le texte). Mots coupés à 16 caractères, 53 caractères au total ; sans alerte, la rue peut occuper 2 lignes. La rue actuelle, jamais affichée, est envoyée vide.
- **Page iPhone** (v0.3) : accueil avec, sous le cercle de batterie, l'état de la liaison iPhone ↔ relais (à gauche) et un bouton GPS (à droite) qui ouvre l'écran de recherche d'adresse et d'envoi vers la moto. Ouverte ailleurs que sur le relais (port 8080), la page passe en mode démo avec des données simulées, pour juger de la forme.
- **Restrictions d'itinéraire** (v0.3) : deux cases dans l'écran GPS, « Éviter les péages » et « Éviter les autoroutes et voies rapides », cochées par défaut et mémorisées sur l'Android. Elles sont transmises à Google Maps au lancement du guidage (paramètre `avoid=t` / `avoid=h`). Google décide lui-même de ce qu'il considère comme une autoroute : les voies rapides non autoroutières ne sont peut-être pas évitées (à vérifier sur un trajet réel).
- **Écran Android** (v0.3) : même style que la page iPhone. De haut en bas : état de la moto (pastille de couleur, batterie, mode du relais) ; « Sur l'iPhone » avec l'adresse à ouvrir (toucher pour copier) et le code en grand ; carte du guidage en cours ; « Préparation » en 5 étapes cochées automatiquement, avec un bouton « Autoriser » sur chaque étape manquante (repliée quand tout est prêt) ; actions moto (Libérer / Reprendre selon l'état, Oublier avec confirmation) ; journal replié avec Partager / Copier et les 15 dernières lignes. Le journal s'exporte aussi depuis l'iPhone (« … » → Exporter le journal). La destination saisie n'est pas écrite dans le journal.
- **Vérifications avant et après l'envoi** (v0.3) : 1) adresse complète et mini-carte OpenStreetMap (chargée par l'iPhone) + lien « Voir sur Plans » ; 2) lien « Voir l'itinéraire dans Google Maps » sur l'iPhone, avec la même destination et les mêmes restrictions (le trajet peut différer selon la circulation) ; 3) dès la première notification Google Maps sur l'Android, l'iPhone affiche durée, distance et heure d'arrivée retenues, avec « C'est bon » ou « Annuler le guidage » (arrête l'affichage sur la moto ; Google Maps continue sur l'Android). Sans notification après 45 s, un message invite à vérifier l'Android.
- **Deux usages** (v0.4) : au premier lancement, un assistant propose « Sur ce téléphone » ou « Relais pour iPhone ». Depuis la 0.12.6, « Sur ce téléphone » est un mode de test uniquement.
  - *Sur ce téléphone* : l'appli affiche directement la même page que l'iPhone (sans code), au guidon ou dans la poche, avec la connexion internet du téléphone. Le bouton ⚙ ouvre les Réglages. Les liens carte et Google Maps s'ouvrent dans les applis du téléphone.
  - *Relais pour iPhone* : étapes guidées avec vérification en direct (partage de connexion de l'iPhone, connexion Wi-Fi, adresse fixe 172.20.10.14, autorisations, conseils Xiaomi), puis adresse et code à saisir dans Safari.
  - L'assistant se relance depuis les Réglages (« Relancer l'assistant »). Le code n'est jamais demandé à la page affichée dans l'appli elle-même (127.0.0.1) ; il reste obligatoire pour tout autre appareil.
- **Moto muette** (v0.3) : après 6 demandes de lecture consécutives sans réponse (≈ 2 s chacune), le relais se reconnecte en Bluetooth et affiche « La moto ne répond plus : couper puis remettre le contact » sur l'iPhone, sur l'écran Android et dans la notification, jusqu'à la prochaine réponse de la moto. Les envois de l'écran de navigation ne comptent pas (ils n'appellent pas forcément de réponse).
- **Priorité Bluetooth** (v0.3) : haute pendant un guidage (indications plus réactives), équilibrée le reste du temps (économie de batterie). Le changement est noté dans le journal.
- **Adresse fixe** (conseillée) : le partage de connexion de l'iPhone utilise des adresses 172.20.10.x. Pour que l'adresse du relais ne change pas, régler sur l'Android une IP statique pour ce réseau : IP 172.20.10.14, passerelle 172.20.10.1, longueur de préfixe 28, DNS 172.20.10.1 (détail sur l'écran Android, carte « Sur l'iPhone » → « Toujours la même adresse »). Puis enregistrer http://172.20.10.14:8080 en favori sur l'iPhone.

## Historique des versions

La version la plus récente en premier. Les versions 0.2 à 0.4 sont décrites dans « Premières versions ».

### v0.13.1 – Chargements visibles, carte animée, lettres du tableau de bord

- Itinéraire (onglet GPS) : dès l'appui, des barres grises prennent la place de la pluie, de l'arrivée, de la batterie et de la distance. Avant, l'ancienne valeur restait affichée environ 5 s.
- Carte : rues grises dès l'appui, puis départ et destination cadrés, pointillés avec un point qui avance pendant le calcul, enfin le tracé dessiné du départ à l'arrivée en 0,8 s. Nouveau calcul : l'ancien tracé est estompé. Rien ne bouge si le téléphone est réglé sur « Réduire les animations ».
- Calcul plus rapide : position demandée dès la recherche d'adresse, réutilisée pour un nouveau calcul (5 min). Calcul limité à 10 s, puis « Itinéraire indisponible ».
- Barres grises aussi pour : recherche d'adresse, destinations récentes sans copie, zones proches, codes défaut, code de secours, journal du relais, carte d'un trajet. Un reflet traverse toutes les barres.
- Tableau de bord : une table de lettres par langue (`assets/lang/dash.xx.json`, 30 lettres du CLDR d'Unicode) remplace celles qu'il n'affiche pas, « œ » devient « oe ». Avant, « œ » était supprimé : « Sacré-Cur ». Les lettres é, ç, ß, ä, ñ, å, ø, æ sont envoyées telles quelles, en attendant l'essai sur la moto (`DashLetters`).
- Réglages, « Test affichage sur le tableau de bord » : liste « Texte », avec sept groupes de lettres envoyés sans remplacement, pour voir lesquelles la moto affiche.
- Règle écrite dans `CONVENTIONS.md` : pendant un appel, jamais d'ancienne valeur ni de zone vide. Tests : `test/page/chargements.py` ralentit chaque appel ; `qa/textes.py` vérifie que les tables de lettres sont complètes.

### v0.13.0 – Textes dans des fichiers de langue

- Rien de nouveau à l'écran : cette version prépare l'ajout d'autres langues. Le français et l'anglais restent les deux seules.
- Tous les textes sont sortis du code : `assets/lang/page.xx.json` pour la page (737 textes), `app.xx.json` pour l'appli du relais (761). Le code ne contient que des clés : `tr('odometer')`, `t("connected")`. Ajouter une langue demande ces deux fichiers et la page d'installation, sans changer le code.
- Le relais garde toutes les langues ; le téléphone n'en reçoit qu'une, déjà mise dans la page (`PageLang`), y compris dans sa copie hors ligne. Changer de langue télécharge l'autre fichier depuis le relais ; hors de portée du relais, le changement est refusé avec un message.
- Langue servie : celle déjà choisie sur ce téléphone (cookie `zgLang`), sinon celle du téléphone, sinon l'anglais.
- Contrôle bloquant (`qa/textes.py`) : la compilation échoue si une clé manque dans une langue, si une clé ne sert plus ou si un texte affiché est écrit dans le code.
- Vérification : 49 écrans de la page, en français et en anglais, sur deux tailles, comparés avant et après (`test/page/ecrans.py`) ; les 711 textes de l'appli du relais comparés un par un.
- Corrigé en anglais : noms lus à voix haute, textes simulés du mode démo, quelques messages d'erreur (fichiers radars, zones, sauvegarde), message « page pas encore enregistrée », nombres et tailles de fichier du journal (« 1.5 MB »), date et heure d'association.
- Reste en français : les lignes du diagnostic des notifications Maps, dans le journal du relais.

### v0.12.7 – Unités impériales, traduction anglaise, adresse fixe au choix

- Distances de Google Maps (`MapsDistance`) : yards lus (« 300 yd » = 274 m), séparateur de milliers compris (« 1,000 ft » = 304 m, au lieu de 0), espaces insécables acceptées. Le problème venait des unités, pas de la langue : les distances métriques sont lues comme avant.
- Une virgule ou un point suivi de trois chiffres est lu comme un séparateur de milliers (« 1,250 km » = 1 250 km), sauf après un zéro (« 0,250 km » = 250 m). Format réel de Maps en unités impériales encore à confirmer sur une notification.
- Assistant iPhone, adresse fixe : étape verte avec n'importe quelle adresse fixe, pas seulement `172.20.10.14`. L'adresse est jugée fixe si Android n'indique aucun serveur DHCP (`WifiAddress`). Sans réponse d'Android, l'assistant demande de vérifier « Statique ».
- Assistant et Réglages : adresse, passerelle, préfixe et DNS présentés comme des exemples.
- Traduction anglaise : le message du journal sur la fin automatique de la navigation était en partie en français.
- Tests : `MapsDistanceTest` ajouté.

### v0.12.6 – Relais d'abord, « Sur ce téléphone » en mode de test

- Assistant : « Relais pour un autre téléphone » en premier, marqué « Recommandé », avec le rappel du téléphone dédié (compte Google séparé, pas de carte SIM, pas de verrouillage d'écran).
- Assistant : « Sur ce téléphone » en second, marqué « Mode de test ». Une confirmation prévient que le guidage et le suivi peuvent s'arrêter si le téléphone se verrouille. Les installations existantes gardent leur mode.
- Assistant iPhone : l'adresse fixe est indiquée comme nécessaire, avec la raison, et non plus « recommandée » ni « facultative ». L'étape peut toujours être passée si la connexion échoue.
- Carte SIM dans le relais : adresse du réseau mobile ignorée, d'après le nom de l'interface (`rmnet`, `ccmni`, `seth`, `sipa`, `pdp`, `ppp`). Elle n'est plus affichée, ne compte plus comme un partage de connexion pour l'arrêt automatique, et la page n'y répond plus.
- Copie externe : rappel sous « Choisir un fichier… » que Google Drive doit être installé, activé et connecté à un compte sur le relais.
- Page, modes de conduite : boutons des autres modes utilisables hors ligne. Ils étaient grisés dès que la page passait « Hors ligne ».
- Page, GPS : « Arrivée vers (sans circulation) » ; « sans trafic » devient « sans circulation ».
- Vouvoiement corrigé sur le premier écran de l'assistant.
- Tests : `IpsTest` ajouté.

### v0.12.5 – Cartes des trajets hors ligne, « Toujours autoriser » vérifié

- Journaux → Trajets : les tracés les plus récents sont copiés sur le téléphone, 2 Mo au maximum, donc visibles loin du relais. Copie en arrière-plan après chaque changement des journaux, jamais pendant un guidage ni une mesure ; les plus anciens s'effacent quand la limite est atteinte. Nouvel essai après 1 min si elle est interrompue. En HTTPS seulement ; rien en démo.
- Tracé non gardé, loin du relais : « Tracé non gardé sur ce téléphone : carte disponible quand le relais est à portée ». L'export GPX demande toujours le relais. Le fond de carte demande internet, sauf les zones déjà affichées et encore gardées.
- Supprimer un trajet ou dissocier le téléphone efface aussi la copie. Texte d'aide de « Enregistrer la trace GPS » complété.
- Trace GPS : un point toutes les 10 s au lieu de 5 s hors guidage (un par minute pendant un guidage, sans changement). Vitesse de chaque point calculée sur une durée fixe (15 s au plus de chaque côté), et non plus sur 3 points.
- Tracé de plus de 800 points, soit environ 2 h 10 à un point toutes les 10 s : une ligne sous la carte signale qu'il est simplifié. L'export GPX garde tous les points.
- Localisation : étape verte seulement avec « Toujours autoriser » et la position activée, dans l'assistant et la rubrique Installation. Le bouton ouvre la fiche de l'appli si ce choix manque. État noté au journal à chaque mise du contact, sans position.
- Corrigé : consigne en anglais avant une mesure, « tank storage compartment » au lieu de « top box ».
- Tests : `TripMetricsTest` complété.

### v0.12.4 – Réglages regroupés, plus de doublons entre la page et le relais

- Page, Réglages en 8 rubriques au lieu de 6 : Affichage ; GPS et guidage ; Zones de danger ; Moto ; Énergie et coûts ; Sauvegarde ; Codes d'accès ; Diagnostic.
- GPS et guidage (nouvelle) : pluie sur le trajet, batterie à l'arrivée, limite de vitesse et vitesse GPS sur le tableau de bord, limites hors ligne, journal détaillé des limites, arrêt automatique du guidage (avant : dans l'appli du relais).
- Codes d'accès (nouvelle) : code d'accès au relais et code de secours (avant : dans Diagnostic). Codes défaut : dans Moto. Mode démo : dans Diagnostic.
- Langue et distance : choisies sur le téléphone associé ; le relais, son journal et le tableau de bord suivent, sans redémarrage. Avant : réglées aussi dans l'appli du relais. API : `lang`, `unit` et `autoStopSec` dans `/api/setting`, `dashLang` et `autoStopSec` dans `/api/state`.
- Appli du relais, Réglages en rubriques repliables, une seule ouverte à la fois : accès et téléphone associé, installation, sauvegarde, ce téléphone et la moto, journal. Un résumé sous le titre, en orange s'il y a quelque chose à faire ; l'accès ou l'installation s'ouvre alors tout seul.
- Retirés de l'appli du relais : langue, thème, distance, température, taille, « Libérer la moto », arrêt automatique. Son thème suit le téléphone. En mode autonome, langue, thème, unités, taille et « Libérer » restent dans l'appli.
- Icône de la moto redessinée, comme celle de l'appli.
- Corrigé : bouton ✕ d'une zone hors ligne coupé à droite sur un petit écran ou en grande taille.
- Tests : `FollowTest`.

### v0.12.3 – Vitesse GPS, codes défaut automatiques, journal allégé

- Vitesse GPS sur le tableau de bord : gardée à part de la position. Une position Wi-Fi ou antennes, sans vitesse, n'efface plus la dernière reçue ; position précise à 50 m acceptée (25 m avant) ; « GPS - » au-delà de 6 s sans vitesse. Constaté sur la moto le 28/12 : « GPS - » en permanence.
- Codes défaut : lecture automatique 30 s après la connexion à la moto, puis toutes les 5 min, guidage compris, si la moto a déjà répondu une fois. Sans réponse après 3 essais : arrêt jusqu'à la connexion suivante. Une ligne au journal seulement si la liste change.
- Pastille orange sur l'accueil pour un nouveau code ; un appui ouvre la liste, ce qui la retire. Un code disparu puis revenu est signalé de nouveau. API : `/api/faults/seen` (POST), `faultNew` dans `/api/state`.
- « Mesurer les envois » : plus de ligne à chaque réponse de la moto (80 % du journal du 28/12) ; un résumé par minute, et une ligne sur la vitesse GPS (positions reçues, précision, valeur), sans aucune position.
- Erreur Bluetooth 133 : « Moto injoignable, nouvel essai » au lieu de « Connexion refusée par la moto ». Le statut 133 reste noté au journal.
- Tests : `FaultWatchTest`, `GuidanceTest` complété.

### v0.12.2 – Copie externe de la sauvegarde, radars facultatifs

- Appli du relais → Réglages → Sauvegarde : copie externe facultative. Le sélecteur d'Android crée un fichier dans un service en ligne (Google Drive…), une seule fois ; le relais garde l'accès à ce seul fichier et le réécrit. Un fichier rangé sur le téléphone lui-même est refusé.
- Même contenu chiffré que sur la carte SD, limites de vitesse hors ligne comprises. Une copie par jour au plus s'il y a un nouveau trajet ou une nouvelle charge, sinon une par semaine. Pas d'essai sans réseau. Après un échec : nouvel essai 30 min plus tard, puis toutes les 6 h.
- Après l'écriture, le fichier est relu et comparé. La date affichée est celle de la remise au service, qui l'envoie ensuite lui-même. Résultats au journal du relais.
- Page → Réglages → Sauvegarde : dates de la carte SD et de la copie externe. Pastille « Copie externe en échec » sur l'accueil si l'accès est refusé ou si les échecs durent plus d'un jour ; rien si elle n'est pas configurée.
- Données Radars France facultatives partout : plus d'étape d'installation, plus de pastille ni de texte rouge si elles n'ont jamais été importées. Le rappel des 6 mois reste sur l'accueil pour des données importées, et disparaît de l'installation.
- Appli du relais : carte « Zones de danger » affichée seulement en mode autonome ; sinon, tout se fait dans la page.
- Accès aux fichiers par le système seulement : aucune autorisation ajoutée, aucune déclaration chez Google.
- Test : `CopyTest`.

### v0.12.1 – Écran Relais en cartes repliables, installation plus claire

- Barre du bas : Accueil · GPS · Journaux · Relais · Réglages. L'écran Relais, plus technique, passe en avant-dernier ; le rond Relais de l'accueil y mène toujours.
- Écran Relais : la liaison reste affichée en haut ; Appli, Téléphone relais, Bluetooth moto, Installation et Google Maps se replient, avec l'essentiel lisible carte fermée. Plusieurs cartes peuvent être ouvertes. Tout est replié à chaque arrivée sur l'écran.
- Carte en orange et ouverte d'elle-même en cas de problème : batterie sous 20 %, téléphone à 45 °C ou plus, Wi-Fi faible, étape manquante ou avertissement, moto muette ou refus de la moto, Google Maps absent, mise à jour refusée. Refermée, elle reste orange et ne se rouvre qu'à la visite suivante. Une moto simplement non connectée n'est pas un problème.
- « Mise à jour de l'appli » réunie avec « Appli » : bouton « Mettre à jour l'appli… » ; la carte s'ouvre pour montrer l'avancement.
- Relais hors de portée et aucune copie gardée : le message est dans la carte de la liaison, toujours visible.
- Page d'installation (port 8080) : seulement les étapes du téléphone qui l'ouvre, avec un lien vers celles de l'autre ; étapes complètes pour Android (certificat, page dans Chrome, icône).
- iPhone : « Ouvrir comme app web » ajouté à l'étape de l'icône, « Réglages des certificats » (nom du menu d'Apple), code à saisir seulement si la page le demande. « Sous votre nom » au lieu de « sous ton nom ».
- Assistant, écran des autorisations : aide « Paramètre restreint » pour Android 13 et plus, tant que l'accès aux notifications manque.
- Test : `InstallTest`.

### v0.12.0 – Journaux : calendrier, vue année, détail dans un panneau

- Journaux s'ouvre sur le mois en cours, en calendrier. Chaque jour a deux anneaux : bleu à l'intérieur pour la distance (tour complet : jour le plus long du mois, les autres en proportion), vert à l'extérieur pour la charge (tour complet : 100 % rechargés dans la journée). Point jaune : test de performance. Jours sans mesure grisés. Une charge est placée au jour où elle se termine.
- Trois lignes sous le calendrier : trajets, charges, performances du mois. Toucher un jour les limite à ce jour ; le retoucher revient au mois.
- Toucher une ligne ouvre un panneau : liste, puis détail d'une entrée (directement s'il n'y en a qu'une). Mêmes données qu'avant : carte, météo, énergie, puissance, export GPX, suppression.
- Vue Année : totaux, puis un résumé par mois avec des barres comparées au mois le plus fort. Toucher un mois ouvre son calendrier.
- Menu « … » : export CSV par type et par période (période affichée, tout, dates au choix), un fichier par type ; effacement par type, en deux appuis. Colonnes des fichiers inchangées.
- Limite portée de 500 à 2 000 entrées par type ; alerte dans Journaux à partir de 1 750. Le relais ne relit les trajets que lorsqu'ils changent.
- « Depuis le début » : totaux, portée, consommation, capacité et coûts par mois, dans une carte repliée.
- Accueil : la case du compteur ouvre les trajets du mois du dernier trajet, celle de la charge les charges.
- Mode démo : 14 mois d'historique fictif.

### v0.11.17 – Code d'accès fixe et toujours affiché, écran Relais jamais vide

- Code d'accès à l'appli du relais : créé à la première association, il ne change plus qu'à la dissociation du téléphone. Ressaisir le code d'association, recréer l'icône ou mettre à jour ne le modifie pas. Le code en place avant la mise à jour est conservé.
- Le relais donne ce code au téléphone client à chaque connexion ; la page le garde et l'affiche aussi hors ligne. Avant, la page le calculait avec la clé d'association : un iPhone admis par son partage de connexion sans cette clé affichait « – ».
- Aucun code à afficher : une phrase dit pourquoi (jamais connecté, pas de téléphone associé, démo). Le code n'est pas donné à la page ouverte dans l'appli du relais elle-même.
- Bulle « i » : un téléphone perdu ou vendu connaît toujours le code, le dissocier.
- Code absent du journal et de la sauvegarde ; une restauration ne le remplace pas.
- Écran Relais : la dernière copie ou le squelette s'affiche tout de suite. Avant, rien ne s'affichait jusqu'à la réponse (5 s au plus) si la liaison directe n'était pas encore établie.

### v0.11.16 – Dernière position de la moto, textes du relais dans la langue de la page

- « Où est ma moto ? » : le relais suit la position pendant que vous roulez (moto connectée et alimentation USB), sans attendre la coupure du contact. GPS du téléphone relais s'il est précis à 50 m ou mieux ; à défaut, GPS de la moto si ses coordonnées changent. La coupure du contact ajoute seulement l'heure « Garée le … ».
- Sans GPS (parking souterrain) : la dernière position reste, avec son heure. Si l'arrivée d'un guidage est reconnue et qu'aucune position n'a été reçue depuis une minute, la destination est retenue. Un guidage arrêté en route ne compte pas.
- Le téléphone client retient aussi la destination au moment de l'envoi. Relais hors de portée et position plus ancienne que l'envoi : la page affiche « Destination envoyée le …, arrivée non confirmée ». Arrêter le guidage depuis la page l'efface.
- La page dit toujours d'où vient la position et de quand elle date. Une seule position est gardée, jamais dans le journal ni dans la sauvegarde.
- Textes envoyés par le relais (mode d'énergie, étapes manquantes, avertissements, messages d'erreur, zones de danger, mise à jour) : donnés en français et en anglais, la page affiche les siens. Restent dans la langue de l'appli du relais : quelques messages d'action (zones hors ligne, refus d'une performance, code de secours).
- Oublis traduits dans l'appli du relais : « contact mis », message de superposition, erreur interne, certificat. Un profil déjà installé sur l'iPhone garde sa description en français.

### v0.11.15 – Monnaies, unités, journal du relais en anglais, Android 8

- Réglages → Énergie et coûts : monnaie € / £ / $ / CHF. Prix proposés en euros seulement (tarif réglementé français) ; une autre monnaie vide les prix, à remplir. Sans prix, l'énergie reste mesurée et le coût affiche « – ». Chaque charge garde sa monnaie : pas de conversion, un total par monnaie. En anglais : « Peak / off-peak » au lieu de « HP / HC ».
- Même carte : chaque champ devient une ligne comme les autres réglages (même largeur, même hauteur, même bord droit que les listes).
- Réglages → Affichage (page et appli Android) : « Unités » devient « Distance » (km, km/h ou miles, mph) ; nouvelle liste « Température » (°C ou °F). En miles, l'estimation d'itinéraire et la longueur des zones de danger passent aussi en miles (la consommation l'était déjà, en Wh/mi).
- Journal du relais et messages d'erreur envoyés par le relais : en français ou en anglais, comme l'appli du relais. Les lignes déjà enregistrées ne changent pas. Le contenu brut des notifications Maps (diagnostic) reste tel quel.
- Android 8 minimum (minSdk 26) : avertissement Android 7 et code réservé aux versions plus anciennes retirés. `NavListener.java` et `MapsDecoder.java` inchangés.
- CSV des charges : `cout_eur` devient `cout` (vide sans prix), nouvelle dernière colonne `monnaie`.

### v0.11.14 – Nettoyage des styles de la page, aucun changement visible

- Les styles écrits au cas par cas dans le HTML et le script deviennent des classes ; restent seulement les valeurs calculées (couleur du mode, largeur d'une barre, position sur la carte).
- Échelle nommée en tête de feuille : `--t…` (tailles de texte), `--r…` (arrondis), `--s…` (espaces), valeurs inchangées. Règles en double fusionnées, règles sans emploi supprimées.
- `qa/page_css.py`, bloquant : style écrit au cas par cas, valeur hors échelle ou règle sans emploi arrêtent la construction.
- Comparaison avec la 0.11.13 : images au pixel près et style calculé de chaque élément, y compris cachés.

### v0.11.13 – Listes alignées, mise à jour de la page

- Réglages à choix multiple : une seule présentation (`.dsp` dans la page, `Ui.choice` dans l'appli), listes de même largeur alignées à droite. Page : Affichage, longueur des zones, répétition du guidage, pictogramme de test (plus large), tarif. Appli Android : langue, thème, unités, taille, délai d'arrêt automatique. Règle : une liste pour un réglage, des boutons pour changer de vue ou lancer une action.
- « Mettre à jour » (accueil et onglet Relais) quand la version de la page diffère de celle du relais : recharge la page, garde association et réglages ; masqué hors ligne, en démo, pendant un guidage ou une mesure. Si la version n'a pas changé après l'appui : conseil de fermer puis rouvrir.
- Zone de l'heure (page ouverte depuis l'icône, iOS 26) : bande opaque fixe de 12 px en haut de la page, `env(safe-area-inset-top)` y valant 0 ; iOS peint alors la zone de sa couleur au lieu de flouter le contenu.

### v0.11.12 – Consommation, codes défaut, affichage

- Journaux → Trajets : la consommation dit d'où elle vient. « 71 Wh/km · mesurée » = (énergie consommée − récupérée) ÷ distance, à partir de 50 km/h de moyenne arrêts compris et si au moins 90 % du trajet a été relevé ; sinon « ≈ 53 Wh/km · d'après le % ». Durée relevée enregistrée en fin de ligne du trajet ; absente des trajets plus anciens, qui restent estimés. Pendant un guidage, un seul relevé par minute : toujours estimé, et le détail affiche « Relevé pendant N % du trajet ». Énergies avec deux décimales. Portée et batterie à l'arrivée : toujours d'après le %.
- Réglages → Diagnostic → « Codes défaut de la moto » : lecture sur appui seulement (trame 12 vide, 3 essais au plus), rien n'est écrit ni effacé sur la moto ; dernière lecture gardée ; réponse brute au journal du relais. Textes reformulés d'après le manuel Zero SR, SR/F, SR/S 2022. Format de la trame d'après ZeroLogs, pas encore vérifié sur la moto. API : `/api/faults` (GET : dernière lecture ; POST : nouvelle lecture).
- Réglages → Affichage : six listes déroulantes, actives hors ligne. Tailles Normale (100 %), Grande (115 %), Très grande (130 %) ; anciens choix : 85 → 100, 150 et 175 → 130. Même choix dans l'appli Android.
- Zoom de page du navigateur différent de 100 % : signalé dans Affichage avec le chemin pour le corriger (remplace la ligne de diagnostic).
- Barre du bas : les cinq onglets tiennent à toutes les tailles, de 375 à 440 points de large. Zone de l'heure : fond plein, le titre ne passe plus dessous.

### v0.11.11 – Départ, météo et batterie de l'itinéraire

- Écran GPS, sous la carte : météo du trajet en ligne colorée qui reste affichée (vert sec, orange pluie, gris indisponible), au lieu du bandeau effacé après 6 s. Une seule demande de 8 h de prévisions à Open-Meteo, sur 5 points du trajet, chacun à son heure de passage.
- Pluie : « Partir à …, au sec » si un départ d'ici 3 h évite la pluie sur tout le trajet ; pluie au départ sans fin d'ici 3 h : « Pluie pendant encore au moins 3 h ».
- « Décaler le départ » : roue de « Maintenant » à + 3 h, par 15 min ; météo et heure d'arrivée recalculées sans nouvel appel. « Envoyer vers la moto » lance toujours le guidage tout de suite. Durée sans trafic (OpenStreetMap), la même à toute heure.
- Option « Batterie à l'arrivée » (Réglages → Moto → Itinéraire, décochée par défaut ; réglage `arrBatt`) : % actuel et portée estimée ; « Recharge nécessaire » sous 0 % ; « Pas encore estimable » sans trajet exploitable ; batterie datée si le relais est hors de portée.
- Bulles « i » : « Pluie sur le trajet » mise à jour ; « Trajets et charges » déplacée dans Journaux (sa carte des Réglages était masquée).

### v0.11.10 – Fin de charge, remaniement

- Fin de charge sans débranchement : lien moto et alimentation USB du relais coupés pendant une charge (la moto a arrêté la charge en restant branchée), la charge est close tout de suite si la charge cible est atteinte depuis 1 min au moins, sinon après 1 min de coupure (une coupure brève ne clôt rien). Débrancher demande le contact : ce cas reste lu sur la moto.
- Heure de fin et durée : arrêtées à la dernière trame « en charge », jamais à l'heure d'une reconnexion tardive (contact mis des heures après). Exemple du 21/12 : 107 min au lieu de 150.
- Une recharge après la clôture (charge programmée) ouvre une nouvelle charge.
- Remaniement sans changement visible : plus aucune logique dupliquée (page : stockage, réglages, envois de fichier, partage, délais d'appel, distances, heures, écrans, boutons segmentés ; relais : distances `Geo`, hexadécimal `Hex`, JSON, HTTP, écrans Android `RelayActivity`, lectures moto). Distances de la page et du relais : même calcul. Les cases de réglage reviennent toutes à leur état si le relais ne répond pas.
- Contrôle qualité : doublons bloquants (PMD CPD 40 jetons sur le Java, jscpd 25 jetons sur la page) ; référence 1 634 alertes (1 687 en 0.11.9).

### v0.11.9 – Code de secours

- Réglages → Diagnostic → « Code de secours » : choisi une seule fois depuis la page connectée, puis jamais modifiable ; 6 à 8 chiffres, refusés : un seul chiffre répété, suite entière qui monte ou descend. Gardé sur le relais sous forme d'empreinte salée (PBKDF2), jamais en clair ni sur l'iPhone.
- Écran verrouillé de l'appli du relais : accepte le code d'accès ou le code de secours ; après 5 codes faux, attente de 30 s doublée à chaque série.
- Juste après le choix : « Enregistrer le code et le mot de passe de sauvegarde » (menu Partager) ; ensuite, seul le mot de passe de sauvegarde.
- Démo : plus de faux code d'accès (« – »).

### v0.11.8 – Démo, squelettes, mise à jour

- Mode démo : plus aucune écriture dans le stockage du téléphone (seul l'interrupteur du mode démo écrit) ; avant, ouvrir les Journaux en démo remplaçait la copie du vrai journal par celle de la démo.
- Squelettes de chargement (barres grises animées) quand rien n'est encore connu, ni en direct ni en copie : écran Relais, version de la mise à jour, Journaux, Sauvegarde, Énergie (prix), Limites hors ligne, Accueil au premier lancement. Hors ligne sans copie : « Relais hors de portée : aucune copie sur ce téléphone ».
- Mise à jour depuis la page : bouton « Renvoyer le fichier » dans l'état « Confirmez sur l'écran du relais » ; sans réponse d'Android en 3 min, l'état passe en échec (« Pas de réponse d'Android sur le relais : renvoyez le fichier »).

### v0.11.7 – Éclair, installation, météo, trajets guidés

- Accueil, moto en charge : l'éclair part du zéro et s'allonge jusqu'au niveau de charge, queue plus fine (8 morceaux, 0,8 à 4 px), crépitement 14 fois par seconde ; dilatation de la barre à sa pointe.
- Installation : « Accès aux données d'utilisation » facultative (hors du total et des « Manque ») ; 8/8 sur Android 14.
- Météo par trajet (Open-Meteo, toutes les 15 min) : pluie (sec / faible ≤ 2,5 mm/h / modérée ≤ 7,5 / forte, cumul en mm), vent moyen et direction, vent sur le trajet (de face, de dos, de côté sous 5 km/h) d'après le cap suivi ; aucune position gardée. Colonnes CSV pluie_mm, pluie_max_mm_h, vent_kmh, vent_dir_deg, vent_face_kmh.
- Trajets guidés : durée prévue par Maps à la première notification, distance, durée réelle jusqu'à l'arrivée (ou fin du guidage, « arrivée non détectée ») ; gardés dans le journal (champ guided de /api/journal) et notés dans le journal du relais. Rien d'affiché.

### v0.11.6

Version de test de la mise à jour depuis la page (à installer depuis la page sur une 0.11.5) ; seul le numéro change.

### v0.11.5

Correctif, mise à jour depuis la page : le sélecteur de fichier n'est plus filtré (Safari sur iPhone grisait les .apk) ; la page refuse toujours un fichier qui ne finit pas par .apk.

### v0.11.4

Version de test de la mise à jour depuis la page ; aucun autre changement que le numéro de version.

### v0.11.3 – Mise à jour de l'appli depuis la page

- Onglet Relais → « Mise à jour de l'appli » : fichier APK choisi sur le téléphone client, envoyé au relais avec progression (annulable).
- Conditions : moto non connectée ou pas prête à rouler, sans guidage ni mesure de performance en cours ; sinon refus avant envoi.
- Contrôles sur le relais : même paquet, même signature, version supérieure ; sinon refus avec la raison, rien n'est installé.
- Installation par le système (PackageInstaller) : confirmation toujours demandée sur l'écran du relais ; la première fois, Android demande « Autoriser depuis cette source ». Le relais redémarre seul après la mise à jour (MY_PACKAGE_REPLACED) ; la page signale la nouvelle version.
- Autorisation ajoutée : REQUEST_INSTALL_PACKAGES.

### v0.11.2 – Icône, animations, carte des trajets

- Icône de l'appli et de la page : selle arrondie, éclair en vert dégradé.
- Accueil, moto en charge : un éclair parcourt l'anneau jusqu'au niveau de charge et dilate la barre à son passage (remplace le reflet blanc) ; arrêté hors ligne et si « réduire les animations » est activé.
- Damier et GPS : vert si disponible, vert pulsé en cours (mesure, guidage), gris atténué si impossible (hors ligne ; GPS aussi pendant une mesure). Relais : vert ou rouge, inchangé.
- Journaux → Trajets, détail ouvert d'un trajet avec trace : carte 180 px, tracé coloré selon la vitesse (vert ≤ 50 km/h, orange 50 à 90, rouge au-delà), départ et arrivée, légende. Trace lue sur le relais à l'ouverture, gardée en mémoire seulement ; hors ligne : « Carte disponible quand le relais est à portée ».
- Démo : moto en charge, trajet fictif Bordeaux centre → Pessac centre avec trace (export GPX possible), charge complète, trace GPS activée.

### v0.11.1 – Hors ligne, métriques des trajets et des charges

- Hors ligne : réglages d'affichage (thème, taille, langue) modifiables ; sauvegarde (mot de passe compris) et prix de l'énergie gardés en copie datée ; liaison moto « Inconnue (relais hors de portée) » ; appels au relais coupés quand il est hors de portée (5 s maximum sinon).
- Journaux : un seul détail ouvert à la fois (trajets et charges).
- Trajet (depuis la 0.11.1) : énergie consommée, énergie récupérée (part en %), puissance max (kW), couple max (N·m), lus dans la trame live 22 ; « non enregistrées » pour les trajets plus anciens.
- Charge : détail ouvrable avec puissance moyenne · max, énergie par %, durée jusqu'à 80 % · 80 → 100 %, température extérieure, prix appliqués (déplacés du résumé).
- Essais de performance : % de batterie au départ.
- Réglages → Moto → Trajets : « Enregistrer les trajets » (activé par défaut) ; « Enregistrer la trace GPS » (désactivé par défaut, grisé si les trajets sont coupés). Trajets coupés : Journaux → Trajets propose « Enregistrer ce trajet » (contact mis). Trace exportable en GPX depuis le détail du trajet.
- Exports CSV : nouvelles colonnes (kwh_consommes, kwh_recuperes, puissance_max_kw, couple_max_nm ; puissance_max_w, duree_80_min, temp_ext_C ; batterie_depart_pct).
- Relais : « Écran toujours allumé » demandé seulement avant Android 14 ; mesure des capteurs faite avant la 0.11.0 ou sans GPS signalée « À refaire ».

### v0.11.0 – Mesure de performance, départ arrêté

- Accueil : bouton damier en haut à droite de l'anneau (gris = désactivée, vert = en cours) ; inactif et raison au toucher si la mesure des capteurs n'a pas été faite (ou faite avant la 0.11.0), si le GPS met plus de 2 s entre deux positions, pendant un guidage ou moto non connectée.
- Page « Performance » (« ← Accueil ») : type de test (départ arrêté 0-50 et 0-100 km/h, ou 0-30 et 0-60 mph ; les autres pour la 0.11.1), fin après 1, 3, 5 ou 10 essais ou après 5, 10 ou 20 min ; confirmation de sécurité à chaque démarrage ; pendant la mesure : essai, résultats, texte du tableau de bord, « Arrêter la mesure ».
- Relais : calibrage 3 s à l'arrêt (pesanteur), départ détecté par l'accéléromètre (axe avant = direction de la première accélération), vitesse par l'accéléromètre recalée à chaque position GPS, passages des seuils interpolés ; faux départ (choc, moto poussée) non compté ; réarmement à l'arrêt.
- Tableau de bord comme le guidage : « Restez arrêté 3 s / Calibrage en cours », « Départ arrêté / Prêt · essai 1/3 », « Mesure en cours », résultats, « Arrêtez-vous / pour l'essai 2/3 », fin « Meilleur 0-100 / 6,1 s · moy. 6,3 s » 30 s (picto « Arrivée ») ; distances à 0, heure d'arrivée 00:00. Guidage refusé pendant une mesure ; mesure arrêtée si un guidage démarre.
- Journaux → Performances : meilleurs temps, un essai par carte (temps, vitesse max, accélération max en G, mode, température), export CSV, effacement.
- Mesure des capteurs : plus long intervalle GPS gardé et envoyé à la page (à refaire une fois).
- Hors ligne : carte de charge d'après un état ancien sans heure de fin estimée (« Charge (dernier état connu) », date de l'état) ; ✕ des trajets inactif hors ligne.
- Version affichée par le relais corrigée (restée à 0.10.5 en 0.10.6).

### v0.10.6 – Hors ligne

- Écran Relais : état et âge de la dernière réponse mis à jour pendant une coupure, même règle des 15 s que l'accueil ; plus de bandeau « Relais injoignable » toutes les 5 s ; plus d'interrogation du relais hors ligne.
- WebSocket rouvert dès que le relais répond de nouveau (il restait fermé après 3 échecs jusqu'au rechargement).
- Hors ligne : bandeau « Dernier contact avec le relais le … » ; la ligne « Dernières valeurs connues » donne la date des valeurs de la moto, sur deux lignes dans l'anneau.
- Délai de 5 s sur les journaux, le journal du relais et l'écran Relais ; copie des journaux affichée tout de suite.
- Page de secours (relais sans réponse, aucune copie) lisible sur fond sombre, avec « Réessayer » (avant : texte clair sur fond blanc).
- Modes, mode actif, modes d'usine et compteur d'énergie gardés quand le relais ne les connaît pas encore (redémarrage sans moto).
- Copies datées sur le téléphone : journal du relais (à la connexion, toutes les 5 min, à chaque affichage ; export possible hors ligne), écran Relais, liste des zones.

### v0.10.5 – Cohérence des écrans

- Nom « Zero Gen3 Relay » partout (« Zero Gen3 Relay Standalone » en mode autonome) : en-tête, onglet, raccourci iPhone, écran du code.
- Barre du bas à 5 boutons : Accueil · Relais · GPS · Journaux · Réglages ; « Admin » devient « Réglages » ; boutons « ← Accueil » / « ← Admin » supprimés ; rubrique Journaux retirée des Réglages (6 rubriques).
- Style : icônes et boutons en gris partout (couleurs du mode seulement sur l'accueil) ; actions en gris clair à contour fin ; choix sélectionné à contour foncé ; actions risquées (Effacer, Annuler, Arrêter le guidage, ✕) en rouge ; vert réservé aux interrupteurs ; loupe à la place de « Chercher ».
- Journaux : libellés du résumé (« km par % de batterie », « Wh/km estimé (batterie) », « Wh/km mesuré (compteur) », nombre de trajets), chevron d'ouverture sur chaque trajet et sur la capacité, vitesse max et mode sur deux lignes, « Selon les charges » / « Selon le compteur moto », prix des charges avec virgule.
- Relais : « Téléphone associé : le … ».

### v0.10.4 – Barre du bas, trajets détaillés, batterie

- Barre du bas sur tous les écrans (Accueil · Relais · GPS · Réglages), « … » du haut supprimé ; haut de l'écran 16 px plus bas sous la Dynamic Island ou l'encoche.
- Trajets : suppression (✕, second appui pour confirmer, `POST /api/journal/trip/delete start=…`) ; détail sur appui : vitesse maximale, mode et changements, kilométrage moto, temps en mouvement et à l'arrêt, moyenne en roulant, températures au départ et à l'arrivée. Ligne du journal prolongée (anciennes lignes toujours lues).
- Compteur d'énergie de la moto (octets 4-5 de la trame Live, `energyKwh` dans l'état) : consommation depuis la mise en service ; capacité d'après le compteur (somme des kWh ÷ somme des % des trajets, marge ±1 kWh et ±0,82 × √n %), affichée dans Charges sur appui avec la capacité mesurée sur les charges. Calculs de portée et de Wh/km inchangés.
- Exports CSV et noms de fichiers exportés en heure locale (plus en UTC).

### v0.10.3 – Étape « Capteurs »

- Nouvelle étape facultative dans l'assistant (page Autorisations, après Localisation) et dans la carte Installation des Réglages : « Mesurer » lance la mesure de la fréquence du GPS seul (10 s à partir de la première position, attendue 60 s au plus), puis de l'accéléromètre et du gyroscope (5 s chacun, rythme le plus rapide, fréquence maximale annoncée par le capteur). Refusée pendant un guidage, arrêtée au-delà de 5 km/h. Résultat court gardé (« Mesuré le 14/12/2026 : GPS 1,0 Hz · accéléromètre 200 Hz · gyroscope 200 Hz »), détail dans le journal (intervalles, précision, satellites ; sans coordonnées). Rien côté page.

### v0.10.2 – WebSocket complet, avancement Geofabrik

- Toutes les requêtes de la page passent par le WebSocket (`{i, p, f}` → `{i, s, b}`), traitées par le même routeur que le HTTP, accès vérifié à chaque requête ; délai 15 s au plus ; 2 requêtes en parallèle, 16 en attente, sans bloquer l'état poussé. HTTP seulement pour les fichiers (Geofabrik, sauvegarde, radars) et en secours quand le WebSocket est fermé.
- Poussés sans demande : état ; écran Relais quand il est ouvert ; zones quand Admin est ouvert (`{"w":"relay,zones"}`). Messages du relais : `{"k":"state"|"relay"|"zones","b":…}`.
- Avancement Geofabrik dans l'état (`gf`) : pastille verte sur l'accueil (« Zones : téléchargement », « envoi », « lecture 1/2 », « lecture 2/2 », sans pourcentage), un appui ouvre Admin → Zones ; bandeau du résultat à la fin, où que l'on soit dans la page.

### v0.10.1 – Dates unifiées, bandeau

- Dates au même format partout (page et relais) : français et anglais UK 13/12/2026 (« à 14:20 » / « at 14:20 »), anglais US 12/13/2026 (« at 2:20 PM »), mois « décembre 2026 » / « December 2026 ». Le format UK ou US suit la langue du téléphone ; English choisi sur un téléphone en français : format UK. Journal du relais en français, dates au même format. Noms de fichiers inchangés (2026-12-13).
- Bandeau de notification 16 px plus bas (hors de la partie floue de l'iPhone) ; info et réussite affichées 6 s.

### v0.10.0 – WebSocket, liaison sans clignotement, dernières valeurs connues

- WebSocket de l'état (`/api/ws`, ports 8443 et 8080) : une seule connexion ouverte, état poussé par le relais dès qu'il change (vérifié chaque seconde, renvoyé au moins toutes les 10 s) ; plus de demande toutes les 2 s. Commandes inchangées (HTTP). Accès : mêmes règles que l'API ; jeton dans le premier message (Safari n'envoie pas d'en-tête sur un WebSocket), fermeture 4401 s'il est faux, 5 s pour l'envoyer. Repli automatique sur les demandes toutes les 2 s si le WebSocket échoue 3 fois.
- Liaison sans clignotement : une coupure de moins de 15 s ne change rien à l'écran (ni « Hors ligne », ni pastille, ni « Perdu », ni « Moto : ? ») ; au-delà, « Hors ligne » et la pastille « Relais hors de portée ». Au retour dans l'app ou à l'ouverture de la page, le dernier état connu s'affiche tout de suite, puis la page se reconnecte en silence.
- Dernières valeurs connues : quand le relais ne connaît pas encore la moto (après un redémarrage), batterie, objectif, compteur, dernier trajet et portée gardent leurs dernières valeurs, avec « Dernières valeurs connues : 13/12/2026 à 14:20 ». Le dernier état gardé sur le téléphone n'est plus écrasé par des valeurs inconnues.
- Essais de connexion à la moto (erreur 133…) : rien ne change sur l'accueil (état « Non connectée » stable) ; seul le texte de liaison d'Admin → Moto suit les essais.

### v0.9.38 – Écran Geofabrik simplifié

- Un seul écran : champ « Lien du fichier .osm.pbf » (avec « Ouvrir Geofabrik ↗ » pour copier l'adresse) puis « Télécharger » ; ou « Choisir un fichier ». Encadré « Sans forfait : en Wi-Fi, ouvrez Geofabrik, téléchargez le fichier sur ce téléphone, puis « Choisir un fichier ». L'envoi au relais est local. » Une seule barre de progression, puis le traitement sur le relais.
- Lien vérifié sur la page et par le relais : https://download.geofabrik.de/…osm.pbf seulement (fichiers datés acceptés) ; nom de la zone lu dans le fichier.
- Retiré : recherche automatique de la région (index Geofabrik) et refus relais sur batterie, remplacé par l'information « Relais sur batterie : le traitement consommera de la batterie. »

### v0.9.37 – Limites hors ligne depuis Geofabrik

- Admin → Moto → Limites hors ligne → « Ajouter une zone » : choix de la source avec mises en garde. Geofabrik (« Fiable » : région entière, plusieurs centaines de Mo, traitement long sur le relais, relais alimenté, données mises à jour chaque jour) ou Overpass (« Peu fiable » : un département, quelques Mo, serveurs souvent en panne ; écran de choix inchangé).
- Geofabrik, deux façons : le relais télécharge la région (index Geofabrik gardé 30 jours, plus petite région contenant la position, taille affichée avant ; mise en garde « forfait mobile » selon le téléphone client choisi à l'installation) ; ou envoi d'un fichier .osm.pbf choisi sur le téléphone client (lien « Ouvrir Geofabrik », transfert local par le partage de connexion, barre de progression, annulable).
- Relais : réception au fil de l'eau sur le disque (route `/api/zones/gf/upload`, jamais en mémoire, 4 Go au plus, place libre vérifiée, code d'accès vérifié avant lecture) ; adresses de téléchargement limitées à download.geofabrik.de ; lecture du fichier en deux passages (voies routières avec limite chiffrée, puis seulement leurs points), environ 70 Mo de mémoire ; gros fichier supprimé ensuite ; un seul travail à la fois ; refus relais sur batterie.
- Mesure sur l'extrait Aquitaine (298 Mo) : 70 584 tronçons, identique à osmium ; 5 à 6 s ici, durée sur le XCover à mesurer ; fichier de zone 4,4 Mo. Nom de la région lu dans le fichier (adresse de mise à jour Geofabrik), date de la zone = date des données.
- Liste des zones : source (Geofabrik / Overpass), « données du » pour Geofabrik ; ↻ d'une zone Geofabrik rouvre l'écran Geofabrik. Fin de traitement : bandeau réussite ou échec, même hors de l'écran.
- Textes : « iPhone » écrit en dur remplacé par « ce téléphone » sur la page et « téléphone client » sur les écrans Android et dans le journal, hors parcours iPhone de l'assistant.
- Journal : « (éviter : péages, autoroutes) » corrigé.

### v0.9.36 – Correctif limites hors ligne

- Lecture des réponses Overpass corrigée : le JSON indenté renvoyé par les serveurs (retours à la ligne avant « , », « } », « ] ») était refusé (« JSON : « , » ou « } » attendu »). Depuis la 0.9.33, ni la proposition de zones ni le téléchargement d'une zone ne pouvaient aboutir avec une vraie réponse ; les tests utilisaient du JSON compact. Tests ajoutés avec des réponses indentées (zones, tronçons, Nominatim).
- « Zone autour de moi » en échec : bandeau court « Overpass indisponible : réessayez plus tard (détail dans le journal du relais) » ; détail serveur par serveur dans le journal (« Zones autour de moi : échec Overpass (…) »), sans coordonnées.

### v0.9.35 – Recherche d'adresse, bandeau de retour, cohérence page et écrans Android

- Recherche d'adresse : à moins de 100 km de la position, de la plus proche à la plus lointaine, distance affichée (« à 6 km »), 5 adresses au plus, sans restriction de pays. Ligne sous le champ : nombre d'adresses, rayon, source (« 3 adresses à moins de 100 km · Google »).
- Rien à moins de 100 km : bandeau « Rien à moins de 100 km. Ajoutez le code postal (et le pays si besoin), puis relancez la recherche. » ; la recherche suivante (même bouton) est sans limite. Retour à 100 km dès qu'une adresse est choisie ou que le champ est vidé. Position inconnue : recherche sans limite directement.
- Relais : Geocoder d'Android (Google) puis Nominatim, 8 s au plus chacun (/api/geocode : `wide`, réponse `{source, nearKm, items[{label, lat, lon, km}]}`, adresse de 200 caractères au plus). Relais hors de portée : Nominatim depuis l'iPhone, autour de sa position (`viewbox` + `bounded=1`). Pas de recherche pendant la saisie (règles Nominatim).
- Bandeau de retour en haut de l'écran, sous l'encoche, un seul à la fois, 4 tons : info et réussite partent après 6 s ; avertissement et erreur restent jusqu'à ✕ ou l'action suivante. Utilisé pour tous les messages de retour (recherche, pluie sur le trajet, arrêt du guidage, zones, radars, sauvegarde, tarif, capture, code d'accès, réglage refusé) et pour les événements (envoi abandonné après 15 min). Les états permanents (liaison moto, limite, GPS, suivi de l'envoi) restent dans la page.
- Réglage refusé par le relais (ou relais injoignable) : bandeau d'erreur « Non enregistré : … » au lieu d'un échec silencieux.
- Les deux `confirm()` (effacer le journal, effacer la capture), non affichés par la vue web de l'appli relais, deviennent un second appui dans les 5 s, comme « Arrêter le guidage ».
- Page : 13 textes longs passent dans des bulles « i » ; « Zones de danger » devient un interrupteur ; tutoiement remplacé par le vouvoiement.
- Écrans Android : même bandeau à la place des messages éphémères (toasts) des réglages et de la restauration ; « Luminosité minimale » et « Ancienne page HTTP » deviennent des interrupteurs ; bulles « i » sur les cartes Moto, Affichage, Accès, Téléphone associé, Zones de danger, Arrêt automatique et Sauvegarde. L'assistant d'installation et la liste de préparation gardent leurs explications visibles. Le message affiché avant d'ouvrir les réglages Android (options de développement) reste un toast, seul message visible par-dessus une autre appli.
- Téléphone associé : texte corrigé (saisir le code sur le nouveau téléphone suffit, depuis la 0.9.32).

### v0.9.34 – Page iPhone allégée

- Toutes les cases de réglage deviennent des interrupteurs (vert = activé), placés en bout de ligne ; les cases de sélection (zones à télécharger) restent des cases.
- Admin → Moto réorganisé : Liaison moto (prise et protocole sur une ligne), « Sur le tableau de bord » (limite de vitesse et son état, vitesse GPS), Limites hors ligne (nom, taille, date ; tronçons et mention OpenStreetMap dans la bulle), Journal détaillé des limites à part, Météo.
- Les textes longs passent dans des bulles « i » (bouton rond, zone tactile élargie), fermées par défaut.

### v0.9.33 – Limites de vitesse hors ligne

- Admin → Moto → « Limites de vitesse hors ligne » : « Zone autour de moi » demande à Overpass les zones administratives codées (ISO 3166-2) qui contiennent la position de l'iPhone (sinon celle du relais), puis les subdivisions de la région ; cases à cocher, la zone actuelle pré-cochée. Fonctionne hors de France si les contours OSM sont codés.
- Le relais télécharge chaque zone cochée, une à la fois (routes carrossables avec une limite chiffrée, `out tags geom`), lit la réponse au fil de l'eau et écrit un fichier compact par zone (`limits/FR-33.zgl`, index par cases de 0,01°). Échec : ancienne version gardée, 3 essais automatiques toutes les 30 min relais alimenté, bouton « Réessayer ». Liste : nom, code, tronçons, taille, date, ↻ (mettre à jour), ✕ (supprimer). Zones incluses dans la sauvegarde.
- Recherche : tronçon le plus proche à 30 m ou moins dans les zones ; sans limite à cet endroit ou hors zone, Overpass en secours. Aucune limite déduite.
- Tableau de bord : le tiret long « – », non affiché par la moto, devient « - » (« Limit. : - km/h », « GPS - »).
- Journal : source de la limite (« Limite de vitesse : 50 km/h (zone hors ligne) »), une ligne par import (tronçons, taille, durée, serveur) ou échec ; aucune coordonnée.
- Mesures sur l'extrait Geofabrik du 11/12/2026 : Aquitaine 70 604 tronçons avec limite (17 % des km de routes carrossables ; autoroutes 99 %, routes principales 66 %, rues 22 %) ; recherche identique à une recherche exhaustive sur 600 points.

### v0.9.32 – Accès de l'iPhone simplifié

- Relais sur le partage de connexion de l'iPhone (adresse en 172.20.10.x) : l'iPhone, toujours à l'adresse 172.20.10.1 sur son propre partage, est admis sans code ni jeton (icône, Safari, navigation privée). Les autres appareils du partage gardent le code.
- Un nouveau code juste remplace l'ancienne association au lieu d'être refusé (« déjà associé » supprimé) ; l'ancien jeton devient invalide. Protections inchangées (délai après 5 échecs, blocage 15 min après 20).
- La page essaie le relais même sans jeton et ne demande le code que si le relais le réclame.
- Journal : adresse de l'iPhone à la première requête (« accès sans code » ou « accès par jeton »). Verrou de l'appli sur le relais inchangé : code demandé si l'iPhone n'a rien envoyé depuis 60 s.

### v0.9.31 – Arrivée, vitesse GPS, moto muette, capture

- Arrivée : position GPS du relais (précise à 25 m, de moins de 5 s) à 50 m ou moins de la destination envoyée par l'iPhone ; sans position précise ou sans destination connue, Maps à 50 m ou moins. Tableau de bord : pictogramme 44, « Vous êtes arrivé » et la destination, 30 s, puis plus de trame jusqu'à la fin du guidage Maps ou une nouvelle destination. Journal : « Guidage : arrivée (GPS 35 m, précision 12 m) » ou « (Maps 40 m) ».
- Admin → Moto : case « Vitesse GPS sur le tableau de bord » (décochée par défaut) : « Limit. 50 · GPS 47 » (« Lim. » au-delà de 19 caractères), vitesse seule « GPS : 47 km/h », « – » sans position précise à 25 m ; mise à jour toutes les 2 s au plus, si l'écart dépasse 1 km/h.
- Moto muette pendant le guidage : une réponse de la moto compte comme un crédit rendu ; alerte seulement si 2 trames d'affilée n'ont ni crédit ni réponse en 5 s (trajet du 12/12 : 8 fausses alertes avec les crédits seuls).
- Capture des octets inconnus : moto lue toutes les 5 s pendant la capture, guidage compris (sinon 1 fois par minute en guidage) ; octets 58 à 65 et 70 de l'état (texte lisible) plus enregistrés.

### v0.9.30 – Tuiles de carte gardées sur l'iPhone

- Service worker : chaque tuile affichée (OSM standard, OSM France HOT, OpenTopoMap) est gardée dans un cache à part (`zgr-tiles`, conservé d'une version à l'autre), réutilisée 7 jours sans nouvelle demande, puis redemandée ; réseau absent, la copie plus ancienne est affichée.
- 1 500 tuiles au plus, les plus anciennes effacées. Jamais de préchargement ni de téléchargement de zone (règles d'usage d'OSM et d'openmaps.fr).
- Serveur qui ne répond pas en CORS : ses tuiles sont servies normalement et non gardées pendant la session.

### v0.9.29 – Destinations récentes hors ligne

- Écran GPS : la copie des destinations récentes gardée par l'iPhone s'affiche tout de suite, puis la liste du relais la remplace s'il répond en 3 s ; relais hors de portée, la copie reste affichée (auparavant rien si l'écran était ouvert avant le passage hors ligne).
- Hors ligne, une destination récente part en envoi en attente (15 min) comme une adresse cherchée ; ✕ (effacer) reste grisé.

### v0.9.28 – Pluie sur le trajet

- Écran GPS de l'iPhone : une ligne sous le tracé, avant l'envoi. Il pleut au départ : heure de fin prévue (« partir après pour rouler au sec ») ou « pas de fin prévue avant au moins 6 h ». Il ne pleut pas : « pas de pluie prévue avant l'arrivée », ou heure et endroit de la pluie prévue (début, mi-parcours, fin de trajet, arrivée).
- Une requête Open-Meteo par tracé, faite par l'iPhone : 5 points (départ, quart, moitié, trois quarts, arrivée) à leur heure de passage estimée, pas de 15 min sur 6 h (modèle AROME de Météo-France). Pluie = valeur supérieure à 0. Pas de réponse : « Météo indisponible », l'envoi n'est pas bloqué.
- Admin → Moto → Météo : case « Pluie sur le trajet », activée par défaut, enregistrée sur le relais (sauvegarde comprise).

### v0.9.27 – Limite de vitesse : serveurs et journal

- Overpass : overpass-api.de en premier, overpass.private.coffee en secours (en panne par moments le 10 et le 11/12) ; en-tête `Accept: */*` ajouté (overpass-api.de répond 406 à certains clients).
- Journal : une ligne à chaque changement d'état de la limite (valeur, pas de limite renseignée, attente de position après 60 s, suspendue sur batterie) ; les échecs restent journalisés au premier de la série.
- Admin → Moto : case « Journal détaillé (chaque requête) » : serveurs essayés avec leur résultat et leur durée, nombre de voies, limite ; chaque échec. Jamais de coordonnées.
- Build : la page iPhone est régénérée à chaque build, son numéro de version suit celui du relais.

### v0.9.26 – Position à l'arrêt, Bluetooth au contact

- Position du téléphone : plus de distance minimale (position toutes les 3 s, même immobile) ; au démarrage, reprise de la dernière position connue de moins de 20 s ; une position plus ancienne que celle en place est ignorée.
- Journal : première position gardée (source, précision) et premier refus de chaque source (précision trop faible ou inconnue).
- Bluetooth : à la mise du contact, le compteur d'erreurs 133 de la veille repart à zéro (plus de relance du Bluetooth 5 s après le contact).

### v0.9.25 – Limite inconnue affichée

- Option « Limite de vitesse sur le tableau de bord » cochée et aucune valeur (serveurs en panne, position en attente, route sans limite renseignée, recherche en cours, relais sur batterie) : le tableau de bord affiche « Limit. : – km/h » (« Limit: – mph » en anglais) au lieu de rien. Option décochée : pas de ligne.

### v0.9.24 – Limite de vitesse : position et réponses serveur

- Constat (journal 0.9.23) : un serveur Overpass a répondu « OK » avec un message d'erreur XML au lieu de JSON ; pas de passage au serveur de secours. Ensuite « En attente du GPS » en intérieur (puce GPS seule), alors que Google Maps avait une position.
- Overpass : une réponse qui n'est pas du JSON compte comme un échec, serveur suivant. Le journal et la ligne d'état citent chaque serveur et le début de son message (ex. « Error: runtime error: Query timed out… »). Si le secours répond, le journal donne aussi le motif du premier.
- Position du relais : puce GPS, position réseau (Wi-Fi, antennes) et source passive (positions demandées par les autres applis, dont Google Maps) ; la plus récente précise à 50 m ou mieux. Ligne d'état : « position : GPS / réseau / via Google Maps / moto ».

### v0.9.23 – Limite de vitesse fiabilisée

- Serveurs Overpass : overpass.private.coffee en premier (sans limite de requêtes), overpass-api.de en secours (réservé à la communauté OSM), pour la limite de vitesse et les zones de danger. Le journal indique le serveur qui a répondu.
- Limite gardée à l'arrêt : tant que le téléphone reste à moins de 150 m du lieu de la dernière recherche réussie (avant : effacée au bout de 90 s sans 150 m parcourus).
- Admin → Moto : ligne d'état avec pastille. Limite actuelle (vert, serveur et âge), recherche suspendue relais sur batterie (gris), en attente du GPS (orange), serveurs injoignables avec la cause et le délai du nouvel essai (rouge), pas de limite renseignée pour la route (gris), recherche en cours (gris). /api/state : limStatus, limServer, limAgeS, limError, limRetryS.
- Test unitaire SpeedLimitsTest (20 contrôles).

### v0.9.22 – Teinte de la carte

- Admin → Affichage (iPhone), sous « Fond de carte » : « Teinte de la carte » Auto (défaut, suit le thème de la page), Clair (rendu d'origine) ou Sombre (couleurs inversées, teintes rétablies, assombri de 15 %). Pour Standard et Humanitaire ; ligne masquée en Relief.
- Le filtre ne touche que les images de carte (pas le tracé, les points ni la mention de source). Carte affichée redessinée au changement de teinte ou de thème, y compris thème Auto quand l'iPhone change de mode.

### v0.9.21 – Fond de carte

- Admin → Affichage (iPhone) : « Fond de carte » Standard (tile.openstreetmap.org), Humanitaire (OSM France, style HOT) ou Relief (OpenTopoMap, tile.openmaps.fr). Gratuits, sans clé ; choix gardé sur l'iPhone, mention de source propre à chaque fond sur la mini-carte. Appli Android : Standard.
- Une tuile qui ne se charge pas est reprise du fond Standard. La carte affichée est redessinée au changement de fond.
- Réglage regroupé (#mapPref) pour pouvoir le masquer si un fond Google est ajouté plus tard.

### v0.9.20 – Départ du tracé estimé

- Correctif 0.9.19 : le tracé partait de la position GPS de la moto, absente moto éteinte ou non connectée ; la carte ne montrait alors que la destination, sans message.
- Départ du tracé : position de l'iPhone (demandée au choix de la destination, 5 s au plus, valable 1 min) ; sinon position du relais (GPS Android, sinon moto), transmise à la page par /api/state (relayPos, relayLat, relayLon) et ignorée relais hors de portée.
- Sous la carte : « Départ : vous » ou « Départ : relais » ; sans position : « Position inconnue : tracé impossible ».
- iOS demande l'autorisation de localisation à la page ; selon la version d'iOS, la demande peut revenir à chaque ouverture.

### v0.9.19 – Tracé estimé sur l'iPhone

- Écran GPS, après le choix d'une destination : la mini-carte montre un tracé estimé de la position de la moto jusqu'à la destination, cadré sur tout le trajet, avec « ≈ km · min · estimation OpenStreetMap, peut différer de Google Maps ». Calcul par Valhalla (serveur OpenStreetMap de FOSSGIS, valhalla1.openstreetmap.de), profil voiture comme Google Maps, péages et autoroutes évités selon les cases. Demande faite par la connexion de l'iPhone ; le relais n'est pas sollicité.
- Cases « Éviter… » modifiées : « Recalcul… », nouveau tracé 1 s après le dernier changement (une seule demande, limite FOSSGIS d'une par seconde). L'ancien tracé reste affiché pendant le calcul.
- Sans position GPS de la moto : carte centrée sur la destination, comme avant. Serveur injoignable : « Tracé indisponible ». Mode démo : tracé fictif.
- Lien « Voir l'itinéraire dans Google Maps » retiré (il ouvrait une page web sans retour possible vers l'appli).
- Relais Android inchangé.

### v0.9.18 – Correctif sauvegarde

- Le mot de passe de sauvegarde n'apparaissait pas sur l'iPhone et « Récupérer la sauvegarde » échouait (depuis la 0.9.16) : la page lit ces données en GET, le relais ne les acceptait qu'en POST. Le relais les accepte maintenant en GET.
- Le relais de test applique les mêmes règles de méthode que le vrai (table des routes partagée) ; nouveau test `ApiMethodsTest` : chaque appel de la page doit correspondre à une route du relais avec la bonne méthode.

### v0.9.17 – Code réorganisé, sans changement de fonctionnement

- Organisation MVC : `model/` (données et règles), `ble/` (moto), `web/` (serveur et API, une classe par sujet), `service/` (énergie, guidage, Maps, zones de danger, limite de vitesse, enregistrement, serveurs HTTPS…), `ui/` et `ui/settings/` (écrans). Détection Maps (`NavListener`, `MapsDecoder`) inchangée.
- `RelayService` passe de 1 346 lignes à l'assemblage des composants ; l'écran Réglages est découpé en cartes. Page d'installation HTTP en fichiers (`assets/install-fr.html`, `install-en.html`).
- Style Google appliqué à tout le code Java (accolades, une instruction par ligne) ; contrôle qualité bloquant au build (`CONVENTIONS.md`, `qa/`) : 9 478 → 1 768 alertes.
- Vérifié : code compilé identique à la 0.9.16 pour toutes les classes simplement déplacées ou reformatées ; textes affichés et du journal identiques ; tests unitaires et scénarios iPhone repassés.

### v0.9.16 – Sauvegarde sur carte SD, audit qualité

- Sauvegarde chiffrée (AES-256-GCM, clé PBKDF2-SHA256) des réglages, du tarif, des journaux, des destinations récentes, des radars et du certificat HTTPS, dans un dossier choisi sur la carte SD (gardé si l'appli est désinstallée). Automatique après chaque charge ou trajet et une fois par jour ; les 5 plus récentes sont gardées.
- Mot de passe aléatoire de 10 caractères, affiché sur l'iPhone (Admin → Sauvegarde, bouton Copier). Bouton « Récupérer la sauvegarde » (partage iOS, sinon téléchargement).
- Restauration depuis l'appli Android (Réglages → Sauvegarde → Restaurer…) ou au premier lancement (« Restaurer une sauvegarde ? »), puis les étapes propres au téléphone (autorisations…). Le certificat et l'association de l'iPhone sont repris : rien à réinstaller sur l'iPhone si l'adresse IP est la même (sinon seul le certificat serveur est refait, signé par la même autorité).
- Pastille orange si aucun dossier n'est choisi, si la dernière sauvegarde a échoué ou si elle date de plus de 7 jours. Tuile « Dernière charge » toujours affichée (« – » sans charge enregistrée).
- Bouncy Castle 1.77 → 1.85 (corrections de sécurité). Certificats existants inchangés.
- Audit qualité : code mort retiré, fichiers de capture fermés en cas d'erreur (UTF-8 explicite), accès au certificat sous verrou, tools_page.py nettoyé (ruff, pylint 10/10), mot de passe du keystore sorti de build.sh (fichier local relay.jks.pass), ProtoTest autonome.

### v0.9.15 – Écran Relais, Diagnostic

- Écran Relais, carte Appli : « Version du relais », « Version de la page iPhone », « Dernière ouverture » (page du relais en N ms ou copie gardée).
- Admin → Diagnostic : tuiles « Versions » et « Relais (IP) » retirées (déjà sur l'écran Relais).
- « Préparation » renommé « Installation » (écran Relais de l'iPhone et appli Android).

### v0.9.14 – Écran GPS allégé

- Carte Destination : recherche, destinations récentes en accordéon (ouvert au repos, replié pendant la confirmation, rouvrable), puis adresse trouvée, mini-carte et lien Google Maps, puis cases « Éviter » toujours visibles juste au-dessus de « Envoyer vers la moto » / « Annuler ».
- Retirés : ligne de limite de vitesse, textes « 1 · », « 2 · », « 3 · » et paragraphe Google Maps, bouton « Tout effacer » (suppression ligne par ligne avec ✕).
- Admin → Moto : « Prise branchée » et « Protocole » côte à côte, case « Limite de vitesse sur le tableau de bord » en pleine largeur avec la limite actuelle ; carte Vitesse retirée.
- Destinations récentes : 5 au lieu de 10 (les anciennes listes sont ramenées aux 5 plus récentes).

### v0.9.13 – Écran de chargement, mesures

- À l'ouverture, le service worker envoie aussitôt l'écran de chargement (éclair qui se charge avec l'anneau), puis la page dans la même réponse : celle du relais (jusqu'à 4 s), sinon la copie gardée. L'écran est retiré quand la page est prête. Nouvelle version affichée dès la première ouverture.
- Mesures : Admin → Diagnostic → Versions indique d'où vient la page à la dernière ouverture et en combien de temps ; le journal du relais note « Page envoyée à l'iPhone : connexion sécurisée N ms, total N ms ».
- Source du service worker : sw.src.js (assets/sw.js est généré par tools_page.py, comme index.html).

### v0.9.12 – Essai icône iOS

- Icône de l'écran d'accueil iOS intégrée à la page (apple-touch-icon en data:image/png), plus aucun téléchargement. Essai : si iOS ne l'accepte pas, retour à la 0.9.11.

### v0.9.11 – Correctif

- Admin → Diagnostic : carte « Versions » (version de la page sur l'iPhone et version du relais).
- Le service worker (mode hors ligne) ne prend plus en charge que la page (/ et /index.html). Avant, toute adresse tapée dans Safari sur le relais (ex. /icon-180.png) renvoyait la page de la moto.

### v0.9.10 – Journaux hors ligne, totaux

- Journaux copiés sur l'iPhone dès que leur version change sur le relais (ajout ou effacement), y compris à la reconnexion ; consultables relais hors de portée, avec « copie du JJ/MM HH:MM ».
- Trajets : « Consommation moyenne » en Wh/km, pondérée par la distance, sur les 10 derniers trajets retenus.
- Charges : ligne « Total chargé » (somme des %) supprimée ; « Énergie mesurée » devient « Énergie totale chargée ».

### v0.9.9 – Mode démo sur l'iPhone

- Admin → Affichage : interrupteur « Mode démo ». Données simulées sur l'iPhone seulement, aucune requête vers le relais ; choix gardé sur l'iPhone. Pastille orange « Mode démo » sur l'accueil, qui ramène à l'interrupteur. Relais inchangé.

### v0.9.8 – Cartes de l'accueil iPhone

- Deux cartes sous le mode actif, avec chevron. Compteur : kilométrage, puis « dernier trajet » et km · % consommés ; un appui ouvre Journaux → Trajets.
- Moto débranchée : Dernière charge « départ → arrivée % », puis durée · coût (ou « constatée ») ; moto branchée : Charge en cours « départ → cible % », puis « fin estimée HH:MM », « en pause » ou « terminée » ; « (incomplète) » si le début de charge n'a pas été vu. Un appui ouvre Journaux → Charges (retour vers l'accueil).
- Cartes « Prête à rouler », « Charge » et « Fin de charge » supprimées. Pastille orange « Moto pas prête » : contact mis, moto non branchée, moto qui ne se déclare pas prête.

### v0.9.7 – Test d'affichage simplifié

- Admin → Diagnostic : « Test affichage sur le tableau de bord (15 s) ». Une seule trame, valeurs fixes : pictogramme choisi, 250 m, « Rue du Centre », limite 50 km/h, arrivée à 3 km dans 10 min. Le tableau de bord masque l'écran seul (~15 s).
- Bouton grisé si la moto n'est pas connectée ou si un guidage est en cours (raison affichée dessous) ; le relais refuse aussi la demande dans ces deux cas.

### v0.9.6 – Icône, code d'accès, certificat

- Nouvelle icône (moto électrique avec éclair) pour l'appli Android et pour l'icône de l'écran d'accueil iPhone (servie par le relais : /icon-180.png, /apple-touch-icon.png).
- Code d'accès à l'appli du relais : demandé à l'ouverture si l'iPhone associé n'a pas fait de requête valide depuis 60 s. Code à 6 chiffres calculé depuis le jeton d'association (HMAC-SHA256), affiché sur l'iPhone dans Admin → Diagnostic. Libre si aucun iPhone n'est associé. Reste ouvert jusqu'à 2 min sans utilisation. 5 erreurs → blocage 30 s. Ouverture automatique si l'iPhone revient. iPhone perdu : effacer les données de l'appli.
- Le code d'association n'apparaît plus dans la notification.
- Certificat du serveur : sa date de fin ne dépasse plus celle de l'autorité.

### v0.9.5 – Admin en accordéon

- Écran Admin de l'iPhone en 6 rubriques repliables, une seule ouverte à la fois, toutes fermées à l'arrivée : Affichage ; Moto (liaison, prise branchée, vitesse, protocole) ; Zones de danger ; Énergie et coûts (prix du kWh) ; Journaux ; Diagnostic (IP du relais, test d'affichage sur le tableau de bord, diagnostic guidage, octets inconnus, journal du relais).
- À l'ouverture, le titre de la rubrique passe en haut de l'écran. La pastille Radars de l'accueil ouvre la rubrique Zones de danger.

### v0.9.4 – Pastilles sur l'accueil iPhone

- Les bandeaux de l'accueil deviennent des pastilles sous l'en-tête : rouge = bloquant (relais hors de portée, moto muette, envoi abandonné), orange = à surveiller (envoi en attente avec minutes restantes, radars à importer ou à mettre à jour), vert = en cours (guidage avec heure d'arrivée).
- Pastille avec lien : un appui ouvre la bonne partie de l'appli (guidage et envoi en attente → écran GPS, radars → Admin → Zones de danger, moto muette → écran Relais).
- Pastille sans lien : chevron ; un appui ouvre une bulle de détail par-dessus l'accueil, sous les pastilles ; fermée par un nouvel appui ou en touchant ailleurs.

### v0.9.3 – Destination préparée sans le relais

- Recherche d'adresse : par le relais (géocodeur Google, puis Nominatim) s'il répond, sinon directement depuis l'iPhone par OpenStreetMap (Nominatim) ; à moins de 100 km, puis sans limite à la relance (v0.9.35). Destinations récentes utilisables hors ligne.
- Envoi en attente : relais hors de portée, la destination et les options (péages, autoroutes) restent sur l'iPhone ; bandeau « Envoi en attente vers … · encore N min » ; une seule à la fois (la plus récente) ; Annuler.
- Reprise automatique dès que le relais répond : options, puis destination, puis suivi habituel. Abandon après 15 min (« Envoi abandonné »).
- Limite iOS : la page doit être ouverte pour la reprise (pas d'exécution en arrière-plan).

### v0.9.2 – Énergie et coût des charges

- Énergie de chaque charge : puissance lue sur la moto toutes les 5 s, additionnée (trou de plus de 30 s ou début de charge non vu : « mesure incomplète »), classée HP ou HC.
- Coût calculé pendant la charge avec les prix du moment, pertes du chargeur comprises, puis enregistré avec les prix appliqués ; jamais recalculé.
- Admin → Prix du kWh : prix unique ou HP/HC (2 plages d'heures creuses au plus), pertes (%), capacité nominale (kWh). Défauts : tarif réglementé TTC décembre 2026 (Base 0,2001 ; HP 0,2142 ; HC 0,1589 €/kWh ; 23:00–07:00), 0 %, 14,4 kWh.
- Capacité mesurée : kWh ÷ % gagnés × 100 sur les charges complètes d'au moins 30 % ; la capacité nominale sert tant qu'il n'y en a pas.
- Trajets : Wh/km calculé en fin de trajet avec la capacité du moment.
- Journal des charges : kWh HP/HC, coût, totaux et bilan par mois ; export CSV avec virgule décimale (kWh, coût, prix appliqués). « Dernière charge » sur l'accueil : kWh et coût.

### v0.9.1 – Priorités Bluetooth

- Deux piles : prioritaire (État à la connexion, puis guidage, une seule trame en file, la plus récente) et secondaire (une demande par type) ; une trame secondaire après chaque trame prioritaire ; pendant le guidage, pas de demande secondaire à moins de 2,5 s de la répétition.
- Version du protocole et modes usine : à la connexion seulement. Mode de conduite : connexion, Actualiser, toutes les 5 min hors guidage. Charge max : connexion, Actualiser, branchement du chargeur, toutes les 5 min moto à l'arrêt hors guidage ; jamais moto en mouvement.
- Actualiser : un appui toutes les 10 s au plus. Journal : « Trame reçue sans demande : type N » (une fois par minute et par type).

### v0.9.0

- Journal des trajets (contact mis → coupé, alimentation USB du relais) : km, % consommés, durée, vitesse moyenne, température extérieure (Open-Meteo, toutes les 15 min pendant le trajet si data), complet ou non. 500 trajets au plus.
- Journal des charges : chaque charge (fin, % de départ et d'arrivée, durée, exacte ou constatée). 500 charges au plus.
- Portée estimée sur l'accueil : % actuel × km/% des 10 derniers trajets complets d'au moins 5 km et 3 %.
- iPhone : Admin → Trajets et charges → écran Journaux (listes, totaux, export CSV, effacement) ; consultable hors ligne (dernière copie).
- Capture des octets inconnus (Admin, case à cocher) : octets non décodés des trames état et live (jamais le VIN), avec %, charge, vitesse et température extérieure ; export CSV ; 20 000 lignes au plus. But : trouver une température batterie ou moteur.

### v0.8.3

- « Dernière charge » : durée réelle de charge, pauses exclues (« 32 → 78 % en 4 h 05 · terminée le … »). Pas de durée pour une charge constatée.
- Lien « Retour à la page Bluefy » (démo, obsolète) supprimé.

### v0.8.2

- Accueil : Compteur et Prête à rouler en premier ; cartes Charge et Fin de charge seulement moto branchée.
- Moto débranchée : carte « Dernière charge » (+46 %, 32 → 78 %, terminée le …). Le relais suit chaque charge (prise USB alimentée pendant la charge) ; charge faite relais déconnecté : « constatée le … » au débranchement suivant (hausse de 3 % au moins).

### v0.8.1

- iPhone : requête abandonnée après 3 s (relais muet → hors ligne en 8 à 9 s, bandeau de guidage masqué) ; relais relu dès le retour dans l'app ; guidage réaffiché si le relais revient en guidage.
- Relais : réveil complet du téléphone (écran allumé, verrouillage « glisser » levé, Maps au premier plan) au démarrage, au contact mis et à chaque demande de guidage ; écran maintenu allumé (atténué) pendant tout le guidage.
- Préparation : étape « Aucun verrouillage d'écran » (un code, un schéma ou une empreinte ne peuvent pas être levés par une appli).

### v0.8.0

- Mode hors ligne (page HTTPS) : un service worker garde la page sur l'iPhone ; relais hors de portée, l'icône s'ouvre quand même et affiche le dernier état connu (batterie, autonomie, kilométrage, position, historique des destinations) avec sa date. Actions grisées ; retour en direct automatique quand le relais répond.
- iPhone : bandeau « Guidage en cours vers … · distance · arrivée » au-dessus de la batterie ; un appui ouvre l'écran GPS.
- Relais : bouton « Simulateur » (mode relais) : imitation du tableau de bord avec ce que le relais envoie, ou enverrait, à la moto (flèche, distance, lignes de texte, reste, arrivée), même sans moto connectée (« Aperçu : moto non connectée »).
- Relais : arrêt automatique du guidage Google Maps si plus d'alimentation (contact coupé) ni de partage de connexion depuis 15, 30, 45 ou 60 s (réglable, 60 s par défaut) ; annulé si l'un des deux revient.
- Textes d'installation du certificat précisés (app Réglages de l'iPhone, « Profil téléchargé », code saisi dans la nouvelle icône).

### v0.7.0 – HTTPS

- Le relais crée sa propre autorité de certification (10 ans) et un certificat serveur signé par elle (825 jours, RSA 2048, SHA-256, adresses IP du relais + 127.0.0.1 en SAN, usage serveur), refait automatiquement avant expiration ou si l'adresse IP change. Clés en stockage privé.
- Page et API sur https://<IP>:8443. Le port 8080 ne sert plus que la page d'installation : profil iOS (/relais.mobileconfig), certificat pour Android (/relais-ca.crt), empreinte SHA-256 à vérifier, lien vers la page HTTPS.
- Réglage Android « Ancienne page HTTP (secours) », désactivé par défaut. L'écran moto de l'appli reste en HTTP local (127.0.0.1).
- Carte « Certificat HTTPS » dans les Réglages Android : empreinte, dates, adresses couvertes, « Régénérer l'autorité ».
- Génération des certificats : Bouncy Castle 1.85, réduit par ProGuard au build.
- Installation iPhone (une seule fois) :
  1. Safari : ouvrir http://<IP>:8080 → « Télécharger le certificat (iPhone) » → Autoriser → Fermer.
  2. App Réglages de l'iPhone (roue dentée grise, pas dans Safari) : tout en haut sous le nom, « Profil téléchargé » → Installer (code de l'iPhone) → Installer → OK. Si la ligne n'apparaît pas : Général → VPN et gestion de l'appareil.
  3. App Réglages : Général → Informations → tout en bas, Réglages des certificats → activer « Zero Gen3 Relay CA » → Continuer.
  4. Safari : ouvrir le lien https://<IP>:8443 sans saisir le code → Partager → Sur l'écran d'accueil ; supprimer l'ancienne icône.
  5. Ouvrir la nouvelle icône et y saisir le code (l'icône a son propre stockage, séparé de Safari : associer dans Safari puis dans l'icône serait refusé, un seul téléphone étant accepté).

### v0.6.4 – Sécurité

- Un seul téléphone associé : le code est saisi une fois, le relais remet alors une clé d'accès (jeton) gardée par la page. Les autres appareils sont refusés, même avec le code. « Dissocier le téléphone » dans les Réglages Android pour en changer.
- Code et jeton uniquement en en-tête HTTP (plus de code en paramètre : bloque l'envoi de formulaires depuis une page web malveillante).
- Anti-forçage par adresse IP : délai croissant après 5 échecs (1 s, 2 s, 4 s… 60 s max), blocage 15 min après 20.
- En-tête Host limité aux adresses du relais, 127.0.0.1 et localhost (contre le rattachement DNS).
- L'écran moto de l'appli utilise un jeton interne : les autres applis du téléphone n'ont plus d'accès libre à l'API.
- Accès vérifié avant la lecture du corps des requêtes ; 8 connexions au plus en même temps ; 64 en-têtes au plus.
- Données radars : HTTPS obligatoire (redirections comprises), 4 Mo au plus. Erreurs internes plus renvoyées à la page.
- Démarrage automatique : seul l'événement système de démarrage est accepté.
- Bandeau « Zone de danger » retiré de l'iPhone (l'alerte reste sur le tableau de bord).

### v0.6.3 – Zones de danger

- Données Radars France (data.gouv.fr, Ministère de l'Intérieur) : « Récupérer maintenant » (fichier CSV le plus récent, par le partage de l'iPhone) ou « Importer un fichier », depuis la page (Admin) ou l'appli Android (Réglages). Aucun fichier intégré à l'APK.
- Date de dernière vérification affichée ; en rouge et avertissement sur l'accueil au-delà de 6 mois. Étape de préparation n° 9 : manquante si jamais importées, avertissement si trop anciennes.
- Lecture du CSV : Latin-1 ou UTF-8, « ; » ou « , », colonnes repérées par leur nom. Radars sans vitesse (« NA ») : longueur selon la limite de la route, sinon 70 / 50.
- OpenStreetMap, à cocher : passages à niveau, dangers signalés, radars OSM en zones (décoché par défaut). Requête tous les 2 km, rayon 6 km.
- Longueur des zones réglable par vitesse de voie (130/110, 90/80, 70/50, moins de 50) : 4 km, 3 km, 2 km, 1 km, 500 m ou 250 m ; par défaut 4 km, 2 km, 500 m, 250 m. Zones dans les deux sens.
- Affichage : bandeau « Zone de danger » sur l'iPhone (accueil et écran GPS) ; ligne « Zone de danger » sur le tableau de bord pendant un guidage. Jamais de position ni de distance au radar.

### v0.6.2

- Guidage : trame envoyée seulement si l'affichage change (1 s minimum entre deux trames), sinon répétée toutes les 8 s (5, 8 ou 10 s dans Admin → Diagnostic guidage).
- Pendant le guidage, lectures de la moto (état, données, modes, charge) au plus une fois par minute.
- Moto muette pendant le guidage : détectée si 2 trames de guidage d'affilée ne sont suivies d'aucun crédit Bluetooth rendu en 5 s ; reconnexion.
- Case « Mesurer les envois » (décochée par défaut) : résumé chaque minute dans le journal (trames, octets, crédits rendus, réponses) et compteurs sur l'écran GPS.
- « Oublier la moto » supprime aussi l'appairage dans Android.
- Refus d'abonnement (statut 5) : appairage effacé une seule fois ; si la moto refuse encore, arrêt des essais et marche à suivre dans le journal.
- Assistant : avertissement sur les téléphones Android 7 ou plus anciens.
- Historique des destinations : corrigé (la lecture était refusée).
- Icône « Relais » toujours visible depuis un autre téléphone ; elle ouvre l'écran Relais (liaison, version, mode, énergie, téléphone, batterie, température, Wi-Fi, durées, Bluetooth moto, préparation x/8, version de Google Maps). La carte « Téléphone relais » d'Admin est supprimée.

### v0.6.1 – Liaison Bluetooth

- Téléphone déjà appairé mais abonnement refusé : 3 nouveaux essais espacés de 1,5 s, puis appairage effacé et redemandé (boucle « Délai de connexion dépassé » corrigée).
- Après « Appairage réussi » : 1 s d'attente avant la configuration ; nouveau refus → reconnexion propre.
- Erreur 133 : message « Connexion refusée par la moto » ; contact mis, après 10 échecs d'affilée le Bluetooth du téléphone est coupé puis rallumé.
- Journal : code de chaque refus d'abonnement.

### v0.6.0

- Démarrage du téléphone : Maps ouvert après 15 s ; avec « Accès aux données d'utilisation », le relais vérifie 5 s après que Maps est au premier plan et le rouvre sinon (3 essais), puis revient à son écran.
- Premier guidage sans notification Maps après 8 s : Maps rouvert, puis destination renvoyée 4 s après.
- Historique des 10 dernières destinations, stocké sur le relais (jamais dans le journal) : écran GPS → « Destinations récentes », ✕ par ligne, « Tout effacer ».

### v0.5.6

- **« Rester activé » indispensable** (Options de développement) : écran éteint, le guidage ne marche pas (constaté sur Galaxy J5). Étape ajoutée à l'assistant et à ⚙ → Préparation.
- Au démarrage du téléphone, Google Maps est ouvert 15 s après, puis retour au relais (Maps déjà lancé au premier guidage).
- Luminosité au minimum (⚙ → Affichage, oui par défaut ; autorisation « Modifier les paramètres système »). Désactiver remet les valeurs d'avant.
- Page : bouton « C'est bon » retiré, le bloc « Envoi et guidage » se ferme seul à l'arrêt du guidage ou à une nouvelle recherche.

### v0.5

- Français / anglais et thème clair / sombre, sur l'appli Android (⚙ → Affichage) et sur la page client (« … » → Affichage). « Auto » suit le téléphone ; choix enregistré sur chaque téléphone.
- Unités km/h ou mph, réglées à part de la langue. Sur le tableau de bord, la langue et l'unité sont celles du relais : « Limit. : 50 km/h » ou « Limit: 31 mph ».
- Relais pour **iPhone ou Android** : l'assistant demande quel téléphone pilote le relais (Safari ou Chrome) et adapte les étapes. Pas d'étape d'adresse fixe pour un client Android (plage d'adresses non confirmée).
- Usage autonome : le statut de liaison est masqué, sous-titre « autonome ». Bouton GPS au même vert que le statut de liaison.
- Le journal reste en français.
