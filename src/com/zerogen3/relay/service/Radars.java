package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import com.zerogen3.relay.model.Danger;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.model.Translated;
import com.zerogen3.relay.ui.I18n;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Fichier national des radars (data.gouv.fr) : copie locale, mise à jour, import manuel, état. */
public final class Radars {
  /** Données vérifiées il y a plus de 6 mois : à mettre à jour. */
  public static final long OLD_MS = 183L * 24 * 3600 * 1000;

  static final String API =
      "https://www.data.gouv.fr/api/1/datasets/liste-des-radars-fixes-en-france/";
  static final String K_CHECKED = "radarsCheckedAt";
  static final String K_COUNT = "radarsCount";
  static final String K_DATE = "radarsFileDate";

  private final SharedPreferences prefs;
  private final File file;
  private final Logger log;
  private volatile List<Danger.Pt> points;
  private volatile Translated message = Translated.NONE;

  /** Données radars dans file (radars.csv), état dans prefs. */
  public Radars(SharedPreferences prefs, File file, Logger log) {
    this.prefs = prefs;
    this.file = file;
    this.log = log;
  }

  /** Radars chargés (null si jamais importés). */
  public List<Danger.Pt> points() {
    return points;
  }

  /** Nombre de radars chargés. */
  public int count() {
    List<Danger.Pt> p = points;
    return p == null ? 0 : p.size();
  }

  /** Dernier message de mise à jour ou d'import. */
  public String message() {
    return message.own();
  }

  /** Le même dans chaque langue. */
  public Translated messages() {
    return message;
  }

  /** « none » (jamais importées), « old » (vérifiées il y a plus de 6 mois), « ok ». */
  public String state() {
    long at = prefs.getLong(K_CHECKED, 0);
    if (prefs.getInt(K_COUNT, 0) <= 0 || at == 0) {
      return "none";
    }
    return System.currentTimeMillis() - at > OLD_MS ? "old" : "ok";
  }

  /** Date du fichier importé (JJ/MM/AAAA), vide si aucun. */
  public String fileDate() {
    return prefs.getString(K_DATE, "");
  }

  /** Date de la dernière vérification (ms), 0 si aucune. */
  public long checkedAt() {
    return prefs.getLong(K_CHECKED, 0);
  }

  /** Charge la copie locale au démarrage. */
  public void load() {
    if (!file.exists()) {
      log.log(I18n.t("dangerZonesNoSpeed"));
      return;
    }
    try {
      Danger.Parsed p = Danger.parseRadarCsv(Http.readAll(new FileInputStream(file)));
      points = p.pts;
      log.log(
          I18n.t("dangerZones")
              + p.pts.size()
              + I18n.t("speedCamerasLoadedFile")
              + Dates.fromFr(prefs.getString(K_DATE, "?"))
              + ")"
              + ("old".equals(state()) ? I18n.t("lastCheckMoreThan") : ""));
    } catch (Exception e) {
      log.log(I18n.t("dangerZonesSpeedCamera") + e.getMessage() + ")");
    }
  }

  /**
   * Récupère le fichier CSV le plus récent sur data.gouv.fr. Appel bloquant : hors du fil
   * principal.
   */
  public Translated update() {
    try {
      JSONObject dataset = new JSONObject(new String(Http.get(API), "UTF-8"));
      String[] latest = latestCsv(dataset.optJSONArray("resources"));
      String fileDate = frenchDate(latest[1]);
      String shown = Dates.fromFr(fileDate);
      if (fileDate.equals(prefs.getString(K_DATE, "")) && points != null) {
        prefs.edit().putLong(K_CHECKED, System.currentTimeMillis()).apply();
        message = Translated.key("alreadyUpDateFile", shown, points.size());
        log.log(I18n.t("dangerZonesChecked") + message());
        return messages();
      }
      byte[] data = Http.get(latest[0]);
      Danger.Parsed p = Danger.parseRadarCsv(data);
      message = store(data, p, fileDate, "data.gouv.fr (" + latest[2] + ")");
    } catch (Exception e) {
      message = Translated.key("downloadFailedInternetThrough", e.getMessage());
      log.log(I18n.t("dangerZones") + message());
    }
    return messages();
  }

  /** Import manuel du CSV envoyé depuis la page. */
  public Translated importFile(byte[] data) {
    try {
      Danger.Parsed p = Danger.parseRadarCsv(data);
      String today = new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(new Date());
      message = store(data, p, today + I18n.t("import"), I18n.t("importedFile"));
    } catch (Exception e) {
      message = Translated.key("fileRejected", e.getMessage());
      log.log(I18n.t("dangerZones") + message());
    }
    return messages();
  }

  /** Ressource CSV la plus récente : adresse, date, titre. */
  private static String[] latestCsv(JSONArray res) throws Exception {
    String url = null;
    String date = "";
    String title = "";
    for (int i = 0; res != null && i < res.length(); i++) {
      JSONObject r = res.getJSONObject(i);
      String u = r.optString("url");
      String fmt = r.optString("format").toLowerCase(Locale.ROOT);
      if (!fmt.equals("csv") && !u.toLowerCase(Locale.ROOT).endsWith(".csv")) {
        continue;
      }
      String d = r.optString("last_modified", r.optString("created_at", ""));
      if (url == null || d.compareTo(date) > 0) {
        url = u;
        date = d;
        title = r.optString("title");
      }
    }
    if (url == null) {
      throw new Exception(I18n.t("noCsvFileDataset"));
    }
    return new String[] {url, date, title};
  }

  /** AAAA-MM-JJ… → JJ/MM/AAAA (inchangé si trop court). */
  private static String frenchDate(String iso) {
    if (iso.length() < 10) {
      return iso;
    }
    return iso.substring(8, 10) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4);
  }

  /** Enregistre un fichier radars déjà lu : copie locale, préférences, journal. */
  private Translated store(byte[] data, Danger.Parsed p, String fileDate, String src)
      throws IOException {
    try (FileOutputStream out = new FileOutputStream(file)) {
      out.write(data);
    }
    points = p.pts;
    prefs
        .edit()
        .putLong(K_CHECKED, System.currentTimeMillis())
        .putInt(K_COUNT, p.pts.size())
        .putString(K_DATE, fileDate)
        .putString("radarsSrc", src)
        .apply();
    String shown = Dates.fromFr(fileDate);
    int n = p.pts.size();
    Translated m =
        Translated.key(
            p.noVma > 0 ? "speedCamerasImportedFile" : "speedCamerasImportedFileDated",
            n,
            shown,
            p.noVma);
    log.log(I18n.t("dangerZones") + m.own() + " — source " + src);
    return m;
  }
}
