# Zero Gen3 Relay – Backlog

What is left to do, as of 30 December 2026, version 0.12.5. What is already delivered is in [DETAILS.md](DETAILS.md). Order agreed on 11 December 2026, revised on 28 December 2026. **[Version française](BACKLOG.fr.md)**

## 1. To check on a real bike or phone

- External copy (0.12.2): sending to Google Drive tried successfully on 28 December. Still to be seen: the automatic update the next day and after a restart of the XCover 5.
- GPS speed on the dash: still “GPS -” on the evening of 28 December (0.12.4), no position received from the GPS chip. Location was allowed “while using the app”: to be checked on the next ride with “Allow all the time”, and “Measure the sends” for the accuracy inside the tank storage compartment.
- Location (0.12.5): step green with “Allow all the time” on the XCover 5, orange with the other choice; line “Location: allowed all the time” in the log when the ignition is turned on.
- Trip maps away from the relay (0.12.5): tracks visible on the iPhone, map background with internet.
- Language and distance (0.12.4): page switched to English or miles, the dash must follow at the next guidance.
- Relay app (0.12.4): new Settings in sections, never seen on a real phone.
- Fault codes: the bike answers frame 12 (“no code”, 28 December). A reply with an actual code is still to be seen, and compared with the Data → Errors menu of the bike.
- iPhone hotspot: 2 or 3 rides with the ignition on first, then the hotspot. When turned on from Control Center, it seems to be visible for a short time only.
- End of charge (0.11.10 rule): the 21 December charge, replayed, closes at 17:53:01, about 106 min instead of 150. Case not captured: the bike may have resumed briefly before dropping the link.
- Empty screen and lost destinations after leaving demo mode, relay out of reach (20 December): not reproduced. Take Home and GPS screenshots if it happens again.
- Android client: installation and page never tried on a real phone.

## 2. Small changes (approval needed before coding)

- More precise track during guidance (28 December): today one point a minute, about 900 m between two points. Record the relay's GPS position every 10 s, without asking the bike for anything more. To be done once this GPS is confirmed on the bike.
- iPhone assistant, address of your choice (28 December): show the values (IP, gateway, prefix, DNS) as examples, and turn green with any fixed address, not only `172.20.10.14`. To check first: whether Android lets the app know that the address is fixed.
- iPhone assistant, fixed address needed (28 December): no longer say “recommended” or “optional step”; keep a way to skip it if the connection fails.
- SIM card in the relay (28 December): ignore the mobile network address. Today it can be shown instead of the hotspot address, and prevent the automatic guidance stop.
- External copy: help text under “Choose a file…”, saying that Google Drive must be installed, enabled and signed in to an account on the relay.
- Forced Wi-Fi search when USB power comes on, only if the iPhone hotspot tests still fail: immediate search and reconnection; nothing after 20 s, Wi-Fi turned off and on once; then one search every 30 s for 2 min. Nothing if Wi-Fi is connected, or turned off by the user. Steps in the log, without any network name. To check first: Android 14 limits on background searches, turning Wi-Fi off accepted on the XCover 5.
- Google Maps in English (test of 26 December on hand-written texts, real format to be confirmed): “300 yd” read as 300 m, “1,000 ft” read as 0 m, “1,250 km” read as 1.25 km. Fix in `MapsDecoder.java`, a frozen file: approval needed.
- Speed cameras, Spain in addition to France: official DGT data; tick boxes to choose countries, update per country. Today an imported file replaces the French data: it will have to be added instead. To check first: format, licence and download address.
- Danger zones turned off automatically in Switzerland and Germany: country from the GPS position, without writing the position to the log. To check first: current wording of the laws, detecting the country offline, message shown.
- Consumption of guided trips: during guidance, the bike is read once a minute only, so consumption is never “measured”. Reading more often would load the Bluetooth link: to be decided.
- Sizes, corner radii and margins of the page: use fewer of them, screen by screen. It will be visible: to be decided.
- “On this phone” mode (30 December): a test mode only. In the assistant: “Relay for another phone” first; “On this phone” second, marked “Test mode”, with a confirmation; reminder that the relay is a dedicated phone (separate Google account, no SIM card, no screen lock); in French, formal wording for the question. Never tested, the phone going to sleep may be a problem.
- Riding modes offline (29 December): when the page goes “Offline”, the buttons that show the other modes are greyed out. To be kept usable, the data is already on the phone.
- Delayed departure (29 December): write “without traffic” next to “Arrival around”; the duration is the same at any time.

## 3. Next versions (in order)

### 1. Performance: other measurements

Standing start delivered in 0.11.0 (how it works: see DETAILS). The measurements below remain, each with its own re-arming rule:

| Measurement | km/h | mph | Re-arming |
|---|---|---|---|
| Roll-on, town | 50-90 km/h | 30-50 mph | Steady speed below the threshold for 2 s |
| Roll-on, road | 80-120 km/h | 50-75 mph | Steady speed below the threshold for 2 s |
| Short distance | 0-200 m | 1/8 mile (201 m) | 0 km/h |
| Distance | 0-400 m | 1/4 mile (402 m) | 0 km/h |
| Standing kilometre | 0-1000 m | 0-1 mile (1,609 m) | 0 km/h |
| Braking | 100-0 and 50-0 km/h | 60-0 and 30-0 mph | Above 100 or 50 km/h |
| Free | during the recording | during the recording | — |

