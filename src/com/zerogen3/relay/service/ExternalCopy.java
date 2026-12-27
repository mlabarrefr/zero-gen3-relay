package com.zerogen3.relay.service;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ProviderInfo;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.provider.DocumentsContract;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.ui.I18n;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;

/**
 * Copie externe de la sauvegarde (0.12.2) : un seul fichier, créé une fois par l'utilisateur dans
 * un service en ligne (Google Drive…) avec le sélecteur d'Android, puis réécrit une fois par jour
 * au plus. Contenu chiffré, le même que sur la carte SD. L'envoi vers internet est fait par ce
 * service.
 */
public final class ExternalCopy {
  static final String K_URI = "bk.x.uri";
  static final String K_NAME = "bk.x.name";
  static final String K_AT = "bk.x.at";
  static final String K_VER = "bk.x.ver";
  static final String K_BAD = "bk.x.bad";
  static final String K_DENIED = "bk.x.denied";
  static final long RETRY_MS = 30 * 60 * 1000L;
  static final long SOON_MS = 4 * RETRY_MS;
  static final long SLOW_MS = 12 * RETRY_MS;
  static final long WEEK = 7 * BackupStore.DAY;
  private static volatile boolean running;
  private static volatile long triedAt;

  private ExternalCopy() {}

  /** Fichier rangé sur le téléphone lui-même : il partirait avec le relais. */
  static boolean onPhone(String authority) {
    return authority == null || authority.startsWith("com.android.");
  }

  /**
   * Copie à faire maintenant : la première tout de suite, puis une par jour au plus si un trajet ou
   * une charge s'est ajouté, sinon une par semaine. Après un échec : nouvel essai 30 min plus tard,
   * puis toutes les 6 h au-delà de 2 h d'échecs (ménager le forfait).
   */
  static boolean due(long now, long at, long[] fail, boolean changed) {
    if (fail[0] > 0) {
      long wait = now - fail[0] > SOON_MS ? SLOW_MS : RETRY_MS;
      return now - fail[1] >= wait;
    }
    long age = Math.abs(now - at);
    return at == 0 || age >= WEEK || changed && age >= BackupStore.DAY;
  }

  /** Copie externe configurée. */
  public static boolean on(Context c) {
    return Checks.prefs(c).getString(K_URI, null) != null;
  }

  /** Service choisi, par exemple « Google Drive ». */
  public static String name(Context c) {
    return Checks.prefs(c).getString(K_NAME, "");
  }

  /** Dernière copie remise au service (ms), 0 si aucune. */
  public static long at(Context c) {
    return Checks.prefs(c).getLong(K_AT, 0);
  }

  /** Début de la série d'échecs en cours (ms), 0 si tout va bien. */
  public static long badSince(Context c) {
    return Checks.prefs(c).getLong(K_BAD, 0);
  }

  /** Accès au fichier refusé : il faut le choisir de nouveau. */
  public static boolean denied(Context c) {
    return Checks.prefs(c).getBoolean(K_DENIED, false);
  }

  /** À signaler sur l'accueil : accès refusé, ou échecs depuis plus d'un jour. */
  public static boolean alert(Context c) {
    long bad = badSince(c);
    return bad > 0 && (denied(c) || System.currentTimeMillis() - bad > BackupStore.DAY);
  }

  /** Fichier créé par l'utilisateur : accès gardé après un redémarrage. */
  public static void choose(Context c, Uri doc) throws IOException {
    ContentResolver r = c.getContentResolver();
    if (onPhone(doc.getAuthority())) {
      try {
        DocumentsContract.deleteDocument(r, doc); // fichier vide que le sélecteur vient de créer
      } catch (Exception e) {
        log(I18n.t("Copie externe : fichier vide laissé", "External copy: empty file left"));
      }
      throw new IOException(
          I18n.t(
              "ce fichier serait sur le relais, choisir un service en ligne (Google Drive…)",
              "this file would be on the relay, choose an online service (Google Drive…)"));
    }
    if (!doc.toString().equals(Checks.prefs(c).getString(K_URI, null))) {
      stop(c);
    }
    r.takePersistableUriPermission(doc, FLAGS);
    Checks.prefs(c)
        .edit()
        .putString(K_URI, doc.toString())
        .putString(K_NAME, label(c, doc.getAuthority()))
        .commit();
  }

  private static final int FLAGS =
      Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

