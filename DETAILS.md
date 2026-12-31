# Zero Gen3 Relay – detailed behaviour and version history

Technical details and changes in each version. An older feature may have changed since: the most recent version is the reference. Overview, installation and build: see [README.md](README.md). **[Version française](DETAILS.fr.md)**

## First versions (0.2 to 0.4)

Kept as a record of the design choices. Several points have changed since, for example access over HTTPS and an Android client. How it works today: [README.md](README.md).

- **Bike link**: permanent BLE connection, with automatic reconnection. It reads the status (Status + LiveData) **every 5 s** when powered and not guiding (60 s on battery or during guidance), and the riding mode and maximum charge on connection, then every 5 min outside guidance (maximum charge: only when the bike is stationary).
- **Page for the iPhone**: `http://<Android IP>:8080`, to open in Safari (no need for Bluefy). Access protected by a 4-digit code, shown on the Android phone and in its notification.
- **Guidance**: on the iPhone, type an address, pick the right result and confirm. The Android phone starts Google Maps, then turns its guidance notifications into icons on the dash (frame type 31).
- **Release the bike**: drops the link on request.
- **Speed limit** (v0.2): the relay reads the limit of the current road from OpenStreetMap (`maxspeed` tag, through Overpass), using the phone's GPS, or the bike's as a fallback. It reads it again every 150 m, only when the relay is powered. During guidance it is shown at the end of the dash text (`Limit. : 50 km/h`), and can be turned off from the page. It needs internet (iPhone hotspot). OpenStreetMap coverage is incomplete: with no known limit, the dash shows `Limit. : – km/h` (v0.9.25). Servers, position and status line: see v0.9.23 and v0.9.24.
- **Power** (v0.2): the bike's USB sockets are only powered with the ignition on, so the relay works in four modes:
  - *full* (powered): reads every 5 s;
  - *eco* (on battery, bike reachable, for example while charging): reads every 60 s;
  - *standby* (bike unreachable for 2 min): one 90 s attempt every 5 min, phone asleep in between;
  - *off* (phone battery below 20%): nothing until the next time the ignition is turned on.

  The page shows the level and temperature of the phone's battery, in red above 45 °C.
- **Dash text** (v0.3): tuned from tests on the bike. Laid out on several lines: street (cut to one line of about 19 characters) / blank line / alert if any / limit (“Limit. : 50 km/h”). With no known limit: “Limit. : – km/h” (v0.9.25); limit box unticked: the street only. Accents, “·”, “–” and “!” are kept; other symbols are removed (a leading ⚠ made the whole text disappear). Words cut at 16 characters, 53 characters in total; with no alert, the street can take 2 lines. The current street, never displayed, is sent empty.
- **iPhone page** (v0.3): home screen with, under the battery ring, the state of the iPhone ↔ relay link (left) and a GPS button (right) that opens the screen for searching an address and sending it to the bike. Opened anywhere other than on the relay (port 8080), the page switches to demo mode with simulated data, to judge its look.
- **Route restrictions** (v0.3): two boxes on the GPS screen, “Avoid tolls” and “Avoid motorways and expressways”, ticked by default and stored on the Android phone. They are passed to Google Maps when guidance starts (parameter `avoid=t` / `avoid=h`). Google decides what counts as a motorway: expressways that are not motorways may not be avoided (to be checked on a real trip).
- **Android screen** (v0.3): same style as the iPhone page. From top to bottom: bike state (coloured dot, battery, relay mode); “On the iPhone” with the address to open (tap to copy) and the code in large type; card for the current guidance; “Setup” in 5 steps ticked automatically, with an “Allow” button on each missing step (folded when everything is ready); bike actions (Release / Resume depending on the state, Forget with confirmation); folded log with Share / Copy and the last 15 lines. The log can also be exported from the iPhone (“…” → Export the log). The destination entered is not written to the log.
- **Checks before and after sending** (v0.3): 1) full address and OpenStreetMap mini-map (loaded by the iPhone) + “View in Apple Maps” link; 2) “View the route in Google Maps” link on the iPhone, with the same destination and restrictions (the route may differ with traffic); 3) from the first Google Maps notification on the Android phone, the iPhone shows the duration, distance and arrival time chosen, with “OK” or “Cancel guidance” (stops the display on the bike; Google Maps carries on on the Android phone). With no notification after 45 s, a message asks you to check the Android phone.
- **Two uses** (v0.4): on first launch, an assistant offers “On this phone” or “Relay for iPhone”. Since 0.12.6, “On this phone” is a test mode only.
  - *On this phone*: the app shows the same page as the iPhone directly (no code), on the handlebar or in your pocket, using the phone's own internet connection. The ⚙ button opens the Settings. Map and Google Maps links open in the phone's apps.
  - *Relay for iPhone*: guided steps with live checks (iPhone hotspot, Wi-Fi connection, fixed address 172.20.10.14, permissions, Xiaomi advice), then the address and code to enter in Safari.
  - The assistant can be run again from the Settings (“Run the assistant again”). The code is never asked for by the page shown inside the app itself (127.0.0.1); it remains mandatory for any other device.
- **Silent bike** (v0.3): after 6 read requests in a row without a reply (≈ 2 s each), the relay reconnects over Bluetooth and shows “The bike no longer answers: turn the ignition off and on again” on the iPhone, on the Android screen and in the notification, until the bike's next reply. Navigation screen frames do not count (they do not necessarily call for a reply).
- **Bluetooth priority** (v0.3): high during guidance (more responsive directions), balanced the rest of the time (saves battery). The change is written to the log.
- **Fixed address** (recommended): the iPhone hotspot uses 172.20.10.x addresses. To keep the relay's address from changing, set a static IP for that network on the Android phone: IP 172.20.10.14, gateway 172.20.10.1, prefix length 28, DNS 172.20.10.1 (details on the Android screen, “On the iPhone” card → “Always the same address”). Then save http://172.20.10.14:8080 as a favourite on the iPhone.

## Version history

Most recent version first. Versions 0.2 to 0.4 are described in “First versions”.

### v0.13.1 – Visible loading, animated map, letters on the dash

- Route (GPS tab): as soon as you tap, grey bars replace the rain, arrival, battery and distance. Before, the old value stayed on screen for about 5 s.
- Map: grey streets as soon as you tap, then start and destination framed, a dotted line with a moving dot during the calculation, and finally the track drawn from start to end in 0.8 s. New calculation: the old track is dimmed. Nothing moves if the phone is set to “Reduce motion”.
- Faster calculation: position requested from the address search on, reused for a new calculation (5 min). Calculation limited to 10 s, then “Route unavailable”.
- Grey bars also for: address search, recent destinations without a copy, nearby zones, fault codes, recovery code, relay log, trip map. A sheen crosses all the bars.
- Dash: one table of letters per language (`assets/lang/dash.xx.json`, 30 letters from the Unicode CLDR) replaces those it does not show, “œ” becomes “oe”. Before, “œ” was removed: “Sacré-Cur”. The letters é, ç, ß, ä, ñ, å, ø, æ are sent as they are, until tested on the bike (`DashLetters`).
- Settings, “Dashboard display test”: “Text” list, with seven groups of letters sent without replacement, to see which ones the bike shows.
- Rule written in `CONVENTIONS.md`: during a call, never an old value nor an empty area. Tests: `test/page/chargements.py` slows down each call; `qa/textes.py` checks that the tables of letters are complete.

### v0.13.0 – Texts in language files

- Nothing new on screen: this version prepares for more languages. French and English are still the only two.
- All texts are out of the code: `assets/lang/page.xx.json` for the page (737 texts), `app.xx.json` for the relay app (761). The code only holds keys: `tr('odometer')`, `t("connected")`. Adding a language takes these two files and the installation page, without changing the code.
- The relay keeps every language; the phone only receives one, already placed in the page (`PageLang`), offline copy included. Changing the language downloads the other file from the relay; out of reach of the relay, the change is refused with a message.
- Language served: the one already chosen on this phone (`zgLang` cookie), otherwise the phone's own, otherwise English.
- Blocking check (`qa/textes.py`): the build fails if a key is missing in a language, if a key is no longer used, or if a displayed text is written in the code.
- Check made: 49 screens of the page, in French and English, in two sizes, compared before and after (`test/page/ecrans.py`); the 711 texts of the relay app compared one by one.
- Fixed in English: names read aloud, simulated texts of the demo mode, some error messages (speed camera files, zones, backup), “page not saved yet” message, numbers and file sizes in the log (“1.5 MB”), pairing date and time.
- Still in French: the Maps notification diagnostic lines, in the relay log.

### v0.12.7 – Imperial units, English translation, fixed address of your choice

