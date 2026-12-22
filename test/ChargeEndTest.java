import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.ChargeLog;
import java.util.*;

/** Fin de charge sans débranchement (0.11.10) : lien moto et USB coupés, cible, heures sans relevé. */
public class ChargeEndTest {
  static int ok = 0, ko = 0;
  static final long S = 1000, M = 60 * S, H = 60 * M;
  static final long T0 = 16 * H + 5 * M; // 16:05 (heure fictive du jour)

  static void t(String n, boolean c) {
    if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); }
  }

  static ChargeLog fresh(final Map<String, String> m) {
    m.clear();
    return new ChargeLog(new Access.Store() {
      public String get(String k) { return m.get(k); }
      public void put(String k, String v) { if (v == null) m.remove(k); else m.put(k, v); }
    });
  }

  /** Charge suivie toutes les 5 s de T0 à end, % de from à to (atteint à full) ; cible lue. */
  static void charge(ChargeLog cl, long end, int from, int to, int target) {
    charge(cl, end, from, to, target, end);
  }

  static void charge(ChargeLog cl, long end, int from, int to, int target, long full) {
    cl.update(true, false, from, T0 - 10 * S);
    for (long t = T0; t <= end; t += 5 * S) {
      int soc = (int) Math.min(to, from + (to - from) * (t - T0) / (double) (full - T0));
      cl.update(true, true, soc, t);
      cl.target(target, soc, t);
    }
  }

  public static void main(String[] a) {
    Map<String, String> m = new HashMap<String, String>();
    long last = 17 * H + 52 * M + 55 * S; // dernière trame « en charge » du 21/12

    // 1. Journal du 21/12 : cible 90 % atteinte, puis lien (17:52:59) et USB (17:53:01) coupés
    ChargeLog cl = fresh(m);
    charge(cl, last, 66, 90, 90, 17 * H + 45 * M); // 90 % à 17:45
    t("lien coupé, USB présent : charge en cours", !cl.offline(false, true, 17 * H + 52 * M + 59 * S));
    t("cible atteinte + lien et USB coupés : close tout de suite", cl.offline(false, false, 17 * H + 53 * M + 6 * S));
    ChargeLog.Last l = cl.last();
    t("fin = dernière trame 17:52:55", l != null && l.exact && l.at == last);
    t("66 → 90 %", l.from == 66 && l.to == 90);
    t("durée 16:05 → 17:52:55 (107 min, pas 150)", l.durMs == last - T0);
    // 5 h après : contact mis pour débrancher
    long later = last + 5 * H;
    cl.update(true, false, 90, later);
    cl.update(false, false, 90, later + 30 * S);
    ChargeLog.Last l2 = cl.last();
    t("débranchement 5 h après : rien d'ajouté", l2.at == last && l2.durMs == l.durMs && l2.exact);
    t("pas de veille comptée : charge non rouverte", cl.current() == null);

    // 2. Coupure brève (5 s) de l'USB et du lien, cible non atteinte : la charge continue
    cl = fresh(m);
    charge(cl, T0 + 30 * M, 40, 60, 90);
    long cut = T0 + 30 * M + 2 * S;
    t("coupure : pas de clôture immédiate sans cible", !cl.offline(false, false, cut));
    t("USB revenu 5 s après : charge en cours", !cl.offline(false, true, cut + 5 * S) && cl.current() != null);
    t("nouvelle coupure 59 s : charge en cours", !cl.offline(false, false, cut + 10 * S) && !cl.offline(false, false, cut + 69 * S));
    t("coupure 1 min : charge close", cl.offline(false, false, cut + 70 * S + S));
    l = cl.last();
    t("cible non atteinte : fin = dernière trame", l.at == T0 + 30 * M && l.to == 60);

    // 3. Cible atteinte moins d'une minute avant la coupure : délai de 1 min
    cl = fresh(m);
    charge(cl, T0 + 20 * M, 70, 80, 80);
    long lost = T0 + 20 * M + 5 * S;
    t("cible atteinte depuis 5 s : attente", !cl.offline(false, false, lost) && !cl.offline(false, false, lost + 30 * S));
    t("puis 1 min de coupure : close", cl.offline(false, false, lost + M));

    // 4. Cible inconnue (trame non lue) : règle de 1 min
    cl = fresh(m);
    charge(cl, T0 + 10 * M, 50, 55, -1);
    lost = T0 + 10 * M + 3 * S;
    t("cible inconnue : attente", !cl.offline(false, false, lost));
    t("cible inconnue : close après 1 min", cl.offline(false, false, lost + M));

    // 5. Relais éteint pendant la charge, contact mis 5 h après : fin = dernière trame
    cl = fresh(m);
    charge(cl, T0 + 40 * M, 30, 70, 90);
    later = T0 + 40 * M + 5 * H;
    cl.update(true, false, 85, later); // moto finie, encore branchée
    cl.update(false, false, 85, later + M);
    l = cl.last();
    t("relais éteint : fin = dernière trame, pas l'heure du contact", l.at == T0 + 40 * M);
    t("relais éteint : durée sans les 5 h", l.durMs == 40 * M);
    t("relais éteint : % le plus élevé constaté", l.to == 85);

    // 6. Recharge après la clôture : nouvelle charge
    cl = fresh(m);
    charge(cl, T0 + 10 * M, 60, 70, 70, T0 + 5 * M);
    cl.offline(false, false, T0 + 10 * M + 5 * S);
    long first = cl.last().at;
    cl.update(true, true, 71, T0 + 2 * H);
    int[] cur = cl.current();
    t("recharge après clôture : nouvelle charge depuis 70 %", cur != null && cur[0] == 70);
    cl.update(true, true, 75, T0 + 2 * H + 5 * S);
    cl.update(false, false, 75, T0 + 2 * H + 10 * S);
    t("nouvelle charge enregistrée à part", cl.last().at != first && cl.last().from == 70);

    // 7. Hors charge : coupure sans effet
    cl = fresh(m);
    cl.update(false, false, 50, T0);
    t("hors charge : rien", !cl.offline(false, false, T0 + 2 * M) && cl.last() == null);

    System.out.println("ChargeEndTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
