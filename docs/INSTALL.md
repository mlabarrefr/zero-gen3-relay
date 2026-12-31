# Installation guide: certificate, icon, tests

Goes with the [README](../README.md). Read it after step 1 of the README: the app is installed on the relay phone (a dedicated one, with its own Google account), your hotspot is on and the relay, without a SIM card, is connected to it. With an iPhone, the relay also has its **fixed address**, the one you chose (README, step 1, item 4): set it before creating the icon. **[Version française](INSTALL.fr.md)**

“Your phone” is the one you control the relay with (iPhone or Android).

## 1. Install the certificate

The relay page shows the steps for the phone that opens it, iPhone or Android. A link at the top shows the steps for the other one.

The relay creates its own certificate, so that your phone recognises its page and encrypts the link. It is installed **only once**.

**A certificate installed this way gives the relay broad trust.** Install only the one from your own relay, and compare its fingerprint (step 3). The key stays on the relay phone, and in its encrypted backups.

### On iPhone

1. Open **Safari** (not another browser) and type the address shown by the relay, for example `http://172.20.10.14:8080`.
2. Tap **Download the certificate (iPhone)**, then **Allow**, then **Close**.
3. Compare the fingerprint on this page with the one on the relay: relay app → ⚙ Settings → Access and paired phone → **HTTPS certificate**. If they differ, do not go on.
4. Open the iPhone **Settings** app. At the top, tap **Profile Downloaded** → **Install**, enter the iPhone passcode, then confirm. Line missing? General → **VPN & Device Management** → the relay profile.
5. **Often forgotten:** Settings → General → About → at the very bottom, **Certificate Trust Settings** → turn on **Zero Gen3 Relay CA** → Continue.

### On Android

Not tested yet on a real client phone. Menu names change from brand to brand.

1. Open **Chrome** and type the address shown by the relay.
2. Tap **Download the certificate (Android)**, and compare the fingerprint with the one on the relay (⚙ Settings → Access and paired phone → HTTPS certificate).
3. Open the phone's **Settings** → Security → Encryption & credentials → **Install a certificate** → **CA certificate** → Install anyway. On Samsung, look in “Other security settings”.
4. Pick the downloaded file. Android may require a screen lock.

### Check

Open the **https** link of the installation page (it ends with `:8443`). The relay page must open **without a security warning**. If not, go back to step 5 on iPhone, or step 3 on Android.

## 2. Create the icon, like an app

The icon opens the page full screen, without the browser bar. Once the page has been opened from its icon with the relay, it can also open without it and show the last known values.

### On iPhone

1. In **Safari**, open the **https** link (`https://…:8443`). Check that it does start with `https`. If the page asks for the code, do not enter it here.
2. Tap the **Share** button (square with an arrow). Depending on the Safari layout, it is in the page menu.
3. Scroll down and tap **Add to Home Screen**. Option missing? At the very bottom, **Edit Actions**, then add it.
4. Leave **Open as Web App** on, then tap **Add**.
5. Close Safari and open the **new icon**. If it asks for the code, enter the one shown by the relay.

The icon and Safari keep their data separately: always use the icon.

### On Android

1. In **Chrome**, open the **https** link and enter the code shown by the relay.
2. Menu **⋮** → **Add to Home screen** (or “Install app”) → confirm.
3. Open the page from its new icon.

### Has the relay's address changed?

The icon keeps the old address and no longer finds the relay. Set a fixed address on the relay (“Fixed address” step of the assistant), or delete the icon and create it again with the new address. The certificate does not need to be installed again.

## 3. Test

To do while stationary, in this order. Each test relies on the previous one.

| # | Test | How | Expected result |
|---|---|---|---|
| 1 | Link with the relay | Open the icon, **Relay** tab | “Connected” at the top of the screen, last reply a few seconds ago |
| 2 | Setup complete | Same screen, **Setup** card | All steps done (for example “7/7”). Orange card: it opens and shows what is missing |
| 3 | Link with the bike | Turn the ignition on, **Home** tab | “Connected”, battery level and mode shown |
| 4 | Dash | **Settings** → Diagnostics → **Show the test** | An arrow shows on the bike for 15 seconds |
| 5 | Guidance | **GPS** tab: search for an address, send it | Google Maps starts on the relay, the direction shows on the bike |
| 6 | End of guidance | **GPS** tab → stop guidance | The direction disappears |
| 7 | Offline | Turn the hotspot off, open the icon again | The page opens with “Relay out of reach” and the last values |
| 8 | Back online | Turn the hotspot on and keep its screen open | The relay reconnects and the page goes back to “Connected” |

