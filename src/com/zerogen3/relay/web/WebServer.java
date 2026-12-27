package com.zerogen3.relay.web;

import com.zerogen3.relay.ble.Proto;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Map;

/** Mini serveur HTTP (sans dépendance) pour la page de l'iPhone. Classe Java pure. */
public final class WebServer {
  public static final class Resp {
    public final int code;
    public final String type;
    public final byte[] body;

    public Resp(int code, String type, byte[] body) {
      this.code = code;
      this.type = type;
      this.body = body;
    }

    public static Resp json(int code, String s) {
      return new Resp(code, "application/json; charset=utf-8", s.getBytes(Proto.UTF8));
    }
  }

  public interface Handler {
    /**
     * Contrôle d'accès, appelé AVANT la lecture du corps : null = accepté, sinon la réponse de
     * refus.
     */
    Resp authorize(
        String method, String path, Map<String, String> headers, InetAddress from, boolean secure);

    Resp handle(
        String method,
        String path,
        Map<String, String> params,
        Map<String, String> headers,
        InetAddress from,
        boolean secure);

    /**
     * Envoi d'un gros fichier (0.9.37) : corps lu au fil de l'eau par la route, jamais gardé en
     * mémoire. Appelé après authorize() ; null si le chemin n'est pas une route d'envoi.
     */
    Resp upload(String path, InputStream in, long len, Map<String, String> headers);

    /** Après l'envoi : durée de la poignée de main TLS et durée totale (ms), pour mesure. */
    void served(String path, long tlsMs, long totalMs);
  }

  /**
   * Connexions traitées en même temps (au-delà : refusées tout de suite) et file d'attente du
   * système.
   */
  static final int MAX_ACTIVE = 8, BACKLOG = 8;

  static final int READ_TIMEOUT_MS = 10000;
  static final int UPLOAD_TIMEOUT_MS = 60000;

  private final java.util.concurrent.Semaphore slots =
      new java.util.concurrent.Semaphore(MAX_ACTIVE);

  private final int port;
  private final Handler handler;
  private volatile ServerSocket server;
  private volatile boolean running;

  private final javax.net.ssl.SSLContext ssl; // null : HTTP

  public WebServer(int port, Handler h) {
    this(port, h, null);
  }

  public WebServer(int port, Handler h, javax.net.ssl.SSLContext ssl) {
    this.port = port;
    this.handler = h;
    this.ssl = ssl;
  }

  public boolean secure() {
    return ssl != null;
  }

  public void start() {
    running = true;
    new Thread(
            new Runnable() {
              public void run() {
                while (running) {
                  try {
                    server =
                        ssl != null
                            ? ssl.getServerSocketFactory().createServerSocket(port, BACKLOG)
                            : new ServerSocket(port, BACKLOG);
                    while (running) {
                      final Socket s = server.accept();
                      if (!slots.tryAcquire()) {
                        try {
                          s.close();
                        } catch (IOException ignored) {
                        }
                        continue;
                      } // saturation : refus immédiat
                      new Thread(
                              new Runnable() {
                                public void run() {
                                  try {
                                    serve(s);
                                  } finally {
                                    slots.release();
                                  }
                                }
                              })
                          .start();
                    }
                  } catch (IOException e) {
                    if (running) {
                      try {
                        Thread.sleep(2000);
                      } catch (InterruptedException ignored) {
                      }
                    }
                  } finally {
                    try {
                      if (server != null) {
                        server.close();
                      }
                    } catch (IOException ignored) {
                    }
                  }
                }
              }
            },
            "web")
        .start();
  }

  public void stop() {
    running = false;
    try {
      if (server != null) {
        server.close();
      }
    } catch (IOException ignored) {
    }
  }

  /** Chemin d'une requête ; paramètres de l'adresse (après « ? ») ajoutés à params (0.11.10). */
  static String route(String target, Map<String, String> params) {
    int qm = target.indexOf('?');
    if (qm < 0) {
      return target;
    }
    parseForm(target.substring(qm + 1), params);
    return target.substring(0, qm);
  }

  /** Route d'envoi au fil de l'eau : vrai si la requête a été traitée. */
  private boolean streamed(Socket s, InputStream in, String path, Map<String, String> headers)
      throws IOException {
    long len = -1;
    String cl = headers.get("content-length");
    if (cl != null && cl.trim().matches("\\d{1,18}")) {
      len = Long.parseLong(cl.trim());
    }
    s.setSoTimeout(UPLOAD_TIMEOUT_MS);
    Resp r;
    try {
      r = handler.upload(path, in, len, headers);
    } catch (Exception e) {
      r = Resp.json(500, "{\"error\":\"erreur interne\",\"errorEn\":\"internal error\"}");
    }
    if (r == null) {
      s.setSoTimeout(READ_TIMEOUT_MS);
      return false;
    }
    write(s, r);
    return true;
  }

