package com.zerogen3.relay.web;

import com.zerogen3.relay.ble.Proto;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.security.MessageDigest;
import java.util.Map;

/**
 * WebSocket de la page (0.10.0, complet en 0.10.2) : une connexion ouverte, état poussé dès qu'il
 * change (vérifié chaque seconde, renvoyé au moins toutes les 10 s), requêtes de l'API et sujets
 * suivis (WsCalls). Accès : mêmes règles que l'API ; jeton dans le premier message (Safari
 * n'envoie pas d'en-tête personnalisé sur un WebSocket). Les fichiers restent en HTTP.
 */
final class WsSession {
  static final String PATH = "/api/ws";
  static final String GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
  static final int TICK_MS = 1000;
  static final int AUTH_MS = 5000;
  static final int DENIED = 4401;

  private final Socket sock;
  private final WsFrames io;
  private final WebServer.Handler handler;
  private final Map<String, String> headers;
  private final InetAddress from;
  private final boolean secure;

  WsSession(
      Socket sock,
      InputStream in,
      WebServer.Handler handler,
      Map<String, String> headers,
      boolean secure)
      throws IOException {
    this.sock = sock;
    this.io = new WsFrames(sock, in);
    this.handler = handler;
    this.headers = headers;
    this.from = sock.getInetAddress();
    this.secure = secure;
  }

  /** Demande d'ouverture d'un WebSocket sur le chemin de l'état. */
  static boolean wanted(String method, String path, Map<String, String> headers) {
    return "GET".equals(method)
        && PATH.equals(path)
        && "websocket".equalsIgnoreCase(headers.get("upgrade"))
        && headers.get("sec-websocket-key") != null;
  }

  /** Clé de réponse de la poignée de main (RFC 6455). */
  static String accept(String key) throws IOException {
    try {
      MessageDigest sha = MessageDigest.getInstance("SHA-1");
      byte[] d = sha.digest((key.trim() + GUID).getBytes(Proto.UTF8));
      return com.zerogen3.relay.model.Backup.base64(d);
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IOException(e);
    }
  }

  /** Ouvre, contrôle l'accès, puis pousse l'état jusqu'à la fermeture. */
  void run(WebServer.Resp deny) throws IOException {
    if (deny != null && deny.code != 401) {
      WebServer.write(sock, deny); // hôte refusé, trop d'essais : pas de WebSocket
      return;
    }
    String head =
        "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
            + "Sec-WebSocket-Accept: "
            + accept(headers.get("sec-websocket-key"))
            + "\r\n\r\n";
    sock.getOutputStream().write(head.getBytes(Proto.UTF8));
    sock.getOutputStream().flush();
    if (deny != null && !authorized()) {
      io.close(DENIED);
      return;
    }
    push();
  }

  /** Premier message : {"t":"jeton"} ou {"a":"jeton de l'appli"} ; accès vérifié à nouveau. */
  private boolean authorized() throws IOException {
    sock.setSoTimeout(AUTH_MS);
    WsFrames.Frame f = io.read();
    if (f == null || f.op != WsFrames.OP_TEXT) {
      return false;
    }
    String msg = f.text();
    headers.put("x-token", field(msg, "t"));
    headers.put("x-app-token", field(msg, "a"));
    return handler.authorize("GET", PATH, headers, from, secure) == null;
  }

  /** Valeur texte d'un champ d'un petit objet JSON (jetons : lettres, chiffres, - et _). */
  static String field(String json, String name) {
    java.util.regex.Matcher m =
        java.util.regex.Pattern.compile("\"" + name + "\"\\s*:\\s*\"([A-Za-z0-9_-]{0,200})\"")
            .matcher(json);
    return m.find() ? m.group(1) : "";
  }

  private void push() throws IOException {
    sock.setSoTimeout(TICK_MS);
    WsCalls calls =
        new WsCalls(
            handler,
            headers,
            from,
            secure,
            new WsCalls.Out() {
              @Override
              public void send(String msg) throws IOException {
                write(msg);
              }
            });
    try {
      calls.push();
      long tick = System.currentTimeMillis();
      while (listen(calls)) {
        long now = System.currentTimeMillis();
        if (now - tick >= TICK_MS) {
          calls.push();
          tick = now;
        }
      }
    } finally {
      calls.close();
    }
  }

  private synchronized void write(String msg) throws IOException {
    io.write(WsFrames.OP_TEXT, msg.getBytes(Proto.UTF8));
  }

  /** Attend au plus 1 s un message de la page ; faux si elle ferme. */
  private boolean listen(WsCalls calls) throws IOException {
    WsFrames.Frame f = io.read();
    if (f == null) {
      return true;
    }
    if (f.op == WsFrames.OP_CLOSE) {
      synchronized (this) {
        io.close(1000);
      }
      return false;
    }
    if (f.op == WsFrames.OP_PING) {
      synchronized (this) {
        io.write(WsFrames.OP_PONG, f.data);
      }
    } else if (f.op == WsFrames.OP_TEXT) {
      calls.message(f.text());
    }
    return true;
  }
}