- Google Maps distances (`MapsDistance`): yards read (“300 yd” = 274 m), thousands separator understood (“1,000 ft” = 304 m, instead of 0), non-breaking spaces accepted. The problem came from the units, not the language: metric distances are read as before.
- A comma or a dot followed by three digits is read as a thousands separator (“1,250 km” = 1,250 km), except after a zero (“0.250 km” = 250 m). Real format of Maps in imperial units still to be confirmed on a notification.
- iPhone assistant, fixed address: step green with any fixed address, not only `172.20.10.14`. The address is considered fixed if Android reports no DHCP server (`WifiAddress`). Without an answer from Android, the assistant asks to check “Static”.
- Assistant and Settings: address, gateway, prefix and DNS shown as examples.
- English translation: the log message about the automatic end of navigation was partly in French.
- Tests: `MapsDistanceTest` added.

### v0.12.6 – Relay first, “On this phone” as a test mode

- Assistant: “Relay for another phone” first, marked “Recommended”, with the reminder of the dedicated phone (separate Google account, no SIM card, no screen lock).
- Assistant: “On this phone” second, marked “Test mode”. A confirmation warns that guidance and tracking may stop if the phone locks. Existing installations keep their mode.
- iPhone assistant: the fixed address is shown as required, with the reason, no longer “recommended” or “optional”. The step can still be skipped if the connection fails.
- SIM card in the relay: mobile network address ignored, based on the interface name (`rmnet`, `ccmni`, `seth`, `sipa`, `pdp`, `ppp`). It is no longer shown, no longer counts as a hotspot for the automatic stop, and the page no longer answers on it.
- External copy: reminder under “Choose a file…” that Google Drive must be installed, turned on and signed in to an account on the relay.
- Page, riding modes: buttons of the other modes usable offline. They were greyed out as soon as the page went “Offline”.
- Page, GPS: “Arrival around (without traffic)”; in French, one word for traffic everywhere.
- Formal wording fixed on the first screen of the assistant (French).
- Tests: `IpsTest` added.

### v0.12.5 – Trip maps offline, “Allow all the time” checked

- Logs → Trips: the latest tracks are copied to the phone, 2 MB at most, so they can be seen away from the relay. Copied in the background after each change in the logs, never during guidance or a measurement; the oldest ones are erased when the limit is reached. New try after 1 min if interrupted. Over HTTPS only; nothing in demo mode.
- Track not kept, away from the relay: “Track not kept on this phone: map available when the relay is in reach”. The GPX export still needs the relay. The map background needs internet, except areas already shown and still kept.
- Deleting a trip or unpairing the phone also erases the copy. Help text of “Record the GPS track” completed.
- GPS track: one point every 10 s instead of 5 s outside guidance (one a minute during guidance, unchanged). Speed of each point computed over a fixed time (15 s at most on each side), no longer over 3 points.
- Track of more than 800 points, about 2 h 10 at one point every 10 s: a line under the map says that it is simplified. The GPX export keeps all points.
- Location: step green only with “Allow all the time” and location turned on, in the assistant and the Setup section. The button opens the app's settings if this choice is missing. State written to the log each time the ignition is turned on, without any position.
- Fixed: English instruction before a measurement, “tank storage compartment” instead of “top box”.
- Tests: `TripMetricsTest` extended.

### v0.12.4 – Settings regrouped, no more duplicates between the page and the relay

- Page, Settings in 8 sections instead of 6: Display; GPS and guidance; Danger zones; Bike; Energy and costs; Backup; Access codes; Diagnostics.
- GPS and guidance (new): rain on the route, battery on arrival, speed limit and GPS speed on the dash, offline limits, detailed speed-limit log, automatic guidance stop (before: in the relay app).
- Access codes (new): relay access code and recovery code (before: in Diagnostics). Fault codes: in Bike. Demo mode: in Diagnostics.
- Language and distance: chosen on the paired phone; the relay, its log and the dash follow, without a restart. Before: also set in the relay app. API: `lang`, `unit` and `autoStopSec` in `/api/setting`, `dashLang` and `autoStopSec` in `/api/state`.
- Relay app, Settings in folding sections, only one open at a time: access and paired phone, setup, backup, this phone and the bike, log. A summary under the title, in orange when something needs doing; access or setup then opens by itself.
- Removed from the relay app: language, theme, distance, temperature, size, “Release the bike”, automatic stop. Its theme follows the phone. In standalone mode, language, theme, units, size and “Release” stay in the app.
- Bike icon redrawn, like the one of the app.
- Fixed: ✕ button of an offline area cut off on the right on a small screen or in a large size.
- Tests: `FollowTest`.

### v0.12.3 – GPS speed, automatic fault codes, lighter log

- GPS speed on the dash: kept apart from the position. A Wi-Fi or cell position, without a speed, no longer erases the last one received; a position accurate to 50 m is accepted (25 m before); “GPS -” after 6 s without a speed. Seen on the bike on 28/12: “GPS -” all the time.
- Fault codes: read automatically 30 s after connecting to the bike, then every 5 min, guidance included, if the bike has already answered once. No answer after 3 tries: stopped until the next connection. One log line only if the list changes.
- Orange pill on the home page for a new code; a tap opens the list, which removes it. A code that went away and came back is shown again. API: `/api/faults/seen` (POST), `faultNew` in `/api/state`.
- “Measure the sends”: no more line for each bike reply (80 % of the 28/12 log); one summary a minute, and one line about the GPS speed (positions received, accuracy, value), without any position.
- Bluetooth error 133: “Bike unreachable, retrying” instead of “Connection refused by the bike”. Status 133 is still in the log.
- Tests: `FaultWatchTest`, `GuidanceTest` extended.

### v0.12.2 – External copy of the backup, optional speed cameras

- Relay app → Settings → Backup: optional external copy. The Android picker creates a file in an online service (Google Drive…), once; the relay keeps access to that single file and rewrites it. A file stored on the phone itself is refused.
- Same encrypted content as on the SD card, offline speed limits included. One copy a day at most when there is a new trip or charge, otherwise one a week. No attempt without a network. After a failure: another attempt 30 min later, then every 6 h.
- After writing, the file is read back and compared. The date shown is when it was handed to the service, which then sends it itself. Results in the relay log.
- Page → Settings → Backup: dates of the SD card and of the external copy. “External copy failed” pill on the home page if access is refused or if failures last more than a day; nothing if it is not set up.
- France speed camera data optional everywhere: no more setup step, no pill and no red text if it was never imported. The 6-month reminder stays on the home page for imported data, and leaves the setup card.
- Relay app: “Danger zones” card shown only in standalone mode; otherwise everything is done on the page.
- File access through the system only: no permission added, nothing to register with Google.
- Test: `CopyTest`.

### v0.12.1 – Relay screen in folding cards, clearer installation

- Bottom bar: Home · GPS · Logs · Relay · Settings. The Relay screen, more technical, becomes second to last; the round Relay button on the home page still leads to it.
- Relay screen: the link stays at the top; App, Relay phone, Bike Bluetooth, Setup and Google Maps fold, with the main value readable when closed. Several cards can be open. Everything is folded each time the screen is opened.
- A card turns orange and opens by itself when there is a problem: battery below 20 %, phone at 45 °C or more, weak Wi-Fi, missing step or warning, bike silent or refusing, Google Maps missing, update refused. Once closed, it stays orange and only opens again on the next visit. A bike that is simply not connected is not a problem.
- “App update” merged with “App”: “Update the app…” button; the card opens to show progress.
- Relay out of reach and no copy kept: the message is in the link card, always visible.
- Installation page (port 8080): only the steps of the phone that opens it, with a link to those of the other one; full steps for Android (certificate, page in Chrome, icon).
- iPhone: “Open as Web App” added to the icon step, code to enter only if the page asks for it. In French, Apple's exact menu name for certificates, and formal wording throughout.
- Assistant, permissions screen: “Restricted setting” help for Android 13 or later, as long as notification access is missing.
- Test: `InstallTest`.

### v0.12.0 – Logs: calendar, year view, detail in a panel

- Logs opens on the current month, as a calendar. Each day has two rings: blue inside for the distance (full turn: longest day of the month, the others in proportion), green outside for the charge (full turn: 100 % charged during the day). Yellow dot: performance test. Days without a record are greyed. A charge is placed on the day it ends.
- Three lines under the calendar: trips, charges and performance runs of the month. Tapping a day limits them to that day; tapping it again goes back to the month.
- Tapping a line opens a panel: list, then the detail of one entry (straight away if there is only one). Same data as before: map, weather, energy, power, GPX export, deletion.
- Year view: totals, then a summary per month with bars compared with the strongest month. Tapping a month opens its calendar.
- “…” menu: CSV export by type and period (period shown, everything, chosen dates), one file per type; clearing by type, in two taps. File columns unchanged.
- Limit raised from 500 to 2,000 entries per type; warning in Logs from 1,750. The relay reads the trips again only when they change.
- “Since the beginning”: totals, range, consumption, capacity and costs per month, in a folded card.
- Home: the odometer box opens the trips of the month of the last trip, the charge box opens the charges.
- Demo mode: 14 months of made-up history.

### v0.11.17 – Access code fixed and always shown, Relay screen never empty

