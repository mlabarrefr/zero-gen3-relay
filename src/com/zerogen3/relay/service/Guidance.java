package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.SystemClock;
import com.zerogen3.relay.MapsDecoder;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Danger;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.model.SpeedLimit;
import com.zerogen3.relay.ui.I18n;
import java.util.Arrays;

/**
 * Guidage en cours (lu dans les notifications Google Maps) et envoi au tableau de bord : seulement
 * si l'affichage change (1 s au moins entre deux trames), sinon maintien toutes les 5, 8 ou 10 s.
 */
public final class Guidance {
  static final long MIN_GAP_MS = 1000;
  static final int DEFAULT_KEEP = 8;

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

  private final Runnable kick =
      new Runnable() {
        @Override
        public void run() {
          sendIfActive();
        }
      };

  /** Crée le guidage (inactif). */
  public Guidance(BikeState st, SharedPreferences prefs, Handler handler, ZeroBle ble, Logger log) {
    this.st = st;
    this.prefs = prefs;
    this.handler = handler;
    this.ble = ble;
    this.log = log;
  }

  /** Zones de danger (alerte en fin de texte). */
  public void setDanger(DangerZones danger) {
    this.danger = danger;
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
      st.navActive = true;
      st.navSource = "Google Maps";
      st.navNext = r.next;
      st.navManeuver = r.maneuver;
      st.navDistM = r.distM;
      st.navDestM = r.destM;
      st.navEtaMin = r.etaMin;
      if (st.navWaiting) {
        st.navWaiting = false;
        log.log("Guidage : détecté (" + r.etaMin + " min, " + r.destM + " m)");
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
      }
    }
    ble.setFast(false);
    log.log("Guidage Google Maps terminé");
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
    }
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
    MapsDecoder.Result r;
    long eta;
    int lim;
    synchronized (st) {
      r = nav;
      eta = etaMillis;
      lim = !limitOnDash() ? 0 : st.speedLimit > 0 ? st.speedLimit : SpeedLimit.UNKNOWN;
    }
    if (r == null) {
      idle();
      return;
    }
    boolean alert = danger != null && danger.inside();
    String text =
        SpeedLimit.layout(lim, r.next, alert ? Danger.label(I18n.en) : null, I18n.en, I18n.mph);
    boolean ready = ble.isReady();
    synchronized (st) { // aperçu pour le simulateur du relais, même sans moto
      st.prevText = text;
      st.prevManeuver = r.maneuver;
      st.prevDistM = r.distM;
      st.prevDestM = r.destM;
      st.prevEta = eta;
      st.prevSent = ready;
    }
    if (ready) {
      send(Proto.navPayload(r.maneuver, r.distM, text, "", r.destM, eta), text);
    }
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
      handler.postDelayed(kick, keep - (now - lastAt));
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
    handler.postDelayed(kick, keep);
    synchronized (st) {
      st.navLastSent = System.currentTimeMillis();
      st.navShown = text;
    }
  }
}
