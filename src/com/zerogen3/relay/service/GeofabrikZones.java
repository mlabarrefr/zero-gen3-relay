package com.zerogen3.relay.service;

import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.GeoIndex;
import com.zerogen3.relay.model.LimitZone;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.model.PbfLimits;
import com.zerogen3.relay.model.PbfReader;
import com.zerogen3.relay.ui.I18n;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Zones hors ligne depuis un extrait Geofabrik (0.9.37) : région trouvée dans l'index, fichier
 * .osm.pbf téléchargé par le relais ou envoyé par le téléphone client, puis lu en deux passages.
 * Un seul travail à la fois ; l'ancienne zone reste utilisée jusqu'au bout.
 */
public final class GeofabrikZones {
  static final long MAX_FILE = 4L << 30;
  static final long MIN_FREE = 200L << 20;
  static final long INDEX_MAX = 256L << 20;
  static final long INDEX_DAYS_MS = 30L * 24 * 3600 * 1000;
  static final int CODE_MAX = 40;
  static final String PREFIX = "GF-";
  static final String INDEX = "index";
  static final String DOWNLOAD = "téléchargement";
  static final String RECEIVE = "réception";
  static final String PASS = "lecture";

  /** Installation d'une zone prête. */
  interface Install {
    /** Enregistre la zone (remplace l'ancienne) ; taille du fichier. */
    long install(LimitZone z) throws IOException;
  }

  private final File dir;
  private final Logger log;
  private final LimitZones.Powered powered;
  private final Install target;
  private final GfJob job = new GfJob();

  GeofabrikZones(File dir, Logger log, LimitZones.Powered powered, Install target) {
    this.dir = dir;
    this.log = log;
    this.powered = powered;
    this.target = target;
  }

