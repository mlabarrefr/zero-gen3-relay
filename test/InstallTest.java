import com.zerogen3.relay.web.Pages;

/** Page d'installation (0.12.1) : étapes choisies selon le téléphone. */
public class InstallTest {
  static int bad = 0;

  static void ok(boolean c, String m) {
    System.out.println((c ? "OK " : "KO ") + m);
    if (!c) bad++;
  }

  public static void main(String[] a) {
    String ip = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X) Safari/604.1";
    String an = "Mozilla/5.0 (Linux; Android 14; K) Chrome/140.0 Mobile Safari/537.36";
    ok("iphone".equals(Pages.phone(null, ip)), "iPhone reconnu");
    ok("android".equals(Pages.phone(null, an)), "Android reconnu");
    ok("android".equals(Pages.phone("android", ip)), "lien vers les étapes Android");
    ok("iphone".equals(Pages.phone("iphone", an)), "lien vers les étapes iPhone");
    ok("iphone".equals(Pages.phone(null, null)), "navigateur inconnu : iPhone");
    ok("android".equals(Pages.phone("'><script>", an)), "valeur inconnue ignorée");
    System.out.println(bad + " ÉCHEC");
  }
}
