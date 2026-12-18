import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.GuideRun;
import com.zerogen3.relay.model.Journal;
import java.util.*;

/** 0.11.7 : météo par trajet (pluie, vent, vent de face ou de dos selon le cap). */
public class TripWeatherTest {
  static int ok = 0, ko = 0;
  static void t(String n, boolean c, Object info) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n + " " + info); } }
  static Access.Store store() {
    final Map<String, String> m = new HashMap<String, String>();
    return new Access.Store() { public String get(String k) { return m.get(k); } public void put(String k, String v) { if (v == null) m.remove(k); else m.put(k, v); } };
  }
  /** Trajet vers le nord (lat croissante) puis demi-tour vers le sud ; vent du nord 20 km/h. */
  static Journal.Trip trip(double northKm, double southKm, double windFrom, double rain15) {
    Journal j = new Journal(store());
    j.power(true, 0);
    long now = 0; double odo = 100, lat = 45.0, lon = 1.0;
    j.bike(false, 90, odo, 1000, 40, "", -1);
    j.weather(rain15, 20, windFrom);
    int n = (int) Math.round(northKm * 10), s = (int) Math.round(southKm * 10);
    for (int i = 0; i < n + s; i++) {
      now = 2000 + i * 9000L; odo += 0.1;
      lat += (i < n ? 1 : -1) * 0.1 / 111.2;
      j.bike(false, 90 - i / 20, odo, now, 40, "", -1);
      j.move(lat, lon);
      if (i == n / 2) j.weather(0, 10, windFrom); // second relevé : vent plus faible
    }
    j.power(false, now + 1000);
    return j.trips().get(0);
  }
  public static void main(String[] a) {
    Journal.Trip x = trip(5, 0, 0, 0.5);
    t("pluie : cumul 0,5 mm, max 2 mm/h", Math.abs(x.rainMm - 0.5) < 0.01 && Math.abs(x.rainMax - 2.0) < 0.01, x.rainMm + " " + x.rainMax);
    t("vent moyen 15 km/h, du nord", x.windKmh == 15 && (x.windDir == 0 || x.windDir == 360), x.windKmh + " " + x.windDir);
    t("vers le nord, vent du nord : de face ≈ 15 km/h", x.windHead > 13 && x.windHead < 17, x.windHead);
    Journal.Trip y = trip(0.001, 5, 0, 0);
    t("vers le sud, vent du nord : de dos (négatif)", y.windHead < -8, y.windHead);
    Journal.Trip z = trip(5, 0, 90, 0);
    t("vent d'est sur un trajet nord : de côté (≈ 0)", Math.abs(z.windHead) < 1, z.windHead);
    t("pas de pluie : 0 mm", z.rainMm == 0, z.rainMm);
    Journal j = new Journal(store());
    j.power(true, 0); j.bike(false, 80, 10, 1000, 40, "", -1); j.bike(false, 78, 15, 600000, 40, "", -1); j.power(false, 601000);
    Journal.Trip w = j.trips().get(0);
    t("sans relevé météo : champs vides", Double.isNaN(w.rainMm) && w.windKmh < 0, w.rainMm);
    t("énergie lue à côté (0.11.1)", Double.isNaN(w.kwhOut), w.kwhOut);
    // trajets guidés : durée prévue par Maps, durée réelle
    GuideRun g = new GuideRun();
    t("aucun guidage : rien", g.end(5000, true) == null, "");
    g.begin(0, 18, 7600); g.begin(60000, 17, 7000);
    String l = g.end(21 * 60000L, true);
    t("guidage : 18 min prévues, 7,6 km, 21 min réelles, arrivé", "0|18|7.6|21|1".equals(l), l);
    t("terminé : plus rien à enregistrer", g.end(30 * 60000L, false) == null, "");
    Journal jg = new Journal(store());
    jg.addGuided(l); jg.addGuided("x|y"); jg.addGuided("1000|10|3.2|14|0");
    t("journal : 2 trajets guidés relus, ligne abîmée ignorée", jg.guided().size() == 2 && jg.guided().get(1)[2] == 32 && jg.guided().get(1)[4] == 0, jg.guided().size());
    System.out.println("TripWeatherTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
