# Zero Gen3 Relay – backlog

Mis à jour le 05/12/2026 (ajout : pression des pneus). Version actuelle : appli Android v0.4 (usage local + relais, assistant de démarrage), page Bluefy v46.

## 0. Premiers essais réels (Android)

- [ ] Assistant de démarrage : les deux parcours (local / relais), vérifications en direct
- [ ] Usage local : page dans l'appli, liens carte / Google Maps, bouton ⚙
- [ ] Appairage du relais avec la moto, puis reconnexion automatique (contact coupé → remis)
- [ ] Page du relais sur l'iPhone : liaison « Connecté », code, adresse fixe 172.20.10.14 (valeurs à confirmer)
- [ ] Reconnexion de l'Android au partage de connexion après une pause (iOS déconnecte les appareils inactifs)
- [ ] Guidage Google Maps : démarrage automatique, lecture des notifications écran éteint, pictos reconnus (47 icônes ZeroNavBridge)
- [ ] Restrictions péages / autoroutes respectées ; voies rapides non autoroutières évitées ou non
- [ ] Limite OpenStreetMap affichée (« Limit. : xx km/h ») et comparée aux panneaux
- [ ] Mini-carte OpenStreetMap et liens Plans / Google Maps sur l'iPhone
- [ ] Trajet retenu (durée, distance, arrivée) cohérent avec l'aperçu iPhone
- [ ] Détection « moto muette » et message « couper puis remettre le contact »
- [ ] Modes d'énergie (plein régime / éco / veille / arrêt) selon le contact
- [ ] Mise en page v45 sur le tableau de bord (rue sur 2 lignes sans alerte)
- [ ] Picto 0 (icône Maps non reconnue) : distance et texte visibles ou écran vide ?
- [ ] Puissance transmise par la moto en roulant (octets 66–67 du Status), pour la consommation
- [ ] GPS de la moto (LiveData) : coordonnées valides ou non

## 1. Navigation et itinéraire

- [ ] Étapes « Passer par » (jusqu'à 3) pour imposer un parcours
- [ ] Choix entre plusieurs itinéraires sur l'iPhone (service libre OpenStreetMap, envoyé à Google Maps sous forme d'étapes)
- [ ] Liberty Rider : enregistrer ses notifications dans le journal (`com.libertyrider.angel`), puis décodeur si elles sont exploitables (routes sinueuses, roadbooks)

## 2. Dangers et alertes

Contrainte légale (décret 2012-3) : signaler des zones de danger (≥ 300 m en agglomération, ≥ 2 km hors agglomération, ≥ 4 km sur autoroute), jamais l'emplacement précis d'un radar ou d'un contrôle.

- [ ] Waze : analyser le journal d'inspection des notifications (police, dangers), puis décodeur si exploitable
- [ ] Zones de danger autour des radars fixes (data.gouv.fr, ~3 400 radars, mise à jour annuelle)
- [ ] Accidents et travaux Bison Futé (DATEX II, réseau national non concédé uniquement)
- [ ] Affichage « Zone de danger » sur le tableau de bord (format alerte déjà validé, picto 44 ou 1)

## 3. Historique des trajets

- [ ] Base locale SQLite dans l'APK, trajet enregistré automatiquement (contact mis → contact coupé)
- [ ] Par trajet : km (compteur), % batterie consommé, durée, vitesses moyenne et max, tracé GPS du téléphone, destination si lancée depuis l'iPhone
- [ ] Consommation en % aux 100 km ; en Wh/km avec la capacité de batterie saisie une fois (précision limitée sur les trajets courts : batterie au % entier)
- [ ] Consommation plus fine si la puissance en roulant est confirmée
- [ ] Liste et détail des trajets sur l'iPhone, moyennes globales, export tableur

## 3 bis. Pression des pneus (capteurs BLE)

- [ ] Choisir des capteurs bouchon de valve BLE dont le format est documenté (ex. capteurs « BR », service 0x27a5, décrits dans github.com/andi38/TPMS), ou capturer leurs annonces brutes pour décoder
- [ ] Écoute passive des annonces par le relais (pas de connexion), filtrée sur les adresses des 2 capteurs (indispensable écran éteint)
- [ ] Affichage permanent sur l'iPhone (AV / AR, bar, température si fournie)
- [ ] Tableau de bord : seulement en alerte (pression basse ou perte rapide), sur la ligne d'alerte pendant un guidage, ou écran d'alerte dédié hors guidage
- [ ] Seuils réglables sur l'iPhone ; alerte si un capteur ne donne plus de nouvelles

## 4. Liaisons

- [ ] Mises à jour envoyées par le relais (connexion ouverte) au lieu d'une interrogation toutes les 2 s — après essais
- [ ] Reconnexion Bluetooth gérée par Android (autoConnect) — après essais
- [ ] Hors réseau : télécharger les limites de vitesse le long du trajet au départ

## 5. En attente (décidé de ne pas faire pour l'instant)

- Modifications de réglages sur la moto (écriture)
- Restriction de la page à iPhone / iPad
- Jauges du tableau de bord (type 16), estimation d'autonomie (type 23)
- Relais internet vers Gandi pour suivre la charge à distance