  private static String label(Context c, String authority) {
    if (authority.startsWith("com.google.android.apps.docs")) {
      return "Google Drive";
    }
    ProviderInfo p = c.getPackageManager().resolveContentProvider(authority, 0);
    return p == null ? authority : String.valueOf(p.loadLabel(c.getPackageManager()));
  }

  /** Arrête la copie ; le fichier déjà envoyé n'est pas effacé. */
  public static void stop(Context c) {
    String old = Checks.prefs(c).getString(K_URI, null);
    if (old != null) {
      try {
        c.getContentResolver().releasePersistableUriPermission(Uri.parse(old), FLAGS);
      } catch (SecurityException e) {
        log(I18n.t("Copie externe : accès déjà retiré", "External copy: access already removed"));
      }
    }
    SharedPreferences.Editor ed = Checks.prefs(c).edit();
    for (String k : new String[] {K_URI, K_NAME, K_AT, K_VER, K_BAD, K_DENIED}) {
      ed.remove(k);
    }
    ed.commit();
  }

  /** Appelée toutes les minutes ou presque : copie en arrière-plan si elle est due. */
  public static void auto(final Context c, final long jrnVer) {
    SharedPreferences p = Checks.prefs(c);
    long now = System.currentTimeMillis();
    long[] fail = {badSince(c), triedAt};
    boolean changed = p.getLong(K_VER, -1) != jrnVer;
    if (running || !on(c) || !due(now, at(c), fail, changed) || !online(c)) {
      return;
    }
    running = true;
    new Thread(
            new Runnable() {
              @Override
              public void run() {
                try {
                  write(c, jrnVer);
                } finally {
                  running = false;
                }
              }
            })
        .start();
  }

  private static boolean online(Context c) {
    ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
    NetworkInfo n = m == null ? null : m.getActiveNetworkInfo();
    return n != null && n.isConnected();
  }

  /** Réécrit le fichier, puis le relit pour vérifier. */
  public static synchronized boolean write(Context c, long jrnVer) {
    String uri = Checks.prefs(c).getString(K_URI, null);
    if (uri == null) {
      return false;
    }
    triedAt = System.currentTimeMillis();
    try {
      byte[] data = BackupStore.bytes(c);
      put(c, Uri.parse(uri), data);
      Checks.prefs(c)
          .edit()
          .putLong(K_AT, System.currentTimeMillis())
          .putLong(K_VER, jrnVer)
          .remove(K_BAD)
          .remove(K_DENIED)
          .commit();
      log(
          I18n.t("Copie externe : remise à ", "External copy: handed to ")
              + name(c)
              + " ("
              + ZoneFiles.mb(data.length)
              + ")");
      return true;
    } catch (Exception e) {
      failed(c, e);
      return false;
    }
  }

  private static void put(Context c, Uri doc, byte[] data) throws IOException {
    try (OutputStream o = c.getContentResolver().openOutputStream(doc, "wt")) {
      if (o == null) {
        throw new IOException(I18n.t("écriture refusée", "write refused"));
      }
      o.write(data);
    }
    byte[] back;
    try {
      back = BackupStore.readUri(c, doc);
    } catch (IOException e) {
      log(I18n.t("Copie externe : relecture impossible", "External copy: cannot read back"));
      return; // écriture acceptée par le service : pas un échec
    }
    if (!Arrays.equals(data, back)) {
      throw new IOException(I18n.t("relecture différente", "read back differs"));
    }
  }

  private static void failed(Context c, Exception e) {
    SharedPreferences p = Checks.prefs(c);
    boolean no = e instanceof SecurityException || e instanceof java.io.FileNotFoundException;
    long since = p.getLong(K_BAD, 0);
    p.edit()
        .putLong(K_BAD, since > 0 ? since : System.currentTimeMillis())
        .putBoolean(K_DENIED, no)
        .commit();
    log(
        I18n.t("Copie externe en échec : ", "External copy failed: ")
            + e.getClass().getSimpleName()
            + (e instanceof SecurityException ? "" : " " + e.getMessage()));
  }

  /** État pour la page : {on, name, at, bad, denied}. */
  public static String json(Context c) {
    return "{\"on\":"
        + on(c)
        + ",\"name\":"
        + BikeState.q(name(c))
        + ",\"at\":"
        + at(c)
        + ",\"bad\":"
        + badSince(c)
        + ",\"denied\":"
        + denied(c)
        + "}";
  }

  private static void log(String line) {
    RelayService s = RelayService.instance;
    if (s != null) {
      s.log(line);
    }
  }
}
