import com.zerogen3.relay.web.Router;
import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.Backup;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Danger;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.web.Tls;
import com.zerogen3.relay.web.WebServer;
import java.net.InetAddress; import java.nio.file.*; import java.util.*;
public class WebTest {
  static final java.util.Map<String, String> RCM = new java.util.HashMap<String, String>();
  static final com.zerogen3.relay.model.Access.Store RC = new com.zerogen3.relay.model.Access.Store() { public String get(String k) { return RCM.get(k); } public void put(String k, String v) { if (v == null) RCM.remove(k); else RCM.put(k, v); } };
  static final int[] TRK = {40, 2000, 0};   // trace de test : points, pas (ms), lectures (0.12.5)
  static final String[] JX = {""};   // champs ajoutés aux trajets de test (0.11.12)
  static final String[] FL = {"", "", "0", "true"}; static final int[] FLN = {0};
  static final String[] UPD = {"idle", "", ""};   // mise à jour (0.11.3) : étape, message, version reçue
  static final Router RULES = new Router(null);
  static final Map<String,String> ZS = new java.util.LinkedHashMap<String,String>(), ZJ = new java.util.LinkedHashMap<String,String>();
  // Geofabrik simulé (0.9.37) : phase, nom, passage, reçu, total, dernier message, réussite, -, annulation
  static final String[] GF = {"", "", "0", "0", "-1", "", "false", "", ""};
  static final boolean GF_POWER = System.getProperty("gfBattery") == null;
  static String gfJson() { synchronized (GF) { return "{\"phase\":\"" + GF[0] + "\",\"name\":\"" + GF[1] + "\",\"pass\":" + GF[2] + ",\"done\":" + GF[3] + ",\"total\":" + GF[4] + ",\"last\":\"" + GF[5] + "\",\"ok\":" + GF[6] + ",\"powered\":" + GF_POWER + "}"; } }
  static void gfSet(String ph, String pass, long done, long total) { synchronized (GF) { GF[0] = ph; GF[2] = pass; GF[3] = String.valueOf(done); GF[4] = String.valueOf(total); } }
  static void gfRun(final String name, final boolean download, final long size) {
    synchronized (GF) { GF[1] = name; GF[8] = ""; }
    new Thread(() -> {
      long total = download ? 312475648L : size;
      try {
        if (download) for (int i = 1; i <= 4; i++) { if (!GF[8].isEmpty()) throw new Exception("annulé"); gfSet("téléchargement", "0", total * i / 4, total); Thread.sleep(700); }
        for (int ps = 1; ps <= 2; ps++) for (int i = 1; i <= 3; i++) { if (!GF[8].isEmpty()) throw new Exception("annulé"); gfSet("lecture", String.valueOf(ps), total * i / 3, total); Thread.sleep(500); }
        synchronized (ZJ) { ZS.put("GF-REGION-EXEMPLE", name); }
        synchronized (GF) { GF[0] = ""; GF[5] = name + " : zone prête"; GF[6] = "true"; }
        System.out.println("GF DONE " + name);
      } catch (Exception e) { synchronized (GF) { GF[0] = ""; GF[5] = name + " : échec : " + e.getMessage(); GF[6] = "false"; } System.out.println("GF FAIL " + e.getMessage()); }
    }).start();
  }
  static final long[] ZT = new long[1];
  static final String[] NEAR = new String[1];
  static { RULES.init(null); }

