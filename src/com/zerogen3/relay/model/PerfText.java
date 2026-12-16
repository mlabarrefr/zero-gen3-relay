package com.zerogen3.relay.model;

import java.util.Locale;

/**
 * Textes de la mesure de performance sur le tableau de bord (0.11.0) : deux lignes de 19 caractères
 * au plus, en français ou en anglais ; seuils en km/h ou en mph. Aucun ordre d'accélérer ou de
 * freiner.
 */
public final class PerfText {
  public static final int PICTO_RUN = 1;
  public static final int PICTO_END = 44;
  static final long RESULT_SHOW_NS = 5000000000L;

  private PerfText() {}

  /** Libellés des seuils du départ arrêté : 0-50 et 0-100 (km/h), 0-30 et 0-60 (mph). */
  public static String[] labels(boolean mph) {
    return mph ? new String[] {"0-30", "0-60"} : new String[] {"0-50", "0-100"};
  }

  /** Seuils du départ arrêté en m/s. */
  public static double[] thresholds(boolean mph) {
    return mph
        ? new double[] {30 * 0.44704, 60 * 0.44704}
        : new double[] {50 / 3.6, 100 / 3.6};
  }

  /** Texte à afficher pour l'étape en cours ; waitNs = temps passé depuis la fin de l'essai. */
  public static String text(PerfRun r, boolean en, boolean mph, long waitNs) {
    String[] lab = labels(mph);
    switch (r.phase()) {
      case PerfRun.CALIB:
        return en ? "Stay still 3 s\nCalibrating" : "Restez arrêté 3 s\nCalibrage en cours";
      case PerfRun.READY:
        return (en ? "Standing start\nReady · run " : "Départ arrêté\nPrêt · essai ") + count(r);
      case PerfRun.RUN:
        return running(r, lab, en);
      case PerfRun.WAIT:
        return waiting(r, lab, en, waitNs);
      case PerfRun.END:
        return end(r, lab, en);
      default:
        return "";
    }
  }

  /** Pendant l'essai : seuils atteints, sinon « Mesure en cours ». */
  private static String running(PerfRun r, String[] lab, boolean en) {
    String res = lines(r.current(), lab, en);
    if (!res.isEmpty()) {
      return res;
    }
    return (en ? "Measuring\nRun " : "Mesure en cours\nEssai ") + count(r);
  }

  /** Après l'essai : ses résultats 5 s, puis « Arrêtez-vous pour l'essai suivant ». */
  private static String waiting(PerfRun r, String[] lab, boolean en, long waitNs) {
    String last = lines(r.lastResult(), lab, en);
    if (!last.isEmpty() && waitNs < RESULT_SHOW_NS) {
      return last;
    }
    return (en ? "Stop now\nfor run " : "Arrêtez-vous\npour l'essai ") + count(r);
  }

  /** « 1/3 », ou « 2 » quand la mesure se termine au bout d'une durée. */
  private static String count(PerfRun r) {
    return r.runs() > 0 ? r.run() + "/" + r.runs() : String.valueOf(r.run());
  }

  /** Une ligne par seuil atteint : « 0-50 : 2,6 s » ; "" si aucun. */
  public static String lines(double[] t, String[] lab, boolean en) {
    if (t == null) {
      return "";
    }
    StringBuilder s = new StringBuilder();
    for (int i = 0; i < lab.length; i++) {
      if (!Double.isNaN(t[i])) {
        s.append(s.length() > 0 ? "\n" : "").append(lab[i]).append(" : ").append(sec(t[i], en));
      }
    }
    return s.toString();
  }

  /** Fin : meilleur temps et moyenne du plus grand seuil atteint. */
  private static String end(PerfRun r, String[] lab, boolean en) {
    for (int i = lab.length - 1; i >= 0; i--) {
      if (!Double.isNaN(r.best(i))) {
        return (en ? "Best " : "Meilleur ")
            + lab[i]
            + "\n"
            + sec(r.best(i), en)
            + (en ? " · avg " : " · moy. ")
            + sec(r.mean(i), en);
      }
    }
    return en ? "Measurement over\nno valid run" : "Mesure terminée\naucun essai valide";
  }

  /** Ligne du journal du relais au démarrage : « départ arrêté, 3 essai(s) » ou « 10 min ». */
  public static String startLine(int runs, int minutes, boolean en) {
    String end = runs > 0 ? runs + (en ? " run(s)" : " essai(s)") : minutes + " min";
    return (en ? "Performance: standing start, " : "Performance : départ arrêté, ") + end;
  }

  /** « 2,6 s » (français) ou « 2.6 s » (anglais). */
  public static String sec(double s, boolean en) {
    return String.format(en ? Locale.UK : Locale.FRANCE, "%.1f s", s);
  }
}
