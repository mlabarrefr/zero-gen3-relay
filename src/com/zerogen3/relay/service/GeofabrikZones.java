package com.zerogen3.relay.service;

import com.zerogen3.relay.model.LimitZone;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.model.PbfLimits;
import com.zerogen3.relay.model.PbfReader;
import com.zerogen3.relay.ui.I18n;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Zones hors ligne depuis un extrait Geofabrik (0.9.37) : région trouvée dans l'index, fichier
 * .osm.pbf téléchargé par le relais ou envoyé par le téléphone client, puis lu en deux passages. Un
 * seul travail à la fois ; l'ancienne zone reste utilisée jusqu'au bout.
 */
public final class GeofabrikZones {
  static final long MAX_FILE = 4L << 30;
  static final long MIN_FREE = 200L << 20;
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

  /** État pour la page (carte Zones, et état poussé pour la pastille d'accueil, 0.10.2). */
  public String json() {
    return job.json(powered.on());
  }

  /** Refus avant de commencer (déjà occupé), null si possible. */
  public String refusal() {
    return job.busy()
        ? I18n.t("un traitement Geofabrik est déjà en cours", "a Geofabrik job is running")
        : null;
  }

  // ---------- téléchargement par le relais ----------

  /** Lance le téléchargement du lien puis la lecture (en arrière-plan) ; message pour la page. */
  public String download(final String url) {
    if (!GfNames.validUrl(url)) {
      return I18n.t(
          "Échec : lien Geofabrik attendu (https://download.geofabrik.de/…osm.pbf)",
          "Failed: Geofabrik link expected (https://download.geofabrik.de/…osm.pbf)");
    }
    final String stem = GfNames.stem(url);
    String no = refusal();
    if (no != null || !job.begin(DOWNLOAD, stem + ".osm.pbf")) {
      return no != null ? no : I18n.t("déjà en cours", "already running");
    }
    new Thread(
            new Runnable() {
              @Override
              public void run() {
                fetchAndRead(url, stem);
              }
            },
            "geofabrik")
        .start();
    return GfNames.title(stem) + I18n.t(" : téléchargement lancé", ": download started");
  }

  private void fetchAndRead(String url, String stem) {
    File f = new File(dir, "extrait.osm.pbf.tmp");
    long t0 = System.currentTimeMillis();
    try {
      mkdir();
      Http.download(url, f, MAX_FILE, job.transfer(DOWNLOAD));
      log.log(
          I18n.t("Geofabrik : ", "Geofabrik: ")
              + stem
              + I18n.t(" téléchargé (", " downloaded (")
              + ZoneFiles.mb(f.length())
              + ", "
              + (System.currentTimeMillis() - t0) / 1000
              + " s)");
      readFile(f, stem);
    } catch (Exception e) {
      failed(GfNames.title(stem), e);
    } finally {
      clean(f);
    }
  }

  // ---------- fichier envoyé par le téléphone client ----------

  /**
   * Reçoit le fichier (len octets) au fil de l'eau, puis lance la lecture en arrière-plan ; null si
   * accepté, sinon le refus pour la page.
   */
  public String receive(InputStream in, long len, String fileName) {
    String no = check(len);
    String stem = GfNames.stem(fileName);
    if (no != null || !job.begin(RECEIVE, GfNames.title(stem))) {
      return no != null ? no : I18n.t("déjà en cours", "already running");
    }
    File f = new File(dir, "envoi.osm.pbf.tmp");
    try {
      mkdir();
      store(in, len, f);
    } catch (IOException e) {
      clean(f);
      failed(GfNames.title(stem), e);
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

  private void readLater(final File f, final String fallback) {
    new Thread(
            new Runnable() {
              @Override
              public void run() {
                try {
                  readFile(f, fallback);
                } catch (Exception e) {
                  failed(GfNames.title(fallback), e);
                } finally {
                  clean(f);
                }
              }
            },
            "geofabrik")
        .start();
  }

  /** Lit le fichier ; région d'après son en-tête, sinon d'après son nom. */
  private void readFile(File f, String fallback) throws Exception {
    PbfReader.Header h = PbfReader.header(f);
    String id = h.region().isEmpty() ? fallback : h.region();
    read(f, GfNames.code(id), GfNames.title(id));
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
    log.log(
        "Zone "
            + regionName
            + " ("
            + code
            + I18n.t(", Geofabrik) : ", ", Geofabrik): ")
            + z.ways()
            + I18n.t(" tronçons, ", " segments, ")
            + ZoneFiles.mb(bytes)
            + I18n.t(", lecture ", ", read in ")
            + (System.currentTimeMillis() - t0) / 1000
            + " s");
    job.end(regionName + I18n.t(" : zone prête", ": zone ready"), true);
  }

  private void failed(String regionName, Exception e) {
    String why = job.cancelled() ? I18n.t("annulé", "cancelled") : String.valueOf(e.getMessage());
    log.log(
        I18n.t("Geofabrik : ", "Geofabrik: ")
            + regionName
            + I18n.t(" : échec : ", ": failed: ")
            + why);
    job.end(regionName + I18n.t(" : échec : ", ": failed: ") + why, false);
  }

  private void mkdir() throws IOException {
    if (!dir.isDirectory() && !dir.mkdirs()) {
      throw new IOException(I18n.t("dossier des zones non créé", "zones folder not created"));
    }
  }

  private void clean(File f) {
    if (f.exists() && !f.delete()) {
      log.log(
          I18n.t(
                  "Geofabrik : fichier temporaire non supprimé (",
                  "Geofabrik: temporary file not deleted (")
              + f.getName()
              + ")");
    }
  }
}