  private void serve(Socket s) {
    long t0 = System.nanoTime(), tls = 0;
    String served = null;
    try {
      s.setSoTimeout(READ_TIMEOUT_MS);
      if (s instanceof javax.net.ssl.SSLSocket) {
        ((javax.net.ssl.SSLSocket) s).startHandshake();
        tls = (System.nanoTime() - t0) / 1000000;
      }
      InputStream in = new BufferedInputStream(s.getInputStream());
      String line = readLine(in);
      if (line == null) {
        s.close();
        return;
      }
      String[] rl = line.split(" ");
      if (rl.length < 2) {
        s.close();
        return;
      }
      String method = rl[0], target = rl[1];
      Map<String, String> headers = new HashMap<String, String>();
      String h;
      int nh = 0;
      while ((h = readLine(in)) != null && h.length() > 0) {
        if (++nh > 64) {
          s.close();
          return;
        } // en-têtes anormalement nombreux
        int c = h.indexOf(':');
        if (c > 0) {
          headers.put(h.substring(0, c).trim().toLowerCase(), h.substring(c + 1).trim());
        }
      }
      Map<String, String> params = new HashMap<String, String>();
      String path = route(target, params);
      Resp deny;
      try {
        deny = handler.authorize(method, path, headers, s.getInetAddress(), ssl != null);
      } catch (Exception e) {
        deny = Resp.json(500, "{\"error\":\"erreur interne\",\"errorEn\":\"internal error\"}");
      }
      if (WsSession.wanted(method, path, headers)) {
        new WsSession(s, in, handler, headers, ssl != null).run(deny); // reste ouvert (0.10.0)
        return;
      }
      if (deny != null) {
        write(s, deny);
        return;
      } // refus avant toute lecture du corps
      if ("POST".equals(method) && streamed(s, in, path, headers)) {
        return;
      }
      int len = 0;
      try {
        len =
            Integer.parseInt(
                headers.containsKey("content-length") ? headers.get("content-length") : "0");
      } catch (NumberFormatException ignored) {
      }
      String ctype =
          headers.containsKey("content-type")
              ? headers.get("content-type").toLowerCase(java.util.Locale.ROOT)
              : "";
      boolean form = ctype.length() == 0 || ctype.startsWith("application/x-www-form-urlencoded");
      if (len > 0 && len < (form ? 65536 : 4 * 1024 * 1024)) {
        byte[] body = new byte[len];
        int off = 0;
        while (off < len) {
          int n = in.read(body, off, len - off);
          if (n < 0) {
            break;
          }
          off += n;
        }
        if (form) {
          parseForm(new String(body, 0, off, Proto.UTF8), params);
        } else {
          params.put(
              "_raw",
              new String(
                  body,
                  0,
                  off,
                  java.nio.charset.Charset.forName(
                      "ISO-8859-1"))); // fichier envoyé tel quel (octets conservés)
        }
      }
      Resp r;
      try {
        r = handler.handle(method, path, params, headers, s.getInetAddress(), ssl != null);
      } catch (Exception e) {
        r = Resp.json(500, "{\"error\":\"erreur interne\",\"errorEn\":\"internal error\"}");
      } // détail jamais renvoyé à la page
      if (r == null) {
        r = Resp.json(404, "{\"error\":\"introuvable\",\"errorEn\":\"not found\"}");
      }
      write(s, r);
      served = path;
    } catch (Exception ignored) {
    } finally {
      try {
        s.close();
      } catch (IOException ignored) {
      }
    }
    if (served != null) {
      try {
        handler.served(served, tls, (System.nanoTime() - t0) / 1000000);
      } catch (Exception ignored) {
      }
    }
  }

  static void write(Socket s, Resp r) throws IOException {
    OutputStream out = s.getOutputStream();
    String head =
        "HTTP/1.1 "
            + r.code
            + " "
            + (r.code == 200 ? "OK" : "Error")
            + "\r\n"
            + "Content-Type: "
            + r.type
            + "\r\nContent-Length: "
            + r.body.length
            + "\r\n"
            + "Cache-Control: no-store\r\n"
            + "X-Content-Type-Options: nosniff\r\n"
            + "Referrer-Policy: no-referrer\r\n"
            + "Connection: close\r\n\r\n";
    out.write(head.getBytes(Proto.UTF8));
    out.write(r.body);
    out.flush();
  }

  static void parseForm(String q, Map<String, String> into) {
    for (String kv : q.split("&")) {
      if (kv.length() == 0) {
        continue;
      }
      int e = kv.indexOf('=');
      try {
        String k = URLDecoder.decode(e < 0 ? kv : kv.substring(0, e), "UTF-8");
        String v = e < 0 ? "" : URLDecoder.decode(kv.substring(e + 1), "UTF-8");
        into.put(k, v);
      } catch (Exception ignored) {
      }
    }
  }

  private static String readLine(InputStream in) throws IOException {
    ByteArrayOutputStream b = new ByteArrayOutputStream();
    int c;
    while ((c = in.read()) != -1) {
      if (c == '\n') {
        break;
      }
      if (c != '\r') {
        b.write(c);
      }
      if (b.size() > 8192) {
        break;
      }
    }
    if (c == -1 && b.size() == 0) {
      return null;
    }
    return new String(b.toByteArray(), Proto.UTF8);
  }
}
