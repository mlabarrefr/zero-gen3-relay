import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.Recovery;
import java.util.*;

/** 0.11.9 : code de secours (règles, choix unique, vérification, empreinte). */
public class RecoveryTest {
  static int ok = 0, ko = 0;
  static void t(String n, boolean c, Object info) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n + " " + info); } }
  public static void main(String[] a) {
    final Map<String, String> m = new HashMap<String, String>();
    Access.Store st = new Access.Store() { public String get(String k) { return m.get(k); } public void put(String k, String v) { if (v == null) m.remove(k); else m.put(k, v); } };
    for (String bad : new String[] {"12345", "123456789", "12a456", "000000", "1111111", "123456", "23456789", "987654", "543210", ""})
      t("refusé : " + bad, Recovery.refusal(bad) != null, Recovery.refusal(bad));
    for (String good : new String[] {"121212", "123123", "120934", "551203", "13572468", "11223344", "908172"})
      t("accepté : " + good, Recovery.refusal(good) == null, Recovery.refusal(good));
    t("aucun code au départ", !Recovery.isSet(st) && Recovery.setAt(st) == 0, "");
    t("vérification sans code : non", !Recovery.check(st, "120934"), "");
    t("choix refusé si code faible", Recovery.set(st, "123456", 1000) != null && !Recovery.isSet(st), "");
    t("choix accepté", Recovery.set(st, "120934", 5000) == null && Recovery.isSet(st) && Recovery.setAt(st) == 5000, "");
    t("jamais en clair", !m.values().contains("120934"), m.keySet());
    t("bon code : ouvert", Recovery.check(st, "120934") && Recovery.check(st, " 120934 "), "");
    t("mauvais code : non", !Recovery.check(st, "120935") && !Recovery.check(st, ""), "");
    String again = Recovery.set(st, "551203", 9000);
    t("deuxième choix refusé (définitif)", again != null && again.contains("déjà choisi") && Recovery.check(st, "120934") && !Recovery.check(st, "551203") && Recovery.setAt(st) == 5000, again);
    final Map<String, String> m2 = new HashMap<String, String>();
    Access.Store st2 = new Access.Store() { public String get(String k) { return m2.get(k); } public void put(String k, String v) { if (v == null) m2.remove(k); else m2.put(k, v); } };
    Recovery.set(st2, "120934", 1);
    t("sel différent : empreintes différentes", !m.get("rcHash").equals(m2.get("rcHash")), "");
    System.out.println("RecoveryTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
