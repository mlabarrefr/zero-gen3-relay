package com.zerogen3.relay;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Service permanent : liaison moto, serveur web pour l'iPhone, relais de navigation,
 * limitation de vitesse OpenStreetMap et gestion de l'énergie (prises USB de la moto alimentées contact mis).
 */
public class RelayService extends Service implements ZeroBle.Listener, WebServer.Handler {
    public static volatile RelayService instance;
    public static final int PORT = 8080, PORT_TLS = 8443;
    static final String VERSION = "0.9.16";
    static final String ACTION_ALARM = "com.zerogen3.relay.WAKE";

    // Modes d'énergie
    static final int MODE_FULL = 0, MODE_ECO = 1, MODE_SLEEP = 2, MODE_OFF = 3;
    static final String[] MODE_NAMES = {"Plein régime (alimenté)", "Éco (sur batterie, lecture toutes les 60 s)",
            "Veille (sur batterie, essai toutes les 5 min)", "Arrêt (batterie du téléphone < 20 %)"};

    final BikeState st = new BikeState();
    private HandlerThread thread;
    private Handler h;
    private ZeroBle ble;
    private WebServer web;
    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifiLock;
    SharedPreferences prefs;
    private final LinkedList<String> logs = new LinkedList<String>();
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private int tick;

    // Énergie
    private int mode = -1;
    private boolean plugged = true;
    private int phoneBatt = -1; private float phoneTemp = 0;
    private long unreachableSince = 0;
    private AlarmManager alarms;
    private PendingIntent alarmPi;

    // Navigation en cours
    private MapsDecoder.Result nav;
    private long navEtaMillis, navUntil;

