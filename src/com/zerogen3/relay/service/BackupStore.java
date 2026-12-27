package com.zerogen3.relay.service;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Backup;
import com.zerogen3.relay.ui.I18n;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * Sauvegarde de la configuration sur Android : contenu (préférences + fichiers), dossier choisi sur
 * la carte SD (sélecteur Android, conservé après désinstallation), sauvegarde automatique et
 * restauration.
 */
public final class BackupStore {
  public static final String K_DIR = "bk.dir",
      K_AT = "bk.at",
      K_ERR = "bk.err",
      K_FILE = "bk.file",
      K_VER = "bk.ver";

  /**
   * Mot de passe de chiffrement : sauvegardé avec le reste, pour que le relais restauré garde le
   * même.
   */
  static final String K_PASS = "bkPass";

  public static final long DAY = 24 * 3600 * 1000L;
  private static volatile boolean running;

  private BackupStore() {}

  /** Préférences propres à ce téléphone, jamais sauvegardées ni écrasées par une restauration. */
  static boolean local(String k) {
    return k.startsWith("bk.")
        || "dim".equals(k)
        || "dimSaved".equals(k)
        || "oldBright".equals(k)
        || "oldBrightMode".equals(k)
        || com.zerogen3.relay.model.Parking.KEY.equals(k)
        || com.zerogen3.relay.model.Access.K_LOCK.equals(k);
  }

  public static synchronized String password(Context c) {
    SharedPreferences p = Checks.prefs(c);
    String pw = p.getString(K_PASS, null);
    if (pw == null) {
      pw = Backup.newPassword(10);
      p.edit().putString(K_PASS, pw).commit();
    }
    return pw;
  }

  static Backup.Snapshot snapshot(Context c) throws IOException {
    password(c);
    Backup.Snapshot s = new Backup.Snapshot();
    s.app = RelayService.VERSION;
    s.at = System.currentTimeMillis();
    for (Map.Entry<String, ?> e : Checks.prefs(c).getAll().entrySet()) {
      if (!local(e.getKey()) && e.getValue() != null && !(e.getValue() instanceof java.util.Set)) {
        s.prefs.put(e.getKey(), e.getValue());
      }
    }
    File tls = new File(c.getFilesDir(), "tls");
    File[] fs = tls.listFiles();
    if (fs != null) {
      for (File f : fs) {
        if (f.isFile()) {
          s.files.put("tls/" + f.getName(), readAll(f));
        }
      }
    }
    File radars = new File(c.getFilesDir(), "radars.csv");
    if (radars.isFile()) {
      s.files.put("radars.csv", readAll(radars));
    }
    zones(c, s);
    return s;
  }

  /** Zones hors ligne de limites de vitesse (0.9.33). */
  private static void zones(Context c, Backup.Snapshot s) throws IOException {
    File[] zs = new File(c.getFilesDir(), "limits").listFiles();
    for (int i = 0; zs != null && i < zs.length; i++) {
      if (zs[i].isFile() && zs[i].getName().endsWith(".zgl")) {
        s.files.put("limits/" + zs[i].getName(), readAll(zs[i]));
      }
    }
  }

  /** Fichier de sauvegarde chiffré de l'état actuel (aussi servi à l'iPhone). */
  public static byte[] bytes(Context c) throws Exception {
    return Backup.write(snapshot(c), password(c));
  }

  // ---------- Dossier de sauvegarde (carte SD) ----------

  public static Uri dir(Context c) {
    String u = Checks.prefs(c).getString(K_DIR, null);
    return u == null ? null : Uri.parse(u);
  }

