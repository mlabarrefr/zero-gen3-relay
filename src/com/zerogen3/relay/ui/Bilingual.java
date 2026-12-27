package com.zerogen3.relay.ui;

/**
 * Texte du relais en français et en anglais (0.11.16) : la page peut être dans une autre langue que
 * l'appli du relais, elle choisit la sienne.
 */
public final class Bilingual {
  /** Texte vide. */
  public static final Bilingual NONE = new Bilingual("", "");

  public final String fr;
  public final String en;

  /** Texte à produire dans les deux langues. */
  public interface Text {
    /** Texte dans la langue demandée à I18n.t(). */
    String get();
  }

  /** Texte déjà connu dans les deux langues. */
  public Bilingual(String fr, String en) {
    this.fr = fr;
    this.en = en;
  }

  /** Produit le texte en français, puis en anglais. */
  public static Bilingual of(Text t) {
    try {
      I18n.force(Boolean.FALSE);
      String fr = t.get();
      I18n.force(Boolean.TRUE);
      return new Bilingual(fr, t.get());
    } finally {
      I18n.force(null);
    }
  }

  /** Texte dans la langue de l'appli (journal, écrans du relais). */
  public String own() {
    return I18n.en ? en : fr;
  }
}
