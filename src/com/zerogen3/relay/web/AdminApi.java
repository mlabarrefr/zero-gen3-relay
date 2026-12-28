package com.zerogen3.relay.web;

import android.content.SharedPreferences;
import android.os.SystemClock;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Danger;
import com.zerogen3.relay.service.AutoStop;
import com.zerogen3.relay.service.BackupStore;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.service.ExternalCopy;
import com.zerogen3.relay.service.Guidance;
import com.zerogen3.relay.service.Poller;
import com.zerogen3.relay.ui.Bilingual;
import com.zerogen3.relay.ui.I18n;
import java.nio.charset.Charset;
import java.util.Map;

/** Réglages et actions de l'écran Admin : actualiser, libérer, réglages, radars, sauvegarde. */
final class AdminApi {
  static final long REFRESH_GAP_MS = 10000;
  static final int ZONES = 4;
  static final String[] BOOLEANS = {
    "limitOnDash",
    "speedOnDash",
    "limVerbose",
    "avoidTolls",
    "avoidHighways",
    "routeRain",
    "arrBatt",
    "navMeasure",
    "dzOn",
    "dzPn",
    "dzHaz",
    "dzCam",
    "capture",
    "tripsOn",
    "traceOn"
  };
  static final String[] OSM_KEYS = {"dzOn", "dzPn", "dzHaz", "dzCam"};

  private final RelayService svc;
  private long lastRefreshAt;

  AdminApi(RelayService svc) {
    this.svc = svc;
  }