  /** Code de zone d'une région Geofabrik (« aquitaine » → « GF-AQUITAINE »). */
  static String code(String id) {
    String c = id.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "-").replaceAll("^-|-$", "");
    c = c.length() > CODE_MAX ? c.substring(0, CODE_MAX) : c;
    return PREFIX + (c.isEmpty() ? "EXTRAIT" : c);
  }

  /** Code de zone Geofabrik valable (fichiers, sauvegarde). */
  static boolean validCode(String c) {
    return c != null && c.matches("^GF-[A-Z0-9-]{1," + CODE_MAX + "}$");
  }

  /** Nom lisible d'un identifiant (« ile-de-france » → « Ile de france »). */
  static String title(String id) {
    String s = id.replace('-', ' ').replace('_', ' ').trim();
    if (s.isEmpty()) {
      return "Extrait OSM";
    }
    return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
  }

  /** Le travail en cours ou rien. */
  boolean busy() {
    return job.busy();
  }

  /** Arrête le travail en cours (téléchargement ou lecture) ; message pour la page. */
  public String cancel() {
    if (!job.busy()) {
      return I18n.t("rien en cours", "nothing running");
    }
    job.cancel();
    return I18n.t("annulation demandée", "cancel requested");
  }

  /** État pour la page. */
  String json() {
    return job.json(powered.on());
  }

  /** Refus avant de commencer (relais sur batterie, déjà occupé), null si possible. */
  public String refusal() {
    if (job.busy()) {
      return I18n.t("un traitement Geofabrik est déjà en cours", "a Geofabrik job is running");
    }
    if (!powered.on()) {
      return I18n.t(
          "relais sur batterie : mettez le contact, puis relancez",
          "relay on battery: switch the ignition on, then retry");
    }
    return null;
  }

  // ---------- région ----------

  /** Région Geofabrik contenant la position (JSON pour la page) ; index gardé 30 jours. */
  public String find(double lat, double lon) throws Exception {
    File idx = new File(dir, "geofabrik-index.json");
    if (!idx.isFile() || System.currentTimeMillis() - idx.lastModified() > INDEX_DAYS_MS) {
      fetchIndex(idx);
    }
    GeoIndex.Region r;
    try (Reader in = new InputStreamReader(new FileInputStream(idx), StandardCharsets.UTF_8)) {
      r = GeoIndex.find(in, lat, lon);
    }
    if (r == null) {
      throw new IOException(I18n.t("aucune région Geofabrik ici", "no Geofabrik region here"));
    }
    long size = Http.size(r.url);
    return "{\"id\":"
        + BikeState.q(r.id)
        + ",\"name\":"
        + BikeState.q(r.name)
        + ",\"url\":"
        + BikeState.q(r.url)
        + ",\"bytes\":"
        + size
        + "}";
  }

  private void fetchIndex(File idx) throws Exception {
    mkdir();
    File part = new File(dir, "geofabrik-index.json.tmp");
    long t0 = System.currentTimeMillis();
    try {
      Http.download(GeoIndex.URL, part, INDEX_MAX, Http.quiet());
      if (!part.renameTo(idx)) {
        throw new IOException("index non enregistré");
      }
      log.log("Geofabrik : index téléchargé (" + ZoneFiles.mb(idx.length()) + ", "
          + (System.currentTimeMillis() - t0) / 1000 + " s)");
    } finally {
      clean(part);
    }
  }

  // ---------- téléchargement par le relais ----------

  /** Lance le téléchargement puis la lecture (en arrière-plan) ; message pour la page. */
  public String download(final String url, final String id, final String regionName) {
    if (!GeoIndex.validUrl(url) || id == null || id.isEmpty()) {
      return I18n.t("adresse Geofabrik non valable", "invalid Geofabrik address");
    }
    String no = refusal();
    if (no != null || !job.begin(DOWNLOAD, regionName)) {
      return no != null ? no : I18n.t("déjà en cours", "already running");
    }
    new Thread(
            new Runnable() {
              @Override
              public void run() {
                fetchAndRead(url, code(id), regionName);
              }
            },
            "geofabrik")
        .start();
    return regionName + I18n.t(" : téléchargement lancé", ": download started");
  }

  private void fetchAndRead(String url, String code, String regionName) {
    File f = new File(dir, "extrait.osm.pbf.tmp");
    long t0 = System.currentTimeMillis();
    try {
      mkdir();
      Http.download(url, f, MAX_FILE, job.transfer(DOWNLOAD));
      log.log("Geofabrik : " + regionName + " téléchargé (" + ZoneFiles.mb(f.length()) + ", "
          + (System.currentTimeMillis() - t0) / 1000 + " s)");
      read(f, code, regionName);
    } catch (Exception e) {
      failed(regionName, e);
    } finally {
      clean(f);
    }
  }

  // ---------- fichier envoyé par le téléphone client ----------

  /**
   * Reçoit le fichier (len octets) au fil de l'eau, puis lance la lecture en arrière-plan ; null
   * si accepté, sinon le refus pour la page.
   */
  public String receive(InputStream in, long len, String fileName) {
    String no = check(len);
    String stem = stem(fileName);
    if (no != null || !job.begin(RECEIVE, title(stem))) {
      return no != null ? no : I18n.t("déjà en cours", "already running");
    }
    File f = new File(dir, "envoi.osm.pbf.tmp");
    try {
      mkdir();
      store(in, len, f);
    } catch (IOException e) {
      clean(f);
      failed(title(stem), e);
      return I18n.t("fichier incomplet : ", "incomplete file: ") + e.getMessage();
    }
    readLater(f, stem);
    return null;
  }

  private String check(long len) {
    String no = refusal();
    if (no == null && (len <= 0 || len > MAX_FILE)) {
      no = I18n.t("taille de fichier non valable", "invalid file size");
    }
    long free = dir.getUsableSpace();
    if (no == null && free > 0 && free < len + MIN_FREE) {
      no = I18n.t("place insuffisante sur le relais", "not enough space on the relay");
    }
    return no;
  }

  private void store(InputStream in, long len, File f) throws IOException {
    long got;
    try (OutputStream o = new BufferedOutputStream(new FileOutputStream(f))) {
      got = Http.copy(in, o, len, len, job.transfer(RECEIVE));
    }
    if (got != len) {
      throw new IOException(got + " / " + len + I18n.t(" octets reçus", " bytes received"));
    }
  }

  /** Nom de région tiré du nom de fichier (« aquitaine-latest.osm.pbf » → « aquitaine »). */
  static String stem(String fileName) {
    String n = fileName == null ? "" : fileName.replaceAll(".*[/\\\\]", "");
    n = n.replaceAll("(?i)(-latest)?(-\\d{6})?\\.osm\\.pbf$", "");
    return n.replaceAll("[^A-Za-z0-9_-]", "");
  }

  private void readLater(final File f, final String fallback) {
    new Thread(
            new Runnable() {
              @Override
              public void run() {
                String regionName = title(fallback);
                try {
                  PbfReader.Header h = PbfReader.header(f);
                  String id = h.region().isEmpty() ? fallback : h.region();
                  regionName = title(id);
                  read(f, code(id), regionName);
                } catch (Exception e) {
                  failed(regionName, e);
                } finally {
                  clean(f);
                }
              }
            },
            "geofabrik")
        .start();
  }

  // ---------- lecture ----------

  private void read(File f, String code, String regionName) throws Exception {
    long t0 = System.currentTimeMillis();
    job.rename(regionName);
    LimitZone z = PbfLimits.read(f, code, regionName, job.steps(PASS, f.length()));
    if (z.ways() == 0) {
      throw new IOException(I18n.t("aucune limite dans ce fichier", "no limit in this file"));
    }
    long bytes = target.install(z);
    log.log("Zone " + regionName + " (" + code + ", Geofabrik) : " + z.ways() + " tronçons, "
        + ZoneFiles.mb(bytes) + ", lecture " + (System.currentTimeMillis() - t0) / 1000 + " s");
    job.end(regionName + I18n.t(" : zone prête", ": zone ready"), true);
  }

  private void failed(String regionName, Exception e) {
    String why = job.cancelled() ? I18n.t("annulé", "cancelled") : String.valueOf(e.getMessage());
    log.log("Geofabrik : " + regionName + " : échec : " + why);
    job.end(regionName + I18n.t(" : échec : ", ": failed: ") + why, false);
  }

  private void mkdir() throws IOException {
    if (!dir.isDirectory() && !dir.mkdirs()) {
      throw new IOException("dossier des zones non créé");
    }
  }

  private void clean(File f) {
    if (f.exists() && !f.delete()) {
      log.log("Geofabrik : fichier temporaire non supprimé (" + f.getName() + ")");
    }
  }
}
