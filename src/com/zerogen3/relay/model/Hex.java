package com.zerogen3.relay.model;

import java.util.Locale;

/** Octets en hexadécimal minuscule (Java pur) : seule logique du relais (0.11.10). */
public final class Hex {
  private Hex() {}

  /** Octets en texte : « 0a1b… ». */
  public static String of(byte[] b) {
    StringBuilder s = new StringBuilder(b.length * 2);
    for (byte x : b) {
      s.append(String.format(Locale.ROOT, "%02x", x & 0xFF));
    }
    return s.toString();
  }
}
