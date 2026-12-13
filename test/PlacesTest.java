import com.zerogen3.relay.model.Places;
import com.zerogen3.relay.model.Places.Place;
import java.io.StringReader;
import java.util.*;

/** Recherche d'adresse (0.9.35) : rayon de 100 km, tri par distance, réponse Nominatim, JSON. */
public class PlacesTest {
  static int ok, ko;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }

  public static void main(String[] a) throws Exception {
    double[] here = {45.0, 0.0};
    List<Place> in = new ArrayList<>();
    in.add(new Place("Loin", 45.0 + 150 / 111.0, 0.0));   // ~150 km au nord
    in.add(new Place("Moyen", 45.0 + 51 / 111.0, 0.0));   // ~51 km
    in.add(new Place("Proche", 45.0 + 2 / 111.0, 0.0));   // ~2 km
    List<Place> near = Places.near(in, here, Places.NEAR_KM);
    t("2 adresses à moins de 100 km : " + near.size(), near.size() == 2);
    t("la plus proche d'abord", near.get(0).label().equals("Proche") && near.get(1).label().equals("Moyen"));
    t("distance ~2 km : " + near.get(0).km(), Math.abs(near.get(0).km() - 2) < 0.3);
    List<Place> wide = Places.near(in, here, 0);
    t("sans limite : 3, triées", wide.size() == 3 && wide.get(2).label().equals("Loin"));
    List<Place> nopos = Places.near(in, null, Places.NEAR_KM);
    t("sans position : ordre du service, distance inconnue", nopos.size() == 3 && nopos.get(0).label().equals("Loin") && nopos.get(0).km() < 0);
    List<Place> many = new ArrayList<>();
    for (int i = 0; i < 12; i++) many.add(new Place("P" + i, 45.0 + i / 111.0, 0.0));
    t("5 au plus", Places.near(many, here, 0).size() == Places.MAX);

    double[] b = Places.box(45.0, 0.0, 100);
    t("cadre sud < lat < nord", b[0] < 45 && b[2] > 45 && Math.abs((b[2] - b[0]) * 110.574 - 200) < 1);
    t("cadre ouest < lon < est, plus large en longitude", b[1] < 0 && b[3] > 0 && (b[3] - b[1]) > (b[2] - b[0]));
    double[] pole = Places.box(89.9, 0.0, 100);
    t("près du pôle : bornes valides", pole[2] <= 90 && pole[1] >= -180 && pole[3] <= 180);

    String u = Places.nominatimUrl("12 rue exemple 00000", b, "fr");
    t("url https Nominatim", u.startsWith("https://nominatim.openstreetmap.org/search?format=jsonv2"));
    t("url bornée", u.contains("&viewbox=") && u.contains("&bounded=1") && u.contains("&limit=20"));
    t("url encodée", u.contains("q=12+rue+exemple+00000"));
    t("url sans limite", !Places.nominatimUrl("x", null, "en").contains("viewbox"));

    String js = "[{\"place_id\":1,\"lat\":\"44.84\",\"lon\":\"-0.57\",\"display_name\":\"Rue \\\"test\\\", 00000 Ville A\"},"
        + "{\"place_id\":2,\"lat\":\"bad\",\"lon\":\"1\",\"display_name\":\"X\"},{\"place_id\":3,\"lat\":\"1\",\"lon\":\"2\"}]";
    List<Place> nom = Places.fromNominatim(new StringReader(js));
    t("Nominatim : réponse indentée", Places.fromNominatim(new StringReader(com.zerogen3.relay.testutil.JsonPretty.of(js))).size() == 1);
    t("Nominatim : entrées incomplètes ignorées : " + nom.size(), nom.size() == 1 && nom.get(0).label().equals("Rue \"test\", 00000 Ville A"));
    t("Nominatim vide", Places.fromNominatim(new StringReader("[]")).isEmpty());
    boolean err = false;
    try { Places.fromNominatim(new StringReader("{\"error\":\"x\"}")); } catch (java.io.IOException e) { err = true; }
    t("Nominatim : objet au lieu d'une liste → erreur", err);

    String out = Places.json(near, "Google", 100);
    t("JSON : source, rayon, distance arrondie : " + out, out.startsWith("{\"source\":\"Google\",\"nearKm\":100,\"items\":[{\"label\":\"Proche\"") && out.contains("\"km\":2}") && out.contains("\"km\":51}"));
    t("JSON vide", Places.json(new ArrayList<Place>(), "OpenStreetMap", 0).equals("{\"source\":\"OpenStreetMap\",\"nearKm\":0,\"items\":[]}"));
    t("JSON distance inconnue -1", Places.json(nopos, "Google", 0).contains("\"km\":-1"));

    System.out.println("PlacesTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