  static byte[] hx(String s){ String[] p=s.trim().split("\\s+"); byte[] b=new byte[p.length]; for(int i=0;i<p.length;i++) b[i]=(byte)Integer.parseInt(p[i],16); return b; }
  static Tls TLS;
  public static void main(String[] a) throws Exception {
    TLS = new Tls(new java.io.File(System.getProperty("zg.work", "/tmp") + "/webtest-tls")); TLS.ensure(new ArrayList<String>(Arrays.asList(System.getProperty("ips","").split(","))), System.currentTimeMillis());
    final BikeState st = new BikeState(); final int[] JN = {1}, JCALLS = {0}; final String[] EXT = {"{\"on\":false,\"name\":\"\",\"at\":0,\"bad\":0,\"denied\":false}"};
    { st.bkDir = true; st.bkAt = System.currentTimeMillis() - 3600000L; }
    st.link="Connectée"; st.connected=true; st.relayIps="172.20.10.5"; st.speedLimit=50; st.phoneBatt=81; st.phoneTempC=33.5f; st.phonePlugged=true; st.version="0.2"; st.navShown="50 km/h · Rue exemple"; st.navActive=true; st.navSource="Google Maps"; st.navNext="Rue exemple"; st.navManeuver=6; st.navDistM=250; st.mFramesMin=9; st.mBytesMin=1206; st.mCreditsMin=9; st.mFramesTotal=41; st.inDanger=true; st.radarsState="none"; st.navDestLabel="Place de l'Exemple, Ville-exemple"; st.navDestM=18200; st.navEtaMin=27;
    Proto.apply(st, new Proto.Frame(18, hx("52 41 49 4e 00 00 00 00 00 00 00 00 52 00 00 29 23 32 03 01 02 01 45 43 4f 00 00 00 00 00 00 00 00 00 47 00 14 64 64 00 01 01 01 01 53 54 41 4e 44 41 52 44 00 00 00 00 55 00 3c 29 37 4d 01 01 04 01 53 50 4f 52 54 00 00 00 00 00 00 00 58 00 64 2f 28 64 02 01 03 01 4d 4c 00 00 00 00 00 00 00 00 00 00 58 00 64 36 64 64 01 01 05 01 00 04")));
    Proto.apply(st, new Proto.Frame(21, hx("01 00 5a 00 00 00 00 00")));
    byte[] s=new byte[72]; byte[] mk="Zero Motorcycles".getBytes(); System.arraycopy(mk,0,s,18,mk.length); s[35]='S'; s[53]=1; s[54]=1; s[55]=77; s[66]=13; s[68]=75;
    Proto.apply(st, new Proto.Frame(3, s));
    byte[] l=new byte[40]; int odo=52260; l[0]=(byte)odo; l[1]=(byte)(odo>>8); l[38]=77; Proto.apply(st, new Proto.Frame(22, l));
    final byte[] page = Files.readAllBytes(Paths.get("assets/index.html"));
    final Map<String,String> mem = new HashMap<String,String>();
    final java.io.File pf = new java.io.File(System.getProperty("zg.work", "/tmp") + "/webtest-access.properties"); final Properties pr = new Properties();
    if (pf.exists()) try (java.io.FileInputStream in = new java.io.FileInputStream(pf)) { pr.load(in); }
    final Access ac = new Access(new Access.Store(){ public String get(String k){return pr.getProperty(k);}
      public void put(String k,String v){ if(v==null) pr.remove(k); else pr.setProperty(k,v); try (java.io.FileOutputStream o = new java.io.FileOutputStream(pf)) { pr.store(o, null); } catch (Exception e) {} } });
    final java.util.Set<String> ips = new java.util.HashSet<String>(); for (String x : System.getProperty("ips", "").split(",")) if (x.length() > 0) ips.add(x);
    WebServer.Handler H = new WebServer.Handler() {
      public WebServer.Resp upload(String path, java.io.InputStream in, long len, Map<String,String> h) {
        if (path.equals("/api/update/upload")) {   // 0.11.3 : petit fichier refusé, sinon confirmation attendue
          long got = 0; byte[] b = new byte[65536];
          try { while (got < len) { int n = in.read(b, 0, (int) Math.min(b.length, len - got)); if (n <= 0) break; got += n; } } catch (java.io.IOException e) { return WebServer.Resp.json(409, "{\"error\":\"fichier incomplet\"}"); }
          if (got < 1000) { UPD[0] = "refused"; UPD[1] = "fichier APK illisible"; UPD[2] = ""; return WebServer.Resp.json(409, "{\"error\":\"fichier APK illisible\"}"); }
          UPD[0] = "confirm"; UPD[1] = "Confirmez sur l'écran du relais"; UPD[2] = "0.11.4";
          return WebServer.Resp.json(200, "{\"ok\":true}");
        }
        if (!path.equals(Router.UPLOAD)) return null;
        long got = 0; byte[] b = new byte[65536];
        try { synchronized (GF) { GF[1] = "Région exemple"; } while (got < len) { int n = in.read(b, 0, (int) Math.min(b.length, len - got)); if (n <= 0) break; got += n; gfSet("réception", "0", got, len); } } catch (Exception e) { }
        System.out.println("GF UPLOAD " + got + "/" + len + " " + h.get("x-file-name"));
        if (got != len) { gfSet("", "0", 0, -1); return WebServer.Resp.json(409, "{\"error\":\"fichier incomplet\"}"); }
        gfRun("Région exemple", false, len);
        return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":\"Fichier reçu : lecture en cours\"}");
      }
      public void served(String path, long tlsMs, long totalMs) { if (path.equals("/")) System.err.println("SERVED / tls=" + tlsMs + " total=" + totalMs); }
      public WebServer.Resp authorize(String m, String path, Map<String,String> h, InetAddress f, boolean secure) {   // même logique que RelayService.authorize
        if (!Access.hostOk(h.get("host"), ips)) return WebServer.Resp.json(403, "{\"error\":\"hote\"}");
        if (!secure && !f.isLoopbackAddress()) { if (path.equals("/") || path.endsWith(".mobileconfig") || path.endsWith(".crt")) return null; return WebServer.Resp.json(403, "{\"error\":\"https\"}"); }
        if (!path.startsWith("/api/") || path.equals("/api/pair")) return null;
        Access.Verdict v = ac.check(System.getProperty("clientAs", f.getHostAddress()), f.isLoopbackAddress(), h.get("x-token"), h.get("x-app-token"), System.getProperty("hotspot") != null, System.currentTimeMillis());
        if (v.ok()) return null;
        if (v.code == 429) return WebServer.Resp.json(429, "{\"error\":\"trop_d_essais\",\"retry\":" + ((v.retryMs + 999) / 1000) + "}");
        return WebServer.Resp.json(v.code, "{\"error\":\"" + v.error + "\"}");
      }
      public WebServer.Resp handle(String m, String path, Map<String,String> p, Map<String,String> h, InetAddress f, boolean secure) {
        if (!secure && !f.isLoopbackAddress()) {
          try { if (path.endsWith(".mobileconfig")) return new WebServer.Resp(200, "application/x-apple-aspen-config", TLS.mobileconfig().getBytes("UTF-8"));
                if (path.endsWith(".crt")) return new WebServer.Resp(200, "application/x-x509-ca-cert", TLS.ca().getEncoded()); } catch (Exception e) {}
          return new WebServer.Resp(200, "text/html; charset=utf-8", "<h1>Installation</h1>".getBytes()); }
        if (path.equals("/")) return new WebServer.Resp(200, "text/html; charset=utf-8", page);
        if (path.equals("/sw.js")) { try { return new WebServer.Resp(200, "application/javascript; charset=utf-8", Files.readAllBytes(Paths.get("assets/sw.js"))); } catch (Exception e) { return null; } }
        if (path.equals("/icon-180.png") || path.equals("/apple-touch-icon.png")) { try { return new WebServer.Resp(200, "image/png", Files.readAllBytes(Paths.get("assets/icon-180.png"))); } catch (Exception e) { return null; } }
        // mêmes règles de méthode que le vrai relais (table des routes de Router)
        if (path.startsWith("/api/") && !path.startsWith("/api/x/") && !path.equals("/api/unpair") && !path.equals("/api/pair")) {
          int rule = RULES.match(m, path);
          if (rule == Router.NOT_ALLOWED) return WebServer.Resp.json(405, "{\"error\":\"POST attendu\"}");
          if (rule == Router.NONE) return null;
        }
        if (path.equals("/api/log")) return WebServer.Resp.json(200, "[\"12:00:00  Relais démarré\",\"12:00:05  Lien : Connexion à la moto…\",\"12:00:07  Connectée\",\"12:01:00  Mode : Normal\"]");
        if (path.equals("/api/lock")) return WebServer.Resp.json(200, "{\"code\":\"" + (ac.lockCode() == null ? "" : ac.lockCode()) + "\"}");   // 0.11.17
        if (path.equals("/api/unpair")) { ac.unpair(); return WebServer.Resp.json(200, "{\"ok\":true}"); }   // test seulement
        if (path.equals("/api/pair")) { String[] o = new String[1]; Access.Verdict v = ac.pair(f.getHostAddress(), h.get("x-pin"), "1234", System.currentTimeMillis(), o);
          if (v.ok()) return WebServer.Resp.json(200, "{\"ok\":true,\"token\":\"" + o[0] + "\"}");
          if (v.code == 429) return WebServer.Resp.json(429, "{\"error\":\"trop_d_essais\",\"retry\":" + ((v.retryMs + 999) / 1000) + "}");
          return WebServer.Resp.json(v.code, "{\"error\":\"" + v.error + "\"}"); }
        if (path.equals("/api/zones")) { synchronized (ZJ) { if (!ZJ.isEmpty() && System.currentTimeMillis() - ZT[0] > 2500) { for (String c : ZJ.keySet()) ZS.put(c, ZJ.get(c)); ZJ.clear(); }
            StringBuilder b = new StringBuilder("{\"zones\":["); String sp = ""; for (Map.Entry<String,String> e : ZS.entrySet()) { b.append(sp).append("{\"code\":\"" + e.getKey() + "\",\"name\":\"" + e.getValue() + "\",\"at\":" + System.currentTimeMillis() + ",\"ways\":21000,\"kb\":820}"); sp = ","; }
            b.append("],\"jobs\":["); sp = ""; for (Map.Entry<String,String> e : ZJ.entrySet()) { b.append(sp).append("{\"code\":\"" + e.getKey() + "\",\"name\":\"" + e.getValue() + "\",\"state\":\"téléchargement\",\"msg\":\"\",\"tries\":0}"); sp = ","; }
            return WebServer.Resp.json(200, b.append("],\"gf\":" + gfJson() + "}").toString()); } }
        if (path.equals("/api/zones/gf/download")) { System.out.println("GF DOWNLOAD " + p);             String u = String.valueOf(p.get("url")); if (!u.matches("^https://download\\.geofabrik\\.de/[A-Za-z0-9/_-]+\\.osm\\.pbf$")) return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":\"Échec : lien Geofabrik attendu\"}");
            String nm = u.replaceAll(".*/", "").replaceAll("(-latest)?\\.osm\\.pbf$", ""); gfRun(nm, true, 0); return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":\"" + nm + " : téléchargement lancé\"}"); }
        if (path.equals("/api/zones/gf/cancel")) { synchronized (GF) { GF[8] = "1"; } return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":\"annulation demandée\"}"); }
        if (path.equals("/api/zones/near")) { NEAR[0] = p.get("lat") + "," + p.get("lon"); return WebServer.Resp.json(200, "{\"here\":\"FR-33\",\"region\":\"Nouvelle-Aquitaine\",\"items\":[{\"code\":\"FR-24\",\"name\":\"Dordogne\",\"have\":false},{\"code\":\"FR-33\",\"name\":\"Gironde\",\"have\":" + ZS.containsKey("FR-33") + "},{\"code\":\"FR-40\",\"name\":\"Landes\",\"have\":false}]}"); }
        if (path.equals("/api/zones/add")) { synchronized (ZJ) { ZJ.put(p.get("code"), p.get("name")); ZT[0] = System.currentTimeMillis(); } System.out.println("ZONE ADD " + p.get("code")); return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":\"" + p.get("name") + " : téléchargement demandé\"}"); }
        if (path.equals("/api/zones/delete")) { ZS.remove(p.get("code")); System.out.println("ZONE DEL " + p.get("code")); return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":\"supprimée\"}"); }
        if (path.equals("/api/x/addtrip")) { synchronized(st){ st.jrnVer++; } JN[0]++; return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/journal")) { JCALLS[0]++; StringBuilder t=new StringBuilder(); for(int i=0;i<JN[0];i++){ if(i>0)t.append(','); t.append("{\"start\":"+(1765000000000L+i*3600000L)+",\"end\":"+(1765001800000L+i*3600000L)+",\"km\":20.0,\"from\":80,\"to\":65,\"min\":30,\"temp\":8.0,\"ok\":true,\"used\":true,\"whKm\":"+(100+i*10)+",\"vmax\":80,\"movingS\":1500,\"stopS\":300,\"trace\":true"+JX[0]+"}"); }
          return WebServer.Resp.json(200,"{\"trips\":["+t+"],\"charges\":[],\"capMeasured\":0,\"capN\":0,\"capNominal\":14.4}"); }
        if (path.equals("/api/x/trk")) { TRK[0]=Integer.parseInt(p.get("n")); TRK[1]=Integer.parseInt(p.get("ms")); return WebServer.Resp.json(200,"{\"ok\":true}"); }   // 0.12.5
        if (path.equals("/api/x/trips")) { synchronized(st){ st.jrnVer++; st.navActive="1".equals(p.get("nav")); } JN[0]=Integer.parseInt(p.get("n")); return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/x/tcalls")) return WebServer.Resp.json(200,"{\"n\":"+TRK[2]+"}");
        if (path.equals("/api/x/jcalls")) return WebServer.Resp.json(200,"{\"n\":"+JCALLS[0]+"}");
        if (path.equals("/api/backup")) return WebServer.Resp.json(200, "{\"pw\":\"K7mP4xQ9rT\",\"dir\":" + st.bkDir + ",\"at\":" + st.bkAt + ",\"file\":\"\",\"err\":" + BikeState.q(st.bkErr) + ",\"ext\":" + EXT[0] + "}");
        if (path.equals("/api/backup/file")) { try { Backup.Snapshot sn = new Backup.Snapshot(); sn.app = "test"; sn.prefs.put("mode", "relay"); return new WebServer.Resp(200, "application/octet-stream", Backup.write(sn, "K7mP4xQ9rT")); } catch (Exception e) { return null; } }
        if (path.equals("/api/x/ext")) { EXT[0] = p.get("j"); synchronized(st){ st.copyBad = EXT[0].contains("true}"); } return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/x/bkoff")) { synchronized(st){ st.bkDir = false; } return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/state")) { synchronized (st) { st.gfJson = gfJson(); } return WebServer.Resp.json(200, st.toJson(true)); }
        if (path.equals("/api/relay")) return WebServer.Resp.json(200, "{\"version\":\"0.6.2\",\"appMode\":\"relay\",\"client\":\"iphone\",\"powerMode\":\"Plein régime (alimenté)\",\"phone\":\"samsung SM-G525F\",\"android\":\"14\",\"sdk\":34,\"batt\":81,\"plugged\":true,\"tempC\":46.2,\"wifiRssi\":-61,\"wifiLevel\":3,\"ips\":\"172.20.10.5\",\"relayUpMin\":74,\"phoneUpMin\":1510,\"bleLink\":\"Connectée\",\"bleConnected\":true,\"bleStuck\":false,\"bleRefused\":false,\"lastStatus\":1,\"maps\":\"11.150.0101\",\"setupOk\":7,\"setupTotal\":8,\"setupMissing\":[\"Accès aux données d'utilisation\"],\"now\":1}");
        if (path.equals("/api/setting")) { System.out.println("SETTING " + p); synchronized(st){ if (p.containsKey("navMeasure")) st.measure="1".equals(p.get("navMeasure")); if (p.containsKey("navKeepalive")) st.keepaliveSec=Integer.parseInt(p.get("navKeepalive")); if (p.containsKey("autoStopSec")) st.autoStopSec=Integer.parseInt(p.get("autoStopSec")); if (p.containsKey("lang")) st.dashLang=p.get("lang"); if (p.containsKey("unit")) st.dashUnit=p.get("unit");
            for (int i=0;i<4;i++) if (p.containsKey("dzLen"+i)) st.dzLen[i]=Integer.parseInt(p.get("dzLen"+i));
            if (p.containsKey("speedOnDash")) st.speedOnDash="1".equals(p.get("speedOnDash")); if (p.containsKey("routeRain")) st.routeRain="1".equals(p.get("routeRain")); if (p.containsKey("arrBatt")) st.arrBatt="1".equals(p.get("arrBatt")); if (p.containsKey("dzOn")) st.dzOn="1".equals(p.get("dzOn")); if (p.containsKey("dzCam")) st.dzCam="1".equals(p.get("dzCam")); } return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/x/ver")) { synchronized(st){ st.version=p.get("v"); st.navActive="1".equals(p.get("nav")); } return WebServer.Resp.json(200,"{\"ok\":true}"); }   // 0.11.13
        if (path.equals("/api/x/jx")) { JX[0]=p.get("v"); synchronized(st){ st.jrnVer++; } return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/x/fnew")) { synchronized(st){ st.faultNew = p.get("c"); } return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/faults/seen")) { synchronized(st){ st.faultNew = ""; } return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/x/faults")) { FL[0]=p.get("phase"); FL[1]=p.get("codes"); FL[2]=p.get("at"); FL[3]=p.get("conn"); return WebServer.Resp.json(200,"{\"ok\":true}"); }   // 0.11.12
        if (path.equals("/api/faults")) { if (p.containsKey("_post") || "POST".equals(m)) FLN[0]++; return WebServer.Resp.json(200,"{\"phase\":\""+FL[0]+"\",\"at\":"+FL[2]+",\"codes\":["+FL[1]+"],\"connected\":"+FL[3]+"}"); }
        if (path.equals("/api/recovery")) {   // 0.11.9 : vrai code de secours, mémoire du serveur de test
          if (p.containsKey("code")) { String no = com.zerogen3.relay.model.Recovery.set(RC, p.get("code"), System.currentTimeMillis()); return no == null ? WebServer.Resp.json(200, "{\"ok\":true}") : WebServer.Resp.json(409, "{\"error\":\"" + no + "\"}"); }
          return WebServer.Resp.json(200, "{\"set\":" + com.zerogen3.relay.model.Recovery.isSet(RC) + ",\"at\":" + com.zerogen3.relay.model.Recovery.setAt(RC) + "}");
        }
        if (path.equals("/api/update")) return WebServer.Resp.json(200, "{\"phase\":\"" + UPD[0] + "\",\"msg\":\"" + UPD[1] + "\",\"to\":\"" + UPD[2] + "\",\"version\":\"0.11.3\",\"refusal\":null}");   // 0.11.3
        if (path.equals("/api/journal/trace")) { StringBuilder g=new StringBuilder("<gpx><trk><trkseg>\n"); TRK[2]++; if (TRK[0]==0) return WebServer.Resp.json(404,"{}"); for(int k=0;k<TRK[0];k++){ g.append("<trkpt lat=\""+(45.0+k*0.0004)+"\" lon=\""+(1.0+k*0.0005)+"\"><time>"+java.time.Instant.ofEpochMilli(1765000000000L+k*(long)TRK[1])+"</time></trkpt>\n"); } return WebServer.Resp.json(200, g.append("</trkseg></trk></gpx>").toString()); }   // 0.11.2
        if (path.equals("/api/tariff")) return WebServer.Resp.json(200, "{\"mode\":\"hphc\",\"base\":0.2001,\"hp\":0.2142,\"hc\":0.1589,\"r1s\":\"23:00\",\"r1e\":\"07:00\",\"r2s\":\"\",\"r2e\":\"\",\"loss\":0,\"cap\":14.4}");   // 0.11.1
        if (path.equals("/api/history")) return WebServer.Resp.json(200, "[]");
        if (path.equals("/api/radars/import")) {
            String raw = p.get("_raw"); if (raw == null) return WebServer.Resp.json(400, "{\"error\":\"vide\"}");
            try { Danger.Parsed d = Danger.parseRadarCsv(raw.getBytes(java.nio.charset.Charset.forName("ISO-8859-1")));
                  synchronized (st) { st.radarsCount = d.pts.size(); st.radarsState = "ok"; st.radarsFileDate = "08/12/2026 (import)"; st.radarsCheckedAt = System.currentTimeMillis(); }
                  System.out.println("IMPORT " + d.pts.size() + " sansVMA " + d.noVma);
                  return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":\"" + d.pts.size() + " radars importés\"}"); }
            catch (Exception e) { return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":\"Fichier refusé : " + e.getMessage() + "\"}"); }
        }
        if (path.equals("/api/radars/update")) return WebServer.Resp.json(200, "{\"ok\":true,\"msg\":\"Échec de la récupération : test hors ligne\"}");
        if (path.equals("/api/geocode")) { boolean wide = "1".equals(p.get("wide")); String q = String.valueOf(p.get("q"));
            if (q.contains("loin") && !wide) return WebServer.Resp.json(200, "{\"source\":\"Google\",\"nearKm\":100,\"items\":[]}");
            if (q.contains("loin")) return WebServer.Resp.json(200, "{\"source\":\"Google\",\"nearKm\":0,\"items\":[{\"label\":\"12 Rue exemple, 00001 Ville lointaine\",\"lat\":48.86,\"lon\":2.34,\"km\":498}]}");
            return WebServer.Resp.json(200, "{\"source\":\"Google\",\"nearKm\":100,\"items\":[{\"label\":\"Rue de la Gare, 00000 Ville A\",\"lat\":44.84,\"lon\":-0.57,\"km\":2},{\"label\":\"Rue de la Gare, 00000 Ville B\",\"lat\":44.80,\"lon\":-0.55,\"km\":6},{\"label\":\"Rue de la Gare, 00000 Ville C\",\"lat\":44.63,\"lon\":-1.05,\"km\":51}]}"); }
        if (path.equals("/api/x/soc")) { synchronized(st){ st.soc = Integer.parseInt(p.get("soc")); st.chargeTarget = Integer.parseInt(p.get("tgt")); if (p.containsKey("range")) st.rangeKm = Integer.parseInt(p.get("range")); } return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/x/disc")) { synchronized(st){ st.connected=false; } return WebServer.Resp.json(200,"{\"ok\":true}"); }
        if (path.equals("/api/nav/stop")) { synchronized(st){ st.navActive=false; } return WebServer.Resp.json(200,"{\"ok\":true,\"result\":\"display_only\",\"action\":\"no_button\"}"); }
        if (path.equals("/api/navigate")) { System.out.println("NAVIGATE " + p); synchronized(st){ st.navActive=true; st.navSource="Google Maps"; st.navManeuver=6; st.navDistM=250; st.navNext="Rue exemple"; st.navDestLabel=p.get("label"); } return WebServer.Resp.json(200,"{\"ok\":true}"); }
        return WebServer.Resp.json(200,"{\"ok\":true}");
      } };
    new WebServer(8080, H).start();
    new WebServer(8443, H, TLS.sslContext()).start();
    Thread.sleep(600000);
  }
}