  void register(Router r) {
    r.post(
        "/api/refresh",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            refresh();
            return Json.ok();
          }
        });
    r.post(
        "/api/release",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            svc.userRelease();
            return Json.ok();
          }
        });
    r.post(
        "/api/resume",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            svc.userResume();
            return Json.ok();
          }
        });
    r.post(
        "/api/setting",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            settings(q.params);
            return Json.ok();
          }
        });
    registerRadars(r);
    registerBackup(r);
  }

  /** Un appui toutes les 10 s au plus. */
  private void refresh() {
    long now = SystemClock.elapsedRealtime();
    if (now - lastRefreshAt < REFRESH_GAP_MS) {
      return;
    }
    lastRefreshAt = now;
    ZeroBle ble = svc.ble();
    ble.askState(false);
    if (Poller.stopped(svc.state())) {
      ble.send(Proto.request(Proto.T_CHARGE_TARGET), "ChargeTarget");
    }
  }

  private void settings(Map<String, String> p) {
    SharedPreferences prefs = svc.prefs();
    zoneLengths(prefs, p);
    for (String k : OSM_KEYS) {
      if (p.containsKey(k)) {
        svc.danger().resetOsm();
      }
    }
    logTrips(p);
    if (p.containsKey("capture")) {
      svc.log(
          "1".equals(p.get("capture"))
              ? I18n.t("Capture des octets inconnus : activée", "Unknown bytes capture: on")
              : I18n.t("Capture des octets inconnus : désactivée", "Unknown bytes capture: off"));
    }
    for (String k : BOOLEANS) {
      if (p.containsKey(k)) {
        prefs.edit().putBoolean(k, "1".equals(p.get(k))).apply();
      }
    }
    if (p.containsKey("limVerbose")) {
      svc.setLimVerbose("1".equals(p.get("limVerbose")));
    }
    navSettings(prefs, p);
    if (p.containsKey("autoStopSec")) {
      AutoStop.setDelay(svc, Json.num(p.get("autoStopSec"), 0), svc);
    }
    display(p);
  }

  /**
   * Langue et distance du téléphone associé (0.12.4) : le relais et le tableau de bord suivent. En
   * mode autonome, elles se règlent dans l'appli.
   */
  private void display(Map<String, String> p) {
    if (Checks.MODE_LOCAL.equals(Checks.mode(svc))) {
      return;
    }
    boolean lang = I18n.follow(svc, "lang", p.get("lang"));
    boolean unit = I18n.follow(svc, "unit", p.get("unit"));
    if (lang || unit) {
      svc.log(
          I18n.t(
                  "Langue et distance du téléphone : français, ",
                  "Phone language and distance: English, ")
              + (I18n.mph ? "miles" : "km"));
      svc.displayChanged();
    }
  }

  /** Réglages des trajets (0.11.1) notés dans le journal du relais. */
  private void logTrips(Map<String, String> p) {
    if (p.containsKey("tripsOn")) {
      svc.log(
          I18n.t("Trajets : ", "Trips: ")
              + ("1".equals(p.get("tripsOn"))
                  ? I18n.t("enregistrés", "recorded")
                  : I18n.t("non enregistrés", "not recorded")));
    }
    if (p.containsKey("traceOn")) {
      boolean on = "1".equals(p.get("traceOn"));
      svc.log(
          I18n.t("Trace GPS des trajets : ", "GPS track of trips: ")
              + (on ? I18n.t("activée", "on") : I18n.t("désactivée", "off")));
    }
  }

  private static void zoneLengths(SharedPreferences prefs, Map<String, String> p) {
    for (int i = 0; i < ZONES; i++) {
      if (p.containsKey("dzLen" + i)) {
        int v = Json.num(p.get("dzLen" + i), Danger.DEFAULT_LEN[i]);
        if (allowed(v)) {
          prefs.edit().putInt("dzLen" + i, v).apply();
        }
      }
    }
  }

  private static boolean allowed(int v) {
    for (int c : Danger.LEN_CHOICES) {
      if (c == v) {
        return true;
      }
    }
    return false;
  }

  private void navSettings(SharedPreferences prefs, Map<String, String> p) {
    Guidance g = svc.guidance();
    if (p.containsKey("navKeepalive")) {
      int k = Json.num(p.get("navKeepalive"), 8);
      prefs.edit().putInt("navKeepalive", k == 5 || k == 10 ? k : 8).apply();
      svc.log(
          I18n.t("Maintien du guidage : toutes les ", "Guidance repeated every ")
              + g.keepaliveSec()
              + " s");
    }
    if (p.containsKey("navMeasure")) {
      svc.ble().measure = g.measure();
      svc.log(
          g.measure()
              ? I18n.t("Mesure des envois de guidage : activée", "Guidance sending measurement: on")
              : I18n.t(
                  "Mesure des envois de guidage : désactivée",
                  "Guidance sending measurement: off"));
    }
    BikeState st = svc.state();
    synchronized (st) {
      st.measure = g.measure();
      st.keepaliveSec = g.keepaliveSec();
    }
  }

  private void registerRadars(Router r) {
    r.post(
        "/api/radars/update",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            Bilingual m = svc.radars().update();
            return Json.msg(m.fr, m.en);
          }
        });
    r.post(
        "/api/radars/import",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            String raw = q.params.get("_raw");
            if (raw == null || raw.length() == 0) {
              return Json.error(
                  400,
                  "fichier vide ou trop gros (4 Mo max)",
                  "empty or too large file (4 MB max)");
            }
            Bilingual m = svc.radars().importFile(raw.getBytes(Charset.forName("ISO-8859-1")));
            return Json.msg(m.fr, m.en);
          }
        });
  }

  /** Lecture (GET) : mot de passe et état, fichier chiffré. */
  private void registerBackup(Router r) {
    r.get(
        "/api/backup",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return backupInfo();
          }
        });
    r.get(
        "/api/backup/file",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            try {
              return new WebServer.Resp(200, "application/octet-stream", BackupStore.bytes(svc));
            } catch (Exception e) {
              return Json.error(
                  500, I18n.t("Sauvegarde impossible : ", "Backup failed: ") + e.getMessage());
            }
          }
        });
  }

  private WebServer.Resp backupInfo() {
    SharedPreferences prefs = svc.prefs();
    String err = prefs.getString(BackupStore.K_ERR, "");
    return WebServer.Resp.json(
        200,
        "{\"pw\":"
            + BikeState.q(BackupStore.password(svc))
            + ",\"dir\":"
            + (BackupStore.dir(svc) != null)
            + ",\"at\":"
            + prefs.getLong(BackupStore.K_AT, 0)
            + ",\"file\":"
            + BikeState.q(prefs.getString(BackupStore.K_FILE, ""))
            + ",\"err\":"
            + BikeState.q(err)
            + ",\"ext\":"
            + ExternalCopy.json(svc)
            + "}");
  }
}
