import com.zerogen3.relay.model.*;
import com.zerogen3.relay.ui.*;
import java.util.*;

/** Dernière position de la moto (0.11.16). */
public class ParkingTest {
  static int ko = 0;
  static void ck(String n, boolean v) { System.out.println((v ? "OK  " : "ÉCHEC ") + n); if (!v) ko++; }
  static final Map<String, String> M = new HashMap<String, String>();
  /** Même enchaînement que BikeRecorder : relu au démarrage, gardé si changé. */
  static class P { final Parking p = new Parking(M.get("parkPos")); String json() { return p.json(); }
    void sv() { String v = p.toSave(); if (v != null) M.put("parkPos", v); }
    void ride(Parking.Spot f, float c, Parking.Spot b, Parking.Spot d, long n) { p.ride(f, c, b, d, n); sv(); } void off(long n) { p.off(n); sv(); } }
  static Parking.Spot s(double la, double lo, long at) { return new Parking.Spot(la, lo, at); }
  static boolean has(P p, String t) { return p.json().contains(t); }
  public static void main(String[] a) {
    long t = 1_000_000_000L;
    P p = new P();
    ck("rien au départ", p.json().isEmpty());
    p.off(t);
    ck("chargeur débranché sans moto connectée : rien d'enregistré", p.json().isEmpty());
    p.ride(s(44.1, -0.1, t), 12.4f, null, null, t);
    ck("position suivie en roulant, écrite tout de suite", has(p, "\"lat\":44.1") && has(p, "\"acc\":12") && has(p, "\"parkedAt\":0") && M.get("parkPos") != null);
    p.ride(s(44.2, -0.2, t + 5000), 8, null, null, t + 5000);
    ck("nouvelle position visible sans écriture à chaque passage", has(p, "44.2") && M.get("parkPos").startsWith("44.1"));
    // souterrain : plus de GPS, la moto renvoie des coordonnées figées
    for (int i = 2; i < 40; i++) p.ride(s(44.2, -0.2, t + 5000), 8, s(44.25, -0.25, t + i * 5000), null, t + i * 5000);
    ck("souterrain : dernière position GPS gardée avec son heure", has(p, "44.2,") && has(p, "\"at\":" + (t + 5000)) && has(p, "\"src\":\"gps\""));
    p.off(t + 300000);
    ck("contact coupé : garée à cette heure, position d'avant", has(p, "\"parkedAt\":" + (t + 300000)) && has(p, "\"at\":" + (t + 5000)));
    P q = new P();
    ck("relais redémarré : même position", q.json().equals(p.json()));
    q.off(t + 400000);
    ck("débranché ensuite d'un chargeur : inchangée", q.json().equals(p.json()));
    q.ride(null, 0, null, null, t + 500000); q.off(t + 510000);
    ck("contact mis et coupé en souterrain : inchangée", q.json().equals(p.json()));
    // GPS de la moto en secours, seulement s'il bouge
    q.ride(null, 0, s(45, 1, t + 600000), null, t + 600000);
    ck("GPS de la moto, premier relevé : ignoré", has(q, "44.2,"));
    q.ride(null, 0, s(45.001, 1, t + 605000), null, t + 605000);
    ck("GPS de la moto qui change : utilisé", has(q, "45.001") && has(q, "\"src\":\"bike\"") && has(q, "\"acc\":-1"));
    // arrivée d'un guidage
    q.ride(s(46, 2, t + 700000), 10, null, s(46.5, 2.5, 0), t + 700000);
    ck("arrivée avec GPS récent : le GPS reste", has(q, "\"lat\":46.0") && has(q, "gps"));
    q.ride(null, 0, null, null, t + 705000);
    q.ride(null, 0, null, s(47, 3, 0), t + 800000);
    ck("arrivée sans position depuis 1 min : destination", has(q, "\"lat\":47.0") && has(q, "\"src\":\"guide\"") && has(q, "\"at\":" + (t + 800000)));
    q.ride(s(47.01, 3.01, t + 900000), 9, null, s(47, 3, 0), t + 900000);
    ck("GPS retrouvé après l'arrivée : il remplace la destination", has(q, "47.01") && has(q, "gps"));
    M.put("parkPos", "abc"); ck("valeur abîmée : oubliée", new P().json().isEmpty());
    com.zerogen3.relay.model.Lang.use("fr", java.util.Locale.FRANCE);
    Translated b = Translated.of(new Translated.Text() { public String get() { return I18n.t("connected"); } });
    ck("texte dans les deux langues, langue de l'appli inchangée", b.in("fr").equals("Connectée") && b.in("en").equals("Connected") && I18n.t("connected").equals("Connectée"));
    if (ko > 0) { System.out.println("ParkingTest : " + ko + " ÉCHEC"); System.exit(1); }
    System.out.println("ParkingTest : OK");
  }
}
