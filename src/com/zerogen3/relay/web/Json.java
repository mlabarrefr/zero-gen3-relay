package com.zerogen3.relay.web;

import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Translated;

/** Réponses JSON courantes de l'API. */
public final class Json {
  private Json() {}

  /** {"ok":true}. */
  public static WebServer.Resp ok() {
    return WebServer.Resp.json(200, "{\"ok\":true}");
  }

  /** {"ok":true,"msg":…} : texte déjà dans la langue de l'appli. */
  public static WebServer.Resp said(String text) {
    return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":" + BikeState.q(text) + "}");
  }

  /** {"ok":true,"msg":…,"msgEn":…} : la page choisit sa langue. */
  public static WebServer.Resp msg(Translated text) {
    return WebServer.Resp.json(200, object("\"ok\":true,", "msg", text));
  }

  /** Refus dont le texte est déjà dans la langue de l'appli : {"error":…}. */
  public static WebServer.Resp refused(int code, String text) {
    return WebServer.Resp.json(code, "{\"error\":" + BikeState.q(text) + "}");
  }

  /** {"error":…,"errorEn":…} : la page choisit sa langue (0.11.16). */
  public static WebServer.Resp error(int code, String key) {
    return WebServer.Resp.json(code, errorText(key));
  }

  /** Même réponse avec l'étape en échec : {"stage":…,"error":…}. */
  public static WebServer.Resp error(int code, String key, String stage) {
    return WebServer.Resp.json(
        code, object("\"stage\":" + BikeState.q(stage) + ",", "error", Translated.key(key)));
  }

  /** Texte de la réponse d'erreur. */
  static String errorText(String key) {
    return object("", "error", Translated.key(key));
  }

  private static String object(String head, String field, Translated text) {
    StringBuilder s = new StringBuilder("{").append(head);
    BikeState.kv(s, field, text);
    return s.deleteCharAt(s.length() - 1).append('}').toString();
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