- Relay app access code: created at the first pairing, it now changes only when the phone is unpaired. Entering the pairing code again, recreating the icon or updating does not change it. The code in use before the update is kept.
- The relay gives this code to the client phone at each connection; the page keeps it and also shows it offline. Before, the page computed it from the pairing key: an iPhone admitted through its hotspot without that key showed “–”.
- No code to show: a sentence says why (never connected, no paired phone, demo). The code is not given to the page opened inside the relay app itself.
- “i” bubble: a lost or sold phone still knows the code, unpair it.
- Code never in the log or in the backup; a restore does not replace it.
- Relay screen: the last copy or the skeleton appears at once. Before, nothing was shown until the reply (up to 5 s) if the direct link was not established yet.

### v0.11.16 – Last bike position, relay texts in the page's language

- “Where is my bike?”: the relay follows the position while you ride (bike connected and USB power on), without waiting for the ignition to be turned off. GPS of the relay phone if accurate to 50 m or better; otherwise the bike's GPS if its coordinates change. Turning the ignition off only adds the “Parked on …” time.
- Without GPS (underground car park): the last position stays, with its time. If the arrival of a guidance is recognised and no position has been received for a minute, the destination is kept. A guidance stopped on the way does not count.
- The client phone also remembers the destination when it is sent. Relay out of reach and position older than the sending: the page shows “Destination sent on …, arrival not confirmed”. Stopping guidance from the page clears it.
- The page always says where the position comes from and how old it is. A single position is kept, never in the log or in the backup.
- Texts sent by the relay (power mode, missing steps, warnings, error messages, danger zones, update): given in French and in English, the page shows its own. Still in the relay app's language: a few action messages (offline areas, refused performance run, recovery code).
- Missing translations in the relay app: “ignition on”, overlay message, internal error, certificate. A profile already installed on the iPhone keeps its French description.

### v0.11.15 – Currencies, units, relay log in English, Android 8

- Settings → Energy and costs: currency € / £ / $ / CHF. Prices are suggested in euros only (French regulated tariff); another currency empties the prices, to be filled in. Without a price, the energy is still measured and the cost shows “–”. Each charge keeps its own currency: no conversion, one total per currency. English: “Peak / off-peak” instead of “HP / HC”.
- Same card: every field becomes a row like the other settings (same width, same height, same right edge as the lists).
- Settings → Display (page and Android app): “Units” becomes “Distance” (km, km/h or miles, mph); new “Temperature” list (°C or °F). In miles, the route estimate and the length of danger zones are now in miles too (consumption already was, in Wh/mi).
- Relay log and error messages sent by the relay: in English or French, like the relay app. Lines already recorded do not change. The raw content of Maps notifications (diagnostics) stays as it is.
- Android 8 minimum (minSdk 26): warning for Android 7 and code for older versions removed. `NavListener.java` and `MapsDecoder.java` unchanged.
- Charges CSV: `cout_eur` becomes `cout` (empty without a price), new last column `monnaie`.

### v0.11.14 – Page style clean-up, no visible change

- Styles written case by case in the HTML and the script become classes; only computed values remain (mode colour, bar width, position on the map).
- Named scale at the top of the style sheet: `--t…` (text sizes), `--r…` (corner radii), `--s…` (spacing), values unchanged. Duplicate rules merged, unused rules removed.
- `qa/page_css.py`, blocking: a style written case by case, a value outside the scale or an unused rule stops the build.
- Comparison with 0.11.13: pixel-level images and computed style of every element, hidden ones included.

### v0.11.13 – Aligned lists, page update

- Multiple-choice settings: a single presentation (`.dsp` on the page, `Ui.choice` in the app), lists of the same width aligned to the right. Page: Display, zone length, guidance repeat, test icon (wider), tariff. Android app: language, theme, units, size, automatic stop delay. Rule: a list for a setting, buttons to switch view or start an action.
- “Update” (home and Relay tab) when the page version differs from the relay's: reloads the page, keeps the pairing and settings; hidden when offline, in demo mode, during guidance or a measurement. If the version has not changed after tapping: advice to close and reopen.
- Clock area (page opened from its icon, iOS 26): fixed opaque 12 px strip at the top of the page, as `env(safe-area-inset-top)` is 0 there; iOS then paints the area in its colour instead of blurring the content.

### v0.11.12 – Consumption, fault codes, display

- Logs → Trips: the consumption says where it comes from. “71 Wh/km · measured” = (energy used − recovered) ÷ distance, from an average of 50 km/h including stops and if at least 90% of the trip was sampled; otherwise “≈ 53 Wh/km · from the %”. Sampled time stored at the end of the trip line; missing from older trips, which stay estimated. During guidance, only one sample a minute: always estimated, and the details show “Sampled during N% of the trip”. Energies with two decimals. Range and battery on arrival: still from the %.
- Settings → Diagnostics → “Bike fault codes”: read only on tap (empty frame 12, 3 tries at most), nothing is written to or cleared on the bike; last reading kept; raw reply in the relay log. Texts reworded from the Zero SR, SR/F, SR/S 2022 manual. Frame format from ZeroLogs, not yet confirmed on the bike. API: `/api/faults` (GET: last reading; POST: new reading).
- Settings → Display: six drop-down lists, usable offline. Sizes Normal (100%), Large (115%), Extra large (130%); former choices: 85 → 100, 150 and 175 → 130. Same choice in the Android app.
- Browser page zoom other than 100%: reported in Display with the path to fix it (replaces the diagnostic line).
- Bottom bar: the five tabs fit at every size, from 375 to 440 points wide. Clock area: solid background, the title no longer slides under it.

### v0.11.11 – Route departure, weather and battery

- GPS screen, under the map: trip weather on a coloured line that stays visible (green dry, orange rain, grey unavailable), instead of the banner cleared after 6 s. A single request for 8 h of forecast to Open-Meteo, at 5 points along the trip, each at its passing time.
- Rain: “Leave at …, dry” if a departure within 3 h avoids rain along the whole trip; rain at departure with no end within 3 h: “Rain for at least 3 more hours”.
- “Delay departure”: wheel from “Now” to + 3 h, in 15 min steps; weather and arrival time recalculated without a new request. “Send to the bike” still starts guidance right away. Duration without traffic (OpenStreetMap), the same at any time.
- “Battery on arrival” option (Settings → Bike → Route, unticked by default; setting `arrBatt`): current % and estimated range; “Charging needed” below 0%; “Cannot be estimated yet” with no usable trip; dated battery value if the relay is out of reach.
- “i” bubbles: “Rain along the route” updated; “Trips and charges” moved to Logs (its card in the Settings was hidden).

### v0.11.10 – End of charge, refactoring

- End of charge without unplugging: when the bike link and the relay's USB power are both lost during a charge (the bike stopped charging while still plugged in), the charge is closed at once if the target charge was reached at least 1 min earlier, otherwise after 1 min of loss (a short loss closes nothing). Unplugging requires the ignition: that case is still read from the bike.
- End time and duration: stopped at the last “charging” frame, never at the time of a late reconnection (ignition turned on hours later). Example from 21/12: 107 min instead of 150.
- Charging again after the closure (scheduled charge) opens a new charge.
- Refactoring with no visible change: no more duplicated logic (page: storage, settings, file uploads, sharing, call timeouts, distances, times, screens, segmented buttons; relay: distances `Geo`, hexadecimal `Hex`, JSON, HTTP, Android screens `RelayActivity`, bike reads). Page and relay distances: same calculation. All setting boxes go back to their state if the relay does not answer.
- Quality check: duplicates block the build (PMD CPD 40 tokens on the Java code, jscpd 25 tokens on the page); baseline 1,634 alerts (1,687 in 0.11.9).

### v0.11.9 – Recovery code

- Settings → Diagnostics → “Recovery code”: chosen only once from the connected page, then never editable; 6 to 8 digits, refused: a single repeated digit, a full ascending or descending sequence. Kept on the relay as a salted hash (PBKDF2), never in clear text nor on the iPhone.
- Lock screen of the relay app: accepts the access code or the recovery code; after 5 wrong codes, a 30 s wait that doubles with each series.
- Right after choosing it: “Save the code and the backup password” (Share menu); afterwards, only the backup password.
- Demo: no more fake access code (“–”).

### v0.11.8 – Demo, skeletons, update

- Demo mode: nothing is written to the phone's storage any more (only the demo mode switch writes); before, opening the Logs in demo mode replaced the copy of the real log with the demo one.
- Loading skeletons (animated grey bars) when nothing is known yet, live or from a copy: Relay screen, update version, Logs, Backup, Energy (prices), Offline limits, Home on first launch. Offline with no copy: “Relay out of reach: no copy on this phone”.
- Update from the page: “Send the file again” button in the “Confirm on the relay's screen” state; with no answer from Android within 3 min, the state becomes a failure (“No answer from Android on the relay: send the file again”).

### v0.11.7 – Bolt, installation, weather, guided trips