    // Limitation de vitesse
    private LocationManager lm;
    private boolean locOn;
    private double lastQLat, lastQLon; private long lastQAt;
    private volatile boolean limitFailed;          // dernière requête Overpass en échec : on réessaie toutes les 30 s, même à l'arrêt
    private volatile boolean mapsNotifLogged;      // première notification Maps d'un guidage déjà journalisée
    private volatile boolean mapsNotifSeen;        // au moins une notification Maps reçue depuis l'envoi
    private volatile int navSeq;                   // numéro de l'envoi en cours (pour le renvoi après 8 s)
    private volatile int limitKmh; private volatile long limitAt;
    private double phoneLat, phoneLon; private long phoneFixAt;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        prefs = getSharedPreferences("relay", MODE_PRIVATE);
        if (!prefs.contains("pin")) prefs.edit().putString("pin", String.format(Locale.ROOT, "%04d", new SecureRandom().nextInt(10000))).apply();
        access = new Access(prefsStore(this));
        charges = new ChargeLog(prefsStore(this)); showLastCharge();
        journal = new Journal(prefsStore(this)); journal.setCapacityDefault(tariff().capKwh); capture = new Capture(new java.io.File(getFilesDir(), "capture.csv"));
        thread = new HandlerThread("relay"); thread.start();
        h = new Handler(thread.getLooper());
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zerorelay:ble");
        wake.setReferenceCounted(false);
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) { wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "zerorelay:wifi"); wifiLock.setReferenceCounted(false); }
        alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
        Intent ai = new Intent(ACTION_ALARM).setPackage(getPackageName());
        alarmPi = PendingIntent.getBroadcast(this, 0, ai, 0);
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        I18n.load(this);
        startForeground(1, buildNotification(I18n.t("Démarrage…", "Starting…")));
        ble = new ZeroBle(this, h, this);
        registerReceiver(powerRx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        registerReceiver(alarmRx, new IntentFilter(ACTION_ALARM));
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) readBattery(b);
        journal.power(plugged, System.currentTimeMillis());
        ble.start();
        net.execute(new Runnable() { public void run() { loadRadars(); } });
        web = new WebServer(PORT, this);
        web.start();
        tls = new Tls(new java.io.File(getFilesDir(), "tls"));
        net.execute(new Runnable() { public void run() { ensureTls(); } });
        h.post(new Runnable() { public void run() { applyMode(computeMode()); } });
        h.postDelayed(poller, 5000);
        log("Relais " + VERSION + " démarré, page sur le port " + PORT);
        h.postDelayed(new Runnable() { public void run() {
            boolean ok = Checks.notifOk(RelayService.this);
            log("Accès aux notifications : " + (!ok ? "inactif (le guidage ne sera pas lu)" : NavListener.instance != null ? "actif" : "autorisé, en attente de connexion"));
        } }, 5000);
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (i != null && i.getBooleanExtra("boot", false) && !bootDone) {
            bootDone = true;
            log("Démarrage du téléphone : Google Maps sera ouvert dans 15 s");
            h.postDelayed(new Runnable() { public void run() { openMapsThenBack(); } }, 15000);
        }
        applyBrightness();
        return START_STICKY;
    }
    private boolean bootDone;

    /**
     * Démarrage du téléphone : ouvre Google Maps (pour qu'il soit déjà lancé au premier guidage). Avec l'autorisation
     * « Accès aux données d'utilisation », vérifie 5 s après que Maps est toujours au premier plan ; sinon (plantage) le rouvre,
     * 3 essais au maximum. Revient ensuite à l'écran du relais, sauf si un guidage a été demandé entre-temps.
     */
    private void openMapsThenBack() { openMapsTry(1); }
    private void openMapsTry(final int n) {
        Intent m = getPackageManager().getLaunchIntentForPackage(NavListener.MAPS);
        if (m == null) { log("Démarrage : Google Maps introuvable"); return; }
        m.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { if (!wakeThen(m, "démarrage")) startActivity(m); log("Démarrage : Google Maps ouvert (" + n + "/3)"); }
        catch (Exception e) { log("Démarrage : Google Maps n'a pas pu être ouvert (" + e.getMessage() + ")"); return; }
        h.postDelayed(new Runnable() { public void run() {
            boolean busy; synchronized (st) { busy = st.navActive || st.navWaiting; }
            if (busy) return;   // un guidage a été demandé entre-temps : on laisse Maps devant
            if (Checks.usageOk(RelayService.this)) {
                String fg = Checks.foregroundApp(RelayService.this, 15000);
                if (!NavListener.MAPS.equals(fg)) {
                    if (n < 3) { log("Démarrage : Maps n'est plus au premier plan (plantage ?), nouvel essai (" + (n + 1) + "/3)"); openMapsTry(n + 1); }
                    else log("Démarrage : Maps n'a pas tenu après 3 essais");
                    return;
                }
                log("Démarrage : Maps tient au premier plan");
            } else log("Démarrage : pas d'autorisation « Accès aux données d'utilisation », Maps non vérifié");
            try { startActivity(new Intent(RelayService.this, LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); log("Démarrage : retour au relais"); }
            catch (Exception e) { log("Démarrage : retour au relais impossible (" + e.getMessage() + ")"); }
        } }, 5000);
    }

    /** Luminosité : au minimum si l'option est active (valeurs d'avant mémorisées), sinon valeurs d'avant remises. */
    void applyBrightness() {
        android.content.ContentResolver cr = getContentResolver();
        android.content.SharedPreferences p = Checks.prefs(this);
        boolean want = Checks.dimWanted(this);
        if (!Checks.writeSettingsOk(this)) { if (want && !dimWarned) { log("Luminosité : autorisation « Modifier les paramètres système » manquante"); dimWarned = true; } return; }
        try {
            if (want) {
                if (!p.getBoolean("dimSaved", false)) {
                    p.edit().putInt("oldBright", Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128))
                            .putInt("oldBrightMode", Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0))
                            .putBoolean("dimSaved", true).apply();
                }
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, 1);
                if (!dimLogged) { log("Luminosité : minimum"); dimLogged = true; }
            } else if (p.getBoolean("dimSaved", false)) {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, p.getInt("oldBrightMode", 0));
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, p.getInt("oldBright", 128));
                p.edit().putBoolean("dimSaved", false).apply();
                dimLogged = false;
                log("Luminosité : valeurs d'avant remises");
            }
        } catch (Exception e) { log("Luminosité : réglage impossible (" + e.getMessage() + ")"); }
    }
    private boolean dimWarned, dimLogged;

    @Override public void onDestroy() {
        instance = null;
        h.removeCallbacks(poller);
        try { unregisterReceiver(powerRx); unregisterReceiver(alarmRx); } catch (Exception ignored) {}
        alarms.cancel(alarmPi);
        stopLocation();
        ble.shutdown(); web.stop(); if (webTls != null) webTls.stop(); net.shutdownNow();
        if (wake.isHeld()) wake.release();
        if (screenLock != null && screenLock.isHeld()) screenLock.release();
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        thread.quitSafely();
        super.onDestroy();
    }

    public String pin() { return prefs.getString("pin", "0000"); }
    /** Dernière requête valide de l'iPhone associé (verrouillage de l'appli). */
    long pairedLastSeen() { return access.lastSeen(); }

    // ---------- Accès : téléphone associé (jeton unique), écran moto (jeton interne), anti-forçage ----------
    Access access;
    /** Secrets dans les préférences privées de l'appli (écriture immédiate). */
    static Access.Store prefsStore(final Context c) {
        final SharedPreferences sp = Checks.prefs(c);
        return new Access.Store() {
            public String get(String k) { return sp.getString(k, null); }
            public void put(String k, String v) { if (v == null) sp.edit().remove(k).commit(); else sp.edit().putString(k, v).commit(); }
        };
    }
    /** Jeton interne de l'écran moto (WebView sur 127.0.0.1), créé au besoin. */
    static synchronized String appToken(Context c) {
        SharedPreferences sp = Checks.prefs(c);
        String t = sp.getString("appToken", null);
        if (t == null) { t = new Access(prefsStore(c)).appToken(); }
        return t;
    }
    /** Téléphone associé : « jamais », ou date d'association, dernière requête et adresse IP. */
    String pairedInfo() {
        if (!access.paired()) return "";
        String seen = prefs.getString("devSeen", ""); int bar = seen.indexOf('|');
        long at = 0; try { at = Long.parseLong(prefs.getString("devPairedAt", "0")); } catch (Exception ignored) {}
        long last = 0; try { last = bar > 0 ? Long.parseLong(seen.substring(0, bar)) : 0; } catch (Exception ignored) {}
        SimpleDateFormat f = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE);
        return I18n.t("Associé le ", "Paired on ") + f.format(new Date(at))
            + (last > 0 ? I18n.t(" · dernière requête ", " · last request ") + f.format(new Date(last)) : "")
            + (bar > 0 ? I18n.t(" · adresse ", " · address ") + seen.substring(bar + 1) : "");
    }
    void unpair() { access.unpair(); log("Téléphone dissocié : le prochain appareil qui saisit le code sera associé"); }

    private java.util.Set<String> relayIpSet() {
        java.util.Set<String> set = new java.util.HashSet<String>();
        for (String x : ips().split(",\\s*")) if (x.length() > 0) set.add(x.trim());
        return set;
    }
    private static WebServer.Resp deny(Access.Verdict v) {
        if (v.code == 429) return WebServer.Resp.json(429, "{\"error\":\"trop_d_essais\",\"retry\":" + ((v.retryMs + 999) / 1000) + "}");
        return WebServer.Resp.json(v.code, "{\"error\":" + BikeState.q(v.error) + "}");
    }

    // ---------- HTTPS : autorité du relais, certificat serveur, serveur sur le port 8443 ----------
    Tls tls; private volatile WebServer webTls; private volatile String tlsIps = "";
    /** Ancienne page en HTTP (secours), désactivée par défaut. */
    boolean legacyHttp() { return prefs.getBoolean("legacyHttp", false); }

    /** Vérifie l'autorité et le certificat serveur (adresses, expiration) ; (re)lance le serveur HTTPS si besoin. Hors du fil principal. */
    synchronized void ensureTls() {
        String cur = ips();
        try {
            List<String> l = new ArrayList<String>(relayIpSet());
            String note = tls.ensure(l, System.currentTimeMillis());
            tlsIps = cur;
            if (note.length() > 0 || webTls == null) {
                if (note.length() > 0) log("HTTPS : " + note);
                WebServer old = webTls;
                if (old != null) old.stop();
                webTls = new WebServer(PORT_TLS, this, tls.sslContext());
                webTls.start();
                if (old == null) log("HTTPS : page sur le port " + PORT_TLS + " (autorité " + tls.caFingerprint().substring(0, 19) + "…)");
            }
        } catch (Throwable e) { log("HTTPS indisponible : " + e); }
    }
    /** Nouvelle autorité : à réinstaller sur l'iPhone. */
    void regenerateCa() {
        net.execute(new Runnable() { public void run() {
            try { synchronized (RelayService.this) { tls.regenerateCa(new ArrayList<String>(relayIpSet()), System.currentTimeMillis()); }
                  log("HTTPS : nouvelle autorité créée, à réinstaller sur l'iPhone"); webTlsRestart(); }
            catch (Throwable e) { log("HTTPS : régénération impossible : " + e); }
        } });
    }
    private synchronized void webTlsRestart() throws Exception {
        if (webTls != null) webTls.stop();
        webTls = new WebServer(PORT_TLS, this, tls.sslContext()); webTls.start();
    }

    /** Page d'installation (HTTP 8080) : certificat à installer, étapes, lien vers la page HTTPS. */
    private WebServer.Resp installPage(String host) {
        String h = host == null ? "" : host.replaceAll(":\\d+$", "");
        String https = "https://" + h + ":" + PORT_TLS + "/";
        String fp = tls == null || tls.ca() == null ? "…" : tls.caFingerprint();
        boolean en = I18n.en;
        String html = "<!DOCTYPE html><html lang='" + (en ? "en" : "fr") + "'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1'>"
            + "<title>Zero Gen3 Relay</title><style>body{font:16px -apple-system,system-ui,sans-serif;margin:0;padding:20px;background:#f3f4f6;color:#15191c}"
            + ".c{background:#fff;border-radius:16px;padding:16px;margin:12px 0}a.b{display:block;text-align:center;padding:14px;border-radius:12px;background:#9be564;color:#0e1113;font-weight:700;text-decoration:none;margin:10px 0}"
            + "a.s{background:#e5e7eb}ol{padding-left:20px}li{margin:6px 0}code{font-size:12px;word-break:break-all}.m{color:#5b6670;font-size:14px}</style></head><body>"
            + "<h2>Zero Gen3 Relay</h2>"
            + "<div class='c'><b>" + (en ? "1. Install the relay certificate (once)" : "1. Installer le certificat du relais (une seule fois)") + "</b>"
            + "<a class='b' href='/relais.mobileconfig'>" + (en ? "Download the certificate (iPhone)" : "Télécharger le certificat (iPhone)") + "</a>"
            + "<ol class='m'><li>" + (en ? "Safari asks to allow the download of a configuration profile: Allow, then Close." : "Safari demande d'autoriser le téléchargement d'un profil de configuration : Autoriser, puis Fermer.") + "</li>"
            + "<li>" + (en ? "Leave Safari and open the iPhone <b>Settings app</b> (grey gear icon, not in Safari). At the top, under your name: “Profile Downloaded” → Install (iPhone passcode) → Install → Done. If the line is missing: General → VPN &amp; Device Management → the relay profile."
                           : "Quitter Safari et ouvrir l'<b>app Réglages</b> de l'iPhone (roue dentée grise, ce n'est pas dans Safari). Tout en haut, sous ton nom : « Profil téléchargé » → Installer (code de l'iPhone) → Installer → OK. Si la ligne n'apparaît pas : Général → VPN et gestion de l'appareil → le profil du relais.") + "</li>"
            + "<li>" + (en ? "Still in the Settings app: General → About → at the very bottom, Certificate Trust Settings → turn on “Zero Gen3 Relay CA” → Continue." : "Toujours dans l'app Réglages : Général → Informations → tout en bas, Réglages des certificats de confiance → activer « Zero Gen3 Relay CA » → Continuer.") + "</li></ol>"
            + "<a class='b s' href='/relais-ca.crt'>" + (en ? "Certificate for an Android client (.crt)" : "Certificat pour un client Android (.crt)") + "</a>"
            + "<p class='m'>" + (en ? "Android: Settings → Security → Encryption & credentials → Install a certificate → CA certificate." : "Android : Paramètres → Sécurité → Chiffrement et identifiants → Installer un certificat → Certificat CA.") + "</p>"
            + "<p class='m'>" + (en ? "Check that this fingerprint matches the one shown in the relay Settings (HTTPS certificate):" : "Vérifier que cette empreinte est la même que dans les Réglages du relais (Certificat HTTPS) :") + "<br><code>" + fp + "</code></p></div>"
            + "<div class='c'><b>" + (en ? "2. Open the secure page" : "2. Ouvrir la page sécurisée") + "</b>"
            + "<a class='b' href='" + https + "'>" + https + "</a>"
            + "<ol class='m'><li>" + (en ? "Open the link above in Safari. The page asks for the code: <b>do not enter it yet</b>." : "Ouvrir le lien ci-dessus dans Safari. La page demande le code : <b>ne pas le saisir tout de suite</b>.") + "</li>"
            + "<li>" + (en ? "Share (square with arrow) → Add to Home Screen. Delete the old relay icon." : "Partager (carré avec flèche) → Sur l'écran d'accueil. Supprimer l'ancienne icône du relais.") + "</li>"
            + "<li>" + (en ? "Open the <b>new icon</b> and enter the code there: the icon keeps its own access key, separate from Safari." : "Ouvrir la <b>nouvelle icône</b> et y saisir le code : l'icône garde sa propre clé d'accès, séparée de Safari.") + "</li></ol></div>"
            + "</body></html>";
        return new WebServer.Resp(200, "text/html; charset=utf-8", html.getBytes(Proto.UTF8));
    }

    @Override public void served(String path, long tlsMs, long totalMs) {
        if (path.equals("/") || path.equals("/index.html")) log("Page envoyée à l'iPhone : connexion sécurisée " + tlsMs + " ms, total " + totalMs + " ms");
    }
    @Override public WebServer.Resp authorize(String method, String path, Map<String, String> headers, InetAddress from, boolean secure) {
        if (!Access.hostOk(headers.get("host"), relayIpSet())) return WebServer.Resp.json(403, "{\"error\":\"hote\"}");   // rattachement DNS
        boolean lo = from != null && from.isLoopbackAddress();
        if (!secure && !lo && !legacyHttp()) {                   // HTTP 8080 : installation seulement
            if (path.equals("/") || path.equals("/install") || path.equals("/relais.mobileconfig") || path.equals("/relais-ca.crt")) return null;
            return WebServer.Resp.json(403, "{\"error\":\"https\"}");
        }
        if (!path.startsWith("/api/")) return null;              // la page elle-même
        if (path.equals("/api/pair")) return "POST".equals(method) ? null : WebServer.Resp.json(405, "{\"error\":\"POST attendu\"}");
        Access.Verdict v = access.check(from == null ? "?" : from.getHostAddress(), lo, headers.get("x-token"), headers.get("x-app-token"), System.currentTimeMillis());
        return v.ok() ? null : deny(v);
    }
    boolean limitOnDash() { return prefs.getBoolean("limitOnDash", true); }
    boolean avoidTolls() { return prefs.getBoolean("avoidTolls", true); }
    boolean avoidHighways() { return prefs.getBoolean("avoidHighways", true); }

    void handleLocal(String path) {
        if (path.equals("/api/release")) { userRelease(); } else if (path.equals("/api/resume")) { userResume(); }
    }
    void forgetBike() { ble.forgetBike(); }
    private void userRelease() { ble.release(); synchronized (st) { st.released = true; st.connected = false; } }
    private void userResume() { ble.resume(); synchronized (st) { st.released = false; } h.post(new Runnable() { public void run() { mode = -1; applyMode(computeMode()); } }); }

    // ---------- Énergie ----------
    private final BroadcastReceiver powerRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, final Intent i) {
            h.post(new Runnable() { public void run() {
                boolean was = plugged;
                readBattery(i);
                if (was != plugged) {
                    log(plugged ? "Alimentation USB présente (contact mis)" : "Alimentation USB coupée (contact coupé)");
                    int before = journal.trips().size();
                    journal.power(plugged, System.currentTimeMillis());
                    if (journal.trips().size() != before) logTrip();
                }
                if (!was && plugged && !Checks.MODE_LOCAL.equals(Checks.mode(RelayService.this))) wakeThen(null, "contact mis");
                applyMode(computeMode());
            } });
        }
    };

    private void readBattery(Intent i) {
        int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        phoneBatt = lvl < 0 ? -1 : Math.round(lvl * 100f / Math.max(1, scale));
        phoneTemp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        synchronized (st) { st.phoneBatt = phoneBatt; st.phoneTempC = phoneTemp; st.phonePlugged = plugged; }
    }

    private int computeMode() {
        if (plugged) return MODE_FULL;
        if (phoneBatt >= 0 && phoneBatt < 20) return MODE_OFF;
        if (ble.isReady()) return MODE_ECO;
        if (unreachableSince > 0 && SystemClock.elapsedRealtime() - unreachableSince > 120000) return MODE_SLEEP;
        return mode == MODE_SLEEP ? MODE_SLEEP : MODE_ECO;   // laisser 2 min à la moto pour répondre avant la veille
    }

    private void applyMode(int m) {
        if (m == mode) return;
        mode = m;
        ble.setPowered(m == MODE_FULL);
        synchronized (st) { st.powerMode = MODE_NAMES[m]; }
        log("Mode : " + MODE_NAMES[m]);
        alarms.cancel(alarmPi);
        if (m == MODE_FULL || m == MODE_ECO) {
            if (!wake.isHeld()) wake.acquire();
            if (wifiLock != null) { if (m == MODE_FULL) { if (!wifiLock.isHeld()) wifiLock.acquire(); } else if (wifiLock.isHeld()) wifiLock.release(); }
            boolean userReleased; synchronized (st) { userReleased = st.released; }
            if (!userReleased) ble.wake();
            if (m == MODE_FULL) startLocation(); else stopLocation();
        } else {
            stopLocation();
            if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
            ble.sleep(m == MODE_OFF ? "Arrêt : batterie du téléphone faible" : "Veille : contact coupé, moto injoignable");
            if (m == MODE_SLEEP) scheduleAlarm();
            if (wake.isHeld()) wake.release();
        }
        updateNotification();
    }

    private void scheduleAlarm() {
        long at = SystemClock.elapsedRealtime() + 5 * 60000L;
        if (Build.VERSION.SDK_INT >= 23) alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarmPi);
        else alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarmPi);
    }

    /** Réveil de veille : 90 s pour joindre la moto (en charge, elle répond), sinon retour en veille. */
    private final BroadcastReceiver alarmRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            wake.acquire(100000);
            h.post(new Runnable() { public void run() {
                if (mode != MODE_SLEEP) return;
                log("Veille : tentative de connexion");
                ble.wake();
                h.postDelayed(new Runnable() { public void run() {
                    if (mode != MODE_SLEEP) return;
                    if (ble.isReady()) { applyMode(computeMode()); return; }
                    ble.sleep("Veille : contact coupé, moto injoignable");
                    scheduleAlarm();
                    if (wake.isHeld()) wake.release();
                } }, 90000);
            } });
        }
    };

    // ---------- Interrogation périodique ----------
    private final Runnable poller = new Runnable() { public void run() {
        tick++;
        boolean ready = ble.isReady();
        if (ready) unreachableSince = 0; else if (unreachableSince == 0) unreachableSince = SystemClock.elapsedRealtime();
        if (ready && mode == MODE_SLEEP) { mode = -1; }            // la moto a répondu pendant un réveil
        applyMode(computeMode());
        boolean guiding, waiting; synchronized (st) { guiding = st.navActive; waiting = st.navWaiting; }
        autoStopCheck(guiding);
        tempTick();
        keepScreen(guiding || waiting || (NavListener.instance != null && NavListener.instance.mapsNav() != null));
        // État et Live : 5 s alimenté, 60 s sur batterie, et 60 s au plus pendant le guidage (ménager la puce Bluetooth de la moto)
        int every = mode == MODE_FULL && !guiding ? 1 : 12;
        if (tick % 12 == 0) measureTick(guiding);
        if (tick % 12 == 6) { final long jv = journal.version(); net.execute(new Runnable() { public void run() { BackupStore.auto(RelayService.this, jv); } }); }   // sauvegarde carte SD
        if (ready && tick % every == 0) {
            ble.send(Proto.request(Proto.T_STATUS), "Status");
            ble.send(Proto.request(Proto.T_LIVE), "LiveData");
        }
        // Mode de conduite : toutes les 5 min hors guidage ; charge max : toutes les 5 min moto à l'arrêt et hors guidage
        if (ready && !guiding && tick % 60 == 0) {
            ble.send(Proto.request(Proto.T_MODES), "ModeConfig");
            if (stopped()) ble.send(Proto.request(Proto.T_CHARGE_TARGET), "ChargeTarget");
        }
        if (ready) sendNavIfActive();
        if (mode == MODE_FULL) { maybeFetchLimit(); dangerTick(); }
        if (tick % 6 == 0) { final String now = ips(); if (!now.equals(tlsIps)) net.execute(new Runnable() { public void run() { ensureTls(); } }); }
        synchronized (st) {
            st.relayIps = ips();
            boolean fresh = limitKmh > 0 && System.currentTimeMillis() - limitAt < 90000;
            st.speedLimit = fresh ? limitKmh : 0;
        }
        updateNotification();
        h.postDelayed(this, 5000);
    } };

    // ---------- ZeroBle.Listener ----------
    @Override public void onStuck(boolean stuck) {
        synchronized (st) { st.bikeStuck = stuck; }
        log(stuck ? "La moto ne répond plus : couper puis remettre le contact" : "La moto répond de nouveau");
        updateNotification();
    }

    @Override public void onFrame(Proto.Frame f) {
        synchronized (st) {
            boolean ok = Proto.apply(st, f);
            long now = System.currentTimeMillis();
            if (ok && (f.type == Proto.T_STATUS || f.type == Proto.T_LIVE)) {
                if (captureOn()) capture.frame(f.type, f.payload, st, extTemp, now);
                if (st.lastStatus > 0) {
                    int nt = journal.trips().size();
                    journal.bike(st.plugged, st.soc, st.odoKm, now);
                    if (journal.trips().size() != nt) logTrip();
                }
            }
            if (ok && f.type == Proto.T_STATUS) {
                if (st.plugged && !wasPluggedBike) ble.send(Proto.request(Proto.T_CHARGE_TARGET), "ChargeTarget");   // charge max au branchement
                wasPluggedBike = st.plugged;
                long before = st.lcAt;
                charges.update(st.plugged, st.charging, st.soc, now, st.chargePowerW, tariff(), java.util.TimeZone.getDefault());
                showLastCharge();
                if (st.lcAt != before) { ChargeLog.Last cl = charges.last();
                    journal.addCharge(st.lcAt, st.lcFrom, st.lcTo, (int) Math.round(st.lcDurMs / 60000.0), st.lcExact, cl.kwhHp, cl.kwhHc, cl.cost, cl.complete, cl.tariff);
                    if (cl.kwhHp + cl.kwhHc > 0) log(String.format(Locale.ROOT, "Charge : %.2f kWh (HP %.2f, HC %.2f), %.2f €%s", cl.kwhHp + cl.kwhHc, cl.kwhHp, cl.kwhHc, cl.cost, cl.complete ? "" : " (mesure incomplète)")); }
                if (st.lcAt != before) log("Charge " + (st.lcExact ? "terminée" : "constatée (relais déconnecté pendant la charge)") + " : " + st.lcFrom + " → " + st.lcTo + " %" + (st.lcDurMs > 0 ? " en " + Math.round(st.lcDurMs / 60000.0) + " min" : ""));
            }
        }
    }
    private ChargeLog charges;
    Tariff tariff() { return Tariff.load(prefsStore(this)); }
    /** Prix du kWh : prix unique ou HP/HC (2 plages au plus), pertes, capacité nominale. Erreur si une valeur est hors bornes. */
    private WebServer.Resp saveTariff(Map<String, String> p) {
        Tariff t = tariff();
        try {
            t.hphc = "hphc".equals(p.get("mode"));
            t.base = price(p.get("base"), t.base); t.hp = price(p.get("hp"), t.hp); t.hc = price(p.get("hc"), t.hc);
            if (p.containsKey("r1s")) { t.r1s = Tariff.parseHm(p.get("r1s")); t.r1e = Tariff.parseHm(p.get("r1e")); t.r2s = Tariff.parseHm(p.get("r2s")); t.r2e = Tariff.parseHm(p.get("r2e")); }
            if (t.hphc && (t.r1s < 0 || t.r1e < 0)) throw new IllegalArgumentException("plage 1");
            if ((t.r2s < 0) != (t.r2e < 0)) throw new IllegalArgumentException("plage 2");
            if (p.containsKey("loss")) { double l = Double.parseDouble(p.get("loss").replace(',', '.')); if (l < 0 || l > 50) throw new IllegalArgumentException("pertes"); t.lossPct = l; }
            if (p.containsKey("cap")) { double c = Double.parseDouble(p.get("cap").replace(',', '.')); if (c < 1 || c > 50) throw new IllegalArgumentException("capacité"); t.capKwh = c; }
        } catch (Exception e) { return WebServer.Resp.json(400, "{\"error\":" + BikeState.q(I18n.t("valeur incorrecte : ", "invalid value: ") + e.getMessage()) + "}"); }
        t.save(prefsStore(this)); journal.setCapacityDefault(t.capKwh);
        log("Prix du kWh : " + t.describe() + String.format(Locale.ROOT, ", capacité nominale %.1f kWh", t.capKwh));
        return WebServer.Resp.json(200, t.toJson());
    }
    private static double price(String v, double d) {
        if (v == null) return d;
        double x = Double.parseDouble(v.replace(',', '.'));
        if (x < 0 || x > 5) throw new IllegalArgumentException("prix");
        return x;
    }
    private long lastRefreshAt; private boolean wasPluggedBike;
    /** Moto à l'arrêt (vitesse 0) : seul moment où la charge max peut changer (béquille). */
    private boolean stopped() { synchronized (st) { return st.speedKmh < 1; } }
    private Journal journal; private Capture capture;
    private volatile double extTemp = Double.NaN; private volatile long extTempAt;
    boolean captureOn() { return prefs.getBoolean("capture", false); }
    private void logTrip() {
        List<Journal.Trip> t = journal.trips(); if (t.isEmpty()) return; Journal.Trip x = t.get(t.size() - 1);
        log(String.format(Locale.ROOT, "Trajet enregistré : %.1f km, %d → %d %%, %d min", x.km, x.from, x.to, x.min) + (Double.isNaN(x.tempC) ? "" : String.format(Locale.ROOT, ", %.1f °C", x.tempC)) + (x.ok ? "" : " (incomplet)"));
    }
    /** Température extérieure (Open-Meteo) au point actuel : pendant un trajet ou une capture, toutes les 15 min. */
    private void tempTick() {
        long now = System.currentTimeMillis();
        if (!(journal.tripActive() || captureOn()) || now - extTempAt < 15 * 60000L) return;
        double lat, lon;
        synchronized (st) { if (st.gpsValid) { lat = st.lat; lon = st.lon; } else if (now - phoneFixAt < 20 * 60000L) { lat = phoneLat; lon = phoneLon; } else return; }
        extTempAt = now;
        final String u = String.format(Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m", lat, lon);
        net.execute(new Runnable() { public void run() {
            try {
                double c = new JSONObject(new String(httpGet(u), "UTF-8")).getJSONObject("current").getDouble("temperature_2m");
                extTemp = c; journal.temp(c);
                synchronized (st) { st.extTempC = c; }
            } catch (Exception e) { extTempAt = System.currentTimeMillis() - 10 * 60000L; }   // nouvel essai dans 5 min (pas de data ?)
        } });
    }
    private String journalJson() {
        StringBuilder s = new StringBuilder("{\"charges\":[");
        boolean first = true;
        for (Journal.Charge c : journal.charges()) {
            if (!first) s.append(','); first = false;
            s.append("{\"at\":").append(c.at).append(",\"from\":").append(c.from).append(",\"to\":").append(c.to).append(",\"min\":").append(c.durMin).append(",\"exact\":").append(c.exact)
             .append(String.format(Locale.ROOT, ",\"kwhHp\":%.3f,\"kwhHc\":%.3f,\"cost\":%.4f", c.kwhHp, c.kwhHc, c.cost)).append(",\"complete\":").append(c.complete)
             .append(",\"tariff\":").append(BikeState.q(c.tariff)).append('}');
        }
        s.append("],\"trips\":["); first = true;
        for (Journal.Trip t : journal.trips()) {
            if (!first) s.append(','); first = false;
            s.append("{\"start\":").append(t.start).append(",\"end\":").append(t.end).append(",\"km\":").append(String.format(Locale.ROOT, "%.1f", t.km))
             .append(",\"from\":").append(t.from).append(",\"to\":").append(t.to).append(",\"min\":").append(t.min)
             .append(",\"temp\":").append(Double.isNaN(t.tempC) ? "null" : String.format(Locale.ROOT, "%.1f", t.tempC)).append(",\"ok\":").append(t.ok).append(",\"used\":").append(t.usable())
             .append(",\"whKm\":").append(t.whKm >= 0 ? String.valueOf(t.whKm) : "null").append('}');
        }
        int[] n = new int[1]; double cap = journal.capacity(n);
        return s.append("],\"capMeasured\":").append(String.format(Locale.ROOT, "%.2f", cap)).append(",\"capN\":").append(n[0])
                .append(",\"capNominal\":").append(tariff().capKwh).append('}').toString();
    }
    private void showLastCharge() {
        ChargeLog.Last l = charges.last();
        synchronized (st) { if (l != null) { st.lcAt = l.at; st.lcFrom = l.from; st.lcTo = l.to; st.lcExact = l.exact; st.lcDurMs = l.durMs; st.lcKwh = l.kwhHp + l.kwhHc; st.lcCost = l.cost; } }
    }

    @Override public void onLink(String text, boolean connected) {
        boolean was;
        synchronized (st) { was = st.connected; st.link = text; st.connected = connected; }
        log("Lien : " + text);
        if (connected && !was) {
            unreachableSince = 0;
            // connexion : État en priorité, puis le guidage s'il est en cours ; version et modes usine en dernier (seulement ici)
            ble.sendPrio(Proto.request(Proto.T_STATUS), "Status");
            ble.send(Proto.request(Proto.T_LIVE), "LiveData");
            ble.send(Proto.request(Proto.T_MODES), "ModeConfig");
            ble.send(Proto.request(Proto.T_CHARGE_TARGET), "ChargeTarget");
            ble.send(Proto.request(Proto.T_PROTOCOL), "ProtocolVersion");
            ble.send(Proto.request(Proto.T_FACTORY_MODES), "FactoryModes");
            lastNavKey = null; lastNavAt = 0; h.post(navKick);
        }
        updateNotification();
    }

    @Override public void onLog(String line) { log(line); }

    /** Journal complet en texte (le plus ancien en premier), pour l'export. */
    public String logText() {
        StringBuilder sb = new StringBuilder("Zero Gen3 Relay v" + VERSION + " – journal du " +
            new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(new Date()) + "\nAndroid " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n\n");
        synchronized (logs) { for (String l : logs) sb.append(l).append('\n'); }
        return sb.toString();
    }

    public void log(String line) {
        String t = new SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(new Date());
        synchronized (logs) { logs.addLast(t + "  " + line); while (logs.size() > 400) logs.removeFirst(); }
    }

    // ---------- Limitation de vitesse (OpenStreetMap) ----------
    private final LocationListener locL = new LocationListener() {
        public void onLocationChanged(Location l) { phoneLat = l.getLatitude(); phoneLon = l.getLongitude(); phoneFixAt = System.currentTimeMillis(); }
        public void onStatusChanged(String p, int s, Bundle b) {}
        public void onProviderEnabled(String p) {}
        public void onProviderDisabled(String p) {}
    };

    private void startLocation() {
        if (locOn || lm == null) return;
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000, 15, locL, h.getLooper()); locOn = true; }
        catch (SecurityException e) { log("GPS du téléphone non autorisé (localisation)"); }
        catch (Exception e) { log("GPS du téléphone indisponible : " + e.getMessage()); }
    }

    private void stopLocation() {
        if (!locOn) return;
        try { lm.removeUpdates(locL); } catch (Exception ignored) {}
        locOn = false;
    }

    /** Position : GPS du téléphone s'il est récent, sinon GPS de la moto. Requête Overpass tous les 150 m (15 s minimum). */
    private void maybeFetchLimit() {
        double lat, lon; long now = System.currentTimeMillis();
        if (now - phoneFixAt < 20000) { lat = phoneLat; lon = phoneLon; }
        else {
            synchronized (st) { if (!st.gpsValid || now - st.lastLive > 20000) return; lat = st.lat; lon = st.lon; }
        }
        if (lastQAt > 0) {
            if (limitFailed) { if (now - lastQAt < 30000) return; }
            else if (now - lastQAt < 15000 || SpeedLimit.dist(lat, lon, lastQLat, lastQLon) < 150) return;
        }
        lastQAt = now; lastQLat = lat; lastQLon = lon;
        final double qa = lat, qo = lon;
        net.execute(new Runnable() { public void run() {
            try {
                int k = SpeedLimitFetcher.fetch(qa, qo);
                limitKmh = k; limitAt = System.currentTimeMillis();
                if (limitFailed) log("Limite de vitesse : de nouveau disponible");
                limitFailed = false;
            } catch (Exception e) {
                if (!limitFailed) log("Limite de vitesse indisponible : " + e.getMessage() + " (nouvel essai toutes les 30 s)");
                limitFailed = true;
            }
        } });
    }

    // ---------- Zones de danger (fichier national des radars + OpenStreetMap) ----------
    static final long RADARS_OLD_MS = 183L * 24 * 3600 * 1000;   // 6 mois
    static final String RADARS_API = "https://www.data.gouv.fr/api/1/datasets/liste-des-radars-fixes-en-france/";
    private volatile List<Danger.Pt> radars = null, osmPts = null;
    private volatile boolean dangerNow;
    private double osmQLat, osmQLon; private long osmQAt; private boolean osmFailed;
    private volatile String radarsMsg = "";

    boolean dzOn() { return prefs.getBoolean("dzOn", true); }
    int[] dzLen() {
        int[] l = new int[4];
        for (int i = 0; i < 4; i++) l[i] = prefs.getInt("dzLen" + i, Danger.DEFAULT_LEN[i]);
        return l;
    }
    /** État des données radars : « none » (jamais importées), « old » (vérifiées il y a plus de 6 mois), « ok ». */
    String radarsState() {
        long at = prefs.getLong("radarsCheckedAt", 0);
        if (prefs.getInt("radarsCount", 0) <= 0 || at == 0) return "none";
        return System.currentTimeMillis() - at > RADARS_OLD_MS ? "old" : "ok";
    }
    private java.io.File radarsFile() { return new java.io.File(getFilesDir(), "radars.csv"); }

    private void loadRadars() {
        java.io.File f = radarsFile();
        if (!f.exists()) { log("Zones de danger : données radars jamais importées"); return; }
        try {
            Danger.Parsed p = Danger.parseRadarCsv(readAll(new java.io.FileInputStream(f)));
            radars = p.pts;
            log("Zones de danger : " + p.pts.size() + " radars chargés (fichier du " + prefs.getString("radarsFileDate", "?") + ")"
                + ("old".equals(radarsState()) ? " — vérification de plus de 6 mois, à mettre à jour" : ""));
        } catch (Exception e) { log("Zones de danger : fichier radars illisible (" + e.getMessage() + ")"); }
    }

    private static byte[] readAll(java.io.InputStream in) throws java.io.IOException { return readAll(in, 16 * 1024 * 1024); }
    private static byte[] readAll(java.io.InputStream in, int max) throws java.io.IOException {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        try { while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > max) throw new java.io.IOException("trop gros"); } } finally { in.close(); }
        return b.toByteArray();
    }

    /** Enregistre un fichier radars déjà lu : copie locale, préférences, journal. */
    private String storeRadars(byte[] data, Danger.Parsed p, String fileDate, String src) throws java.io.IOException {
        java.io.FileOutputStream o = new java.io.FileOutputStream(radarsFile());
        try { o.write(data); } finally { o.close(); }
        radars = p.pts;
        prefs.edit().putLong("radarsCheckedAt", System.currentTimeMillis()).putInt("radarsCount", p.pts.size())
            .putString("radarsFileDate", fileDate).putString("radarsSrc", src).apply();
        String m = I18n.t(p.pts.size() + " radars importés (fichier du " + fileDate + ")", p.pts.size() + " speed cameras imported (file dated " + fileDate + ")")
            + (p.noVma > 0 ? I18n.t(" ; " + p.noVma + " sans vitesse : longueur selon la route", "; " + p.noVma + " without speed: length from the road") : "");
        log("Zones de danger : " + m + " — source " + src);
        return m;
    }

    /** Récupération des données Radars France sur data.gouv.fr (fichier CSV le plus récent). Appel bloquant : hors du fil principal. */
    String radarsUpdate() {
        try {
            JSONObject ds = new JSONObject(new String(httpGet(RADARS_API), "UTF-8"));
            JSONArray res = ds.optJSONArray("resources");
            String url = null, date = "", title = "";
            for (int i = 0; res != null && i < res.length(); i++) {
                JSONObject r = res.getJSONObject(i);
                String u = r.optString("url"), fmt = r.optString("format").toLowerCase(Locale.ROOT);
                if (!fmt.equals("csv") && !u.toLowerCase(Locale.ROOT).endsWith(".csv")) continue;
                String d = r.optString("last_modified", r.optString("created_at", ""));
                if (url == null || d.compareTo(date) > 0) { url = u; date = d; title = r.optString("title"); }
            }
            if (url == null) throw new Exception(I18n.t("aucun fichier CSV dans le jeu de données", "no CSV file in the dataset"));
            String fileDate = date.length() >= 10 ? date.substring(8, 10) + "/" + date.substring(5, 7) + "/" + date.substring(0, 4) : date;
            if (fileDate.equals(prefs.getString("radarsFileDate", "")) && radars != null) {
                prefs.edit().putLong("radarsCheckedAt", System.currentTimeMillis()).apply();
                radarsMsg = I18n.t("Déjà à jour (fichier du " + fileDate + ", " + radars.size() + " radars)", "Already up to date (file dated " + fileDate + ", " + radars.size() + " cameras)");
                log("Zones de danger : vérification faite, " + radarsMsg);
                return radarsMsg;
            }
            byte[] data = httpGet(url);
            Danger.Parsed p = Danger.parseRadarCsv(data);
            radarsMsg = storeRadars(data, p, fileDate, "data.gouv.fr (" + title + ")");
        } catch (Exception e) {
            radarsMsg = I18n.t("Échec de la récupération : ", "Download failed: ") + e.getMessage()
                + I18n.t(" (internet par le partage de l'iPhone nécessaire ; sinon importer le fichier)", " (internet through the iPhone hotspot needed; otherwise import the file)");
            log("Zones de danger : " + radarsMsg);
        }
        return radarsMsg;
    }

    /** Import manuel du CSV envoyé depuis la page (ou un autre téléphone). */
    String radarsImport(byte[] data) {
        try {
            Danger.Parsed p = Danger.parseRadarCsv(data);
            radarsMsg = storeRadars(data, p, new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(new Date()) + I18n.t(" (import)", " (import)"), I18n.t("fichier importé", "imported file"));
        } catch (Exception e) {
            radarsMsg = I18n.t("Fichier refusé : ", "File rejected: ") + e.getMessage();
            log("Zones de danger : " + radarsMsg);
        }
        return radarsMsg;
    }

    static final int HTTP_MAX = 4 * 1024 * 1024;
    private static byte[] httpGet(String u) throws Exception {
        for (int hop = 0; hop < 5; hop++) {
            if (!u.toLowerCase(Locale.ROOT).startsWith("https://")) throw new Exception(I18n.t("adresse non sécurisée refusée", "insecure address refused"));
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(10000); c.setReadTimeout(20000); c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "ZeroGen3Relay/" + VERSION + " (usage personnel)");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) { u = new URL(new URL(u), c.getHeaderField("Location")).toString(); c.disconnect(); continue; }
            if (code != 200) { c.disconnect(); throw new Exception("HTTP " + code); }
            if (c.getContentLength() > HTTP_MAX) { c.disconnect(); throw new Exception(I18n.t("fichier trop gros", "file too large")); }
            byte[] b = readAll(c.getInputStream(), HTTP_MAX); c.disconnect();
            return b;
        }
        throw new Exception(I18n.t("trop de redirections", "too many redirects"));
    }

    /** Toutes les 5 s, contact mis : zone de danger ou non, et rafraîchissement des points OpenStreetMap (tous les 2 km). */
    private void dangerTick() {
        boolean on = dzOn(), was = dangerNow, now = false;
        if (on) {
            double lat, lon; long t = System.currentTimeMillis();
            boolean have;
            if (t - phoneFixAt < 20000) { lat = phoneLat; lon = phoneLon; have = true; }
            else synchronized (st) { lat = st.lat; lon = st.lon; have = st.gpsValid && t - st.lastLive < 20000; }
            if (have) {
                int road; synchronized (st) { road = st.speedLimit; }
                int[] len = dzLen();
                now = Danger.inZone(radars, lat, lon, road, len) || Danger.inZone(osmPts, lat, lon, road, len);
                maybeFetchOsmDanger(lat, lon);
            }
        }
        dangerNow = now;
        synchronized (st) { st.inDanger = now; }
        if (now != was) { log(now ? "Entrée dans une zone de danger" : "Sortie de la zone de danger"); sendNavIfActive(); }
    }

    private void maybeFetchOsmDanger(double lat, double lon) {
        final boolean pn = prefs.getBoolean("dzPn", true), hz = prefs.getBoolean("dzHaz", true), cam = prefs.getBoolean("dzCam", false);
        if (!pn && !hz && !cam) { osmPts = null; return; }
        long t = System.currentTimeMillis();
        if (osmQAt > 0 && (osmFailed ? t - osmQAt < 60000 : (t - osmQAt < 60000 || SpeedLimit.dist(lat, lon, osmQLat, osmQLon) < 2000))) return;
        osmQAt = t; osmQLat = lat; osmQLon = lon;
        final double qa = lat, qo = lon;
        net.execute(new Runnable() { public void run() {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(SpeedLimitFetcher.ENDPOINT).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(20000);
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("User-Agent", "ZeroGen3Relay/" + VERSION + " (usage personnel)");
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                java.io.OutputStream o = c.getOutputStream();
                o.write(("data=" + java.net.URLEncoder.encode(Danger.overpassQuery(qa, qo, 6000, pn, hz, cam), "UTF-8")).getBytes("UTF-8"));
                o.close();
                if (c.getResponseCode() != 200) throw new Exception("Overpass HTTP " + c.getResponseCode());
                JSONArray els = new JSONObject(new String(readAll(c.getInputStream()), "UTF-8")).optJSONArray("elements");
                c.disconnect();
                List<Danger.Pt> l = new ArrayList<Danger.Pt>();
                for (int i = 0; els != null && i < els.length(); i++) {
                    JSONObject e = els.getJSONObject(i); JSONObject tg = e.optJSONObject("tags");
                    if (!e.has("lat")) continue;
                    int k = tg == null ? Danger.K_HAZARD : tg.has("railway") ? Danger.K_PN : "speed_camera".equals(tg.optString("highway")) ? Danger.K_OSM_CAM : Danger.K_HAZARD;
                    l.add(new Danger.Pt(e.getDouble("lat"), e.getDouble("lon"), -1, k));
                }
                osmPts = l;
                if (osmFailed) log("Zones de danger OpenStreetMap : de nouveau disponibles");
                osmFailed = false;
            } catch (Exception e) {
                if (!osmFailed) log("Zones de danger OpenStreetMap indisponibles : " + e.getMessage() + " (nouvel essai toutes les 60 s)");
                osmFailed = true;
            }
        } });
    }

    // ---------- Navigation ----------
    void onNavUpdate(MapsDecoder.Result r) {
        synchronized (st) {
            nav = r; navEtaMillis = System.currentTimeMillis() + r.etaMin * 60000L; navUntil = 0;
            st.navActive = true; st.navSource = "Google Maps"; st.navNext = r.next; st.navManeuver = r.maneuver;
            st.navDistM = r.distM; st.navDestM = r.destM; st.navEtaMin = r.etaMin;
            if (st.navWaiting) { st.navWaiting = false; log("Guidage : détecté (" + r.etaMin + " min, " + r.destM + " m)"); }
        }
        ble.setFast(true);
        h.post(new Runnable() { public void run() { sendNavIfActive(); } });
    }

    /** Première notification Maps après un envoi : lue ou non, avec la raison. */
    void noteMapsNotif(boolean read, String why) {
        mapsNotifSeen = true;
        if (mapsNotifLogged) return;
        boolean waiting; synchronized (st) { waiting = st.navWaiting; }
        if (!waiting) return;
        mapsNotifLogged = read;   // tant qu'elle n'est pas lue, on journalise chaque raison différente au plus une fois
        String line = read ? "Notification Maps reçue : lue" + why : "Notification Maps reçue : non lue (" + why + ")";
        if (!line.equals(lastMapsLine)) { log(line); lastMapsLine = line; }
    }
    private String lastMapsLine = "";

    void onNavEnded() {
        synchronized (st) { if ("Google Maps".equals(st.navSource)) { nav = null; st.navActive = false; } }
        ble.setFast(false);
        log("Guidage Google Maps terminé");
    }

    /**
     * Arrêt du guidage : coupe l'affichage sur la moto, appuie sur « Quitter la navigation » dans la notification Maps,
     * puis vérifie pendant 4 s que la notification de guidage a disparu.
     */
    private WebServer.Resp stopNav() {
        synchronized (st) { nav = null; st.navActive = false; st.navWaiting = false; navUntil = 0; }
        ble.setFast(false);
        log("Arrêt du guidage demandé : affichage moto coupé");
        NavListener l = NavListener.instance;
        String act = l == null ? "no_listener" : l.quitMaps();
        log("Arrêt du guidage : bouton Quitter de Maps → " + act);
        boolean stopped = false;
        if (act.startsWith("clicked")) {
            for (int k = 0; k < 8 && !stopped; k++) {
                try { Thread.sleep(500); } catch (InterruptedException ignored) {}
                stopped = l.mapsNav() == null;
            }
        } else if ("no_notif".equals(act)) stopped = true;   // aucun guidage Maps en cours
        synchronized (st) { nav = null; st.navActive = false; }
        log(stopped ? "Arrêt du guidage : Maps ne guide plus" : "Arrêt du guidage : Maps guide encore");
        return WebServer.Resp.json(200, "{\"ok\":true,\"result\":\"" + (stopped ? "stopped" : "display_only") + "\",\"action\":\"" + act.replace("\"", "'") + "\"}");
    }

    // ---------- Réveil complet du téléphone (sans verrouillage par code : limite d'Android) ----------
    private PowerManager.WakeLock screenLock;   // écran allumé (atténué) pendant tout le guidage
    /** Écran éteint ou verrouillé : l'allume, lève le verrouillage « glisser » puis ouvre next (peut être null). Renvoie true si le réveil s'en charge. */
    @SuppressWarnings("deprecation")
    boolean wakeThen(Intent next, String why) {
        if (Checks.MODE_LOCAL.equals(Checks.mode(this))) return false;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        boolean on = Build.VERSION.SDK_INT >= 20 ? pm.isInteractive() : pm.isScreenOn();
        boolean locked = km != null && km.isKeyguardLocked();
        if (on && !locked) return false;
        try { pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE, "zerorelay:wakeup").acquire(10000); }
        catch (Exception e) { log("Réveil : allumage de l'écran impossible (" + e.getMessage() + ")"); }
        Intent w = new Intent(this, WakeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        if (next != null) w.putExtra(WakeActivity.NEXT, next);
        try { startActivity(w); }
        catch (Exception e) { log("Réveil : impossible (" + e.getMessage() + ")"); return false; }
        log("Réveil du téléphone (" + why + ") : écran " + (on ? "allumé" : "éteint") + (locked ? ", verrouillé" : "") + (Checks.lockSecure(this) ? " — verrouillage par code : à retirer" : ""));
        return true;
    }
    /** Pendant le guidage, l'écran reste allumé (atténué) pour que Maps continue de guider, même sur batterie. */
    @SuppressWarnings("deprecation")
    private void keepScreen(boolean on) {
        if (Checks.MODE_LOCAL.equals(Checks.mode(this))) on = false;
        if (on) {
            if (screenLock == null) {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                screenLock = pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "zerorelay:nav");
                screenLock.setReferenceCounted(false);
            }
            if (!screenLock.isHeld()) { screenLock.acquire(); log("Guidage : écran maintenu allumé"); }
        } else if (screenLock != null && screenLock.isHeld()) { screenLock.release(); log("Guidage terminé : écran libéré"); }
    }

    // ---------- Arrêt automatique du guidage : plus d'alimentation ET plus de partage de connexion ----------
    static final int[] AUTO_STOP_CHOICES = {15, 30, 45, 60};
    int autoStopSec() { int v = prefs.getInt("autoStopSec", 60); for (int c : AUTO_STOP_CHOICES) if (c == v) return v; return 60; }
    private long lostSince; private boolean autoStopping;
    /** Appelé toutes les 5 s : en mode relais, contact coupé (USB absente) et téléphone partagé perdu pendant N s → guidage arrêté. */
    private void autoStopCheck(boolean guiding) {
        if (Checks.MODE_LOCAL.equals(Checks.mode(this))) { lostSince = 0; return; }
        boolean plugged; synchronized (st) { plugged = st.phonePlugged; }
        boolean wifi = Checks.firstIp().length() > 0;
        boolean mapsGuiding = guiding || (NavListener.instance != null && NavListener.instance.mapsNav() != null);
        if (!mapsGuiding || plugged || wifi) {
            if (lostSince > 0 && mapsGuiding) log("Arrêt automatique annulé : " + (plugged ? "alimentation revenue" : "partage de connexion revenu"));
            lostSince = 0; return;
        }
        long now = SystemClock.elapsedRealtime();
        if (lostSince == 0) { lostSince = now; log("Contact coupé et partage de connexion perdu : arrêt du guidage dans " + autoStopSec() + " s si rien ne revient"); return; }
        if (now - lostSince >= autoStopSec() * 1000L && !autoStopping) {
            autoStopping = true; lostSince = 0;
            log("Arrêt automatique du guidage : plus d'alimentation ni de partage de connexion depuis " + autoStopSec() + " s");
            net.execute(new Runnable() { public void run() { try { stopNav(); } finally { autoStopping = false; } } });
        }
    }

    /** Langue ou unité changée dans les Réglages : notification et texte du tableau de bord mis à jour. */
    void displayChanged() {
        I18n.load(this);
        h.post(new Runnable() { public void run() { updateNotification(); sendNavIfActive(); } });
    }

    // Envoi du guidage : seulement si l'affichage change (1 s minimum entre deux trames), sinon maintien toutes les N s
    static final long NAV_MIN_GAP = 1000;
    private byte[] lastNavKey; private long lastNavAt;
    /** Mesure (case cochée) : trames de la dernière minute, et dernier relevé des compteurs Bluetooth. */
    private int mFrames, mBytes, mCredits, mReplies, mNoCredit, mChanged, mKeep;
    private final Runnable navKick = new Runnable() { public void run() { sendNavIfActive(); } };
    int keepaliveSec() { int k = prefs.getInt("navKeepalive", 8); return k == 5 || k == 10 ? k : 8; }
    boolean measure() { return prefs.getBoolean("navMeasure", false); }

    private void sendNavIfActive() {
        MapsDecoder.Result r; long eta; int lim;
        synchronized (st) {
            if (navUntil > 0 && System.currentTimeMillis() > navUntil) { nav = null; st.navActive = false; navUntil = 0; ble.setFast(false); }
            r = nav; eta = navEtaMillis; lim = limitOnDash() ? st.speedLimit : 0;
        }
        if (r == null) { h.removeCallbacks(navKick); if (lastNavKey != null) ble.navStopped(); lastNavKey = null; synchronized (st) { st.prevText = null; } return; }
        String text = SpeedLimit.layout(lim, r.next, dangerNow ? Danger.label(I18n.en) : null, I18n.en, I18n.mph);
        boolean ready = ble.isReady();
        synchronized (st) {                                      // aperçu pour le simulateur du relais, même sans moto
            st.prevText = text; st.prevManeuver = r.maneuver; st.prevDistM = r.distM; st.prevDestM = r.destM; st.prevEta = eta; st.prevSent = ready;
        }
        if (!ready) return;
        byte[] payload = Proto.navPayload(r.maneuver, r.distM, text, "", r.destM, eta);
        byte[] key = java.util.Arrays.copyOf(payload, payload.length - 1);   // les secondes de l'heure d'arrivée ne comptent pas comme un changement
        long now = SystemClock.elapsedRealtime(), keep = keepaliveSec() * 1000L;
        boolean changed = lastNavKey == null || !java.util.Arrays.equals(key, lastNavKey);
        h.removeCallbacks(navKick);
        if (changed && now - lastNavAt < NAV_MIN_GAP) { h.postDelayed(navKick, NAV_MIN_GAP - (now - lastNavAt)); return; }
        if (!changed && now - lastNavAt < keep) { h.postDelayed(navKick, keep - (now - lastNavAt)); return; }
        ble.sendNav(Proto.frame(Proto.T_NAV, payload), keep);
        lastNavKey = key; lastNavAt = now;
        if (changed) mChanged++; else mKeep++;
        h.postDelayed(navKick, keep);
        synchronized (st) { st.navLastSent = System.currentTimeMillis(); st.navShown = text; }
    }

    /** Mesure des envois (case cochée) : résumé chaque minute dans le journal, compteurs pour l'écran GPS. */
    private void measureTick(boolean guiding) {
        int f = ble.statNavFrames, b = ble.statNavBytes, c = ble.statCredits, rp = ble.statNavReplies, nc = ble.statNavNoCredit;
        boolean on = measure();
        ble.measure = on;
        if (on && guiding) {
            log(String.format(Locale.FRANCE, "Mesure guidage (1 min) : %d trames (%d changements, %d maintiens), %d octets, %d crédits rendus, %d réponses, %d sans crédit",
                f - mFrames, mChanged, mKeep, b - mBytes, c - mCredits, rp - mReplies, nc - mNoCredit));
        }
        synchronized (st) {
            st.mFramesMin = f - mFrames; st.mBytesMin = b - mBytes; st.mCreditsMin = c - mCredits; st.mRepliesMin = rp - mReplies;
            st.mFramesTotal = f; st.measure = on; st.keepaliveSec = keepaliveSec();
        }
        mFrames = f; mBytes = b; mCredits = c; mReplies = rp; mNoCredit = nc; mChanged = 0; mKeep = 0;
    }

    /** Inspection des notifications Waze : contenu brut dans le journal (sans doublons). */
    private String lastWaze = "";
    void inspectWaze(StatusBarNotification sbn) {
        try {
            Bundle x = sbn.getNotification().extras;
            StringBuilder sb = new StringBuilder("WAZE id=" + sbn.getId());
            for (String k : x.keySet()) {
                Object v = x.get(k);
                if (v == null) continue;
                String val = (v instanceof CharSequence || v instanceof Number || v instanceof Boolean) ? String.valueOf(v)
                        : v.getClass().getSimpleName();
                if (val.length() > 200) val = val.substring(0, 200) + "…";
                sb.append(" | ").append(k).append('=').append(val);
            }
            Notification n = sbn.getNotification();
            sb.append(" | vue personnalisée=").append(n.contentView != null || n.bigContentView != null);
            String s = sb.toString();
            if (!s.equals(lastWaze)) { lastWaze = s; log(s); }
        } catch (Exception e) { log("WAZE illisible : " + e); }
    }

    // ---------- Notification permanente ----------
    @SuppressWarnings("deprecation")
    private Notification buildNotification(String text) {
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), 0);
        return new Notification.Builder(this)
                .setContentTitle("Zero Gen3 Relay")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setOngoing(true)
                .setContentIntent(pi)
                .build();
    }

    private void updateNotification() {
        String t;
        synchronized (st) {
            t = (st.bikeStuck ? I18n.t("Moto muette : couper puis remettre le contact", "Bike silent: switch the ignition off and on") : I18n.link(st.link))
                    + (st.connected && st.soc >= 0 ? " · " + st.soc + " %" : "") + (st.navActive ? I18n.t(" · guidage", " · guidance") : "");   // plus de code d'association dans la notification
        }
        ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, buildNotification(t));
    }

    static String ips() {
        StringBuilder sb = new StringBuilder();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address) { if (sb.length() > 0) sb.append(", "); sb.append(a.getHostAddress()); }
                }
            }
        } catch (Exception ignored) {}
        return sb.toString();
    }

    // ---------- Serveur web ----------
    @Override public WebServer.Resp handle(String method, String path, Map<String, String> p, Map<String, String> headers, InetAddress from, boolean secure) {
        boolean lo = from != null && from.isLoopbackAddress();
        if (path.equals("/install") || (path.equals("/") && !secure && !lo && !legacyHttp())) return installPage(headers.get("host"));
        if (path.equals("/relais.mobileconfig") || path.equals("/relais-ca.crt")) {
            if (tls == null || tls.ca() == null) return WebServer.Resp.json(503, "{\"error\":\"certificat en préparation\"}");
            try {
                if (path.endsWith(".crt")) return new WebServer.Resp(200, "application/x-x509-ca-cert", tls.ca().getEncoded());
                return new WebServer.Resp(200, "application/x-apple-aspen-config", tls.mobileconfig().getBytes(Proto.UTF8));
            } catch (Exception e) { return WebServer.Resp.json(500, "{\"error\":\"certificat\"}"); }
        }
        if (path.equals("/") || path.equals("/index.html")) return asset("index.html", "text/html; charset=utf-8");
        if (path.equals("/sw.js")) return asset("sw.js", "application/javascript; charset=utf-8");   // mode hors ligne (HTTPS)
        if (path.equals("/icon-180.png") || path.equals("/apple-touch-icon.png") || path.equals("/apple-touch-icon-precomposed.png")) return asset("icon-180.png", "image/png");   // icône de l'écran d'accueil
        if (!path.startsWith("/api/")) return null;
        if (path.equals("/api/pair")) {                          // association du téléphone (code saisi une fois)
            String ip = from == null ? "?" : from.getHostAddress(); String[] out = new String[1];
            Access.Verdict v = access.pair(ip, headers.get("x-pin"), pin(), System.currentTimeMillis(), out);
            if (v.ok()) { log("Téléphone associé (adresse " + ip + ")"); return WebServer.Resp.json(200, "{\"ok\":true,\"token\":" + BikeState.q(out[0]) + "}"); }
            if (v.code == 429 && "verrou".equals(v.error)) log("Association : trop d'essais depuis " + ip + ", bloqué " + (v.retryMs / 60000 + 1) + " min");
            else if (v.code == 409) log("Association refusée (" + ip + ") : un téléphone est déjà associé");
            else if (v.code == 401) log("Association refusée (" + ip + ") : code faux (" + access.failCount(ip) + " échecs)");
            return deny(v);
        }

        if (path.equals("/api/state")) {
            synchronized (st) { st.limitOnDash = limitOnDash(); st.avoidTolls = avoidTolls(); st.avoidHighways = avoidHighways(); st.version = VERSION;
                st.appMode = Checks.mode(this); st.client = Checks.client(this); st.dashUnit = I18n.mph ? "mph" : "kmh";
                st.measure = measure(); st.keepaliveSec = keepaliveSec();
                st.dzOn = dzOn(); st.dzPn = prefs.getBoolean("dzPn", true); st.dzHaz = prefs.getBoolean("dzHaz", true); st.dzCam = prefs.getBoolean("dzCam", false);
                st.dzLen = dzLen(); st.radarsCount = radars == null ? 0 : radars.size(); st.radarsState = radarsState();
                st.radarsFileDate = prefs.getString("radarsFileDate", ""); st.radarsCheckedAt = prefs.getLong("radarsCheckedAt", 0); st.radarsMsg = radarsMsg;
                int[] n = new int[1]; double k = journal.kmPerPct(n);
                st.rangeKm = k > 0 && st.soc >= 0 ? (int) Math.round(st.soc * k) : -1; st.rangeN = n[0];
                st.jrnVer = journal.version();
                st.bkDir = BackupStore.dir(this) != null; st.bkAt = prefs.getLong(BackupStore.K_AT, 0); st.bkErr = prefs.getString(BackupStore.K_ERR, "");
                int[] cc = charges.current(); st.ccFrom = cc == null ? -1 : cc[0]; st.ccGap = cc != null && cc[1] == 1;
                Journal.Trip lt = journal.lastTrip(); st.ltKm = lt == null ? -1 : lt.km; st.ltPct = lt == null ? 0 : lt.pct();
                st.tripActive = journal.tripActive(); st.capOn = captureOn(); st.capLines = capture.lines(); }
            return WebServer.Resp.json(200, st.toJson(true));
        }
        if (path.equals("/api/log")) {
            StringBuilder sb = new StringBuilder("[");
            synchronized (logs) { boolean first = true; for (String l : logs) { if (!first) sb.append(','); sb.append(BikeState.q(l)); first = false; } }
            return WebServer.Resp.json(200, sb.append(']').toString());
        }
        if (path.equals("/api/history") && !"POST".equals(method)) return WebServer.Resp.json(200, history().toString());
        if (path.equals("/api/relay")) return WebServer.Resp.json(200, relayInfo());
        if (path.equals("/api/journal") && !"POST".equals(method)) return WebServer.Resp.json(200, journalJson());
        if (path.equals("/api/tariff") && !"POST".equals(method)) return WebServer.Resp.json(200, tariff().toJson());
        if (path.equals("/api/capture") && !"POST".equals(method)) return new WebServer.Resp(200, "text/csv; charset=utf-8", capture.csv());
        if (path.equals("/api/radars/update") && "POST".equals(method)) return msgJson(radarsUpdate());
        if (path.equals("/api/radars/import") && "POST".equals(method)) {
            String raw = p.get("_raw");
            if (raw == null || raw.length() == 0) return WebServer.Resp.json(400, "{\"error\":" + BikeState.q(I18n.t("fichier vide ou trop gros (4 Mo max)", "empty or too large file (4 MB max)")) + "}");
            return msgJson(radarsImport(raw.getBytes(java.nio.charset.Charset.forName("ISO-8859-1"))));
        }
        if (!"POST".equals(method)) return WebServer.Resp.json(405, "{\"error\":\"POST attendu\"}");
        if (path.equals("/api/refresh")) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastRefreshAt < 10000) return ok();      // un appui toutes les 10 s au plus
            lastRefreshAt = now;
            ble.send(Proto.request(Proto.T_STATUS), "Status"); ble.send(Proto.request(Proto.T_LIVE), "LiveData");
            ble.send(Proto.request(Proto.T_MODES), "ModeConfig");
            if (stopped()) ble.send(Proto.request(Proto.T_CHARGE_TARGET), "ChargeTarget");
            return ok();
        }
        if (path.equals("/api/release")) { userRelease(); return ok(); }
        if (path.equals("/api/journal/clear")) { String w = p.get("which"); journal.clear(w); log("Journal effacé : " + ("charges".equals(w) ? "charges" : "trajets")); return WebServer.Resp.json(200, journalJson()); }
        if (path.equals("/api/tariff")) return saveTariff(p);
        if (path.equals("/api/capture/clear")) { capture.clear(); log("Capture des octets inconnus : effacée"); return ok(); }
        if (path.equals("/api/resume")) { userResume(); return ok(); }
        if (path.equals("/api/setting")) {
            for (int i = 0; i < 4; i++) if (p.containsKey("dzLen" + i)) {
                int v = num(p.get("dzLen" + i), Danger.DEFAULT_LEN[i]); boolean okv = false;
                for (int c : Danger.LEN_CHOICES) if (c == v) okv = true;
                if (okv) prefs.edit().putInt("dzLen" + i, v).apply();
            }
            for (String k : new String[]{"dzOn", "dzPn", "dzHaz", "dzCam"}) if (p.containsKey(k)) { osmQAt = 0; }
            if (p.containsKey("capture")) log("1".equals(p.get("capture")) ? "Capture des octets inconnus : activée" : "Capture des octets inconnus : désactivée");
            for (String k : new String[]{"limitOnDash", "avoidTolls", "avoidHighways", "navMeasure", "dzOn", "dzPn", "dzHaz", "dzCam", "capture"})
                if (p.containsKey(k)) prefs.edit().putBoolean(k, "1".equals(p.get(k))).apply();
            if (p.containsKey("navKeepalive")) {
                int k = num(p.get("navKeepalive"), 8);
                prefs.edit().putInt("navKeepalive", k == 5 || k == 10 ? k : 8).apply();
                log("Maintien du guidage : toutes les " + keepaliveSec() + " s");
            }
            if (p.containsKey("navMeasure")) {
                ble.measure = measure();
                log(measure() ? "Mesure des envois de guidage : activée" : "Mesure des envois de guidage : désactivée");
            }
            synchronized (st) { st.measure = measure(); st.keepaliveSec = keepaliveSec(); }
            return ok();
        }
        if (path.equals("/api/geocode")) return geocode(p.get("q"));
        if (path.equals("/api/navigate")) return navigate(p);
        if (path.equals("/api/nav/stop")) return stopNav();
        if (path.equals("/api/history")) return WebServer.Resp.json(200, history().toString());
        if (path.equals("/api/history/delete")) return historyDelete(p);
        if (path.equals("/api/backup")) {
            String err = prefs.getString(BackupStore.K_ERR, "");
            return WebServer.Resp.json(200, "{\"pw\":" + BikeState.q(BackupStore.password(this)) + ",\"dir\":" + (BackupStore.dir(this) != null)
                + ",\"at\":" + prefs.getLong(BackupStore.K_AT, 0) + ",\"file\":" + BikeState.q(prefs.getString(BackupStore.K_FILE, "")) + ",\"err\":" + BikeState.q(err) + "}");
        }
        if (path.equals("/api/backup/file")) {
            try { return new WebServer.Resp(200, "application/octet-stream", BackupStore.bytes(this)); }
            catch (Exception e) { return WebServer.Resp.json(500, "{\"error\":" + BikeState.q("Sauvegarde impossible : " + e.getMessage()) + "}"); }
        }
        if (path.equals("/api/nav/capture")) {          // diagnostic : contenu brut des notifications Maps, copié dans le journal
            NavListener l = NavListener.instance;
            List<String> lines = l == null ? java.util.Collections.singletonList("Accès aux notifications inactif : capture impossible") : l.capture();
            log("Capture des notifications Maps :");
            for (String x : lines) log(x);
            return WebServer.Resp.json(200, "{\"ok\":true,\"lines\":" + lines.size() + "}");
        }
        if (path.equals("/api/nav/test")) {
            // Test d'affichage : une seule trame, valeurs fixes (250 m, « Rue du Centre », limite 50, 3 km, arrivée +10 min) ; le tableau de bord la masque seul (~15 s)
            int man = num(p.get("maneuver"), 1), dist = 250, dest = 3000;
            long eta = System.currentTimeMillis() + 10 * 60000L;
            String text = SpeedLimit.layout(50, "Rue du Centre", null, I18n.en, I18n.mph);
            boolean ready = ble.isReady(), guiding;
            synchronized (st) { guiding = st.navActive; }
            if (guiding) return WebServer.Resp.json(409, "{\"error\":\"Indisponible pendant un guidage\"}");
            synchronized (st) { st.prevText = text; st.prevManeuver = man; st.prevDistM = dist; st.prevDestM = dest; st.prevEta = eta; st.prevSent = ready; }
            if (!ready) return WebServer.Resp.json(409, "{\"error\":\"Moto non connectée\"}");
            ble.sendNav(Proto.frame(Proto.T_NAV, Proto.navPayload(man, dist, text, "", dest, eta)), 0);
            log("Test d'affichage envoyé (pictogramme " + man + ", une trame)");
            return ok();
        }
        return null;
    }

    private final long startedAt = SystemClock.elapsedRealtime();

    /** Écran « Relais » de la page : téléphone, énergie, Bluetooth, préparation, Google Maps. */
    private String relayInfo() {
        StringBuilder s = new StringBuilder("{");
        String maps;
        try { maps = getPackageManager().getPackageInfo("com.google.android.apps.maps", 0).versionName; } catch (Exception e) { maps = ""; }
        int rssi = 0, level = -1;
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            android.net.wifi.WifiInfo wi = wm == null ? null : wm.getConnectionInfo();
            if (wi != null && wi.getNetworkId() != -1) { rssi = wi.getRssi(); level = WifiManager.calculateSignalLevel(rssi, 5); }
        } catch (Exception ignored) {}
        List<String> miss = Checks.setupMissing(this);
        synchronized (st) {
            BikeState.kv(s, "version", VERSION); BikeState.kv(s, "appMode", Checks.mode(this)); BikeState.kv(s, "client", Checks.client(this));
            BikeState.kv(s, "powerMode", st.powerMode);
            BikeState.kv(s, "phone", (Build.MANUFACTURER + " " + Build.MODEL).trim());
            BikeState.kv(s, "android", Build.VERSION.RELEASE); BikeState.kv(s, "sdk", Build.VERSION.SDK_INT);
            BikeState.kv(s, "batt", st.phoneBatt); BikeState.kv(s, "plugged", st.phonePlugged); BikeState.kv(s, "tempC", (double) st.phoneTempC);
            BikeState.kv(s, "wifiRssi", rssi); BikeState.kv(s, "wifiLevel", level); BikeState.kv(s, "ips", st.relayIps);
            BikeState.kv(s, "relayUpMin", (int) ((SystemClock.elapsedRealtime() - startedAt) / 60000));
            BikeState.kv(s, "phoneUpMin", (int) (SystemClock.elapsedRealtime() / 60000));
            BikeState.kv(s, "bleLink", st.link); BikeState.kv(s, "bleConnected", st.connected); BikeState.kv(s, "bleStuck", st.bikeStuck);
            BikeState.kv(s, "bleReleased", st.released); BikeState.kv(s, "bleRefused", ble.isRefused());
            BikeState.kv(s, "lastStatus", st.lastStatus);
            BikeState.kv(s, "maps", maps);
        }
        BikeState.kv(s, "paired", pairedInfo());
        BikeState.kv(s, "https", tls != null && tls.leaf() != null ? I18n.t("actif, certificat jusqu'au ", "on, certificate until ") + new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(tls.leaf().getNotAfter()) : I18n.t("en préparation", "starting"));
        BikeState.kv(s, "legacyHttp", legacyHttp());
        BikeState.kv(s, "setupOk", Checks.SETUP_STEPS - miss.size()); BikeState.kv(s, "setupTotal", Checks.SETUP_STEPS);
        s.append("\"setupWarn\":[");
        if ("old".equals(radarsState())) s.append(BikeState.q(I18n.t("Données radars de plus de 6 mois : à mettre à jour", "Speed camera data older than 6 months: update it")));
        s.append("],");
        s.append("\"setupMissing\":[");
        for (int i = 0; i < miss.size(); i++) { if (i > 0) s.append(','); s.append(BikeState.q(miss.get(i))); }
        s.append("],\"now\":").append(System.currentTimeMillis()).append('}');
        return s.toString();
    }

    private static WebServer.Resp msgJson(String m) { return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":" + BikeState.q(m) + "}"); }

    private static int num(String s, int d) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return d; } }
    private static WebServer.Resp ok() { return WebServer.Resp.json(200, "{\"ok\":true}"); }

    private WebServer.Resp geocode(String q) {
        if (q == null || q.trim().length() < 3) return WebServer.Resp.json(400, "{\"error\":\"Adresse trop courte\"}");
        if (!Geocoder.isPresent()) return WebServer.Resp.json(500, "{\"error\":\"Service de géocodage absent sur ce téléphone\"}");
        try {
            List<Address> res = new Geocoder(this, Locale.FRANCE).getFromLocationName(q.trim(), 5);
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; res != null && i < res.size(); i++) {
                Address a = res.get(i);
                StringBuilder label = new StringBuilder();
                for (int k = 0; k <= a.getMaxAddressLineIndex(); k++) { if (k > 0) label.append(", "); label.append(a.getAddressLine(k)); }
                if (i > 0) sb.append(',');
                sb.append("{\"label\":").append(BikeState.q(label.toString()))
                  .append(",\"lat\":").append(String.format(Locale.US, "%.6f", a.getLatitude()))
                  .append(",\"lon\":").append(String.format(Locale.US, "%.6f", a.getLongitude())).append('}');
            }
            return WebServer.Resp.json(200, sb.append(']').toString());
        } catch (Exception e) {
            return WebServer.Resp.json(502, "{\"error\":" + BikeState.q("Géocodage impossible (réseau ?) : " + e.getMessage()) + "}");
        }
    }

    // ---------- Historique des destinations (5 dernières, sur le relais ; jamais dans le journal) ----------
    static final int HIST_MAX = 5;
    private synchronized org.json.JSONArray history() {
        try {
            org.json.JSONArray a = new org.json.JSONArray(Checks.prefs(this).getString("history", "[]"));
            if (a.length() <= HIST_MAX) return a;
            org.json.JSONArray out = new org.json.JSONArray(); for (int k = 0; k < HIST_MAX; k++) out.put(a.get(k));   // anciennes listes de 10 : les 5 plus récentes
            return out;
        } catch (Exception e) { return new org.json.JSONArray(); }
    }
    private synchronized void addHistory(String label, double lat, double lon) {
        try {
            org.json.JSONArray old = history(), out = new org.json.JSONArray();
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("label", label.length() > 0 ? label : String.format(Locale.US, "%.5f, %.5f", lat, lon));
            o.put("lat", lat); o.put("lon", lon); o.put("t", System.currentTimeMillis());
            out.put(o);
            for (int k = 0; k < old.length() && out.length() < HIST_MAX; k++) {          // sans doublon : même adresse ou à moins de 50 m
                org.json.JSONObject x = old.getJSONObject(k);
                if (x.optString("label").equals(o.getString("label")) || SpeedLimit.dist(lat, lon, x.optDouble("lat"), x.optDouble("lon")) < 50) continue;
                out.put(x);
            }
            Checks.prefs(this).edit().putString("history", out.toString()).apply();
        } catch (Exception ignored) {}
    }
    private synchronized WebServer.Resp historyDelete(Map<String, String> p) {
        if ("1".equals(p.get("all"))) { Checks.prefs(this).edit().putString("history", "[]").apply(); return WebServer.Resp.json(200, "[]"); }
        org.json.JSONArray old = history(), out = new org.json.JSONArray();
        int idx = num(p.get("i"), -1);
        for (int k = 0; k < old.length(); k++) if (k != idx) out.put(old.opt(k));
        Checks.prefs(this).edit().putString("history", out.toString()).apply();
        return WebServer.Resp.json(200, out.toString());
    }

    private WebServer.Resp navigate(Map<String, String> p) {
        double lat, lon;
        try { lat = Double.parseDouble(p.get("lat")); lon = Double.parseDouble(p.get("lon")); }
        catch (Exception e) { return WebServer.Resp.json(400, "{\"error\":\"Coordonnées invalides\"}"); }
        if (Build.VERSION.SDK_INT >= 29 && !Settings.canDrawOverlays(this))
            return WebServer.Resp.json(409, "{\"error\":\"Autoriser « Afficher par-dessus les autres apps » pour Zero Gen3 Relay sur l'Android\",\"stage\":\"maps\"}");
        // Restrictions Google Maps (intent google.navigation, paramètre avoid) : t = péages, h = autoroutes
        String avoid = (avoidTolls() ? "t" : "") + (avoidHighways() ? "h" : "");
        String uri = String.format(Locale.US, "google.navigation:q=%.6f,%.6f", lat, lon) + (avoid.isEmpty() ? "" : "&avoid=" + avoid);
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
        i.setPackage(NavListener.MAPS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        log("Guidage : demande reçue");
        if (getPackageManager().resolveActivity(i, 0) == null) { log("Guidage : Google Maps introuvable"); return WebServer.Resp.json(500, "{\"error\":\"Google Maps introuvable sur l'Android\",\"stage\":\"maps\"}"); }
        try { if (!wakeThen(i, "guidage demandé")) startActivity(i); }
        catch (Exception e) { log("Guidage : Google Maps n'a pas pu être ouvert (" + e.getMessage() + ")"); return WebServer.Resp.json(500, "{\"error\":\"Google Maps introuvable sur l'Android\",\"stage\":\"maps\"}"); }
        String label = p.containsKey("label") ? p.get("label") : "";
        // nouveau guidage : on oublie le précédent pour que l'iPhone n'affiche que le trajet retenu pour cette destination
        synchronized (st) { st.navDestLabel = label; nav = null; st.navActive = false; navUntil = 0; }
        log("Guidage : Google Maps ouvert (destination non journalisée)" + (avoid.isEmpty() ? "" : " (éviter : " + (avoidTolls() ? "péages " : "") + (avoidHighways() ? "autoroutes" : "") + ")"));
        mapsNotifLogged = false; mapsNotifSeen = false; lastMapsLine = "";
        synchronized (st) { st.navWaiting = true; st.navRetried = false; }
        // Maps fermé : il peut perdre l'ordre pendant son démarrage. Sans aucune notification après 8 s, on le renvoie une fois.
        final int seq = ++navSeq; final Intent again = i;
        h.postDelayed(new Runnable() { public void run() {
            boolean waiting; synchronized (st) { waiting = st.navWaiting; }
            if (seq != navSeq || !waiting || mapsNotifSeen) return;
            // Maps a pu planter à l'ouverture : on le rouvre normalement, puis on renvoie la destination 4 s après
            synchronized (st) { st.navRetried = true; }
            Intent m = getPackageManager().getLaunchIntentForPackage(NavListener.MAPS);
            if (m != null) { m.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); try { startActivity(m); } catch (Exception ignored) {} }
            h.postDelayed(new Runnable() { public void run() {
                if (seq != navSeq || mapsNotifSeen) return;
                log("Guidage : aucune notification Maps après 8 s, Maps rouvert puis destination renvoyée");
                try { startActivity(again); } catch (Exception e) { log("Guidage : renvoi impossible (" + e.getMessage() + ")"); }
            } }, 4000);
        } }, 8000);
        addHistory(label, lat, lon);
        return WebServer.Resp.json(200, "{\"ok\":true,\"maps\":true}");
    }

    private WebServer.Resp asset(String name, String type) {
        try {
            InputStream in = getAssets().open(name);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            in.close();
            return new WebServer.Resp(200, type, o.toByteArray());
        } catch (Exception e) { return null; }
    }
}
