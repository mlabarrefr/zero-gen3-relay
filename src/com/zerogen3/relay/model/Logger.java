package com.zerogen3.relay.model;

/** Journal du relais (une ligne horodatée par appel). */
public interface Logger {
  /** Ajoute une ligne au journal. */
  void log(String line);
}
