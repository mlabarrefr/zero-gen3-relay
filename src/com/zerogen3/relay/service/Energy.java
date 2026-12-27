package com.zerogen3.relay.service;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.PowerManager;
import android.os.SystemClock;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;

/**
 * Modes d'énergie : les prises USB de la moto ne sont alimentées que contact mis. Plein régime
 * alimenté, éco sur batterie, veille (essai toutes les 5 min) moto injoignable, arrêt batterie
 * faible.
 */
public final class Energy {
  /** Alimenté : lecture toutes les 5 s, GPS du téléphone. */
  public static final int MODE_FULL = 0;

  /** Sur batterie, moto joignable : lecture toutes les 60 s. */
  public static final int MODE_ECO = 1;

  /** Sur batterie, moto injoignable : essai toutes les 5 min. */
  public static final int MODE_SLEEP = 2;

  /** Batterie du téléphone sous 20 %. */
  public static final int MODE_OFF = 3;

  /** Mode courant dans la langue demandée (0.11.16 : calculé à l'affichage). */
  public String modeText() {
    return modeName(mode);
  }

  static String modeName(int m) {
    switch (m) {
      case MODE_FULL:
        return I18n.t("Plein régime (alimenté)", "Full (powered)");
      case MODE_ECO:
        return I18n.t(
            "Éco (sur batterie, lecture toutes les 60 s)", "Eco (on battery, read every 60 s)");
      case MODE_SLEEP:
        return I18n.t(
            "Veille (sur batterie, essai toutes les 5 min)",
            "Standby (on battery, one try every 5 min)");
      default:
        return I18n.t("Arrêt (batterie du téléphone < 20 %)", "Off (phone battery < 20 %)");
    }
  }

  static final String ACTION_ALARM = "com.zerogen3.relay.WAKE";
  static final int LOW_BATT = 20;
  static final long SLEEP_AFTER_MS = 120000;
  static final long ALARM_MS = 5 * 60000L;
  static final long WAKE_TRY_MS = 90000;
  static final long ALARM_HOLD_MS = 100000;

  /** Réactions aux changements d'alimentation. */
  public interface Listener {
    /** Alimentation USB branchée (true) ou coupée (false). */
    void powerChanged(boolean plugged);

    /** Mode changé : GPS du téléphone à démarrer (true) ou à arrêter (false). */
    void locationWanted(boolean on);

    /** Mode changé : notification à rafraîchir. */
    void modeChanged();
  }

  private final Service service;
  private final BikeState st;
  private final Handler handler;
  private final ZeroBle ble;
  private final Logger log;
  private final Listener listener;
  private final PowerManager.WakeLock wake;
  private final AlarmManager alarms;
  private final PendingIntent alarmPi;
  private WifiManager.WifiLock wifiLock;
  private int mode = -1;
  private boolean plugged = true;
  private int phoneBatt = -1;
  private long unreachableSince;

