package com.zerogen3.relay;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.model.LogBuffer;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.service.AutoStop;
import com.zerogen3.relay.service.BikeRecorder;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.service.DangerZones;
import com.zerogen3.relay.service.Energy;
import com.zerogen3.relay.service.FaultReader;
import com.zerogen3.relay.service.Guidance;
import com.zerogen3.relay.service.History;
import com.zerogen3.relay.service.HttpsServers;
import com.zerogen3.relay.service.LimitZones;
import com.zerogen3.relay.service.MapsBridge;
import com.zerogen3.relay.service.NavMeasure;
import com.zerogen3.relay.service.Notifier;
import com.zerogen3.relay.service.PerfMode;
import com.zerogen3.relay.service.PhoneControl;
import com.zerogen3.relay.service.PhoneLocation;
import com.zerogen3.relay.service.Poller;
import com.zerogen3.relay.service.Radars;
import com.zerogen3.relay.service.SpeedLimits;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.web.Pages;
import com.zerogen3.relay.web.Router;
import java.io.File;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Service permanent du relais : crée et relie les composants (liaison moto, serveur web, guidage,
 * énergie, données), sert de point d'accès aux écrans et à NavListener.
 */
public class RelayService extends Service implements ZeroBle.Listener, Logger {
  /** Service en cours (null s'il est arrêté). */
  public static volatile RelayService instance;

  /** Version de l'appli et de la page iPhone. */
  public static final String VERSION = "0.12.6";

  /** Port HTTP (installation du certificat). */
  public static final int PORT = HttpsServers.PORT;

  /** Port HTTPS (page et API). */
  public static final int PORT_TLS = HttpsServers.PORT_TLS;

  static final long BOOT_MAPS_MS = 15000;
  static final long NOTIF_CHECK_MS = 5000;
  static final int PIN_RANGE = 10000;

  private final BikeState st = new BikeState();
  private final LogBuffer logs = new LogBuffer();
  private final ExecutorService net = Executors.newSingleThreadExecutor();
  private final long startedAt = SystemClock.elapsedRealtime();
  private HandlerThread thread;
  private Handler handler;
  private SharedPreferences prefs;
  private Access access;
  private ZeroBle ble;
  private Notifier notifier;
  private Energy energy;
  private LimitZones zones;
  private PhoneLocation location;
  private PhoneControl phone;
  private BikeRecorder recorder;
  private FaultReader faults;
  private Guidance guidance;
  private PerfMode perf;
  private com.zerogen3.relay.service.AppUpdate update;
  private MapsBridge maps;
  private History history;
  private Radars radars;
  private DangerZones danger;
  private SpeedLimits limits;
  private AutoStop autoStop;
  private HttpsServers https;
  private Poller poller;
  private boolean bootDone;

  @Override
  public IBinder onBind(Intent i) {
    return null;
  }

  @Override
  public void onCreate() {
    super.onCreate();
    instance = this;
    prefs = getSharedPreferences("relay", MODE_PRIVATE);
    if (!prefs.contains("pin")) {
      String pin = String.format(Locale.ROOT, "%04d", new SecureRandom().nextInt(PIN_RANGE));
      prefs.edit().putString("pin", pin).apply();
    }
    access = new Access(prefsStore(this));
    thread = new HandlerThread("relay");
    thread.start();
    handler = new Handler(thread.getLooper());
    I18n.load(this);
    notifier = new Notifier(this, st);
    notifier.start(I18n.t("Démarrage…", "Starting…"));
    ble = new ZeroBle(this, handler, this);
    createParts();
    perf = new PerfMode(this);
    update = new com.zerogen3.relay.service.AppUpdate(getCacheDir());
    startParts();
  }

  private void createParts() {
    LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
    location = new PhoneLocation(lm, thread.getLooper(), this);
    File files = getFilesDir();
    recorder =
        new BikeRecorder(
            st, prefs, prefsStore(this), new File(files, "capture.csv"), ble, net, this, location);
    faults = new FaultReader(prefs, handler, FaultReader.over(ble), this);
    phone = new PhoneControl(this, st, handler, this);
    energy = new Energy(this, st, handler, ble, this, energyListener);
    guidance = new Guidance(st, prefs, handler, ble, this, location);
    history = new History(prefs);
    maps = new MapsBridge(this, st, handler, this, guidance, phone, history);
    radars = new Radars(prefs, new File(files, "radars.csv"), this);
    danger = new DangerZones(prefs, st, location, radars, net, this, dangerListener);
    guidance.setDanger(danger);
    zones =
        new LimitZones(
            new File(files, "limits"),
            this,
            new LimitZones.Powered() {
              @Override
              public boolean on() {
                return energy.mode() == Energy.MODE_FULL;
              }
            });
    zones.start();
    limits = new SpeedLimits(st, location, net, this, zones.source());
    limits.setVerbose(prefs.getBoolean("limVerbose", false));
    autoStop = new AutoStop(this, st, net, this, maps);
    Router router = new Router(this);
    https = new HttpsServers(new File(files, "tls"), router, net, this);
    router.init(new Pages(getAssets(), https.tls()));
    poller = new Poller(pollerParts());
  }

