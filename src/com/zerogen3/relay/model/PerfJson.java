package com.zerogen3.relay.model;

import java.util.List;
import java.util.Locale;

/** État de la mesure de performance pour la page (0.11.0) : objet JSON du champ « perf ». */
public final class PerfJson {
  private static final String[] PHASES = {"off", "calib", "ready", "run", "wait", "end"};

  private PerfJson() {}

  /** Étape, essai, résultats (temps par seuil, vitesse max m/s, G max) et texte affiché. */
  public static String of(PerfRun r, String type, boolean mph, String dash) {
    StringBuilder s = new StringBuilder("{");
    BikeState.kv(s, "on", true);
    BikeState.kv(s, "phase", PHASES[r.phase()]);
    BikeState.kv(s, "type", type);
    BikeState.kv(s, "run", r.run());
    BikeState.kv(s, "runs", r.runs());
    BikeState.kv(s, "unit", mph ? "mph" : "kmh");
    BikeState.kv(s, "dash", dash);
    s.append("\"cur\":").append(nums(r.current())).append(",\"res\":[");
    List<double[]> res = r.results();
    for (int i = 0; i < res.size(); i++) {
      s.append(i > 0 ? "," : "").append(nums(res.get(i)));
    }
    return s.append("]}").toString();
  }

  private static String nums(double... v) {
    if (v == null) {
      return "null";
    }
    StringBuilder s = new StringBuilder("[");
    for (int i = 0; i < v.length; i++) {
      s.append(i > 0 ? "," : "");
      s.append(Double.isNaN(v[i]) ? "null" : String.format(Locale.ROOT, "%.3f", v[i]));
    }
    return s.append(']').toString();
  }
}
