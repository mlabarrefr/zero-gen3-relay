package com.zerogen3.relay.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Journaux des charges et des trajets (Java pur, testable), 500 entrées au plus chacun. Trajet : du
 * contact mis (alimentation USB du relais) au contact coupé, moto non branchée au chargeur. Trajet
 * complet : données de la moto reçues dans les 2 min après le début et dans la dernière minute
 * avant la fin. Portée estimée : % actuel × (km ÷ % consommés) des 10 derniers trajets complets
 * d'au moins 5 km et 3 %.
 */
public final class Journal {
  public static final int MAX = 2000, RANGE_TRIPS = 10;
  public static final double MIN_KM = 5, MIN_PCT = 3;

  public static final class Charge {
    public long at;
    public int from, to, durMin;
    public boolean exact, complete;
    public double kwhHp, kwhHc, cost;
    public String tariff = "";
    /** Puissance max (W), durée jusqu'à 80 % (min, -1), température extérieure (0.11.1). */
    public int powerMaxW = -1;
    public int dur80Min = -1;
    public double tempC = Double.NaN;

    public double kwh() {
      return kwhHp + kwhHc;
    }
  }

  public static final class Trip {
    public long start, end;
    public double km;
    public int from, to, min;
    public double tempC = Double.NaN;
    public boolean ok;
    public int whKm = -1;

    /** Valeurs ajoutées en 0.10.4 (-1, "" ou NaN pour les trajets plus anciens). */
    public int vmax = -1;

    public int movingS = -1;
    public int stopS = -1;
    public int modeChanges;
    public int kwh0 = -1;
    public int kwh1 = -1;
    public String mode = "";
    public double temp0 = Double.NaN;
    public double temp1 = Double.NaN;
    public double odo0 = -1;
    public double odo1 = -1;
    /** Énergie consommée, récupérée (kWh, NaN), puissance (kW), couple (N·m) max (0.11.1). */
    public double kwhOut = Double.NaN;
    public double kwhIn = Double.NaN;
    /** Durée relevée (s) pour l'énergie, -1 si inconnue (avant la 0.11.12). */
    public int coveredS = -1;
    public int powerMax = -1;
    public int torqueMax = -1;
    /** Pluie (mm, NaN), pluie max (mm/h), vent (km/h, -1), direction (°), vent de face (0.11.7). */
    public double rainMm = Double.NaN;
    public double rainMax = Double.NaN;
    public int windKmh = -1;
    public int windDir = -1;
    public double windHead = Double.NaN;

    public int pct() {
      return from - to;
    }

    public double kmh() {
      return min > 0 ? km * 60.0 / min : 0;
    }

    public boolean usable() {
      return ok && km >= MIN_KM && pct() >= MIN_PCT;
    }
  }

  /** Essai de performance (0.11.0) : temps par seuil en s (NaN si non atteint). */
  public static final class Perf {
    public long at;
    public String type = "";
    public String unit = "kmh";
    public double[] times = new double[0];
    public double vmaxKmh = -1;
    public double maxG = -1;
    public String mode = "";
    public double tempC = Double.NaN;
    /** % de batterie au départ de l'essai, -1 si inconnu (0.11.1). */
    public int soc = -1;

    /** Essai terminé x (temps par seuil, vitesse max m/s, G max, % au départ), noté maintenant. */
    public static Perf of(double[] x, int n, String type, boolean mph, String mode, double t) {
      Perf p = new Perf();
      p.at = System.currentTimeMillis();
      p.type = type;
      p.unit = mph ? "mph" : "kmh";
      p.times = java.util.Arrays.copyOf(x, n);
      p.vmaxKmh = x[n] * 3.6;
      p.maxG = x[n + 1];
      p.mode = mode == null ? "" : mode;
      p.tempC = t;
      p.soc = x.length > n + 2 ? (int) x[n + 2] : -1;
      return p;
    }
  }

  private final Access.Store store;

  public Journal(Access.Store store) {
    this.store = store;
  }

  // ---------- Charges ----------
  public synchronized void addCharge(long at, int from, int to, int durMin, boolean exact) {
    addCharge(at, from, to, durMin, exact, 0, 0, 0, false, "", ChargeExtra.NONE);
  }

