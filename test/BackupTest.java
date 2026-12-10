import com.zerogen3.relay.model.Backup;
import java.lang.reflect.*;
import java.util.*;

/** Sauvegarde : mot de passe, chiffrement, contenu, noms et rétention, chemins restaurables. */
public class BackupTest {
  static int ok = 0, ko = 0;
  static void check(String what, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC : " + what); } }
  @SuppressWarnings("unchecked")
  public static void main(String[] a) throws Exception {
    // mot de passe
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < 200; i++) {
      String p = Backup.newPassword(10);
      check("longueur 10", p.length() == 10);
      check("pas de caractère ambigu", !p.matches(".*[0O1lI].*"));
      seen.add(p);
    }
    check("mots de passe différents", seen.size() == 200);
    // aller-retour complet
    Backup.Snapshot s = new Backup.Snapshot();
    s.app = "0.9.16"; s.at = 1765350000000L;
    s.prefs.put("mode", "relay"); s.prefs.put("radarsCount", 3456); s.prefs.put("radarsCheckedAt", 1765000000000L);
    s.prefs.put("legacyHttp", true); s.prefs.put("ratio", 1.5f);
    s.prefs.put("jr.t", "a|b \"guillemets\" \\ é ✓\nligne"); s.prefs.put("bkPass", "K7mP4xQ9rT");
    byte[] bin = new byte[70000]; new Random(1).nextBytes(bin);
    s.files.put("tls/ca.p12", bin); s.files.put("radars.csv", "id;lat;lon\n1;44.8;-0.5\n".getBytes("UTF-8"));
    long t0 = System.currentTimeMillis();
    byte[] f = Backup.write(s, "K7mP4xQ9rT");
    long enc = System.currentTimeMillis() - t0;
    check("en-tête ZGRB1", new String(f, 0, 5, "US-ASCII").equals("ZGRB1"));
    check("contenu non lisible en clair", !new String(f, "ISO-8859-1").contains("relay") && !new String(f, "ISO-8859-1").contains("radars"));
    Backup.Snapshot r = Backup.read(f, "K7mP4xQ9rT");
    check("version d'appli", "0.9.16".equals(r.app) && r.at == s.at);
    check("préférences identiques (types compris)", r.prefs.equals(s.prefs) && r.prefs.get("radarsCount") instanceof Integer
          && r.prefs.get("radarsCheckedAt") instanceof Long && r.prefs.get("legacyHttp") instanceof Boolean && r.prefs.get("ratio") instanceof Float);
    check("fichiers identiques", Arrays.equals(r.files.get("tls/ca.p12"), bin) && new String(r.files.get("radars.csv"), "UTF-8").contains("44.8"));
    // mauvais mot de passe, fichier modifié, autre fichier
    try { Backup.read(f, "K7mP4xQ9rU"); check("mauvais mot de passe refusé", false); } catch (Backup.BadPassword e) { check("mauvais mot de passe refusé", e.getMessage().contains("incorrect")); }
    byte[] g = f.clone(); g[g.length - 20] ^= 1;
    try { Backup.read(g, "K7mP4xQ9rT"); check("fichier modifié refusé", false); } catch (Backup.BadPassword e) { check("fichier modifié refusé", true); }
    try { Backup.read("pas une sauvegarde du tout, juste du texte".getBytes(), "x"); check("autre fichier refusé", false); } catch (Backup.BadPassword e) { check("autre fichier refusé", e.getMessage().contains("pas une sauvegarde")); }
    check("deux chiffrements différents (sel et iv aléatoires)", !Arrays.equals(f, Backup.write(s, "K7mP4xQ9rT")));
    // PBKDF2 : vecteur de référence RFC 7914 (PBKDF2-HMAC-SHA256, "passwd"/"salt", 1 itération)
    Method dk = Backup.class.getDeclaredMethod("deriveKey", String.class, byte[].class, int.class); dk.setAccessible(true);
    byte[] k = (byte[]) dk.invoke(null, "passwd", "salt".getBytes(), 1);
    StringBuilder hx = new StringBuilder(); for (byte b : k) hx.append(String.format("%02x", b));
    check("PBKDF2 conforme (RFC 7914)", hx.toString().startsWith("55ac046e56e3089fec1691c22544b605"));
    // noms et rétention
    String n = Backup.fileName(1765350000000L, TimeZone.getTimeZone("Europe/Paris"));
    check("nom daté", n.equals("zgr-sauvegarde-20251210-080000.zgrb"));
    List<String> names = new ArrayList<>(Arrays.asList("zgr-sauvegarde-20261201-100000.zgrb", "zgr-sauvegarde-20261205-100000.zgrb", "photo.jpg",
        "zgr-sauvegarde-20261203-100000.zgrb", "zgr-sauvegarde-20261210-100000.zgrb", "zgr-sauvegarde-20261209-100000.zgrb", "zgr-sauvegarde-20261207-100000.zgrb"));
    List<String> del = Backup.toDelete(names, 5);
    check("rétention : seule la plus ancienne supprimée", del.equals(Collections.singletonList("zgr-sauvegarde-20261201-100000.zgrb")));
    check("rétention : rien à supprimer sous 5", Backup.toDelete(names.subList(0, 3), 5).isEmpty());
    System.out.println("chiffrement (120 000 itérations) : " + enc + " ms, fichier " + f.length + " octets");
    System.out.println("BackupTest : " + ok + " OK, " + ko + " échec(s)"); if (ko > 0) System.exit(1);
  }
}
