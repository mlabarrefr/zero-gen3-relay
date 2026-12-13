package com.zerogen3.relay.service;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.I18n;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/** Téléchargements HTTPS (données radars, météo) et lecture bornée d'un flux. */
public final class Http {
  /** Taille maximale d'un téléchargement. */
  public static final int HTTP_MAX = 4 * 1024 * 1024;

  static final int READ_MAX = 16 * 1024 * 1024;
  static final int MAX_HOPS = 5;
  static final int CONNECT_MS = 10000;
  static final int READ_MS = 20000;
  static final int COPY_BUF = 64 * 1024;
  static final long STEP = 1L << 20;

  private Http() {}

  /** User-Agent envoyé aux services en ligne. */
  public static String userAgent() {
    return "ZeroGen3Relay/" + RelayService.VERSION + " (usage personnel)";
  }

  /** Lit tout le flux (16 Mo au plus) puis le ferme. */
  public static byte[] readAll(InputStream in) throws IOException {
    return readAll(in, READ_MAX);
  }

  /** Lit tout le flux (max octets au plus) puis le ferme. */
  public static byte[] readAll(InputStream in, int max) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[8192];
    try {
      int n;
      while ((n = in.read(buf)) > 0) {
        out.write(buf, 0, n);
        if (out.size() > max) {
          throw new IOException("trop gros");
        }
      }
    } finally {
      in.close();
    }
    return out.toByteArray();
  }

  /** GET en HTTPS seulement, redirections suivies (5 au plus), réponse de 4 Mo au plus. */
  public static byte[] get(String url) throws Exception {
    String u = url;
    for (int hop = 0; hop < MAX_HOPS; hop++) {
      if (!u.toLowerCase(Locale.ROOT).startsWith("https://")) {
        throw new Exception(I18n.t("adresse non sécurisée refusée", "insecure address refused"));
      }
      HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
      c.setConnectTimeout(CONNECT_MS);
      c.setReadTimeout(READ_MS);
      c.setInstanceFollowRedirects(false);
      c.setRequestProperty("User-Agent", userAgent());
      int code = c.getResponseCode();
      String location = c.getHeaderField("Location");
      if (code >= 300 && code < 400 && location != null) {
        u = new URL(new URL(u), location).toString();
        c.disconnect();
        continue;
      }
      return body(c, code);
    }
    throw new Exception(I18n.t("trop de redirections", "too many redirects"));
  }

  private static byte[] body(HttpURLConnection c, int code) throws Exception {
    if (code != 200) {
      c.disconnect();
      throw new Exception("HTTP " + code);
    }
    if (c.getContentLength() > HTTP_MAX) {
      c.disconnect();
      throw new Exception(I18n.t("fichier trop gros", "file too large"));
    }
    byte[] b = readAll(c.getInputStream(), HTTP_MAX);
    c.disconnect();
    return b;
  }

  /** Suivi d'un téléchargement vers un fichier (0.9.37). */
  public interface Transfer {
    /** Octets reçus, taille annoncée (-1 si inconnue). */
    void at(long done, long total);

    /** Vrai pour abandonner. */
    boolean cancelled();
  }

  /** Suivi sans affichage. */
  static Transfer quiet() {
    return new Transfer() {
      @Override
      public void at(long done, long total) {
        // rien à afficher
      }

      @Override
      public boolean cancelled() {
        return false;
      }
    };
  }

  /** Ouvre une connexion HTTPS (redirections suivies, 5 au plus) ; code 200 exigé. */
  static HttpURLConnection open(String url, String method) throws Exception {
    HttpURLConnection c = connect(url, method);
    for (int hop = 0; hop < MAX_HOPS && redirected(c); hop++) {
      String next = new URL(c.getURL(), c.getHeaderField("Location")).toString();
      c.disconnect();
      c = connect(next, method);
    }
    int code = c.getResponseCode();
    if (code != 200) {
      c.disconnect();
      throw new Exception(
          redirected(c) ? I18n.t("trop de redirections", "too many redirects") : "HTTP " + code);
    }
    return c;
  }

  private static boolean redirected(HttpURLConnection c) throws IOException {
    int code = c.getResponseCode();
    return code >= 300 && code < 400 && c.getHeaderField("Location") != null;
  }

  private static HttpURLConnection connect(String u, String method) throws Exception {
    if (!u.toLowerCase(Locale.ROOT).startsWith("https://")) {
      throw new Exception(I18n.t("adresse non sécurisée refusée", "insecure address refused"));
    }
    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
    c.setConnectTimeout(CONNECT_MS);
    c.setReadTimeout(READ_MS);
    c.setInstanceFollowRedirects(false);
    c.setRequestMethod(method);
    c.setRequestProperty("User-Agent", userAgent());
    return c;
  }

  /** Taille annoncée du fichier (requête HEAD), -1 si inconnue. */
  public static long size(String url) throws Exception {
    HttpURLConnection c = open(url, "HEAD");
    try {
      String len = c.getHeaderField("Content-Length");
      return len == null ? -1 : Long.parseLong(len.trim());
    } catch (NumberFormatException e) {
      return -1;
    } finally {
      c.disconnect();
    }
  }

  /** Télécharge vers un fichier au fil de l'eau (max octets au plus). */
  public static void download(String url, File out, long max, Transfer t) throws Exception {
    HttpURLConnection c = open(url, "GET");
    long total = -1;
    String len = c.getHeaderField("Content-Length");
    if (len != null && len.trim().matches("\\d{1,18}")) {
      total = Long.parseLong(len.trim());
    }
    if (total > max) {
      c.disconnect();
      throw new Exception(I18n.t("fichier trop gros", "file too large"));
    }
    try (InputStream in = c.getInputStream();
        OutputStream o = new BufferedOutputStream(new FileOutputStream(out))) {
      copy(in, o, total < 0 ? max : total, total, t);
    } finally {
      c.disconnect();
    }
  }

  /** Copie au plus limit octets ; erreur si annulé ou si le flux dépasse limit. */
  public static long copy(InputStream in, OutputStream o, long limit, long total, Transfer t)
      throws IOException {
    byte[] buf = new byte[COPY_BUF];
    long done = 0;
    long last = 0;
    while (done < limit) {
      int n = in.read(buf, 0, (int) Math.min(buf.length, limit - done));
      if (n <= 0) {
        break;
      }
      o.write(buf, 0, n);
      done += n;
      if (t.cancelled()) {
        throw new IOException(I18n.t("annulé", "cancelled"));
      }
      if (done - last >= STEP) {
        t.at(done, total);
        last = done;
      }
    }
    t.at(done, total);
    return done;
  }
}