  /**
   * Charge avec énergie (kWh HP / HC), coût calculé pendant la charge (jamais recalculé) et prix
   * appliqués.
   */
  public synchronized void addCharge(
      long at,
      int from,
      int to,
      int durMin,
      boolean exact,
      double kwhHp,
      double kwhHc,
      double cost,
      boolean complete,
      String tariff,
      ChargeExtra extra) {
    add(
        "jr.c",
        at
            + "|"
            + from
            + "|"
            + to
            + "|"
            + durMin
            + "|"
            + (exact ? 1 : 0)
            + "|"
            + String.format(Locale.ROOT, "%.3f|%.3f|%.4f", kwhHp, kwhHc, cost)
            + "|"
            + (complete ? 1 : 0)
            + "|"
            + (tariff == null ? "" : tariff.replace("|", " ").replace("\n", " "))
            + extra.line());
  }

  /** Mesures ajoutées à une charge (0.11.1) : puissance max, durée jusqu'à 80 %, température. */
  public static final class ChargeExtra {
    public static final ChargeExtra NONE = new ChargeExtra(-1, -1, Double.NaN);
    final int powerMaxW;
    final int dur80Min;
    final double tempC;

    /** Puissance max (W, -1), durée jusqu'à 80 % (min, -1), température extérieure (°C, NaN). */
    public ChargeExtra(int powerMaxW, int dur80Min, double tempC) {
      this.powerMaxW = powerMaxW;
      this.dur80Min = dur80Min;
      this.tempC = tempC;
    }

    String line() {
      String t = Double.isNaN(tempC) ? "" : String.format(Locale.ROOT, "%.1f", tempC);
      return "|" + powerMaxW + "|" + dur80Min + "|" + t;
    }
  }

  /**
   * Capacité mesurée (kWh pour 100 %) : charges complètes d'au moins 30 % ; 0 si aucune. n[0] =
   * charges retenues.
   */
  public synchronized double capacity(int[] n) {
    double kwh = 0;
    int pct = 0, k = 0;
    for (Charge c : charges()) {
      if (c.complete && c.to - c.from >= 30 && c.kwh() > 0) {
        kwh += c.kwh();
        pct += c.to - c.from;
        k++;
      }
    }
    if (n != null) {
      n[0] = k;
    }
    return pct > 0 ? kwh * 100.0 / pct : 0;
  }

  private double capDefault = 14.4;

  public synchronized void setCapacityDefault(double kwh) {
    if (kwh > 0) {
      capDefault = kwh;
    }
  }

  /** Capacité utilisée : mesurée si possible, sinon la valeur nominale réglée. */
  public synchronized double capacityUsed() {
    double c = capacity(null);
    return c > 0 ? c : capDefault;
  }

  public synchronized List<Charge> charges() {
    List<Charge> out = new ArrayList<Charge>();
    for (String l : lines("jr.c")) {
      try {
        String[] p = l.split("\\|", -1);
        Charge c = new Charge();
        c.at = Long.parseLong(p[0]);
        c.from = Integer.parseInt(p[1]);
        c.to = Integer.parseInt(p[2]);
        c.durMin = Integer.parseInt(p[3]);
        c.exact = "1".equals(p[4]);
        if (p.length > 9) {
          c.kwhHp = Double.parseDouble(p[5]);
          c.kwhHc = Double.parseDouble(p[6]);
          c.cost = Double.parseDouble(p[7]);
          c.complete = "1".equals(p[8]);
          c.tariff = p[9];
        }
        if (p.length > 12) {
          c.powerMaxW = Integer.parseInt(p[10]);
          c.dur80Min = Integer.parseInt(p[11]);
          c.tempC = p[12].length() > 0 ? Double.parseDouble(p[12]) : Double.NaN;
        }
        out.add(c);
      } catch (Exception ignored) {
      }
    }
    return out;
  }

  // ---------- Trajets ----------
  private boolean powered, active, have, late;
  private boolean recording = true;
  private boolean manual;
  private final TripPower power = new TripPower();
  private final TripWeather weather = new TripWeather();
  private long startAt, lastSeen;
  private double startOdo, lastOdo;
  private int startSoc, lastSoc;
  private double tempSum;
  private int tempN;
  private final TripStats stats = new TripStats();

