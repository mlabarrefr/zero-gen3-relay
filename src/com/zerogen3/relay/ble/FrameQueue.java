package com.zerogen3.relay.ble;

import java.util.Iterator;
import java.util.LinkedList;

/**
 * Deux piles de trames vers la moto (Java pur, testable) ; une seule trame part à la fois
 * (ZeroBle). Prioritaire : première demande d'État à la connexion, puis le guidage (une seule trame
 * en file, la plus récente). Secondaire : toutes les autres demandes, une seule par libellé ; droit
 * à une trame après chaque trame prioritaire. Pendant le guidage, une demande secondaire ne part
 * pas s'il reste moins de 2,5 s avant la prochaine répétition du guidage.
 */
public final class FrameQueue {
  public static final long NAV_GUARD = 2500;
  public static final String NAV = "Navigation";

  public static final class Req {
    public final byte[] frame;
    public final String label;
    public final int type;

    Req(byte[] f, String l) {
      frame = f;
      label = l;
      type = f != null && f.length >= 10 ? (f[8] & 0xFF) | ((f[9] & 0xFF) << 8) : -1;
    }
  }

  private final LinkedList<Req> prio = new LinkedList<Req>(), sec = new LinkedList<Req>();
  private boolean secTurn;
  private long navKeepMs, lastNavSentAt = -1;

  public void add(byte[] f, String label) {
    for (Req r : sec) {
      if (r.label.equals(label)) {
        return;
      }
    }
    sec.add(new Req(f, label));
  }

  public void addPrio(byte[] f, String label) {
    for (Req r : prio) {
      if (r.label.equals(label)) {
        return;
      }
    }
    prio.add(new Req(f, label));
  }

  public void addNav(byte[] f, long keepMs) {
    navKeepMs = keepMs;
    for (Iterator<Req> it = prio.iterator(); it.hasNext(); ) {
      if (it.next().label.equals(NAV)) {
        it.remove();
      }
    }
    prio.add(new Req(f, NAV));
  }

  public void navStopped() {
    navKeepMs = 0;
  }

  public void clear() {
    prio.clear();
    sec.clear();
    secTurn = false;
    lastNavSentAt = -1;
  }

  public boolean isEmpty() {
    return prio.isEmpty() && sec.isEmpty();
  }

  public boolean queued(String prefix) {
    for (Req r : prio) {
      if (r.label.startsWith(prefix)) {
        return true;
      }
    }
    for (Req r : sec) {
      if (r.label.startsWith(prefix)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Prochaine trame à envoyer, ou null (rien, ou demandes secondaires en attente de la répétition
   * du guidage).
   */
  public Req next(long now) {
    boolean secOk =
        !sec.isEmpty()
            && (navKeepMs <= 0
                || lastNavSentAt < 0
                || lastNavSentAt + navKeepMs - now >= NAV_GUARD);
    Req r;
    if (secOk && (secTurn || prio.isEmpty())) {
      r = sec.removeFirst();
      secTurn = false;
    } else if (!prio.isEmpty()) {
      r = prio.removeFirst();
      secTurn = true;
    } else {
      return null;
    }
    if (r.label.equals(NAV)) {
      lastNavSentAt = now;
    }
    return r;
  }
}