- Home, bike charging: the bolt starts from zero and stretches to the charge level, thinner tail (8 pieces, 0.8 to 4 px), crackling 14 times a second; the bar swells at its tip.
- Installation: “Usage data access” is optional (outside the total and the “Missing” list); 8/8 on Android 14.
- Weather for each trip (Open-Meteo, every 15 min): rain (dry / light ≤ 2.5 mm/h / moderate ≤ 7.5 / heavy, total in mm), average wind and direction, wind along the trip (head, tail, side below 5 km/h) from the heading followed; no position kept. CSV columns pluie_mm, pluie_max_mm_h, vent_kmh, vent_dir_deg, vent_face_kmh.
- Guided trips: duration forecast by Maps at the first notification, distance, real duration until arrival (or end of guidance, “arrival not detected”); kept in the log (guided field of /api/journal) and noted in the relay log. Nothing displayed.

### v0.11.6

Test version for the update from the page (to be installed from the page over 0.11.5); only the number changes.

### v0.11.5

Fix, update from the page: the file picker is no longer filtered (Safari on iPhone greyed out .apk files); the page still refuses a file that does not end in .apk.

### v0.11.4

Test version for the update from the page; no change other than the version number.

### v0.11.3 – App update from the page

- Relay tab → “App update”: APK file chosen on the client phone, sent to the relay with progress (can be cancelled).
- Conditions: bike not connected or not ready to ride, with no guidance or performance measurement in progress; otherwise refused before sending.
- Checks on the relay: same package, same signature, higher version; otherwise refused with the reason, nothing is installed.
- Installation by the system (PackageInstaller): confirmation always asked on the relay's screen; the first time, Android asks “Allow from this source”. The relay restarts by itself after the update (MY_PACKAGE_REPLACED); the page reports the new version.
- Permission added: REQUEST_INSTALL_PACKAGES.

### v0.11.2 – Icon, animations, trip map

- App and page icon: rounded seat, bolt with a green gradient.
- Home, bike charging: a bolt runs along the ring up to the charge level and swells the bar as it passes (replaces the white reflection); stopped when offline and if “reduce motion” is on.
- Chequered flag and GPS: green if available, pulsing green when in progress (measurement, guidance), dimmed grey if impossible (offline; GPS also during a measurement). Relay: green or red, unchanged.
- Logs → Trips, open details of a trip with a track: 180 px map, line coloured by speed (green ≤ 50 km/h, orange 50 to 90, red above), start and finish, legend. Track read from the relay when opened, kept in memory only; offline: “Map available when the relay is within reach”.
- Demo: bike charging, fictional trip Bordeaux centre → Pessac centre with a track (GPX export possible), complete charge, GPS track turned on.

### v0.11.1 – Offline, trip and charge metrics

- Offline: display settings (theme, size, language) can be changed; backup (password included) and energy prices kept as a dated copy; bike link “Unknown (relay out of reach)”; calls to the relay cut when it is out of reach (5 s at most otherwise).
- Logs: only one detail open at a time (trips and charges).
- Trip (since 0.11.1): energy used, energy recovered (share in %), maximum power (kW), maximum torque (N·m), read from live frame 22; “not recorded” for older trips.
- Charge: details can be opened, with average · maximum power, energy per %, time to 80% · 80 → 100%, outside temperature, prices applied (moved from the summary).
- Performance runs: battery % at the start.
- Settings → Bike → Trips: “Record trips” (on by default); “Record the GPS track” (off by default, greyed out if trips are off). Trips off: Logs → Trips offers “Record this trip” (ignition on). Track exportable as GPX from the trip details.
- CSV exports: new columns (kwh_consommes, kwh_recuperes, puissance_max_kw, couple_max_nm; puissance_max_w, duree_80_min, temp_ext_C; batterie_depart_pct).
- Relay: “Screen always on” only asked for before Android 14; a sensor measurement made before 0.11.0 or without GPS is flagged “To be redone”.

### v0.11.0 – Performance measurement, standing start

- Home: chequered flag button at the top right of the ring (grey = off, green = in progress); inactive, with the reason on tap, if the sensors have not been measured (or were before 0.11.0), if the GPS takes more than 2 s between two positions, during guidance or with the bike not connected.
- “Performance” page (“← Home”): type of test (standing start 0-50 and 0-100 km/h, or 0-30 and 0-60 mph; the others for 0.11.1), end after 1, 3, 5 or 10 runs or after 5, 10 or 20 min; safety confirmation at each start; during the measurement: run, results, dash text, “Stop the measurement”.
- Relay: 3 s calibration at standstill (gravity), start detected by the accelerometer (forward axis = direction of the first acceleration), speed from the accelerometer corrected at each GPS position, threshold crossings interpolated; false start (bump, bike pushed) not counted; rearmed at standstill.
- Dash as for guidance: “Stay still 3 s / Calibrating”, “Standing start / Ready · run 1/3”, “Measuring”, results, “Stop / for run 2/3”, end “Best 0-100 / 6.1 s · avg. 6.3 s” for 30 s (“Arrival” icon); distances at 0, arrival time 00:00. Guidance refused during a measurement; measurement stopped if guidance starts.
- Logs → Performance: best times, one run per card (times, top speed, maximum acceleration in G, mode, temperature), CSV export, clearing.
- Sensor measurement: longest GPS interval kept and sent to the page (to be redone once).
- Offline: charge card from an old state with no estimated end time (“Charge (last known state)”, date of the state); ✕ on trips inactive offline.
- Version shown by the relay fixed (stuck at 0.10.5 in 0.10.6).

### v0.10.6 – Offline

- Relay screen: state and age of the last reply updated during a loss, same 15 s rule as the home screen; no more “Relay unreachable” banner every 5 s; the relay is no longer polled offline.
- WebSocket reopened as soon as the relay answers again (it stayed closed after 3 failures until the page was reloaded).
- Offline: banner “Last contact with the relay on …”; the “Last known values” line gives the date of the bike's values, on two lines inside the ring.
- 5 s timeout on the logs, the relay log and the Relay screen; copy of the logs shown immediately.
- Fallback page (relay not answering, no copy) readable on a dark background, with “Try again” (before: light text on a white background).
- Modes, active mode, factory modes and energy counter kept when the relay does not know them yet (restart without the bike).
- Dated copies on the phone: relay log (on connection, every 5 min, each time it is shown; can be exported offline), Relay screen, list of zones.

### v0.10.5 – Consistent screens

- Name “Zero Gen3 Relay” everywhere (“Zero Gen3 Relay Standalone” in standalone mode): header, tab, iPhone shortcut, code screen.
- Bottom bar with 5 buttons: Home · Relay · GPS · Logs · Settings; “Admin” becomes “Settings”; “← Home” / “← Admin” buttons removed; Logs section removed from the Settings (6 sections).
- Style: grey icons and buttons everywhere (mode colours only on the home screen); actions in light grey with a thin outline; selected choice with a dark outline; risky actions (Clear, Cancel, Stop guidance, ✕) in red; green reserved for switches; magnifying glass instead of “Search”.
- Logs: summary labels (“km per battery %”, “Wh/km estimated (battery)”, “Wh/km measured (counter)”, number of trips), opening chevron on each trip and on the capacity, top speed and mode on two lines, “From the charges” / “From the bike's counter”, charge prices with a comma.
- Relay: “Paired phone: on …”.

### v0.10.4 – Bottom bar, detailed trips, battery

