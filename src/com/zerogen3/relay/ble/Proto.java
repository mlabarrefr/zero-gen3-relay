package com.zerogen3.relay.ble;

import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.DashLetters;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import java.util.zip.CRC32;

/**
 * Protocole Zero Gen3 (service Telit Terminal I/O 0xFEFB). Trame : F1 F2 F4 F8 | nb blocs (u32 LE)
 * | type (u16 LE) | compteur (u16 LE) | contenu (blocs x 4) | CRC32 (LE) | F8 F4 F2 F1 Sources :
 * ToBeHH/esphome-zero-srf (docs/PROTOCOL.md), Belkaar/ZeroBLE (MIT) ; offsets validés sur une Zero
 * S Gen3. Classe Java pure (sans API Android) pour pouvoir être testée sur un JVM.
 */
public final class Proto {
  private Proto() {}

  public static final int T_PROTOCOL = 1,
      T_RESEND = 2,
      T_STATUS = 3,
      T_FAULTS = 12,
      T_FACTORY_MODES = 13,
      T_MODES = 18,
      T_CHARGE_TARGET = 21,
      T_LIVE = 22,
      T_NAV = 31;
  public static final Charset UTF8 = Charset.forName("UTF-8");
  static final byte[] START = {(byte) 0xF1, (byte) 0xF2, (byte) 0xF4, (byte) 0xF8};
  static final byte[] END = {(byte) 0xF8, (byte) 0xF4, (byte) 0xF2, (byte) 0xF1};

  // ---------- Construction ----------
  public static byte[] frame(int type, byte[] payload) {
    if (payload == null) {
      payload = new byte[0];
    }
    int blocks = (payload.length + 3) / 4;
    byte[] f = new byte[20 + blocks * 4];
    System.arraycopy(START, 0, f, 0, 4);
    putU32(f, 4, blocks);
    putU16(f, 8, type);
    putU16(f, 10, 0);
    System.arraycopy(payload, 0, f, 12, payload.length);
    CRC32 c = new CRC32();
    c.update(f, 0, 12 + blocks * 4);
    putU32(f, 12 + blocks * 4, (int) c.getValue());
    System.arraycopy(END, 0, f, 16 + blocks * 4, 4);
    return f;
  }

  public static byte[] request(int type) {
    return frame(type, new byte[0]);
  }

  // ---------- Navigation (type 31), format ZeroBLE NavPacket.kt avec nos corrections validées sur
  // la moto ----------
  /**
   * @param maneuver index de pictogramme (0..48, énumération ZeroBLE)
   * @param distM distance jusqu'à la manœuvre (m)
   * @param next prochaine rue, nettoyée par dashText()
   * @param cur rue actuelle : jamais affichée sur S Gen3 (testé), envoyée vide
   * @param destTotalM distance totale jusqu'à destination (m)
   * @param etaMillis heure d'arrivée (epoch ms)
   */
  public static byte[] navPayload(
      int maneuver, int distM, String next, String cur, int destTotalM, long etaMillis) {
    return navRaw(maneuver, distM, dashText(next), destTotalM, etaMillis);
  }

  /** Même trame, texte envoyé tel quel : essai des lettres sur la moto (0.13.1). */
  public static byte[] navRaw(
      int maneuver, int distM, String text, int destTotalM, long etaMillis) {
    byte[] p = new byte[127];
    int i = 0;
    p[i++] = (byte) maneuver;
    putU32(p, i, Math.max(0, distM));
    i += 4;
    i = putText(p, i, text);
    i = putText(p, i, "");
    p[i++] = 0; // limite de vitesse : non affichée par le tableau de bord (testé)
    // La moto affiche ce champ tel quel et tronque à 2 décimales : distance totale + 5 m (validé :
    // 12000 -> 12.00)
    putU32(p, i, Math.max(0, destTotalM) + 5);
    i += 4;
    // Heure en UTC : la moto convertit elle-même en heure locale (validé : plus de décalage d'1 h)
    Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    c.setTimeInMillis(etaMillis);
    putU16(p, i, c.get(Calendar.YEAR));
    i += 2;
    p[i++] =
        (byte) (c.get(Calendar.MONTH) + 2); // mois + 1 comme ZeroBLE (Calendar.MONTH part de 0)
    p[i++] = (byte) c.get(Calendar.DAY_OF_MONTH);
    p[i++] = (byte) c.get(Calendar.HOUR_OF_DAY);
    p[i++] = (byte) c.get(Calendar.MINUTE);
    p[i] = (byte) c.get(Calendar.SECOND);
    return p;
  }

