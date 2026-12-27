package com.zerogen3.relay.model;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Un bloc d'un fichier OSM .pbf : type et contenu décompressé (0.9.37). Java pur. */
final class PbfBlob {
  static final int MAX_HEADER = 64 * 1024;
  static final int MAX_BLOB = 32 * 1024 * 1024;

  /** Type du dernier bloc lu (« OSMHeader », « OSMData »). */
  String type;

  /** Octets bruts du dernier bloc. */
  long size;

  private byte[] raw = new byte[0];
  private int len;

  /** Contenu décompressé du dernier bloc. */
  Pb content() {
    return new Pb(raw, 0, len);
  }

  /** Lit le bloc suivant ; faux en fin de fichier. */
  boolean next(DataInputStream in) throws IOException {
    int hl;
    try {
      hl = in.readInt();
    } catch (EOFException e) {
      return false;
    }
    if (hl <= 0 || hl > MAX_HEADER) {
      throw new IOException("fichier OSM (.osm.pbf) attendu");
    }
    byte[] h = new byte[hl];
    in.readFully(h);
    int blobSize = header(new Pb(h, 0, hl));
    if (blobSize <= 0 || blobSize > MAX_BLOB) {
      throw new IOException("bloc OSM invalide");
    }
    byte[] blob = new byte[blobSize];
    in.readFully(blob);
    size = 4L + hl + blobSize;
    inflate(blob);
    return true;
  }

  private int header(Pb p) {
    int s = 0;
    String kind = null;
    while (p.more()) {
      int t = p.tag();
      if (t >>> 3 == 1) {
        kind = p.text();
      } else if (t >>> 3 == 3) {
        s = (int) p.varint();
      } else {
        p.skip(t & 7);
      }
    }
    type = kind;
    return s;
  }

  private void inflate(byte[] blob) throws IOException {
    Pb p = new Pb(blob, 0, blob.length);
    int rawSize = 0;
    Pb data = null;
    boolean zlib = false;
    while (p.more()) {
      int t = p.tag();
      int field = t >>> 3;
      if (field == 2) {
        rawSize = (int) p.varint();
      } else if (field == 1 || field == 3) {
        data = p.sub();
        zlib = field == 3;
      } else {
        p.skip(t & 7);
      }
    }
    if (data == null) {
      throw new IOException(
          Lang.tr(
              "bloc OSM : compression non prise en charge", "OSM block: unsupported compression"));
    }
    if (zlib) {
      unzip(blob, data, rawSize);
    } else {
      room(data.to() - data.from());
      System.arraycopy(blob, data.from(), raw, 0, len);
    }
  }

  private void room(int n) {
    if (raw.length < n) {
      raw = new byte[n];
    }
    len = n;
  }

  private void unzip(byte[] blob, Pb data, int rawSize) throws IOException {
    if (rawSize <= 0 || rawSize > MAX_BLOB) {
      throw new IOException("bloc OSM invalide");
    }
    room(rawSize);
    Inflater inf = new Inflater();
    try {
      inf.setInput(blob, data.from(), data.to() - data.from());
      int n = 0;
      while (n < rawSize && !inf.finished()) {
        int k = inf.inflate(raw, n, rawSize - n);
        if (k == 0 && inf.needsInput()) {
          break;
        }
        n += k;
      }
      if (n != rawSize) {
        throw new IOException("bloc OSM incomplet");
      }
    } catch (DataFormatException e) {
      throw new IOException("bloc OSM illisible", e);
    } finally {
      inf.end();
    }
  }
}
