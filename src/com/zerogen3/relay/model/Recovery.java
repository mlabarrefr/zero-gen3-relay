package com.zerogen3.relay.model;

import com.zerogen3.relay.ble.Proto;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Code de secours (0.11.9) : choisi une seule fois par l'utilisateur depuis la page associée, puis
 * jamais modifiable ; ouvre l'appli verrouillée du relais si le téléphone associé est perdu. Gardé
 * sous forme d'empreinte salée (PBKDF2), jamais en clair.
 */
public final class Recovery {
  /** Longueurs acceptées. */
  public static final int MIN = 6;

  public static final int MAX = 8;

  private static final int ITER = 20000;
  private static final String HASH = "rcHash";
  private static final String SALT = "rcSalt";
  private static final String AT = "rcAt";

  private static final SecureRandom RANDOM = new SecureRandom();

  private Recovery() {}

  /** Raison du refus d'un code, ou null s'il est accepté. */
  public static String refusal(String code) {
    if (code == null || !code.matches("\\d{" + MIN + "," + MAX + "}")) {
      return Lang.tr("de ", "")
          + MIN
          + Lang.tr(" à ", " to ")
          + MAX
          + Lang.tr(" chiffres", " digits");
    }
    if (code.matches("(\\d)\\1+")) {
      return Lang.tr("un seul chiffre répété", "a single repeated digit");
    }
    if (run(code, 1) || run(code, -1)) {
      return "suite qui monte ou descend";
    }
    return null;
  }

  /** Tous les chiffres se suivent avec le pas donné (123456 : +1 ; 987654 : -1). */
  private static boolean run(String code, int step) {
    for (int i = 1; i < code.length(); i++) {
      if (code.charAt(i) - code.charAt(i - 1) != step) {
        return false;
      }
    }
    return true;
  }

  /** Code de secours déjà choisi. */
  public static boolean isSet(Access.Store store) {
    return store.get(HASH) != null;
  }

  /** Date du choix (ms), 0 si aucun code. */
  public static long setAt(Access.Store store) {
    String v = store.get(AT);
    return v == null ? 0 : Long.parseLong(v);
  }

  /** Choix du code : null si enregistré, sinon la raison du refus. */
  public static synchronized String set(Access.Store store, String code, long now) {
    if (isSet(store)) {
      return Lang.tr(
          "code de secours déjà choisi : il ne peut plus changer",
          "recovery code already chosen: it can no longer change");
    }
    String no = refusal(code);
    if (no != null) {
      return Lang.tr("code refusé : ", "code refused: ") + no;
    }
    byte[] salt = new byte[16];
    RANDOM.nextBytes(salt);
    String h = hash(code, salt);
    if (h == null) {
      return "empreinte impossible";
    }
    store.put(SALT, Hex.of(salt));
    store.put(HASH, h);
    store.put(AT, String.valueOf(now));
    return null;
  }

  /** Code saisi sur l'écran verrouillé : true si c'est le code de secours. */
  public static boolean check(Access.Store store, String code) {
    String h = store.get(HASH);
    String s = store.get(SALT);
    if (h == null || s == null || code == null) {
      return false;
    }
    String got = hash(code.trim(), unhex(s));
    return got != null && MessageDigest.isEqual(got.getBytes(Proto.UTF8), h.getBytes(Proto.UTF8));
  }

  private static String hash(String code, byte[] salt) {
    try {
      PBEKeySpec spec = new PBEKeySpec(code.toCharArray(), salt, ITER, 256);
      SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1");
      return Hex.of(f.generateSecret(spec).getEncoded());
    } catch (GeneralSecurityException e) {
      return null;
    }
  }

  private static byte[] unhex(String s) {
    byte[] b = new byte[s.length() / 2];
    for (int i = 0; i < b.length; i++) {
      b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
    }
    return b;
  }
}
