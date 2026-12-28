package com.zerogen3.relay.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Lecture automatique des codes défaut (0.12.3) : 30 s après la connexion à la moto, puis toutes
 * les 5 min, si elle a déjà répondu une fois. Sans réponse : arrêt jusqu'à la connexion suivante.
 */
public final class FaultWatch {
  static final long FIRST_MS = 30000;
  static final long EVERY_MS = 5 * 60000L;

  private boolean linked;
  private boolean stopped;
  private long next;

  /** À appeler régulièrement ; vrai si une lecture est à faire maintenant. */
  public boolean due(boolean ready, boolean answered, long now) {
    if (!ready) {
      linked = false;
      return false;
    }
    if (!linked) {
      linked = true;
      stopped = false;
      next = now + FIRST_MS;
    }
    if (stopped || !answered || now < next) {
      return false;
    }
    next = now + EVERY_MS;
    return true;
  }

  /** La moto n'a pas répondu ou sa réponse est illisible : plus d'essai sur cette connexion. */
  public void stop() {
    stopped = true;
  }

  private static List<String> list(String codes) {
    return codes == null || codes.isEmpty()
        ? new ArrayList<String>()
        : new ArrayList<String>(Arrays.asList(codes.split(",")));
  }

  private static String join(List<String> l) {
    StringBuilder s = new StringBuilder();
    for (String c : l) {
      s.append(s.length() > 0 ? "," : "").append(c);
    }
    return s.toString();
  }

  /** Codes présents et pas encore consultés. */
  public static String fresh(String codes, String seen) {
    List<String> l = list(codes);
    l.removeAll(list(seen));
    return join(l);
  }

  /** Codes consultés encore présents : un code disparu puis revenu est de nouveau signalé. */
  public static String stillThere(String seen, String codes) {
    List<String> l = list(seen);
    l.retainAll(list(codes));
    return join(l);
  }
}
