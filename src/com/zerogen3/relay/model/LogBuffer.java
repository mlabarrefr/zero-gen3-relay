package com.zerogen3.relay.model;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/** Journal du relais en mémoire : 400 lignes horodatées au plus, la plus ancienne en premier. */
public final class LogBuffer {
  static final int MAX_LINES = 400;

  private final LinkedList<String> lines = new LinkedList<String>();

  /** Ajoute une ligne précédée de l'heure (HH:mm:ss). */
  public void add(String line) {
    String time = new SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(new Date());
    synchronized (lines) {
      lines.addLast(time + "  " + line);
      while (lines.size() > MAX_LINES) {
        lines.removeFirst();
      }
    }
  }

  /** Copie des lignes, la plus ancienne en premier. */
  public List<String> snapshot() {
    synchronized (lines) {
      return new ArrayList<String>(lines);
    }
  }
}
