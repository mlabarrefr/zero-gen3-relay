package com.zerogen3.relay.testutil;

/** JSON compact → JSON indenté comme les réponses réelles d'Overpass (0.9.36). */
public final class JsonPretty {
  private JsonPretty() {}

  public static String of(String js) {
    StringBuilder b = new StringBuilder();
    int depth = 0;
    boolean str = false;
    for (int i = 0; i < js.length(); i++) {
      char c = js.charAt(i);
      if (str) {
        b.append(c);
        if (c == '\\') { b.append(js.charAt(++i)); } else if (c == '"') { str = false; }
        continue;
      }
      switch (c) {
        case '"': str = true; b.append(c); break;
        case '{': case '[': depth++; b.append(c).append('\n').append(pad(depth)); break;
        case '}': case ']': depth--; b.append("\n\n").append(pad(depth)).append(c); break;
        case ',': b.append(" \n").append(pad(depth)).append(','); break;
        case ':': b.append(" : "); break;
        default: b.append(c);
      }
    }
    return b.append("\n").toString();
  }

  private static String pad(int d) {
    StringBuilder p = new StringBuilder();
    for (int i = 0; i < d; i++) { p.append("  "); }
    return p.toString();
  }
}
