package com.zerogen3.relay.model;

/**
 * Codes défaut de la moto (0.11.12) : réponse à une lecture vide de la trame 12. Nombre de codes
 * sur 4 octets, puis 2 octets par code (0 ignoré). Format d'après ZeroLogs, à
 * confirmer sur la moto.
 */
public final class FaultCodes {
  static final int HEAD = 4;
  static final int MAX = 256;

  private FaultCodes() {}

  /** Codes séparés par des virgules (vide : aucun code), ou null si la réponse est illisible. */
  public static String parse(byte... p) {
    if (p.length < HEAD) {
      return null;
    }
    long n = u16(p, 0) + ((long) u16(p, 2) << 16);
    if (n > MAX || p.length < HEAD + 2 * n) {
      return null;
    }
    StringBuilder s = new StringBuilder();
    for (int i = 0; i < n; i++) {
      int code = u16(p, HEAD + 2 * i);
      if (code != 0) {
        s.append(s.length() > 0 ? "," : "").append(code);
      }
    }
    return s.toString();
  }

  private static int u16(byte[] b, int o) {
    return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
  }
}
