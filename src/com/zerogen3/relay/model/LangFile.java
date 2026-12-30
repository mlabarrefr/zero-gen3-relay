package com.zerogen3.relay.model;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Lecture d'un fichier de langue : un objet JSON plat, « "clé": "texte" » (0.13.0). */
final class LangFile {
  private final String json;
  private int at;

  private LangFile(String json) {
    this.json = json;
  }

  static Map<String, String> parse(String json) throws IOException {
    LangFile f = new LangFile(json);
    Map<String, String> out = new HashMap<String, String>();
    while (f.seek()) {
      String key = f.word();
      if (!f.seek()) {
        throw new IOException(key);
      }
      out.put(key, f.word());
    }
    return out;
  }

  /** Va au guillemet suivant ; faux à la fin du fichier. */
  private boolean seek() {
    at = json.indexOf('"', at) + 1;
    return at > 0;
  }

  private String word() throws IOException {
    StringBuilder out = new StringBuilder();
    while (at < json.length()) {
      char c = json.charAt(at++);
      if (c == '"') {
        return out.toString();
      }
      out.append(c == '\\' ? escaped() : c);
    }
    throw new IOException(out.toString());
  }

  private char escaped() {
    char c = json.charAt(at++);
    if (c == 'n') {
      return '\n';
    }
    if (c == 'u') {
      at += 4;
      return (char) Integer.parseInt(json.substring(at - 4, at), 16);
    }
    return c;
  }
}
