package com.zerogen3.relay.web;

import android.content.Context;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemClock;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.ui.Bilingual;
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
    both(
        "powerMode",
        new Bilingual.Text() {
          @Override
          public String get() {
            return svc.energy().modeText();
          }
        });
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
    BikeState.kv(out, "bleLink", st.link);
    BikeState.kv(out, "bleConnected", st.connected);
    BikeState.kv(out, "bleStuck", st.bikeStuck);
    BikeState.kv(out, "bleReleased", st.released);
    BikeState.kv(out, "bleRefused", svc.ble().isRefused());
    BikeState.kv(out, "lastStatus", st.lastStatus);
  }

  private void https() {
    both(
        "paired",
        new Bilingual.Text() {
          @Override
          public String get() {
            return svc.pairedInfo();
          }
        });
    both(
        "https",
        new Bilingual.Text() {
          @Override
          public String get() {
            return httpsText();
          }
        });
    BikeState.kv(out, "legacyHttp", svc.legacyHttp());
  }

  private String httpsText() {
    java.security.cert.X509Certificate leaf = svc.https().tls().leaf();
    return leaf == null
        ? I18n.t("en préparation", "starting")
        : I18n.t("actif, certificat jusqu'au ", "on, certificate until ")
            + Dates.day(leaf.getNotAfter().getTime());
  }

  /** Champ dans les deux langues : key en français, keyEn en anglais (0.11.16). */
  private void both(String key, Bilingual.Text t) {
    Bilingual v = Bilingual.of(t);
    BikeState.kv(out, key, v.fr);
    BikeState.kv(out, key + "En", v.en);
  }

  private void setup() {
    int miss = Checks.setupMissing(svc).size();
    BikeState.kv(out, "setupOk", Checks.setupSteps() - miss);
    BikeState.kv(out, "setupTotal", Checks.setupSteps());
    Bilingual warn =
        Bilingual.of(
            new Bilingual.Text() {
              @Override
              public String get() {
                return "old".equals(svc.radars().state())
                    ? BikeState.q(
                        I18n.t(
                            "Données radars de plus de 6 mois : à mettre à jour",
                            "Speed camera data older than 6 months: update it"))
                    : "";
              }
            });
    Bilingual list =
        Bilingual.of(
            new Bilingual.Text() {
              @Override
              public String get() {
                StringBuilder b = new StringBuilder();
                for (String m : Checks.setupMissing(svc)) {
                  b.append(b.length() > 0 ? "," : "").append(BikeState.q(m));
                }
                return b.toString();
              }
            });
    out.append("\"setupWarn\":[").append(warn.fr).append("],\"setupWarnEn\":[").append(warn.en);
    out.append("],\"setupMissing\":[").append(list.fr);
    out.append("],\"setupMissingEn\":[").append(list.en);
  }
}
