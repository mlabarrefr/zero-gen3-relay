package com.zerogen3.relay.service;

import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import java.util.Locale;

/**
 * Mesure des envois de guidage (case cochée) : résumé chaque minute, compteurs pour l'écran GPS.
 */
public final class NavMeasure {
  private final BikeState st;
  private final ZeroBle ble;
  private final Guidance guidance;
  private final Logger log;
  private int frames;
  private int bytes;
  private int credits;
  private int replies;
  private int noCredit;

  /** Crée la mesure. */
  public NavMeasure(BikeState st, ZeroBle ble, Guidance guidance, Logger log) {
    this.st = st;
    this.ble = ble;
    this.guidance = guidance;
    this.log = log;
  }

  /** Appelé chaque minute. */
  public void tick(boolean guiding) {
    int f = ble.statNavFrames;
    int b = ble.statNavBytes;
    int c = ble.statCredits;
    int rp = ble.statNavReplies;
    int nc = ble.statNavNoCredit;
    boolean on = guidance.measure();
    ble.measure = on;
    int[] sent = guidance.takeCounts();
    String gps = guidance.gpsLine();
    if (on && guiding && gps != null) {
      log.log(gps);
    }
    if (on && guiding) {
      log.log(line(f - frames, sent, b - bytes, c - credits, rp - replies, nc - noCredit));
    }
    synchronized (st) {
      st.mFramesMin = f - frames;
      st.mBytesMin = b - bytes;
      st.mCreditsMin = c - credits;
      st.mRepliesMin = rp - replies;
      st.mFramesTotal = f;
      st.measure = on;
      st.keepaliveSec = guidance.keepaliveSec();
    }
    frames = f;
    bytes = b;
    credits = c;
    replies = rp;
    noCredit = nc;
  }

  private static String line(int count, int[] sent, int size, int... back) {
    return String.format(
        Locale.FRANCE,
        I18n.t(
            "Mesure guidage (1 min) : %d trames (%d changements, %d maintiens), %d octets,"
                + " %d crédits rendus, %d réponses, %d sans crédit",
            "Guidance measurement (1 min): %d frames (%d changes, %d repeats), %d bytes,"
                + " %d credits returned, %d replies, %d without credit"),
        count,
        sent[0],
        sent[1],
        size,
        back[0],
        back[1],
        back[2]);
  }
}
