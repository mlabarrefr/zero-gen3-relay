package com.zerogen3.relay.model;

import com.zerogen3.relay.ble.Proto;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Contrôle d'accès à l'API du relais (Java pur, testable hors Android). - Un seul téléphone associé
 * : il reçoit un jeton secret (X-Token) en saisissant le code (X-Pin) ; un nouveau code juste
 * remplace l'ancienne association (0.9.32). - Relais sur le partage de connexion de l'iPhone :
 * l'iPhone (172.20.10.1, passerelle) est admis sans jeton (0.9.32). - L'écran moto de l'appli
 * (WebView, 127.0.0.1) présente un jeton interne (X-App-Token). - Anti-forçage par adresse IP :
 * délai croissant après 5 échecs, blocage 15 min après 20. - En-tête Host limité aux adresses du
 * relais (contre le rattachement DNS).
 */
public final class Access {
  public static final int FREE_FAILS = 5, LOCK_FAILS = 20;
  public static final long LOCK_MS = 15 * 60 * 1000L, MAX_DELAY_MS = 60 * 1000L;

  /** Réseau du partage de connexion de l'iPhone (172.20.10.0/28). */
  public static final String HOTSPOT_NET = "172.20.10.";

  /** Adresse de l'iPhone sur son propre partage de connexion (la passerelle, .1). */
  public static final String HOTSPOT_PHONE = HOTSPOT_NET + "1";

  /** Code d'accès à l'appli du relais, propre à ce relais (ni sauvegardé, ni restauré). */
  public static final String K_LOCK = "lockCode";

  /** Stockage des secrets (préférences Android sur le relais, mémoire dans les tests). */
  public interface Store {
    String get(String k);

    void put(String k, String v); // v == null : suppression
  }

  public static final class Verdict {
    public final int code;
    public final String error;
    public final long retryMs;

    Verdict(int code, String error, long retryMs) {
      this.code = code;
      this.error = error;
      this.retryMs = retryMs;
    }

    public boolean ok() {
      return code == 200;
    }
  }

  static final Verdict OK = new Verdict(200, null, 0);

  private static final class Fails {
    int n;
    long nextAt, lockUntil;
  }

  private final Map<String, Fails> fails = new HashMap<String, Fails>();
  private final Store store;
  private final SecureRandom rnd = new SecureRandom();

  public Access(Store store) {
    this.store = store;
    if (store.get("appToken") == null) {
      store.put("appToken", newSecret());
    }
    lockCode(); // association faite avant la 0.11.17 : son code est gardé tel quel
  }

  public String appToken() {
    return store.get("appToken");
  }

  public boolean paired() {
    return store.get("devToken") != null;
  }

  public String newSecret() {
    byte[] b = new byte[24];
    rnd.nextBytes(b);
    return Hex.of(b);
  }

  /** Comparaison en temps constant. */
  static boolean same(String a, String b) {
    if (a == null || b == null) {
      return false;
    }
    return MessageDigest.isEqual(a.getBytes(Proto.UTF8), b.getBytes(Proto.UTF8));
  }

  /** Host autorisé : 127.0.0.1, localhost ou une adresse IP du relais (port facultatif). */
  public static boolean hostOk(String host, Set<String> relayIps) {
    if (host == null) {
      return false;
    }
    String h = host.trim().toLowerCase(Locale.ROOT);
    int c = h.lastIndexOf(':');
    if (c > 0 && h.indexOf(']') < 0) {
      h = h.substring(0, c);
    }
    return h.equals("127.0.0.1") || h.equals("localhost") || relayIps.contains(h);
  }

  /** Blocage en cours pour cette IP (délai ou verrou), sinon null. */
  private synchronized Verdict throttled(String ip, long now) {
    Fails f = fails.get(ip);
    if (f == null) {
      return null;
    }
    if (f.lockUntil > now) {
      return new Verdict(429, "verrou", f.lockUntil - now);
    }
    if (f.nextAt > now) {
      return new Verdict(429, "delai", f.nextAt - now);
    }
    return null;
  }

  private synchronized void fail(String ip, long now) {
    Fails f = fails.get(ip);
    if (f == null) {
      f = new Fails();
      fails.put(ip, f);
    }
    if (f.lockUntil > 0 && f.lockUntil <= now) {
      f.n = 0;
      f.lockUntil = 0;
    }
    f.n++;
    if (f.n >= LOCK_FAILS) {
      f.lockUntil = now + LOCK_MS;
      f.nextAt = 0;
    } else if (f.n > FREE_FAILS) {
      f.nextAt = now + Math.min(MAX_DELAY_MS, 1000L << Math.min(16, f.n - FREE_FAILS - 1));
    }
    if (fails.size() > 256) {
      fails.clear(); // garde-fou mémoire
    }
  }