  /** Alimentation USB du relais (contact mis / coupé). */
  public synchronized void power(boolean on, long now) {
    if (on == powered) {
      return;
    }
    powered = on;
    if (on) {
      begin(now);
    } else {
      finish(now);
    }
  }

  /** Enregistrement automatique des trajets (réglage, 0.11.1). */
  public synchronized void setRecording(boolean on) {
    recording = on;
  }

  /**
   * Enregistre le trajet en cours alors que l'enregistrement automatique est coupé (0.11.1) : vrai
   * si le contact est mis et qu'aucun trajet n'était enregistré.
   */
  public synchronized boolean recordNow(long now) {
    if (!powered || active) {
      return false;
    }
    manual = true;
    begin(now);
    return true;
  }

  /** Début du trajet en cours (ms), 0 si aucun. */
  public synchronized long tripStart() {
    return active ? startAt : 0;
  }

  /** Puissance (kW) et couple (N·m) de la trame live, pendant un trajet (0.11.1). */
  public synchronized void drive(long now, int kw, int nm) {
    if (active) {
      power.sample(now, kw, nm);
    }
  }

  /** Relevé météo pendant un trajet (0.11.7) : pluie des 15 min (mm), vent (km/h, °). */
  public synchronized void weather(double rain15Mm, double windKmh, double fromDeg) {
    if (active) {
      weather.sample(rain15Mm, windKmh, fromDeg);
    }
  }

  /** Position de la moto pendant un trajet (0.11.7) : cap pour le vent de face ; non gardée. */
  public synchronized void move(double lat, double lon) {
    if (active) {
      weather.move(lat, lon);
    }
  }

  private void begin(long now) {
    if (!recording && !manual) {
      active = false;
      return;
    }
    manual = false;
    active = true;
    have = false;
    late = false;
    startAt = now;
    tempSum = 0;
    tempN = 0;
    stats.reset();
    power.reset();
    weather.reset();
  }

  /** Trame d'état ou Live reçue : branchée au chargeur, %, compteur (km, -1 si inconnu). */
  public synchronized void bike(boolean plugged, int soc, double odoKm, long now) {
    bike(plugged, soc, odoKm, now, 0, "", -1);
  }

  /** Idem, avec la vitesse (km/h), le mode actif et le compteur d'énergie de la moto (kWh). */
  public synchronized void bike(
      boolean plugged, int soc, double odoKm, long now, double kmh, String mode, int kwh) {
    if (!powered) {
      return;
    }
    if (plugged) {
      if (active) {
        finish(now);
      }
      active = false;
      return;
    }
    if (!active) {
      begin(now); // chargeur débranché, contact toujours mis
    }
    if (soc < 0 || soc > 100 || odoKm < 0) {
      return;
    }
    if (!have) {
      have = true;
      late = now - startAt > 120000;
      startOdo = odoKm;
      startSoc = soc;
    }
    lastOdo = odoKm;
    lastSoc = soc;
    lastSeen = now;
    stats.sample(now, kmh, mode, kwh, odoKm);
  }

  public synchronized void temp(double c) {
    if (active && !Double.isNaN(c)) {
      tempSum += c;
      tempN++;
      stats.temp(c);
    }
  }

  public synchronized boolean tripActive() {
    return active;
  }

  private void finish(long now) {
    boolean wasActive = active;
    active = false;
    if (!wasActive || !have) {
      return;
    }
    double km = Math.round((lastOdo - startOdo) * 10) / 10.0;
    if (km < 0.1) {
      return; // contact mis sans rouler
    }
    boolean ok = !late && now - lastSeen <= 60000;
    int min = (int) Math.round((now - startAt) / 60000.0);
    String t = tempN > 0 ? String.format(Locale.ROOT, "%.1f", tempSum / tempN) : "";
    int pct = startSoc - lastSoc;
    long whKm =
        pct > 0
            ? Math.round(pct / 100.0 * capacityUsed() * 1000 / km)
            : -1; // calculé à la fin du trajet avec la capacité du moment
    add(
        "jr.t",
        startAt
            + "|"
            + now
            + "|"
            + String.format(Locale.ROOT, "%.1f", km)
            + "|"
            + startSoc
            + "|"
            + lastSoc
            + "|"
            + min
            + "|"
            + t
            + "|"
            + (ok ? 1 : 0)
            + "|"
            + whKm
            + tail());
  }

