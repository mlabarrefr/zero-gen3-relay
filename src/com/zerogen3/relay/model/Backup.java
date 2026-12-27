package com.zerogen3.relay.model;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Sauvegarde chiffrée de la configuration (Java pur, testable hors Android). Contenu : préférences
 * (clé → valeur typée) et fichiers (chemin → octets), compressés puis chiffrés en AES-256-GCM avec
 * une clé tirée du mot de passe par PBKDF2-HMAC-SHA256. Format : « ZGRB1 » | sel (16) | iv (12) |
 * itérations (4, gros-boutiste) | données chiffrées.
 */
public final class Backup {
  static final byte[] MAGIC = "ZGRB1".getBytes(StandardCharsets.US_ASCII);
  public static final int ITER = 120000, SALT = 16, IV = 12, KEEP = 5;
  static final String PREFIX = "zgr-sauvegarde-", EXT = ".zgrb";

  /** Lettres et chiffres sans les caractères qui se confondent (0/O, 1/l/I). */
  static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

  private static final SecureRandom RND = new SecureRandom();

  private Backup() {}

  /** Contenu d'une sauvegarde. */
  public static final class Snapshot {
    public final Map<String, Object> prefs = new LinkedHashMap<String, Object>();
    public final Map<String, byte[]> files = new LinkedHashMap<String, byte[]>();
    public String app = "";
    public long at;
  }

  /** Mauvais mot de passe ou fichier abîmé. */
  public static final class BadPassword extends Exception {
    BadPassword(String m) {
      super(m);
    }
  }

  /** Mot de passe aléatoire de {@code n} caractères. */
  public static String newPassword(int n) {
    StringBuilder b = new StringBuilder(n);
    for (int i = 0; i < n; i++) {
      b.append(ALPHABET.charAt(RND.nextInt(ALPHABET.length())));
    }
    return b.toString();
  }