  private synchronized void success(String ip) {
    fails.remove(ip);
  }

  /** Accès à l'API, relais hors du partage de connexion de l'iPhone. */
  public Verdict check(String ip, boolean loopback, String token, String appTok, long now) {
    return check(ip, loopback, token, appTok, false, now);
  }

  /**
   * Accès à l'API : onHotspot = le relais est sur le partage de connexion de l'iPhone ; l'iPhone
   * (172.20.10.1) est alors admis sans jeton.
   */
  public Verdict check(
      String ip, boolean loopback, String token, String appTok, boolean onHotspot, long now) {
    if (loopback && same(appTok, appToken())) {
      return OK;
    }
    if (onHotspot && HOTSPOT_PHONE.equals(ip)) {
      lastSeenAt = now;
      return OK;
    }
    Verdict t = throttled(ip, now);
    return t != null ? t : byToken(ip, token, now);
  }

  /** Jeton du téléphone associé. */
  private Verdict byToken(String ip, String token, long now) {
    String dev = store.get("devToken");
    if (dev != null && same(token, dev)) {
      success(ip);
      lastSeenAt = now;
      if (now - devSeenSaved > 60000) {
        devSeenSaved = now;
        store.put("devSeen", now + "|" + ip);
      }
      return OK;
    }
    if (token != null && token.length() > 0) {
      fail(ip, now); // jeton faux ou révoqué : compte comme un échec
    }
    return new Verdict(401, paired() ? "jeton" : "association", 0);
  }

  /**
   * Association : code juste → nouveau jeton, qui remplace l'ancien s'il y en avait un (0.9.32).
   * Renvoie le verdict, et le jeton dans out[0].
   */
  public Verdict pair(String ip, String pin, String expectedPin, long now, String[] out) {
    Verdict t = throttled(ip, now);
    if (t != null) {
      return t;
    }
    if (!same(pin, expectedPin)) {
      fail(ip, now);
      return new Verdict(401, "code", 0);
    }
    success(ip);
    lockCode(); // déjà associé : le code de l'appli ne change pas
    String tok = newSecret();
    store.put("devToken", tok);
    lockCode();
    store.put("devPairedAt", String.valueOf(now));
    store.put("devSeen", now + "|" + ip);
    out[0] = tok;
    return OK;
  }

  private volatile long lastSeenAt, devSeenSaved;

  /** Dernière requête valide du téléphone associé (0 = jamais depuis le démarrage du relais). */
  public long lastSeen() {
    return lastSeenAt;
  }

  /**
   * Code d'accès à l'appli du relais : 6 chiffres tirés du jeton de la première association, puis
   * gardés jusqu'à la dissociation (0.11.17). null si aucun téléphone n'est associé.
   */
  public String lockCode() {
    String t = store.get("devToken");
    if (t == null) {
      return null;
    }
    String c = store.get(K_LOCK);
    if (c == null) {
      c = lockCode(t);
      store.put(K_LOCK, c);
    }
    return c;
  }

  public static String lockCode(String token) {
    try {
      javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
      mac.init(new javax.crypto.spec.SecretKeySpec(token.getBytes("UTF-8"), "HmacSHA256"));
      byte[] h = mac.doFinal("zgr-app-lock".getBytes("UTF-8"));
      long v =
          ((h[0] & 0xFFL) << 24) | ((h[1] & 0xFFL) << 16) | ((h[2] & 0xFFL) << 8) | (h[3] & 0xFFL);
      return String.format(java.util.Locale.ROOT, "%06d", v % 1000000L);
    } catch (Exception e) {
      return null;
    }
  }

  /**
   * Dissociation depuis le relais : le jeton est supprimé, la prochaine saisie du code associe un
   * nouveau téléphone.
   */
  public void unpair() {
    store.put("devToken", null);
    store.put(K_LOCK, null);
    store.put("devPairedAt", null);
    store.put("devSeen", null);
  }

  public synchronized int failCount(String ip) {
    Fails f = fails.get(ip);
    return f == null ? 0 : f.n;
  }
}
