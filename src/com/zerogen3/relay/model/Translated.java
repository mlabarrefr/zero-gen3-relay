package com.zerogen3.relay.model;

import java.util.HashMap;
import java.util.Map;

/**
 * Texte du relais dans toutes ses langues (0.13.0 ; français et anglais depuis la 0.11.16) : la
 * page peut être dans une autre langue que l'appli du relais, elle choisit la sienne.
 */
public final class Translated {
  /** Texte vide. */
  public static final Translated NONE = same("");

  private final Map<String, String> by = new HashMap<String, String>();

  /** Texte à produire dans chaque langue. */
  public interface Text {
    /** Texte dans la langue demandée à Lang.tr(). */
    String get();
  }

  private Translated() {}

  /** Produit le texte dans chaque langue. */
  public static Translated of(Text t) {
    Translated out = new Translated();
    try {
      for (String l : Lang.known()) {
        Lang.force(l);
        out.by.put(l, t.get());
      }
    } finally {
      Lang.force(null);
    }
    return out;
  }

  /** Texte d'une clé. */
  public static Translated key(final String key, final Object... values) {
    return of(
        new Text() {
          @Override
          public String get() {
            return Lang.tr(key, values);
          }
        });
  }

  /** Clé suivie de ses valeurs, « clé|valeur » (voir Lang.spec). */
  public static Translated spec(final String spec) {
    return of(
        new Text() {
          @Override
          public String get() {
            return Lang.spec(spec);
          }
        });
  }

  /** Même texte dans chaque langue. */
  public static Translated same(final String text) {
    return of(
        new Text() {
          @Override
          public String get() {
            return text;
          }
        });
  }

  /** Texte dans une langue. */
  public String in(String lang) {
    return by.get(lang);
  }

  /** Texte dans la langue de l'appli (journal, écrans du relais). */
  public String own() {
    return by.get(Lang.now());
  }

  /** Nom du champ d'une langue dans les réponses : « msg » en français, « msgEn » en anglais. */
  public static String field(String name, String lang) {
    return Lang.FR.equals(lang)
        ? name
        : name + Character.toUpperCase(lang.charAt(0)) + lang.substring(1);
  }
}