  /** Champs de fin de ligne : statistiques (0.10.4), énergie (0.11.1), météo, durée relevée. */
  private String tail() {
    return stats.line() + power.line() + weather.line() + power.covered();
  }

  /** Dernier trajet enregistré, ou null. */
  public synchronized Trip lastTrip() {
    List<Trip> t = trips();
    return t.isEmpty() ? null : t.get(t.size() - 1);
  }

  private String tripsRaw;
  private List<Trip> tripsRead = new ArrayList<Trip>();

  /** Trajets, du plus ancien au plus récent ; relus seulement quand le journal change (0.12.0). */
  public synchronized List<Trip> trips() {
    String raw = store.get("jr.t");
    if (raw == null || !raw.equals(tripsRaw)) {
      tripsRead = readTrips();
      tripsRaw = raw;
    }
    return new ArrayList<Trip>(tripsRead);
  }

  private List<Trip> readTrips() {
    List<Trip> out = new ArrayList<Trip>();
    for (String l : lines("jr.t")) {
      try {
        String[] p = l.split("\\|", -1);
        Trip t = new Trip();
        t.start = Long.parseLong(p[0]);
        t.end = Long.parseLong(p[1]);
        t.km = Double.parseDouble(p[2]);
        t.from = Integer.parseInt(p[3]);
        t.to = Integer.parseInt(p[4]);
        t.min = Integer.parseInt(p[5]);
        t.tempC = p[6].length() > 0 ? Double.parseDouble(p[6]) : Double.NaN;
        t.ok = "1".equals(p[7]);
        t.whKm = p.length > 8 && p[8].length() > 0 ? Integer.parseInt(p[8]) : -1;
        TripStats.read(t, p, 9);
        TripPower.read(t, p, 20);
        TripWeather.read(t, p, 24);
        TripPower.readCovered(t, p, 29);
        out.add(t);
      } catch (Exception ignored) {
      }
    }
    return out;
  }

  /**
   * km par % consommé (10 derniers trajets utilisables), 0 si aucun ; n = nombre de trajets
   * retenus.
   */
  public synchronized double kmPerPct(int[] n) {
    List<Trip> all = trips();
    double km = 0;
    int pct = 0, k = 0;
    for (int i = all.size() - 1; i >= 0 && k < RANGE_TRIPS; i--) {
      Trip t = all.get(i);
      if (t.usable()) {
        km += t.km;
        pct += t.pct();
        k++;
      }
    }
    if (n != null) {
      n[0] = k;
    }
    return pct > 0 ? km / pct : 0;
  }

  /** Supprime le trajet commencé à cet instant (ms) ; faux s'il n'existe pas. */
  public synchronized boolean removeTrip(long start) {
    List<String> l = lines("jr.t");
    String key = start + "|";
    for (int i = 0; i < l.size(); i++) {
      if (l.get(i).startsWith(key)) {
        l.remove(i);
        StringBuilder sb = new StringBuilder();
        for (String x : l) {
          sb.append(x).append('\n');
        }
        store.put("jr.t", sb.length() > 0 ? sb.toString() : null);
        bump();
        return true;
      }
    }
    return false;
  }

  public synchronized void clear(String which) {
    if ("charges".equals(which)) {
      store.put("jr.c", null);
    } else if ("trips".equals(which)) {
      store.put("jr.t", null);
    } else if ("perfs".equals(which)) {
      store.put("jr.p", null);
    }
    bump();
  }

  // ---------- Performances (0.11.0) ----------

