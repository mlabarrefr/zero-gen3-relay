import com.zerogen3.relay.web.Router;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chaque appel de la page iPhone (api('/api/…') sans données = GET, avec données = POST ; fetch avec
 * method: 'POST' ; données null = GET) doit correspondre à une route du relais avec la bonne méthode.
 */
public class ApiMethodsTest {
  public static void main(String[] a) throws Exception {
    String page = new String(Files.readAllBytes(Paths.get("page.html")), StandardCharsets.UTF_8);
    Router r = new Router(null);
    r.init(null);
    int ok = 0;
    int ko = 0;
    Matcher m = Pattern.compile("api\\('(/api/[^']+)'(\\s*,\\s*[^)]+)?\\)").matcher(page);
    while (m.find()) {
      String method = m.group(2) != null && !m.group(2).trim().startsWith(", null") ? "POST" : "GET";
      if (check(r, method, m.group(1))) { ok++; } else { ko++; }
    }
    Matcher f = Pattern.compile("fetch\\('(/api/[^']+)'\\s*(,\\s*\\{([^}]*)\\})?").matcher(page);
    while (f.find()) {
      String method = f.group(3) != null && f.group(3).contains("POST") ? "POST" : "GET";
      if (check(r, method, f.group(1))) { ok++; } else { ko++; }
    }
    System.out.println("ApiMethodsTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0 || ok == 0) { System.exit(1); }
  }

  static boolean check(Router r, String method, String path) {
    if (path.equals("/api/pair")) { return true; }   // association : traitée avant les routes
    int q = path.indexOf('?');                        // paramètres : hors du chemin de la route
    boolean good = r.match(method, q < 0 ? path : path.substring(0, q)) == Router.FOUND;
    if (!good) { System.out.println("ÉCHEC " + method + " " + path); }
    return good;
  }
}