- Bottom bar on every screen (Home · Relay · GPS · Settings), “…” at the top removed; top of the screen 16 px lower under the Dynamic Island or the notch.
- Trips: deletion (✕, second tap to confirm, `POST /api/journal/trip/delete start=…`); details on tap: top speed, mode and changes, bike mileage, time moving and stopped, moving average, temperatures at the start and on arrival. Log line extended (older lines still read).
- Bike energy counter (bytes 4-5 of the Live frame, `energyKwh` in the state): consumption since first use; capacity from the counter (sum of kWh ÷ sum of the trips' %, margin ±1 kWh and ±0.82 × √n %), shown in Charges on tap with the capacity measured from the charges. Range and Wh/km calculations unchanged.
- CSV exports and names of exported files in local time (no longer UTC).

### v0.10.3 – “Sensors” step

- New optional step in the assistant (Permissions page, after Location) and in the Installation card of the Settings: “Measure” starts measuring the frequency of the GPS alone (10 s from the first position, awaited for 60 s at most), then of the accelerometer and the gyroscope (5 s each, fastest rate, maximum frequency announced by the sensor). Refused during guidance, stopped above 5 km/h. Short result kept (“Measured on 14/12/2026: GPS 1.0 Hz · accelerometer 200 Hz · gyroscope 200 Hz”), details in the log (intervals, accuracy, satellites; no coordinates). Nothing on the page.

### v0.10.2 – Full WebSocket, Geofabrik progress

- All page requests go through the WebSocket (`{i, p, f}` → `{i, s, b}`), handled by the same router as HTTP, access checked on every request; 15 s timeout at most; 2 requests in parallel, 16 waiting, without blocking the pushed state. HTTP only for files (Geofabrik, backup, speed cameras) and as a fallback when the WebSocket is closed.
- Pushed without a request: state; Relay screen when it is open; zones when Admin is open (`{"w":"relay,zones"}`). Relay messages: `{"k":"state"|"relay"|"zones","b":…}`.
- Geofabrik progress in the state (`gf`): green pill on the home screen (“Zones: download”, “upload”, “reading 1/2”, “reading 2/2”, no percentage), a tap opens Admin → Zones; result banner at the end, wherever you are on the page.

### v0.10.1 – Unified dates, banner

- Dates in the same format everywhere (page and relay): French and UK English 13/12/2026 (« à 14:20 » / “at 14:20”), US English 12/13/2026 (“at 2:20 PM”), months « décembre 2026 » / “December 2026”. The UK or US format follows the phone's language; English chosen on a phone in French: UK format. Relay log in French, dates in the same format. File names unchanged (2026-12-13).
- Notification banner 16 px lower (out of the iPhone's blurred area); info and success shown for 6 s.

### v0.10.0 – WebSocket, link without flicker, last known values

- WebSocket for the state (`/api/ws`, ports 8443 and 8080): a single open connection, state pushed by the relay as soon as it changes (checked every second, sent again at least every 10 s); no more request every 2 s. Commands unchanged (HTTP). Access: same rules as the API; token in the first message (Safari sends no header on a WebSocket), closed with 4401 if it is wrong, 5 s to send it. Automatic fallback to requests every 2 s if the WebSocket fails 3 times.
- Link without flicker: a loss shorter than 15 s changes nothing on screen (no “Offline”, no pill, no “Lost”, no “Bike: ?”); beyond that, “Offline” and the “Relay out of reach” pill. When returning to the app or opening the page, the last known state is shown at once, then the page reconnects silently.
- Last known values: when the relay does not know the bike yet (after a restart), battery, target, odometer, last trip and range keep their last values, with “Last known values: 13/12/2026 at 14:20”. The last state kept on the phone is no longer overwritten by unknown values.
- Attempts to connect to the bike (error 133…): nothing changes on the home screen (stable “Not connected” state); only the link text in Admin → Bike follows the attempts.

### v0.9.38 – Simplified Geofabrik screen

- A single screen: “Link to the .osm.pbf file” field (with “Open Geofabrik ↗” to copy the address) then “Download”; or “Choose a file”. Box: “Without a data plan: on Wi-Fi, open Geofabrik, download the file to this phone, then “Choose a file”. Sending it to the relay is local.” A single progress bar, then processing on the relay.
- Link checked on the page and by the relay: https://download.geofabrik.de/…osm.pbf only (dated files accepted); zone name read from the file.
- Removed: automatic search for the region (Geofabrik index) and refusal when the relay is on battery, replaced by the notice “Relay on battery: processing will use battery power.”

### v0.9.37 – Offline limits from Geofabrik

- Admin → Bike → Offline limits → “Add a zone”: choice of source with warnings. Geofabrik (“Reliable”: whole region, several hundred MB, long processing on the relay, relay powered, data updated every day) or Overpass (“Unreliable”: one department, a few MB, servers often down; choice screen unchanged).
- Geofabrik, two ways: the relay downloads the region (Geofabrik index kept for 30 days, smallest region containing the position, size shown beforehand; “mobile data plan” warning depending on the client phone chosen during installation); or upload of an .osm.pbf file chosen on the client phone (“Open Geofabrik” link, local transfer over the hotspot, progress bar, can be cancelled).
- Relay: received as a stream straight to storage (route `/api/zones/gf/upload`, never in memory, 4 GB at most, free space checked, access code checked before reading); download addresses limited to download.geofabrik.de; file read in two passes (roads with a numeric limit, then only their points), about 70 MB of memory; large file deleted afterwards; one job at a time; refused when the relay is on battery.
- Measured on the Aquitaine extract (298 MB): 70,584 segments, identical to osmium; 5 to 6 s here, time on the XCover to be measured; zone file 4.4 MB. Region name read from the file (Geofabrik update address), zone date = data date.
- List of zones: source (Geofabrik / Overpass), “data from” for Geofabrik; ↻ on a Geofabrik zone reopens the Geofabrik screen. End of processing: success or failure banner, even outside the screen.
- Texts: hard-coded “iPhone” replaced by “this phone” on the page and “client phone” on the Android screens and in the log, except in the assistant's iPhone path.
- Log: “(avoid: tolls, motorways)” fixed.

### v0.9.36 – Offline limits fix

- Reading of Overpass replies fixed: the indented JSON returned by the servers (line breaks before “,”, “}”, “]”) was refused (« JSON : « , » ou « } » attendu »). Since 0.9.33, neither the zone suggestions nor a zone download could succeed with a real reply; the tests used compact JSON. Tests added with indented replies (zones, segments, Nominatim).
- “Zone around me” failing: short banner “Overpass unavailable: try again later (details in the relay log)”; server by server details in the log (« Zones autour de moi : échec Overpass (…) »), without coordinates.

### v0.9.35 – Address search, feedback banner, consistent page and Android screens

- Address search: within 100 km of the position, nearest first, distance shown (“6 km away”), 5 addresses at most, no country restriction. Line under the field: number of addresses, radius, source (“3 addresses within 100 km · Google”).
- Nothing within 100 km: banner “Nothing within 100 km. Add the postcode (and the country if needed), then search again.”; the next search (same button) has no limit. Back to 100 km as soon as an address is chosen or the field is cleared. Unknown position: search without a limit straight away.
- Relay: Android Geocoder (Google) then Nominatim, 8 s at most each (/api/geocode: `wide`, reply `{source, nearKm, items[{label, lat, lon, km}]}`, address of 200 characters at most). Relay out of reach: Nominatim from the iPhone, around its position (`viewbox` + `bounded=1`). No search while typing (Nominatim rules).
- Feedback banner at the top of the screen, under the notch, one at a time, 4 tones: info and success go away after 6 s; warning and error stay until ✕ or the next action. Used for all feedback messages (search, rain along the route, end of guidance, zones, speed cameras, backup, tariff, capture, access code, setting refused) and for events (sending abandoned after 15 min). Permanent states (bike link, limit, GPS, sending progress) stay on the page.
- Setting refused by the relay (or relay unreachable): error banner “Not saved: …” instead of a silent failure.
- The two `confirm()` calls (clear the log, clear the capture), not displayed by the web view of the relay app, become a second tap within 5 s, like “Stop guidance”.
- Page: 13 long texts move into “i” bubbles; “Danger zones” becomes a switch; in French, the informal form of address is replaced by the formal one.
- Android screens: same banner instead of the short-lived messages (toasts) in the settings and the restore; “Minimum brightness” and “Old HTTP page” become switches; “i” bubbles on the Bike, Display, Access, Paired phone, Danger zones, Automatic stop and Backup cards. The installation assistant and the setup list keep their explanations visible. The message shown before opening the Android settings (developer options) stays a toast, the only message visible on top of another app.
- Paired phone: text fixed (entering the code on the new phone is enough, since 0.9.32).

### v0.9.34 – Lighter iPhone page

- All setting boxes become switches (green = on), placed at the end of the line; selection boxes (zones to download) stay boxes.
- Admin → Bike reorganised: Bike link (plug and protocol on one line), “On the dash” (speed limit and its state, GPS speed), Offline limits (name, size, date; segments and OpenStreetMap credit in the bubble), detailed limit log on its own, Weather.
- Long texts move into “i” bubbles (round button, enlarged touch area), closed by default.

### v0.9.33 – Offline speed limits

- Admin → Bike → “Offline speed limits”: “Zone around me” asks Overpass for the coded administrative areas (ISO 3166-2) that contain the iPhone's position (otherwise the relay's), then the subdivisions of the region; tick boxes, current area ticked in advance. Works outside France if the OSM boundaries are coded.
- The relay downloads each ticked zone, one at a time (drivable roads with a numeric limit, `out tags geom`), reads the reply as a stream and writes one compact file per zone (`limits/FR-33.zgl`, index by 0.01° cells). Failure: old version kept, 3 automatic tries every 30 min with the relay powered, “Try again” button. List: name, code, segments, size, date, ↻ (update), ✕ (delete). Zones included in the backup.
- Search: nearest segment within 30 m in the zones; with no limit at that spot or outside the zones, Overpass as a fallback. No limit is ever inferred.
- Dash: the long dash “–”, not displayed by the bike, becomes “-” (“Limit. : - km/h”, “GPS - ”).
- Log: source of the limit (« Limite de vitesse : 50 km/h (zone hors ligne) »), one line per import (segments, size, duration, server) or failure; no coordinates.
- Measured on the Geofabrik extract of 11/12/2026: Aquitaine 70,604 segments with a limit (17% of the km of drivable roads; motorways 99%, main roads 66%, streets 22%); search identical to an exhaustive search on 600 points.

### v0.9.32 – Simpler iPhone access

- Relay on the iPhone hotspot (address in 172.20.10.x): the iPhone, always at 172.20.10.1 on its own hotspot, is admitted with no code or token (icon, Safari, private browsing). Other devices on the hotspot keep the code.
- A new correct code replaces the old pairing instead of being refused (“already paired” removed); the old token becomes invalid. Protections unchanged (delay after 5 failures, 15 min block after 20).
- The page tries the relay even without a token and only asks for the code if the relay requires it.
- Log: iPhone address at the first request (« accès sans code » or « accès par jeton »). App lock on the relay unchanged: code asked for if the iPhone has sent nothing for 60 s.

