package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import android.os.Handler;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.FaultCodes;
import com.zerogen3.relay.model.FaultWatch;
import com.zerogen3.relay.model.Hex;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import java.util.Arrays;

/**
 * Lecture des codes défaut (0.11.12), à la demande de la page ou automatique (0.12.3) : trame 12
 * vide, 3 essais au plus. Rien n'est écrit ni effacé sur la moto. La dernière lecture est gardée.
 */
public final class FaultReader {
  static final int TRIES = 3;
  static final long TRY_MS = 2600;
  static final int LOG_BYTES = 40;
  static final String WAIT = "wait";
  static final String MUTE = "mute";
  static final String BAD = "bad";
  static final String K_CODES = "fltCodes";
  static final String K_AT = "fltAt";
  static final String K_SEEN = "fltSeen";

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
  private boolean auto;
  private final FaultWatch watch = new FaultWatch();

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
    auto = false;
    begin();
    return true;
  }

  private void begin() {
    if (!WAIT.equals(phase)) {
      phase = WAIT;
      tries = 0;
      handler.post(step);
    }
  }

  /** Appelée toutes les 5 s : lecture automatique si elle est due (0.12.3). */
  public synchronized void tick(boolean ready, long now) {
    boolean answered = prefs.getLong(K_AT, 0) > 0;
    if (watch.due(ready, answered, now) && !WAIT.equals(phase)) {
      auto = true;
      begin();
    }
  }

  /** Fin sans résultat : message pour une lecture demandée ; automatique, plus d'essai. */
  private void giveUp(String why) {
    phase = auto ? "" : why;
    watch.stop();
  }

  /** Codes jamais consultés, séparés par des virgules (pastille de l'accueil). */
  public String fresh() {
    String codes = prefs.getString(K_CODES, "");
    return FaultWatch.fresh(codes, prefs.getString(K_SEEN, ""));
  }

  /** Liste consultée sur la page : plus de pastille pour ces codes. */
  public void seen() {
    prefs.edit().putString(K_SEEN, prefs.getString(K_CODES, "")).apply();
  }

  private synchronized void attempt() {
    if (!WAIT.equals(phase)) {
      return;
    }
    if (tries == TRIES) {
      giveUp(MUTE);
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
      giveUp(BAD);
      log.log(
          I18n.t("Codes défaut : réponse non comprise", "Fault codes: reply not understood") + raw);
      return;
    }
    phase = "";
    String before = prefs.getString(K_CODES, "");
    prefs
        .edit()
        .putString(K_CODES, codes)
        .putString(K_SEEN, FaultWatch.stillThere(prefs.getString(K_SEEN, ""), codes))
        .putLong(K_AT, System.currentTimeMillis())
        .apply();
    if (auto && codes.equals(before)) {
      return; // rien de nouveau : pas de ligne au journal toutes les 5 min
    }
    log.log(
        I18n.t("Codes défaut : ", "Fault codes: ")
            + (codes.isEmpty() ? I18n.t("aucun", "none") : codes)
            + raw);
  }

  /** État pour la page : phase, dernière lecture (0 si jamais), codes, moto connectée. */
  public synchronized String json() {
    return "{\"phase\":\""
        + (auto && WAIT.equals(phase) ? "" : phase)
        + "\",\"at\":"
        + prefs.getLong(K_AT, 0)
        + ",\"codes\":["
        + prefs.getString(K_CODES, "")
        + "],\"connected\":"
        + link.ready()
        + "}";
  }
}
