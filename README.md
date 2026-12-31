<p align="center"><img src="docs/icon.png" width="128" alt="Zero Gen3 Relay icon"></p>

<h1 align="center">Zero Gen3 Relay – v0.13.1</h1>

<p align="center"><b><a href="#english">English</a> · <a href="#français">Français</a></b></p>

## English

Android relay for Zero Gen3 motorcycles. A small Android phone rides in the tank storage compartment, talks to the bike over Bluetooth Low Energy and sends Google Maps directions to the bike's own dash. You control it from your phone's browser: nothing to install from an app store.

> Personal project, not affiliated with or endorsed by Zero Motorcycles. Provided as is. Use it at your own risk, and set your destination before you ride.

### The story

It started with a simple question: how do you get GPS directions on that beautiful dash?

I have an iPhone, and I did not want to buy a Mac and pay for an Apple developer membership just to build an app for myself. So a relay became the obvious answer: a small device that stays on the bike, talks to it, and serves a web page. The iPhone only needs its browser.

And the cheapest relay with Bluetooth, Wi-Fi, a GPS and Google Maps already inside is an Android phone: €25–30, left in the tank storage compartment for good.

That phone does nothing else, and it has no screen lock, so that it can wake up and start Google Maps by itself. Which raises the next question: what if it gets stolen? That is why protecting your data is part of the design:

- **Link with your phone:** encrypted (HTTPS), one paired phone at a time. An iPhone sharing its own hotspot is let in directly; any other device needs the code.
- **Relay app:** once your phone is paired, the app asks for a code whenever that phone is not connected.
- **Data:** trips, charges and positions stay in the app's private storage. This project has no server and no account. What outside services receive: [Network and trust](#network-and-trust).
- **Backups:** encrypted with a password (AES-256), on the relay's SD card. An optional copy can go to an online service such as Google Drive, so that it survives a theft.

This lowers the risk, it does not remove it: whoever holds the phone holds an unlocked device. Do not use your main Google account on it, keep no photos, messages or email there, and change your hotspot password if it is stolen.

**Used almost every day.** I ride with this app every time I take the bike, a 2025 Zero S, which is nearly every day. My own rides are the tests: what does not work on the road ends up in the [backlog](BACKLOG.md), then in the next version.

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

<p align="center"><img src="docs/how-it-works-en.png" width="800" alt="Your phone (web client, hotspot) talks to the Android relay (web server, Google Maps, no SIM card) over Wi-Fi in HTTPS. The relay talks to the bike over Bluetooth and is powered by it over USB."></p>