  /** Ajoute un essai de performance. */
  public synchronized void addPerf(Perf p) {
    StringBuilder t = new StringBuilder();
    for (double v : p.times) {
      t.append(t.length() > 0 ? ";" : "").append(Double.isNaN(v) ? "" : fmt3(v));
    }
    add(
        "jr.p",
        p.at
            + "|"
            + p.type
            + "|"
            + p.unit
            + "|"
            + t
            + "|"
            + fmt3(p.vmaxKmh)
            + "|"
            + fmt3(p.maxG)
            + "|"
            + p.mode.replace("|", " ").replace("\n", " ")
            + "|"
            + (Double.isNaN(p.tempC) ? "" : fmt3(p.tempC))
            + "|"
            + p.soc);
  }

  /** Ligne d'essai lisible (sinon ignorée) : date|type|unité|temps;…|vmax|G|mode|température. */
  private static final java.util.regex.Pattern PERF_LINE =
      java.util.regex.Pattern.compile(
          "\\d+\\|[a-z]+\\|(kmh|mph)\\|[0-9.;]*\\|[0-9.-]+\\|[0-9.-]+\\|[^|]*\\|"
              + "(-?[0-9.]+)?(\\|-?\\d+)?");

  private static String fmt3(double v) {
    return String.format(Locale.ROOT, "%.3f", v);
  }

  /** Essais de performance enregistrés, du plus ancien au plus récent. */
  public synchronized List<Perf> perfs() {
    List<Perf> out = new ArrayList<Perf>();
    for (String l : lines("jr.p")) {
      if (PERF_LINE.matcher(l).matches()) {
        out.add(perf(l.split("\\|", -1)));
      }
    }
    return out;
  }

  private static Perf perf(String... p) {
    Perf r = new Perf();
    r.at = Long.parseLong(p[0]);
    r.type = p[1];
    r.unit = p[2];
    String[] t = p[3].split(";", -1);
    r.times = new double[t.length];
    for (int i = 0; i < t.length; i++) {
      r.times[i] = t[i].length() > 0 ? Double.parseDouble(t[i]) : Double.NaN;
    }
    r.vmaxKmh = Double.parseDouble(p[4]);
    r.maxG = Double.parseDouble(p[5]);
    r.mode = p[6];
    r.tempC = p[7].length() > 0 ? Double.parseDouble(p[7]) : Double.NaN;
    r.soc = p.length > 8 ? Integer.parseInt(p[8]) : -1;
    return r;
  }

  /**
   * Version des journaux : change à chaque ajout ou effacement (l'iPhone recopie les journaux quand
   * elle change).
   */
  public synchronized long version() {
    try {
      return Long.parseLong(store.get("jr.v"));
    } catch (Exception e) {
      return 0;
    }
  }

  private void bump() {
    store.put("jr.v", String.valueOf(version() + 1));
  }

  // ---------- Trajets guidés (0.11.7) ----------
  /** Durées d'un trajet guidé, ligne de GuideRun.end. */
  public synchronized void addGuided(String line) {
    add("jr.g", line);
  }

  /** Trajets guidés : {début, min prévues, km × 10, min réelles, arrivé}. */
  public synchronized List<long[]> guided() {
    List<long[]> out = new ArrayList<long[]>();
    for (String l : lines("jr.g")) {
      String[] p = l.split("\\|", -1);
      if (p.length < 5) {
        continue;
      }
      try {
        out.add(
            new long[] {
              Long.parseLong(p[0]),
              Integer.parseInt(p[1]),
              Math.round(Double.parseDouble(p[2]) * 10),
              Integer.parseInt(p[3]),
              Integer.parseInt(p[4])
            });
      } catch (NumberFormatException e) {
        continue; // ligne abîmée : ignorée
      }
    }
    return out;
  }

  // ---------- Stockage : une entrée par ligne ----------
  private List<String> lines(String k) {
    List<String> out = new ArrayList<String>();
    String v = store.get(k);
    if (v != null) {
      for (String l : v.split("\n")) {
        if (l.length() > 0) {
          out.add(l);
        }
      }
    }
    return out;
  }

  private void add(String k, String line) {
    List<String> l = lines(k);
    l.add(line);
    while (l.size() > MAX) {
      l.remove(0);
    }
    StringBuilder sb = new StringBuilder();
    for (String s : l) {
      sb.append(s).append('\n');
    }
    store.put(k, sb.toString());
    bump();
  }
}
