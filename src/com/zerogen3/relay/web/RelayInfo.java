package com.zerogen3.relay.web;

import android.content.Context;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemClock;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.model.Translated;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.ui.I18n;

/** Écran « Relais » de la page : téléphone, énergie, Bluetooth, installation, Google Maps. */
final class RelayInfo {
  static final int WIFI_LEVELS = 5;
  static final long MIN_MS = 60000;

  private final RelayService svc;
  private final StringBuilder out = new StringBuilder("{");

  RelayInfo(RelayService svc) {
    this.svc = svc;
  }

  String json() {
    BikeState st = svc.state();
    String maps = mapsVersion();
    int[] wifi = wifi();
    synchronized (st) {
      phone(st, wifi);
      bike(st);
      BikeState.kv(out, "maps", maps);
    }
    https();
    setup();
    return out.append("],\"now\":").append(System.currentTimeMillis()).append('}').toString();
  }

  private String mapsVersion() {
    try {
      return svc.getPackageManager().getPackageInfo("com.google.android.apps.maps", 0).versionName;
    } catch (Exception e) {
      return "";
    }
  }

  /** Force du Wi-Fi : {rssi, niveau 0-4} ; {0, -1} sans Wi-Fi. */
  private int[] wifi() {
    try {
      WifiManager wm =
          (WifiManager) svc.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
      WifiInfo wi = wm == null ? null : wm.getConnectionInfo();
      if (wi != null && wi.getNetworkId() != -1) {
        int rssi = wi.getRssi();
        return new int[] {rssi, WifiManager.calculateSignalLevel(rssi, WIFI_LEVELS)};
      }
    } catch (Exception ignored) {
      // Wi-Fi illisible : affiché comme absent
    }
    return new int[] {0, -1};
  }

  private void phone(BikeState st, int[] wifi) {
    BikeState.kv(out, "version", RelayService.VERSION);
    BikeState.kv(out, "appMode", Checks.mode(svc));
    BikeState.kv(out, "client", Checks.client(svc));
    BikeState.kv(
        out,
        "powerMode",
        Translated.of(
            new Translated.Text() {
              @Override
              public String get() {
                return svc.energy().modeText();
              }
            }));
    BikeState.kv(out, "phone", (Build.MANUFACTURER + " " + Build.MODEL).trim());
    BikeState.kv(out, "android", Build.VERSION.RELEASE);
    BikeState.kv(out, "sdk", Build.VERSION.SDK_INT);
    BikeState.kv(out, "batt", st.phoneBatt);
    BikeState.kv(out, "plugged", st.phonePlugged);
    BikeState.kv(out, "tempC", (double) st.phoneTempC);
    BikeState.kv(out, "wifiRssi", wifi[0]);
    BikeState.kv(out, "wifiLevel", wifi[1]);
    BikeState.kv(out, "ips", st.relayIps);
    BikeState.kv(
        out, "relayUpMin", (int) ((SystemClock.elapsedRealtime() - svc.startedAt()) / MIN_MS));
    BikeState.kv(out, "phoneUpMin", (int) (SystemClock.elapsedRealtime() / MIN_MS));
  }

  private void bike(BikeState st) {
    BikeState.kv(out, "bleLink", Translated.spec(st.link));
    BikeState.kv(out, "bleConnected", st.connected);
    BikeState.kv(out, "bleStuck", st.bikeStuck);
    BikeState.kv(out, "bleReleased", st.released);
    BikeState.kv(out, "bleRefused", svc.ble().isRefused());
    BikeState.kv(out, "lastStatus", st.lastStatus);
  }

  private void https() {
    BikeState.kv(
        out,
        "paired",
        Translated.of(
            new Translated.Text() {
              @Override
              public String get() {
                return svc.pairedInfo();
              }
            }));
    BikeState.kv(
        out,
        "https",
        Translated.of(
            new Translated.Text() {
              @Override
              public String get() {
                return httpsText();
              }
            }));
    BikeState.kv(out, "legacyHttp", svc.legacyHttp());
  }

  private String httpsText() {
    java.security.cert.X509Certificate leaf = svc.https().tls().leaf();
    return leaf == null
        ? I18n.t("startingWord")
        : I18n.t("certificateUntil") + Dates.day(leaf.getNotAfter().getTime());
  }

  private void setup() {
    int miss = Checks.setupMissing(svc).size();
    BikeState.kv(out, "setupOk", Checks.setupSteps() - miss);
    BikeState.kv(out, "setupTotal", Checks.setupSteps());
    Translated list =
        Translated.of(
            new Translated.Text() {
              @Override
              public String get() {
                return missing();
              }
            });
    for (String l : Lang.known()) {
      out.append("\"").append(Translated.field("setupMissing", l)).append("\":[");
      out.append(list.in(l)).append("],");
    }
    out.setLength(out.length() - 2); // « ], » : fermé par l'appelant
  }

  /** Étapes manquantes, en chaînes JSON séparées par des virgules. */
  private String missing() {
    StringBuilder b = new StringBuilder();
    for (String m : Checks.setupMissing(svc)) {
      b.append(b.length() > 0 ? "," : "").append(BikeState.q(m));
    }
    return b.toString();
  }
}
