package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.SystemClock;
import com.zerogen3.relay.MapsDecoder;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Danger;
import com.zerogen3.relay.model.Geo;
import com.zerogen3.relay.model.GuideRun;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.model.Parking;
import com.zerogen3.relay.model.SpeedLimit;
import com.zerogen3.relay.ui.I18n;
import java.util.Arrays;

/**
 * Guidage en cours (lu dans les notifications Google Maps) et envoi au tableau de bord : seulement
 * si l'affichage change (1 s au moins entre deux trames), sinon maintien toutes les 5, 8 ou 10 s.
 * Arrivée (0.9.31) : pictogramme 44 « Vous êtes arrivé » pendant 30 s, puis plus de trame jusqu'à
 * la fin du guidage Maps ou une nouvelle destination. Vitesse GPS facultative à côté de la limite.
 */
public final class Guidance {
  static final long MIN_GAP_MS = 1000;
  static final int DEFAULT_KEEP = 8;

  /** Nouvel examen (arrivée, vitesse GPS) toutes les 2 s pendant le guidage. */
  static final long POLL_MS = 2000;

  /** Arrivée : à 50 m ou moins de la destination. */
  static final int ARRIVAL_M = 50;

  /** Position GPS gardée pour l'arrivée : précise à 25 m, de moins de 5 s. */
  static final float FIX_ACC_M = 25;

  static final long FIX_AGE_MS = 5000;
  static final long ARRIVAL_SHOW_MS = 30000;
  static final int PICTO_ARRIVAL = 44;

  private final BikeState st;
  private final SharedPreferences prefs;
  private final Handler handler;
  private final ZeroBle ble;
  private final Logger log;
  private DangerZones danger;
  private MapsDecoder.Result nav;
  private long etaMillis;
  private byte[] lastKey;
  private long lastAt;
  private int changedFrames;
  private int keptFrames;
  private final PhoneLocation location;
  private boolean hasDest;
  private double destLat;
  private double destLon;
  private boolean arrived;
  private long arrivalUntil;
  private byte[] arrivalPayload;
  private String arrivalText;
  private int gpsShown = -1;
  private long gpsAt = -POLL_MS;

  private final Runnable kick =
      new Runnable() {
        @Override
        public void run() {
          sendIfActive();
        }
      };

  /** Crée le guidage (inactif) ; location : position du téléphone (arrivée, vitesse GPS). */
  public Guidance(
      BikeState st,
      SharedPreferences prefs,
      Handler handler,
      ZeroBle ble,
      Logger log,
      PhoneLocation location) {
    this.location = location;
    this.st = st;
    this.prefs = prefs;
    this.handler = handler;
    this.ble = ble;
    this.log = log;
  }

  private final GuideRun run = new GuideRun();

  /** Fin d'un trajet guidé : durées enregistrées et notées dans le journal du relais. */
  private void runEnd(boolean ok) {
    String l;
    synchronized (st) {
      l = run.end(System.currentTimeMillis(), ok);
    }
    if (l == null) {
      return;
    }
    com.zerogen3.relay.RelayService svc = com.zerogen3.relay.RelayService.instance;
    if (svc != null) {
      svc.recorder().journal().addGuided(l);
    }
    String[] p = l.split("\\|");
    log.log(
        I18n.t("Trajet guidé : ", "Guided trip: ")
            + p[1]
            + I18n.t(" min prévues par Maps, ", " min forecast by Maps, ")
            + p[3]
            + I18n.t(" min réelles, ", " min actual, ")
            + p[2]
            + " km"
            + (ok ? "" : I18n.t(" (arrivée non détectée)", " (arrival not detected)")));
  }

  /** Zones de danger (alerte en fin de texte). */
  public void setDanger(DangerZones danger) {
    this.danger = danger;
  }

  /** Destination envoyée par l'iPhone : arrivée détectée par le GPS du relais. */
  public void setDestination(double lat, double lon) {
    runEnd(false); // nouvelle destination : le trajet guidé précédent s'arrête là
    synchronized (st) {
      destLat = lat;
      destLon = lon;
      hasDest = true;
      arrived = false;
    }
  }

  /** Destination du guidage si l'arrivée est détectée, sinon null (0.11.16). */
  public Parking.Spot arrivedAt() {
    synchronized (st) {
      return arrived && hasDest ? new Parking.Spot(destLat, destLon, 0) : null;
    }
  }

  /** Vitesse GPS affichée à côté de la limite (décochée par défaut). */
  public boolean speedOnDash() {
    return prefs.getBoolean("speedOnDash", false);
  }

