package com.zerogen3.relay.model;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** Lecture protobuf minimale sur un tableau d'octets (fichiers OSM .pbf, 0.9.37). Java pur. */
final class Pb {
  static final int VARINT = 0;
  static final int FIXED64 = 1;
  static final int BYTES = 2;
  static final int FIXED32 = 5;
  static final int MAX_SHIFT = 63;

  private final ByteBuffer buf;
  private int pos;
  private final int end;

  Pb(byte[] data, int pos, int end) {
    this(ByteBuffer.wrap(data), pos, end);
  }

  private Pb(ByteBuffer buf, int pos, int end) {
    this.buf = buf;
    this.pos = pos;
    this.end = end;
  }

  /** Début des octets restants. */
  int from() {
    return pos;
  }

  /** Fin des octets. */
  int to() {
    return end;
  }

  boolean more() {
    return pos < end;
  }

  long varint() {
    long r = 0;
    for (int s = 0; s <= MAX_SHIFT; s += 7) {
      if (pos >= end) {
        throw new IllegalStateException(Lang.tr("protobuf coupé", "truncated protobuf"));
      }
      int x = buf.get(pos++);
      r |= (long) (x & 0x7f) << s;
      if ((x & 0x80) == 0) {
        return r;
      }
    }
    throw new IllegalStateException(
        Lang.tr("protobuf : entier trop long", "protobuf: integer too long"));
  }

  /** Entier signé (zigzag). */
  long sint() {
    long v = varint();
    return (v >>> 1) ^ -(v & 1);
  }

  /** Étiquette suivante : numéro de champ << 3 | type. */
  int tag() {
    return (int) varint();
  }

  /** Sous-message (ou tableau compacté) du champ courant. */
  Pb sub() {
    int n = (int) varint();
    if (n < 0 || pos + n > end) {
      throw new IllegalStateException(
          Lang.tr("protobuf : longueur invalide", "protobuf: invalid length"));
    }
    Pb s = new Pb(buf, pos, pos + n);
    pos += n;
    return s;
  }

  String text() {
    Pb s = sub();
    byte[] b = new byte[s.end - s.pos];
    ByteBuffer d = buf.duplicate();
    d.position(s.pos);
    d.get(b);
    return new String(b, StandardCharsets.UTF_8);
  }

  void skip(int wire) {
    if (wire == VARINT) {
      varint();
    } else if (wire == BYTES) {
      sub();
    } else if (wire == FIXED64) {
      pos += 8;
    } else if (wire == FIXED32) {
      pos += 4;
    } else {
      throw new IllegalStateException(Lang.tr("protobuf : type ", "protobuf: type ") + wire);
    }
  }
}
