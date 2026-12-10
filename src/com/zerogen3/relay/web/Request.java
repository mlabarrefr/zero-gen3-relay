package com.zerogen3.relay.web;

import java.net.InetAddress;
import java.util.Map;

/** Requête reçue par le serveur web. */
public final class Request {
  public final String method;
  public final String path;
  public final Map<String, String> params;
  public final Map<String, String> headers;
  public final InetAddress from;
  public final boolean secure;

  /** Requête déjà lue (paramètres et en-têtes décodés). */
  public Request(
      String method,
      String path,
      Map<String, String> params,
      Map<String, String> headers,
      InetAddress from,
      boolean secure) {
    this.method = method;
    this.path = path;
    this.params = params;
    this.headers = headers;
    this.from = from;
    this.secure = secure;
  }

  /** Requête POST. */
  public boolean post() {
    return "POST".equals(method);
  }

  /** Venue du téléphone lui-même (écran moto de l'appli). */
  public boolean loopback() {
    return from != null && from.isLoopbackAddress();
  }

  /** Adresse de l'appelant, « ? » si inconnue. */
  public String ip() {
    return from == null ? "?" : from.getHostAddress();
  }

  /** Paramètre, d s'il est absent. */
  public String param(String name, String d) {
    return params.containsKey(name) ? params.get(name) : d;
  }
}
