package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import com.zerogen3.relay.model.Danger;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.Bilingual;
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
  private volatile Bilingual message = Bilingual.NONE;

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

  /** Le même en français puis en anglais (0.11.16). */
  public Bilingual messages() {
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
      log.log(
          I18n.t(
              "Zones de danger : aucune donnée radars importée (facultatif)",
              "Danger zones: no speed camera data imported (optional)"));
      return;
    }
    try {
      Danger.Parsed p = Danger.parseRadarCsv(Http.readAll(new FileInputStream(file)));
      points = p.pts;
      log.log(
          I18n.t("Zones de danger : ", "Danger zones: ")
              + p.pts.size()
              + I18n.t(" radars chargés (fichier du ", " speed cameras loaded (file dated ")
              + Dates.fromFr(prefs.getString(K_DATE, "?"))
              + ")"
              + ("old".equals(state())
                  ? I18n.t(
                      " — vérification de plus de 6 mois, à mettre à jour",
                      " — last check more than 6 months ago, update needed")
                  : ""));
    } catch (Exception e) {
      log.log(
          I18n.t(
                  "Zones de danger : fichier radars illisible (",
                  "Danger zones: speed camera file unreadable (")
              + e.getMessage()
              + ")");
    }
  }

  /**
   * Récupère le fichier CSV le plus récent sur data.gouv.fr. Appel bloquant : hors du fil
   * principal.
   */
  public Bilingual update() {
    try {
      JSONObject dataset = new JSONObject(new String(Http.get(API), "UTF-8"));
      String[] latest = latestCsv(dataset.optJSONArray("resources"));
      String fileDate = frenchDate(latest[1]);
      String shown = Dates.fromFr(fileDate);
      if (fileDate.equals(prefs.getString(K_DATE, "")) && points != null) {
        prefs.edit().putLong(K_CHECKED, System.currentTimeMillis()).apply();
        message =
            new Bilingual(
                "Déjà à jour (fichier du " + shown + ", " + points.size() + " radars)",
                "Already up to date (file dated " + shown + ", " + points.size() + " cameras)");
        log.log(
            I18n.t("Zones de danger : vérification faite, ", "Danger zones: checked, ")
                + message());
        return messages();
      }
      byte[] data = Http.get(latest[0]);
      Danger.Parsed p = Danger.parseRadarCsv(data);
      message = store(data, p, fileDate, "data.gouv.fr (" + latest[2] + ")");
    } catch (Exception e) {
      message =
          new Bilingual(
              "Échec de la récupération : "
                  + e.getMessage()
                  + " (internet par le partage de connexion du téléphone client nécessaire ; sinon"
                  + " importer le fichier)",
              "Download failed: "
                  + e.getMessage()
                  + " (internet through the client phone hotspot needed; otherwise import the"
                  + " file)");
      log.log(I18n.t("Zones de danger : ", "Danger zones: ") + message());
    }
    return messages();
  }

  /** Import manuel du CSV envoyé depuis la page. */
  public Bilingual importFile(byte[] data) {
    try {
      Danger.Parsed p = Danger.parseRadarCsv(data);
      String today = new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(new Date());
      message =
          store(
              data,
              p,
              today + I18n.t(" (import)", " (import)"),
              I18n.t("fichier importé", "imported file"));
    } catch (Exception e) {
      message =
          new Bilingual("Fichier refusé : " + e.getMessage(), "File rejected: " + e.getMessage());
      log.log(I18n.t("Zones de danger : ", "Danger zones: ") + message());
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
      throw new Exception(
          I18n.t("aucun fichier CSV dans le jeu de données", "no CSV file in the dataset"));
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
  private Bilingual store(byte[] data, Danger.Parsed p, String fileDate, String src)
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
    Bilingual m =
        new Bilingual(
            n
                + " radars importés (fichier du "
                + shown
                + ")"
                + (p.noVma > 0 ? " ; " + p.noVma + " sans vitesse : longueur selon la route" : ""),
            n
                + " speed cameras imported (file dated "
                + shown
                + ")"
                + (p.noVma > 0 ? "; " + p.noVma + " without speed: length from the road" : ""));
    log.log(I18n.t("Zones de danger : ", "Danger zones: ") + m.own() + " — source " + src);
    return m;
  }
}
