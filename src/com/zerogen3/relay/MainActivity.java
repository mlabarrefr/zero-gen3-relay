package com.zerogen3.relay;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import static com.zerogen3.relay.I18n.t;

/**
 * Écran Réglages : état, adresse et code pour le téléphone client, affichage (langue, thème, unités),
 * préparation guidée, actions moto, journal. Utile surtout à l'installation et au dépannage.
 */
public class MainActivity extends Activity {
    private final Handler h = new Handler();
    private TextView dot, linkTxt, socTxt, subTxt, urlTxt, pinTxt, wifiHint, setupHead, navTxt, logView, logHead;
    private LinearLayout setupRows, wifiBox, navCard, logBox;
    private TextView bRelease, bResume;
    private boolean setupOpen = true, setupUserToggled = false, logOpen = false, iphone, local;
    private Step[] steps;

    /** Une étape de préparation : vérification + action. */
    private abstract class Step {
        final String title, help; TextView mark, btn;
        Step(String title, String help) { this.title = title; this.help = help; }
        abstract boolean done();
        abstract void fix();
        boolean warn() { return false; }      // fait, mais à reprendre (affiché en orange, compté comme fait)
        String action() { return t("Autoriser", "Allow"); }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Ui.apply(this);
        startService(new Intent(this, RelayService.class));
        local = Checks.MODE_LOCAL.equals(Checks.mode(this));
        iphone = Checks.iphoneClient(this);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout col = Ui.vbox(this);
        col.setPadding(dp(16), dp(20), dp(16), dp(24));
        sv.addView(col);