  public static void setDir(Context c, Uri tree) {
    c.getContentResolver()
        .takePersistableUriPermission(
            tree, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    Checks.prefs(c).edit().putString(K_DIR, tree.toString()).remove(K_ERR).commit();
  }

  /**
   * Sauvegarde automatique : après un changement des journaux, ou une fois par jour. Appelée hors
   * du fil principal.
   */
  public static void auto(Context c, long jrnVer) {
    SharedPreferences p = Checks.prefs(c);
    if (running || dir(c) == null) {
      return;
    }
    boolean changed = p.getLong(K_VER, -1) != jrnVer,
        old = System.currentTimeMillis() - p.getLong(K_AT, 0) > DAY;
    if (!changed && !old && p.getString(K_ERR, null) == null) {
      return;
    }
    if (saveNow(c)) {
      p.edit().putLong(K_VER, jrnVer).commit();
    }
  }

  /** Écrit une sauvegarde dans le dossier choisi et n'y garde que les 5 plus récentes. */
  public static synchronized boolean saveNow(Context c) {
    SharedPreferences p = Checks.prefs(c);
    Uri tree = dir(c);
    if (tree == null) {
      return false;
    }
    running = true;
    try {
      ContentResolver r = c.getContentResolver();
      String parent = DocumentsContract.getTreeDocumentId(tree);
      String name = Backup.fileName(System.currentTimeMillis(), TimeZone.getDefault());
      Uri doc =
          DocumentsContract.createDocument(
              r,
              DocumentsContract.buildDocumentUriUsingTree(tree, parent),
              "application/octet-stream",
              name);
      if (doc == null) {
        throw new IOException(I18n.t("création du fichier refusée", "file creation refused"));
      }
      OutputStream o = r.openOutputStream(doc);
      if (o == null) {
        throw new IOException(I18n.t("écriture refusée", "write refused"));
      }
      try {
        o.write(bytes(c));
      } finally {
        o.close();
      }
      prune(r, tree, parent);
      p.edit()
          .putLong(K_AT, System.currentTimeMillis())
          .putString(K_FILE, name)
          .remove(K_ERR)
          .commit();
      return true;
    } catch (Exception e) {
      p.edit()
          .putString(K_ERR, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())
          .commit();
      return false;
    } finally {
      running = false;
    }
  }

  private static void prune(ContentResolver r, Uri tree, String parent) {
    List<String> names = new ArrayList<String>(), ids = new ArrayList<String>();
    Cursor q =
        r.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent),
            new String[] {
              DocumentsContract.Document.COLUMN_DOCUMENT_ID,
              DocumentsContract.Document.COLUMN_DISPLAY_NAME
            },
            null,
            null,
            null);
    if (q == null) {
      return;
    }
    try {
      while (q.moveToNext()) {
        ids.add(q.getString(0));
        names.add(q.getString(1));
      }
    } finally {
      q.close();
    }
    for (String n : Backup.toDelete(names, Backup.KEEP)) {
      try {
        DocumentsContract.deleteDocument(
            r, DocumentsContract.buildDocumentUriUsingTree(tree, ids.get(names.indexOf(n))));
      } catch (Exception ignored) {
      }
    }
  }

  // ---------- Restauration ----------

  public static byte[] readUri(Context c, Uri u) throws IOException {
    InputStream in = c.getContentResolver().openInputStream(u);
    if (in == null) {
      throw new IOException(I18n.t("lecture refusée", "read refused"));
    }
    try {
      return readStream(in, 64 * 1024 * 1024);
    } finally {
      in.close();
    }
  }

  /**
   * Remplace la configuration par celle de la sauvegarde. Le service doit être arrêté avant, puis
   * relancé.
   */
  public static Backup.Snapshot restore(Context c, byte[] file, String password)
      throws IOException, Backup.BadPassword {
    Backup.Snapshot s = Backup.read(file, password);
    SharedPreferences p = Checks.prefs(c);
    SharedPreferences.Editor ed = p.edit();
    for (String k : p.getAll().keySet()) {
      if (!local(k)) {
        ed.remove(k);
      }
    }
    for (Map.Entry<String, Object> e : s.prefs.entrySet()) {
      String k = e.getKey();
      Object v = e.getValue();
      if (local(k)) {
        continue;
      }
      if (v instanceof Boolean) {
        ed.putBoolean(k, (Boolean) v);
      } else if (v instanceof Integer) {
        ed.putInt(k, (Integer) v);
      } else if (v instanceof Long) {
        ed.putLong(k, (Long) v);
      } else if (v instanceof Float) {
        ed.putFloat(k, (Float) v);
      } else {
        ed.putString(k, String.valueOf(v));
      }
    }
    ed.remove(K_VER).commit();
    File tls = new File(c.getFilesDir(), "tls");
    File[] old = tls.listFiles();
    if (old != null && hasTls(s)) {
      for (File f : old) {
        if (f.isFile() && !f.delete()) {
          throw new IOException(
              I18n.t("ancien certificat non supprimé", "old certificate not deleted"));
        }
      }
    }
    for (Map.Entry<String, byte[]> e : s.files.entrySet()) {
      File dest = target(c.getFilesDir(), e.getKey());
      if (dest == null) {
        continue;
      }
      File parent = dest.getParentFile();
      if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
        throw new IOException(I18n.t("dossier non créé", "folder not created"));
      }
      FileOutputStream o = new FileOutputStream(dest);
      try {
        o.write(e.getValue());
      } finally {
        o.close();
      }
    }
    return s;
  }

  /** « limits/FR-33.zgl » : zone hors ligne. */
  static boolean zoneFile(String name) {
    return name.matches("^limits/([A-Z]{2}-[A-Z0-9]{1,3}|GF-[A-Z0-9-]{1,40})\\.zgl$");
  }

  private static boolean hasTls(Backup.Snapshot s) {
    for (String k : s.files.keySet()) {
      if (k.startsWith("tls/")) {
        return true;
      }
    }
    return false;
  }

  /**
   * Seuls « radars.csv », « tls/<nom> » et « limits/<code>.zgl » (zones hors ligne, 0.9.33) sont
   * restaurés (jamais de chemin qui sort du dossier de l'appli).
   */
  static File target(File base, String name) {
    if ("radars.csv".equals(name)) {
      return new File(base, name);
    }
    if (zoneFile(name)) {
      return new File(new File(base, "limits"), name.substring(7));
    }
    if (name.startsWith("tls/")) {
      String n = name.substring(4);
      if (n.length() > 0 && n.indexOf('/') < 0 && n.indexOf('\\') < 0 && !n.startsWith(".")) {
        return new File(new File(base, "tls"), n);
      }
    }
    return null;
  }

  private static byte[] readAll(File f) throws IOException {
    InputStream in = new java.io.FileInputStream(f);
    try {
      return readStream(in, 64 * 1024 * 1024);
    } finally {
      in.close();
    }
  }

  private static byte[] readStream(InputStream in, int max) throws IOException {
    ByteArrayOutputStream b = new ByteArrayOutputStream();
    byte[] buf = new byte[8192];
    int n;
    while ((n = in.read(buf)) > 0) {
      b.write(buf, 0, n);
      if (b.size() > max) {
        throw new IOException("fichier trop gros");
      }
    }
    return b.toByteArray();
  }
}
