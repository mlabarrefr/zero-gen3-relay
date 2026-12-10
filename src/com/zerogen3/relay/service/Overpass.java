package com.zerogen3.relay.service;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Requêtes Overpass (OpenStreetMap) : Private.coffee en premier (sans limite de requêtes),
 * overpass-api.de en secours (réservé à la communauté OSM). À appeler hors du fil principal.
 */
public final class Overpass {
  /** Serveurs interrogés dans l'ordre. */
  static final String[] ENDPOINTS = {
    "https://overpass.private.coffee/api/interpreter", "https://overpass-api.de/api/interpreter"
  };

  static final int CONNECT_MS = 8000;

  private Overpass() {}

  /** Réponse brute (JSON), serveur qui a répondu et motifs des serveurs essayés avant lui. */
  public static final class Reply {
    public final String body;
    public final String server;
    public final String skipped;

    Reply(String body, String server, String skipped) {
      this.body = body;
      this.server = server;
      this.skipped = skipped;
    }
  }

  /** Essaie chaque serveur ; si aucun ne répond, l'erreur cite chaque serveur et son motif. */
  public static Reply post(String query, int readMs) throws Exception {
    return post(ENDPOINTS, query, readMs);
  }

  static Reply post(String[] endpoints, String query, int readMs) throws Exception {
    StringBuilder why = new StringBuilder();
    for (String url : endpoints) {
      try {
        return new Reply(postOne(url, query, readMs), host(url), why.toString());
      } catch (Exception e) {
        why.append(why.length() == 0 ? "" : " ; ").append(host(url)).append(" : ");
        why.append(e.getMessage());
      }
    }
    throw new Exception(why.length() == 0 ? "aucun serveur" : why.toString());
  }

  private static String postOne(String url, String query, int readMs) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    try {
      c.setConnectTimeout(CONNECT_MS);
      c.setReadTimeout(readMs);
      c.setRequestMethod("POST");
      c.setDoOutput(true);
      c.setRequestProperty("User-Agent", Http.userAgent());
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