  /**
   * Texte compatible avec le tableau de bord (tests sur la moto, page v36–v40) : - accents, « · »,
   * « – », « ! » s'affichent ; ▲ ● ■ et ⚠ en fin n'apparaissent pas ; ⚠ en tête fait disparaître
   * tout le texte -> on ne garde que Latin-1 ; ’ devient ' ; les autres lettres sont remplacées
   * (DashLetters), le reste est supprimé ; - les sauts de ligne LF et CR LF fonctionnent, lignes
   * vides comprises -> conservés (en LF) ; - un mot de 16 caractères s'affiche, un « mot » de 20
   * caractères n'affiche rien -> mots coupés à 16 ; - 53 caractères avec espaces s'affichent en
   * entier (v43) -> 53 caractères / 53 octets max, coupés entre deux mots ; - 5 lignes s'affichent,
   * 7 non (v43).
   */
  public static String dashText(String s) {
    if (s == null) {
      return "";
    }
    s = DashLetters.fold(s.replace("\r\n", "\n").replace('\r', '\n'));
    StringBuilder out = new StringBuilder();
    String[] lines = s.split("\n", -1);
    boolean full = false;
    for (int li = 0; li < lines.length && !full; li++) {
      StringBuilder b = new StringBuilder();
      for (int k = 0; k < lines[li].length(); k++) {
        char c = lines[li].charAt(k);
        if (c == '\u2019' || c == '\u2018') {
          c = '\'';
        }
        if (c == '–' || c == '—') {
          c = '-'; // tiret long : non affiché par le tableau de bord (constat du 12/12, 0.9.33)
        }
        if (Character.isWhitespace(c)) {
          c = ' ';
        }
        if (c < 0x20) {
          continue;
        }
        if (c <= 0xFF) {
          b.append(c);
        }
      }
      String line = "";
      for (String w : b.toString().trim().split(" +")) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        while (w.length() > 16) {
          parts.add(w.substring(0, 16));
          w = w.substring(16);
        }
        if (!w.isEmpty()) {
          parts.add(w);
        }
        for (String part : parts) {
          String cand = line.isEmpty() ? part : line + " " + part;
          if (fits(out, li > 0, cand)) {
            line = cand;
          } else {
            full = true;
            break;
          }
        }
        if (full) {
          break;
        }
      }
      if (li > 0) {
        if (!fits(out, true, line)) {
          break;
        }
        out.append('\n');
      }
      out.append(line);
    }
    return out.toString().replaceAll("\n+$", "");
  }

  private static boolean fits(StringBuilder out, boolean newLine, String line) {
    String t = out + (newLine ? "\n" : "") + line;
    return t.length() <= 53 && t.getBytes(UTF8).length <= 53;
  }

  /** Coupe une ligne à « max » caractères entre deux mots (ou dans le mot s'il est seul). */
  public static String fitLine(String s, int max) {
    s = s == null ? "" : s.trim();
    if (s.length() <= max) {
      return s;
    }
    int sp = s.lastIndexOf(' ', max);
    return (sp > 0 ? s.substring(0, sp) : s.substring(0, max)).trim();
  }

  /**
   * longueur (1 octet) + 54 octets (texte UTF-8 tronqué à 53 octets sans couper un caractère, puis
   * zéros).
   */
  static int putText(byte[] p, int i, String s) {
    byte[] b = (s == null ? "" : s).getBytes(UTF8);
    int n = Math.min(b.length, 53);
    while (n > 0 && n < b.length && (b[n] & 0xC0) == 0x80) {
      n--; // ne pas couper au milieu d'un caractère
    }
    p[i] = (byte) n;
    System.arraycopy(b, 0, p, i + 1, n);
    return i + 55;
  }

  // ---------- Lecture des trames (flux découpé en paquets BLE) ----------
  public static final class Frame {
    public final int type;
    public final byte[] payload;

    public Frame(int t, byte[] p) {
      type = t;
      payload = p;
    }
  }

  public static final class Parser {
    private byte[] buf = new byte[0];
    public int crcErrors = 0;

    public List<Frame> feed(byte[] chunk) {
      byte[] n = new byte[buf.length + chunk.length];
      System.arraycopy(buf, 0, n, 0, buf.length);
      System.arraycopy(chunk, 0, n, buf.length, chunk.length);
      buf = n;
      List<Frame> out = new ArrayList<Frame>();
      while (true) {
        int s = -1;
        for (int i = 0; i + 4 <= buf.length; i++) {
          if (buf[i] == START[0]
              && buf[i + 1] == START[1]
              && buf[i + 2] == START[2]
              && buf[i + 3] == START[3]) {
            s = i;
            break;
          }
        }
        if (s < 0) {
          buf = tail(buf, Math.max(0, buf.length - 3));
          return out;
        }
        if (s > 0) {
          buf = tail(buf, s);
        }
        if (buf.length < 12) {
          return out;
        }
        long blocks = u32(buf, 4);
        if (blocks > 512) {
          buf = tail(buf, 1);
          continue;
        }
        int total = 20 + (int) blocks * 4;
        if (buf.length < total) {
          return out;
        }
        int crcPos = 12 + (int) blocks * 4;
        CRC32 c = new CRC32();
        c.update(buf, 0, crcPos);
        if ((int) c.getValue() != (int) u32(buf, crcPos)) {
          crcErrors++;
          buf = tail(buf, 1);
          continue;
        }
        byte[] payload = new byte[crcPos - 12];
        System.arraycopy(buf, 12, payload, 0, payload.length);
        out.add(new Frame(u16(buf, 8), payload));
        buf = tail(buf, total);
      }
    }
  }

  // ---------- Décodage ----------
  public static String str(byte[] p, int off, int len) {
    StringBuilder sb = new StringBuilder();
    for (int i = off; i < off + len && i < p.length && p[i] != 0; i++) {
      int c = p[i] & 0xFF;
      sb.append(c >= 32 && c < 127 ? (char) c : '?');
    }
    return sb.toString().trim();
  }

  /** Applique une trame reçue à l'état de la moto. Retourne true si la trame a été reconnue. */
  public static boolean apply(BikeState st, Frame f) {
    byte[] p = f.payload;
    switch (f.type) {
      case T_PROTOCOL:
        if (p.length >= 4) {
          st.protocol = (p[1] & 0xFF) + "." + (p[2] & 0xFF) + "." + (p[3] & 0xFF);
          return true;
        }
        return false;
      case T_STATUS:
        if (p.length < 70) {
          return false;
        }
        st.model = (str(p, 18, 17) + " " + str(p, 35, 16)).trim();
        st.plugged = p[53] != 0;
        st.charging = p[54] != 0;
        st.soc = p[55] & 0xFF;
        st.ready = p[57] != 0;
        st.chargePowerW = s16(p, 66) * 100;
        st.chargeRemainMin = u16(p, 68);
        // VIN (octets 0..17) et octets 58..65 volontairement ignorés
        st.lastStatus = System.currentTimeMillis();
        return true;
      case T_LIVE:
        if (p.length < 39) {
          return false;
        }
        st.odoKm = u32(p, 0) / 10.0;
        st.speedKmh = s16(p, 10) / 100.0;
        // octets 4-5 : compteur d'énergie consommée depuis la mise en service, très probablement
        // en kWh (relevé du 14/12/2026 recoupé avec le kilométrage et la batterie)
        st.energyKwh = u16(p, 4);
        // puissance (kW, négative en régénération) et couple (N·m), ordre des champs de ZeroLogs
        // vérifié sur la capture du 14/12/2026 (0.11.1)
        st.powerKw = s16(p, 16);
        st.torqueNm = (int) u32(p, 18);
        st.soc = p[38] & 0xFF;
        // GPS (ZeroBLE LiveDataPacket : longitude en 30, latitude en 34, radians x 1e8)
        double lon = (int) u32(p, 30) * 57.29577951308e-8,
            lat = (int) u32(p, 34) * 57.29577951308e-8;
        boolean ok =
            Math.abs(lat) <= 90
                && Math.abs(lon) <= 180
                && !(Math.abs(lat) < 0.001 && Math.abs(lon) < 0.001);
        st.gpsValid = ok;
        st.lat = ok ? lat : 0;
        st.lon = ok ? lon : 0;
        st.lastLive = System.currentTimeMillis();
        return true;
      case T_MODES:
      case T_FACTORY_MODES:
        if (p.length < 22) {
          return false;
        }
        int n = p.length / 22;
        List<BikeState.Mode> list = new ArrayList<BikeState.Mode>();
        for (int k = 0; k < n; k++) {
          int o = k * 22;
          BikeState.Mode m = new BikeState.Mode();
          m.name = str(p, o, 12);
          if (m.name.length() == 0) {
            continue;
          }
          m.mph = u16(p, o + 12);
          m.torque = p[o + 14] & 0xFF;
          m.regen = p[o + 15] & 0xFF;
          m.regenBrake = p[o + 16] & 0xFF;
          m.power = p[o + 17] & 0xFF;
          m.etc = p[o + 18] & 0xFF;
          m.abs = p[o + 19] != 0;
          m.color = p[o + 20] & 0xFF;
          list.add(m);
        }
        if (f.type == T_MODES) {
          st.modes = list;
          // octet 111 (= n*22 + 1) : mode actif (confirmé par zerologs.bike et sur la moto)
          st.activeMode = p.length > n * 22 + 1 ? (p[n * 22 + 1] & 0xFF) : -1;
        } else {
          st.factoryModes = list;
        }
        return true;
      case T_CHARGE_TARGET:
        if (p.length >= 3) {
          st.chargeTarget = p[2] & 0xFF;
          return true;
        }
        return false;
      default:
        return false;
    }
  }

  // ---------- Octets ----------
  static void putU32(byte[] b, int o, int v) {
    b[o] = (byte) v;
    b[o + 1] = (byte) (v >> 8);
    b[o + 2] = (byte) (v >> 16);
    b[o + 3] = (byte) (v >> 24);
  }

  static void putU16(byte[] b, int o, int v) {
    b[o] = (byte) v;
    b[o + 1] = (byte) (v >> 8);
  }

  static long u32(byte[] b, int o) {
    return (b[o] & 0xFFL)
        | ((b[o + 1] & 0xFFL) << 8)
        | ((b[o + 2] & 0xFFL) << 16)
        | ((b[o + 3] & 0xFFL) << 24);
  }

  static int u16(byte[] b, int o) {
    return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
  }

  static int s16(byte[] b, int o) {
    return (short) u16(b, o);
  }

  static byte[] tail(byte[] b, int from) {
    byte[] r = new byte[b.length - from];
    System.arraycopy(b, from, r, 0, r.length);
    return r;
  }

  static byte[] concat(byte[] a, byte[] b) {
    ByteArrayOutputStream o = new ByteArrayOutputStream();
    o.write(a, 0, a.length);
    o.write(b, 0, b.length);
    return o.toByteArray();
  }
}
