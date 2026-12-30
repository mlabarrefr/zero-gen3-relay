package com.zerogen3.relay.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * État courant de la moto et du relais, sérialisé en JSON pour la page de l'iPhone. Classe Java
 * pure.
 */
public final class BikeState {
  public static final class Mode {
    public String name;
    public int mph, torque, regen, regenBrake, power, etc, color;
    public boolean abs;
  }

  // Liaison
  public String link = "starting"; // clé du texte d'état (Lang.spec)
  public boolean connected = false;
  public boolean bikeStuck = false; // la moto ne répond plus (cycle du contact conseillé)
  public boolean released = false; // moto « libérée » à la demande de l'iPhone
  // Moto
  public String model = "", protocol = "";
  public int soc = -1, chargeTarget = -1, chargePowerW = 0, chargeRemainMin = 0;
  public boolean plugged, charging, ready;
  public double odoKm = -1, speedKmh = 0, lat, lon;

  /** Énergie consommée depuis la mise en service (kWh, octets 4-5 de la trame Live), -1 inconnu. */
  public int energyKwh = -1;

  /** Trame live : puissance (kW, négative en régénération) et couple (N·m) (0.11.1). */
  public int powerKw;

  public int torqueNm;

  /** Trajets : enregistrement automatique, trace GPS (0.11.1). */
  public boolean tripsOn = true;

  public boolean traceOn;

  public boolean gpsValid;
  // Position du relais pour la page (GPS Android, sinon moto) ; relayPos : connue
  public double relayLat;
  public double relayLon;
  public boolean relayPos;
  public List<Mode> modes = new ArrayList<Mode>(), factoryModes = new ArrayList<Mode>();
  public int activeMode = -1;
  public long lastStatus, lastLive;
  // Dernière charge (ChargeLog) : fin, % de départ et d'arrivée, heure exacte ou constatée
  public int rangeKm = -1, rangeN, capLines;
  public boolean tripActive, capOn;
  public double extTempC = Double.NaN;
  public long jrnVer, bkAt;
  public boolean bkDir;
  public boolean copyBad;

  /** Codes défaut jamais consultés, séparés par des virgules (0.12.3). */
  public String faultNew = "";

  public String bkErr = "";
  public int ccFrom = -1;
  public boolean ccGap;
  public double ltKm = -1;
  public int ltPct; // charge en cours (départ), dernier trajet
  public long lcAt, lcDurMs;
  public double lcKwh, lcCost;

  /** Monnaie du coût, vide si aucun prix n'était renseigné (0.11.15). */
  public String lcCur = "";

  public int lcFrom, lcTo;
  public boolean lcExact;
  // Navigation
  public boolean navActive;
  public String navSource = "", navNext = "", navDestLabel = "";
  public int navManeuver, navDistM, navDestM, navEtaMin;

  /** Guidage demandé, en attente de la première notification Maps. */
  public boolean navWaiting, navRetried;

  public long navLastSent;
  public String navShown = "";
  // Aperçu du tableau de bord (simulateur du relais) : calculé même sans moto connectée
  public String prevText;
  public int prevManeuver, prevDistM, prevDestM;
  public long prevEta;
  public boolean prevSent;
  // Limitation de vitesse (OpenStreetMap)
  public int speedLimit;
  // État de la recherche de limite (SpeedLimits.S_…), serveur, âge (s), erreur, nouvel essai (s)
  public String limStatus = "off";
  public String limServer = "";
  public int limAgeS = -1;
  public String limError = "";
  public int limRetryS;
  // Origine de la position (PhoneLocation.SRC_… : gps, network, passive, bike ; "" si aucune)
  public String limPos = "";

  /** Journal détaillé de la limite de vitesse (réglage, GPS et guidage). */
  public boolean limVerbose;

  public boolean limitOnDash = true, avoidTolls = true, avoidHighways = true;

  /** Vitesse GPS à côté de la limite sur le tableau de bord (0.9.31, décochée par défaut). */
  public boolean speedOnDash;

  /** Pluie sur le trajet (0.9.28, réglage GPS et guidage) : calcul fait par l'iPhone. */
  public boolean routeRain = true;

  /** Batterie à l'arrivée sur l'écran GPS (0.11.11, décochée par défaut) : calcul de la page. */
  public boolean arrBatt;

  // Relais et téléphone
  public String relayIps = "", version = "", appMode = "", client = "", dashUnit = "kmh";

  /** Langue du relais et du tableau de bord (0.12.4) : fr ou en. */
  public String dashLang = "";

  /** Délai de l'arrêt automatique du guidage, en secondes (réglage de la page, 0.12.4). */
  public int autoStopSec = 60;

  public int phoneBatt = -1;
  public float phoneTempC;
  public boolean phonePlugged;
  // Mesure des envois de guidage (case cochée dans Admin) et maintien réglé
  // Zones de danger
  public boolean dzOn = true, dzPn = true, dzHaz = true, dzCam, inDanger;
  public int[] dzLen = {4000, 2000, 500, 250};
  public int radarsCount;
  public String radarsState = "none";

