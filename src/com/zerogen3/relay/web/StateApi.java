package com.zerogen3.relay.web;

import android.content.SharedPreferences;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Journal;
import com.zerogen3.relay.service.BackupStore;
import com.zerogen3.relay.service.BikeRecorder;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.service.ExternalCopy;
import com.zerogen3.relay.service.Radars;
import com.zerogen3.relay.service.SensorProbe;
import com.zerogen3.relay.ui.I18n;

/** État de la moto et du relais pour la page (/api/state, /api/log, /api/relay). */
final class StateApi {
  private final RelayService svc;

  StateApi(RelayService svc) {
    this.svc = svc;
  }

  void register(Router r) {
    r.any(
        "/api/state",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return state();
          }
        });
    r.any(
        "/api/log",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return log();
          }
        });
    r.any(
        "/api/relay",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return WebServer.Resp.json(200, new RelayInfo(svc).json());
          }
        });
  }

  private WebServer.Resp log() {
    StringBuilder sb = new StringBuilder("[");
    boolean first = true;
    for (String l : svc.logs().snapshot()) {
      if (!first) {
        sb.append(',');
      }
      sb.append(BikeState.q(l));
      first = false;
    }
    return WebServer.Resp.json(200, sb.append(']').toString());
  }

  private WebServer.Resp state() {
    BikeState st = svc.state();
    synchronized (st) {
      settings(st);
      position(st);
      dangers(st);
      journals(st);
      backup(st);
    }
    return WebServer.Resp.json(200, st.toJson(true));
  }

  private void settings(BikeState st) {
    st.limitOnDash = svc.guidance().limitOnDash();
    st.speedOnDash = svc.guidance().speedOnDash();
    st.limVerbose = svc.limVerbose();
    st.avoidTolls = svc.maps().avoidTolls();
    st.avoidHighways = svc.maps().avoidHighways();
    st.routeRain = svc.maps().routeRain();
    st.arrBatt = svc.prefs().getBoolean("arrBatt", false);
    st.version = RelayService.VERSION;
    st.appMode = Checks.mode(svc);
    st.client = Checks.client(svc);
    st.dashUnit = I18n.mph ? "mph" : "kmh";
    st.dashLang = I18n.en ? I18n.EN : I18n.FR;
    st.autoStopSec = svc.autoStop().delaySec();
    st.measure = svc.guidance().measure();
    st.keepaliveSec = svc.guidance().keepaliveSec();
    st.sensorsAt = SensorProbe.measuredAt(svc);
    st.sensorsGpsMax = SensorProbe.gpsMaxS(svc);
    st.tripsOn = svc.prefs().getBoolean("tripsOn", true);
    st.traceOn = svc.prefs().getBoolean("traceOn", false);
    st.tripActive = svc.recorder().journal().tripActive();
  }

  /** Position du relais, départ du tracé estimé si l'iPhone ne donne pas la sienne. */
  private void position(BikeState st) {
    double[] p = svc.location().current(st, System.currentTimeMillis(), false);
    st.relayPos = p != null;
    if (p != null) {
      st.relayLat = p[0];
      st.relayLon = p[1];
    }
  }

  private void dangers(BikeState st) {
    SharedPreferences prefs = svc.prefs();
    st.dzOn = svc.danger().enabled();
    st.dzPn = prefs.getBoolean("dzPn", true);
    st.dzHaz = prefs.getBoolean("dzHaz", true);
    st.dzCam = prefs.getBoolean("dzCam", false);
    st.dzLen = svc.danger().lengths();
    Radars radars = svc.radars();
    st.radarsCount = radars.count();
    st.radarsState = radars.state();
    st.radarsFileDate = radars.fileDate();
    st.radarsCheckedAt = radars.checkedAt();
    st.radarsMsg = radars.messages().fr;
    st.radarsMsgEn = radars.messages().en;
    st.gfJson = svc.zones().geofabrik().json();
  }

  private void journals(BikeState st) {
    BikeRecorder rec = svc.recorder();
    st.parkJson = rec.parkJson();
    Journal journal = rec.journal();
    int[] n = new int[1];
    double k = journal.kmPerPct(n);
    st.rangeKm = k > 0 && st.soc >= 0 ? (int) Math.round(st.soc * k) : -1;
    st.rangeN = n[0];
    st.jrnVer = journal.version();
    int[] cc = rec.charges().current();
    st.ccFrom = cc == null ? -1 : cc[0];
    st.ccGap = cc != null && cc[1] == 1;
    Journal.Trip lt = journal.lastTrip();
    st.ltKm = lt == null ? -1 : lt.km;
    st.ltPct = lt == null ? 0 : lt.pct();
    st.tripActive = journal.tripActive();
    st.capOn = rec.captureOn();
    st.capLines = rec.capture().lines();
    st.faultNew = svc.faults().fresh();
  }

  private void backup(BikeState st) {
    SharedPreferences prefs = svc.prefs();
    st.bkDir = BackupStore.dir(svc) != null;
    st.copyBad = ExternalCopy.alert(svc);
    st.bkAt = prefs.getLong(BackupStore.K_AT, 0);
    st.bkErr = prefs.getString(BackupStore.K_ERR, "");
  }
}