For a first ride, choose a road you know and set the destination before leaving.

**Without a bike:** Settings → Diagnostics → demo mode shows the whole page with made-up data. Nothing is sent to the relay.

## 4. Troubleshooting

| What you see | Likely cause | What to do |
|---|---|---|
| “App blocked to protect your device” when installing | Google Play Protect blocks the app because of notification access | See “App blocked” in step 1 of the README |
| The relay does not join the iPhone hotspot when you leave | The hotspot can be visible for a short time only, especially when turned on from Control Center | Ignition on first, wait about 10 seconds, then turn the hotspot on (or off and on again). Otherwise, stay on Settings → Personal Hotspot until the relay is connected. On the relay, check that auto reconnect is on for this network |
| No page at the `http` address | Your phone and the relay are not on the same network | Check the hotspot and the address shown by the relay. SIM card in the relay: remove it or turn mobile data off |
| Guidance or tracking stops, with a single Android phone | “On this phone” is a test mode: the phone locked itself or went to sleep | Use a dedicated relay: see “A relay first” in the README |
| “Not private” on the `https` link | Certificate not installed, or not turned on (iPhone) | Section 1, step 5 on iPhone, step 3 on Android |
| The icon opens a page with the Safari bar | “Open as Web App” turned off | Delete the icon and create it again |
| Test 4 is greyed out | Bike not connected, or guidance running | Turn the ignition on, or stop guidance |
| Test 4 works, but nothing with test 5 | The relay does not read Google Maps notifications | Relay app → ⚙ Settings → Setup → notification access. Android 13 or later: see “Restricted setting” in the assistant or in the README |
| “GPS -” on the dash, or arrival not detected | Location allowed only while the relay app is on screen | On the relay: Settings → Apps → Zero Gen3 Relay → Permissions → Location → **Allow all the time**, then restart the phone |
| The bike is never found | Official Zero app connected, or pairing to redo | Close the Zero app, then step 3 of the README |

The **relay log** records each connection step: page → Settings → Diagnostics, or relay app → Settings → Relay log. Read it before sharing it: it may hold your network address and device names.

## 5. Back up

- **SD card:** relay app → ⚙ Settings → **Backup** → **Choose folder**. Everything is then automatic. But the card goes with the relay if it is stolen.
- **External copy (optional), before you start:** the Google Drive app (or the app of the service you choose) must be installed, enabled and signed in to an account on the relay phone. Otherwise it does not appear in the Android picker.
- **External copy:** same card, **Choose a file**, then Google Drive or another online service, and save. To do only once: after that, the relay rewrites this file by itself, once a day at most, when it has internet. Check once, from another device, that the file has arrived: the relay hands it to the service but cannot confirm the upload.
- **Password:** page → Settings → Backup → **Copy**. Keep it somewhere other than on the relay: without it, nothing can be restored.
- **Google account:** use one kept for the relay, with your own number or email for recovery.
- **Restore:** relay app → Settings → Backup → **Restore…**, choose the file, then enter the password.

## 6. Update

**From your phone (easiest)**

1. Download the new APK from the [Releases](https://github.com/mlabarrefr/zero-gen3-relay/releases) page, on your phone.
2. Switch the bike off. No guidance or performance measurement running.
3. On the page, **Relay** tab → **App** → **Update the app…**, then choose the `.apk` file.
4. Confirm on the relay screen. The first time, turn on “Allow from this source”.
5. The relay restarts and the page reconnects by itself. If **Update** appears at the top of the page, tap it to reload the page.

**From the relay phone:** download the APK from Releases and open it, as for the first installation.

Do not uninstall the old version: settings, pairing and logs would be lost. The relay refuses a file that is older or signed with another key.

## 7. Remove everything

- **iPhone:** Settings → General → VPN & Device Management → the relay profile → Remove. Then delete the icon.
- **Android:** Settings → Security → Encryption & credentials → user certificates → remove “Zero Gen3 Relay CA”. Then delete the icon.
- **Relay:** uninstall the app. Its settings and logs are erased: make a backup first if needed.
