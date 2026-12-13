package com.zerogen3.relay.service;

import com.sun.net.httpserver.HttpServer;
import com.zerogen3.relay.model.LimitZone;
import com.zerogen3.relay.model.Logger;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Zones hors ligne (0.9.33) : codes, zones proposées, téléchargement, fichiers, source, suppression, sauvegarde. */
public class ZonesTest {
  static int ok, ko;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  static final List<String> LOG = Collections.synchronizedList(new ArrayList<String>());
  static final Logger L = new Logger() { public void log(String l) { LOG.add(l); } };
  static final String ZONE = "{\"version\":0.6,\"elements\":[{\"type\":\"way\",\"id\":1,\"geometry\":[{\"lat\":45.0,\"lon\":-0.5},{\"lat\":45.03,\"lon\":-0.5}],\"tags\":{\"maxspeed\":\"50\"}},"
      + "{\"type\":\"way\",\"id\":2,\"geometry\":[{\"lat\":45.02,\"lon\":-0.52},{\"lat\":45.02,\"lon\":-0.48}],\"tags\":{\"maxspeed\":\"90\"}}]}";

  public static void main(String[] a) throws Exception {
    // ----- codes et requêtes -----
    t("codes valables", ZoneAreas.validCode("FR-33") && ZoneAreas.validCode("FR-2A") && ZoneAreas.validCode("ES-MA") && ZoneAreas.validCode("FR-NAQ"));
    t("codes refusés (minuscules, injection, vide)", !ZoneAreas.validCode("fr-33") && !ZoneAreas.validCode("FR-33\"];out") && !ZoneAreas.validCode("") && !ZoneAreas.validCode(null));
    String q = ZoneAreas.zoneQuery("FR-33");
    t("requête de zone : code, routes carrossables, limite, géométrie", q.contains("\"ISO3166-2\"=\"FR-33\"") && q.contains("residential") && q.contains("[maxspeed]") && q.contains("out tags geom"));
    t("requête « où suis-je » : position arrondie, zones codées", ZoneAreas.areasQuery(44.83781, -0.57918).contains("is_in(44.83781,-0.57918)") && ZoneAreas.areasQuery(1, 2).contains("[\"ISO3166-2\"]"));
    t("requête des subdivisions", ZoneAreas.subsQuery("FR-NAQ", 6).contains("\"ISO3166-2\"=\"FR-NAQ\"") && ZoneAreas.subsQuery("FR-NAQ", 6).contains("admin_level=6"));
    // ----- zones contenant la position -----
    String isIn = "{\"elements\":[{\"type\":\"area\",\"id\":1,\"tags\":{\"admin_level\":\"2\",\"name\":\"France\"}},"
        + "{\"type\":\"area\",\"id\":2,\"tags\":{\"admin_level\":\"4\",\"name\":\"Nouvelle-Aquitaine\",\"ISO3166-2\":\"FR-NAQ\"}},"
        + "{\"type\":\"area\",\"id\":3,\"tags\":{\"admin_level\":\"6\",\"name\":\"Gironde\",\"ISO3166-2\":\"FR-33\"}},"
        + "{\"type\":\"area\",\"id\":4,\"tags\":{\"admin_level\":\"8\",\"name\":\"Ville\"}}]}";
    List<ZoneAreas.Area> ar = ZoneAreas.areas(isIn);
    t("zones : réponse indentée (format réel d'Overpass)", ZoneAreas.areas(com.zerogen3.relay.testutil.JsonPretty.of(isIn)).size() == ar.size() && !ar.isEmpty());
    t("zones codées seulement (2) : " + ar.size(), ar.size() == 2 && ar.get(1).code.equals("FR-33") && ar.get(1).level == 6);
    List<ZoneAreas.Area> subs = ZoneAreas.areas("{\"elements\":[{\"type\":\"relation\",\"tags\":{\"admin_level\":\"6\",\"name\":\"Landes\",\"ISO3166-2\":\"FR-40\"}},{\"type\":\"relation\",\"tags\":{\"admin_level\":\"6\",\"name\":\"Gironde\",\"ISO3166-2\":\"FR-33\"}}]}");
    String p = ZoneAreas.proposal(ar.get(1), ar.get(0), subs, new HashSet<String>(Arrays.asList("FR-40")));
    t("proposition : ici, région, zones triées, déjà chargée : " + p,
        p.equals("{\"here\":\"FR-33\",\"region\":\"Nouvelle-Aquitaine\",\"items\":[{\"code\":\"FR-33\",\"name\":\"Gironde\",\"have\":false},{\"code\":\"FR-40\",\"name\":\"Landes\",\"have\":true}]}"));
    // ----- téléchargement dans un fichier (serveur local) -----
    HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv.createContext("/zone", x -> { byte[] b = ZONE.getBytes("UTF-8"); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    srv.createContext("/html", x -> { byte[] b = "<html><body>Error: rate limited</body></html>".getBytes("UTF-8"); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    srv.start();
    String base = "http://127.0.0.1:" + srv.getAddress().getPort();
    File dir = java.nio.file.Files.createTempDirectory("zones").toFile();
    File f = new File(dir, "r.json");
    Overpass.Reply r = Overpass.download(new String[] {base + "/html", base + "/zone"}, "q", f, 3000);
    t("réponse HTML refusée, serveur suivant : " + r.trace, r.trace.contains("rate limited") && r.server.startsWith("127.0.0.1") && f.length() == ZONE.length());
    LimitZone z = LimitZone.fromOverpass(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8), "FR-33", "Gironde", 5L);
    t("zone lue depuis le fichier : 2 tronçons", z.ways() == 2);
    srv.stop(0);
    // ----- fichiers, chargement, source -----
    ZoneFiles zf = new ZoneFiles(dir, L);
    long size = zf.save(z);
    t("fichier compact enregistré (" + size + " o)", new File(dir, "FR-33.zgl").isFile() && size > 0 && !new File(dir, "FR-33.zgl.tmp").exists());
    LimitZones lz = new LimitZones(dir, L, () -> true);
    lz.readZones();
    t("zone rechargée au démarrage : " + LOG, LOG.contains("Limites hors ligne : 1 zone(s), 2 tronçons"));
    SpeedLimitFetcher.Result hit = lz.source().fetch(45.01, -0.5);
    t("source : zone d'abord (50, « zone hors ligne »)", hit.kmh == 50 && hit.server.equals(LimitZones.SOURCE));
    t("hors zone : 0 (Overpass en secours)", lz.lookup(46.0, 1.0) == 0);
    String js = lz.json();
    t("liste pour la page : " + js, js.startsWith("{\"zones\":[{\"code\":\"FR-33\",\"name\":\"Gironde\",\"at\":5,\"ways\":2,\"kb\":") && js.contains("\"jobs\":[],\"gf\":{\"phase\":\"\""));
    t("proposition : zone déjà chargée signalée", ZoneAreas.proposal(ar.get(1), null, new ArrayList<ZoneAreas.Area>(), new HashSet<String>(Arrays.asList("FR-33"))).contains("\"have\":true"));
    // ----- échec de téléchargement (serveurs injoignables ici) -----
    LOG.clear();
    t("code refusé", lz.want("FR-33\"];", "x").equals("code de zone non valable"));
    t("téléchargement demandé", lz.want("FR-40", "Landes").equals("Landes : téléchargement demandé"));
    long t0 = System.currentTimeMillis();
    while (System.currentTimeMillis() - t0 < 60000 && !lz.json().contains("échec")) Thread.sleep(200);
    t("échec : état sur la page " + lz.json(), lz.json().contains("\"state\":\"échec\"") && lz.json().contains("\"tries\":1"));
    t("échec : journal avec nouvel essai dans 30 min " + LOG, LOG.size() == 1 && LOG.get(0).startsWith("Zone Landes (FR-40) : échec : ") && LOG.get(0).endsWith("(nouvel essai dans 30 min)"));
    t("aucun fichier temporaire laissé", !new File(dir, "FR-40.json.tmp").exists() && !new File(dir, "FR-40.zgl").exists());
    t("redemande pendant l'échec acceptée", lz.want("FR-40", "Landes").endsWith("téléchargement demandé"));
    // ----- suppression -----
    LOG.clear();
    t("suppression", lz.drop("FR-33").equals("Gironde : supprimée") && !new File(dir, "FR-33.zgl").exists() && lz.lookup(45.01, -0.5) == 0);
    t("journal de suppression", LOG.contains("Zone Gironde (FR-33) supprimée"));
    lz.stop();
    // ----- sauvegarde -----
    t("sauvegarde : zones acceptées", BackupStore.zoneFile("limits/FR-33.zgl") && BackupStore.zoneFile("limits/FR-2A.zgl"));
    t("sauvegarde : chemins refusés", !BackupStore.zoneFile("limits/../x.zgl") && !BackupStore.zoneFile("limits/FR-33.zgl/x") && !BackupStore.zoneFile("tls/FR-33.zgl"));
    t("restauration : dossier limits", BackupStore.target(new File("/b"), "limits/FR-33.zgl").getPath().equals("/b/limits/FR-33.zgl") && BackupStore.target(new File("/b"), "limits/../../x") == null);
    // ----- Geofabrik (0.9.37) -----
    t("code Geofabrik", GfNames.code("aquitaine").equals("GF-AQUITAINE") && GfNames.code("us/new-york").equals("GF-US-NEW-YORK"));
    t("code Geofabrik valable", GfNames.validCode("GF-AQUITAINE") && !GfNames.validCode("GF-../x") && !GfNames.validCode("FR-33"));
    t("suppression : codes acceptés", LimitZones.validZone("FR-33") && LimitZones.validZone("GF-AQUITAINE") && !LimitZones.validZone("GF-"));
    t("nom de fichier → région", GfNames.stem("aquitaine-latest.osm.pbf").equals("aquitaine") && GfNames.stem("/a/b/ile-de-france-251212.osm.pbf").equals("ile-de-france"));
    t("lien Geofabrik accepté", GfNames.validUrl("https://download.geofabrik.de/europe/france/aquitaine-latest.osm.pbf") && GfNames.validUrl("https://download.geofabrik.de/europe/france/aquitaine-251212.osm.pbf"));
    t("autres liens refusés", !GfNames.validUrl("https://example.org/a-latest.osm.pbf") && !GfNames.validUrl("http://download.geofabrik.de/a-latest.osm.pbf") && !GfNames.validUrl("https://download.geofabrik.de/../a.osm.pbf") && !GfNames.validUrl("https://download.geofabrik.de/europe/a.shp.zip") && !GfNames.validUrl("https://download.geofabrik.de.evil.com/a.osm.pbf"));
    t("nom tiré du lien", GfNames.stem("https://download.geofabrik.de/europe/france/aquitaine-latest.osm.pbf").equals("aquitaine"));
    t("nom lisible", GfNames.title("ile-de-france").equals("Ile de france") && GfNames.title("").equals("Extrait OSM"));
    t("sauvegarde : zones Geofabrik acceptées", BackupStore.zoneFile("limits/GF-AQUITAINE.zgl") && !BackupStore.zoneFile("limits/GF-../a.zgl"));
    System.out.println("ZonesTest : " + ok + " OK, " + ko + " échec(s)");
    System.exit(ko > 0 ? 1 : 0);
  }
}
