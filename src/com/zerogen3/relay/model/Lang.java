package com.zerogen3.relay.model;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Textes de l'appli (0.13.0). Le code ne contient que des clés ; les textes sont dans les fichiers
 * assets/lang/app.xx.json, un par langue, qui ne quittent jamais le relais. Java pur, testé sur
 * ordinateur.
 */
public final class Lang {
  /** Fichiers de l'appli (assets). */
  public interface Source {
    /** Contenu d'un fichier, null s'il n'existe pas. */
    InputStream open(String name) throws IOException;
  }

  /** Langue du code et des textes échangés avec d'anciennes pages. */
  public static final String FR = "fr";

  /** Langue proposée quand celle du téléphone n'est pas fournie. */
  public static final String EN = "en";

  private static final String LIST = "lang/langs.txt";

  private static volatile Map<String, Map<String, String>> packs =
      new HashMap<String, Map<String, String>>();
  private static volatile Map<String, Map<String, String>> dash =
      new HashMap<String, Map<String, String>>();
  private static volatile List<String> known = new ArrayList<String>();
  private static volatile String now = EN;

  /** Langue imposée le temps d'un Translated.of(), sinon celle de l'appli. */
  private static final ThreadLocal<String> FORCED = new ThreadLocal<String>();

  static {
    load(
        new Source() {
          @Override
          public InputStream open(String name) {
            return Lang.class.getResourceAsStream("/assets/" + name);
          }
        });
    use(null, Locale.getDefault());
  }

  private Lang() {}

  /** Lit la liste des langues, puis leurs fichiers ; sans effet si un fichier manque. */
  public static void load(Source files) {
    try {
      Map<String, Map<String, String>> read = new HashMap<String, Map<String, String>>();
      Map<String, Map<String, String>> letters = new HashMap<String, Map<String, String>>();
      List<String> codes = new ArrayList<String>();
      for (String code : text(files.open(LIST)).trim().split("\\s+")) {
        codes.add(code);
        read.put(code, LangFile.parse(text(files.open("lang/app." + code + ".json"))));
        letters.put(code, LangFile.parse(text(files.open("lang/dash." + code + ".json"))));
      }
      packs = read;
      dash = letters;
      known = codes;
    } catch (IOException e) {
      known = new ArrayList<String>(packs.keySet());
    }
  }

  private static String text(InputStream in) throws IOException {
    if (in == null) {
      throw new IOException(LIST);
    }
    try (InputStream file = in) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] b = new byte[8192];
      for (int n = file.read(b); n > 0; n = file.read(b)) {
        out.write(b, 0, n);
      }
      return out.toString("UTF-8");
    }
  }

  /** Équivalent d'une lettre pour le tableau de bord dans la langue de l'appli, ou null. */
  static String dash(char c) {
    Map<String, String> table = dash.get(now);
    return table == null ? null : table.get(String.valueOf(c));
  }

  /** Langues fournies avec l'appli, français d'abord. */
  public static List<String> known() {
    return new ArrayList<String>(known);
  }

  /** Langue de l'appli : le choix fait, sinon celle du téléphone, sinon l'anglais. */
  public static void use(String choice, Locale phone) {
    String own = phone.getLanguage();
    now = known.contains(choice) ? choice : known.contains(own) ? own : EN;
  }

  /** Langue de l'appli. */
  public static String now() {
    return now;
  }

  /** Langue des textes demandés par ce fil. */
  static String current() {
    String f = FORCED.get();
    return f == null ? now : f;
  }

  /** Impose une langue au fil en cours, ou rien (null). */
  static void force(String lang) {
    if (lang == null) {
      FORCED.remove();
    } else {
      FORCED.set(lang);
    }
  }

  /** Texte d'une clé dans la langue courante ; {0}, {1}… remplacés par les valeurs. */
  public static String tr(String key, Object... values) {
    return in(current(), key, values);
  }

  /** Texte d'une clé dans une langue donnée ; la clé elle-même si elle est inconnue. */
  public static String in(String lang, String key, Object... values) {
    Map<String, String> pack = packs.get(lang);
    String t = pack == null ? null : pack.get(key);
    if (t == null) {
      return key;
    }
    for (int i = 0; i < values.length; i++) {
      t = t.replace("{" + i + "}", String.valueOf(values[i]));
    }
    return t;
  }

  /** Clé suivie de ses valeurs, « clé|valeur » : états gardés sans langue (liaison moto). */
  public static String spec(String spec) {
    String[] p = spec.split("\\|");
    return tr(p[0], (Object[]) java.util.Arrays.copyOfRange(p, 1, p.length));
  }

  /** Format des nombres et des dates d'une langue. */
  public static Locale locale(String lang) {
    return Locale.forLanguageTag(in(lang, "locale"));
  }

  /** Format des nombres et des dates de la langue courante. */
  public static Locale locale() {
    return locale(current());
  }
}
