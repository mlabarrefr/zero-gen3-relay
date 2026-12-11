package com.zerogen3.relay.service;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Requêtes Overpass (OpenStreetMap) : overpass-api.de en premier, Private.coffee en secours
 * (0.9.27 : Private.coffee en panne par moments). À appeler hors du fil principal.
 */
public final class Overpass {
  /** Serveurs interrogés dans l'ordre. */
  static final String[] ENDPOINTS = {
    "https://overpass-api.de/api/interpreter", "https://overpass.private.coffee/api/interpreter"
  };

  static final int CONNECT_MS = 8000;

  private Overpass() {}

  /**
   * Réponse brute (JSON), serveur qui a répondu, motifs des serveurs essayés avant lui, et détail
   * de chaque essai avec sa durée (journal détaillé).
   */
  public static final class Reply {
    public final String body;
    public final String server;
    public final String skipped;
    public final String trace;

    Reply(String body, String server, String skipped, String trace) {
      this.body = body;
      this.server = server;
      this.skipped = skipped;
      this.trace = trace;
    }
  }

  /** Essaie chaque serveur ; si aucun ne répond, l'erreur cite chaque serveur et son motif. */
  public static Reply post(String query, int readMs) throws Exception {
    return post(ENDPOINTS, query, readMs);
  }

  static Reply post(String[] endpoints, String query, int readMs) throws Exception {
    StringBuilder why = new StringBuilder();
    StringBuilder trace = new StringBuilder();
    for (String url : endpoints) {
      long t0 = System.currentTimeMillis();
      try {
        String body = postOne(url, query, readMs);
        sep(trace).append(host(url)).append(" : OK (").append(ms(t0)).append(" ms)");
        return new Reply(body, host(url), why.toString(), trace.toString());
      } catch (Exception e) {
        sep(why).append(host(url)).append(" : ").append(e.getMessage());
        sep(trace).append(host(url)).append(" : ").append(e.getMessage());
        trace.append(" (").append(ms(t0)).append(" ms)");
      }
    }
    throw new Exception(why.length() == 0 ? "aucun serveur" : why.toString());
  }

  private static StringBuilder sep(StringBuilder b) {
    return b.append(b.length() == 0 ? "" : " ; ");
  }

  private static long ms(long t0) {
    return System.currentTimeMillis() - t0;
  }

  private static String postOne(String url, String query, int readMs) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    try {
      c.setConnectTimeout(CONNECT_MS);
      c.setReadTimeout(readMs);
      c.setRequestMethod("POST");
      c.setDoOutput(true);
      c.setRequestProperty("User-Agent", Http.userAgent());
      c.setRequestProperty("Accept", "*/*"); // overpass-api.de refuse (406) certains clients
      c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
      try (OutputStream out = c.getOutputStream()) {
        out.write(("data=" + URLEncoder.encode(query, "UTF-8")).getBytes("UTF-8"));
      }
      if (c.getResponseCode() != 200) {
        throw new Exception("HTTP " + c.getResponseCode());
      }
      String body = new String(Http.readAll(c.getInputStream()), "UTF-8");
      if (!body.trim().startsWith("{")) {
        throw new Exception(excerpt(body)); // message d'erreur Overpass (XML/HTML) et non JSON
      }
      return body;
    } finally {
      c.disconnect();
    }
  }

  /** Texte d'un message d'erreur XML/HTML : balises retirées, à partir de « error » si présent. */
  static String excerpt(String body) {
    String t = body.replaceAll("(?s)<head.*?</head>", " ").replaceAll("<[^>]*>", " ");
    t = t.replaceAll("\\s+", " ").replaceAll(" ([:.,])", "$1").trim();
    int e = t.toLowerCase(java.util.Locale.ROOT).indexOf("error");
    if (e > 0) {
      t = t.substring(e);
    }
    if (t.isEmpty()) {
      return "réponse vide";
    }
    return t.length() > 90 ? t.substring(0, 90) + "…" : t;
  }

  /** « overpass.private.coffee » pour « https://overpass.private.coffee/api/interpreter ». */
  static String host(String url) {
    int start = url.indexOf("://") + 3;
    int end = url.indexOf('/', start);
    return end < 0 ? url.substring(start) : url.substring(start, end);
  }
}
