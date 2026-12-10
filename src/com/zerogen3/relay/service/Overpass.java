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

  /** Réponse brute (JSON) et nom du serveur qui a répondu. */
  public static final class Reply {
    public final String body;
    public final String server;

    Reply(String body, String server) {
      this.body = body;
      this.server = server;
    }
  }

  /** Essaie chaque serveur ; lève l'erreur du dernier si aucun ne répond. */
  public static Reply post(String query, int readMs) throws Exception {
    return post(ENDPOINTS, query, readMs);
  }

  static Reply post(String[] endpoints, String query, int readMs) throws Exception {
    Exception last = new Exception("aucun serveur");
    for (String url : endpoints) {
      try {
        return new Reply(postOne(url, query, readMs), host(url));
      } catch (Exception e) {
        last = e;
      }
    }
    throw last;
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
      return new String(Http.readAll(c.getInputStream()), "UTF-8");
    } finally {
      c.disconnect();
    }
  }

  /** « overpass.private.coffee » pour « https://overpass.private.coffee/api/interpreter ». */
  static String host(String url) {
    int start = url.indexOf("://") + 3;
    int end = url.indexOf('/', start);
    return end < 0 ? url.substring(start) : url.substring(start, end);
  }
}