  /** Nom de fichier daté, triable : zgr-sauvegarde-AAAAMMJJ-HHMMSS.zgrb */
  public static String fileName(long at, java.util.TimeZone tz) {
    java.text.SimpleDateFormat f =
        new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT);
    f.setTimeZone(tz);
    return PREFIX + f.format(new java.util.Date(at)) + EXT;
  }

  /**
   * Parmi des noms de fichiers, ceux à supprimer pour n'en garder que les {@code keep} plus
   * récents.
   */
  public static List<String> toDelete(List<String> names, int keep) {
    List<String> ours = new ArrayList<String>();
    for (String n : names) {
      if (n != null && n.startsWith(PREFIX) && n.endsWith(EXT)) {
        ours.add(n);
      }
    }
    Collections.sort(ours, Collections.reverseOrder());
    return ours.size() <= keep
        ? new ArrayList<String>()
        : new ArrayList<String>(ours.subList(keep, ours.size()));
  }

  // ---------- Chiffrement ----------

  /**
   * Clé AES-256 tirée du mot de passe (PBKDF2-HMAC-SHA256, écrit ici pour fonctionner sur tous les
   * Android).
   */
  static byte[] deriveKey(String password, byte[] salt, int iter) throws GeneralSecurityException {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(password.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    mac.update(salt);
    mac.update(new byte[] {0, 0, 0, 1});
    byte[] u = mac.doFinal(), t = u.clone();
    for (int i = 1; i < iter; i++) {
      u = mac.doFinal(u);
      for (int j = 0; j < t.length; j++) {
        t[j] ^= u[j];
      }
    }
    return t;
  }

  public static byte[] encrypt(byte[] plain, String password) throws GeneralSecurityException {
    byte[] salt = new byte[SALT], iv = new byte[IV];
    RND.nextBytes(salt);
    RND.nextBytes(iv);
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(
        Cipher.ENCRYPT_MODE,
        new SecretKeySpec(deriveKey(password, salt, ITER), "AES"),
        new GCMParameterSpec(128, iv));
    c.updateAAD(MAGIC);
    byte[] ct = c.doFinal(plain);
    ByteArrayOutputStream o = new ByteArrayOutputStream(MAGIC.length + SALT + IV + 4 + ct.length);
    o.write(MAGIC, 0, MAGIC.length);
    o.write(salt, 0, SALT);
    o.write(iv, 0, IV);
    o.write(
        new byte[] {(byte) (ITER >>> 24), (byte) (ITER >>> 16), (byte) (ITER >>> 8), (byte) ITER},
        0,
        4);
    o.write(ct, 0, ct.length);
    return o.toByteArray();
  }

  public static byte[] decrypt(byte[] file, String password) throws BadPassword {
    int head = MAGIC.length + SALT + IV + 4;
    if (file == null
        || file.length < head + 16
        || !Arrays.equals(Arrays.copyOf(file, MAGIC.length), MAGIC)) {
      throw new BadPassword(
          Lang.tr(
              "Ce fichier n'est pas une sauvegarde Zero Gen3 Relay",
              "This file is not a Zero Gen3 Relay backup"));
    }
    byte[] salt = Arrays.copyOfRange(file, MAGIC.length, MAGIC.length + SALT);
    byte[] iv = Arrays.copyOfRange(file, MAGIC.length + SALT, MAGIC.length + SALT + IV);
    int p = MAGIC.length + SALT + IV;
    int iter =
        ((file[p] & 0xff) << 24)
            | ((file[p + 1] & 0xff) << 16)
            | ((file[p + 2] & 0xff) << 8)
            | (file[p + 3] & 0xff);
    if (iter < 1000 || iter > 10000000) {
      throw new BadPassword("Sauvegarde illisible");
    }
    try {
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(
          Cipher.DECRYPT_MODE,
          new SecretKeySpec(deriveKey(password, salt, iter), "AES"),
          new GCMParameterSpec(128, iv));
      c.updateAAD(MAGIC);
      return c.doFinal(file, head, file.length - head);
    } catch (GeneralSecurityException e) {
      throw new BadPassword(Lang.tr("Mot de passe incorrect", "Wrong password"));
    }
  }

  // ---------- Sérialisation (JSON maison, sans dépendance) ----------

  public static byte[] pack(Snapshot s) throws IOException {
    StringBuilder b =
        new StringBuilder("{\"v\":1,\"app\":")
            .append(q(s.app))
            .append(",\"at\":")
            .append(s.at)
            .append(",\"prefs\":{");
    boolean first = true;
    for (Map.Entry<String, Object> e : s.prefs.entrySet()) {
      Object v = e.getValue();
      String type =
          v instanceof Boolean
              ? "b"
              : v instanceof Integer
                  ? "i"
                  : v instanceof Long ? "l" : v instanceof Float ? "f" : "s";
      if (!first) {
        b.append(',');
      }
      first = false;
      b.append(q(e.getKey()))
          .append(":[")
          .append(q(type))
          .append(',')
          .append(q(String.valueOf(v)))
          .append(']');
    }
    b.append("},\"files\":{");
    first = true;
    for (Map.Entry<String, byte[]> e : s.files.entrySet()) {
      if (!first) {
        b.append(',');
      }
      first = false;
      b.append(q(e.getKey())).append(':').append(q(B64.encode(e.getValue())));
    }
    b.append("}}");
    ByteArrayOutputStream o = new ByteArrayOutputStream();
    GZIPOutputStream z = new GZIPOutputStream(o);
    z.write(b.toString().getBytes(StandardCharsets.UTF_8));
    z.close();
    return o.toByteArray();
  }

  public static Snapshot unpack(byte[] gz) throws IOException {
    GZIPInputStream z = new GZIPInputStream(new ByteArrayInputStream(gz));
    ByteArrayOutputStream o = new ByteArrayOutputStream();
    byte[] buf = new byte[8192];
    int n;
    while ((n = z.read(buf)) > 0) {
      o.write(buf, 0, n);
      if (o.size() > 64 * 1024 * 1024) {
        throw new IOException("Sauvegarde trop grosse");
      }
    }
    Json j = new Json(new String(o.toByteArray(), StandardCharsets.UTF_8));
    Snapshot s = new Snapshot();
    j.expect('{');
    while (!j.peek('}')) {
      String k = j.str();
      j.expect(':');
      if ("app".equals(k)) {
        s.app = j.str();
      } else if ("at".equals(k) || "v".equals(k)) {
        long v = j.num();
        if ("at".equals(k)) {
          s.at = v;
        }
      } else if ("prefs".equals(k)) {
        j.expect('{');
        while (!j.peek('}')) {
          String pk = j.str();
          j.expect(':');
          j.expect('[');
          String type = j.str();
          j.expect(',');
          String val = j.str();
          j.expect(']');
          s.prefs.put(pk, typed(type, val));
          j.comma();
        }
        j.expect('}');
      } else if ("files".equals(k)) {
        j.expect('{');
        while (!j.peek('}')) {
          String fk = j.str();
          j.expect(':');
          s.files.put(fk, B64.decode(j.str()));
          j.comma();
        }
        j.expect('}');
      } else {
        throw new IOException(Lang.tr("Champ inconnu : ", "Unknown field: ") + k);
      }
      j.comma();
    }
    return s;
  }

  private static Object typed(String type, String v) {
    if ("b".equals(type)) {
      return Boolean.valueOf(v);
    }
    if ("i".equals(type)) {
      return Integer.valueOf(v);
    }
    if ("l".equals(type)) {
      return Long.valueOf(v);
    }
    if ("f".equals(type)) {
      return Float.valueOf(v);
    }
    return v;
  }

  /** Fichier de sauvegarde complet : compression puis chiffrement. */
  public static byte[] write(Snapshot s, String password)
      throws IOException, GeneralSecurityException {
    return encrypt(pack(s), password);
  }

  public static Snapshot read(byte[] file, String password) throws IOException, BadPassword {
    return unpack(decrypt(file, password));
  }

  private static String q(String s) {
    StringBuilder b = new StringBuilder("\"");
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '"' || c == '\\') {
        b.append('\\').append(c);
      } else if (c < 0x20) {
        b.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c));
      } else {
        b.append(c);
      }
    }
    return b.append('"').toString();
  }

  /** Lecteur JSON minimal pour le format produit par {@link #pack}. */
  private static final class Json {
    private final String s;
    private int i;

    Json(String s) {
      this.s = s;
    }

    void ws() {
      while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
        i++;
      }
    }

    boolean peek(char c) {
      ws();
      return i < s.length() && s.charAt(i) == c;
    }

    void expect(char c) throws IOException {
      ws();
      if (i >= s.length() || s.charAt(i) != c) {
        throw new IOException("Sauvegarde illisible (position " + i + ")");
      }
      i++;
    }

    void comma() {
      if (peek(',')) {
        i++;
      }
    }

    long num() throws IOException {
      ws();
      int a = i;
      while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '-')) {
        i++;
      }
      try {
        return Long.parseLong(s.substring(a, i));
      } catch (NumberFormatException e) {
        throw new IOException("Nombre illisible");
      }
    }

    String str() throws IOException {
      expect('"');
      StringBuilder b = new StringBuilder();
      while (i < s.length()) {
        char c = s.charAt(i++);
        if (c == '"') {
          return b.toString();
        }
        if (c == '\\') {
          char e = s.charAt(i++);
          if (e == 'u') {
            b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
            i += 4;
          } else {
            b.append(e);
          }
        } else {
          b.append(c);
        }
      }
      throw new IOException(Lang.tr("Texte non terminé", "Unterminated text"));
    }
  }

  /** Base64 standard d'octets (poignée de main WebSocket, 0.10.0). */
  public static String base64(byte[] d) {
    return B64.encode(d);
  }

  /** Base64 standard (java.util.Base64 n'existe qu'à partir d'Android 8). */
  static final class B64 {
    private static final char[] A =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    private B64() {}

    static String encode(byte[] d) {
      StringBuilder b = new StringBuilder((d.length + 2) / 3 * 4);
      for (int i = 0; i < d.length; i += 3) {
        int n =
            (d[i] & 0xff) << 16
                | (i + 1 < d.length ? (d[i + 1] & 0xff) << 8 : 0)
                | (i + 2 < d.length ? d[i + 2] & 0xff : 0);
        b.append(A[n >> 18 & 63])
            .append(A[n >> 12 & 63])
            .append(i + 1 < d.length ? A[n >> 6 & 63] : '=')
            .append(i + 2 < d.length ? A[n & 63] : '=');
      }
      return b.toString();
    }

    static byte[] decode(String s) throws IOException {
      ByteArrayOutputStream o = new ByteArrayOutputStream(s.length() * 3 / 4);
      int acc = 0, bits = 0;
      for (int i = 0; i < s.length(); i++) {
        char c = s.charAt(i);
        if (c == '=') {
          break;
        }
        int v =
            c >= 'A' && c <= 'Z'
                ? c - 'A'
                : c >= 'a' && c <= 'z'
                    ? c - 'a' + 26
                    : c >= '0' && c <= '9' ? c - '0' + 52 : c == '+' ? 62 : c == '/' ? 63 : -1;
        if (v < 0) {
          throw new IOException("Base64 illisible");
        }
        acc = acc << 6 | v;
        bits += 6;
        if (bits >= 8) {
          bits -= 8;
          o.write(acc >> bits & 0xff);
        }
      }
      return o.toByteArray();
    }
  }
}
