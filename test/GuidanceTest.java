package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import com.zerogen3.relay.MapsDecoder;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.model.SpeedLimit;
import com.zerogen3.relay.model.SpeedLine;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Arrivée, vitesse GPS sur le tableau de bord (0.9.31). */
public class GuidanceTest {
  static int ok, ko;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  static final List<String> LOG = new ArrayList<String>();
  static final Logger L = new Logger() { public void log(String l) { LOG.add(l); } };
  static final Map<String, Boolean> PREFS = new HashMap<String, Boolean>();

  static void set(Object o, String f, Object v) throws Exception {
    Field x = Guidance.class.getDeclaredField(f); x.setAccessible(true); x.set(o, v);
  }
  static Object get(Object o, String f) throws Exception {
    Field x = Guidance.class.getDeclaredField(f); x.setAccessible(true); return x.get(o);
  }

  static Guidance make(PhoneLocation loc) throws Exception {
    Field uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); uf.setAccessible(true);
    sun.misc.Unsafe u = (sun.misc.Unsafe) uf.get(null);
    Guidance g = (Guidance) u.allocateInstance(Guidance.class);
    SharedPreferences p = (SharedPreferences) Proxy.newProxyInstance(GuidanceTest.class.getClassLoader(),
        new Class<?>[] {SharedPreferences.class}, (px, m, a) -> {
          if (m.getName().equals("getBoolean")) { Boolean b = PREFS.get((String) a[0]); return b == null ? a[1] : b; }
          return null;
        });
    set(g, "st", new BikeState()); set(g, "prefs", p); set(g, "log", L); set(g, "location", loc);
    set(g, "gpsShown", -1); set(g, "gpsAt", -Guidance.POLL_MS);
    set(g, "run", new com.zerogen3.relay.model.GuideRun());   // 0.11.7
    return g;
  }

  static MapsDecoder.Result maps(int destM) { MapsDecoder.Result r = new MapsDecoder.Result(); r.destM = destM; return r; }

  // point à d mètres au nord de (45, -0.5)
  static double north(double d) { return 45 + d / 110540.0; }

  public static void main(String[] a) throws Exception {
    long now = System.currentTimeMillis();
    com.zerogen3.relay.model.Lang.use("fr", java.util.Locale.FRANCE);
    // ----- arrivée -----
    PhoneLocation loc = new PhoneLocation(null, null, L);
    Guidance g = make(loc);
    g.setDestination(45, -0.5);
    loc.offer(north(30), -0.5, true, 10, -1, "gps", now);
    String w = g.arrivalCheck(maps(900));
    t("GPS à 30 m, précision 10 m : arrivée « " + w + " »", "GPS 30 m, précision 10 m".equals(w));
    loc.offer(north(80), -0.5, true, 10, -1, "gps", now + 1);
    t("GPS à 80 m, Maps 40 m : pas d'arrivée (le GPS précis prime)", g.arrivalCheck(maps(40)) == null);
    loc.offer(north(20), -0.5, true, 40, -1, "gps", now + 2);
    w = g.arrivalCheck(maps(40));
    t("GPS imprécis (40 m), Maps 40 m : arrivée par Maps « " + w + " »", "Maps 40 m".equals(w));
    t("GPS imprécis, Maps 120 m : pas d'arrivée", g.arrivalCheck(maps(120)) == null);
    t("Maps 0 m (inconnu) : pas d'arrivée", g.arrivalCheck(maps(0)) == null);
    PhoneLocation old = new PhoneLocation(null, null, L);
    Guidance g2 = make(old);
    g2.setDestination(45, -0.5);
    old.offer(north(10), -0.5, true, 5, -1, "gps", now - 6000);
    w = g2.arrivalCheck(maps(45));
    t("position de plus de 5 s : Maps en secours « " + w + " »", "Maps 45 m".equals(w));
    Guidance g3 = make(loc);
    loc.offer(north(10), -0.5, true, 5, -1, "gps", now + 3);
    t("sans destination de l'iPhone : critère Maps seul", g3.arrivalCheck(maps(200)) == null && "Maps 30 m".equals(g3.arrivalCheck(maps(30))));
    // message d'arrivée
    ((BikeState) get(g, "st")).navDestLabel = "1 Place de test, 00000 Ville-exemple";
    Method arrive = Guidance.class.getDeclaredMethod("arrive", long.class, String.class, long.class);
    arrive.setAccessible(true);
    LOG.clear();
    arrive.invoke(g, now + 600000, "GPS 30 m, précision 10 m", 1000L);
    String txt = (String) get(g, "arrivalText");
    byte[] pay = (byte[]) get(g, "arrivalPayload");
    t("texte d'arrivée « " + txt.replace("\n", " / ") + " »", txt.equals("Vous êtes arrivé\n1 Place de test,"));
    t("pictogramme 44 « Arrivée »", pay[0] == 44);
    t("affiché 30 s", (Long) get(g, "arrivalUntil") == 31000L && (Boolean) get(g, "arrived"));
    t("journal : " + LOG, LOG.size() == 1 && LOG.get(0).equals("Guidage : arrivée (GPS 30 m, précision 10 m)"));
    g.setDestination(44, -0.4);
    t("nouvelle destination : arrivée oubliée", !(Boolean) get(g, "arrived"));
    // ----- vitesse GPS -----
    PhoneLocation sp = new PhoneLocation(null, null, L);
    Guidance v = make(sp);
    PREFS.put("speedOnDash", false);
    t("option décochée : pas de vitesse", v.gpsForDash(10000) == SpeedLimit.NO_GPS);
    PREFS.put("speedOnDash", true);
    t("cochée, pas de position : inconnue (-1)", v.gpsForDash(10000) == -1);
    long t0 = System.currentTimeMillis();
    sp.offer(45, -0.5, true, 8, 50 / 3.6f, "gps", t0);
    t("50 km/h affiché", v.gpsForDash(20000) == 50);
    sp.offer(45, -0.5, true, 8, 51 / 3.6f, "gps", t0 + 1);
    t("51 km/h 3 s après : écart de 1, inchangé (50)", v.gpsForDash(23000) == 50);
    sp.offer(45, -0.5, true, 8, 58 / 3.6f, "gps", t0 + 2);
    t("58 km/h 1 s après la mise à jour : attendre 2 s (50)", v.gpsForDash(21000) == 50);
    t("58 km/h 2 s après : affiché", v.gpsForDash(22000) == 58);
    sp.offer(45, -0.5, true, 20, -1, "network", t0 + 3);
    t("position Wi-Fi sans vitesse : 58 gardé (0.12.3)", v.gpsForDash(24500) == 58);
    sp.offer(45, -0.5, true, 40, 70 / 3.6f, "gps", t0 + 4);
    t("précision 40 m : acceptée (0.12.3)", v.gpsForDash(27000) == 70);
    sp.offer(45, -0.5, true, 60, 90 / 3.6f, "gps", t0 + 5);
    t("précision 60 m : refusée, 70 gardé", v.gpsForDash(30000) == 70);
    t("6 s après la dernière vitesse : encore affichée", sp.speed().kmh(t0 + 6004) == 70);
    t("au-delà de 6 s : inconnue", sp.speed().kmh(t0 + 6005) == -1);
    String line = sp.speed().takeLine(t0 + 10);
    t("ligne de mesure : " + line, line.equals("Mesure vitesse GPS (1 min) : 5 positions GPS, précision 8 à 60 m, 1 d'autres sources, 5 avec vitesse, valeur 70 km/h"));
    t("compteurs remis à zéro", sp.speed().takeLine(t0 + 9000).equals("Mesure vitesse GPS (1 min) : 0 positions GPS, 0 d'autres sources, 0 avec vitesse, valeur -"));
    // ----- ligne du tableau de bord -----
    t("« Limit. 50 · GPS 47 »", SpeedLine.label(50, 47, "fr", false).equals("Limit. 50 · GPS 47"));
    t("trop long : « Lim. 130 · GPS 130 »", SpeedLine.label(130, 130, "fr", false).equals("Lim. 130 · GPS 130"));
    t("vitesse inconnue : « Limit. 50 · GPS - »", SpeedLine.label(50, -1, "fr", false).equals("Limit. 50 · GPS -"));
    t("limite inconnue : « Limit. - · GPS 47 »", SpeedLine.label(SpeedLimit.UNKNOWN, 47, "fr", false).equals("Limit. - · GPS 47"));
    t("vitesse seule : « GPS : 47 km/h »", SpeedLine.label(0, 47, "fr", false).equals("GPS : 47 km/h"));
    t("anglais, mph : « Limit 50 · GPS 30 »", SpeedLine.label(80, 48, "en", true).equals("Limit 50 · GPS 30"));
    t("option décochée : limite seule inchangée", SpeedLine.label(50, SpeedLimit.NO_GPS, "fr", false).equals("Limit. : 50 km/h"));
    String lay = SpeedLimit.layout(50, 47, "Rue des Lilas", null, "fr", false);
    t("mise en page « " + lay.replace("\n", " / ") + " »", lay.equals("Rue des Lilas\n\nLimit. 50 · GPS 47"));
    System.out.println("GuidanceTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