- Distances: time and speed when crossing the line. Maximum braking in G stored with the run.
- Conditions to add to each run: wind (Open-Meteo), head or tail according to the heading, slope from the GPS altitude, not very accurate. Run marked “not comparable” above a threshold to be set.
- Target accuracy: around ±0.1 s, to be checked on a real run (GPS 0.9 Hz, accelerometer 199 Hz on the XCover 5).

### 2. Battery: capacity used for calculations

- When the capacity worked out from the bike's energy counter gets within ±5 %, decide which one to use for range and Wh/km. Today: capacity measured on charges, otherwise the nominal 14.4 kWh.
- Limits: not known whether the counter is on the battery side or the motor side; battery % estimated by the bike.

### 3. Trips: analysis by type and temperature

- Grouping by average speed, brackets to be set (e.g. town < 35 km/h, mixed 35-60, road 60-90, highway > 90).
- Grouping by temperature bracket, to be set (e.g. every 5 °C).
- Cross table: number of trips, average Wh/km, estimated range; trips without a temperature left out.

### 4. Forecasts on arrival: battery and time

Already delivered: battery estimated before sending, from the OpenStreetMap route (0.11.11); planned and actual durations written to the log (0.11.7). Remaining:

- Battery on arrival from the Google Maps route, while sending and on the GPS screen; “Arr. 32 %” on the dash for 20 to 30 s at departure.
- Next forecasts corrected by the difference observed; relies on the analysis of version 3. Battery is read to the nearest percent: only reliable over several percent.
- Arrival time corrected for the motorcycle: “Arrival 17:32 · bike about 17:26”. Median of actual ÷ Maps duration, per bracket (peak or off-peak, short or long distance), from 5 trips per bracket; trips left out if the arrival was not detected or the duration is abnormal.

### 5. Google API option

- Optional Google API key: exact route (Routes API) and up to 3 “via” points. Hides the choice of map background when active.

### 6. Change riding mode from the page

- Switch from one mode to another; mode values are still set in the Zero app. Condition: check that the bike accepts the write (frames 16, 18 and 21 are forbidden today).

### 7. Page rewrite, then fewer quality alerts

- Page split by role (proposed, postponed); remove duplicates between “last known status” and offline mode.
- Then reduce the quality check alerts (baseline 1,580).

### 8. Tyre pressure

- Bluetooth valve sensors, listened to without connecting. Choose a model with a known format, sold with an app and without a display: ZEEPIN TP630, BR, DJTPMS, or a family decoded by ZeroLogs (TPMSII, SYTPMS, WODHMIEY / iTPMS, FOBO, HRTPMS, TC.TPMS).
- Otherwise reverse engineering: manufacturer's app on the Android phone, raw advertisements recorded with nRF Connect, one value changed at a time (pressure, temperature).
- To check: listening to the sensors without disturbing the link with the bike.

## 4. Ideas, no decision yet

| Idea | Condition |
|---|---|
| Range worked out by the bike (frame 23: city, road, city and road, highway, city and highway) | Reading to be tried |
| Danger zones: Waze data (otherwise the current source is enough) | To be tested (feasibility) |
| Charging stations along the route (Open Charge Map) | Internet |
| “Go home” button, pictogram on the GPS screen | — |
| Import of a GPX route with waypoints | — |
| Telemetry for video: CSV or GPX per trip (speed, battery %, power, regeneration), for Telemetry Overlay or similar | Stored positions: same caution as for performance runs (offence, GDPR); video synced to the relay phone's clock |
| Battery health over several months, service reminders by mileage | — |
| Several riders (not several bikes): keep each rider's trips apart | See how to pair 2 phones and identify the rider |
| Alert 90 days before the HTTPS authority expires (10 years) | — |
| Renewing the HTTPS authority without interruption | iOS accepts several authorities; to be tested when the time comes |
| Bike moved, motion detection | Unlikely: of little use with the relay alone |

## 5. Technical notes (live frame of the bike)

- 0-3 odometer (÷10 = km); 4-7 energy in kWh; 8-9 “efficiency”; 10-11 speed (÷100 = km/h); 12-15 lean angle (÷10 = degrees); 16-17 power in kW, no decimals; 18-21 torque in N·m; 22-25 regeneration when closing the throttle and 26-29 when braking, in N·m; 30-33 longitude and 34-37 latitude (radians × 10⁸), never written to the log or the capture; 38 battery %. Format from a study of the ZeroLogs 0.40.0 app, no code reused.
- Readings of 14, 21, 23 and 28 December: efficiency and lean angle always 0 on this bike; no battery or motor temperature; byte 71 of the status frame at `a5`, mostly at the start of a connection, purpose unknown.
- Recovered energy: sum of the negative powers, in kWh; bytes 22-29 are torques and do not add up to an energy. Read every 5 s: a peak can be missed, and power without decimals underestimates town riding.
- Charge of 21 December: 90 % shown from 17:34, but still 2 kW for about 15 min; at the end of a charge, the % does not follow the energy received.

