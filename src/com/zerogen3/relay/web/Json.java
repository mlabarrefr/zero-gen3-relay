package com.zerogen3.relay.web;

import com.zerogen3.relay.model.BikeState;

/** Réponses JSON courantes de l'API. */
public final class Json {
  private Json() {}

  /** {"ok":true}. */
  public static WebServer.Resp ok() {
    return WebServer.Resp.json(200, "{\"ok\":true}");
  }

  /** {"ok":true,"msg":…}. */
  public static WebServer.Resp msg(String m) {
    return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":" + BikeState.q(m) + "}");
  }

  /** {"error":…} avec le code HTTP donné. */
  public static WebServer.Resp error(int code, String m) {
    return WebServer.Resp.json(code, "{\"error\":" + BikeState.q(m) + "}");
  }

  /** Entier lu dans un paramètre, d sinon. */
  public static int num(String s, int d) {
    try {
      return Integer.parseInt(s.trim());
    } catch (Exception e) {
      return d;
    }
  }
}
