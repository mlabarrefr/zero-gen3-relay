package com.zerogen3.relay.service;

import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.LimitZone;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Zones hors ligne de limites de vitesse (0.9.33) : une zone par subdivision administrative (code
 * ISO 3166-2, « FR-33 »), téléchargée par le relais auprès d'Overpass, gardée dans un fichier
 * compact. La limite est cherchée d'abord dans les zones, Overpass en secours.
 */
public final class LimitZones {
  /** Nom de la source dans le journal et sur la page. */
  public static final String SOURCE = "zone hors ligne";

  static final int READ_MS = 300000;
  static final int MAX_TRIES = 3;
  static final long RETRY_MIN = 30;

  /** Relais alimenté (nouvel essai automatique seulement dans ce cas). */
  public interface Powered {
    /** Relais en plein régime. */
    boolean on();
  }

  /** Téléchargement en cours ou en échec. */
  static final class Job {
    final String name;
    String state = "attente";
    String msg = "";
    int tries;

    Job(String name) {
      this.name = name;
    }
  }

  private final ZoneFiles files;
  private final Logger log;
  private final Powered powered;
  private final Map<String, LimitZone> zones = new TreeMap<String, LimitZone>();
  private final Map<String, Job> jobs = new LinkedHashMap<String, Job>();
  private final ScheduledExecutorService work = Executors.newSingleThreadScheduledExecutor();
  private final GeofabrikZones gf;

  /** Zones rangées dans dir. */
  public LimitZones(File dir, Logger log, Powered powered) {
    this.files = new ZoneFiles(dir, log);
    this.log = log;
    this.powered = powered;
    this.gf =
        new GeofabrikZones(
            dir,
            log,
            powered,
            new GeofabrikZones.Install() {
              @Override
              public long install(LimitZone z) throws IOException {
                long size = files.save(z);
                keep(z);
                return size;
              }
            });
  }

  /** Zones Geofabrik (0.9.37). */
  public GeofabrikZones geofabrik() {
    return gf;
  }

  /** Code de zone valable (Overpass « FR-33 » ou Geofabrik « GF-AQUITAINE »). */
  static boolean validZone(String code) {
    return ZoneAreas.validCode(code) || GfNames.validCode(code);
  }

  /** Charge les zones enregistrées (en arrière-plan). */
  public void start() {
    work.execute(
        new Runnable() {
          @Override
          public void run() {
            readZones();
          }
        });
  }

  void readZones() {
    int ways = 0;
    for (LimitZone z : files.readAll()) {
      keep(z);
      ways += z.ways();
    }
    if (ways > 0) {
      log.log(
          I18n.t("Limites hors ligne : ", "Offline limits: ")
              + count()
              + " zone(s), "
              + ways
              + I18n.t(" tronçons", " segments"));
    }
  }

  private synchronized void keep(LimitZone z) {
    zones.put(z.code, z);
  }

  private synchronized int count() {
    return zones.size();
  }

  private synchronized List<LimitZone> all() {
    return new ArrayList<LimitZone>(zones.values());
  }

  /** Limite à cette position dans les zones chargées (km/h), 0 si aucune. */
  public int lookup(double lat, double lon) {
    for (LimitZone z : all()) {
      int v = z.lookup(lat, lon);
      if (v > 0) {
        return v;
      }
    }
    return 0;
  }

  /** Source des limites : zones d'abord, Overpass en secours. */
  public SpeedLimits.Source source() {
    return new SpeedLimits.Source() {
      @Override
      public SpeedLimitFetcher.Result fetch(double lat, double lon) throws Exception {
        int v = lookup(lat, lon);
        if (v > 0) {
          return new SpeedLimitFetcher.Result(v, SOURCE, "", SOURCE, 1);
        }
        return SpeedLimitFetcher.fetch(lat, lon);
      }
    };
  }

  /** Zones proposées autour de la position (JSON pour la page). */
  public String near(double lat, double lon) throws Exception {
    return ZoneAreas.near(lat, lon, codes());
  }

  private synchronized java.util.Set<String> codes() {
    return new java.util.HashSet<String>(zones.keySet());
  }

  // ---------- Téléchargement, suppression ----------

  /** Met la zone en file de téléchargement (une à la fois) ; message pour la page. */
  public synchronized String want(final String code, String name) {
    if (!ZoneAreas.validCode(code)) {
      return I18n.t("code de zone non valable", "invalid zone code");
    }
    Job j = jobs.get(code);
    if (j != null && !"échec".equals(j.state)) {
      return name + I18n.t(" : déjà en cours", ": already in progress");
    }
    jobs.put(code, new Job(name == null || name.isEmpty() ? code : name));
    work.execute(
        new Runnable() {
          @Override
          public void run() {
            download(code);
          }
        });
    return name + I18n.t(" : téléchargement demandé", ": download requested");
  }