- **The relay is the server.** This Android phone stays on the bike. Bluetooth Low Energy links it to the bike, and USB powers it. It runs the app and Google Maps, keeps the logs, and serves the web page itself.
- **Your phone is the client.** It opens that page in its browser, with nothing to install from a store. Added to the home screen, the page also opens offline, with the last known data.
- **Your phone's hotspot is the network between them.** The relay joins it over Wi-Fi, and your phone opens the relay's local address on it, for example `https://172.20.10.14:8443`. This address must stay the same: see [step 1 of the installation](#1-on-the-relay-phone-android). The page is not on the internet, and no server is needed in between.

> 📵 **No SIM card in the relay.** It needs neither a SIM card nor a data plan: its internet access comes from your phone's hotspot. Leave the SIM slot empty, or turn mobile data off. Before version 0.12.6, a SIM card could make the relay show the wrong address and prevent the automatic guidance stop. The app now ignores the mobile network address.

### A relay first, not a phone app

This project is built around **a phone that stays on the bike all the time**. USB power tells it when the ignition is turned on or off. It connects by itself, and records trips and charges even when your own phone is not there. Without your phone's hotspot, it has no internet: the logs still fill up, but guidance, weather and address search need a connection.

**“On this phone” is a test mode, not a lasting solution.** The app can run on a single Android phone (“On this phone” in the assistant). This lets you try the app: bike status, address search, guidance on the dash. It is not meant for riding, and has never been tested on a real ride:

- **The phone can lock itself or go to sleep.** Android can then slow the app down or stop it: guidance can freeze or be abandoned, and so can tracking in general (bike status, trips, charges).
- **Ignition:** not detected, so trips are not recorded automatically.
- **Charges:** followed only while the phone stays within Bluetooth range.
- **Speed limit, danger zones and GPS speed on the dash:** not available, because the phone's GPS is only used when it is powered.
- **Bike status:** refreshed once a minute instead of every 5 seconds.

A dedicated relay avoids this: powered by the bike, without a screen lock, it stays awake and does nothing else.

Zero's own app had guidance on the dash too, as a beta feature, [discontinued in version 2.9.0](https://apps.apple.com/us/app/zero-motorcycles-nextgen/id1354186695) (December 2023). Zero gives no reason there. My guess, not a fact, but I have seen it with apps I designed with my teams in the past: a phone in a pocket, which locks itself, is not reliable enough for this. Energy saving makes it worse: depending on the brand, it can cut Bluetooth Low Energy in the background. It gave me plenty of headaches on IoT apps.

### Features

- **Navigation on the dash:** turn arrows, distance, street name, distance to destination and arrival time, taken from Google Maps notifications.
- **Speed limit** of the current road (OpenStreetMap), with optional offline areas.
- **Danger zones:** an alert on the dash and on the page. It shows a zone, never the position of a speed camera. **Official speed camera data: France only, optional.** Elsewhere, cameras mapped in OpenStreetMap can be turned on (off by default, uneven coverage).
- **Bike status:** battery, estimated range, riding mode, charging.
- **Logs:** trips (energy, weather, optional GPS track with GPX export), charges with cost, standing-start performance runs. Month calendar, year view, CSV export.
- **Where is my bike?** Last known position, with its source and time, kept on the relay and on your phone only.
- **Before you leave:** rain forecast along the route, delayed departure, estimated battery on arrival. The arrival time does not take traffic into account; once you ride, Google Maps does.
- **Works offline, away from the bike:** opened from its icon, the page shows the last known bike status and your past trips, charges and performance runs, with the date of the copy. The latest GPS tracks are kept too (2 MB at most). You can also prepare the next ride: search for an address or pick a recent one, check the route and the rain (your phone's internet is needed). Once sent, the destination waits for the relay up to 15 minutes, with the page kept open.
- **Fault codes:** read every 5 minutes while the bike is connected, or on request. A new code shows on the home page. The bike does answer, but a reply containing an actual code has not been checked yet.
- French and English (the other language is downloaded from the relay when you change it), km/h and mph, °C and °F, prices in €, £, $ or CHF, light and dark themes, demo mode with simulated data.

> ⚠️ **Speed camera alerts and the law.** The rules differ from country to country. Switzerland bans these alerts, and Germany bans drivers from using them. Showing a zone instead of a position may not be enough there. Check the law where you ride, and turn danger zones off if in doubt (Settings → Danger zones). This is not legal advice.

### Requirements

- A **Zero Gen3** motorcycle. Tested on a single bike, a 2025 Zero S.
- An **Android phone dedicated to the relay, with its own Google account**, Android 8 or later (10 or later recommended), with **Bluetooth 5.0 or later**, Google Maps and Google services. Tested on a Galaxy XCover 5 (Android 14, Bluetooth 5.0). A Galaxy J5 (Android 7.1, Bluetooth 4.1) was refused by the bike. **No SIM card** (see [How it works](#how-it-works)).
- A phone to control it: iPhone (Safari) or Android (Chrome), with its hotspot on. Tested on an iPhone 17 Pro (iOS 27.3.1).

### Installation

Two phones are involved: the **relay** (Android only) and **your phone** (iPhone or Android). Their roles: [How it works](#how-it-works).

**[Detailed guide: certificate, home screen icon, tests, troubleshooting](docs/INSTALL.md)**

> ⚠️ **Do not install the relay on your everyday phone.** The app is not designed for a phone that holds your main Google account, your messages and your photos. The relay phone has no screen lock and stays on the bike. The app needs notification access, which covers all the notifications of the phone, even if it only reads those of Google Maps and Waze. Play Protect may even block the installation. Use a spare Android phone, with a Google account created for it.

Only one Android phone? “On this phone” in step 1 lets you try the app (then skip step 2). It is a **test mode, not a lasting solution**: if the phone locks, guidance and tracking may stop. Why: [A relay first, not a phone app](#a-relay-first-not-a-phone-app).

#### 1. On the relay phone (Android)

1. Download the APK from the [Releases](../../releases) page and open it. Android asks to allow installation from this source: accept. “App blocked” message? See the note at the end of this step.
2. Open the app, choose **Relay for another phone** (recommended), then **iPhone** or **Android**.
3. Follow the assistant: turn on the hotspot of your phone, join it from the relay, then grant the permissions. Each step turns green when it is done.

   **Location: “Allow all the time” is needed.** Android 10 or later: Settings → Apps → Zero Gen3 Relay → Permissions → Location → **Allow all the time**, with precise location on. With “Allow only while using the app”, the relay can lose its position as soon as its app is no longer on screen: no GPS speed on the dash, arrival not detected. Since version 0.12.5, the step turns green only with this choice.
4. **iPhone: do not skip the “Fixed address” step.** In the relay's Wi-Fi settings, edit the iPhone's network → Advanced options → IP settings: **Static**. You choose the address: it only has to be free on your hotspot's network. The values below are **examples**, to adapt to your network:

   | Setting | What to enter | Example |
   |---|---|---|
   | IP address | The one you choose for the relay | `172.20.10.14` |
   | Gateway | Your phone's address on its hotspot | `172.20.10.1` |
   | Prefix length | The one of that network | `28` |
   | DNS 1 | Usually the same as the gateway | `172.20.10.1` |

5. The last screen shows the **address to open** and a **4-digit code**.

> **Why a fixed address?** The home screen icon points to it. Without it, the page works the first time, but the iPhone can give the relay another address at the next connection. The icon then no longer finds the relay. Any address will do: since version 0.12.7, the assistant ticks this step as soon as the address is fixed. If Android does not say so, check that “Static” is selected. No connection with your values? Go back to “DHCP” and open the address shown by the relay.
>
> Android hotspot: the assistant has no such step, because the values depend on the phone. If the address changes, create the icon again with the new one.

> **Android 13 or later: “Restricted setting” message?** Android blocks notification access for apps installed outside a store. Close the message, then open Settings → Apps → Zero Gen3 Relay → ⋮ → **Allow restricted settings**, and try again. The ⋮ menu only appears after the message has been shown once. The assistant repeats these steps on its permissions screen.

> **“App blocked to protect your device” message?** This comes from Google Play Protect, before the installation. In some countries, it blocks apps downloaded from a browser, a messaging app or a file manager when they ask for notification access. The relay needs this access to read the Google Maps directions. Two ways to install it (please [open an issue](../../issues) to tell what happened):
>
> 1. **From a computer:** turn on USB debugging on the phone, plug it in, then run `adb install` followed by the name of the APK file. Turn USB debugging off afterwards. Not confirmed yet on a blocked phone.
> 2. **Without a computer:** Play Store → your profile picture → Play Protect → ⚙ → turn off app scanning, install the APK, then **turn scanning back on at once**. This is how the author installed it on his own relay. The phone is less protected in the meantime: only do this on a phone dedicated to the relay, with the APK from this repository.
>
> This is one more reason to use a **dedicated phone with a separate Google account**: your main account, photos and messages are not on it.
>
> Google's explanation: [Play Protect warnings](https://developers.google.com/android/play-protect/warning-dev-guidance).

#### 2a. On your phone: iPhone

1. Keep Settings → Personal Hotspot open until the relay is connected.
2. In **Safari**, open the address shown by the relay (`http://…:8080`), tap **Download the certificate (iPhone)**, then **Allow**.
3. In the **Settings app**: **Profile Downloaded**, at the top → **Install**.
4. Still in Settings: General → About → **Certificate Trust Settings** → turn on **Zero Gen3 Relay CA**. Without this, Safari reports the page as not secure.
5. Back in Safari, open the **https** link of the page, then Share → **Add to Home Screen**, with **Open as Web App** on.
6. Always use this **new icon**. If it asks for the code, enter the one shown by the relay.

#### 2b. On your phone: Android

Not tested on a real phone yet: menu names vary by brand.

1. Turn on the Wi-Fi hotspot, and turn off its automatic switch-off if there is one.
2. In **Chrome**, open the address shown by the relay (`http://…:8080`) and tap **Download the certificate (Android)**.
3. Settings → Security → Encryption & credentials → Install a certificate → **CA certificate**, then pick the file.
4. Back in Chrome, open the **https** link and enter the code shown by the relay.
5. Menu ⋮ → **Add to Home screen**.

> **Why a certificate?** The relay creates it itself, to encrypt the link between your two phones. Check that its fingerprint matches the one shown in the relay's Settings.

#### 3. Pair the bike

1. Close the official Zero app: the bike accepts only one Bluetooth connection at a time.
2. Ignition on, kickstand down, hold **MODE** for 1 second, then *Preferences* → *Bluetooth* → **Pairing: Yes**.
3. Enter the 6-digit code from the dash on the relay phone.

⚠️ **The bike remembers only one paired device.** Pairing the relay disconnects the official Zero app until you pair your phone again.

#### 4. Check

On the home page, the bike shows **Connected** and the battery level appears. Then send a destination from the GPS tab: the directions show on the dash. All the tests, one by one: [guide, section 3](docs/INSTALL.md#3-test).

| Problem | What to check |
|---|---|
| The page does not open | Hotspot on, relay connected to it, address still the same (relay Settings) |
| “Not secure” or certificate error | iPhone: step 2a.4. Android: step 2b.3 |
| The relay does not find the hotspot | **Ignition on first**, wait about 10 seconds, then turn the hotspot on. Details: [guide, section 4](docs/INSTALL.md#4-troubleshooting) |
| No directions on the dash | Notification access on the relay (step 1), destination sent from the page |

### Updating

**From your phone (easiest)**

1. Download the new APK from the [Releases](../../releases) page, on your phone.
2. Switch the bike off. No guidance or performance measurement running.
3. On the page, **Relay** tab → **App** → **Update the app…**, then choose the `.apk` file.
4. Confirm on the relay screen. The first time, turn on “Allow from this source”.
5. The relay restarts and the page reconnects by itself. If **Update** appears at the top of the page, tap it to reload the page.

**From the relay phone:** download the APK from Releases and open it, as for the first installation.

Do not uninstall the old version: settings, pairing and logs would be lost. The relay refuses a file that is older or signed with another key.

### Known limits

- On a single phone (“On this phone”), for tests only: guidance and tracking may stop if the phone locks.
- Speed limits depend on OpenStreetMap, which is incomplete.
- Turn arrows depend on Google Maps notification icons, which Google can change.
- Google Maps distances in imperial units (feet, yards, miles) are read correctly since version 0.12.7, but not checked yet on a real ride.
- Heat and constant charging wear the relay phone's battery: limit its charge to 80% if it allows it.
- Google Maps no longer gets updates on Android 8 and 9: guidance may stop working there. Never tested on these versions.
- Installation on Android 15 or later has not been checked.

### Network and trust

- **No server of this project:** no account, no API key, no ads, no analytics, no telemetry. The code is open, so you can check it.
- **Outside services contacted**, by the relay or by the page, for the matching feature:

| Service | What for | What it receives |
|---|---|---|
| Google (Maps, Android address search) | Guidance, addresses | Destination, position |
| OpenStreetMap (Nominatim, Overpass, map tiles), OSM France, openmaps.fr | Addresses, speed limits, map background | Address typed, area around the position |
| Valhalla (FOSSGIS) | Route preview | Start and destination |
| Open-Meteo | Weather | Position during a trip, points along a planned route |
| Geofabrik, data.gouv.fr | Offline speed limits, French speed cameras | Region or file requested |
| Service you choose (Google Drive…), optional | External copy of the backup | The encrypted file |

- **Safest option: build the APK yourself** from this repository (see [Build](#build)). You then know exactly what is installed, and it is signed with your own key. An APK signed with another key cannot replace the installed one: make a backup, uninstall, install, then restore.

### Build

No Gradle: Debian/Ubuntu Android tools (`android-sdk-platform-23 aapt apksigner zipalign dalvik-exchange proguard-cli`), then `./build.sh`. The page generator also needs the [Tabler](https://github.com/tabler/tabler-icons) outline icons: set their folder at the top of `tools_page.py`. The build runs a blocking quality check (`qa/qa.sh`); `SKIP_QA=1 ./build.sh` skips it. A signing key is created on the first build: keep `relay.jks` and `relay.jks.pass` safe and never commit them. Without that key, updates cannot be installed over an existing app.

Tests, after a build: `./test/unit.sh` for the app, `python3 test/page/run.py` for the page (Python, Playwright and Chromium; about 25 minutes).

Technical details and version history: [DETAILS.md](DETAILS.md). What is left to do: [BACKLOG.md](BACKLOG.md). Coding rules (in French): [CONVENTIONS.md](CONVENTIONS.md).

## Français

Relais Android pour motos Zero Gen3. Un petit téléphone Android voyage dans le coffre réservoir, dialogue avec la moto en Bluetooth basse consommation et envoie le guidage Google Maps sur le tableau de bord d'origine. Tout se pilote depuis le navigateur de votre téléphone : rien à installer depuis un magasin d'applications.

> Projet personnel, sans lien avec Zero Motorcycles ni approbation de sa part. Fourni tel quel, à utiliser sous votre responsabilité. Saisissez votre destination avant de rouler.

### L'histoire

Tout part d'une question simple : comment avoir un GPS sur ce bel écran ?

J'ai un iPhone, et je ne voulais pas acheter un Mac ni payer un abonnement développeur Apple juste pour me faire une application. La solution d'un relais s'est donc imposée : un petit appareil qui reste sur la moto, dialogue avec elle et fournit une page web. L'iPhone n'a besoin que de son navigateur.

Et le relais le moins cher, avec Bluetooth, Wi-Fi, GPS et Google Maps déjà dedans, c'est un téléphone Android : 25 à 30 €, laissé en permanence dans le coffre réservoir de la moto.

Ce téléphone ne sert qu'à cela, et il n'a pas de verrouillage d'écran, pour pouvoir se réveiller et lancer Google Maps tout seul. D'où la question suivante : et si on le vole ? La protection de vos données fait donc partie de la conception :

- **Liaison avec votre téléphone :** chiffrée (HTTPS), un seul téléphone associé à la fois. L'iPhone qui partage sa propre connexion est admis directement ; tout autre appareil doit saisir le code.
- **Appli du relais :** une fois votre téléphone associé, l'appli demande un code dès que ce téléphone n'est pas connecté.
- **Données :** trajets, charges et positions restent dans l'espace privé de l'appli. Le projet n'a ni serveur ni compte. Ce que reçoivent les services extérieurs : [Réseau et confiance](#réseau-et-confiance).
- **Sauvegardes :** chiffrées avec un mot de passe (AES-256), sur la carte SD du relais. Une copie facultative peut aller dans un service en ligne comme Google Drive, pour survivre à un vol.

Le risque est réduit, pas supprimé : celui qui a le téléphone en main a un appareil déverrouillé. Ne pas y utiliser votre compte Google principal, n'y garder ni photos, ni messages, ni e-mails, et changer le mot de passe de votre partage de connexion en cas de vol.

**Utilisée presque tous les jours.** Je me sers de l'appli chaque fois que je prends la moto, une Zero S de 2025, donc presque tous les jours. Mes propres trajets servent de tests : ce qui ne marche pas sur la route finit dans le [backlog](BACKLOG.fr.md), puis dans la version suivante.

### Captures d’écran

<p align="center"><img src="docs/screenshots/bike-dash.jpg" width="600" alt="Guidage sur le tableau de bord de la moto"><br><sub>Guidage sur le tableau de bord de la moto</sub></p>

<table>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/home-fr.png" width="260" alt="Accueil"><br><sub>Accueil</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/relay-fr.png" width="260" alt="Relais"><br><sub>Relais</sub></td>
</tr>
<tr>
<td align="center" width="50%"><img src="docs/screenshots/gps-weather-fr.png" width="260" alt="Destination, météo"><br><sub>Destination, météo</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/gps-departure-fr.png" width="260" alt="Départ différé"><br><sub>Départ différé</sub></td>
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

<p align="center"><img src="docs/how-it-works-fr.png" width="800" alt="Votre téléphone (client web, partage de connexion) échange avec le relais Android (serveur web, Google Maps, sans carte SIM) en Wi-Fi et HTTPS. Le relais échange avec la moto en Bluetooth et est alimenté par elle en USB."></p>

- **Le relais est le serveur.** Ce téléphone Android reste sur la moto. Il lui est relié en Bluetooth Low Energy, et alimenté par elle en USB. Il fait tourner l'appli et Google Maps, garde les journaux et fournit lui-même la page web.
- **Votre téléphone est le client.** Il ouvre cette page dans son navigateur, sans rien installer depuis un magasin d'applications. Ajoutée à l'écran d'accueil, la page s'ouvre aussi hors ligne, avec les dernières données connues.
- **Le partage de connexion de votre téléphone est le réseau entre les deux.** Le relais le rejoint en Wi-Fi, et votre téléphone y ouvre l'adresse locale du relais, par exemple `https://172.20.10.14:8443`. Cette adresse ne doit pas changer : voir l'[étape 1 de l'installation](#1-sur-le-téléphone-relais-android). La page n'est pas sur internet, et aucun serveur intermédiaire n'est nécessaire.

> 📵 **Pas de carte SIM dans le relais.** Il n'a besoin ni de carte SIM ni de forfait : son accès à internet vient du partage de connexion de votre téléphone. Laisser l'emplacement SIM vide, ou couper les données mobiles. Avant la version 0.12.6, une carte SIM pouvait faire afficher la mauvaise adresse et empêcher l'arrêt automatique du guidage. L'appli ignore maintenant l'adresse du réseau mobile.

### Un relais avant tout, pas une appli de téléphone

Le projet est conçu autour d'**un téléphone qui reste en permanence sur la moto**. L'alimentation USB lui dit quand le contact est mis ou coupé. Il se connecte seul, et enregistre les trajets et les charges même quand votre téléphone n'est pas là. Sans le partage de connexion de votre téléphone, il n'a pas internet : les journaux continuent de se remplir, mais le guidage, la météo et la recherche d'adresses ont besoin d'une connexion.

**« Sur ce téléphone » est un mode de test, pas une solution pérenne.** L'appli peut fonctionner sur un unique téléphone Android (« Sur ce téléphone » dans l'assistant). Cela permet de l'essayer : état de la moto, recherche d'adresses, guidage sur le tableau de bord. Ce mode n'est pas fait pour rouler, et n'a jamais été testé en roulant :

- **Le téléphone peut se verrouiller ou se mettre en veille.** Android peut alors ralentir l'appli ou l'arrêter : le guidage peut se bloquer ou être abandonné, comme le suivi en général (état de la moto, trajets, charges).
- **Contact :** non détecté, donc pas d'enregistrement automatique des trajets.
- **Charges :** suivies seulement tant que le téléphone reste à portée Bluetooth.
- **Limite de vitesse, zones de danger et vitesse GPS sur le tableau de bord :** indisponibles, car le GPS du téléphone n'est utilisé que s'il est alimenté.
- **État de la moto :** actualisé une fois par minute au lieu de toutes les 5 secondes.

Un relais dédié évite cela : alimenté par la moto, sans verrouillage d'écran, il reste éveillé et ne fait rien d'autre.

L'appli de Zero proposait aussi le guidage sur le tableau de bord, en version bêta, [arrêtée dans la version 2.9.0](https://apps.apple.com/us/app/zero-motorcycles-nextgen/id1354186695) (décembre 2023). Zero n'en donne pas la raison. C'est mon hypothèse, pas un fait, mais je l'ai constaté sur des applis que j'ai conçues avec mes équipes par le passé : un téléphone dans la poche, qui se verrouille, n'est pas assez fiable pour cela. L'économie d'énergie aggrave les choses : selon la marque, elle peut couper le Bluetooth basse consommation en arrière-plan. Cela m'a bien pris la tête sur des applis IoT.

### Fonctions

- **Guidage sur le tableau de bord :** flèches, distance, rue, distance restante et heure d'arrivée, d'après les notifications de Google Maps.
- **Limite de vitesse** de la route actuelle (OpenStreetMap), avec zones hors ligne en option.
- **Zones de danger :** alerte sur le tableau de bord et sur la page. Une zone est indiquée, jamais la position d'un radar. **Données radars officielles : France seulement, facultatives.** Ailleurs, les radars présents dans OpenStreetMap peuvent être activés (désactivés par défaut, couverture inégale).
- **État de la moto :** batterie, autonomie estimée, mode de conduite, charge.
- **Journaux :** trajets (énergie, météo, trace GPS en option avec export GPX), charges avec leur coût, mesures de départ arrêté. Calendrier du mois, vue année, export CSV.
- **Où est ma moto ?** Dernière position connue, avec son origine et son heure, gardée seulement sur le relais et sur votre téléphone.
- **Avant de partir :** pluie prévue sur l'itinéraire, départ différé, batterie estimée à l'arrivée. L'heure d'arrivée ne tient pas compte de la circulation ; une fois en route, Google Maps le fait.
- **Utilisable hors ligne, loin de la moto :** ouverte par son icône, la page montre le dernier état connu de la moto et vos trajets, charges et performances passés, avec la date de la copie. Les tracés GPS les plus récents sont gardés aussi (2 Mo au maximum). Vous pouvez aussi préparer la prochaine sortie : chercher une adresse ou en reprendre une récente, vérifier l'itinéraire et la pluie (internet nécessaire sur votre téléphone). Une fois envoyée, la destination attend le relais 15 minutes au plus, page gardée ouverte.
- **Codes défaut :** lus toutes les 5 minutes moto connectée, ou à la demande. Un nouveau code s'affiche sur l'accueil. La moto répond bien, mais une réponse contenant un vrai code n'a pas encore été vérifiée.
- Français et anglais (l'autre langue est téléchargée depuis le relais au moment du changement), km/h et mph, °C et °F, prix en €, £, $ ou CHF, thèmes clair et sombre, mode démo avec données simulées.

> ⚠️ **Alertes radars et loi.** Les règles changent selon le pays. La Suisse interdit ces alertes, et l'Allemagne interdit au conducteur de les utiliser. Afficher une zone plutôt qu'une position peut ne pas y suffire. Vérifiez la loi du pays où vous roulez et, dans le doute, désactivez les zones de danger (Réglages → Zones de danger). Ceci n'est pas un avis juridique.

### Prérequis

- Une moto **Zero Gen3**. Testé sur une seule moto, une Zero S de 2025.
- Un **téléphone Android dédié au relais, avec son propre compte Google**, sous Android 8 ou plus récent (10 ou plus recommandé), avec **Bluetooth 5.0 minimum**, Google Maps et les services Google. Testé sur un Galaxy XCover 5 (Android 14, Bluetooth 5.0). Un Galaxy J5 (Android 7.1, Bluetooth 4.1) a été refusé par la moto. **Sans carte SIM** (voir [Principe](#principe)).
- Un téléphone pour le piloter : iPhone (Safari) ou Android (Chrome), partage de connexion activé. Testé sur un iPhone 17 Pro (iOS 27.3.1).

### Installation

Deux téléphones sont utilisés : le **relais** (Android seulement) et **votre téléphone** (iPhone ou Android). Leurs rôles : [Principe](#principe).

**[Guide détaillé : certificat, icône sur l'écran d'accueil, tests, dépannage](docs/INSTALL.fr.md)**

> ⚠️ **N'installez pas le relais sur votre téléphone de tous les jours.** L'appli n'est pas conçue pour un téléphone qui contient votre compte Google principal, vos messages et vos photos. Le téléphone relais n'a pas de verrouillage d'écran et reste sur la moto. L'appli a besoin de l'accès aux notifications, qui couvre toutes celles du téléphone, même si elle ne lit que celles de Google Maps et de Waze. Play Protect peut même bloquer l'installation. Utilisez un téléphone Android de côté, avec un compte Google créé pour lui.

Un seul téléphone Android ? « Sur ce téléphone », à l'étape 1, permet d'essayer l'appli (sauter alors l'étape 2). C'est un **mode de test, pas une solution pérenne** : si le téléphone se verrouille, le guidage et le suivi peuvent s'arrêter. Pourquoi : [Un relais avant tout, pas une appli de téléphone](#un-relais-avant-tout-pas-une-appli-de-téléphone).

#### 1. Sur le téléphone relais (Android)

1. Télécharger l'APK depuis la page [Releases](../../releases) et l'ouvrir. Android demande d'autoriser l'installation depuis cette source : accepter. Message « Application bloquée » ? Voir la note à la fin de cette étape.
2. Ouvrir l'appli, choisir **Relais pour un autre téléphone** (recommandé), puis **iPhone** ou **Android**.
3. Suivre l'assistant : activer le partage de connexion de votre téléphone, s'y connecter depuis le relais, puis accorder les autorisations. Chaque étape passe au vert quand elle est faite.

   **Localisation : « Toujours autoriser » est nécessaire.** Android 10 ou plus récent : Paramètres → Applications → Zero Gen3 Relay → Autorisations → Position → **Toujours autoriser**, avec la position exacte activée. Avec « Seulement si l'appli est utilisée », le relais peut perdre sa position dès que son appli n'est plus à l'écran : pas de vitesse GPS sur le tableau de bord, arrivée non détectée. Depuis la version 0.12.5, l'étape ne passe au vert qu'avec ce choix.
4. **iPhone : ne pas sauter l'étape « Adresse fixe ».** Dans les réglages Wi-Fi du relais, modifier le réseau de l'iPhone → Options avancées → Paramètres IP : **Statique**. C'est vous qui choisissez l'adresse : elle doit seulement être libre sur le réseau de votre partage de connexion. Les valeurs ci-dessous sont des **exemples**, à adapter à votre réseau :

   | Réglage | À saisir | Exemple |
   |---|---|---|
   | Adresse IP | Celle que vous choisissez pour le relais | `172.20.10.14` |
   | Passerelle | L'adresse de votre téléphone sur son partage | `172.20.10.1` |
   | Longueur du préfixe | Celle de ce réseau | `28` |
   | DNS 1 | En général, la même que la passerelle | `172.20.10.1` |

5. Le dernier écran affiche l'**adresse à ouvrir** et un **code à 4 chiffres**.

> **Pourquoi une adresse fixe ?** L'icône de l'écran d'accueil pointe dessus. Sans elle, la page fonctionne la première fois, mais l'iPhone peut donner une autre adresse au relais à la connexion suivante. L'icône ne trouve alors plus le relais. Toute adresse convient : depuis la version 0.12.7, l'assistant coche cette étape dès que l'adresse est fixe. Si Android ne l'indique pas, vérifier que « Statique » est choisi. Pas de connexion avec vos valeurs ? Revenir en « DHCP » et ouvrir l'adresse affichée par le relais.
>
> Partage depuis un Android : l'assistant n'a pas cette étape, car les valeurs dépendent du téléphone. Si l'adresse change, recréer l'icône avec la nouvelle.

> **Android 13 ou plus récent : message « Paramètre restreint » ?** Android bloque l'accès aux notifications des applis installées hors d'un magasin. Fermer le message, puis ouvrir Paramètres → Applications → Zero Gen3 Relay → ⋮ → **Autoriser les paramètres restreints**, et réessayer. Le menu ⋮ n'apparaît qu'après avoir vu ce message une fois. L'assistant rappelle ces étapes sur son écran des autorisations.

> **Message « Application bloquée pour protéger votre appareil » ?** Il vient de Google Play Protect, avant l'installation. Dans certains pays, il bloque les applis téléchargées par un navigateur, une messagerie ou un gestionnaire de fichiers quand elles demandent l'accès aux notifications. Le relais a besoin de cet accès pour lire le guidage de Google Maps. Deux façons de l'installer (merci d'[ouvrir une issue](../../issues) pour dire ce que cela donne) :
>
> 1. **Depuis un ordinateur :** activer le débogage USB du téléphone, le brancher, puis lancer `adb install` suivi du nom du fichier APK. Couper ensuite le débogage USB. Pas encore confirmé sur un téléphone bloqué.
> 2. **Sans ordinateur :** Play Store → votre photo de profil → Play Protect → ⚙ → couper l'analyse des applis, installer l'APK, puis **rallumer l'analyse aussitôt**. C'est ainsi que l'auteur l'a installée sur son propre relais. Le téléphone est moins protégé pendant ce temps : à faire seulement sur un téléphone dédié au relais, avec l'APK de ce dépôt.
>
> C'est une raison de plus d'utiliser un **téléphone dédié avec un compte Google séparé** : votre compte principal, vos photos et vos messages n'y sont pas.
>
> L'explication de Google : [avertissements de Play Protect](https://developers.google.com/android/play-protect/warning-dev-guidance).

#### 2a. Sur votre téléphone : iPhone

1. Garder Réglages → Partage de connexion ouvert jusqu'à ce que le relais soit connecté.
2. Dans **Safari**, ouvrir l'adresse affichée par le relais (`http://…:8080`), toucher **Télécharger le certificat (iPhone)**, puis **Autoriser**.
3. Dans l'**app Réglages** : **Profil téléchargé**, tout en haut → **Installer**.
4. Toujours dans Réglages : Général → Informations → **Réglages des certificats** → activer **Zero Gen3 Relay CA**. Sans cela, Safari signale la page comme non sécurisée.
5. Revenir dans Safari, ouvrir le lien **https** de la page, puis Partager → **Sur l'écran d'accueil**, avec **Ouvrir comme app web** activé.
6. Toujours utiliser cette **nouvelle icône**. Si elle demande le code, saisir celui affiché par le relais.

#### 2b. Sur votre téléphone : Android

Pas encore testé sur un vrai téléphone : le nom des menus varie selon la marque.

1. Activer le point d'accès Wi-Fi, et couper son arrêt automatique s'il existe.
2. Dans **Chrome**, ouvrir l'adresse affichée par le relais (`http://…:8080`) et toucher **Télécharger le certificat (Android)**.
3. Paramètres → Sécurité → Chiffrement et identifiants → Installer un certificat → **Certificat CA**, puis choisir le fichier.
4. Revenir dans Chrome, ouvrir le lien **https** et saisir le code affiché par le relais.
5. Menu ⋮ → **Ajouter à l'écran d'accueil**.

> **Pourquoi un certificat ?** Le relais le crée lui-même, pour chiffrer la liaison entre vos deux téléphones. Vérifier que son empreinte est celle affichée dans les Réglages du relais.

#### 3. Appairer la moto

1. Fermer l'appli Zero officielle : la moto n'accepte qu'une connexion Bluetooth à la fois.
2. Contact mis, béquille sortie, appuyer 1 seconde sur **MODE**, puis *Préférences* → *Bluetooth* → **Pairing : Yes**.
3. Saisir sur le téléphone relais le code à 6 chiffres affiché par le tableau de bord.

⚠️ **La moto ne garde qu'un seul appareil appairé.** Appairer le relais déconnecte l'appli Zero officielle, jusqu'à ce que votre téléphone soit de nouveau appairé.

#### 4. Vérifier

Sur l'accueil de la page, la moto est **Connectée** et le niveau de batterie s'affiche. Envoyer ensuite une destination depuis l'onglet GPS : les indications apparaissent sur le tableau de bord. Tous les tests, un par un : [guide, section 3](docs/INSTALL.fr.md#3-tester).

| Problème | À vérifier |
|---|---|
| La page ne s'ouvre pas | Partage de connexion actif, relais connecté, adresse toujours la même (Réglages du relais) |
| « Non sécurisé » ou erreur de certificat | iPhone : étape 2a.4. Android : étape 2b.3 |
| Le relais ne trouve pas le partage de connexion | **Mettre d'abord le contact**, attendre une dizaine de secondes, puis activer le partage. Détails : [guide, section 4](docs/INSTALL.fr.md#4-en-cas-de-problème) |
| Rien sur le tableau de bord | Accès aux notifications sur le relais (étape 1), destination envoyée depuis la page |

### Mettre à jour

**Depuis votre téléphone (le plus simple)**

1. Télécharger le nouvel APK depuis la page [Releases](../../releases), sur votre téléphone.
2. Couper le contact de la moto. Aucun guidage ni mesure de performance en cours.
3. Sur la page, onglet **Relais** → **Appli** → **Mettre à jour l'appli…**, puis choisir le fichier `.apk`.
4. Confirmer sur l'écran du relais. La première fois, activer « Autoriser depuis cette source ».
5. Le relais redémarre et la page se reconnecte seule. Si **Mettre à jour** apparaît en haut de la page, appuyer dessus pour la recharger.

**Depuis le téléphone relais :** télécharger l'APK depuis Releases et l'ouvrir, comme à la première installation.

Ne pas désinstaller l'ancienne version : les réglages, l'association et les journaux seraient perdus. Le relais refuse un fichier plus ancien ou signé avec une autre clé.

### Limites connues

- Sur un seul téléphone (« Sur ce téléphone »), pour des tests uniquement : le guidage et le suivi peuvent s'arrêter si le téléphone se verrouille.
- Les limites de vitesse dépendent d'OpenStreetMap, qui est incomplet.
- Les flèches dépendent des icônes des notifications de Google Maps, que Google peut changer.
- Les distances de Google Maps en unités impériales (pieds, yards, miles) sont bien lues depuis la version 0.12.7, mais pas encore vérifiées en roulant.
- La chaleur et la charge permanente usent la batterie du téléphone relais : limiter sa charge à 80 % s'il le permet.
- Google Maps n'est plus mis à jour sur Android 8 et 9 : le guidage peut cesser d'y fonctionner. Jamais testé sur ces versions.
- Installation non vérifiée sur Android 15 et plus récents.

### Réseau et confiance

- **Aucun serveur du projet :** ni compte, ni clé d'API, ni publicité, ni mesure d'audience, ni télémétrie. Le code est ouvert, vous pouvez le vérifier.
- **Services extérieurs contactés**, par le relais ou par la page, pour la fonction concernée :

| Service | Pour quoi faire | Ce qu'il reçoit |
|---|---|---|
| Google (Maps, recherche d'adresses d'Android) | Guidage, adresses | Destination, position |
| OpenStreetMap (Nominatim, Overpass, fonds de carte), OSM France, openmaps.fr | Adresses, limites de vitesse, fond de carte | Adresse saisie, zone autour de la position |
| Valhalla (FOSSGIS) | Aperçu de l'itinéraire | Départ et destination |
| Open-Meteo | Météo | Position pendant un trajet, points d'un itinéraire prévu |
| Geofabrik, data.gouv.fr | Limites hors ligne, radars français | Région ou fichier demandé |
| Service que vous choisissez (Google Drive…), facultatif | Copie externe de la sauvegarde | Le fichier chiffré |

- **Le plus sûr : compiler l'APK vous-même** à partir de ce dépôt (voir [Compilation](#compilation)). Vous savez alors exactement ce qui est installé, et il est signé avec votre propre clé. Un APK signé avec une autre clé ne peut pas remplacer celui déjà installé : faire une sauvegarde, désinstaller, installer, puis restaurer.

### Compilation

Sans Gradle : outils Android de Debian/Ubuntu (`android-sdk-platform-23 aapt apksigner zipalign dalvik-exchange proguard-cli`), puis `./build.sh`. Le générateur de la page a aussi besoin des icônes [Tabler](https://github.com/tabler/tabler-icons) (série « outline ») : indiquer leur dossier en haut de `tools_page.py`. La compilation lance un contrôle qualité bloquant (`qa/qa.sh`) ; `SKIP_QA=1 ./build.sh` le saute. Une clé de signature est créée à la première compilation : garder `relay.jks` et `relay.jks.pass` en lieu sûr et ne jamais les mettre dans le dépôt. Sans cette clé, aucune mise à jour ne s'installe sur une appli existante.

Tests, après une compilation : `./test/unit.sh` pour l'appli, `python3 test/page/run.py` pour la page (Python, Playwright et Chromium ; environ 25 minutes).

Détails techniques et historique des versions : [DETAILS.fr.md](DETAILS.fr.md). Ce qui reste à faire : [BACKLOG.fr.md](BACKLOG.fr.md). Règles de code (en français) : [CONVENTIONS.md](CONVENTIONS.md).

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