  /** Limite de vitesse affichée sur le tableau de bord. */
  public boolean limitOnDash() {
    return prefs.getBoolean("limitOnDash", true);
  }

  /** Maintien du guidage : 5, 8 ou 10 s. */
  public int keepaliveSec() {
    int k = prefs.getInt("navKeepalive", DEFAULT_KEEP);
    return k == 5 || k == 10 ? k : DEFAULT_KEEP;
  }

  /** Mesure des envois activée. */
  public boolean measure() {
    return prefs.getBoolean("navMeasure", false);
  }

  /** Nouvelle notification Maps lue : guidage actif, envoi aussitôt. */
  public void onUpdate(MapsDecoder.Result r) {
    synchronized (st) {
      nav = r;
      etaMillis = System.currentTimeMillis() + r.etaMin * 60000L;
      run.begin(System.currentTimeMillis(), r.etaMin, r.destM);
      st.navActive = true;
      st.navSource = "Google Maps";
      st.navNext = r.next;
      st.navManeuver = r.maneuver;
      st.navDistM = r.distM;
      st.navDestM = r.destM;
      st.navEtaMin = r.etaMin;
      if (st.navWaiting) {
        st.navWaiting = false;
        log.log(
            I18n.t("Guidage : détecté (", "Guidance: detected (")
                + r.etaMin
                + " min, "
                + r.destM
                + " m)");
      }
    }
    ble.setFast(true);
    handler.post(kick);
  }

  /** Notification de guidage Maps disparue. */
  public void onEnded() {
    synchronized (st) {
      if ("Google Maps".equals(st.navSource)) {
        nav = null;
        st.navActive = false;
        hasDest = false;
      }
    }
    runEnd(false);
    ble.setFast(false);
    log.log(I18n.t("Guidage Google Maps terminé", "Google Maps guidance over"));
  }

  /** Oublie le guidage en cours (sans toucher au reste de l'état). */
  public void drop() {
    synchronized (st) {
      nav = null;
      st.navActive = false;
    }
  }

  /** Arrêt demandé : plus rien sur la moto, plus d'attente de Maps. */
  public void stop() {
    synchronized (st) {
      nav = null;
      st.navActive = false;
      st.navWaiting = false;
      hasDest = false;
      arrived = false;
    }
    runEnd(false);
    ble.setFast(false);
  }

  /** Liaison rétablie : la prochaine trame part aussitôt. */
  public void linkUp() {
    lastKey = null;
    lastAt = 0;
    handler.post(kick);
  }

  /** Langue ou unité changée : texte renvoyé. */
  public void displayChanged() {
    handler.post(kick);
  }

  /** Trames envoyées depuis le dernier appel : {changements, maintiens}, compteurs remis à zéro. */
  public int[] takeCounts() {
    int[] c = {changedFrames, keptFrames};
    changedFrames = 0;
    keptFrames = 0;
    return c;
  }

  /** Envoie la trame de guidage si elle a changé ou si le maintien est dû. */
  public void sendIfActive() {
    long now = SystemClock.elapsedRealtime();
    MapsDecoder.Result r;
    long eta;
    int lim;
    boolean done;
    synchronized (st) {
      r = nav;
      eta = etaMillis;
      lim = !limitOnDash() ? 0 : st.speedLimit > 0 ? st.speedLimit : SpeedLimit.UNKNOWN;
      done = arrived;
    }
    if (done) {
      showArrival(r, now);
      return;
    }
    if (r == null) {
      idle();
      return;
    }
    String why = arrivalCheck(r);
    if (why != null) {
      arrive(eta, why, now);
      showArrival(r, now);
      return;
    }
    boolean alert = danger != null && danger.inside();
    String text =
        SpeedLimit.layout(
            lim, gpsForDash(now), r.next, alert ? Danger.label(I18n.en) : null, I18n.en, I18n.mph);
    preview(r, text, eta);
    if (ble.isReady()) {
      send(Proto.navPayload(r.maneuver, r.distM, text, "", r.destM, eta), text);
    }
  }

  private void preview(MapsDecoder.Result r, String text, long eta) {
    synchronized (st) { // aperçu pour le simulateur du relais, même sans moto
      st.prevText = text;
      st.prevManeuver = r.maneuver;
      st.prevDistM = r.distM;
      st.prevDestM = r.destM;
      st.prevEta = eta;
      st.prevSent = ble.isReady();
    }
  }

