package com.zerogen3.relay.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.service.Checks;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Langue, thème et unités de l'appli Android (réglages propres à ce téléphone). Langue et thème : «
 * auto » suit le téléphone, ou choix manuel. Unités : km/h ou mph, indépendantes de la langue.
 */
public final class I18n {
  private I18n() {}

  public static final String AUTO = "auto",
      FR = "fr",
      EN = "en",
      LIGHT = "light",
      DARK = "dark",
      KMH = "kmh",
      MPH = "mph",
      CELSIUS = "c",
      FAHRENHEIT = "f";

  /** Langue effective (mise à jour par load()). */
  public static volatile boolean en = !"fr".equals(Locale.getDefault().getLanguage());

  public static volatile boolean mph = false;

  /** Langue imposée le temps d'un Bilingual.of(), sinon celle de l'appli. */
  private static final ThreadLocal<Boolean> FORCED = new ThreadLocal<Boolean>();

  /** Impose l'anglais (vrai), le français (faux) ou rien (null) au fil en cours. */
  static void force(Boolean english) {
    if (english == null) {
      FORCED.remove();
    } else {
      FORCED.set(english);
    }
  }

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
    boolean known = lang ? FR.equals(v) || EN.equals(v) : KMH.equals(v) || MPH.equals(v);
    if (!known || v.equals(lang ? (en ? EN : FR) : (mph ? MPH : KMH))) {
      return false;
    }
    set(c, key, v);
    return true;
  }

  public static void set(Context c, String key, String v) {
    p(c).edit().putString(key, v).apply();
    load(c);
  }

  public static void load(Context c) {
    String l = lang(c);
    en = AUTO.equals(l) ? !"fr".equals(Locale.getDefault().getLanguage()) : EN.equals(l);
    Lang.en = en;
    Dates.use(Dates.styleOf(en, Locale.getDefault()));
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

  /** Texte dans la langue effective. */
  public static String t(String fr, String english) {
    Boolean forced = FORCED.get();
    return (forced == null ? en : forced) ? english : fr;
  }

  /** Vitesse affichée selon l'unité choisie (entrée en km/h). */
  static String speed(int kmh) {
    return mph ? Math.round(kmh / 1.609344) + " mph" : kmh + " km/h";
  }

  // Messages d'état produits par la liaison Bluetooth (en français dans le code, traduits à
  // l'affichage)
  private static final Map<String, String> LINK = new HashMap<String, String>();

  static {
    LINK.put("Moto libérée (reprise à la demande)", "Bike released (resume on request)");
    LINK.put("Pas de Bluetooth sur ce téléphone", "No Bluetooth on this phone");
    LINK.put("Bluetooth désactivé", "Bluetooth is off");
    LINK.put("Recherche de la moto (ZERO_…)", "Searching for the bike (ZERO_…)");
    LINK.put("Moto introuvable, nouvel essai", "Bike not found, retrying");
    LINK.put("Connexion à la moto…", "Connecting to the bike…");
    LINK.put("Moto hors de portée, nouvel essai", "Bike out of range, retrying");
    LINK.put("Moto injoignable, nouvel essai", "Bike unreachable, retrying");
    LINK.put(
        "Service FEFB absent (ce n'est pas une Zero Gen3 ?)",
        "FEFB service missing (not a Zero Gen3?)");
    LINK.put(
        "Appairage requis : saisir le code affiché sur le tableau de bord",
        "Pairing required: enter the code shown on the dashboard");
    LINK.put("Appairage échoué ou refusé", "Pairing failed or refused");
    LINK.put("Arrêt : batterie du téléphone faible", "Stopped: phone battery low");
    LINK.put("Veille : contact coupé, moto injoignable", "Standby: ignition off, bike unreachable");
    LINK.put("Connectée", "Connected");
    LINK.put("Démarrage…", "Starting…");
  }

  public static String link(String fr) {
    if (!en || fr == null) {
      return fr;
    }
    String e = LINK.get(fr);
    return e != null
        ? e
        : fr.replace("La moto refuse ce téléphone (statut", "The bike refuses this phone (status");
  }
}
