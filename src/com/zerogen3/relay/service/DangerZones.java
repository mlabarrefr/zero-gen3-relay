package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Danger;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.model.SpeedLimit;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import org.json.JSONArray;
import org.json.JSONObject;

/** Zones de danger : radars et points OpenStreetMap, alerte sur le tableau de bord seulement. */
public final class DangerZones {
  static final long OSM_GAP_MS = 60000;
  static final double OSM_MOVE_M = 2000;
  static final int OSM_RADIUS_M = 6000;
  static final int ZONES = 4;

  /** Appelé à l'entrée ou à la sortie d'une zone (renvoi du guidage). */
  public interface Listener {
    /** La zone de danger a changé. */
    void dangerChanged();
  }

  private final SharedPreferences prefs;
  private final BikeState st;
  private final PhoneLocation location;
  private final Radars radars;
  private final ExecutorService net;
  private final Logger log;
  private final Listener listener;
  private volatile List<Danger.Pt> osmPoints;
  private volatile boolean inside;
  private double osmLat;
  private double osmLon;
  private long osmAt;
  private boolean osmFailed;

  /** Crée le suivi des zones. */
  public DangerZones(
      SharedPreferences prefs,
      BikeState st,
      PhoneLocation location,
      Radars radars,
      ExecutorService net,
      Logger log,
      Listener listener) {
    this.prefs = prefs;
    this.st = st;
    this.location = location;
    this.radars = radars;
    this.net = net;
    this.log = log;
    this.listener = listener;
  }

  /** Alerte zones de danger activée. */
  public boolean enabled() {
    return prefs.getBoolean("dzOn", true);
  }

  /** Longueur des zones (m) par catégorie de vitesse. */
  public int[] lengths() {
    int[] l = new int[ZONES];
    for (int i = 0; i < ZONES; i++) {
      l[i] = prefs.getInt("dzLen" + i, Danger.DEFAULT_LEN[i]);
    }
    return l;
  }

  /** Moto dans une zone de danger. */
  public boolean inside() {
    return inside;
  }

  /** Réglage OpenStreetMap changé : nouvelle requête au prochain passage. */
  public void resetOsm() {
    osmAt = 0;
  }

  /**
   * Toutes les 5 s, contact mis : zone de danger ou non, points OpenStreetMap relus tous les 2 km.
   */
  public void tick() {
    boolean now = false;
    if (enabled()) {
      double[] p = location.current(st, System.currentTimeMillis(), true);
      if (p != null) {
        int road;
        synchronized (st) {
          road = st.speedLimit;
        }
        int[] len = lengths();
        now =
            Danger.inZone(radars.points(), p[0], p[1], road, len)
                || Danger.inZone(osmPoints, p[0], p[1], road, len);
        maybeFetchOsm(p[0], p[1]);
      }
    }
    boolean was = inside;
    inside = now;
    synchronized (st) {
      st.inDanger = now;
    }
    if (now != was) {
      log.log(now ? "Entrée dans une zone de danger" : "Sortie de la zone de danger");
      listener.dangerChanged();
    }
  }

  private void maybeFetchOsm(double lat, double lon) {
    final boolean pn = prefs.getBoolean("dzPn", true);
    final boolean hazard = prefs.getBoolean("dzHaz", true);
    final boolean cam = prefs.getBoolean("dzCam", false);
    if (!pn && !hazard && !cam) {
      osmPoints = null;
      return;
    }
    long t = System.currentTimeMillis();
    if (osmAt > 0 && tooSoon(lat, lon, t)) {
      return;
    }
    osmAt = t;
    osmLat = lat;
    osmLon = lon;
    final double qlat = lat;
    final double qlon = lon;
    net.execute(
        new Runnable() {
          @Override
          public void run() {
            fetchOsm(qlat, qlon, pn, hazard, cam);
          }
        });
  }

  private boolean tooSoon(double lat, double lon, long t) {
    if (osmFailed) {
      return t - osmAt < OSM_GAP_MS;
    }
    return t - osmAt < OSM_GAP_MS || SpeedLimit.dist(lat, lon, osmLat, osmLon) < OSM_MOVE_M;
  }

  private void fetchOsm(double lat, double lon, boolean pn, boolean hazard, boolean cam) {
    try {
      String query = Danger.overpassQuery(lat, lon, OSM_RADIUS_M, pn, hazard, cam);
      osmPoints = parse(post(query));
      if (osmFailed) {
        log.log("Zones de danger OpenStreetMap : de nouveau disponibles");
      }
      osmFailed = false;
    } catch (Exception e) {
      if (!osmFailed) {
        log.log(
            "Zones de danger OpenStreetMap indisponibles : "
                + e.getMessage()
                + " (nouvel essai toutes les 60 s)");
      }
      osmFailed = true;
    }
  }

  private static JSONArray post(String query) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(SpeedLimitFetcher.ENDPOINT).openConnection();
    c.setConnectTimeout(8000);
    c.setReadTimeout(20000);
    c.setRequestMethod("POST");
    c.setDoOutput(true);
    c.setRequestProperty("User-Agent", Http.userAgent());
    c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
    try (OutputStream out = c.getOutputStream()) {
      out.write(("data=" + URLEncoder.encode(query, "UTF-8")).getBytes("UTF-8"));
    }
    if (c.getResponseCode() != 200) {
      throw new Exception("Overpass HTTP " + c.getResponseCode());
    }
    JSONArray els =
        new JSONObject(new String(Http.readAll(c.getInputStream()), "UTF-8"))
            .optJSONArray("elements");
    c.disconnect();
    return els;
  }

  private static List<Danger.Pt> parse(JSONArray els) throws Exception {
    List<Danger.Pt> l = new ArrayList<Danger.Pt>();
    for (int i = 0; els != null && i < els.length(); i++) {
      JSONObject e = els.getJSONObject(i);
      if (e.has("lat")) {
        l.add(
            new Danger.Pt(
                e.getDouble("lat"), e.getDouble("lon"), -1, kind(e.optJSONObject("tags"))));
      }
    }
    return l;
  }

  private static int kind(JSONObject tags) {
    if (tags == null) {
      return Danger.K_HAZARD;
    }
    if (tags.has("railway")) {
      return Danger.K_PN;
    }
    return "speed_camera".equals(tags.optString("highway")) ? Danger.K_OSM_CAM : Danger.K_HAZARD;
  }
}
