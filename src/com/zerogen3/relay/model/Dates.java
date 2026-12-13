package com.zerogen3.relay.model;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Formats de date affichés, communs à tout le relais : français, anglais UK ou anglais US. Le
 * style suit la langue choisie et la langue du téléphone (anglais US seulement si le téléphone est
 * en anglais des États-Unis). Les noms de fichiers gardent leur format technique (2026-12-13).
 */
public final class Dates {
  public static final int FR = 0;
  public static final int UK = 1;
  public static final int US = 2;

  /** Style courant, mis à jour par I18n.load(). */
  private static volatile int style = FR;

  private Dates() {}

  /** Style pour une langue (anglais ou non) et la langue du téléphone. */
  public static int styleOf(boolean en, Locale sys) {
    if (!en) {
      return FR;
    }
    boolean us =
        sys != null && "en".equals(sys.getLanguage()) && "US".equals(sys.getCountry());
    return us ? US : UK;
  }

  /** Choisit le style courant (FR, UK ou US). */
  public static void use(int s) {
    style = s;
  }

  /** Style courant. */
  public static int style() {
    return style;
  }

  /** 13/12/2026 (FR, UK) ou 12/13/2026 (US). */
  public static String day(long t) {
    return fmt(style == US ? "MM/dd/yyyy" : "dd/MM/yyyy", t);
  }

  /** 13/12/2026 à 14:20, 13/12/2026 at 14:20 ou 12/13/2026 at 2:20 PM. */
  public static String dayTime(long t) {
    if (style == US) {
      return fmt("MM/dd/yyyy 'at' h:mm a", t);
    }
    return fmt(style == UK ? "dd/MM/yyyy 'at' HH:mm" : "dd/MM/yyyy 'à' HH:mm", t);
  }

  /** décembre 2026 ou December 2026. */
  public static String month(long t) {
    return fmt("LLLL yyyy", t);
  }

  /** Date « jj/mm/aaaa » du fichier radars (gardée telle quelle) remise au format courant. */
  public static String fromFr(String v) {
    if (v == null || !v.matches("\\d{2}/\\d{2}/\\d{4}")) {
      return v;
    }
    try {
      return day(new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).parse(v).getTime());
    } catch (java.text.ParseException e) {
      return v;
    }
  }

  private static String fmt(String pattern, long t) {
    Locale l = style == FR ? Locale.FRANCE : style == US ? Locale.US : Locale.UK;
    return new SimpleDateFormat(pattern, l).format(new Date(t));
  }
}
