package com.zerogen3.relay.service;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.I18n;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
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
}
