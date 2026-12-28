package com.zerogen3.relay.model;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Trace GPS des trajets (0.11.1, réglage désactivé par défaut) : un fichier par trajet sur le
 * relais ({@code trace-DEBUT.csv} : heure, latitude, longitude, vitesse), exporté en GPX à la
 * demande. Les positions ne sont jamais écrites dans le journal du relais.
 */
public final class TraceStore {
  static final Charset UTF8 = StandardCharsets.UTF_8;
  static final int MAX_POINTS = 20000;

  /** Un point toutes les 10 s (0.12.5), avec 1 s de marge sur le rythme de 5 s des relevés. */
  static final long EVERY_MS = 9000;

  private static final java.util.regex.Pattern NAME =
      java.util.regex.Pattern.compile("trace-\\d+\\.csv");

  private final File dir;
  private long curStart;
  private int curPoints;
  private long lastAt;

  /** Traces rangées dans ce dossier (créé si besoin). */
  public TraceStore(File dir) {
    this.dir = dir;
  }

  private File file(long start) {
    return new File(dir, "trace-" + start + ".csv");
  }

  /**
   * Ajoute une position au trajet commencé à start (ms) ; un point toutes les 10 s, 20 000 au plus.
   */
  public synchronized void add(long start, long at, double lat, double lon, double kmh) {
    if (start != curStart) {
      curStart = start;
      curPoints = 0;
      lastAt = 0;
    }
    if (lastAt > 0 && Math.abs(at - lastAt) < EVERY_MS) {
      return;
    }
    if (curPoints >= MAX_POINTS || (!dir.isDirectory() && !dir.mkdirs())) {
      return;
    }
    String l = String.format(Locale.ROOT, "%d,%.6f,%.6f,%.1f%n", at, lat, lon, kmh);
    try (Writer w = new OutputStreamWriter(new FileOutputStream(file(start), true), UTF8)) {
      w.write(l);
      curPoints++;
      lastAt = at;
    } catch (IOException e) {
      curPoints = MAX_POINTS; // stockage indisponible : on n'insiste pas pour ce trajet
    }
  }

  /** Vrai si le trajet commencé à start a une trace. */
  public synchronized boolean has(long start) {
    return file(start).isFile();
  }

  /** Supprime la trace d'un trajet. */
  public synchronized void delete(long start) {
    File f = file(start);
    if (f.isFile() && !f.delete()) {
      f.deleteOnExit();
    }
  }

  /** Supprime toutes les traces. */
  public synchronized void clear() {
    File[] all = dir.listFiles();
    if (all == null) {
      return;
    }
    for (File f : all) {
      if (NAME.matcher(f.getName()).matches() && !f.delete()) {
        f.deleteOnExit();
      }
    }
  }

  /** Trace du trajet au format GPX 1.1, null s'il n'y en a pas. */
  public synchronized String gpx(long start) {
    File f = file(start);
    if (!f.isFile()) {
      return null;
    }
    SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
    iso.setTimeZone(TimeZone.getTimeZone("UTC"));
    StringBuilder s = new StringBuilder();
    s.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        .append("<gpx version=\"1.1\" creator=\"Zero Gen3 Relay\" ")
        .append("xmlns=\"http://www.topografix.com/GPX/1/1\">\n<trk><name>")
        .append(iso.format(new Date(start)))
        .append("</name><trkseg>\n");
    try (BufferedReader r =
        new BufferedReader(new InputStreamReader(new FileInputStream(f), UTF8))) {
      for (String l = r.readLine(); l != null; l = r.readLine()) {
        point(s, l, iso);
      }
    } catch (IOException e) {
      return null;
    }
    return s.append("</trkseg></trk>\n</gpx>\n").toString();
  }

  private static void point(StringBuilder s, String l, SimpleDateFormat iso) {
    String[] p = l.split(",", -1);
    if (p.length < 3) {
      return;
    }
    try {
      long at = Long.parseLong(p[0]);
      s.append("<trkpt lat=\"")
          .append(p[1])
          .append("\" lon=\"")
          .append(p[2])
          .append("\"><time>")
          .append(iso.format(new Date(at)))
          .append("</time></trkpt>\n");
    } catch (NumberFormatException e) {
      s.append("<!-- ligne illisible -->\n");
    }
  }
}
