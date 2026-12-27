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

  /** {"ok":true,"msg":…,"msgEn":…}. */
  public static WebServer.Resp msg(String fr, String en) {
    return WebServer.Resp.json(
        200, "{\"ok\":true,\"msg\":" + BikeState.q(fr) + ",\"msgEn\":" + BikeState.q(en) + "}");
  }

  /** {"error":…} avec le code HTTP donné. */
  public static WebServer.Resp error(int code, String m) {
    return WebServer.Resp.json(code, "{\"error\":" + BikeState.q(m) + "}");
  }

  /** {"error":…,"errorEn":…} : la page choisit sa langue (0.11.16). */
  public static WebServer.Resp error(int code, String fr, String en) {
    return WebServer.Resp.json(
        code, "{\"error\":" + BikeState.q(fr) + ",\"errorEn\":" + BikeState.q(en) + "}");
  }

  /** Entier lu dans un paramètre, d sinon. */
  public static int num(String s, int d) {
    try {
      return Integer.parseInt(s.trim());
    } catch (Exception e) {
      return d;
    }
  }

  /** Date (ms) lue dans un paramètre, -1 si absente ou illisible. */
  public static long num(String s) {
    try {
      return Long.parseLong(s == null ? "" : s);
    } catch (NumberFormatException e) {
      return -1;
    }
  }
}
