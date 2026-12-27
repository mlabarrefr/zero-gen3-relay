package com.zerogen3.relay.web;

import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ui.I18n;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;

/** Trames WebSocket (RFC 6455, 0.10.0) : lecture des trames masquées de la page, écriture. */
final class WsFrames {
  static final int OP_TEXT = 1;
  static final int OP_CLOSE = 8;
  static final int OP_PING = 9;
  static final int OP_PONG = 10;
  static final int MAX_IN = 65535;
  static final int PART_MS = 5000;

  private final Socket sock;
  private final InputStream in;
  private final OutputStream out;

  WsFrames(Socket sock, InputStream in) throws IOException {
    this.sock = sock;
    this.in = in;
    this.out = sock.getOutputStream();
  }

  /** Une trame reçue : code et contenu. */
  static final class Frame {
    final int op;
    final byte[] data;

    Frame(int op, byte[] data) {
      this.op = op;
      this.data = data.clone();
    }

    String text() {
      return new String(data, Proto.UTF8);
    }
  }

  /** Trame suivante ; null si rien n'arrive dans le délai de la socket ; erreur si fermée. */
  Frame read() throws IOException {
    int b0;
    try {
      b0 = in.read();
    } catch (SocketTimeoutException e) {
      return null;
    }
    if (b0 < 0) {
      throw new IOException(I18n.t("fin du flux", "end of stream"));
    }
    return new Frame(b0 & 0x0f, payload());
  }

  /** Charge utile d'une trame de la page (masquée, 64 Ko au plus : requête avec formulaire). */
  private byte[] payload() throws IOException {
    int saved = sock.getSoTimeout();
    sock.setSoTimeout(PART_MS);
    try {
      int b1 = need();
      int len = b1 & 0x7f;
      if (len == 126) {
        len = (need() << 8) | need();
      } else if (len == 127) {
        throw new IOException(I18n.t("trame trop longue", "frame too long"));
      }
      if (len > MAX_IN || (b1 & 0x80) == 0) {
        throw new IOException(I18n.t("trame refusée", "frame refused"));
      }
      byte[] mask = {(byte) need(), (byte) need(), (byte) need(), (byte) need()};
      byte[] d = new byte[len];
      for (int i = 0; i < d.length; i++) {
        d[i] = (byte) (need() ^ mask[i & 3]);
      }
      return d;
    } finally {
      sock.setSoTimeout(saved);
    }
  }

  private int need() throws IOException {
    int b = in.read();
    if (b < 0) {
      throw new IOException(I18n.t("fin du flux", "end of stream"));
    }
    return b;
  }

  /** Trame du relais (non masquée). */
  void write(int op, byte[] data) throws IOException {
    out.write(head(op, data.length));
    out.write(data);
    out.flush();
  }

  void close(int code) throws IOException {
    write(OP_CLOSE, new byte[] {(byte) (code >> 8), (byte) code});
  }

  /** En-tête d'une trame du relais. */
  static byte[] head(int op, int len) {
    if (len < 126) {
      return new byte[] {(byte) (0x80 | op), (byte) len};
    }
    if (len < 65536) {
      return new byte[] {(byte) (0x80 | op), 126, (byte) (len >> 8), (byte) len};
    }
    byte[] h = new byte[10];
    h[0] = (byte) (0x80 | op);
    h[1] = 127;
    for (int i = 0; i < 8; i++) {
      h[9 - i] = (byte) ((long) len >> (8 * i));
    }
    return h;
  }
}
