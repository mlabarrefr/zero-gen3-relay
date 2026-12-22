import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.MapsDecoder;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.model.SpeedLimit;
import java.util.*;
public class ProtoTest {
  static int fails=0; static void ok(boolean c,String m){ System.out.println((c?"OK   ":"FAIL ")+m); if(!c)fails++; }
  static byte[] hx(String s){ String[] p=s.trim().split("\\s+"); byte[] b=new byte[p.length]; for(int i=0;i<p.length;i++) b[i]=(byte)Integer.parseInt(p[i],16); return b; }
  public static void main(String[] a) throws Exception {
    // 1. requête ProtocolVersion = exemple de référence ESPHome
    ok(com.zerogen3.relay.model.Hex.of(Proto.request(1)).equals("f1f2f4f80000000001000000bd9067f9f8f4f2f1"), "requête type 1 = trame de référence");
    // 2. nav : comparer avec la trame produite par la page web validée sur la moto (zero-ble/index.html),
    //    pour une arrivée fixe (2025-12-10 10:00 UTC) ; référence enregistrée ici pour que le test soit autonome
    final String REF = "f1f2f4f8200000001f00000002fa0000000e4176656e75652064652074657374000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000e52e0000e9070d0a0a000000a2bd63dcf8f4f2f1";
    long eta = 1765360800000L;
    byte[] f = Proto.frame(31, Proto.navPayload(2, 250, "Avenue de test", "Rue ignorée", 12000, eta));
    ok(com.zerogen3.relay.model.Hex.of(f).equals(REF), "trame navigation identique à la page web (rue actuelle vide) ("+f.length+" octets)");
    // 3. parser : ModeConfig réel de la moto, coupé en morceaux
    byte[] modes = hx("52 41 49 4e 00 00 00 00 00 00 00 00 52 00 00 29 23 32 03 01 02 01 45 43 4f 00 00 00 00 00 00 00 00 00 47 00 14 64 64 00 01 01 01 01 53 54 41 4e 44 41 52 44 00 00 00 00 55 00 3c 29 37 4d 01 01 04 01 53 50 4f 52 54 00 00 00 00 00 00 00 58 00 64 2f 28 64 02 01 03 01 4d 4c 00 00 00 00 00 00 00 00 00 00 58 00 64 36 64 64 01 01 05 01 00 04");
    byte[] fr = Proto.frame(18, modes);
    Proto.Parser ps = new Proto.Parser(); BikeState st = new BikeState(); List<Proto.Frame> got = new ArrayList<>();
    got.addAll(ps.feed(new byte[]{1,2,3})); for (int i=0;i<fr.length;i+=20) got.addAll(ps.feed(Arrays.copyOfRange(fr,i,Math.min(fr.length,i+20))));
    ok(got.size()==1 && got.get(0).type==18, "trame ModeConfig reconstituée depuis des morceaux de 20 octets");
    Proto.apply(st, got.get(0));
    ok(st.modes.size()==5 && st.activeMode==4 && st.modes.get(4).name.equals("ML") && st.modes.get(4).color==5 && st.modes.get(4).regen==54, "ModeConfig : 5 modes, ML actif, couleur 5, régén 54");
    // 4. charge target réel
    Proto.apply(st, new Proto.Frame(21, hx("01 00 5a 00 00 00 00 00")));
    ok(st.chargeTarget==90, "ChargeTarget = 90 %");
    // 5. Status / LiveData simulés
    byte[] s = new byte[72]; byte[] mk="Zero Motorcycles".getBytes(); System.arraycopy(mk,0,s,18,mk.length); s[35]='S'; s[53]=1; s[54]=1; s[55]=77; s[66]=13; s[68]=75;
    Proto.apply(st, new Proto.Frame(3, s));
    ok(st.model.equals("Zero Motorcycles S") && st.soc==77 && st.charging && st.chargePowerW==1300 && st.chargeRemainMin==75, "Status décodé");
    byte[] l = new byte[40]; int odo=52260; l[0]=(byte)odo; l[1]=(byte)(odo>>8); l[2]=(byte)(odo>>16); l[38]=90;
    int la=(int)Math.round(Math.toRadians(44.84)*1e8), lo=(int)Math.round(Math.toRadians(-0.58)*1e8);
    for(int k=0;k<4;k++){ l[30+k]=(byte)(lo>>(8*k)); l[34+k]=(byte)(la>>(8*k)); }
    Proto.apply(st, new Proto.Frame(22, l));
    ok(Math.round(st.odoKm)==5226 && st.soc==90 && st.gpsValid && Math.abs(st.lat-44.84)<1e-4 && Math.abs(st.lon+0.58)<1e-4, "LiveData : 5226 km, 90 %, GPS");
    String js = st.toJson(true);
    ok(js.contains("\"model\":\"Zero Motorcycles S\"") && js.contains("\"activeMode\":4") && js.startsWith("{") && js.endsWith("}"), "JSON produit");
    ok(!st.toJson(false).contains("\"lat\""), "JSON sans GPS quand non demandé");
    // 6. Google Maps
    MapsDecoder.Result r = MapsDecoder.parse("250 m · Avenue de test", "18 min · 12 km · Arrivée à 12:06", null);
    ok(r!=null && r.distM==250 && r.next.equals("Avenue de test") && r.etaMin==18 && r.destM==12000, "notification Maps FR décodée");
    r = MapsDecoder.parse("1,2 km · Rocade", "1 h 05 min · 85 km", null);
    ok(r!=null && r.distM==1200 && r.etaMin==65 && r.destM==85000, "1,2 km / 1 h 05 min / 85 km");
    MapsDecoder md = new MapsDecoder(new java.io.FileInputStream("/home/claude/relay/assets/mapsimagemapping.dat"));
    int hits=0; for(int i=0;i<md.size();i++){ if(md.maneuverFor(md.printAt(i))==md.maneuverAt(i)) hits++; }
    ok(md.size()>40 && hits==md.size(), "table d'icônes chargée ("+md.size()+" empreintes), chacune se reconnaît elle-même");
    // 7. texte trop long tronqué sans couper un caractère
    byte[] p = Proto.navPayload(1,10,"ééééééééééééééééééééééééééééééééééééééé","",0,0);
    ok((p[5]&0xFF)==32, "mot de 39 é : coupé à 16 car. (32 octets), le 2e morceau dépasserait 53 octets");
    // 8. limitations OpenStreetMap
    ok(SpeedLimit.parse("50")==50 && SpeedLimit.parse("FR:urban")==50 && SpeedLimit.parse("FR:rural")==80 && SpeedLimit.parse("FR:motorway")==130
       && SpeedLimit.parse("30 mph")==48 && SpeedLimit.parse("90;70")==90 && SpeedLimit.parse("none")==0 && SpeedLimit.parse(null)==0, "valeurs maxspeed OSM");
    ok(SpeedLimit.limitLabel(50,false,false).equals("Limit. : 50 km/h") && SpeedLimit.limitLabel(50,true,false).equals("Limit: 50 km/h")
       && SpeedLimit.limitLabel(48,true,true).equals("Limit: 30 mph") && SpeedLimit.limitLabel(130,true,true).equals("Limit: 81 mph")
       && SpeedLimit.limitLabel(0,true,true).equals(""), "libellé de limite FR / EN, km/h / mph");
    String lEn = SpeedLimit.layout(113, "Avenue de la République", "Radar 80", true, true);
    ok(lEn.endsWith("Limit: 70 mph") && lEn.length() <= 53 && lEn.split("\n").length <= 5, "mise en page EN mph : " + lEn.replace("\n","|"));
    ok(SpeedLimit.layout(50, "Rue des Lilas", null).equals(SpeedLimit.layout(50, "Rue des Lilas", null, false, false)), "mise en page FR inchangée");
    MapsDecoder.Result z = MapsDecoder.parse("0 m", "22 min · 19 km · Arrivée : 21:42", "Rue de test");
    ok(z != null && z.distM == 0 && z.etaMin == 22 && z.destM == 19000 && z.next.equals("Rue de test"), "Maps « 0 m » à l'arrêt accepté (vu sur Galaxy J5)");
    ok(MapsDecoder.parse("0 m", null, "Rue de test") == null && MapsDecoder.why("0 m", null, "Rue de test").equals("distance 0 sans durée lisible"), "« 0 m » sans durée refusé, raison journalisée");
    ok(MapsDecoder.parse("250 m · Avenue X", "18 min · 12 km", null).distM == 250, "cas normal inchangé");
    ok(MapsDecoder.why("Calcul de l'itinéraire", null, null).equals("distance illisible dans le titre"), "titre sans distance : raison");
    MapsDecoder.Result fx = MapsDecoder.fromTexts(java.util.Arrays.asList("0 m", "Rue de test", "22 min · 19 km · Arrivée : 21:42", "QUITTER LA NAVIGATION"));
    ok(fx != null && fx.distM == 0 && fx.next.equals("Rue de test") && fx.etaMin == 22 && fx.destM == 19000, "lecture de secours (mise en page personnalisée)");
    MapsDecoder.Result fy = MapsDecoder.fromTexts(java.util.Arrays.asList("Puis", "1,2 km", "Avenue X", "18 min · 12 km"));
    ok(fy != null && fy.distM == 1200 && fy.next.equals("Avenue X"), "lecture de secours : « Puis » ignoré, km");
    ok(MapsDecoder.fromTexts(java.util.Arrays.asList("Téléch. des plans hors connexion…")) == null, "lecture de secours : notification de téléchargement ignorée");
    java.util.List<SpeedLimit.Way> ways = new java.util.ArrayList<>();
    ways.add(new SpeedLimit.Way(50, new double[]{44.8400,-0.5800, 44.8400,-0.5700}));   // route est-ouest
    ways.add(new SpeedLimit.Way(90, new double[]{44.8410,-0.5800, 44.8410,-0.5700}));   // parallèle à ~110 m au nord
    ok(SpeedLimit.nearest(ways, 44.84005, -0.575)==50 && SpeedLimit.nearest(ways, 44.84095, -0.575)==90, "route la plus proche choisie");
    ok(Math.abs(com.zerogen3.relay.model.Geo.dist(44.84,-0.58,44.841,-0.58)-110.5)<1, "distance ~110 m pour 0,001° de latitude");
    String t = SpeedLimit.prefix(50, "Avenue de test");
    ok(t.equals("Avenue de test\n\nLimit. : 50 km/h"), "mise en page rue / vide / limite : « "+t.replace("\n","⏎")+" »");
    String t2 = SpeedLimit.layout(80, "Avenue du Maréchal de Lattre de Tassigny", "Radar 80 · 300 m");
    ok(t2.equals("Avenue du\n\nRadar 80 · 300 m\nLimit. : 80 km/h"), "avec alerte, rue raccourcie pour tenir dans 53 car. : « "+t2.replace("\n","⏎")+" »");
    String t3 = SpeedLimit.layout(50, "Avenue du Général de Gaulle prolongée", null);
    ok(t3.equals("Avenue du Général de Gaulle\n\nLimit. : 50 km/h"), "sans alerte, rue sur 2 lignes : « "+t3.replace("\n","⏎")+" »");
    ok(SpeedLimit.layout(0, "Rue exemple", null).equals("Rue exemple"), "sans limite : rue seule");
    ok(SpeedLimit.limitLabel(SpeedLimit.UNKNOWN,false,false).equals("Limit. : - km/h")
       && SpeedLimit.limitLabel(SpeedLimit.UNKNOWN,true,true).equals("Limit: - mph")
       && SpeedLimit.limitLabel(-5,false,false).equals(""), "limite inconnue : tiret");
    ok(SpeedLimit.layout(SpeedLimit.UNKNOWN, "Rue exemple", null).equals("Rue exemple\n\nLimit. : - km/h"), "limite inconnue : ligne gardée");
    String tu = SpeedLimit.layout(SpeedLimit.UNKNOWN, "Avenue du Maréchal de Lattre de Tassigny", "Radar 80 · 300 m");
    ok(tu.endsWith("Radar 80 · 300 m\nLimit. : - km/h") && tu.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 53, "limite inconnue + alerte : 53 octets max");
    ok(Proto.dashText("Limit. : \u2013 km/h").equals("Limit. : - km/h"), "tiret long remplacé par « - » (non affiché par la moto, 0.9.33)");
    ok(Proto.dashText("Rue\r\n\r\n50 km/h").equals("Rue\n\n50 km/h"), "CR LF -> LF, ligne vide gardée");
    byte[] np = Proto.navPayload(6, 250, SpeedLimit.prefix(130, "Autoroute des Deux-Mers direction Toulouse Montauban"), "", 1000, 0);
    ok((np[5]&0xFF)<=53, "texte long tronqué à "+(np[5]&0xFF)+" octets");
    // 9. nettoyage du texte pour le tableau de bord (résultats des tests sur la moto)
    ok(Proto.dashText("⚠ Radar ▲ fixe").equals("Radar fixe"), "symboles non affichables retirés : « "+Proto.dashText("⚠ Radar ▲ fixe")+" »");
    ok(Proto.dashText("Véhicule arrêté – l’accotement · 80").equals("Véhicule arrêté - l'accotement · 80"), "accents, · gardés ; – -> - (0.9.33) ; ’ -> '");
    ok(Proto.dashText("Radar 123456789A1234567890").equals("Radar 123456789A123456 7890"), "mot > 16 car. coupé : « "+Proto.dashText("Radar 123456789A1234567890")+" »");
    String L = Proto.dashText("1234 6789A1234 6789B1234 6789C1234 6789D1234 6789E1234 6789F");
    ok(L.equals("1234 6789A1234 6789B1234 6789C1234 6789D1234"), "53 car. max coupé entre deux mots : « "+L+" » ("+L.length()+")");
    byte[] e = Proto.navPayload(1,10,"Rue","Rue actuelle",0,0);
    ok((e[60]&0xFF)==0, "rue actuelle envoyée vide");
    System.out.println(fails==0?"TOUS LES TESTS PASSENT":"ECHECS : "+fails); System.exit(fails);
  }
}
