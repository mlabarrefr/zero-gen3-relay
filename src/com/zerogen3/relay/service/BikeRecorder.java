package com.zerogen3.relay.service;

import android.content.SharedPreferences;
import com.zerogen3.relay.ble.Capture;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.ChargeLog;
import com.zerogen3.relay.model.Journal;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.model.Parking;
import com.zerogen3.relay.model.Tariff;
import com.zerogen3.relay.model.TraceStore;
import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;

/**
 * Enregistrement des données de la moto : trajets, charges (énergie et coût), capture des octets
 * inconnus, température extérieure pendant un trajet ou une capture.
 */
public final class BikeRecorder {
  static final long TEMP_EVERY_MS = 15 * 60000L;
  static final long TEMP_RETRY_MS = 10 * 60000L;
  static final long PHONE_FIX_MAX_MS = 20 * 60000L;

  /** Position du téléphone retenue pour la trace : 10 s au plus (moto sans position GPS). */
  static final long TRACE_FIX_MAX_MS = 10000L;

  private final BikeState st;
  private final SharedPreferences prefs;
  private final Access.Store store;
  private final ZeroBle ble;
  private final ExecutorService net;
  private final Logger log;
  private final PhoneLocation location;
  private final Parking parking;
  private final Journal journal;
  private final ChargeLog charges;
  private final Capture capture;
  private final TraceStore traces;
  private volatile double extTemp = Double.NaN;
  private volatile long extTempAt;
  private boolean wasPlugged;

  /** Crée l'enregistrement (journaux dans store, capture dans captureFile). */
  public BikeRecorder(
      BikeState st,
      SharedPreferences prefs,
      Access.Store store,
      File captureFile,
      ZeroBle ble,
      ExecutorService net,
      Logger log,
      PhoneLocation location) {
    this.st = st;
    this.prefs = prefs;
    this.store = store;
    this.parking = new Parking(store.get(Parking.KEY));
    this.ble = ble;
    this.net = net;
    this.log = log;
    this.location = location;
    charges = new ChargeLog(store);
    journal = new Journal(store);
    capture = new Capture(captureFile);
    traces = new TraceStore(new File(captureFile.getParentFile(), "traces"));
    showLastCharge();
    journal.setCapacityDefault(tariff().capKwh);
  }

  /** Trace GPS d'un trajet en GPX (0.11.1), null s'il n'y en a pas. */
  public String traceGpx(long start) {
    return traces.gpx(start);
  }

  /** Vrai si le trajet a une trace GPS. */
  public boolean hasTrace(long start) {
    return traces.has(start);
  }

  /** Supprime la trace d'un trajet. */
  public void forgetTrace(long start) {
    traces.delete(start);
  }

  /** Supprime toutes les traces (journal des trajets effacé). */
  public void forgetTraces() {
    traces.clear();
  }

  /** Journal des trajets et des charges. */
  public Journal journal() {
    return journal;
  }

  /** Charges en cours et dernière charge. */
  public ChargeLog charges() {
    return charges;
  }

  /** Capture des octets inconnus. */
  public Capture capture() {
    return capture;
  }

  /** Prix du kWh, pertes et capacité nominale. */
  public Tariff tariff() {
    return Tariff.load(store);
  }

  /** Enregistre de nouveaux prix ; la capacité nominale sert de valeur par défaut. */
  public void saveTariff(Tariff t) {
    t.save(store);
    journal.setCapacityDefault(t.capKwh);
    log.log(LogText.tariff(t));
  }

  /** Capture des octets inconnus activée. */
  public boolean captureOn() {
    return prefs.getBoolean("capture", false);
  }

  /** Alimentation USB du téléphone (contact mis ou coupé) : début ou fin de trajet. */
  public void power(boolean plugged) {
    if (!plugged) {
      parking.off(System.currentTimeMillis());
      savePark();
    }
    int before = journal.trips().size();
    journal.power(plugged, System.currentTimeMillis());
    if (journal.trips().size() != before) {
      logTrip();
    }
  }

  /** Contact mis, moto connectée (toutes les 5 s) : dernière position de la moto (0.11.16). */
  public void ride(Parking.Spot arrivedAt) {
    long now = System.currentTimeMillis();
    GpsFix f = location.fix();
    Parking.Spot bike = null;
    synchronized (st) {
      if (st.gpsValid) {
        bike = new Parking.Spot(st.lat, st.lon, st.lastLive);
      }
    }
    parking.ride(new Parking.Spot(f.lat(), f.lon(), f.at), f.accuracy(), bike, arrivedAt, now);
    savePark();
  }

  private void savePark() {
    String v = parking.toSave();
    if (v != null) {
      store.put(Parking.KEY, v);
    }
  }

  /** Dernière position de la moto (objet JSON), "" si aucune. */
  public String parkJson() {
    return parking.json();
  }

  /** Trame reçue, déjà appliquée à l'état (à appeler sous le verrou de st). */
  public void frame(Proto.Frame f) {
    long now = System.currentTimeMillis();
    if (f.type == Proto.T_STATUS || f.type == Proto.T_LIVE) {
      if (captureOn()) {
        capture.frame(f.type, f.payload, st, extTemp, now);
      }
      if (st.lastStatus > 0) {
        int n = journal.trips().size();
        journal.setRecording(prefs.getBoolean("tripsOn", true));
        journal.bike(st.plugged, st.soc, st.odoKm, now, st.speedKmh, st.modeName(), st.energyKwh);
        if (journal.trips().size() != n) {
          logTrip();
        }
      }
      if (f.type == Proto.T_LIVE) {
        drive(now);
      }
    }
    if (f.type == Proto.T_STATUS) {
      status(now);
    }
  }

