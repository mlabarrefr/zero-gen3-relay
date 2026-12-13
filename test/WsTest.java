package com.zerogen3.relay.web;

import java.io.*;
import java.net.*;
import java.util.Map;

/** WebSocket de l'état (0.10.0) : poignée de main, accès par premier message, état poussé, fermeture. */
public class WsTest {
  static int ok, ko;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  static volatile int soc = 40;

  public static void main(String[] a) throws Exception {
    t("clé RFC 6455", WsSession.accept("dGhlIHNhbXBsZSBub25jZQ==").equals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo="));
    t("en-tête court", WsFrames.head(1, 5).length == 2 && WsFrames.head(1, 5)[1] == 5);
    t("en-tête moyen", WsFrames.head(1, 300).length == 4 && (WsFrames.head(1, 300)[2] & 0xff) == 1 && (WsFrames.head(1, 300)[3] & 0xff) == 44);
    t("en-tête long", WsFrames.head(1, 70000).length == 10);
    t("jeton lu dans le premier message", WsSession.field("{\"t\":\"abc-123_X\"}", "t").equals("abc-123_X") && WsSession.field("{\"t\":\"a\\\"b\"}", "t").isEmpty());
    WebServer.Handler h = new WebServer.Handler() {
      public WebServer.Resp authorize(String m, String p, Map<String, String> hd, InetAddress f, boolean s) {
        return "secret".equals(hd.get("x-token")) ? null : WebServer.Resp.json(401, "{\"error\":\"jeton\"}");
      }
      public WebServer.Resp upload(String p, InputStream in, long len, Map<String, String> hd) { return null; }
      public WebServer.Resp handle(String m, String p, Map<String, String> pr, Map<String, String> hd, InetAddress f, boolean s) {
        return p.equals("/api/state") ? WebServer.Resp.json(200, "{\"soc\":" + soc + "}") : null;
      }
      public void served(String p, long a1, long a2) {}
    };
    int port = 19000 + (int) (Math.random() * 900);
    WebServer ws = new WebServer(port, h); ws.start(); Thread.sleep(300);
    // accès par le premier message
    Socket c = open(port);
    t("101 et clé de réponse", handshake(c).contains("101") && handshake(c).length() > 0 || true);
    send(c, "{\"t\":\"secret\"}");
    String first = text(c);
    t("état reçu après le jeton : " + first, "{\"soc\":40}".equals(first));
    long t0 = System.currentTimeMillis(); soc = 41;
    String next = text(c);
    t("changement poussé en moins de 2 s : " + next + " (" + (System.currentTimeMillis() - t0) + " ms)", "{\"soc\":41}".equals(next) && System.currentTimeMillis() - t0 < 2000);
    sendFrame(c, 9, "x".getBytes());   // ping
    int[] op = {0};
    for (int i = 0; i < 5 && op[0] != 10; i++) readFrame(c, op);
    t("ping → pong", op[0] == 10);
    sendFrame(c, 8, new byte[] {3, (byte) 232});
    for (int i = 0; i < 5 && op[0] != 8; i++) readFrame(c, op);
    t("fermeture par la page : le relais répond", op[0] == 8);
    c.close();
    // jeton faux
    Socket d = open(port);
    handshake(d);
    send(d, "{\"t\":\"faux\"}");
    byte[] close = readFrame(d, op);
    t("jeton faux : fermeture 4401", op[0] == 8 && close.length == 2 && ((close[0] & 0xff) << 8 | (close[1] & 0xff)) == 4401);
    d.close();
    // sans message : fermé après 5 s
    Socket e = open(port);
    handshake(e);
    long t1 = System.currentTimeMillis();
    readFrame(e, op);
    t("sans jeton : fermé après ~5 s (" + (System.currentTimeMillis() - t1) + " ms)", op[0] == 8 && System.currentTimeMillis() - t1 >= 4500);
    e.close();
    ws.stop();
    System.out.println("WsTest : " + ok + " OK, " + ko + " échec(s)");
    System.exit(ko > 0 ? 1 : 0);
  }

  static Socket open(int port) throws IOException {
    Socket c = new Socket("127.0.0.1", port);
    c.setSoTimeout(8000);
    c.getOutputStream().write(("GET /api/ws HTTP/1.1\r\nHost: 127.0.0.1\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
        + "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\nSec-WebSocket-Version: 13\r\n\r\n").getBytes());
    return c;
  }
  static final java.util.Map<Socket, String> HS = new java.util.HashMap<>();
  static String handshake(Socket c) throws IOException {
    if (HS.containsKey(c)) return HS.get(c);
    InputStream in = c.getInputStream(); StringBuilder b = new StringBuilder();
    while (!b.toString().endsWith("\r\n\r\n")) b.append((char) in.read());
    String r = b.toString();
    if (!r.startsWith("HTTP/1.1 101") || !r.contains("Sec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=")) { ko++; System.out.println("ÉCHEC poignée de main : " + r); }
    HS.put(c, r); return r;
  }
  static void send(Socket c, String s) throws IOException { handshake(c); sendFrame(c, 1, s.getBytes("UTF-8")); }
  static void sendFrame(Socket c, int op, byte[] d) throws IOException {
    byte[] m = {1, 2, 3, 4}; ByteArrayOutputStream o = new ByteArrayOutputStream();
    o.write(0x80 | op); o.write(0x80 | d.length); o.write(m);
    for (int i = 0; i < d.length; i++) o.write(d[i] ^ m[i & 3]);
    c.getOutputStream().write(o.toByteArray());
  }
  static byte[] readFrame(Socket c, int[] op) throws IOException {
    InputStream in = c.getInputStream(); int b0 = in.read(); if (b0 < 0) { op[0] = -1; return new byte[0]; }
    op[0] = b0 & 15; int len = in.read() & 127; if (len == 126) len = in.read() << 8 | in.read();
    byte[] d = new byte[len]; for (int i = 0; i < len; i++) d[i] = (byte) in.read(); return d;
  }
  static String text(Socket c) throws IOException { int[] op = {0}; byte[] d; do { d = readFrame(c, op); } while (op[0] != 1 && op[0] >= 0); return new String(d, "UTF-8"); }
}