  /** Date du fichier des radars (JJ/MM/AAAA). */
  public String radarsFileDate = "";

  /** Dernier message des données radars, dans chaque langue. */
  public Translated radarsMsg = Translated.NONE;

  /** Traitement Geofabrik en cours (objet JSON de GfJob), pour la pastille d'accueil (0.10.2). */
  public String gfJson = "";

  /** Dernière position de la moto (objet JSON de Parking), "" si aucune (0.11.16). */
  public String parkJson = "";

  /** Mesure de performance en cours (objet JSON de PerfMode), "" sinon (0.11.0). */
  public String perfJson = "";

  /** Dernière mesure des capteurs : date (ms, 0 jamais) et plus long intervalle GPS (s, -1). */
  public long sensorsAt;

  public double sensorsGpsMax = -1;
  public long radarsCheckedAt;
  public boolean measure;
  public int keepaliveSec = 8, mFramesMin, mBytesMin, mCreditsMin, mRepliesMin, mFramesTotal;

  /** Nom du mode actif, "" si inconnu. */
  public String modeName() {
    return activeMode >= 0 && activeMode < modes.size() ? modes.get(activeMode).name : "";
  }

  private void positions(StringBuilder s, boolean includeGps) {
    kv(s, "gpsValid", gpsValid && includeGps);
    if (gpsValid && includeGps) {
      kv(s, "lat", lat);
      kv(s, "lon", lon);
    }
    if (includeGps && !parkJson.isEmpty()) {
      s.append("\"park\":").append(parkJson).append(',');
    }
    kv(s, "relayPos", relayPos && includeGps);
    if (relayPos && includeGps) {
      kv(s, "relayLat", relayLat);
      kv(s, "relayLon", relayLon);
    }
  }

  public synchronized String toJson(boolean includeGps) {
    StringBuilder s = new StringBuilder(1024);
    s.append('{');
    kv(s, "link", Translated.spec(link));
    kv(s, "connected", connected);
    kv(s, "released", released);
    kv(s, "bikeStuck", bikeStuck);
    kv(s, "model", model);
    kv(s, "protocol", protocol);
    kv(s, "soc", soc);
    kv(s, "target", chargeTarget);
    kv(s, "plugged", plugged);
    kv(s, "charging", charging);
    kv(s, "ready", ready);
    kv(s, "powerW", chargePowerW);
    kv(s, "remainMin", chargeRemainMin);
    kv(s, "odoKm", odoKm);
    kv(s, "energyKwh", energyKwh);
    kv(s, "speedKmh", speedKmh);
    positions(s, includeGps);
    kv(s, "activeMode", activeMode);
    s.append("\"modes\":");
    modes(s, modes);
    s.append(',');
    s.append("\"factoryModes\":");
    modes(s, factoryModes);
    s.append(',');
    kv(s, "lastStatus", lastStatus);
    kv(s, "lastLive", lastLive);
    kv(s, "lcAt", lcAt);
    kv(s, "lcFrom", lcFrom);
    kv(s, "lcTo", lcTo);
    kv(s, "lcExact", lcExact);
    kv(s, "lcDurMin", (int) Math.round(lcDurMs / 60000.0));
    kv(s, "lcKwh", lcKwh);
    kv(s, "lcCost", lcCost);
    kv(s, "lcCur", lcCur);
    kv(s, "jrnVer", jrnVer);
    kv(s, "bkAt", bkAt);
    kv(s, "bkDir", bkDir);
    kv(s, "copyBad", copyBad);
    kv(s, "faultNew", faultNew);
    kv(s, "bkErr", bkErr);
    kv(s, "ccFrom", ccFrom);
    kv(s, "ccGap", ccGap);
    kv(s, "ltKm", ltKm);
    kv(s, "ltPct", ltPct);
    kv(s, "rangeKm", rangeKm);
    kv(s, "rangeN", rangeN);
    kv(s, "tripActive", tripActive);
    kv(s, "capOn", capOn);
    kv(s, "capLines", capLines);
    if (!Double.isNaN(extTempC)) {
      kv(s, "extTempC", extTempC);
    }
    kv(s, "navActive", navActive);
    kv(s, "navSource", navSource);
    kv(s, "navNext", navNext);
    kv(s, "navDestLabel", navDestLabel);
    kv(s, "navManeuver", navManeuver);
    kv(s, "navDistM", navDistM);
    kv(s, "navDestM", navDestM);
    kv(s, "navEtaMin", navEtaMin);
    kv(s, "navLastSent", navLastSent);
    kv(s, "navShown", navShown);
    kv(s, "speedLimit", speedLimit);
    kv(s, "limStatus", limStatus);
    kv(s, "limServer", limServer);
    kv(s, "limAgeS", limAgeS);
    kv(s, "limError", limError);
    kv(s, "limRetryS", limRetryS);
    kv(s, "limPos", limPos);
    kv(s, "limitOnDash", limitOnDash);
    kv(s, "speedOnDash", speedOnDash);
    kv(s, "limVerbose", limVerbose);
    kv(s, "avoidTolls", avoidTolls);
    kv(s, "avoidHighways", avoidHighways);
    kv(s, "routeRain", routeRain);
    kv(s, "arrBatt", arrBatt);
    kv(s, "relayIps", relayIps);
    kv(s, "version", version);
    kv(s, "appMode", appMode);
    kv(s, "client", client);
    kv(s, "dashUnit", dashUnit);
    kv(s, "dashLang", dashLang);
    kv(s, "autoStopSec", autoStopSec);
    kv(s, "navWaiting", navWaiting);
    kv(s, "navRetried", navRetried);
    kv(s, "dzOn", dzOn);
    kv(s, "dzPn", dzPn);
    kv(s, "dzHaz", dzHaz);
    kv(s, "dzCam", dzCam);
    kv(s, "inDanger", inDanger);
    s.append("\"dzLen\":[")
        .append(dzLen[0])
        .append(',')
        .append(dzLen[1])
        .append(',')
        .append(dzLen[2])
        .append(',')
        .append(dzLen[3])
        .append("],");
    kv(s, "radarsCount", radarsCount);
    kv(s, "radarsState", radarsState);
    kv(s, "radarsFileDate", radarsFileDate);
    kv(s, "radarsCheckedAt", radarsCheckedAt);
    kv(s, "radarsMsg", radarsMsg);
    s.append("\"gf\":").append(gfJson.isEmpty() ? "null" : gfJson).append(',');
    s.append("\"perf\":").append(perfJson.isEmpty() ? "null" : perfJson).append(',');
    kv(s, "sensorsAt", sensorsAt);
    kv(s, "tripsOn", tripsOn);
    kv(s, "traceOn", traceOn);
    kv(s, "sensorsGpsMax", sensorsGpsMax);
    kv(s, "measure", measure);
    kv(s, "keepaliveSec", keepaliveSec);
    kv(s, "mFramesMin", mFramesMin);
    kv(s, "mBytesMin", mBytesMin);
    kv(s, "mCreditsMin", mCreditsMin);
    kv(s, "mRepliesMin", mRepliesMin);
    kv(s, "mFramesTotal", mFramesTotal);
    kv(s, "phoneBatt", phoneBatt);
    kv(s, "phoneTempC", (double) phoneTempC);
    kv(s, "phonePlugged", phonePlugged);
    s.append("\"now\":").append(System.currentTimeMillis());
    s.append('}');
    return s.toString();
  }