  /** Crée la gestion d'énergie (verrous et alarme du service). */
  public Energy(
      Service service, BikeState st, Handler handler, ZeroBle ble, Logger log, Listener listener) {
    this.service = service;
    this.st = st;
    this.handler = handler;
    this.ble = ble;
    this.log = log;
    this.listener = listener;
    PowerManager pm = (PowerManager) service.getSystemService(Context.POWER_SERVICE);
    wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zerorelay:ble");
    wake.setReferenceCounted(false);
    WifiManager wm =
        (WifiManager) service.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    if (wm != null) {
      wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "zerorelay:wifi");
      wifiLock.setReferenceCounted(false);
    }
    alarms = (AlarmManager) service.getSystemService(Context.ALARM_SERVICE);
    Intent ai = new Intent(ACTION_ALARM).setPackage(service.getPackageName());
    alarmPi = PendingIntent.getBroadcast(service, 0, ai, 0);
  }

  /** Abonnements batterie et alarme, lecture de la batterie actuelle. */
  public void start() {
    service.registerReceiver(powerRx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    service.registerReceiver(alarmRx, new IntentFilter(ACTION_ALARM));
    Intent b = service.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    if (b != null) {
      readBattery(b);
    }
  }

  /** Désabonnements, alarme annulée, verrous libérés. */
  public void stop() {
    try {
      service.unregisterReceiver(powerRx);
      service.unregisterReceiver(alarmRx);
    } catch (Exception ignored) {
      // déjà désabonné
    }
    alarms.cancel(alarmPi);
    if (wake.isHeld()) {
      wake.release();
    }
    if (wifiLock != null && wifiLock.isHeld()) {
      wifiLock.release();
    }
  }

  /** Téléphone alimenté par la moto (contact mis). */
  public boolean plugged() {
    return plugged;
  }

  /** Mode actuel (MODE_…), -1 avant le premier calcul. */
  public int mode() {
    return mode;
  }

  /** Force le recalcul du mode au prochain apply (reprise de la liaison). */
  public void reset() {
    mode = -1;
  }

  /** Interrogation périodique : moto joignable ou non depuis quand. */
  public void onPoll(boolean ready) {
    if (ready) {
      unreachableSince = 0;
    } else if (unreachableSince == 0) {
      unreachableSince = SystemClock.elapsedRealtime();
    }
    if (ready && mode == MODE_SLEEP) {
      mode = -1; // la moto a répondu pendant un réveil
    }
  }

  /** Liaison établie : moto joignable. */
  public void reachable() {
    unreachableSince = 0;
  }

  /** Recalcule et applique le mode. */
  public void update() {
    apply(compute());
  }

  private final BroadcastReceiver powerRx =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, final Intent i) {
          handler.post(
              new Runnable() {
                @Override
                public void run() {
                  onBattery(i);
                }
              });
        }
      };

  private void onBattery(Intent i) {
    boolean was = plugged;
    readBattery(i);
    if (was != plugged) {
      log.log(
          plugged
              ? I18n.t("Alimentation USB présente (contact mis)", "USB power on (ignition on)")
              : I18n.t("Alimentation USB coupée (contact coupé)", "USB power off (ignition off)"));
      listener.powerChanged(plugged);
    }
    update();
  }

  private void readBattery(Intent i) {
    int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
    int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
    phoneBatt = lvl < 0 ? -1 : Math.round(lvl * 100f / Math.max(1, scale));
    float temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
    plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    synchronized (st) {
      st.phoneBatt = phoneBatt;
      st.phoneTempC = temp;
      st.phonePlugged = plugged;
    }
  }

  private int compute() {
    if (plugged) {
      return MODE_FULL;
    }
    if (phoneBatt >= 0 && phoneBatt < LOW_BATT) {
      return MODE_OFF;
    }
    if (ble.isReady()) {
      return MODE_ECO;
    }
    if (unreachableSince > 0 && SystemClock.elapsedRealtime() - unreachableSince > SLEEP_AFTER_MS) {
      return MODE_SLEEP;
    }
    return mode == MODE_SLEEP ? MODE_SLEEP : MODE_ECO; // 2 min à la moto pour répondre
  }

  private void apply(int m) {
    if (m == mode) {
      return;
    }
    mode = m;
    ble.setPowered(m == MODE_FULL);
    log.log(I18n.t("Mode : ", "Mode: ") + modeName(m));
    alarms.cancel(alarmPi);
    if (m == MODE_FULL || m == MODE_ECO) {
      awake(m);
    } else {
      asleep(m);
    }
    listener.modeChanged();
  }

  private void awake(int m) {
    if (!wake.isHeld()) {
      wake.acquire();
    }
    if (wifiLock != null) {
      if (m == MODE_FULL && !wifiLock.isHeld()) {
        wifiLock.acquire();
      } else if (m != MODE_FULL && wifiLock.isHeld()) {
        wifiLock.release();
      }
    }
    boolean userReleased;
    synchronized (st) {
      userReleased = st.released;
    }
    if (!userReleased) {
      ble.wake();
    }
    listener.locationWanted(m == MODE_FULL);
  }

  private void asleep(int m) {
    listener.locationWanted(false);
    if (wifiLock != null && wifiLock.isHeld()) {
      wifiLock.release();
    }
    ble.sleep(
        m == MODE_OFF
            ? "Arrêt : batterie du téléphone faible"
            : "Veille : contact coupé, moto injoignable");
    if (m == MODE_SLEEP) {
      scheduleAlarm();
    }
    if (wake.isHeld()) {
      wake.release();
    }
  }

  private void scheduleAlarm() {
    long at = SystemClock.elapsedRealtime() + ALARM_MS;
    alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarmPi);
  }

  /**
   * Réveil de veille : 90 s pour joindre la moto (en charge, elle répond), sinon retour en veille.
   */
  private final BroadcastReceiver alarmRx =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
          wake.acquire(ALARM_HOLD_MS);
          handler.post(
              new Runnable() {
                @Override
                public void run() {
                  tryWake();
                }
              });
        }
      };

  private void tryWake() {
    if (mode != MODE_SLEEP) {
      return;
    }
    log.log(I18n.t("Veille : tentative de connexion", "Standby: trying to connect"));
    ble.wake();
    handler.postDelayed(
        new Runnable() {
          @Override
          public void run() {
            backToSleep();
          }
        },
        WAKE_TRY_MS);
  }

  private void backToSleep() {
    if (mode != MODE_SLEEP) {
      return;
    }
    if (ble.isReady()) {
      update();
      return;
    }
    ble.sleep("Veille : contact coupé, moto injoignable");
    scheduleAlarm();
    if (wake.isHeld()) {
      wake.release();
    }
  }
}
