package com.zerogen3.relay.service;

import com.zerogen3.relay.model.SpeedLimit;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Interroge Overpass (OpenStreetMap) pour la limite de la route à une position. À appeler hors du
 * fil principal.
 */
public final class SpeedLimitFetcher {
  public static final String ENDPOINT = "https://overpass-api.de/api/interpreter";

  /**
   * @return limite en km/h, 0 si aucune trouvée ; lève une exception en cas d'erreur réseau.
   */
  public static int fetch(double lat, double lon) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(ENDPOINT).openConnection();
    c.setConnectTimeout(8000);
    c.setReadTimeout(12000);
    c.setRequestMethod("POST");
    c.setDoOutput(true);
    c.setRequestProperty("User-Agent", "ZeroGen3Relay/0.3 (usage personnel)");
    c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
    OutputStream o = c.getOutputStream();
    o.write(
        ("data=" + URLEncoder.encode(SpeedLimit.overpassQuery(lat, lon), "UTF-8"))
            .getBytes("UTF-8"));
    o.close();
    if (c.getResponseCode() != 200) {
      throw new Exception("Overpass HTTP " + c.getResponseCode());
    }
    InputStream in = c.getInputStream();
    ByteArrayOutputStream b = new ByteArrayOutputStream();
    byte[] buf = new byte[8192];
    int n;
    while ((n = in.read(buf)) > 0) {
      b.write(buf, 0, n);
    }
    in.close();
    c.disconnect();
    JSONArray els = new JSONObject(b.toString("UTF-8")).optJSONArray("elements");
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
    return SpeedLimit.nearest(ways, lat, lon);
  }
}