  private Poller.Parts pollerParts() {
    Poller.Parts p = new Poller.Parts();
    p.context = this;
    p.st = st;
    p.handler = handler;
    p.net = net;
    p.ble = ble;
    p.energy = energy;
    p.autoStop = autoStop;
    p.recorder = recorder;
    p.phone = phone;
    p.guidance = guidance;
    p.measure = new NavMeasure(st, ble, guidance, this);
    p.faults = faults;
    p.limits = limits;
    p.danger = danger;
    p.https = https;
    p.notifier = notifier;
    return p;
  }

  private void startParts() {
    energy.start();
    recorder.journal().power(energy.plugged(), System.currentTimeMillis());
    ble.start();
    net.execute(
        new Runnable() {
          @Override
          public void run() {
            radars.load();
          }
        });
    https.start();
    handler.post(
        new Runnable() {
          @Override
          public void run() {
            energy.update();
          }
        });
    poller.start();
    log(
        I18n.t("Relais ", "Relay ")
            + VERSION
            + I18n.t(" démarré, page sur le port ", " started, page on port ")
            + PORT);
    handler.postDelayed(
        new Runnable() {
          @Override
          public void run() {
            logNotifAccess();
          }
        },
        NOTIF_CHECK_MS);
  }

  private void logNotifAccess() {
    String s;
    if (!Checks.notifOk(this)) {
      s = I18n.t("inactif (le guidage ne sera pas lu)", "off (guidance will not be read)");
    } else if (NavListener.instance != null) {
      s = "actif";
    } else {
      s = I18n.t("autorisé, en attente de connexion", "allowed, waiting for connection");
    }
    log(I18n.t("Accès aux notifications : ", "Notification access: ") + s);
  }

  @Override
  public int onStartCommand(Intent i, int f, int id) {
    if (i != null && i.getBooleanExtra("boot", false) && !bootDone) {
      bootDone = true;
      log(
          I18n.t(
              "Démarrage du téléphone : Google Maps sera ouvert dans 15 s",
              "Phone started: Google Maps will open in 15 s"));
      handler.postDelayed(
          new Runnable() {
            @Override
            public void run() {
              phone.openMapsThenBack();
            }
          },
          BOOT_MAPS_MS);
    }
    phone.applyBrightness();
    return START_STICKY;
  }

  @Override
  public void onDestroy() {
    instance = null;
    perf.stop(I18n.t("relais arrêté", "relay stopped"));
    poller.stop();
    energy.stop();
    zones.stop();
    location.stop();
    ble.shutdown();
    https.stop();
    net.shutdownNow();
    phone.release();
    thread.quitSafely();
    super.onDestroy();
  }

  private final Energy.Listener energyListener =
      new Energy.Listener() {
        @Override
        public void powerChanged(boolean plugged) {
          recorder.power(plugged);
          if (plugged) {
            log(Checks.locationText(RelayService.this));
          }
          if (plugged && !Checks.MODE_LOCAL.equals(Checks.mode(RelayService.this))) {
            phone.wakeThen(null, I18n.t("contact mis", "ignition on"));
          }
        }

        @Override
        public void locationWanted(boolean on) {
          if (on) {
            location.start();
          } else {
            location.stop();
          }
        }

        @Override
        public void modeChanged() {
          notifier.update();
        }
      };

  private final DangerZones.Listener dangerListener =
      new DangerZones.Listener() {
        @Override
        public void dangerChanged() {
          guidance.sendIfActive();
        }
      };

  // ---------- Accès aux composants (contrôleurs web, écrans) ----------

  /** État de la moto et du relais (verrou : l'objet lui-même). */
  public BikeState state() {
    return st;
  }

  /** Préférences privées « relay ». */
  public SharedPreferences prefs() {
    return prefs;
  }

  /** Journal en mémoire. */
  public LogBuffer logs() {
    return logs;
  }

