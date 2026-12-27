# Zero Gen3 Relay – v0.12.0

**[English](#english) · [Français](#français)**

## English

Android relay for Zero Gen3 motorcycles. A small Android phone rides in the top case, talks to the bike over Bluetooth Low Energy and sends Google Maps directions to the bike's own dash. You control it from your phone's browser: nothing to install from an app store.

> Personal project, not affiliated with or endorsed by Zero Motorcycles. Provided as is. Use it at your own risk, and set your destination before you ride.

### Screenshots

<p align="center"><img src="docs/screenshots/bike-dash.jpg" width="600" alt="Guidance on the bike dash"><br><sub>Guidance on the bike dash</sub></p>

<table>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/home-en.png" width="260" alt="Home"><br><sub>Home</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/relay-en.png" width="260" alt="Relay"><br><sub>Relay</sub></td>
</tr>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/gps-weather-en.png" width="260" alt="Destination, weather"><br><sub>Destination, weather</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/gps-departure-en.png" width="260" alt="Delayed departure"><br><sub>Delayed departure</sub></td>
</tr>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/logs-en.png" width="260" alt="Logs: month"><br><sub>Logs: month</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/logs-year-en.png" width="260" alt="Logs: year"><br><sub>Logs: year</sub></td>
</tr>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/logs-trip-en.png" width="260" alt="Logs: one trip"><br><sub>Logs: one trip</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/settings-en.png" width="260" alt="Settings"><br><sub>Settings</sub></td>
</tr>
</table>

<sub>Page screenshots use simulated data (demo mode). Map drawn from OpenStreetMap data (© OpenStreetMap contributors), so the background differs slightly from the app. Dash: early test screen, one line that is no longer shown was removed from the photo.</sub>

### How it works

```
Your phone (browser)  ──Wi-Fi / HTTPS──▶  Android relay  ──Bluetooth LE──▶  Bike dash
                                          Google Maps runs here
```

### Features

- **Navigation on the dash:** turn arrows, distance, street name, distance to destination and arrival time, taken from Google Maps notifications.
- **Speed limit** of the current road (OpenStreetMap), with optional offline areas.
- **Danger zones:** an alert on the dash and on the page. It shows a zone, never the position of a speed camera. **Official speed camera data: France only.** Elsewhere, cameras mapped in OpenStreetMap can be turned on (off by default, uneven coverage).
- **Bike status:** battery, estimated range, riding mode, charging.
- **Logs:** trips (energy, weather, optional GPS track with GPX export), charges with cost, standing-start performance runs. Month calendar, year view, CSV export.
- **Where is my bike?** Last known position, with its source and time, kept on the relay and on your phone only.
- **Before you leave:** rain forecast along the route, delayed departure, estimated battery on arrival.
- **Fault codes:** read on request. Not confirmed on a real bike yet.
- French and English, km/h and mph, °C and °F, prices in €, £, $ or CHF, light and dark themes, demo mode with simulated data.

> ⚠️ **Speed camera alerts and the law.** The rules differ from country to country. Switzerland bans these alerts, and Germany bans drivers from using them. Showing a zone instead of a position may not be enough there. Check the law where you ride, and turn danger zones off if in doubt (Settings → Danger zones). This is not legal advice.

### Requirements

- A **Zero Gen3** motorcycle. Tested on a single Zero S Gen3.
- An **Android phone, Android 8 or later (10 or later recommended)**, with **Bluetooth 5.0 or later**, Google Maps and Google services. Tested on a Galaxy XCover 5 (Android 14, Bluetooth 5.0). A Galaxy J5 (Android 7.1, Bluetooth 4.1) was refused by the bike.
- A phone to control it: iPhone (Safari) or Android (Chrome), with its hotspot on. Tested on an iPhone 17 Pro (iOS 27.3.1). The app can also run alone on a single Android phone.

### Installation

1. Install the APK on the Android phone, open the app and choose « Relay for another phone ». The assistant goes through the hotspot, the permissions and the address to open.
2. On your own phone, open the address shown by the relay. The installation page explains how to install the relay's certificate, then opens the secure page.
3. Add the secure page to the home screen, open it from its icon and enter the code shown on the relay.
4. Pair the bike: ignition on, kickstand down, hold **MODE** for 1 second, then *Preferences* → *Bluetooth* → **Pairing: Yes**. Enter the 6-digit code from the dash on the Android phone.

⚠️ **The bike remembers only one paired device.** Pairing the relay disconnects the official Zero app until you pair your phone again.

### Known limits

- Speed limits depend on OpenStreetMap, which is incomplete.
- Turn arrows depend on Google Maps notification icons, which Google can change.
- Heat and constant charging wear the relay phone's battery: limit its charge to 80% if it allows it.
- Google Maps no longer gets updates on Android 8 and 9: guidance may stop working there. Never tested on these versions.
- Installation on Android 15 or later has not been checked.

### Build

No Gradle: Debian/Ubuntu Android tools (`android-sdk-platform-23 aapt apksigner zipalign dalvik-exchange proguard-cli`), then `./build.sh`. The page generator also needs the [Tabler](https://github.com/tabler/tabler-icons) outline icons: set their folder at the top of `tools_page.py`. The build runs a blocking quality check (`qa/qa.sh`); `SKIP_QA=1 ./build.sh` skips it. A signing key is created on the first build: keep `relay.jks` and `relay.jks.pass` safe and never commit them. Without that key, updates cannot be installed over an existing app.

Technical details and version history: [DETAILS.md](DETAILS.md). Coding rules (in French): [CONVENTIONS.md](CONVENTIONS.md).

## Français

Relais Android pour motos Zero Gen3. Un petit téléphone Android voyage dans le top case, dialogue avec la moto en Bluetooth basse consommation et envoie le guidage Google Maps sur le tableau de bord d'origine. Tout se pilote depuis le navigateur de votre téléphone : rien à installer depuis un magasin d'applications.

> Projet personnel, sans lien avec Zero Motorcycles ni approbation de sa part. Fourni tel quel, à utiliser sous votre responsabilité. Saisissez votre destination avant de rouler.

### Captures d’écran

<p align="center"><img src="docs/screenshots/bike-dash.jpg" width="600" alt="Guidage sur le tableau de bord de la moto"><br><sub>Guidage sur le tableau de bord de la moto</sub></p>

<table>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/home-fr.png" width="260" alt="Accueil"><br><sub>Accueil</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/relay-fr.png" width="260" alt="Relais"><br><sub>Relais</sub></td>
</tr>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/gps-weather-fr.png" width="260" alt="Destination, météo"><br><sub>Destination, météo</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/gps-departure-fr.png" width="260" alt="Départ décalé"><br><sub>Départ décalé</sub></td>
</tr>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/logs-fr.png" width="260" alt="Journaux : mois"><br><sub>Journaux : mois</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/logs-year-fr.png" width="260" alt="Journaux : année"><br><sub>Journaux : année</sub></td>
</tr>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/logs-trip-fr.png" width="260" alt="Journaux : un trajet"><br><sub>Journaux : un trajet</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/settings-fr.png" width="260" alt="Réglages"><br><sub>Réglages</sub></td>
</tr>
</table>

<sub>Les captures de la page utilisent des données simulées (mode démo). Carte dessinée à partir des données OpenStreetMap (© contributeurs OpenStreetMap) : le fond diffère un peu de celui de l’application. Tableau de bord : ancien écran de test, une ligne qui n’est plus affichée a été retirée de la photo.</sub>

### Principe

```
Votre téléphone (navigateur)  ──Wi-Fi / HTTPS──▶  Relais Android  ──Bluetooth LE──▶  Tableau de bord
                                                  Google Maps tourne ici
```

### Fonctions

- **Guidage sur le tableau de bord :** flèches, distance, rue, distance restante et heure d'arrivée, d'après les notifications de Google Maps.
- **Limite de vitesse** de la route actuelle (OpenStreetMap), avec zones hors ligne en option.
- **Zones de danger :** alerte sur le tableau de bord et sur la page. Une zone est indiquée, jamais la position d'un radar. **Données radars officielles : France seulement.** Ailleurs, les radars présents dans OpenStreetMap peuvent être activés (désactivés par défaut, couverture inégale).
- **État de la moto :** batterie, autonomie estimée, mode de conduite, charge.
- **Journaux :** trajets (énergie, météo, trace GPS en option avec export GPX), charges avec leur coût, mesures de départ arrêté. Calendrier du mois, vue année, export CSV.
- **Où est ma moto ?** Dernière position connue, avec son origine et son heure, gardée seulement sur le relais et sur votre téléphone.
- **Avant de partir :** pluie prévue sur l'itinéraire, départ différé, batterie estimée à l'arrivée.
- **Codes défaut :** lus à la demande. Pas encore confirmé sur une vraie moto.
- Français et anglais, km/h et mph, °C et °F, prix en €, £, $ ou CHF, thèmes clair et sombre, mode démo avec données simulées.

> ⚠️ **Alertes radars et loi.** Les règles changent selon le pays. La Suisse interdit ces alertes, et l'Allemagne interdit au conducteur de les utiliser. Afficher une zone plutôt qu'une position peut ne pas y suffire. Vérifiez la loi du pays où vous roulez et, dans le doute, désactivez les zones de danger (Réglages → Zones de danger). Ceci n'est pas un avis juridique.

### Prérequis

- Une moto **Zero Gen3**. Testé sur une seule Zero S Gen3.
- Un **téléphone sous Android 8 ou plus récent (10 ou plus recommandé)**, avec **Bluetooth 5.0 minimum**, Google Maps et les services Google. Testé sur un Galaxy XCover 5 (Android 14, Bluetooth 5.0). Un Galaxy J5 (Android 7.1, Bluetooth 4.1) a été refusé par la moto.
- Un téléphone pour le piloter : iPhone (Safari) ou Android (Chrome), partage de connexion activé. Testé sur un iPhone 17 Pro (iOS 27.3.1). L'appli peut aussi fonctionner seule, sur un unique téléphone Android.

### Installation

1. Installer l'APK sur le téléphone Android, ouvrir l'appli et choisir « Relais pour un autre téléphone ». L'assistant passe en revue le partage de connexion, les autorisations et l'adresse à ouvrir.
2. Sur votre téléphone, ouvrir l'adresse affichée par le relais. La page d'installation explique comment installer le certificat du relais, puis ouvre la page sécurisée.
3. Ajouter la page sécurisée à l'écran d'accueil, l'ouvrir depuis son icône et saisir le code affiché sur le relais.
4. Appairer la moto : contact mis, béquille sortie, appuyer 1 seconde sur **MODE**, puis *Préférences* → *Bluetooth* → **Pairing : Yes**. Saisir sur l'Android le code à 6 chiffres affiché par le tableau de bord.

⚠️ **La moto ne garde qu'un seul appareil appairé.** Appairer le relais déconnecte l'appli Zero officielle, jusqu'à ce que votre téléphone soit de nouveau appairé.

### Limites connues

- Les limites de vitesse dépendent d'OpenStreetMap, qui est incomplet.
- Les flèches dépendent des icônes des notifications de Google Maps, que Google peut changer.
- La chaleur et la charge permanente usent la batterie du téléphone relais : limiter sa charge à 80 % s'il le permet.
- Google Maps n'est plus mis à jour sur Android 8 et 9 : le guidage peut cesser d'y fonctionner. Jamais testé sur ces versions.
- Installation non vérifiée sur Android 15 et plus récents.

### Compilation

Sans Gradle : outils Android de Debian/Ubuntu (`android-sdk-platform-23 aapt apksigner zipalign dalvik-exchange proguard-cli`), puis `./build.sh`. Le générateur de la page a aussi besoin des icônes [Tabler](https://github.com/tabler/tabler-icons) (série « outline ») : indiquer leur dossier en haut de `tools_page.py`. La compilation lance un contrôle qualité bloquant (`qa/qa.sh`) ; `SKIP_QA=1 ./build.sh` le saute. Une clé de signature est créée à la première compilation : garder `relay.jks` et `relay.jks.pass` en lieu sûr et ne jamais les mettre dans le dépôt. Sans cette clé, aucune mise à jour ne s'installe sur une appli existante.

Détails techniques et historique des versions : [DETAILS.fr.md](DETAILS.fr.md). Règles de code : [CONVENTIONS.md](CONVENTIONS.md).

## Credits / Crédits

- Bike protocol / Protocole de la moto : [ToBeHH/esphome-zero-srf](https://github.com/ToBeHH/esphome-zero-srf), [Belkaar/ZeroBLE](https://github.com/Belkaar/ZeroBLE) (MIT). Format of some frames checked against / Format de certaines trames d'après [ZeroLogs](https://zerologs.bike) (no code reused / aucun code repris)
- Google Maps decoding and icon table / Décodage de Google Maps et table d'icônes : [Belkaar/ZeroNavBridge](https://github.com/Belkaar/ZeroNavBridge) (MIT)
- Icons / Icônes : [Tabler Icons](https://github.com/tabler/tabler-icons) (MIT)
- Map data, addresses and speed limits / Données de carte, adresses et limites : © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) (ODbL), through / via [Nominatim](https://nominatim.org), [Overpass API](https://overpass-api.de), overpass.private.coffee, [Geofabrik](https://download.geofabrik.de)
- Map backgrounds / Fonds de carte : OpenStreetMap ; HOT style, tiles by / tuiles [OSM France](https://www.openstreetmap.fr) ; OpenTopoMap, tiles by / tuiles [openmaps.fr](https://openmaps.fr/tile-usage-policy.html) (non-commercial use / usage non commercial)
- Route / Itinéraire : [Valhalla](https://github.com/valhalla/valhalla), server / serveur [FOSSGIS](https://www.fossgis.de)
- Weather / Météo : [Open-Meteo.com](https://open-meteo.com), data under / données sous licence [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) ; rain totals and headwind are computed from them / cumuls de pluie et vent de face calculés à partir de ces données. Non-commercial use only / Usage non commercial seulement
- French speed camera list / Liste des radars en France : [Ministère de l'Intérieur, data.gouv.fr](https://www.data.gouv.fr/datasets/liste-des-radars-fixes-en-france/), Licence Ouverte 2.0
- Libraries / Bibliothèques : [Bouncy Castle](https://www.bouncycastle.org) ; ProGuard 6.2.2 (GPL v2, build only / compilation seulement)
- Code checks / Contrôles du code : [Checkstyle](https://checkstyle.org) Google style configuration, adapted / configuration de style Google, adaptée (LGPL 2.1, `qa/checkstyle.xml`)

Third-party licences / Licences des projets repris : [NOTICE.txt](NOTICE.txt)

## Licence

MIT: see [LICENSE](LICENSE). Third-party components keep their own licences.

MIT : voir [LICENSE](LICENSE). Les composants tiers gardent leur propre licence.
