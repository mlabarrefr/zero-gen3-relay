package com.zerogen3.relay.model;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lecture au fil de l'eau d'une réponse JSON d'Overpass (0.9.33) : chaque élément du tableau «
 * elements » est lu puis transmis, sans garder la réponse entière en mémoire. Java pur.
 */
public final class OsmJson {
  /** Reçoit chaque élément (objet JSON lu en Map, List, String, Double, Boolean ou null). */
  public interface Sink {
    /** Un élément du tableau « elements ». */
    void element(Map<String, Object> e) throws IOException;
  }

  private final Reader in;
  private int peeked = -2;

  private OsmJson(Reader in) {
    this.in = in;
  }

  /**
   * Lit la réponse et transmet ses éléments ; erreur si la réponse n'est pas du JSON ou si Overpass
   * signale une erreur (« remark » : délai dépassé, mémoire…), même après des éléments.
   */
  public static void read(Reader in, Sink sink) throws IOException {
    new OsmJson(in).top("elements", sink);
  }

  /** Lit une valeur JSON entière (Map, List, String, Double, Boolean ou null), petite réponse. */
  public static Object parse(Reader in) throws IOException {
    return new OsmJson(in).value();
  }

  private void top(String arrayKey, Sink sink) throws IOException {
    expect('{');
    if (skipWs() == '}') {
      next();
      return;
    }
    while (true) {
      String key = string();
      expect(':');
      if (arrayKey.equals(key)) {
        elements(sink);
      } else {
        Object v = value();
        if ("remark".equals(key) && v != null) {
          throw new IOException(Lang.tr("Overpass : ", "Overpass: ") + v);
        }
      }
      if (sep('}')) {
        return;
      }
    }
  }

  @SuppressWarnings("unchecked")
  private void elements(Sink sink) throws IOException {
    expect('[');
    if (skipWs() == ']') {
      next();
      return;
    }
    while (true) {
      Object v = value();
      if (v instanceof Map) {
        sink.element((Map<String, Object>) v);
      }
      if (sep(']')) {
        return;
      }
    }
  }

  /** Après une valeur : « , » (on continue) ou le caractère de fin (on s'arrête). */
  private boolean sep(char end) throws IOException {
    skipWs(); // Overpass répond en JSON indenté (0.9.36)
    int c = next();
    if (c == end) {
      return true;
    }
    if (c != ',') {
      throw new IOException(
          Lang.tr("JSON : « , » ou « ", "JSON: “,” or “")
              + end
              + Lang.tr(" » attendu", "” expected"));
    }
    return false;
  }

  private Object value() throws IOException {
    int c = skipWs();
    if (c == '{') {
      return object();
    }
    if (c == '[') {
      return array();
    }
    if (c == '"') {
      return string();
    }
    return literal();
  }

  private Map<String, Object> object() throws IOException {
    expect('{');
    Map<String, Object> m = new LinkedHashMap<String, Object>();
    if (skipWs() == '}') {
      next();
      return m;
    }
    do {
      String k = string();
      expect(':');
      m.put(k, value());
    } while (!sep('}'));
    return m;
  }

  private List<Object> array() throws IOException {
    expect('[');
    List<Object> l = new ArrayList<Object>();
    if (skipWs() == ']') {
      next();
      return l;
    }
    do {
      l.add(value());
    } while (!sep(']'));
    return l;
  }

  private String string() throws IOException {
    expect('"');
    StringBuilder b = new StringBuilder();
    while (true) {
      int c = raw();
      if (c == '"') {
        return b.toString();
      }
      if (c == '\\') {
        b.append(escape());
      } else {
        b.append((char) c);
      }
    }
  }

  private char escape() throws IOException {
    int c = raw();
    switch (c) {
      case 'n':
        return '\n';
      case 't':
        return '\t';
      case 'r':
        return '\r';
      case 'b':
        return '\b';
      case 'f':
        return '\f';
      case 'u':
        char[] h = new char[4];
        for (int i = 0; i < 4; i++) {
          h[i] = (char) raw();
        }
        return (char) Integer.parseInt(new String(h), 16);
      default:
        return (char) c;
    }
  }

  private Object literal() throws IOException {
    StringBuilder b = new StringBuilder();
    int c = skipWs();
    while (c != -1 && c != ',' && c != '}' && c != ']' && !Character.isWhitespace(c)) {
      b.append((char) next());
      c = peek();
    }
    String s = b.toString();
    if ("true".equals(s) || "false".equals(s)) {
      return Boolean.valueOf(s);
    }
    if ("null".equals(s)) {
      return null;
    }
    try {
      return Double.valueOf(s);
    } catch (NumberFormatException e) {
      throw new IOException(
          Lang.tr("JSON : valeur inattendue « ", "JSON: unexpected value “")
              + s
              + Lang.tr(" »", "”"),
          e);
    }
  }

  private void expect(char want) throws IOException {
    skipWs();
    if (next() != want) {
      throw new IOException(
          Lang.tr("JSON : « ", "JSON: “") + want + Lang.tr(" » attendu", "” expected"));
    }
  }

  private int skipWs() throws IOException {
    int c = peek();
    while (c != -1 && Character.isWhitespace(c)) {
      next();
      c = peek();
    }
    return c;
  }

  private int peek() throws IOException {
    if (peeked == -2) {
      peeked = in.read();
    }
    return peeked;
  }

  private int next() throws IOException {
    int c = peek();
    peeked = -2;
    return c;
  }

  /** Caractère suivant dans une chaîne : fin de réponse = erreur. */
  private int raw() throws IOException {
    int c = next();
    if (c == -1) {
      throw new IOException(Lang.tr("JSON : réponse coupée", "JSON: truncated reply"));
    }
    return c;
  }
}