  /**
   * Arrivée : GPS du relais à 50 m ou moins de la destination (position précise) ; sans position
   * précise ou sans destination connue, Maps à 50 m ou moins. Motif pour le journal, ou null.
   */
  String arrivalCheck(MapsDecoder.Result r) {
    GpsFix f = location == null ? null : location.fix();
    boolean ok = f != null && f.precise(System.currentTimeMillis(), FIX_AGE_MS, FIX_ACC_M);
    double la;
    double lo;
    boolean dest;
    synchronized (st) {
      dest = hasDest;
      la = destLat;
      lo = destLon;
    }
    if (dest && ok) {
      long d = Math.round(Geo.dist(f.lat(), f.lon(), la, lo));
      return d <= ARRIVAL_M
          ? "GPS " + d + I18n.t(" m, précision ", " m, accuracy ") + Math.round(f.accuracy()) + " m"
          : null;
    }
    return r.destM > 0 && r.destM <= ARRIVAL_M ? "Maps " + r.destM + " m" : null;
  }

  private void arrive(long eta, String why, long now) {
    String label;
    synchronized (st) {
      arrived = true;
      label = st.navDestLabel;
    }
    arrivalUntil = now + ARRIVAL_SHOW_MS;
    String dest = Proto.dashText(label == null ? "" : label).replace('\n', ' ');
    arrivalText =
        Proto.dashText(
            (I18n.en ? "You have arrived" : "Vous êtes arrivé")
                + (dest.isEmpty() ? "" : "\n" + Proto.fitLine(dest, SpeedLimit.LINE)));
    arrivalPayload = Proto.navPayload(PICTO_ARRIVAL, 0, arrivalText, "", 0, eta);
    log.log(I18n.t("Guidage : arrivée (", "Guidance: arrival (") + why + ")");
    runEnd(true);
  }

  /** Message d'arrivée pendant 30 s, puis plus rien ; Maps terminé : prêt pour un autre guidage. */
  private void showArrival(MapsDecoder.Result r, long now) {
    if (now >= arrivalUntil) {
      idle();
      if (r == null) {
        synchronized (st) {
          arrived = false;
        }
      }
      return;
    }
    synchronized (st) {
      st.prevText = arrivalText;
      st.prevManeuver = PICTO_ARRIVAL;
    }
    if (ble.isReady()) {
      send(arrivalPayload, arrivalText);
    }
    handler.postDelayed(kick, arrivalUntil - now);
  }

  /** Vitesse GPS (km/h, -1 inconnue) mise à jour toutes les 2 s au plus si l'écart dépasse 1. */
  int gpsForDash(long now) {
    if (!speedOnDash()) {
      return SpeedLimit.NO_GPS;
    }
    int v = location == null ? -1 : location.speed().kmh(System.currentTimeMillis());
    boolean changed = (v >= 0) != (gpsShown >= 0) || Math.abs(v - gpsShown) > 1;
    if (changed && now - gpsAt >= POLL_MS) {
      gpsShown = v;
      gpsAt = now;
    }
    return gpsShown;
  }

  /** Résumé des positions reçues, pour la mesure des envois (0.12.3). */
  String gpsLine() {
    return location == null ? null : location.speed().takeLine(System.currentTimeMillis());
  }

  /** Délai avant le prochain examen : 2 s au plus si la vitesse GPS ou l'arrivée sont suivies. */
  private long next(long wait) {
    boolean watch;
    synchronized (st) {
      watch = hasDest;
    }
    return watch || speedOnDash() ? Math.min(wait, POLL_MS) : wait;
  }

  private void idle() {
    handler.removeCallbacks(kick);
    if (lastKey != null) {
      ble.navStopped();
    }
    lastKey = null;
    synchronized (st) {
      st.prevText = null;
    }
  }

  private void send(byte[] payload, String text) {
    // les secondes de l'heure d'arrivée ne comptent pas comme un changement
    byte[] key = Arrays.copyOf(payload, payload.length - 1);
    long now = SystemClock.elapsedRealtime();
    long keep = keepaliveSec() * 1000L;
    boolean changed = lastKey == null || !Arrays.equals(key, lastKey);
    handler.removeCallbacks(kick);
    if (changed && now - lastAt < MIN_GAP_MS) {
      handler.postDelayed(kick, MIN_GAP_MS - (now - lastAt));
      return;
    }
    if (!changed && now - lastAt < keep) {
      handler.postDelayed(kick, next(keep - (now - lastAt)));
      return;
    }
    ble.sendNav(Proto.frame(Proto.T_NAV, payload), keep);
    lastKey = key;
    lastAt = now;
    if (changed) {
      changedFrames++;
    } else {
      keptFrames++;
    }
    handler.postDelayed(kick, next(keep));
    synchronized (st) {
      st.navLastSent = System.currentTimeMillis();
      st.navShown = text;
    }
  }
}