### v0.9.31 – Arrival, GPS speed, silent bike, capture

- Arrival: relay GPS position (accurate to 25 m, less than 5 s old) within 50 m of the destination sent by the iPhone; with no accurate position or no known destination, Maps at 50 m or less. Dash: icon 44, “You have arrived” and the destination, 30 s, then no more frames until the end of the Maps guidance or a new destination. Log: « Guidage : arrivée (GPS 35 m, précision 12 m) » or « (Maps 40 m) ».
- Admin → Bike: “GPS speed on the dash” box (unticked by default): “Limit. 50 · GPS 47” (“Lim.” beyond 19 characters), speed alone “GPS : 47 km/h”, “–” with no position accurate to 25 m; updated every 2 s at most, if the difference exceeds 1 km/h.
- Silent bike during guidance: a reply from the bike counts as a returned credit; alert only if 2 frames in a row get neither credit nor reply within 5 s (trip of 12/12: 8 false alerts with credits alone).
- Capture of unknown bytes: bike read every 5 s during the capture, guidance included (otherwise once a minute during guidance); bytes 58 to 65 and 70 of the status (readable text) no longer recorded.

### v0.9.30 – Map tiles kept on the iPhone

- Service worker: each tile displayed (OSM standard, OSM France HOT, OpenTopoMap) is kept in a separate cache (`zgr-tiles`, kept from one version to the next), reused for 7 days without a new request, then requested again; with no network, the older copy is shown.
- 1,500 tiles at most, the oldest deleted. Never any preloading or area download (OSM and openmaps.fr usage rules).
- Server that does not answer with CORS: its tiles are served normally and not kept during the session.

### v0.9.29 – Recent destinations offline

- GPS screen: the copy of recent destinations kept by the iPhone is shown at once, then the relay's list replaces it if it answers within 3 s; relay out of reach, the copy stays displayed (before, nothing if the screen was opened before going offline).
- Offline, a recent destination goes into pending sending (15 min) like a searched address; ✕ (delete) stays greyed out.

### v0.9.28 – Rain along the route

- iPhone GPS screen: a line under the route, before sending. Raining at departure: expected end time (“leave later to ride dry”) or “no end expected for at least 6 h”. Not raining: “no rain expected before arrival”, or time and place of the expected rain (start, halfway, end of the trip, arrival).
- One Open-Meteo request per route, made by the iPhone: 5 points (start, quarter, half, three quarters, arrival) at their estimated passing time, 15 min steps over 6 h (Météo-France AROME model). Rain = value above 0. No reply: “Weather unavailable”, sending is not blocked.
- Admin → Bike → Weather: “Rain along the route” box, on by default, stored on the relay (backup included).

### v0.9.27 – Speed limit: servers and log

- Overpass: overpass-api.de first, overpass.private.coffee as a fallback (down at times on 10 and 11/12); `Accept: */*` header added (overpass-api.de answers 406 to some clients).
- Log: one line for each change of the limit's state (value, no limit recorded, waiting for a position after 60 s, suspended on battery); failures are still logged on the first of the series.
- Admin → Bike: “Detailed log (every request)” box: servers tried with their result and duration, number of roads, limit; each failure. Never any coordinates.
- Build: the iPhone page is regenerated at each build, its version number follows the relay's.

### v0.9.26 – Position at standstill, Bluetooth at ignition

- Phone position: no more minimum distance (position every 3 s, even when still); at start-up, the last known position less than 20 s old is reused; a position older than the current one is ignored.
- Log: first position kept (source, accuracy) and first refusal of each source (accuracy too low or unknown).
- Bluetooth: when the ignition is turned on, the count of 133 errors from standby goes back to zero (no more Bluetooth restart 5 s after ignition).

### v0.9.25 – Unknown limit displayed

- “Speed limit on the dash” option ticked and no value (servers down, waiting for a position, road with no recorded limit, search in progress, relay on battery): the dash shows « Limit. : – km/h » (“Limit: – mph” in English) instead of nothing. Option unticked: no line.

### v0.9.24 – Speed limit: position and server replies

- Finding (0.9.23 log): an Overpass server answered “OK” with an XML error message instead of JSON; no switch to the fallback server. Then “Waiting for GPS” indoors (GPS chip only), while Google Maps had a position.
- Overpass: a reply that is not JSON counts as a failure, next server. The log and the status line name each server and the start of its message (e.g. “Error: runtime error: Query timed out…”). If the fallback answers, the log also gives the reason for the first one.
- Relay position: GPS chip, network position (Wi-Fi, cell towers) and passive source (positions requested by other apps, including Google Maps); the most recent one accurate to 50 m or better. Status line: “position: GPS / network / via Google Maps / bike”.

### v0.9.23 – More reliable speed limit

- Overpass servers: overpass.private.coffee first (no request limit), overpass-api.de as a fallback (reserved for the OSM community), for the speed limit and the danger zones. The log says which server answered.
- Limit kept when stationary: as long as the phone stays within 150 m of the last successful search (before: cleared after 90 s without covering 150 m).
- Admin → Bike: status line with a dot. Current limit (green, server and age), search suspended with the relay on battery (grey), waiting for GPS (orange), servers unreachable with the cause and the delay before the next try (red), no limit recorded for the road (grey), search in progress (grey). /api/state: limStatus, limServer, limAgeS, limError, limRetryS.
- Unit test SpeedLimitsTest (20 checks).

### v0.9.22 – Map shade

- Admin → Display (iPhone), under “Map background”: “Map shade” Auto (default, follows the page theme), Light (original rendering) or Dark (inverted colours, hues restored, darkened by 15%). For Standard and Humanitarian; line hidden in Relief.
- The filter only affects the map images (not the route, the points or the source credit). Displayed map redrawn when the shade or theme changes, including the Auto theme when the iPhone switches mode.

### v0.9.21 – Map background

