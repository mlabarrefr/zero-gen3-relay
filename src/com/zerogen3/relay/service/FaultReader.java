package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import android.os.Handler;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.FaultCodes;
import com.zerogen3.relay.model.Hex;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import java.util.Arrays;

/**
 * Lecture des codes défaut (0.11.12), seulement à la demande de la page : trame 12 vide, 3 essais
 * au plus. Rien n'est écrit ni effacé sur la moto. La dernière lecture est gardée.
 */
public final class FaultReader {
  static final int TRIES = 3;
  static final long TRY_MS = 2600;
  static final int LOG_BYTES = 40;
  static final String WAIT = "wait";
  static final String MUTE = "mute";
  static final String BAD = "bad";

  /** Liaison avec la moto. */
  public interface Link {
    /** Moto connectée et prête. */
    boolean ready();

    /** Envoie une demande de lecture (trame sans corps). */
    void read(byte[] frame);
  }

  private final SharedPreferences prefs;
  private final Handler handler;
  private final Link link;
  private final Logger log;
  private String phase = "";
  private int tries;

  private final Runnable step =
      new Runnable() {
        @Override
        public void run() {
          attempt();
        }
      };

  /** Lecteur, sans rien demander à la moto. */
  public FaultReader(SharedPreferences prefs, Handler shared, Link link, Logger log) {
    this.prefs = prefs;
    this.handler = new Handler(shared.getLooper());
    this.link = link;
    this.log = log;
  }

  /** Lecture par la liaison Bluetooth du relais. */
  public static Link over(final ZeroBle ble) {
    return new Link() {
      @Override
      public boolean ready() {
        return ble.isReady();
      }

      @Override
      public void read(byte[] frame) {
        ble.send(frame, "Faults");
      }
    };
  }

  /** Demande une lecture ; faux si la moto n'est pas connectée. */
  public synchronized boolean ask() {
    if (!link.ready()) {
      return false;
    }
    if (!WAIT.equals(phase)) {
      phase = WAIT;
      tries = 0;
      handler.post(step);
    }
    return true;
  }

  private synchronized void attempt() {
    if (!WAIT.equals(phase)) {
      return;
    }
    if (tries == TRIES) {
      phase = MUTE;
      log.log(
          I18n.t(
                  "Codes défaut : pas de réponse de la moto (",
                  "Fault codes: no answer from the bike (")
              + TRIES
              + I18n.t(" essais)", " tries)"));
      return;
    }
    tries++;
    link.read(Proto.request(Proto.T_FAULTS));
    handler.postDelayed(step, TRY_MS);
  }

  /** Trame reçue : réponse aux codes défaut, sinon ignorée. */
  public synchronized void frame(Proto.Frame f) {
    if (f.type != Proto.T_FAULTS) {
      return;
    }
    handler.removeCallbacks(step);
    String codes = FaultCodes.parse(f.payload);
    int n = Math.min(LOG_BYTES, f.payload.length);
    String raw =
        " ("
            + f.payload.length
            + I18n.t(" octets : ", " bytes: ")
            + Hex.of(Arrays.copyOf(f.payload, n))
            + ")";
    if (codes == null) {
      phase = BAD;
      log.log(
          I18n.t("Codes défaut : réponse non comprise", "Fault codes: reply not understood") + raw);
      return;
    }
    phase = "";
    prefs.edit().putString("fltCodes", codes).putLong("fltAt", System.currentTimeMillis()).apply();
    log.log(
        I18n.t("Codes défaut : ", "Fault codes: ")
            + (codes.isEmpty() ? I18n.t("aucun", "none") : codes)
            + raw);
  }

  /** État pour la page : phase, dernière lecture (0 si jamais), codes, moto connectée. */
  public synchronized String json() {
    return "{\"phase\":\""
        + phase
        + "\",\"at\":"
        + prefs.getLong("fltAt", 0)
        + ",\"codes\":["
        + prefs.getString("fltCodes", "")
        + "],\"connected\":"
        + link.ready()
        + "}";
  }
}