        // ---- En-tête
        LinearLayout head = Ui.hbox(this);
        head.addView(text("Zero Gen3 Relay", 22, true, Ui.TXT), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(text("v" + RelayService.VERSION, 13, false, Ui.MUT));
        col.addView(head);
        String client = iphone ? "iPhone" : "Android";
        col.addView(text(local ? t("Mode : sur ce téléphone. Réglages, autorisations et journal.", "Mode: on this phone. Settings, permissions and log.")
                               : t("Mode : relais pour ", "Mode: relay for ") + client + t(". Le relais tourne en arrière-plan : cet écran sert à l'installation et au dépannage.",
                                                                                         ". The relay runs in the background: this screen is for setup and troubleshooting."), 13, false, Ui.MUT));
        LinearLayout modeRow = Ui.hbox(this);
        if (local) {
            TextView open = Ui.button(this, t("Écran moto", "Bike screen"), true, new View.OnClickListener() { public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, MotoActivity.class)); finish(); } });
            LinearLayout.LayoutParams h1 = new LinearLayout.LayoutParams(0, -2, 1); h1.setMargins(0, 0, dp(8), 0);
            modeRow.addView(open, h1);
        }
        if (!local) {
            TextView sim = Ui.button(this, t("Simulateur", "Simulator"), true, new View.OnClickListener() { public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SimActivity.class)); } });
            LinearLayout.LayoutParams h2 = new LinearLayout.LayoutParams(0, -2, 1); h2.setMargins(0, 0, dp(8), 0);
            modeRow.addView(sim, h2);
        }
        modeRow.addView(Ui.button(this, t("Relancer l'assistant", "Run setup again"), false, new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(MainActivity.this, WizardActivity.class)); finish(); } }), new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(modeRow);

        // ---- État de la moto
        LinearLayout hero = Ui.card(this, col);
        LinearLayout r1 = Ui.hbox(this);
        dot = text("●", 18, false, Ui.MUT); dot.setPadding(0, 0, dp(8), 0);
        r1.addView(dot);
        linkTxt = text(t("Démarrage…", "Starting…"), 18, true, Ui.TXT);
        r1.addView(linkTxt, new LinearLayout.LayoutParams(0, -2, 1));
        socTxt = text("", 30, true, Ui.TXT);
        r1.addView(socTxt);
        hero.addView(r1);
        subTxt = text("", 13, false, Ui.MUT);
        hero.addView(subTxt);

        // ---- Accès depuis le téléphone client
        LinearLayout ip = Ui.card(this, col);
        if (local) ip.setVisibility(View.GONE);
        ip.addView(Ui.label(this, iphone ? t("SUR L'IPHONE", "ON THE IPHONE") : t("SUR L'ANDROID CLIENT", "ON THE CLIENT ANDROID")));
        ip.addView(text(iphone ? t("Ouvrir cette adresse dans Safari (toucher pour copier) :", "Open this address in Safari (tap to copy):")
                               : t("Ouvrir cette adresse dans Chrome (toucher pour copier) :", "Open this address in Chrome (tap to copy):"), 14, false, Ui.MUT));
        urlTxt = text("…", 19, true, Ui.OK);   // 23 caractères en chasse fixe : tient sur un écran de 360 dp
        urlTxt.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        urlTxt.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            copy(t("Adresse du relais", "Relay address"), urlTxt.getText().toString(), t("Adresse copiée", "Address copied")); } });
        ip.addView(urlTxt);
        installTxt = text("", 13, false, Ui.WARN);
        ip.addView(installTxt);
        ip.addView(text(t("Puis saisir le code (une seule fois, pour associer le téléphone) :", "Then enter the code (once, to pair the phone):"), 14, false, Ui.MUT));
        pinTxt = text("····", 34, true, Ui.TXT);
        pinTxt.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        pinTxt.setLetterSpacing(0.3f);
        ip.addView(pinTxt);
        if (iphone) {
            final String fh = t("Toujours la même adresse", "Always the same address");
            final TextView fixHead = text(fh + " ▸", 14, true, Ui.MUT);
            final TextView fixBody = text(t("Le partage de connexion de l'iPhone peut donner une adresse différente à chaque connexion. "
                + "Pour la fixer (une seule fois) : Réglages Wi-Fi de l'Android → réseau de l'iPhone → Modifier → Options avancées → Paramètres IP : Statique, puis\n"
                + "• Adresse IP : 172.20.10.14\n• Passerelle : 172.20.10.1\n• Longueur du préfixe : 28\n• DNS 1 : 172.20.10.1\n"
                + "Les noms des menus varient selon les téléphones. L'adresse à ouvrir deviendra http://172.20.10.14:8080 ; l'enregistrer en favori sur l'iPhone.",
                  "The iPhone's hotspot may give a different address at each connection. "
                + "To fix it (once): Android Wi-Fi settings → iPhone network → Modify → Advanced options → IP settings: Static, then\n"
                + "• IP address: 172.20.10.14\n• Gateway: 172.20.10.1\n• Prefix length: 28\n• DNS 1: 172.20.10.1\n"
                + "Menu names vary between phones. The address to open becomes http://172.20.10.14:8080; bookmark it on the iPhone."), 13, false, Ui.MUT);
            fixBody.setVisibility(View.GONE);
            fixHead.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                boolean open = fixBody.getVisibility() != View.VISIBLE;
                fixBody.setVisibility(open ? View.VISIBLE : View.GONE); fixHead.setText(fh + (open ? " ▾" : " ▸")); } });
            ip.addView(fixHead); ip.addView(fixBody);
        } else {
            ip.addView(text(t("L'adresse peut changer d'une connexion à l'autre : la vérifier ici si la page ne répond plus.",
                              "The address may change between connections: check it here if the page stops responding."), 12, false, Ui.MUT));
        }
        wifiBox = Ui.vbox(this);
        wifiHint = text(iphone ? t("Pas de Wi-Fi : activer le partage de connexion de l'iPhone, puis s'y connecter ici.", "No Wi-Fi: turn on the iPhone's hotspot, then join it here.")
                               : t("Pas de Wi-Fi : activer le point d'accès du téléphone client, puis s'y connecter ici.", "No Wi-Fi: turn on the client phone's hotspot, then join it here."), 14, false, Ui.WARN);
        wifiBox.addView(wifiHint);
        wifiBox.addView(Ui.button(this, t("Ouvrir les réglages Wi-Fi", "Open Wi-Fi settings"), true, new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); } }));
        ip.addView(wifiBox);

        // ---- Téléphone associé (jeton unique)
        LinearLayout pc = Ui.card(this, col);
        if (local) pc.setVisibility(View.GONE);
        pc.addView(Ui.label(this, t("TÉLÉPHONE ASSOCIÉ", "PAIRED PHONE")));
        pairTxt = text("", 14, false, Ui.TXT);
        pc.addView(pairTxt);
        bUnpair = Ui.button(this, t("Dissocier le téléphone…", "Unpair the phone…"), false, new View.OnClickListener() { public void onClick(View v) {
            new AlertDialog.Builder(MainActivity.this)
                .setTitle(t("Dissocier le téléphone ?", "Unpair the phone?"))
                .setMessage(t("Le téléphone associé perd l'accès au relais. Le prochain appareil qui saisira le code sera associé à sa place.",
                              "The paired phone loses access to the relay. The next device that enters the code will be paired instead."))
                .setNegativeButton(t("Annuler", "Cancel"), null)
                .setPositiveButton(t("Dissocier", "Unpair"), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                    RelayService s = RelayService.instance; if (s != null) { s.unpair(); toast(t("Téléphone dissocié", "Phone unpaired")); } } })
                .show();
        } });
        pc.addView(bUnpair);
        pc.addView(text(t("Un seul téléphone a accès au relais. Pour en changer : le dissocier ici, puis saisir le code sur le nouveau.",
                          "Only one phone can access the relay. To change it: unpair it here, then enter the code on the new one."), 12, false, Ui.MUT));

        // ---- Certificat HTTPS
        LinearLayout cc = Ui.card(this, col);
        if (local) cc.setVisibility(View.GONE);
        cc.addView(Ui.label(this, t("CERTIFICAT HTTPS", "HTTPS CERTIFICATE")));
        certTxt = text("", 13, false, Ui.TXT);
        certTxt.setTypeface(Typeface.MONOSPACE);
        cc.addView(certTxt);
        cc.addView(text(t("Ancienne page HTTP (secours, moins sûre)", "Old HTTP page (fallback, less secure)"), 14, true, Ui.TXT));
        cc.addView(Ui.segmented(this, new String[]{t("Désactivée", "Off"), t("Autorisée", "Allowed")}, new String[]{"0", "1"},
            Checks.prefs(this).getBoolean("legacyHttp", false) ? "1" : "0", new Ui.Pick() { public void on(String v) {
                Checks.prefs(MainActivity.this).edit().putBoolean("legacyHttp", "1".equals(v)).apply();
                RelayService s = RelayService.instance; if (s != null) s.log("HTTP 8080 : ancienne page " + ("1".equals(v) ? "autorisée (secours)" : "désactivée"));
            } }));
        cc.addView(Ui.button(this, t("Régénérer l'autorité…", "Regenerate the authority…"), false, new View.OnClickListener() { public void onClick(View v) {
            new AlertDialog.Builder(MainActivity.this)
                .setTitle(t("Régénérer l'autorité ?", "Regenerate the authority?"))
                .setMessage(t("Le certificat installé sur l'iPhone ne sera plus reconnu : il faudra installer le nouveau (http://…:8080) et supprimer l'ancien profil.",
                              "The certificate installed on the iPhone will no longer be recognised: install the new one (http://…:8080) and remove the old profile."))
                .setNegativeButton(t("Annuler", "Cancel"), null)
                .setPositiveButton(t("Régénérer", "Regenerate"), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                    RelayService s = RelayService.instance; if (s != null) s.regenerateCa(); } })
                .show();
        } }));

        // ---- Arrêt automatique du guidage (mode relais)
        LinearLayout as = Ui.card(this, col);
        if (local) as.setVisibility(View.GONE);
        as.addView(Ui.label(this, t("ARRÊT AUTOMATIQUE DU GUIDAGE", "AUTOMATIC GUIDANCE STOP")));
        as.addView(text(t("Si le relais n'est plus alimenté (contact coupé) et n'est plus connecté au partage de l'iPhone, le guidage Google Maps est arrêté après :",
                          "If the relay is no longer powered (ignition off) and no longer connected to the iPhone hotspot, Google Maps guidance is stopped after:"), 13, false, Ui.MUT));
        as.addView(Ui.segmented(this, new String[]{"15 s", "30 s", "45 s", "60 s"}, new String[]{"15", "30", "45", "60"},
            String.valueOf(Checks.prefs(this).getInt("autoStopSec", 60)), new Ui.Pick() { public void on(String v) {
                Checks.prefs(MainActivity.this).edit().putInt("autoStopSec", Integer.parseInt(v)).apply();
                RelayService s = RelayService.instance; if (s != null) s.log("Arrêt automatique du guidage : délai " + v + " s");
            } }));

        // ---- Guidage en cours (affiché seulement pendant un guidage)
        navCard = Ui.card(this, col);
        navCard.addView(Ui.label(this, t("GUIDAGE EN COURS", "GUIDANCE ACTIVE")));
        navTxt = text("", 15, false, Ui.TXT);
        navCard.addView(navTxt);

        // ---- Affichage : langue, thème, unités (réglages de ce téléphone)
        LinearLayout disp = Ui.card(this, col);
        disp.addView(Ui.label(this, t("AFFICHAGE", "DISPLAY")));
        disp.addView(text(t("Langue", "Language"), 14, true, Ui.TXT));
        disp.addView(Ui.segmented(this, new String[]{"Auto", "Français", "English"}, new String[]{I18n.AUTO, I18n.FR, I18n.EN}, I18n.lang(this), setter("lang")));
        disp.addView(text(t("Thème", "Theme"), 14, true, Ui.TXT));
        disp.addView(Ui.segmented(this, new String[]{"Auto", t("Clair", "Light"), t("Sombre", "Dark")}, new String[]{I18n.AUTO, I18n.LIGHT, I18n.DARK}, I18n.theme(this), setter("theme")));
        disp.addView(text(t("Unités", "Units"), 14, true, Ui.TXT));
        disp.addView(Ui.segmented(this, new String[]{"km/h", "mph"}, new String[]{I18n.KMH, I18n.MPH}, I18n.unit(this), setter("unit")));
        disp.addView(text(t("Taille d'affichage (écran moto)", "Display size (bike screen)"), 14, true, Ui.TXT));
        disp.addView(Ui.segmented(this, new String[]{"85 %", "100 %", "115 %"}, new String[]{"85", "100", "115"}, I18n.size(this), setter("size")));
        disp.addView(Ui.segmented(this, new String[]{"130 %", "150 %", "175 %"}, new String[]{"130", "150", "175"}, I18n.size(this), setter("size")));
        disp.addView(text(t("Luminosité minimale (économise la batterie, limite la chaleur)", "Minimum brightness (saves battery, less heat)"), 14, true, Ui.TXT));
        disp.addView(Ui.segmented(this, new String[]{t("Oui", "Yes"), t("Non", "No")}, new String[]{"1", "0"}, Checks.dimWanted(this) ? "1" : "0", new Ui.Pick() { public void on(String v) {
            Checks.setDim(MainActivity.this, "1".equals(v));
            RelayService s = RelayService.instance; if (s != null) s.applyBrightness();
            recreate();
        } }));
        disp.addView(text(t("« Auto » suit la langue et le thème du téléphone. La langue et l'unité choisies ici s'appliquent aussi au texte affiché sur le tableau de bord de la moto.",
                            "“Auto” follows the phone's language and theme. The language and unit chosen here also apply to the text shown on the bike's dashboard."), 12, false, Ui.MUT));

        // ---- Installation
        LinearLayout prep = Ui.card(this, col);
        LinearLayout ph = Ui.hbox(this);
        setupHead = text(t("Installation", "Setup"), 16, true, Ui.TXT);
        ph.addView(setupHead, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView chev = text("▾", 16, false, Ui.MUT);
        ph.addView(chev);
        ph.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            setupOpen = !setupOpen; setupUserToggled = true; setupRows.setVisibility(setupOpen ? View.VISIBLE : View.GONE);
            chev.setText(setupOpen ? "▾" : "▸");
        } });
        prep.addView(ph);
        setupRows = Ui.vbox(this);
        prep.addView(setupRows);
        steps = new Step[] {
            new Step(t("Localisation", "Location"), t("Exigée par Android pour le Bluetooth", "Required by Android for Bluetooth")) {
                boolean done() { return Checks.locationOk(MainActivity.this); }
                void fix() {
                    if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
                    else startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                } },
            new Step(t("Accès aux notifications", "Notification access"), t("Pour lire le guidage Google Maps", "To read Google Maps guidance")) {
                boolean done() { return Checks.notifOk(MainActivity.this); }
                void fix() { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } },
            new Step(t("Affichage par-dessus les apps", "Display over other apps"),
                     local ? t("Pour lancer Google Maps quand l'appli est en arrière-plan", "To start Google Maps while the app is in the background")
                           : t("Pour lancer Google Maps depuis le téléphone client", "To start Google Maps from the client phone")) {
                boolean done() { return Checks.overlayOk(MainActivity.this); }
                void fix() { if (Build.VERSION.SDK_INT >= 23) startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); } },
            new Step(t("Batterie non optimisée", "Battery not optimized"), t("Pour qu'Android ne coupe pas le relais", "So Android does not stop the relay")) {
                boolean done() { return Checks.batteryOk(MainActivity.this); }
                void fix() { if (Build.VERSION.SDK_INT >= 23) startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); } },
            new Step(t("Écran toujours allumé", "Screen always on"), t("Options de développement → « Rester activé » : sans lui, le guidage ne marche pas écran éteint",
                                                                       "Developer options → “Stay awake”: without it, guidance does not work with the screen off")) {
                boolean done() { return Checks.stayAwakeOk(MainActivity.this); }
                void fix() { Checks.openDevOptions(MainActivity.this); } },
            new Step(t("Aucun verrouillage d'écran", "No screen lock"), t("Réglages → Écran de verrouillage → Aucun : avec un code, le relais ne peut pas réveiller le téléphone pour le guidage",
                                                                         "Settings → Lock screen → None: with a PIN, the relay cannot wake the phone for guidance")) {
                boolean done() { return local || !Checks.lockSecure(MainActivity.this); }
                void fix() { try { startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); } } },
            new Step(t("Accès aux données d'utilisation", "Usage access"), t("Pour vérifier que Google Maps a bien démarré au démarrage du téléphone (et le rouvrir s'il plante)",
                                                                         "To check Google Maps started when the phone boots (and reopen it if it crashes)")) {
                boolean done() { return Checks.usageOk(MainActivity.this); }
                void fix() { Checks.openUsageSettings(MainActivity.this); } },
            new Step(t("Modifier les paramètres système", "Modify system settings"), t("Pour mettre la luminosité au minimum", "To set the brightness to minimum")) {
                boolean done() { return !Checks.dimWanted(MainActivity.this) || Checks.writeSettingsOk(MainActivity.this); }
                void fix() { Checks.openWriteSettings(MainActivity.this); } },
            new Step(iphone ? t("Wi-Fi de l'iPhone", "iPhone Wi-Fi") : t("Wi-Fi du téléphone client", "Client phone Wi-Fi"),
                     iphone ? t("Partage de connexion de l'iPhone", "iPhone Personal Hotspot") : t("Point d'accès du téléphone client", "Client phone hotspot")) {
                boolean done() { if (local) return true; return Checks.firstIp().length() > 0; }
                void fix() { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); } },
            new Step(t("Données Radars France", "France speed camera data"), t("Pour les zones de danger : à récupérer (data.gouv.fr), puis à vérifier tous les 6 mois",
                                                                               "For danger zones: download them (data.gouv.fr), then check every 6 months")) {
                boolean done() { RelayService s = RelayService.instance; return s != null && !"none".equals(s.radarsState()); }
                boolean warn() { RelayService s = RelayService.instance; return s != null && "old".equals(s.radarsState()); }
                String action() { return t("Récupérer", "Download"); }
                void fix() { radarsUpdate(); } },
        };
        for (int i = 0; i < steps.length; i++) addStep(i + 1, steps[i]);

        // ---- Zones de danger : données Radars France
        LinearLayout dz = Ui.card(this, col);
        dz.addView(Ui.label(this, t("ZONES DE DANGER", "DANGER ZONES")));
        dz.addView(text(t("Source : récupération des données Radars France (data.gouv.fr, Ministère de l'Intérieur)", "Source: France speed camera data (data.gouv.fr, French Ministry of the Interior)"), 14, true, Ui.TXT));
        radarsTxt = text("", 13, false, Ui.MUT);
        dz.addView(radarsTxt);
        LinearLayout dzr = Ui.hbox(this);
        LinearLayout.LayoutParams d1 = new LinearLayout.LayoutParams(0, -2, 1); d1.setMargins(0, 0, dp(8), 0);
        dzr.addView(Ui.button(this, t("Récupérer maintenant", "Download now"), true, new View.OnClickListener() { public void onClick(View v) { radarsUpdate(); } }), d1);
        dzr.addView(Ui.button(this, t("Importer un fichier", "Import a file"), false, new View.OnClickListener() { public void onClick(View v) {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try { startActivityForResult(i, REQ_RADARS); } catch (Exception e) { toast(t("Sélecteur de fichiers indisponible", "File picker unavailable")); }
        } }), new LinearLayout.LayoutParams(0, -2, 1));
        dz.addView(dzr);
        dz.addView(text(t("Tu restes responsable de la mise à jour : la ligne passe en rouge au-delà de 6 mois. Les réglages des zones se font sur la page (Admin).",
                          "Keeping the data up to date is your responsibility: the line turns red after 6 months. Zone settings are on the page (Admin)."), 12, false, Ui.MUT));

        // ---- Sauvegarde (carte SD)
        LinearLayout bk = Ui.card(this, col);
        bk.addView(Ui.label(this, t("SAUVEGARDE", "BACKUP")));
        bkTxt = text("", 13, false, Ui.MUT);
        bk.addView(bkTxt);
        LinearLayout bkr = Ui.hbox(this);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, -2, 1); b1.setMargins(0, 0, dp(8), 0);
        bkr.addView(Ui.button(this, t("Choisir le dossier", "Choose folder"), true, new View.OnClickListener() { public void onClick(View v) { RestoreUi.pickDir(MainActivity.this); } }), b1);
        bkr.addView(Ui.button(this, t("Restaurer…", "Restore…"), false, new View.OnClickListener() { public void onClick(View v) { RestoreUi.pickFile(MainActivity.this); } }), new LinearLayout.LayoutParams(0, -2, 1));
        bk.addView(bkr);
        bk.addView(text(t("Choisis un dossier sur la carte SD : il est gardé si l'appli est désinstallée. Sauvegarde chiffrée après chaque charge ou trajet et une fois par jour (5 gardées). Mot de passe : sur l'iPhone, Admin → Sauvegarde.",
                          "Choose a folder on the SD card: it is kept if the app is uninstalled. Encrypted backup after each charge or trip and once a day (5 kept). Password: on the iPhone, Admin → Backup."), 12, false, Ui.MUT));

        // ---- Moto
        LinearLayout moto = Ui.card(this, col);
        moto.addView(Ui.label(this, t("MOTO", "BIKE")));
        bRelease = Ui.button(this, t("Libérer la moto", "Release the bike"), false, new View.OnClickListener() { public void onClick(View v) {
            RelayService s = RelayService.instance; if (s != null) s.handleLocal("/api/release");
            toast(t("Moto libérée : l'appli Zero officielle peut s'y connecter", "Bike released: the official Zero app can connect")); } });
        moto.addView(bRelease);
        bResume = Ui.button(this, t("Reprendre la connexion", "Reconnect"), true, new View.OnClickListener() { public void onClick(View v) {
            RelayService s = RelayService.instance; if (s != null) s.handleLocal("/api/resume"); } });
        moto.addView(bResume);
        moto.addView(text(t("« Libérer » laisse la place à l'appli Zero officielle ou à Bluefy : la moto n'accepte qu'une connexion à la fois.",
                            "“Release” makes room for the official Zero app or Bluefy: the bike accepts only one connection at a time."), 12, false, Ui.MUT));
        moto.addView(Ui.button(this, t("Oublier la moto…", "Forget the bike…"), false, new View.OnClickListener() { public void onClick(View v) {
            new AlertDialog.Builder(MainActivity.this)
                .setTitle(t("Oublier la moto ?", "Forget the bike?"))
                .setMessage(t("Le relais oubliera la moto mémorisée, supprimera son appairage Bluetooth dans Android, puis la recherchera à nouveau (contact mis, à proximité). Le code affiché sur le tableau de bord sera demandé.",
                              "The relay will forget the saved bike, remove its Bluetooth pairing in Android, then search again (ignition on, nearby). The code shown on the dashboard will be requested."))
                .setNegativeButton(t("Annuler", "Cancel"), null)
                .setPositiveButton(t("Oublier", "Forget"), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                    RelayService s = RelayService.instance; if (s != null) s.forgetBike(); } })
                .show(); } }));

        // ---- Journal (replié)
        LinearLayout jl = Ui.card(this, col);
        LinearLayout jh = Ui.hbox(this);
        logHead = text(t("Journal (dépannage)", "Log (troubleshooting)"), 16, true, Ui.TXT);
        jh.addView(logHead, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView jchev = text("▸", 16, false, Ui.MUT);
        jh.addView(jchev);
        jh.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            logOpen = !logOpen; logBox.setVisibility(logOpen ? View.VISIBLE : View.GONE); jchev.setText(logOpen ? "▾" : "▸"); } });
        jl.addView(jh);
        logBox = Ui.vbox(this); logBox.setVisibility(View.GONE);
        LinearLayout lb = Ui.hbox(this);
        TextView share = Ui.button(this, t("Partager", "Share"), true, new View.OnClickListener() { public void onClick(View v) {
            RelayService s = RelayService.instance; if (s == null) return;
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, t("Journal Zero Gen3 Relay", "Zero Gen3 Relay log"));
            i.putExtra(Intent.EXTRA_TEXT, s.logText());
            startActivity(Intent.createChooser(i, t("Partager le journal", "Share the log"))); } });
        TextView copyB = Ui.button(this, t("Copier", "Copy"), false, new View.OnClickListener() { public void onClick(View v) {
            RelayService s = RelayService.instance; if (s != null) copy("Zero Gen3 Relay", s.logText(), t("Journal copié", "Log copied")); } });
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1); half.setMargins(0, 0, dp(8), 0);
        lb.addView(share, half); lb.addView(copyB, new LinearLayout.LayoutParams(0, -2, 1));
        logBox.addView(lb);
        logBox.addView(text(t("15 dernières lignes, la plus récente en haut. « Partager » envoie le journal complet (mail, messagerie…). Le journal reste en français.",
                              "Last 15 lines, newest first. “Share” sends the full log (mail, messaging…). The log itself stays in French."), 12, false, Ui.MUT));
        logView = text("", 11, false, Ui.MUT);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logBox.addView(logView);
        jl.addView(logBox);

        setContentView(sv);
    }

    /** Enregistre un réglage d'affichage et redessine l'écran. */
    private Ui.Pick setter(final String key) {
        return new Ui.Pick() { public void on(String v) {
            I18n.set(MainActivity.this, key, v);
            RelayService s = RelayService.instance; if (s != null) s.displayChanged();
            recreate();
        } };
    }

    @Override protected void onResume() {
        super.onResume();
        if (AppLock.guard(this)) return;                // iPhone associé absent : code d'accès
        h.post(refresh);
        RelayService s = RelayService.instance; if (s != null) s.applyBrightness();   // autorisation peut-être accordée entre-temps
    }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(refresh); AppLock.touch(); }

    private final Runnable refresh = new Runnable() { public void run() {
        RelayService s = RelayService.instance;
        if (s == null) { linkTxt.setText(t("Démarrage du relais…", "Starting the relay…")); h.postDelayed(this, 1000); return; }
        BikeState st = s.st;
        String ips; boolean connected, released, nav, stuck; int soc; String link, mode, navNext, navShown; int navDist, phoneBatt;
        synchronized (st) {
            stuck = st.bikeStuck; ips = st.relayIps; connected = st.connected; released = st.released; soc = st.soc; link = st.link; mode = st.powerMode;
            nav = st.navActive; navNext = st.navNext; navDist = st.navDistM; navShown = st.navShown; phoneBatt = st.phoneBatt;
        }
        // état moto
        dot.setTextColor(stuck ? Ui.ERR : connected ? Ui.OK : released ? Ui.WARN : Ui.ERR);
        linkTxt.setText(stuck ? t("La moto ne répond plus : couper puis remettre le contact", "The bike stopped responding: switch the ignition off and on")
            : connected ? t("Moto connectée", "Bike connected") : released ? t("Moto libérée", "Bike released") : I18n.link(link));
        socTxt.setText(soc >= 0 && connected ? soc + " %" : "");
        subTxt.setText(t("Relais : ", "Relay: ") + modeLabel(mode) + (phoneBatt >= 0 ? t(" · téléphone ", " · phone ") + phoneBatt + " %" : ""));
        bRelease.setVisibility(released ? View.GONE : View.VISIBLE);
        bResume.setVisibility(released ? View.VISIBLE : View.GONE);
        // téléphone client
        String first = "";
        for (String ip : ips.split(",\\s*")) if (ip.length() > 0) { first = ip; break; }
        urlTxt.setText(first.length() == 0 ? "—" : "https://" + first + ":" + RelayService.PORT_TLS);
        installTxt.setText(first.length() == 0 ? "" : t("Première fois : ouvrir http://" + first + ":" + RelayService.PORT + " pour installer le certificat du relais.",
                                                        "First time: open http://" + first + ":" + RelayService.PORT + " to install the relay certificate."));
        // certificat HTTPS
        if (s.tls != null && s.tls.ca() != null) {
            java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.FRANCE);
            certTxt.setText(t("Empreinte de l'autorité (SHA-256) :\n", "Authority fingerprint (SHA-256):\n") + s.tls.caFingerprint()
                + t("\nAutorité valable jusqu'au ", "\nAuthority valid until ") + df.format(s.tls.ca().getNotAfter())
                + (s.tls.leaf() != null ? t("\nCertificat serveur jusqu'au ", "\nServer certificate until ") + df.format(s.tls.leaf().getNotAfter())
                    + t(" (renouvelé automatiquement)\nAdresses couvertes : ", " (renewed automatically)\nAddresses covered: ") + android.text.TextUtils.join(", ", s.tls.sanIps()) : ""));
        } else certTxt.setText(t("Certificat en préparation…", "Certificate being prepared…"));
        pinTxt.setText(s.pin());
        wifiBox.setVisibility(first.length() == 0 ? View.VISIBLE : View.GONE);
        // guidage
        navCard.setVisibility(nav ? View.VISIBLE : View.GONE);
        if (nav) navTxt.setText(navDist + " m · " + navNext + (navShown.length() > 0 ? t("\n\nSur la moto :\n", "\n\nOn the bike:\n") + navShown : ""));
        // préparation
        int ok = 0;
        for (Step p : steps) {
            boolean d = p.done(), w = d && p.warn(); if (d) ok++;
            p.mark.setText(d ? "✓" : "!");
            p.mark.setTextColor(w ? Ui.WARN : d ? Ui.OK : Ui.WARN);
            p.btn.setVisibility(d && !w ? View.GONE : View.VISIBLE);
        }
        boolean all = ok == steps.length;
        // téléphone associé
        String pi = s.pairedInfo();
        pairTxt.setText(pi.length() == 0 ? t("Aucun : le premier appareil qui saisira le code sera associé.", "None: the first device that enters the code will be paired.") : pi);
        pairTxt.setTextColor(pi.length() == 0 ? Ui.WARN : Ui.TXT);
        bUnpair.setVisibility(pi.length() == 0 ? View.GONE : View.VISIBLE);
        // données radars
        String rs = s.radarsState();
        long rat = s.prefs.getLong("radarsCheckedAt", 0);
        radarsTxt.setText("none".equals(rs) ? t("Jamais importées : zones radar inactives", "Never imported: speed camera zones inactive")
            : t("Dernière vérification : ", "Last check: ") + new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.FRANCE).format(new java.util.Date(rat))
              + t(" · fichier du ", " · file dated ") + s.prefs.getString("radarsFileDate", "?") + " · " + s.prefs.getInt("radarsCount", 0) + " radars"
              + ("old".equals(rs) ? t("\nPlus de 6 mois : à mettre à jour", "\nOlder than 6 months: update it") : ""));
        radarsTxt.setTextColor("ok".equals(rs) ? Ui.MUT : Ui.ERR);
        android.content.SharedPreferences bp = Checks.prefs(MainActivity.this);
        long bkAt = bp.getLong(BackupStore.K_AT, 0); String bkErr = bp.getString(BackupStore.K_ERR, null);
        boolean bkDir = BackupStore.dir(MainActivity.this) != null;
        bkTxt.setText(!bkDir ? t("Aucun dossier choisi : pas de sauvegarde automatique", "No folder chosen: no automatic backup")
            : bkErr != null ? t("Dernière sauvegarde en échec : ", "Last backup failed: ") + bkErr
            : bkAt == 0 ? t("Dossier choisi, première sauvegarde en cours", "Folder chosen, first backup in progress")
            : t("Dernière sauvegarde : ", "Last backup: ") + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(new java.util.Date(bkAt)));
        bkTxt.setTextColor(!bkDir || bkErr != null || System.currentTimeMillis() - bkAt > 7 * BackupStore.DAY ? Ui.ERR : Ui.MUT);
        setupHead.setText(all ? t("Installation : tout est prêt ✓", "Setup: all ready ✓") : t("Installation : ", "Setup: ") + ok + "/" + steps.length);
        setupHead.setTextColor(all ? Ui.OK : Ui.TXT);
        if (!setupUserToggled) { setupOpen = !all; setupRows.setVisibility(setupOpen ? View.VISIBLE : View.GONE); }
        // journal
        if (logOpen) {
            String[] ls = s.logText().split("\n"); StringBuilder lt = new StringBuilder();
            for (int k = ls.length - 1, n = 0; k >= 0 && n < 15; k--) { if (ls[k].length() > 0 && Character.isDigit(ls[k].charAt(0))) { lt.append(ls[k]).append('\n'); n++; } }
            logView.setText(lt.toString());
        }
        h.postDelayed(this, 2000);
    } };

    private static String modeLabel(String m) {
        if ("FULL".equals(m)) return t("plein régime (contact mis)", "full power (ignition on)");
        if ("ECO".equals(m)) return t("éco (contact coupé)", "eco (ignition off)");
        if ("SLEEP".equals(m)) return t("veille", "standby");
        if ("OFF".equals(m)) return t("arrêt (batterie faible)", "stopped (low battery)");
        return m == null || m.length() == 0 ? "–" : m;
    }

    // ---------- Construction de l'écran ----------
    private void addStep(int n, final Step p) {
        LinearLayout row = Ui.hbox(this);
        row.setPadding(0, dp(10), 0, dp(10));
        p.mark = text("!", 18, true, Ui.WARN);
        p.mark.setGravity(Gravity.CENTER);
        row.addView(p.mark, new LinearLayout.LayoutParams(dp(28), -2));
        LinearLayout tb = Ui.vbox(this);
        TextView tt = text(n + ". " + p.title, 15, true, Ui.TXT); tt.setPadding(0, 0, 0, 0);
        TextView th = text(p.help, 12, false, Ui.MUT); th.setPadding(0, 0, 0, 0);
        tb.addView(tt); tb.addView(th);
        row.addView(tb, new LinearLayout.LayoutParams(0, -2, 1));
        p.btn = Ui.pill(this, p.action(), new View.OnClickListener() { public void onClick(View v) { p.fix(); } });
        row.addView(p.btn);
        setupRows.addView(row);
    }

    private TextView text(String s, int sp, boolean bold, int color) { return Ui.text(this, s, sp, bold, color); }
    private void copy(String label, String txt, String msg) {
        ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(label, txt));
        toast(msg);
    }
    static final int REQ_RADARS = 42;
    private TextView pairTxt, bUnpair, certTxt, installTxt;
    private TextView radarsTxt, bkTxt;

    private void radarsUpdate() {
        final RelayService s = RelayService.instance; if (s == null) return;
        toast(t("Récupération en cours…", "Downloading…"));
        new Thread(new Runnable() { public void run() {
            final String m = s.radarsUpdate();
            h.post(new Runnable() { public void run() { Toast.makeText(MainActivity.this, m, Toast.LENGTH_LONG).show(); } });
        } }).start();
    }

    @Override protected void onActivityResult(int req, int res, final Intent data) {
        super.onActivityResult(req, res, data);
        if (RestoreUi.onResult(this, req, res, data, null)) return;
        if (req != REQ_RADARS || res != RESULT_OK || data == null || data.getData() == null) return;
        final RelayService s = RelayService.instance; if (s == null) return;
        new Thread(new Runnable() { public void run() {
            String m;
            try {
                java.io.InputStream in = getContentResolver().openInputStream(data.getData());
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > 4 * 1024 * 1024) throw new Exception(t("fichier trop gros", "file too large")); }
                in.close();
                m = s.radarsImport(b.toByteArray());
            } catch (Exception e) { m = t("Lecture impossible : ", "Cannot read: ") + e.getMessage(); }
            final String fm = m;
            h.post(new Runnable() { public void run() { Toast.makeText(MainActivity.this, fm, Toast.LENGTH_LONG).show(); } });
        } }).start();
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }
    private int dp(int v) { return Ui.dp(this, v); }
}
