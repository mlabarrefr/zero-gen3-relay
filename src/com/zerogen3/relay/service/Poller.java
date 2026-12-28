package com.zerogen3.relay.service;

import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.BikeState;
import java.util.concurrent.ExecutorService;

/**
 * Interrogation périodique (toutes les 5 s) : mode d'énergie, demandes à la moto, guidage, limite
 * de vitesse, zones de danger, certificat, sauvegarde, notification.
 */
public final class Poller implements Runnable {
  static final long PERIOD_MS = 5000;
  static final int PER_MINUTE = 12;
  static final int BACKUP_TICK = 6;
  static final int TLS_EVERY = 6;
  static final int MODES_EVERY = 60;

  /** Composants pilotés à chaque passage. */
  public static final class Parts {
    public Context context;
    public BikeState st;
    public Handler handler;
    public ExecutorService net;
    public ZeroBle ble;
    public Energy energy;
    public AutoStop autoStop;
    public BikeRecorder recorder;
    public PhoneControl phone;
    public Guidance guidance;
    public NavMeasure measure;
    public FaultReader faults;
    public SpeedLimits limits;
    public DangerZones danger;
    public HttpsServers https;
    public Notifier notifier;
  }

  private final Parts parts;
  private int tick;

  /** Crée l'interrogation (démarrée par start). */
  public Poller(Parts parts) {
    this.parts = parts;
  }

  /** Premier passage dans 5 s. */
  public void start() {
    parts.handler.postDelayed(this, PERIOD_MS);
  }

  /** Arrêt. */
  public void stop() {
    parts.handler.removeCallbacks(this);
  }

  @Override
  public void run() {
    tick++;
    boolean ready = parts.ble.isReady();
    parts.energy.onPoll(ready);
    parts.energy.update();
    boolean guiding;
    boolean waiting;
    synchronized (parts.st) {
      guiding = parts.st.navActive;
      waiting = parts.st.navWaiting;
    }
    parts.autoStop.check(guiding);
    record(ready);
    parts.faults.tick(ready, SystemClock.elapsedRealtime());
    parts.phone.keepScreen(guiding || waiting || MapsBridge.mapsGuiding());
    if (tick % PER_MINUTE == 0) {
      parts.measure.tick(guiding);
    }
    if (tick % PER_MINUTE == BACKUP_TICK) {
      backup();
    }
    if (ready) {
      askBike(guiding);
      parts.guidance.sendIfActive();
    }
    if (parts.energy.mode() == Energy.MODE_FULL) {
      parts.limits.tick();
      parts.danger.tick();
    }
    if (tick % TLS_EVERY == 0) {
      parts.https.checkIps();
    }
    synchronized (parts.st) {
      parts.st.relayIps = HttpsServers.ips();
      parts.limits.fill(parts.st, parts.energy.mode() == Energy.MODE_FULL);
    }
    parts.notifier.update();
    parts.handler.postDelayed(this, PERIOD_MS);
  }

  /** Température, charge et position de la moto (moto connectée et contact mis). */
  private void record(boolean ready) {
    boolean plugged = parts.energy.plugged();
    parts.recorder.tempTick();
    parts.recorder.chargeTick(ready, plugged);
    if (ready && plugged) {
      parts.recorder.ride(parts.guidance.arrivedAt());
    }
  }

  /**
   * Sauvegarde sur la carte SD, puis copie externe (si la version des journaux a changé, ou une
   * fois par jour).
   */
  private void backup() {
    final long jv = parts.recorder.journal().version();
    parts.net.execute(
        new Runnable() {
          @Override
          public void run() {
            BackupStore.auto(parts.context, jv);
            ExternalCopy.auto(parts.context, jv);
          }
        });
  }

  /**
   * État et Live : 5 s alimenté, 60 s sur batterie ou pendant le guidage (ménager la puce Bluetooth
   * de la moto), sauf capture des octets inconnus en cours (5 s alimenté, guidage compris, 0.9.31).
   * Mode de conduite toutes les 5 min hors guidage ; charge max moto à l'arrêt.
   */
  private void askBike(boolean guiding) {
    boolean fast = !guiding || parts.recorder.captureOn();
    int every = parts.energy.mode() == Energy.MODE_FULL && fast ? 1 : PER_MINUTE;
    if (tick % every == 0) {
      parts.ble.send(Proto.request(Proto.T_STATUS), "Status");
      parts.ble.send(Proto.request(Proto.T_LIVE), "LiveData");
    }
    if (!guiding && tick % MODES_EVERY == 0) {
      parts.ble.send(Proto.request(Proto.T_MODES), "ModeConfig");
      if (stopped(parts.st)) {
        parts.ble.send(Proto.request(Proto.T_CHARGE_TARGET), "ChargeTarget");
      }
    }
  }

  /** Moto à l'arrêt (vitesse 0) : seul moment où la charge max peut changer (béquille). */
  public static boolean stopped(BikeState st) {
    synchronized (st) {
      return st.speedKmh < 1;
    }
  }
}
