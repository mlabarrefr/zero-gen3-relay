package com.zerogen3.relay.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.service.Checks;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Langue, thème et unités de l'appli Android (réglages propres à ce téléphone). Langue et thème : «
 * auto » suit le téléphone, ou choix manuel. Unités : km/h ou mph, indépendantes de la langue.
 */
public final class I18n {
  private I18n() {}

  public static final String AUTO = "auto",
      LIGHT = "light",
      DARK = "dark",
      KMH = "kmh",
      MPH = "mph",
      CELSIUS = "c",
      FAHRENHEIT = "f";

  public static volatile boolean mph = false;

  private static SharedPreferences p(Context c) {
    return Checks.prefs(c);
  }

  public static String lang(Context c) {
    return p(c).getString("lang", AUTO);
  }

  /** Thème : réglable en mode autonome seulement ; sur un relais, celui du téléphone (0.12.4). */
  public static String theme(Context c) {
    return Checks.MODE_LOCAL.equals(Checks.mode(c)) ? p(c).getString("theme", AUTO) : AUTO;
  }

  public static String unit(Context c) {
    return p(c).getString("unit", KMH);
  }

  /** Température affichée sur la page : °C ou °F (0.11.15). */
  public static String temp(Context c) {
    return p(c).getString("temp", CELSIUS);
  }

  /** Taille de la page : 100, 115 ou 130 % ; anciens choix 85, 150 et 175 ramenés à ces valeurs. */
  public static String size(Context c) {
    String v = p(c).getString("size", "100");
    return "85".equals(v) ? "100" : "150".equals(v) || "175".equals(v) ? "130" : v;
  }

  /**
   * Choix du téléphone associé (0.12.4), « lang » ou « unit » : gardé s'il est connu et différent
   * du choix en cours ; vrai s'il a changé.
   */
  public static boolean follow(Context c, String key, String v) {
    boolean lang = "lang".equals(key);
    boolean known = lang ? Lang.known().contains(v) : KMH.equals(v) || MPH.equals(v);
    if (!known || v.equals(lang ? Lang.now() : (mph ? MPH : KMH))) {
      return false;
    }
    set(c, key, v);
    return true;
  }

  public static void set(Context c, String key, String v) {
    p(c).edit().putString(key, v).apply();
    load(c);
  }

  public static void load(final Context c) {
    if (Lang.known().isEmpty()) {
      Lang.load(
          new Lang.Source() {
            @Override
            public InputStream open(String name) throws IOException {
              return c.getAssets().open(name);
            }
          });
    }
    Lang.use(lang(c), Locale.getDefault());
    Dates.use(Locale.getDefault());
    mph = MPH.equals(unit(c));
  }

  static boolean dark(Context c) {
    String t = theme(c);
    if (DARK.equals(t)) {
      return true;
    }
    if (LIGHT.equals(t)) {
      return false;
    }
    return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
        == Configuration.UI_MODE_NIGHT_YES;
  }

  /** Texte d'une clé dans la langue de l'appli (assets/lang/app.xx.json). */
  public static String t(String key, Object... values) {
    return Lang.tr(key, values);
  }

  /** Vitesse affichée selon l'unité choisie (entrée en km/h). */
  static String speed(int kmh) {
    return mph ? Math.round(kmh / 1.609344) + " mph" : kmh + " km/h";
  }

  /** État de la liaison moto (clé et valeurs) dans la langue de l'appli. */
  public static String link(String spec) {
    return Lang.spec(spec);
  }
}