  private synchronized Job job(String code) {
    return jobs.get(code);
  }

  void download(String code) {
    Job j = job(code);
    if (j == null) {
      return;
    }
    long t0 = System.currentTimeMillis();
    File tmp = null;
    try {
      state(j, "téléchargement", "");
      tmp = files.response(code);
      final Overpass.Reply r = Overpass.download(ZoneAreas.zoneQuery(code), tmp, READ_MS);
      state(j, "lecture", "");
      LimitZone z;
      try (InputStreamReader in =
          new InputStreamReader(new FileInputStream(tmp), StandardCharsets.UTF_8)) {
        z = LimitZone.fromOverpass(in, code, j.name, System.currentTimeMillis());
      }
      long size = files.save(z);
      keep(z);
      done(code);
      log.log(doneLine(z, size, t0, r.server));
    } catch (Exception e) {
      failed(code, j, e.getMessage());
    } finally {
      files.clean(tmp);
    }
  }

  static String doneLine(LimitZone z, long size, long t0, String server) {
    return "Zone "
        + z.name
        + " ("
        + z.code
        + I18n.t(") : ", "): ")
        + z.ways()
        + I18n.t(" tronçons, ", " segments, ")
        + ZoneFiles.mb(size)
        + ", "
        + (System.currentTimeMillis() - t0) / 1000
        + " s ("
        + server
        + ")";
  }

  private synchronized void state(Job j, String s, String m) {
    j.state = s;
    j.msg = m;
  }

  private synchronized void done(String code) {
    jobs.remove(code);
  }

  private void failed(final String code, Job j, String why) {
    int tries;
    synchronized (this) {
      j.tries++;
      tries = j.tries;
      j.state = "échec";
      j.msg = String.valueOf(why);
    }
    boolean again = tries < MAX_TRIES;
    log.log(
        "Zone "
            + j.name
            + " ("
            + code
            + I18n.t(") : échec : ", "): failed: ")
            + why
            + (again
                ? I18n.t(" (nouvel essai dans ", " (trying again in ") + RETRY_MIN + " min)"
                : ""));
    if (again) {
      work.schedule(
          new Runnable() {
            @Override
            public void run() {
              retry(code);
            }
          },
          RETRY_MIN,
          TimeUnit.MINUTES);
    }
  }

  /** Nouvel essai automatique : seulement relais alimenté, sinon 30 min plus tard. */
  void retry(final String code) {
    Job j = job(code);
    if (j == null || !"échec".equals(j.state)) {
      return;
    }
    if (powered.on()) {
      download(code);
      return;
    }
    work.schedule(
        new Runnable() {
          @Override
          public void run() {
            retry(code);
          }
        },
        RETRY_MIN,
        TimeUnit.MINUTES);
  }

  /** Supprime une zone (fichier et données) ; message pour la page. */
  public String drop(String code) {
    if (!validZone(code)) {
      return I18n.t("code de zone non valable", "invalid zone code");
    }
    String name;
    synchronized (this) {
      LimitZone z = zones.remove(code);
      jobs.remove(code);
      name = z == null ? code : z.name;
    }
    if (!files.delete(code)) {
      return name + I18n.t(" : fichier non supprimé", ": file not deleted");
    }
    log.log("Zone " + name + " (" + code + I18n.t(") supprimée", ") deleted"));
    return name + I18n.t(" : supprimée", ": deleted");
  }

  /** Zones et téléchargements, pour la page. */
  public String json() {
    StringBuilder b = new StringBuilder("{\"zones\":[");
    String sep = "";
    for (LimitZone z : all()) {
      b.append(sep).append("{\"code\":").append(BikeState.q(z.code));
      b.append(",\"name\":").append(BikeState.q(z.name));
      b.append(",\"at\":").append(z.at);
      b.append(",\"ways\":").append(z.ways());
      b.append(",\"kb\":").append(files.kb(z.code)).append('}');
      sep = ",";
    }
    b.append("],\"jobs\":[");
    sep = "";
    for (Map.Entry<String, Job> e : jobsCopy().entrySet()) {
      Job j = e.getValue();
      b.append(sep).append("{\"code\":").append(BikeState.q(e.getKey()));
      b.append(",\"name\":").append(BikeState.q(j.name));
      b.append(",\"state\":").append(BikeState.q(j.state));
      b.append(",\"msg\":").append(BikeState.q(j.msg));
      b.append(",\"tries\":").append(j.tries).append('}');
      sep = ",";
    }
    return b.append("],\"gf\":").append(gf.json()).append('}').toString();
  }

  private synchronized Map<String, Job> jobsCopy() {
    return Collections.unmodifiableMap(new LinkedHashMap<String, Job>(jobs));
  }

  /** Arrêt du service. */
  public void stop() {
    work.shutdownNow();
  }
}
