package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import com.zerogen3.relay.model.SpeedLimit;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** 5 dernières destinations, sur le relais seulement (jamais dans le journal). */
public final class History {
  /** Nombre de destinations gardées. */
  public static final int MAX = 5;

  static final String KEY = "history";
  static final double SAME_PLACE_M = 50;

  private final SharedPreferences prefs;

  /** Historique gardé dans prefs. */
  public History(SharedPreferences prefs) {
    this.prefs = prefs;
  }

  /** Destinations, la plus récente en premier (anciennes listes de 10 ramenées à 5). */
  public synchronized JSONArray list() {
    try {
      JSONArray a = new JSONArray(prefs.getString(KEY, "[]"));
      if (a.length() <= MAX) {
        return a;
      }
      JSONArray out = new JSONArray();
      for (int k = 0; k < MAX; k++) {
        out.put(a.get(k));
      }
      return out;
    } catch (Exception e) {
      return new JSONArray();
    }
  }

  /** Ajoute une destination en tête, sans doublon (même adresse ou à moins de 50 m). */
  public synchronized void add(String label, double lat, double lon) {
    try {
      JSONObject o = new JSONObject();
      o.put("label", label.length() > 0 ? label : String.format(Locale.US, "%.5f, %.5f", lat, lon));
      o.put("lat", lat);
      o.put("lon", lon);
      o.put("t", System.currentTimeMillis());
      JSONArray old = list();
      JSONArray out = new JSONArray();
      out.put(o);
      for (int k = 0; k < old.length() && out.length() < MAX; k++) {
        JSONObject x = old.getJSONObject(k);
        if (!same(x, o.getString("label"), lat, lon)) {
          out.put(x);
        }
      }
      prefs.edit().putString(KEY, out.toString()).apply();
    } catch (Exception ignored) {
      // historique illisible : la destination n'est pas gardée
    }
  }

  private static boolean same(JSONObject x, String label, double lat, double lon) {
    return x.optString("label").equals(label)
        || SpeedLimit.dist(lat, lon, x.optDouble("lat"), x.optDouble("lon")) < SAME_PLACE_M;
  }

  /** Supprime tout (all) ou la destination d'indice index ; renvoie la liste restante. */
  public synchronized JSONArray delete(boolean all, int index) {
    if (all) {
      prefs.edit().putString(KEY, "[]").apply();
      return new JSONArray();
    }
    JSONArray old = list();
    JSONArray out = new JSONArray();
    for (int k = 0; k < old.length(); k++) {
      if (k != index) {
        out.put(old.opt(k));
      }
    }
    prefs.edit().putString(KEY, out.toString()).apply();
    return out;
  }
}
