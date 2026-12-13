import com.zerogen3.relay.model.GeoIndex;
import java.io.StringReader;

/** Index Geofabrik (0.9.37) : plus petite région contenant la position, adresses acceptées. */
public class GeoIndexTest {
  static int ok, ko;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  static String sq(double x0, double y0, double x1, double y1) { return "[[" + x0 + "," + y0 + "],[" + x1 + "," + y0 + "],[" + x1 + "," + y1 + "],[" + x0 + "," + y1 + "],[" + x0 + "," + y0 + "]]"; }
  static String feat(String id, String name, String url, String geom) {
    return "{\"type\":\"Feature\",\"properties\":{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"urls\":{\"pbf\":\"" + url + "\"}},\"geometry\":" + geom + "}";
  }
  static final String U = "https://download.geofabrik.de/europe/";

  public static void main(String[] a) throws Exception {
    String js = "{\"type\":\"FeatureCollection\",\"features\":["
        + feat("pays-exemple", "Pays-exemple", U + "pays-exemple-latest.osm.pbf", "{\"type\":\"MultiPolygon\",\"coordinates\":[[" + sq(-5, 41, 10, 52) + "]]}") + ","
        + feat("region-exemple", "Région-exemple", U + "pays-exemple/region-exemple-latest.osm.pbf", "{\"type\":\"Polygon\",\"coordinates\":[" + sq(-2, 42, 2, 46) + "," + sq(0.5, 44.5, 1.5, 45.5) + "]}") + ","
        + feat("ailleurs", "Ailleurs", U + "ailleurs-latest.osm.pbf", "{\"type\":\"Polygon\",\"coordinates\":[" + sq(20, 40, 25, 45) + "]}") + ","
        + feat("piege", "Piège", "https://example.org/piege-latest.osm.pbf", "{\"type\":\"Polygon\",\"coordinates\":[" + sq(-1, 43, 0, 44) + "]}")
        + "]}";
    GeoIndex.Region r = GeoIndex.find(new StringReader(com.zerogen3.relay.testutil.JsonPretty.of(js)), 43.5, -0.5);
    t("plus petite région (index indenté) : " + (r == null ? null : r.id), r != null && r.id.equals("region-exemple") && r.name.equals("Région-exemple"));
    t("adresse du fichier", r != null && r.url.equals(U + "pays-exemple/region-exemple-latest.osm.pbf"));
    GeoIndex.Region hole = GeoIndex.find(new StringReader(js), 45.0, 1.0);
    t("point dans un trou de la région : pays", hole != null && hole.id.equals("pays-exemple"));
    GeoIndex.Region out = GeoIndex.find(new StringReader(js), 30.0, -40.0);
    t("hors de toute région : rien", out == null);
    t("adresse Geofabrik acceptée", GeoIndex.validUrl(U + "france/aquitaine-latest.osm.pbf"));
    t("autre site refusé", !GeoIndex.validUrl("https://example.org/x-latest.osm.pbf"));
    t("http refusé", !GeoIndex.validUrl("http://download.geofabrik.de/europe/x-latest.osm.pbf"));
    t("remontée de dossier refusée", !GeoIndex.validUrl(U + "../x-latest.osm.pbf"));
    t("autre format refusé", !GeoIndex.validUrl(U + "x-latest.shp.zip"));
    System.out.println("GeoIndexTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
