package com.zerogen3.relay.web;

import com.zerogen3.relay.ble.Proto;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Langue de la page (0.13.0) : le relais garde toutes les langues, le téléphone n'en reçoit qu'une.
 * Java pur, testé sur ordinateur.
 */
public final class PageLang {
  private static final Pattern COOKIE = Pattern.compile("(?:^|;)\\s*zgLang=([a-z]{2})\\b");
  private static final Pattern TOKEN = Pattern.compile("__T_(\\w+?)__");

  /** Début d'un caractère écrit par son code, en JSON comme en JavaScript. */
  private static final String ESC = "\\" + "u";

  private static final String JSON = "application/json; charset=utf-8";
  private static final String PACK = "/lang/page.";

  /** Fichiers de l'appli (assets). */
  public interface Source {
    /** Contenu d'un fichier. */
    byte[] read(String name) throws IOException;
  }

  private final Source files;
  private final List<String> langs;

  /** Fichiers et langues fournis avec l'appli (un fichier lang/page.xx.json par langue). */
  public PageLang(Source files, List<String> langs) {
    this.files = files;
    this.langs = new ArrayList<String>(langs);
  }

  /** Page, service worker ou textes d'une langue ; null pour toute autre adresse. */
  public WebServer.Resp serve(Request r, String own) throws IOException {
    if (r.path.equals("/") || r.path.equals("/index.html")) {
      return inLanguage(r, own, "index.html", "text/html; charset=utf-8");
    }
    if (r.path.equals("/sw.js")) { // mode hors ligne (HTTPS)
      return inLanguage(r, own, "sw.js", "application/javascript; charset=utf-8");
    }
    for (String l : langs) { // changement de langue demandé par la page
      if (r.path.equals(PACK + l + ".json")) {
        return new WebServer.Resp(200, JSON, pack(l));
      }
    }
    return null;
  }

  private byte[] pack(String lang) throws IOException {
    return files.read(PACK.substring(1) + lang + ".json");
  }

  private WebServer.Resp inLanguage(Request r, String own, String name, String type)
      throws IOException {
    String lang = pick(r, langs, own);
    return new WebServer.Resp(200, type, fill(files.read(name), pack(lang), lang));
  }

  /**
   * Langue à servir : celle demandée par l'adresse, sinon celle retenue par le téléphone, sinon
   * celle de son navigateur ; l'anglais si le relais ne la connaît pas, « own » sans indication.
   */
  public static String pick(Request r, List<String> known, String own) {
    String asked = r.params.get("lang");
    if (known.contains(asked)) {
      return asked;
    }
    String cookie = r.headers.get("cookie");
    Matcher m = COOKIE.matcher(cookie == null ? "" : cookie);
    if (m.find() && known.contains(m.group(1))) {
      return m.group(1);
    }
    String accept = r.headers.get("accept-language");
    if (accept == null || accept.trim().length() < 2) {
      return own;
    }
    String phone = accept.trim().substring(0, 2).toLowerCase(java.util.Locale.ROOT);
    return known.contains(phone) ? phone : "en";
  }

  /** Page ou service worker complété par sa langue : le fichier entier, son code, ses textes. */
  public static byte[] fill(byte[] template, byte[] pack, String lang) {
    String json = new String(pack, Proto.UTF8).trim().replace("<", ESC + "003c");
    String page =
        new String(template, Proto.UTF8).replace("__PACK__", json).replace("__LANG__", lang);
    Matcher m = TOKEN.matcher(page);
    StringBuffer out = new StringBuffer(page.length());
    while (m.find()) {
      m.appendReplacement(out, Matcher.quoteReplacement(text(json, m.group(1))));
    }
    return m.appendTail(out).toString().getBytes(Proto.UTF8);
  }

  /** Texte d'une clé, tel qu'écrit dans le fichier, sans apostrophe droite (chaîne JavaScript). */
  private static String text(String json, String key) {
    Matcher m = Pattern.compile("\"" + key + "\": \"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
    return m.find() ? m.group(1).replace("'", ESC + "0027") : key;
  }
}
