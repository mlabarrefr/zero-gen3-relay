package com.zerogen3.relay.service;

import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.PbfLimits;

/** État du travail Geofabrik en cours (un seul à la fois, 0.9.37). */
final class GfJob {
  static final String IDLE = "";

  private String phase = IDLE;
  private String name = "";
  private long done;
  private long total;
  private int pass;
  private String last = "";
  private boolean lastOk;
  private volatile boolean cancel;

  /** Commence un travail ; faux si un autre est en cours. */
  synchronized boolean begin(String ph, String n) {
    if (!IDLE.equals(phase)) {
      return false;
    }
    phase = ph;
    name = n;
    done = 0;
    total = -1;
    pass = 0;
    cancel = false;
    return true;
  }

  synchronized void rename(String n) {
    name = n;
  }

  synchronized void progress(String ph, int p, long d, long t) {
    phase = ph;
    pass = p;
    done = d;
    total = t;
  }

  synchronized void end(String msg, boolean ok) {
    phase = IDLE;
    last = msg;
    lastOk = ok;
  }

  synchronized boolean busy() {
    return !IDLE.equals(phase);
  }

  void cancel() {
    cancel = true;
  }

  boolean cancelled() {
    return cancel;
  }

  /** Suivi d'un transfert (téléchargement ou réception). */
  Http.Transfer transfer(final String ph) {
    return new Http.Transfer() {
      @Override
      public void at(long d, long t) {
        progress(ph, 0, d, t);
      }

      @Override
      public boolean cancelled() {
        return cancel;
      }
    };
  }

  /** Suivi de la lecture du fichier (size octets). */
  PbfLimits.Steps steps(final String ph, final long size) {
    return new PbfLimits.Steps() {
      @Override
      public void step(int p, long bytes) {
        progress(ph, p, bytes, size);
      }

      @Override
      public boolean cancelled() {
        return cancel;
      }
    };
  }

  /** État pour la page. */
  synchronized String json(boolean powered) {
    return "{\"phase\":"
        + BikeState.q(phase)
        + ",\"name\":"
        + BikeState.q(name)
        + ",\"pass\":"
        + pass
        + ",\"done\":"
        + done
        + ",\"total\":"
        + total
        + ",\"last\":"
        + BikeState.q(last)
        + ",\"ok\":"
        + lastOk
        + ",\"powered\":"
        + powered
        + "}";
  }
}
