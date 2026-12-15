import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.CounterCapacity;
import com.zerogen3.relay.model.Journal;
import java.util.*;
/** Valeurs ajoutées aux trajets, suppression d'un trajet, capacité d'après le compteur (0.10.4). */
public class TripStatsTest {
  static int ok=0, ko=0; static void t(String n, boolean c){ if(c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  public static void main(String[] a){
    final Map<String,String> m = new HashMap<String,String>();
    Access.Store st = new Access.Store(){ public String get(String k){return m.get(k);} public void put(String k,String v){ if(v==null) m.remove(k); else m.put(k,v);} };
    Journal j = new Journal(st); long S=1000, M=60000;
    // trajet : arrêt 2 min, roulage 10 min (pointe 104 km/h), changement de mode, compteur 366 → 367
    j.power(true, 0);
    j.bike(false, 88, 5373.0, 10*S, 0, "Street", 366); j.temp(10.3);
    for (long s = 10; s < 130; s += 5) j.bike(false, 88, 5373.0, s*S, 0, "Street", 366);
    for (long s = 130; s < 730; s += 5) j.bike(false, 84, 5380.0, s*S, s == 400 ? 104 : 60, s >= 500 ? "Eco" : "Street", s >= 600 ? 367 : 366);
    j.temp(13.8); j.bike(false, 78, 5393.0, 730*S, 0, "Eco", 367); j.power(false, 735*S);
    Journal.Trip x = j.trips().get(0);
    t("vitesse max 104 : " + x.vmax, x.vmax == 104);
    t("en mouvement ≈ 10 min : " + x.movingS, Math.abs(x.movingS - 600) <= 5);
    t("à l'arrêt ≈ 2 min : " + x.stopS, Math.abs(x.stopS - 120) <= 5);
    t("mode Street, 1 changement", "Street".equals(x.mode) && x.modeChanges == 1);
    t("température 10,3 → 13,8", x.temp0 == 10.3 && x.temp1 == 13.8);
    t("compteur 366 → 367", x.kwh0 == 366 && x.kwh1 == 367);
    t("kilométrage 5373 → 5393", x.odo0 == 5373.0 && x.odo1 == 5393.0);
    // ancien format (avant 0.10.4) toujours lu
    m.put("jr.t", m.get("jr.t") + "1000|2000|5.0|60|55|10|8.0|1|100\n");
    Journal.Trip old = j.trips().get(1);
    t("ancien trajet lu, sans détail", j.trips().size() == 2 && old.km == 5.0 && old.vmax == -1 && old.kwh0 == -1);
    // suppression
    t("suppression d'un trajet", j.removeTrip(1000) && j.trips().size() == 1 && j.trips().get(0).vmax == 104);
    t("trajet inconnu : refus", !j.removeTrip(42));
    // capacité : trajets enchaînés (compteur continu) 3 kWh pour 22 %
    Journal k = new Journal(new Access.Store(){ Map<String,String> q = new HashMap<String,String>(); public String get(String kk){return q.get(kk);} public void put(String kk,String v){ if(v==null) q.remove(kk); else q.put(kk,v);} });
    trip(k, 0, 88, 78, 366, 367); trip(k, 100, 76, 66, 367, 369);
    CounterCapacity c = CounterCapacity.of(k.trips());
    t("3 kWh, 20 %, 2 trajets", c.kwh() == 3 && c.pct() == 20 && c.trips() == 2);
    t("capacité 15 kWh : " + c.capKwh(), Math.abs(c.capKwh() - 15) < 1e-9);
    t("marge large (en cours d'estimation) : " + c.marginPct(), c.marginPct() > 30 && !c.settled());
    // beaucoup de trajets enchaînés : marge sous 5 %
    Journal g = new Journal(new Access.Store(){ Map<String,String> q = new HashMap<String,String>(); public String get(String kk){return q.get(kk);} public void put(String kk,String v){ if(v==null) q.remove(kk); else q.put(kk,v);} });
    int e = 0;
    for (int i = 0; i < 20; i++) { trip(g, i * 100, 90, 60, e, e + 4); e += 4; }
    CounterCapacity cg = CounterCapacity.of(g.trips());
    t("80 kWh pour 600 % : 13,3 kWh ±" + cg.marginPct(), Math.abs(cg.capKwh() - 13.333) < 0.01 && cg.settled());
    System.out.println("TripStatsTest : " + ok + " OK, " + ko + " échec(s)"); if (ko>0) System.exit(1);
  }
  static void trip(Journal j, long t0, int from, int to, int k0, int k1) {
    long M = 60000;
    j.power(true, t0*M); j.bike(false, from, 1000.0 + t0, t0*M + 1000, 0, "", k0);
    j.bike(false, to, 1020.0 + t0, t0*M + 30*M, 50, "", k1); j.power(false, t0*M + 30*M + 5000);
  }
}
