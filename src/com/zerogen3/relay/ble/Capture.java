package com.zerogen3.relay.ble;

import com.zerogen3.relay.model.BikeState;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Capture des octets non décodés des trames État et Live (recherche d'une température
 * batterie/moteur). Une ligne CSV quand ces octets changent (ou toutes les 60 s), avec le contexte
 * : %, charge, puissance, vitesse, température extérieure. Le VIN (octets 0..17 de l'état) n'est
 * jamais capturé. 20 000 lignes au plus.
 */
public final class Capture {
  public static final int MAX_LINES = 20000;
  static final String HEAD =
      "heure;trame;soc;branchee;en_charge;puissance_W;vitesse_kmh;temp_ext_C;octets(index=hex)\n";
  private final File file;
  private int lines = -1;
  private String lastStatus = "", lastLive = "";
  private long lastStatusAt, lastLiveAt;

  public Capture(File file) {
    this.file = file;
  }

  public synchronized int lines() {
    if (lines < 0) {
      lines = 0;
      try (java.io.BufferedReader r =
          new java.io.BufferedReader(
              new java.io.InputStreamReader(new java.io.FileInputStream(file), Proto.UTF8))) {
        while (r.readLine() != null) {
          lines++;
        }
        lines = Math.max(0, lines - 1);
      } catch (Exception ignored) {
      }
    }
    return lines;
  }

  public synchronized void clear() {
    file.delete();
    lines = 0;
    lastStatus = lastLive = "";
  }

  public synchronized byte[] csv() {
    try (RandomAccessFile f = new RandomAccessFile(file, "r")) {
      byte[] b = new byte[(int) f.length()];
      f.readFully(b);
      return b;
    } catch (Exception e) {
      return HEAD.getBytes(Proto.UTF8);
    }
  }

  /**
   * Octets non décodés : état 56, 71.. ; Live 4..9, 12..29, 39.. Les octets 58..65 et 70 de l'état
   * (texte lisible, peut-être un identifiant) ne sont plus enregistrés (0.9.31).
   */
  static String unknown(int type, byte[] p) {
    StringBuilder s = new StringBuilder();
    if (type == Proto.T_STATUS) {
      hex(s, p, 56, 57);
      hex(s, p, 71, p.length);
    } else if (type == Proto.T_LIVE) {
      hex(s, p, 4, 10);
      hex(s, p, 12, 30);
      hex(s, p, 39, p.length);
    }
    return s.toString().trim();
  }

  private static void hex(StringBuilder s, byte[] p, int a, int b) {
    for (int i = a; i < Math.min(b, p.length); i++) {
      s.append(i).append('=').append(String.format(Locale.ROOT, "%02x", p[i] & 0xFF)).append(' ');
    }
  }

  public synchronized void frame(int type, byte[] p, BikeState st, double extTemp, long now) {
    if (type != Proto.T_STATUS && type != Proto.T_LIVE) {
      return;
    }
    String u = unknown(type, p);
    boolean status = type == Proto.T_STATUS;
    if (u.equals(status ? lastStatus : lastLive)
        && now - (status ? lastStatusAt : lastLiveAt) < 60000) {
      return;
    }
    if (status) {
      lastStatus = u;
      lastStatusAt = now;
    } else {
      lastLive = u;
      lastLiveAt = now;
    }
    if (lines() >= MAX_LINES) {
      return;
    }
    String line =
        new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(now))
            + ";"
            + (status ? "etat" : "live")
            + ";"
            + st.soc
            + ";"
            + (st.plugged ? 1 : 0)
            + ";"
            + (st.charging ? 1 : 0)
            + ";"
            + st.chargePowerW
            + ";"
            + String.format(Locale.ROOT, "%.1f", st.speedKmh)
            + ";"
            + (Double.isNaN(extTemp) ? "" : String.format(Locale.ROOT, "%.1f", extTemp))
            + ";"
            + u
            + "\n";
    try {
      boolean head = !file.exists() || file.length() == 0;
      try (FileOutputStream o = new FileOutputStream(file, true)) {
        if (head) {
          o.write(HEAD.getBytes(Proto.UTF8));
        }
        o.write(line.getBytes(Proto.UTF8));
      }
      lines++;
    } catch (Exception ignored) {
    }
  }
}