- Admin → Display (iPhone): “Map background” Standard (tile.openstreetmap.org), Humanitarian (OSM France, HOT style) or Relief (OpenTopoMap, tile.openmaps.fr). Free, no key; choice kept on the iPhone, source credit specific to each background on the mini-map. Android app: Standard.
- A tile that does not load is taken from the Standard background. The displayed map is redrawn when the background changes.
- Setting grouped (#mapPref) so that it can be hidden if a Google background is added later.

### v0.9.20 – Start of the estimated route

- 0.9.19 fix: the route started from the bike's GPS position, missing when the bike is off or not connected; the map then showed only the destination, with no message.
- Start of the route: iPhone position (requested when the destination is chosen, 5 s at most, valid for 1 min); otherwise relay position (Android GPS, otherwise bike), passed to the page by /api/state (relayPos, relayLat, relayLon) and ignored when the relay is out of reach.
- Under the map: “Start: you” or “Start: relay”; with no position: “Unknown position: no route possible”.
- iOS asks for the page's location permission; depending on the iOS version, the request may come back at each opening.

### v0.9.19 – Estimated route on the iPhone

- GPS screen, after choosing a destination: the mini-map shows an estimated route from the bike's position to the destination, framed on the whole trip, with “≈ km · min · OpenStreetMap estimate, may differ from Google Maps”. Calculated by Valhalla (FOSSGIS OpenStreetMap server, valhalla1.openstreetmap.de), car profile like Google Maps, tolls and motorways avoided according to the boxes. Request made over the iPhone's connection; the relay is not used.
- “Avoid…” boxes changed: “Recalculating…”, new route 1 s after the last change (a single request, FOSSGIS limit of one per second). The old route stays displayed during the calculation.
- Without a GPS position from the bike: map centred on the destination, as before. Server unreachable: “Route unavailable”. Demo mode: fictional route.
- “View the route in Google Maps” link removed (it opened a web page with no way back to the app).
- Android relay unchanged.

### v0.9.18 – Backup fix

- The backup password did not appear on the iPhone and “Get the backup” failed (since 0.9.16): the page reads this data with GET, the relay accepted it only with POST. The relay now accepts it with GET.
- The test relay applies the same method rules as the real one (shared route table); new `ApiMethodsTest` test: each call from the page must match a relay route with the right method.

### v0.9.17 – Code reorganised, no change in behaviour

- MVC organisation: `model/` (data and rules), `ble/` (bike), `web/` (server and API, one class per subject), `service/` (power, guidance, Maps, danger zones, speed limit, recording, HTTPS servers…), `ui/` and `ui/settings/` (screens). Maps detection (`NavListener`, `MapsDecoder`) unchanged.
- `RelayService` goes from 1,346 lines to assembling the components; the Settings screen is split into cards. HTTP installation page in files (`assets/install-fr.html`, `install-en.html`).
- Google style applied to all the Java code (braces, one statement per line); blocking quality check at build time (`CONVENTIONS.md`, `qa/`): 9,478 → 1,768 alerts.
- Checked: compiled code identical to 0.9.16 for all classes simply moved or reformatted; displayed and log texts identical; unit tests and iPhone scenarios run again.

### v0.9.16 – Backup to SD card, quality audit

- Encrypted backup (AES-256-GCM, PBKDF2-SHA256 key) of the settings, tariff, logs, recent destinations, speed cameras and HTTPS certificate, in a folder chosen on the SD card (kept if the app is uninstalled). Automatic after each charge or trip and once a day; the 5 most recent are kept.
- Random 10-character password, shown on the iPhone (Admin → Backup, Copy button). “Get the backup” button (iOS share sheet, otherwise download).
- Restore from the Android app (Settings → Backup → Restore…) or on first launch (“Restore a backup?”), then the steps specific to the phone (permissions…). The certificate and the iPhone pairing are restored: nothing to reinstall on the iPhone if the IP address is the same (otherwise only the server certificate is remade, signed by the same authority).
- Orange pill if no folder is chosen, if the last backup failed or if it is more than 7 days old. “Last charge” tile always shown (“–” with no recorded charge).
- Bouncy Castle 1.77 → 1.85 (security fixes). Existing certificates unchanged.
- Quality audit: dead code removed, capture files closed on error (explicit UTF-8), certificate access under a lock, tools_page.py cleaned up (ruff, pylint 10/10), keystore password taken out of build.sh (local file relay.jks.pass), standalone ProtoTest.

### v0.9.15 – Relay screen, Diagnostics

- Relay screen, App card: “Relay version”, “iPhone page version”, “Last opening” (page from the relay in N ms or kept copy).
- Admin → Diagnostics: “Versions” and “Relay (IP)” tiles removed (already on the Relay screen).
- “Setup” renamed “Installation” (Relay screen on the iPhone and Android app).

### v0.9.14 – Lighter GPS screen

- Destination card: search, recent destinations in an accordion (open at rest, folded during confirmation, can be reopened), then address found, mini-map and Google Maps link, then “Avoid” boxes always visible just above “Send to the bike” / “Cancel”.
- Removed: speed limit line, texts “1 ·”, “2 ·”, “3 ·” and Google Maps paragraph, “Clear all” button (deletion line by line with ✕).
- Admin → Bike: “Plugged in” and “Protocol” side by side, full-width “Speed limit on the dash” box with the current limit; Speed card removed.
- Recent destinations: 5 instead of 10 (older lists are cut to the 5 most recent).

### v0.9.13 – Loading screen, measurements

- On opening, the service worker immediately sends the loading screen (bolt charging along with the ring), then the page in the same reply: the relay's (up to 4 s), otherwise the kept copy. The screen is removed when the page is ready. New version shown from the first opening.
- Measurements: Admin → Diagnostics → Versions says where the page came from at the last opening and how long it took; the relay log notes « Page envoyée à l'iPhone : connexion sécurisée N ms, total N ms ».
- Service worker source: sw.src.js (assets/sw.js is generated by tools_page.py, like index.html).

### v0.9.12 – IOS icon trial

- iOS home screen icon embedded in the page (apple-touch-icon as data:image/png), no more download. Trial: if iOS does not accept it, back to 0.9.11.

### v0.9.11 – Fix

- Admin → Diagnostics: “Versions” card (page version on the iPhone and relay version).
- The service worker (offline mode) now only handles the page (/ and /index.html). Before, any relay address typed in Safari (e.g. /icon-180.png) returned the bike page.

### v0.9.10 – Offline logs, totals

- Logs copied to the iPhone as soon as their version changes on the relay (addition or deletion), including on reconnection; can be viewed with the relay out of reach, with « copie du JJ/MM HH:MM » (copy date and time).
- Trips: “Average consumption” in Wh/km, weighted by distance, over the last 10 trips selected.
- Charges: “Total charged” line (sum of the %) removed; “Measured energy” becomes “Total energy charged”.

### v0.9.9 – Demo mode on the iPhone

- Admin → Display: “Demo mode” switch. Simulated data on the iPhone only, no request to the relay; choice kept on the iPhone. Orange “Demo mode” pill on the home screen, which leads back to the switch. Relay unchanged.

### v0.9.8 – IPhone home cards

- Two cards under the active mode, with a chevron. Odometer: mileage, then “last trip” and km · % used; a tap opens Logs → Trips.
- Bike unplugged: Last charge “start → end %”, then duration · cost (or “observed”); bike plugged in: Charging “start → target %”, then “estimated end HH:MM”, “paused” or “finished”; “(incomplete)” if the start of the charge was not seen. A tap opens Logs → Charges (back to the home screen).
- “Ready to ride”, “Charge” and “End of charge” cards removed. Orange “Bike not ready” pill: ignition on, bike not plugged in, bike not declaring itself ready.

### v0.9.7 – Simplified display test

- Admin → Diagnostics: “Dash display test (15 s)”. A single frame, fixed values: chosen icon, 250 m, « Rue du Centre », limit 50 km/h, arrival 3 km away in 10 min. The dash hides the screen by itself (~15 s).
- Button greyed out if the bike is not connected or guidance is in progress (reason shown below); the relay also refuses the request in both cases.

### v0.9.6 – Icon, access code, certificate

- New icon (electric motorcycle with a bolt) for the Android app and for the iPhone home screen icon (served by the relay: /icon-180.png, /apple-touch-icon.png).
- Access code for the relay app: asked on opening if the paired iPhone has made no valid request for 60 s. 6-digit code computed from the pairing token (HMAC-SHA256), shown on the iPhone in Admin → Diagnostics. Open if no iPhone is paired. Stays unlocked for up to 2 min without use. 5 errors → 30 s block. Unlocks automatically if the iPhone comes back. iPhone lost: clear the app's data.
- The pairing code no longer appears in the notification.
- Server certificate: its end date no longer goes past the authority's.

### v0.9.5 – Admin as an accordion

- iPhone Admin screen in 6 folding sections, only one open at a time, all closed on arrival: Display; Bike (link, plugged in, speed, protocol); Danger zones; Energy and costs (price per kWh); Logs; Diagnostics (relay IP, dash display test, guidance diagnostics, unknown bytes, relay log).
- When a section opens, its title moves to the top of the screen. The Speed cameras pill on the home screen opens the Danger zones section.

### v0.9.4 – Pills on the iPhone home screen

- The home screen banners become pills under the header: red = blocking (relay out of reach, silent bike, sending abandoned), orange = to watch (pending sending with minutes left, speed cameras to import or update), green = in progress (guidance with arrival time).
- Pill with a link: a tap opens the right part of the app (guidance and pending sending → GPS screen, speed cameras → Admin → Danger zones, silent bike → Relay screen).
- Pill without a link: chevron; a tap opens a details bubble over the home screen, under the pills; closed by tapping again or elsewhere.

### v0.9.3 – Destination prepared without the relay

- Address search: by the relay (Google geocoder, then Nominatim) if it answers, otherwise directly from the iPhone through OpenStreetMap (Nominatim); within 100 km, then without a limit when searching again (v0.9.35). Recent destinations usable offline.
- Pending sending: relay out of reach, the destination and options (tolls, motorways) stay on the iPhone; banner “Pending sending to … · N min left”; only one at a time (the most recent); Cancel.
- Automatic resumption as soon as the relay answers: options, then destination, then the usual tracking. Abandoned after 15 min (“Sending abandoned”).
- iOS limit: the page must be open for the resumption (no background execution).

### v0.9.2 – Energy and cost of charges

- Energy of each charge: power read from the bike every 5 s, added up (gap of more than 30 s or start of charge not seen: “incomplete measurement”), sorted into peak or off-peak.
- Cost calculated during the charge with the prices of the moment, charger losses included, then stored with the prices applied; never recalculated.
- Admin → Price per kWh: single price or peak/off-peak (2 off-peak periods at most), losses (%), nominal capacity (kWh). Defaults: French regulated tariff including tax, December 2026 (Base 0.2001; peak 0.2142; off-peak 0.1589 €/kWh; 23:00–07:00), 0%, 14.4 kWh.
- Measured capacity: kWh ÷ % gained × 100 on complete charges of at least 30%; the nominal capacity is used until there is one.
- Trips: Wh/km calculated at the end of the trip with the capacity of the moment.
- Charge log: peak/off-peak kWh, cost, totals and monthly summary; CSV export with a decimal comma (kWh, cost, prices applied). “Last charge” on the home screen: kWh and cost.

### v0.9.1 – Bluetooth priorities

- Two queues: priority (Status on connection, then guidance, a single frame queued, the most recent) and secondary (one request per type); one secondary frame after each priority frame; during guidance, no secondary request less than 2.5 s before the repeat.
- Protocol version and factory modes: on connection only. Riding mode: connection, Refresh, every 5 min outside guidance. Maximum charge: connection, Refresh, charger plugged in, every 5 min with the bike stationary outside guidance; never with the bike moving.
- Refresh: one tap every 10 s at most. Log: « Trame reçue sans demande : type N » (once a minute per type).

### v0.9.0

- Trip log (ignition on → off, relay USB power): km, % used, duration, average speed, outside temperature (Open-Meteo, every 15 min during the trip if there is data), complete or not. 500 trips at most.
- Charge log: each charge (end, start and end %, duration, exact or observed). 500 charges at most.
- Estimated range on the home screen: current % × km/% of the last 10 complete trips of at least 5 km and 3%.
- iPhone: Admin → Trips and charges → Logs screen (lists, totals, CSV export, clearing); can be viewed offline (last copy).
- Capture of unknown bytes (Admin, tick box): undecoded bytes of the status and live frames (never the VIN), with %, charge, speed and outside temperature; CSV export; 20,000 lines at most. Purpose: finding a battery or motor temperature.

### v0.8.3

- “Last charge”: real charging time, pauses excluded (« 32 → 78 % en 4 h 05 · terminée le … »). No duration for an observed charge.
- “Back to the Bluefy page” link (demo, obsolete) removed.

### v0.8.2

- Home: Odometer and Ready to ride first; Charge and End of charge cards only with the bike plugged in.
- Bike unplugged: “Last charge” card (+46%, 32 → 78%, finished on …). The relay follows each charge (USB socket powered during the charge); charge made with the relay disconnected: “observed on …” at the next unplugging (rise of at least 3%).

### v0.8.1

- iPhone: request abandoned after 3 s (silent relay → offline in 8 to 9 s, guidance banner hidden); relay read again as soon as you return to the app; guidance shown again if the relay comes back while guiding.
- Relay: full wake-up of the phone (screen on, “swipe” lock lifted, Maps in the foreground) at start-up, when the ignition is turned on and at each guidance request; screen kept on (dimmed) throughout guidance.
- Setup: “No screen lock” step (a code, a pattern or a fingerprint cannot be lifted by an app).

### v0.8.0

- Offline mode (HTTPS page): a service worker keeps the page on the iPhone; with the relay out of reach, the icon still opens and shows the last known state (battery, range, mileage, position, destination history) with its date. Actions greyed out; automatic return to live data when the relay answers.
- iPhone: banner “Guidance in progress to … · distance · arrival” above the battery; a tap opens the GPS screen.
- Relay: “Simulator” button (relay mode): imitation of the dash with what the relay sends, or would send, to the bike (arrow, distance, text lines, remaining, arrival), even with no bike connected (“Preview: bike not connected”).
- Relay: automatic stop of the Google Maps guidance if there has been neither power (ignition off) nor hotspot for 15, 30, 45 or 60 s (adjustable, 60 s by default); cancelled if either comes back.
- Certificate installation texts clarified (iPhone Settings app, “Profile Downloaded”, code entered in the new icon).

### v0.7.0 – HTTPS

- The relay creates its own certificate authority (10 years) and a server certificate signed by it (825 days, RSA 2048, SHA-256, relay IP addresses + 127.0.0.1 in SAN, server use), remade automatically before it expires or if the IP address changes. Keys in private storage.
- Page and API on https://<IP>:8443. Port 8080 now only serves the installation page: iOS profile (/relais.mobileconfig), certificate for Android (/relais-ca.crt), SHA-256 fingerprint to check, link to the HTTPS page.
- Android setting “Old HTTP page (fallback)”, off by default. The app's bike screen stays on local HTTP (127.0.0.1).
- “HTTPS certificate” card in the Android Settings: fingerprint, dates, addresses covered, “Regenerate the authority”.
- Certificate generation: Bouncy Castle 1.85, reduced by ProGuard at build time.
- iPhone installation (once only):
  1. Safari: open http://<IP>:8080 → “Download the certificate (iPhone)” → Allow → Close.
  2. iPhone Settings app (grey cogwheel, not in Safari): at the very top under the name, “Profile Downloaded” → Install (iPhone passcode) → Install → Done. If the line does not appear: General → VPN & Device Management.
  3. Settings app: General → About → at the very bottom, Certificate Trust Settings → turn on “Zero Gen3 Relay CA” → Continue.
  4. Safari: open the https://<IP>:8443 link without entering the code → Share → Add to Home Screen; delete the old icon.
  5. Open the new icon and enter the code there (the icon has its own storage, separate from Safari: pairing in Safari then in the icon would be refused, as only one phone is accepted).

### v0.6.4 – Security

- A single paired phone: the code is entered once, the relay then hands over an access key (token) kept by the page. Other devices are refused, even with the code. “Unpair the phone” in the Android Settings to change it.
- Code and token only as an HTTP header (no more code as a parameter: blocks form submissions from a malicious web page).
- Brute-force protection per IP address: increasing delay after 5 failures (1 s, 2 s, 4 s… 60 s max), 15 min block after 20.
- Host header limited to the relay's addresses, 127.0.0.1 and localhost (against DNS rebinding).
- The app's bike screen uses an internal token: the phone's other apps no longer have free access to the API.
- Access checked before reading the request body; 8 simultaneous connections at most; 64 headers at most.
- Speed camera data: HTTPS required (redirects included), 4 MB at most. Internal errors no longer returned to the page.
- Automatic start: only the system start-up event is accepted.
- “Danger zone” banner removed from the iPhone (the alert stays on the dash).

### v0.6.3 – Danger zones

- France speed camera data (data.gouv.fr, French Ministry of the Interior): “Get it now” (most recent CSV file, over the iPhone hotspot) or “Import a file”, from the page (Admin) or the Android app (Settings). No file bundled in the APK.
- Date of the last check displayed; in red, with a warning on the home screen, beyond 6 months. Setup step no. 9: missing if never imported, warning if too old.
- CSV reading: Latin-1 or UTF-8, “;” or “,”, columns identified by name. Speed cameras without a speed (“NA”): length based on the road's limit, otherwise 70 / 50.
- OpenStreetMap, to be ticked: level crossings, reported hazards, OSM speed cameras as zones (unticked by default). Request every 2 km, 6 km radius.
- Zone length adjustable by road speed (130/110, 90/80, 70/50, below 50): 4 km, 3 km, 2 km, 1 km, 500 m or 250 m; by default 4 km, 2 km, 500 m, 250 m. Zones in both directions.
- Display: “Danger zone” banner on the iPhone (home and GPS screen); “Danger zone” line on the dash during guidance. Never the position of, or distance to, the speed camera.

### v0.6.2

- Guidance: a frame is sent only if the display changes (at least 1 s between two frames), otherwise repeated every 8 s (5, 8 or 10 s in Admin → Guidance diagnostics).
- During guidance, bike reads (status, data, modes, charge) at most once a minute.
- Silent bike during guidance: detected if 2 guidance frames in a row are followed by no returned Bluetooth credit within 5 s; reconnection.
- “Measure sending” box (unticked by default): summary every minute in the log (frames, bytes, returned credits, replies) and counters on the GPS screen.
- “Forget the bike” also removes the pairing in Android.
- Subscription refused (status 5): pairing erased only once; if the bike still refuses, attempts stop and the log says what to do.
- Assistant: warning on phones running Android 7 or older.
- Destination history: fixed (reading was refused).
- “Relay” icon always visible from another phone; it opens the Relay screen (link, version, mode, power, phone, battery, temperature, Wi-Fi, durations, bike Bluetooth, setup x/8, Google Maps version). The “Relay phone” card in Admin is removed.

### v0.6.1 – Bluetooth link

- Phone already paired but subscription refused: 3 new tries 1.5 s apart, then pairing erased and requested again (“Connection timed out” loop fixed).
- After “Pairing successful”: 1 s wait before configuration; refused again → clean reconnection.
- Error 133: message “Connection refused by the bike”; with the ignition on, after 10 failures in a row the phone's Bluetooth is turned off and on again.
- Log: code of each refused subscription.

### v0.6.0

- Phone start-up: Maps opened after 15 s; with “Usage data access”, the relay checks 5 s later that Maps is in the foreground and reopens it if not (3 tries), then returns to its own screen.
- First guidance with no Maps notification after 8 s: Maps reopened, then the destination sent again 4 s later.
- History of the last 10 destinations, stored on the relay (never in the log): GPS screen → “Recent destinations”, ✕ on each line, “Clear all”.

### v0.5.6

- **“Stay awake” is essential** (Developer options): with the screen off, guidance does not work (seen on a Galaxy J5). Step added to the assistant and to ⚙ → Setup.
- When the phone starts, Google Maps is opened after 15 s, then back to the relay (Maps is already running for the first guidance).
- Minimum brightness (⚙ → Display, on by default; “Modify system settings” permission). Turning it off restores the previous values.
- Page: “OK” button removed, the “Sending and guidance” block closes by itself when guidance stops or a new search starts.

### v0.5

- French / English and light / dark theme, in the Android app (⚙ → Display) and on the client page (“…” → Display). “Auto” follows the phone; the choice is stored on each phone.
- Units km/h or mph, set separately from the language. On the dash, the language and unit are those of the relay: “Limit. : 50 km/h” or “Limit: 31 mph”.
- Relay for **iPhone or Android**: the assistant asks which phone controls the relay (Safari or Chrome) and adapts the steps. No fixed address step for an Android client (address range not confirmed).
- Standalone use: the link status is hidden, subtitle “standalone”. GPS button in the same green as the link status.
- The log stays in French.
