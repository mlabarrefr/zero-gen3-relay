package com.zerogen3.relay.model;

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
    return mph ? new double[] {30 * 0.44704, 60 * 0.44704} : new double[] {50 / 3.6, 100 / 3.6};
  }

  /** Texte à afficher pour l'étape en cours ; waitNs = temps passé depuis la fin de l'essai. */
  public static String text(PerfRun r, String lang, boolean mph, long waitNs) {
    String[] lab = labels(mph);
    switch (r.phase()) {
      case PerfRun.CALIB:
        return Lang.in(lang, "stayStill3S");
      case PerfRun.READY:
        return Lang.in(lang, "standingStartReadyRun") + count(r);
      case PerfRun.RUN:
        return running(r, lab, lang);
      case PerfRun.WAIT:
        return waiting(r, lab, lang, waitNs);
      case PerfRun.END:
        return end(r, lab, lang);
      default:
        return "";
    }
  }

  /** Pendant l'essai : seuils atteints, sinon « Mesure en cours ». */
  private static String running(PerfRun r, String[] lab, String lang) {
    String res = lines(r.current(), lab, lang);
    if (!res.isEmpty()) {
      return res;
    }
    return Lang.in(lang, "measuringRun") + count(r);
  }

  /** Après l'essai : ses résultats 5 s, puis « Arrêtez-vous pour l'essai suivant ». */
  private static String waiting(PerfRun r, String[] lab, String lang, long waitNs) {
    String last = lines(r.lastResult(), lab, lang);
    if (!last.isEmpty() && waitNs < RESULT_SHOW_NS) {
      return last;
    }
    return Lang.in(lang, "stopNowRun") + count(r);
  }

  /** « 1/3 », ou « 2 » quand la mesure se termine au bout d'une durée. */
  private static String count(PerfRun r) {
    return r.runs() > 0 ? r.run() + "/" + r.runs() : String.valueOf(r.run());
  }

  /** Une ligne par seuil atteint : « 0-50 : 2,6 s » ; "" si aucun. */
  public static String lines(double[] t, String[] lab, String lang) {
    if (t == null) {
      return "";
    }
    StringBuilder s = new StringBuilder();
    for (int i = 0; i < lab.length; i++) {
      if (!Double.isNaN(t[i])) {
        s.append(s.length() > 0 ? "\n" : "")
            .append(lab[i])
            .append(Lang.in(lang, "timeSeparator"))
            .append(sec(t[i], lang));
      }
    }
    return s.toString();
  }

  /** Fin : meilleur temps et moyenne du plus grand seuil atteint. */
  private static String end(PerfRun r, String[] lab, String lang) {
    for (int i = lab.length - 1; i >= 0; i--) {
      if (!Double.isNaN(r.best(i))) {
        return Lang.in(lang, "best")
            + lab[i]
            + "\n"
            + sec(r.best(i), lang)
            + Lang.in(lang, "avg")
            + sec(r.mean(i), lang);
      }
    }
    return Lang.in(lang, "measurementOverNoValid");
  }

  /** Ligne du journal du relais au démarrage : « départ arrêté, 3 essai(s) » ou « 10 min ». */
  public static String startLine(int runs, int minutes, String lang) {
    String end = runs > 0 ? runs + Lang.in(lang, "runS") : minutes + " min";
    return Lang.in(lang, "performanceStandingStart") + end;
  }

  /** « 2,6 s » (français) ou « 2.6 s » (anglais). */
  public static String sec(double s, String lang) {
    return String.format(Lang.locale(lang), "%.1f s", s);
  }
}
