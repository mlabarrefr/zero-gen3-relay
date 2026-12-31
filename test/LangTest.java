import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.DashLetters;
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

    ok("Sacré-Cœur, Œuvre, ŒUVRE", Proto.dashText("Sacré-Cœur").equals("Sacré-Coeur") && Proto.dashText("Œuvre ŒUVRE").equals("Oeuvre OEUVRE"));
    ok("Łódź Plzeň", Proto.dashText("Łódź Plzeň").equals("Lódz Plzen"));
    ok("lettres à essayer sur la moto : inchangées", Proto.dashText("ß ä ö ü ñ å ø æ é ç").equals("ß ä ö ü ñ å ø æ é ç"));
    ok("accent séparé de sa lettre : réuni", Proto.dashText("e\u0301t\u0065\u0301").equals("été"));
    ok("symboles toujours retirés", Proto.dashText("⚠ Radar ▲").equals("Radar"));
    StringBuilder lost = new StringBuilder();
    for (String l : Lang.known()) {
      Lang.use(l, Locale.FRANCE);
      for (char c = 0x100; c < 0x180; c++) {
        String to = DashLetters.fold(String.valueOf(c));
        if (to.isEmpty() || to.charAt(0) > 'z') lost.append(c);
      }
    }
    Lang.use("fr", Locale.FRANCE);
    ok("aucune lettre européenne perdue " + lost, lost.length() == 0);
    byte[] raw = Proto.navRaw(1, 300, "A œ B", 5000, 0), plain = Proto.navPayload(1, 300, "A œ B", "", 5000, 0);
    ok("essai : texte envoyé tel quel", new String(raw, 6, raw[5], "UTF-8").equals("A œ B") && new String(plain, 6, plain[5], "UTF-8").equals("A oe B"));
    ok("essai : lettres seulement", DashLetters.testable("A œ B") && !DashLetters.testable("⚠ A") && !DashLetters.testable("A\nB") && !DashLetters.testable(""));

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
    ok("textes de l'appli jamais envoyés", page.serve(ask("/lang/app.fr.json", null, null, null), "fr") == null && page.serve(ask("/lang/dash.fr.json", null, null, null), "fr") == null);
    System.out.println("LangTest : " + fails + " échec(s)");
    if (fails > 0) System.exit(1);
  }

  private static String body(PageLang p, String path, String cookie) throws Exception {
    WebServer.Resp r = p.serve(ask(path, null, cookie, null), "fr");
    return new String(r.body, "UTF-8");
  }
}