## 6. Decisions made and options ruled out

| Subject | Decision | Reason |
|---|---|---|
| “On this phone” mode (30 December) | A test mode only; the intended use is a dedicated phone on the bike | The app is a relay, as its name says; mode never tested on a real ride |
| Tracks kept on the phone (0.12.5) | The latest ones, 2 MB at most; GPX export always from the relay | A size limit adapts to the length of the trips; about 3 KB for 20 km |
| Language, distance and automatic stop (0.12.4) | Chosen on the page only; the relay and the dash follow. Standalone mode: in the app | One place for each setting |
| iPhone ↔ relay link | Keep the iPhone hotspot (Wi-Fi) | Already in place; Bluetooth would need Bluefy or a dedicated iPhone app |
| Crash detection | Not in our app: Liberty Rider stays on the iPhone | No public interface to control it; it already starts automatically |
| Key also required from the iPhone sharing its hotspot (27 December) | Ruled out: still let in without a code | Theft followed by reading the data is unlikely; risk of locking yourself out. To be reviewed if many other people use the app |
| Mobile connection of the bike | Cannot be used by the relay | The bike's modem only talks to the Zero service |
| iPhone calls and texts on the dash | Ruled out | iOS does not let a web page read notifications |
| Distance before choosing the destination | Superseded: since 0.9.19, estimated distance and duration are shown with the route; the Google Maps value remains the reference | Valhalla (free FOSSGIS server, car profile); the Google routing service is paid |
| Lean angle, lateral G, lap timer | Ruled out | Left to dedicated apps |
| On-board camera | Ruled out | Phone in the tank storage compartment, heat and power use |
| Relay phone | Galaxy XCover 5 (Bluetooth 5.0, Android 14) instead of the Galaxy J5 | The J5 (Bluetooth 4.1, Android 7.1.1) is refused by the bike (status 5), including with the Zero app |
| Offline speed limits (0.9.33) | Areas by ISO 3166-2 code, downloaded by the relay from Overpass; Geofabrik added in 0.9.37 (see “Sources of offline areas”) | Geofabrik on the relay: 284 MB for each update and a PBF reader to write; Overpass tried first (FR-33: 26,270 road segments) |
| Address search (0.9.35) | 100 km around the position, then no limit on the second try (postcode added), a single button, no country imposed | Most trips are under 100 km; near a border (France and Spain), a country filter would leave destinations out |
| Feedback messages (0.9.35) | Banner at the top, one at a time, on the page and the Android screens | Choice C, preferred to a box under the field, for consistency across the app |
| Navigation (0.10.4, 0.10.5, 0.12.1) | Bottom bar Home · GPS · Logs · Relay · Settings on every screen (Relay, more technical, second to last since 0.12.1); “…” and “← Home” buttons removed; no way to stop guidance from the home page; round Relay and GPS buttons kept on the home page | Direct access to the main screens; the round buttons are part of the design |
| Source of APK updates (16 December) | File sent from the page, then installed; Google Drive and GitHub ruled out | Simplest solution: nothing to publish or set up |
| Bluetooth frames sent to the bike (17 December) | Reads only (empty frames), plus the guidance frame (31) already in place. Never: 9, 14, 28, 29 (firmware), 15 (CMD_CH), 17 (scheduled charge), 20 (clock), 27 (registration), 33 (feature unlock), nor 16, 18, 21 with content (writes) | The bike does not check who writes; a bad write can stop it from starting (zerologs.bike, list from the ZeroLogs app) |
| Colours (0.10.5) | Mode colours on the home page only; grey icons and buttons; red for risky actions; green for switches | A single interface colour; the bike's colour keeps its meaning |
| Name (0.10.5) | “Zero Gen3 Relay” everywhere, “Zero Gen3 Relay Standalone” in standalone mode | Same name as the Android app |
| Trip and capacity details (0.10.4) | Shown on a tap, closed by a second tap | Short cards by default |
| Sensor measurement (0.10.3) | “Sensors” step of the setup, in the relay app only: GPS alone 10 s, accelerometer and gyroscope 5 s each; outside guidance, phone still | Done once during setup; short durations are enough to measure the rate |
| iPhone ↔ relay link (0.10.0, complete in 0.10.2) | A single WebSocket: status pushed, API requests, relay information and areas pushed when their screen is open; HTTP as a fallback and for files | No more repeated connections and disconnections; a single access path (same checks as the API) |
| Sources of offline areas (0.9.37) | Choice made on the phone: Geofabrik or Overpass, with warnings. Geofabrik (0.9.38): link pasted, downloaded by the relay with progress, or file chosen on the client phone (over Wi-Fi, no mobile data); no automatic search for the region; relay on battery: information only | Overpass down 4 times out of 4 on 13 December; Geofabrik reliable but whole region (298 MB for Aquitaine); relay never on a home Wi-Fi, hence sending from the phone |