  /** Liaison Bluetooth avec la moto. */
  public ZeroBle ble() {
    return ble;
  }

  /** Téléphone associé et anti-forçage. */
  public Access access() {
    return access;
  }

  /** Serveurs web et certificats. */
  public HttpsServers https() {
    return https;
  }

  /** Trajets, charges, prix, capture. */
  public BikeRecorder recorder() {
    return recorder;
  }

  /** Mesure de performance (0.11.0). */
  public PerfMode perf() {
    return perf;
  }

  /** Mise à jour de l'appli depuis la page (0.11.3). */
  public com.zerogen3.relay.service.AppUpdate update() {
    return update;
  }

  /** Mode d'énergie du relais. */
  public Energy energy() {
    return energy;
  }

  /** Guidage en cours. */
  public Guidance guidance() {
    return guidance;
  }

  /** Google Maps. */
  public MapsBridge maps() {
    return maps;
  }

  /** Destinations récentes. */
  public History history() {
    return history;
  }

  /** Journal détaillé de la limite de vitesse (réglage Admin → Moto). */
  public void setLimVerbose(boolean on) {
    limits.setVerbose(on);
    log(
        I18n.t("Limite de vitesse : journal détaillé ", "Speed limit: detailed log ")
            + (on ? I18n.t("activé", "on") : I18n.t("coupé", "off")));
  }

  /** Journal détaillé de la limite de vitesse actif. */
  public boolean limVerbose() {
    return limits.verbose();
  }

  /** Position du téléphone relais (GPS Android, sinon moto). */
  public PhoneLocation location() {
    return location;
  }

  /** Données radars. */
  public LimitZones zones() {
    return zones;
  }

  /** Radars (fichier data.gouv.fr). */
  public Radars radars() {
    return radars;
  }

  /** Zones de danger. */
  public DangerZones danger() {
    return danger;
  }

  /** Arrêt automatique du guidage. */
  public AutoStop autoStop() {
    return autoStop;
  }

  /** Démarrage du service (horloge depuis l'allumage). */
  public long startedAt() {
    return startedAt;
  }

  // ---------- Journal ----------

  @Override
  public void log(String line) {
    logs.add(line);
  }

  /** Journal complet en texte (le plus ancien en premier), pour l'export. */
  public String logText() {
    StringBuilder sb =
        new StringBuilder("Zero Gen3 Relay v")
            .append(VERSION)
            .append(I18n.t(" – journal du ", " – log of "))
            .append(Dates.dayTime(System.currentTimeMillis()))
            .append("\nAndroid ")
            .append(Build.VERSION.RELEASE)
            .append(" (API ")
            .append(Build.VERSION.SDK_INT)
            .append(")\n\n");
    for (String l : logs.snapshot()) {
      sb.append(l).append('\n');
    }
    return sb.toString();
  }

  // ---------- Accès : téléphone associé, écran moto ----------

  /** Secrets dans les préférences privées de l'appli (écriture immédiate). */
  public static Access.Store prefsStore(Context c) {
    final SharedPreferences sp = Checks.prefs(c);
    return new Access.Store() {
      @Override
      public String get(String k) {
        return sp.getString(k, null);
      }

      @Override
      public void put(String k, String v) {
        if (v == null) {
          sp.edit().remove(k).commit();
        } else {
          sp.edit().putString(k, v).commit();
        }
      }
    };
  }

  /** Jeton interne de l'écran moto (WebView sur 127.0.0.1), créé au besoin. */
  public static synchronized String appToken(Context c) {
    String t = Checks.prefs(c).getString("appToken", null);
    return t != null ? t : new Access(prefsStore(c)).appToken();
  }

  /** Code d'association à 4 chiffres. */
  public String pin() {
    return prefs.getString("pin", "0000");
  }

  /** Dernière requête valide de l'iPhone associé (verrouillage de l'appli). */
  public long pairedLastSeen() {
    return access.lastSeen();
  }

  /** Téléphone associé : date d'association, dernière requête et adresse IP ; vide sinon. */
  public String pairedInfo() {
    if (!access.paired()) {
      return "";
    }
    String seen = prefs.getString("devSeen", "");
    int bar = seen.indexOf('|');
    long at = parseLong(prefs.getString("devPairedAt", "0"));
    long last = bar > 0 ? parseLong(seen.substring(0, bar)) : 0;
    String lastText =
        last > 0 ? I18n.t(" · dernière requête ", " · last request ") + Dates.dayTime(last) : "";
    String ipText = bar > 0 ? I18n.t(" · adresse ", " · address ") + seen.substring(bar + 1) : "";
    return I18n.t("Associé le ", "Paired on ") + Dates.dayTime(at) + lastText + ipText;
  }