  /** Trame live pendant un trajet : puissance, couple et, si le réglage est activé, la trace. */
  private void drive(long now) {
    journal.drive(now, st.powerKw, st.torqueNm);
    double[] at = position(now);
    if (at != null) {
      journal.move(at[0], at[1]); // vent sur le trajet (0.11.7) : cap seulement
    }
    long start = journal.tripStart();
    if (start == 0 || !prefs.getBoolean("traceOn", false)) {
      return;
    }
    double[] pos =
        st.gpsValid ? new double[] {st.lat, st.lon} : location.phone(now, TRACE_FIX_MAX_MS);
    if (pos != null) {
      traces.add(start, now, pos[0], pos[1], st.speedKmh);
    }
  }

  private void status(long now) {
    if (st.plugged && !wasPlugged) {
      ble.send(Proto.request(Proto.T_CHARGE_TARGET), "ChargeTarget"); // charge max au branchement
    }
    wasPlugged = st.plugged;
    long before = st.lcAt;
    charges.update(
        st.plugged, st.charging, st.soc, now, st.chargePowerW, tariff(), TimeZone.getDefault());
    charges.target(st.chargeTarget, st.soc, now);
    chargeSeen(before);
  }

  /**
   * Toutes les 5 s (Poller) : lien moto et USB du relais coupés pendant une charge, la charge est
   * close sans attendre le débranchement (0.11.10).
   */
  public void chargeTick(boolean link, boolean usb) {
    long before = st.lcAt;
    if (charges.offline(link, usb, System.currentTimeMillis())) {
      chargeSeen(before);
    }
  }

  /** Après un relevé : affiche la dernière charge et la journalise si elle vient de se clore. */
  private void chargeSeen(long before) {
    showLastCharge();
    if (st.lcAt != before) {
      chargeEnded();
    }
  }

  private void chargeEnded() {
    ChargeLog.Last cl = charges.last();
    int minutes = (int) Math.round(st.lcDurMs / 60000.0);
    journal.addCharge(
        st.lcAt,
        st.lcFrom,
        st.lcTo,
        minutes,
        st.lcExact,
        cl.kwhHp,
        cl.kwhHc,
        cl.cost,
        cl.complete,
        cl.tariff,
        new Journal.ChargeExtra(
            cl.powerMaxW, cl.dur80Ms < 0 ? -1 : (int) Math.round(cl.dur80Ms / 60000.0), extTemp));
    if (cl.kwhHp + cl.kwhHc > 0) {
      log.log(LogText.chargeEnergy(cl));
    }
    log.log(LogText.chargeEnd(st.lcExact, st.lcFrom, st.lcTo, st.lcDurMs > 0 ? minutes : -1));
  }

  private void showLastCharge() {
    ChargeLog.Last l = charges.last();
    if (l == null) {
      return;
    }
    synchronized (st) {
      st.lcAt = l.at;
      st.lcFrom = l.from;
      st.lcTo = l.to;
      st.lcExact = l.exact;
      st.lcDurMs = l.durMs;
      st.lcKwh = l.kwhHp + l.kwhHc;
      st.lcCost = l.cost;
      st.lcCur = l.tariff.isEmpty() ? "" : Tariff.currencyOf(l.tariff);
    }
  }

  private void logTrip() {
    List<Journal.Trip> t = journal.trips();
    if (t.isEmpty()) {
      return;
    }
    log.log(LogText.trip(t.get(t.size() - 1)));
  }

  /**
   * Température extérieure (Open-Meteo) au point actuel : pendant un trajet ou une capture, toutes
   * les 15 min.
   */
  public void tempTick() {
    long now = System.currentTimeMillis();
    if (!(journal.tripActive() || captureOn()) || now - extTempAt < TEMP_EVERY_MS) {
      return;
    }
    double[] p = position(now);
    if (p == null) {
      return;
    }
    extTempAt = now;
    final String u =
        String.format(
            Locale.ROOT,
            "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f"
                + "&current=temperature_2m,precipitation,wind_speed_10m,wind_direction_10m",
            p[0],
            p[1]);
    net.execute(
        new Runnable() {
          @Override
          public void run() {
            fetchTemp(u);
          }
        });
  }

  private double[] position(long now) {
    synchronized (st) {
      if (st.gpsValid) {
        return new double[] {st.lat, st.lon};
      }
    }
    return location.phone(now, PHONE_FIX_MAX_MS);
  }

  private void fetchTemp(String url) {
    try {
      JSONObject cur = new JSONObject(new String(Http.get(url), "UTF-8")).getJSONObject("current");
      double c = cur.getDouble("temperature_2m");
      extTemp = c;
      journal.temp(c);
      if (cur.has("wind_speed_10m")) {
        journal.weather(
            cur.optDouble("precipitation", 0),
            cur.getDouble("wind_speed_10m"),
            cur.getDouble("wind_direction_10m"));
      }
      synchronized (st) {
        st.extTempC = c;
      }
    } catch (Exception e) {
      extTempAt = System.currentTimeMillis() - TEMP_RETRY_MS; // nouvel essai dans 5 min
    }
  }
}
