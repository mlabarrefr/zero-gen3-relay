package com.zerogen3.relay.service;

import com.zerogen3.relay.model.LimitZone;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Fichiers des zones hors ligne (0.9.33) : un fichier compact « FR-33.zgl » par zone. */
final class ZoneFiles {
  static final String EXT = ".zgl";

  private final File dir;
  private final Logger log;

  ZoneFiles(File dir, Logger log) {
    this.dir = dir;
    this.log = log;
  }

  /** Zones enregistrées (un fichier illisible est signalé au journal et ignoré). */
  List<LimitZone> readAll() {
    List<LimitZone> out = new ArrayList<LimitZone>();
    File[] fs = dir.listFiles();
    for (int i = 0; fs != null && i < fs.length; i++) {
      if (!fs[i].getName().endsWith(EXT)) {
        continue;
      }
      try (InputStream in = new FileInputStream(fs[i])) {
        out.add(LimitZone.read(in));
      } catch (IOException e) {
        log.log(
            I18n.t("Zone hors ligne illisible (", "Offline zone unreadable (")
                + fs[i].getName()
                + I18n.t(") : ", "): ")
                + e.getMessage());
      }
    }
    return out;
  }

  /** Fichier temporaire de la réponse Overpass. */
  File response(String code) throws IOException {
    if (!dir.isDirectory() && !dir.mkdirs()) {
      throw new IOException(I18n.t("dossier des zones non créé", "zones folder not created"));
    }
    return new File(dir, code + ".json.tmp");
  }

  /** Enregistre la zone (remplace l'ancienne en une fois) ; taille du fichier. */
  long save(LimitZone z) throws IOException {
    File part = new File(dir, z.code + EXT + ".tmp");
    try (OutputStream o = new FileOutputStream(part)) {
      z.write(o);
    }
    File dest = file(z.code);
    if (!part.renameTo(dest)) {
      throw new IOException(I18n.t("fichier de zone non enregistré", "zone file not saved"));
    }
    return dest.length();
  }

  /** Supprime le fichier de la zone ; faux si le fichier existe encore. */
  boolean delete(String code) {
    File f = file(code);
    return !f.exists() || f.delete();
  }

  /** Taille du fichier (Ko). */
  long kb(String code) {
    return file(code).length() / 1024;
  }

  /** Supprime un fichier temporaire. */
  void clean(File tmp) {
    if (tmp != null && tmp.exists() && !tmp.delete()) {
      log.log(
          I18n.t("Zone : fichier temporaire non supprimé (", "Zone: temporary file not deleted (")
              + tmp.getName()
              + ")");
    }
  }

  private File file(String code) {
    return new File(dir, code + EXT);
  }

  static String mb(long bytes) {
    return String.format(Locale.FRANCE, "%.1f Mo", bytes / 1048576.0);
  }
}
