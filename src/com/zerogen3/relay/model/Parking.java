package com.zerogen3.relay.model;

/**
 * Dernière position de la moto (0.11.16) : suivie en roulant, moto connectée et contact mis, puis
 * datée à la coupure du contact. Une seule position gardée, dans les préférences du relais ; jamais
 * dans le journal ni dans la sauvegarde.
 */
public final class Parking {
  /** Clé de la position gardée (exclue de la sauvegarde). */
  public static final String KEY = "parkPos";

  public static final String SRC_GPS = "gps";
  public static final String SRC_BIKE = "bike";
  public static final String SRC_GUIDE = "guide";

  /** Position du téléphone relais acceptée : 10 s au plus. */
  static final long PHONE_MS = 10_000;

  /** Position donnée par la moto acceptée : 20 s au plus. */
  static final long BIKE_MS = 20_000;

  /** À l'arrivée d'un guidage, la destination ne sert que sans position depuis 1 min. */
  static final long GUIDE_MS = 60_000;

  /** Écriture au plus une fois par minute en roulant. */
  static final long SAVE_MS = 60_000;

  /** Position datée. */
  public static final class Spot {
    public final double lat;
    public final double lon;
    public final long at;

    /** Position lat, lon à l'instant at. */
    public Spot(double lat, double lon, long at) {
      this.lat = lat;
      this.lon = lon;
      this.at = at;
    }

    boolean same(Spot o) {
      return o != null && Double.compare(lat, o.lat) == 0 && Double.compare(lon, o.lon) == 0;
    }
  }

  private Spot spot;
  private String src = SRC_GPS;
  private int accuracy = -1;
  private long parkedAt;
  private long savedAt;
  private String unsaved;
  private Spot lastBike;
  private boolean riding;
  private boolean moved;
  private boolean guided;

  /** Reprend la dernière position gardée (null : aucune ; illisible : oubliée). */
  public Parking(String saved) {
    if (saved == null) {
      return;
    }
    try {
      String[] p = saved.split("\\|");
      accuracy = Integer.parseInt(p[4]);
      parkedAt = Long.parseLong(p[5]);
      src = p[3];
      spot = new Spot(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Long.parseLong(p[2]));
    } catch (RuntimeException e) {
      parkedAt = 0;
    }
  }

  /** Texte à garder dans les préférences, ou null si rien n'a changé. */
  public synchronized String toSave() {
    String v = unsaved;
    unsaved = null;
    return v;
  }

  /**
   * Toutes les 5 s, moto connectée et contact mis. phone : position du téléphone relais (précise à
   * accM mètres) ; bike : position donnée par la moto, ou null ; dest : destination du guidage si
   * l'arrivée est détectée, sinon null.
   */
  public synchronized void ride(Spot phone, float accM, Spot bike, Spot dest, long now) {
    riding = true;
    boolean changed = bike != null && lastBike != null && !bike.same(lastBike);
    lastBike = bike;
    if (phone != null && now - phone.at < PHONE_MS) {
      set(phone, SRC_GPS, Math.round(accM), now);
    } else if (changed && now - bike.at < BIKE_MS) {
      set(bike, SRC_BIKE, -1, now); // coordonnées figées (sous terre) : ignorées
    }
    arrived(dest, now);
  }

  private void arrived(Spot dest, long now) {
    if (dest == null) {
      guided = false;
    } else if (!guided) {
      guided = true;
      if (!moved || now - spot.at > GUIDE_MS) {
        set(new Spot(dest.lat, dest.lon, now), SRC_GUIDE, -1, now);
      }
    }
  }

  private void set(Spot s, String from, int acc, long now) {
    spot = s;
    src = from;
    accuracy = acc;
    parkedAt = 0;
    if (!moved || SRC_GUIDE.equals(from) || now - savedAt >= SAVE_MS) {
      save(now);
    }
    moved = true;
  }

  /** Contact coupé : la dernière position du trajet devient celle de la moto garée. */
  public synchronized void off(long now) {
    if (riding && moved) {
      parkedAt = now;
      save(now);
    }
    riding = false;
    moved = false;
    lastBike = null;
  }

  private void save(long now) {
    savedAt = now;
    unsaved =
        spot.lat + "|" + spot.lon + "|" + spot.at + "|" + src + "|" + accuracy + "|" + parkedAt;
  }

  /** Objet JSON pour la page, "" si aucune position. */
  public synchronized String json() {
    if (spot == null) {
      return "";
    }
    return "{\"lat\":"
        + spot.lat
        + ",\"lon\":"
        + spot.lon
        + ",\"at\":"
        + spot.at
        + ",\"src\":"
        + BikeState.q(src)
        + ",\"acc\":"
        + accuracy
        + ",\"parkedAt\":"
        + parkedAt
        + "}";
  }
}
