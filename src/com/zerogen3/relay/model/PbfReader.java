package com.zerogen3.relay.model;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Parcours d'un fichier OSM .pbf (extrait Geofabrik, 0.9.37) : en-tête, puis blocs de données
 * décompressés un à un, sans garder le fichier en mémoire. Java pur.
 */
public final class PbfReader {
  static final int BUFFER = 1 << 16;
  static final String SORTED = "Sort.Type_then_ID";
  static final String[] KNOWN = {"OsmSchema-V0.6", "DenseNodes"};

  private PbfReader() {}

  /** Reçoit chaque bloc de données décompressé ; stop() arrête le parcours. */
  interface Blocks {
    /** Bloc « PrimitiveBlock » décompressé. */
    void block(Pb content) throws IOException;

    /** Vrai pour arrêter (fin utile atteinte ou annulation). */
    boolean stop();
  }

  /** En-tête du fichier. */
  public static final class Header {
    final List<String> required = new ArrayList<String>();
    boolean sorted;
    long timestamp;
    String baseUrl = "";

    /** Date des données (ms), 0 si inconnue. */
    public long dataMs() {
      return timestamp * 1000L;
    }

    /**
     * Région Geofabrik d'après l'adresse de mise à jour (« …/france/aquitaine/updates » ou
     * « …/aquitaine-updates » → « aquitaine »), "" si absente.
     */
    public String region() {
      String u = baseUrl.replaceAll("/+$", "");
      if (u.endsWith("/updates")) {
        u = u.substring(0, u.length() - "/updates".length());
      } else if (u.endsWith("-updates")) {
        u = u.substring(0, u.length() - "-updates".length());
      } else {
        return "";
      }
      return u.substring(u.lastIndexOf('/') + 1);
    }
  }

  /** Lit l'en-tête (premier bloc) ; erreur si ce n'est pas un fichier OSM lisible ici. */
  public static Header header(File f) throws IOException {
    try (DataInputStream in = open(f)) {
      PbfBlob b = new PbfBlob();
      if (!b.next(in) || !"OSMHeader".equals(b.type)) {
        throw new IOException("fichier OSM (.osm.pbf) attendu");
      }
      Header h = parseHeader(b.content());
      for (String feature : h.required) {
        if (!known(feature)) {
          throw new IOException("fichier OSM non pris en charge (" + feature + ")");
        }
      }
      return h;
    }
  }

  private static boolean known(String feature) {
    for (String k : KNOWN) {
      if (k.equals(feature)) {
        return true;
      }
    }
    return false;
  }

  /** Parcourt les blocs de données ; progress reçoit les octets du fichier déjà lus. */
  static void each(File f, Blocks cb, Progress progress) throws IOException {
    long read = 0;
    try (DataInputStream in = open(f)) {
      PbfBlob b = new PbfBlob();
      boolean more = !cb.stop() && b.next(in);
      while (more) {
        read += b.size;
        if ("OSMData".equals(b.type)) {
          cb.block(b.content());
        }
        progress.at(read);
        more = !cb.stop() && b.next(in);
      }
    }
  }

  /** Avancement d'un passage (octets du fichier lus). */
  interface Progress {
    /** Octets lus depuis le début du passage. */
    void at(long bytes);
  }

  private static DataInputStream open(File f) throws IOException {
    return new DataInputStream(new BufferedInputStream(new FileInputStream(f), BUFFER));
  }

  private static Header parseHeader(Pb p) {
    Header h = new Header();
    while (p.more()) {
      int t = p.tag();
      int field = t >>> 3;
      if (field == 4) {
        h.required.add(p.text());
      } else if (field == 5) {
        h.sorted |= SORTED.equals(p.text());
      } else if (field == 32) {
        h.timestamp = p.varint();
      } else if (field == 34) {
        h.baseUrl = p.text();
      } else {
        p.skip(t & 7);
      }
    }
    return h;
  }
}