  private static long parseLong(String s) {
    try {
      return Long.parseLong(s);
    } catch (Exception e) {
      return 0;
    }
  }

  /** Dissocie le téléphone : le prochain qui saisit le code sera associé. */
  public void unpair() {
    access.unpair();
    log(
        I18n.t(
            "Téléphone dissocié : le prochain appareil qui saisit le code sera associé",
            "Phone unpaired: the next device that enters the code will be paired"));
  }

  /** Ancienne page en HTTP (secours), désactivée par défaut. */
  public boolean legacyHttp() {
    return prefs.getBoolean("legacyHttp", false);
  }

  /** Nouvelle autorité de certification (à réinstaller sur l'iPhone). */
  public void regenerateCa() {
    https.regenerateCa();
  }

  // ---------- Actions des écrans ----------

  /** Libérer ou reprendre la moto depuis l'écran du relais. */
  public void handleLocal(String path) {
    if (path.equals("/api/release")) {
      userRelease();
    } else if (path.equals("/api/resume")) {
      userResume();
    }
  }

  /** Coupe la liaison à la demande. */
  public void userRelease() {
    ble.release();
    synchronized (st) {
      st.released = true;
      st.connected = false;
    }
  }

  /** Reprend la liaison. */
  public void userResume() {
    ble.resume();
    synchronized (st) {
      st.released = false;
    }
    handler.post(
        new Runnable() {
          @Override
          public void run() {
            energy.reset();
            energy.update();
          }
        });
  }

  /** Oublie la moto (appairage Android compris). */
  public void forgetBike() {
    ble.forgetBike();
  }

  /** Luminosité minimale ou valeurs d'avant. */
  public void applyBrightness() {
    phone.applyBrightness();
  }

  /** Langue ou unité changée dans les Réglages : notification et tableau de bord mis à jour. */
  public void displayChanged() {
    I18n.load(this);
    handler.post(
        new Runnable() {
          @Override
          public void run() {
            notifier.update();
            guidance.sendIfActive();
          }
        });
  }

  // ---------- NavListener (inchangé) ----------

  /** Notification de guidage Maps lue. */
  public void onNavUpdate(MapsDecoder.Result r) {
    guidance.onUpdate(r);
  }

  /** Notification Maps reçue : lue ou non, avec la raison. */
  public void noteMapsNotif(boolean read, String why) {
    maps.noteNotif(read, why);
  }

  /** Guidage Maps terminé. */
  public void onNavEnded() {
    guidance.onEnded();
  }

  /** Inspection d'une notification Waze. */
  public void inspectWaze(StatusBarNotification sbn) {
    maps.inspectWaze(sbn);
  }

  /** Lecture des codes défaut de la moto. */
  public FaultReader faults() {
    return faults;
  }

  // ---------- ZeroBle.Listener ----------

  @Override
  public void onStuck(boolean stuck) {
    synchronized (st) {
      st.bikeStuck = stuck;
    }
    log(
        stuck
            ? I18n.t(
                "La moto ne répond plus : couper puis remettre le contact",
                "The bike no longer answers: turn the ignition off and on again")
            : I18n.t("La moto répond de nouveau", "The bike answers again"));
    notifier.update();
  }

  @Override
  public void onFrame(Proto.Frame f) {
    faults.frame(f);
    synchronized (st) {
      if (Proto.apply(st, f)) {
        recorder.frame(f);
      }
    }
  }

  @Override
  public void onLink(String text, boolean connected) {
    boolean was;
    synchronized (st) {
      was = st.connected;
      st.link = text;
      st.connected = connected;
    }
    log(I18n.t("Lien : ", "Link: ") + I18n.link(text));
    if (connected && !was) {
      energy.reachable();
      // connexion : État en priorité, puis le guidage s'il est en cours ; version et modes usine en
      // dernier
      ble.askState(true);
      ble.send(Proto.request(Proto.T_CHARGE_TARGET), "ChargeTarget");
      ble.send(Proto.request(Proto.T_PROTOCOL), "ProtocolVersion");
      ble.send(Proto.request(Proto.T_FACTORY_MODES), "FactoryModes");
      guidance.linkUp();
    }
    notifier.update();
  }

  @Override
  public void onLog(String line) {
    log(line);
  }
}
