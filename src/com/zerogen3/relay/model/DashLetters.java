package com.zerogen3.relay.model;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;

/**
 * Lettres que le tableau de bord n'affiche pas (0.13.1) : remplacées d'après la table de la langue
 * de l'appli, assets/lang/dash.xx.json (tirée du CLDR d'Unicode), sinon par la lettre sans accent.
 */
public final class DashLetters {
  /** Dernier caractère envoyé tel quel (Latin-1). À réduire selon l'essai sur la moto. */
  private static final char SHOWN_MAX = 0xFF;

  private DashLetters() {}

  /** Vrai si le caractère est envoyé tel quel. */
  static boolean shown(char c) {
    return c <= SHOWN_MAX;
  }

  /** Texte dont chaque lettre non affichable est remplacée ; les autres symboles restent. */
  public static String fold(String text) {
    String s = Normalizer.normalize(text, Normalizer.Form.NFC);
    StringBuilder out = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      boolean small = i + 1 < s.length() && Character.isLowerCase(s.charAt(i + 1));
      out.append(shown(c) || !Character.isLetter(c) ? String.valueOf(c) : letter(c, small));
    }
    return out.toString();
  }

  /** Texte d'essai accepté : lettres et espaces seulement, 53 octets au plus. */
  public static boolean testable(String s) {
    return s.matches("[\\p{L} ]+") && s.getBytes(StandardCharsets.UTF_8).length <= 53;
  }

  /** Équivalent d'une lettre : Œuvre donne Oeuvre, ŒUVRE donne OEUVRE. */
  static String letter(char c, boolean beforeSmall) {
    String to = Lang.dash(c);
    if (to == null) {
      return Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).replaceAll("\\p{Mn}", "");
    }
    return beforeSmall && to.length() > 1
        ? to.charAt(0) + to.substring(1).toLowerCase(Locale.ROOT)
        : to;
  }
}
