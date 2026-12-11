package com.zerogen3.relay.service;

import com.zerogen3.relay.model.SpeedLimit;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Interroge Overpass (OpenStreetMap) pour la limite de la route à une position. À appeler hors du
 * fil principal.
 */
public final class SpeedLimitFetcher {
  static final int READ_MS = 12000;

  private SpeedLimitFetcher() {}

  /** Limite trouvée (km/h, 0 si aucune), serveur qui a répondu, échecs des serveurs précédents. */
  public static final class Result {
    public final int kmh;
    public final String server;
    public final String skipped;
    public final String trace;
    public final int ways;

    /** Résultat (skipped : "" si le premier serveur a répondu). */
    public Result(int kmh, String server, String skipped) {
      this(kmh, server, skipped, server, 0);
    }

    /** Résultat avec le détail des essais et le nombre de voies trouvées (journal détaillé). */
    public Result(int kmh, String server, String skipped, String trace, int ways) {
      this.kmh = kmh;
      this.server = server;
      this.skipped = skipped;
      this.trace = trace;
      this.ways = ways;
    }
  }

  /** Lève une exception si aucun serveur ne répond. */
  public static Result fetch(double lat, double lon) throws Exception {
    Overpass.Reply r = Overpass.post(SpeedLimit.overpassQuery(lat, lon), READ_MS);
    JSONArray els = new JSONObject(r.body).optJSONArray("elements");
    List<SpeedLimit.Way> ways = new ArrayList<SpeedLimit.Way>();
    for (int i = 0; els != null && i < els.length(); i++) {
      JSONObject w = els.getJSONObject(i);
      JSONObject tags = w.optJSONObject("tags");
      JSONArray g = w.optJSONArray("geometry");
      if (tags == null || g == null) {
        continue;
      }
      double[] pts = new double[g.length() * 2];
      for (int k = 0; k < g.length(); k++) {
        pts[2 * k] = g.getJSONObject(k).getDouble("lat");
        pts[2 * k + 1] = g.getJSONObject(k).getDouble("lon");
      }
      ways.add(new SpeedLimit.Way(SpeedLimit.parse(tags.optString("maxspeed")), pts));
    }
    int kmh = SpeedLimit.nearest(ways, lat, lon);
    return new Result(kmh, r.server, r.skipped, r.trace, ways.size());
  }
}
