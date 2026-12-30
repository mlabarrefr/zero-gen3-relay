import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.model.Translated;
import com.zerogen3.relay.web.PageLang;
import com.zerogen3.relay.web.Request;
import com.zerogen3.relay.web.WebServer;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Fichiers de langue (0.13.0) : textes de l'appli, langue servie à la page. */
public class LangTest {
  private static int fails = 0;
  private static final List<String> TWO = Arrays.asList("fr", "en");

  private static void ok(String what, boolean good) {
    System.out.println((good ? "OK   " : "ÉCHEC ") + what);
    fails += good ? 0 : 1;
  }

  private static Request ask(String path, String lang, String cookie, String accept) {
    Map<String, String> p = new HashMap<String, String>(), h = new HashMap<String, String>();
    if (lang != null) p.put("lang", lang);
    if (cookie != null) h.put("cookie", cookie);
    if (accept != null) h.put("accept-language", accept);
    return new Request("GET", path, p, h, null, true);
  }

  private static String pick(String lang, String cookie, String accept) {
    return PageLang.pick(ask("/", lang, cookie, accept), TWO, "fr");
  }

  public static void main(String[] a) throws Exception {
    ok("langues fournies : " + Lang.known(), Lang.known().size() >= 2 && Lang.known().get(0).equals("fr"));
    Lang.use("auto", Locale.FRANCE);
    ok("auto, téléphone français", Lang.now().equals("fr"));
    Lang.use("auto", new Locale("xx"));
    ok("auto, langue non fournie : anglais", Lang.now().equals("en"));
    Lang.use("fr", Locale.US);
    ok("choix avant le téléphone", Lang.now().equals("fr") && Lang.tr("connected").equals("Connectée"));
    ok("clé inconnue : affichée telle quelle", Lang.tr("inconnue").equals("inconnue"));
    ok("valeur mise dans le texte : " + Lang.spec("bikeRefusesPhoneStatus|133"), Lang.spec("bikeRefusesPhoneStatus|133").contains("(statut 133)"));
    StringBuilder s = new StringBuilder();
    BikeState.kv(s, "link", Translated.spec("connected"));
    ok("réponse dans chaque langue : " + s, s.toString().startsWith("\"link\":\"Connectée\",\"linkEn\":\"Connected\","));
    ok("nombres selon la langue", String.format(Lang.locale("fr"), "%.1f", 1.5).equals("1,5") && String.format(Lang.locale("en"), "%.1f", 1.5).equals("1.5"));

    ok("page : adresse d'abord", pick("en", "zgLang=fr", "fr-FR").equals("en"));
    ok("page : puis langue retenue", pick(null, "a=1; zgLang=en", "fr-FR").equals("en") && pick("de", "zgLang=zz", "fr-FR").equals("fr"));
    ok("page : puis téléphone", pick(null, null, "fr-FR,fr;q=0.9").equals("fr") && pick(null, null, "pt-PT").equals("en"));
    ok("page : sans indication, celle du relais", pick(null, null, null).equals("fr"));
    PageLang page = new PageLang(n -> Files.readAllBytes(Paths.get("assets/" + n)), TWO);
    String fr = body(page, "/", "zgLang=fr"), en = body(page, "/", "zgLang=en");
    ok("page française : sa langue seulement", fr.contains("\"odometer\": \"Compteur\"") && !fr.contains("\"Odometer\"") && fr.contains("<html lang=\"fr\">"));
    ok("page anglaise : sa langue seulement", en.contains("\"odometer\": \"Odometer\"") && !en.contains("\"Compteur\"") && en.contains("<html lang=\"en\">"));
    ok("rien à remplacer ne reste", !fr.contains("__PACK__") && !fr.contains("__LANG__") && !fr.contains("__T_"));
    ok("aucune balise dans les textes intégrés", !fr.substring(fr.indexOf("Object.entries(") + 15, fr.indexOf("\"langName\"") + 60000).contains("</script"));
    String sw = body(page, "/sw.js", "zgLang=en");
    ok("message hors ligne dans la langue", sw.contains("Relay out of reach") && !sw.contains("Relais hors") && !sw.contains("__T_"));
    ok("fichier de langue seul", body(page, "/lang/page.en.json", null).startsWith("{") && page.serve(ask("/lang/page.zz.json", null, null, null), "fr") == null);
    ok("textes de l'appli jamais envoyés", page.serve(ask("/lang/app.fr.json", null, null, null), "fr") == null);
    System.out.println("LangTest : " + fails + " échec(s)");
    if (fails > 0) System.exit(1);
  }

  private static String body(PageLang p, String path, String cookie) throws Exception {
    WebServer.Resp r = p.serve(ask(path, null, cookie, null), "fr");
    return new String(r.body, "UTF-8");
  }
}
