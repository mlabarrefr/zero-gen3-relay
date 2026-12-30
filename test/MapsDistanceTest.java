import com.zerogen3.relay.MapsDecoder;
import com.zerogen3.relay.model.MapsDistance;
import com.zerogen3.relay.service.WifiAddress;
import java.util.Arrays;

/** Distances de Google Maps en français et en anglais, adresse fixe ou non (0.12.7). */
public class MapsDistanceTest {
  static int bad = 0;

  static void ok(boolean k, String n) {
    System.out.println((k ? "OK " : "KO ") + n);
    if (!k) bad++;
  }

  static void dist(String s, int m) {
    int v = MapsDecoder.distance(s);
    ok(v == m, s + " = " + v + " m" + (v == m ? "" : ", attendu " + m));
  }

  public static void main(String[] a) {
    dist("250 m", 250);
    dist("1,2 km", 1200);
    dist("85 km", 85000);
    dist("0 m", 0);
    dist("1\u202f250 km", 1250000);
    dist("250\u00a0m", 250);
    dist("300 yd", 274);
    dist("500 ft", 152);
    dist("1,000 ft", 304);
    dist("0.5 mi", 804);
    dist("0.25 mi", 402);
    dist("12 mi", 19312);
    dist("1,250 km", 1250000);
    dist("1.250 km", 1250000);
    dist("0,250 km", 250);
    dist("1,250.5 mi", 2012479);
    ok(MapsDistance.matches("1,000 ft") && MapsDistance.matches("300 yd") && MapsDistance.matches("1,2 km"), "distances seules reconnues");
    ok(!MapsDistance.matches("22 min") && !MapsDistance.matches("3 Main St") && !MapsDistance.matches("Puis"), "autres textes écartés");
    for (String t : new String[] {"Head north", "12:06", "1h05", "", "Calcul de l'itinéraire"}) {
      boolean refused = false;
      try { MapsDecoder.distance(t); } catch (NumberFormatException e) { refused = true; }
      ok(refused, "refusé : « " + t + " »");
    }
    MapsDecoder.Result r = MapsDecoder.parse("1,000 ft · Main St", "1 hr 5 min · 52 mi · 9:06 PM", null);
    ok(r.distM == 304 && r.next.equals("Main St") && r.etaMin == 65 && r.destM == 83685, "titre anglais : " + r.distM + " m, " + r.etaMin + " min, " + r.destM + " m");
    r = MapsDecoder.fromTexts(Arrays.asList("Then", "300 yd", "Main St", "18 min · 7.5 mi", "Exit navigation"));
    ok(r != null && r.distM == 274 && r.next.equals("Main St") && r.destM == 12070, "lecture de secours en anglais");
    ok(WifiAddress.kind(0x0A0A14AC, 0) == WifiAddress.FIXED, "adresse sans serveur : fixe");
    ok(WifiAddress.kind(0x0A0A14AC, 0x010A14AC) == WifiAddress.AUTOMATIC, "adresse avec serveur : automatique");
    ok(WifiAddress.kind(0, 0) == WifiAddress.UNKNOWN, "pas d'adresse : inconnu");
    System.out.println(bad + " ÉCHEC");
  }
}
