package com.zerogen3.relay.model;

/** Langue des textes du modèle (Java pur) : suit celle de l'appli, mise à jour par I18n.load(). */
public final class Lang {
  private Lang() {}

  /** Vrai : anglais. */
  public static volatile boolean en = !"fr".equals(java.util.Locale.getDefault().getLanguage());

  /** Texte dans la langue courante. */
  public static String tr(String fr, String english) {
    return en ? english : fr;
  }
}
