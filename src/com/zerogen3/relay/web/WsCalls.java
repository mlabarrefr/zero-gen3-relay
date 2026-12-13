package com.zerogen3.relay.web;

import com.zerogen3.relay.ble.Proto;
import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Requêtes et sujets poussés du WebSocket (0.10.2). Une requête {"i":n,"p":"/api/…","f":"…"} passe
 * par le même routeur que le HTTP (accès vérifié à chaque requête), réponse {"i":n,"s":code,"b":…}
 * ; s = 0 : à refaire en HTTP (fichier, file pleine). Sujets poussés : {"k":"state","b":…}, et
 * "relay" ou "zones" quand la page les suit ({"w":"relay,zones"}).
 */
final class WsCalls {
  static final int WORKERS = 2;
  static final int QUEUE = 16;
  static final long KEEP_MS = 10000;
  static final String STATE = "state";

  private static final Pattern ID = Pattern.compile("\"i\"\\s*:\\s*(\\d{1,9})");
  private static final Pattern TARGET =
      Pattern.compile("\"p\"\\s*:\\s*\"(/api/[^\"\\\\]{0,2000})\"");
  private static final Pattern FORM = Pattern.compile("\"f\"\\s*:\\s*\"([^\"\\\\]{0,60000})\"");
  private static final Pattern WATCH = Pattern.compile("\"w\"\\s*:\\s*\"([a-z,]{0,40})\"");

  /** Envoi d'un message texte à la page (écritures sérialisées par la session). */
  interface Out {
    void send(String msg) throws java.io.IOException;
  }

  private final WebServer.Handler handler;
  private final Map<String, String> headers;
  private final InetAddress from;
  private final boolean secure;
  private final Out out;
  private final ThreadPoolExecutor pool =
      new ThreadPoolExecutor(
          WORKERS, WORKERS, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(QUEUE));
  private final Map<String, String> sent = new HashMap<String, String>();
  private volatile String watch = "";
  private long stateAt;

  WsCalls(
      WebServer.Handler handler,
      Map<String, String> headers,
      InetAddress from,
      boolean secure,
      Out out) {
    this.handler = handler;
    this.headers = headers;
    this.from = from;
    this.secure = secure;
    this.out = out;
  }

  /** Message texte de la page : sujets suivis ou requête (traitée à part, sans bloquer l'état). */
  void message(String msg) throws java.io.IOException {
    Matcher w = WATCH.matcher(msg);
    if (w.find()) {
      watch = "," + w.group(1) + ",";
      return;
    }
    Matcher i = ID.matcher(msg);
    if (!i.find()) {
      return;
    }
    Matcher p = TARGET.matcher(msg);
    Matcher f = FORM.matcher(msg);
    final String target = p.find() ? p.group(1) : null;
    final String form = f.find() ? f.group(1) : null;
    final int id = Integer.parseInt(i.group(1));
    if (target == null) {
      out.send(reply(id, 0, null));
      return;
    }
    try {
      pool.execute(
          new Runnable() {
            @Override
            public void run() {
              answer(id, target, form);
            }
          });
    } catch (RejectedExecutionException e) {
      out.send(reply(id, 0, null));
    }
  }

  private void answer(int id, String target, String form) {
    String r;
    try {
      r = call(id, target, form);
    } catch (RuntimeException e) {
      r = reply(id, 500, "{\"error\":\"erreur interne\"}");
    }
    try {
      out.send(r);
    } catch (java.io.IOException ignored) {
      // page partie : la réponse est perdue, la page refera la demande
    }
  }

  /** Requête passée au routeur, comme en HTTP. */
  String call(int id, String target, String form) {
    Map<String, String> params = new HashMap<String, String>();
    String path = target;
    int qm = target.indexOf('?');
    if (qm >= 0) {
      path = target.substring(0, qm);
      WebServer.parseForm(target.substring(qm + 1), params);
    }
    if (form != null) {
      WebServer.parseForm(form, params);
    }
    if (WsSession.PATH.equals(path) || Router.UPLOAD.equals(path)) {
      return reply(id, 0, null);
    }
    Map<String, String> hd = new HashMap<String, String>(headers);
    String method = form == null ? "GET" : "POST";
    WebServer.Resp r = handler.authorize(method, path, hd, from, secure);
    if (r == null) {
      r = handler.handle(method, path, params, hd, from, secure);
    }
    if (r == null) {
      r = WebServer.Resp.json(404, "{\"error\":\"introuvable\"}");
    }
    if (r.type == null || !r.type.startsWith("application/json")) {
      return reply(id, 0, null);
    }
    return reply(id, r.code, new String(r.body, Proto.UTF8));
  }

  static String reply(int id, int code, String body) {
    return "{\"i\":" + id + ",\"s\":" + code + ",\"b\":" + (body == null ? "null" : body) + "}";
  }

  /** Pousse l'état (changé, ou toutes les 10 s) et les sujets suivis qui ont changé. */
  void push() throws java.io.IOException {
    long now = System.currentTimeMillis();
    boolean keep = now - stateAt >= KEEP_MS;
    if (topic(STATE, keep)) {
      stateAt = now;
    }
    if (watch.contains(",relay,")) {
      topic("relay", false);
    }
    if (watch.contains(",zones,")) {
      topic("zones", false);
    }
  }

  private boolean topic(String k, boolean force) throws java.io.IOException {
    String b = get("/api/" + k);
    if (b == null || (!force && b.equals(sent.get(k)))) {
      return false;
    }
    sent.put(k, b);
    out.send("{\"k\":\"" + k + "\",\"b\":" + b + "}");
    return true;
  }

  private String get(String path) {
    try {
      WebServer.Resp r =
          handler.handle(
              "GET",
              path,
              new HashMap<String, String>(),
              new HashMap<String, String>(headers),
              from,
              secure);
      return r != null && r.code == 200 ? new String(r.body, Proto.UTF8) : null;
    } catch (RuntimeException e) {
      return null;
    }
  }

  void close() {
    pool.shutdownNow();
  }
}