  private static void modes(StringBuilder s, List<Mode> l) {
    s.append('[');
    for (int i = 0; i < l.size(); i++) {
      Mode m = l.get(i);
      if (i > 0) {
        s.append(',');
      }
      s.append('{');
      kv(s, "name", m.name);
      kv(s, "mph", m.mph);
      kv(s, "torque", m.torque);
      kv(s, "regen", m.regen);
      kv(s, "regenBrake", m.regenBrake);
      kv(s, "power", m.power);
      kv(s, "etc", m.etc);
      kv(s, "abs", m.abs);
      s.append("\"color\":").append(m.color);
      s.append('}');
    }
    s.append(']');
  }

  /** « "k":valeur, » : une seule écriture de la clé (0.11.10). */
  private static void put(StringBuilder s, String k, String raw) {
    s.append('"').append(k).append("\":").append(raw).append(',');
  }

  public static void kv(StringBuilder s, String k, String v) {
    put(s, k, q(v));
  }

  /** Texte dans chaque langue : k en français, kEn en anglais. */
  public static void kv(StringBuilder s, String k, Translated v) {
    for (String l : Lang.known()) {
      kv(s, Translated.field(k, l), v.in(l));
    }
  }

  public static void kv(StringBuilder s, String k, boolean v) {
    put(s, k, String.valueOf(v));
  }

  public static void kv(StringBuilder s, String k, int v) {
    put(s, k, String.valueOf(v));
  }

  public static void kv(StringBuilder s, String k, long v) {
    put(s, k, String.valueOf(v));
  }

  public static void kv(StringBuilder s, String k, double v) {
    put(s, k, String.format(Locale.US, "%.6f", v));
  }

  public static String q(String v) {
    if (v == null) {
      v = "";
    }
    StringBuilder s = new StringBuilder(v.length() + 2).append('"');
    for (int i = 0; i < v.length(); i++) {
      char c = v.charAt(i);
      if (c == '"' || c == '\\') {
        s.append('\\').append(c);
      } else if (c < 0x20) {
        s.append(String.format("\\u%04x", (int) c));
      } else {
        s.append(c);
      }
    }
    return s.append('"').toString();
  }
}
