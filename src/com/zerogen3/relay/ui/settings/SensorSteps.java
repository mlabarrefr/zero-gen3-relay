package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.Context;
import com.zerogen3.relay.service.SensorProbe;
import com.zerogen3.relay.ui.Banner;

/** Textes et lancement de l'étape « Capteurs », communs à l'assistant et aux Réglages (0.10.3). */
public final class SensorSteps {
  /** Aide de l'étape. */
  public static String help() {
    return t(
          "gps10SAccelerometer");
  }

  private SensorSteps() {}

  /** Avancement, sinon dernier résultat, sinon l'aide. */
  public static String detail(Context c) {
    String p = SensorProbe.progress();
    if (p.length() > 0) {
      return p;
    }
    String last = SensorProbe.last(c);
    String msg = SensorProbe.lastMessage();
    if (msg.length() > 0 && !msg.contains(" Hz")) {
      return msg; // dernière mesure arrêtée : sa raison
    }
    if (last.length() > 0 && SensorProbe.gpsMaxS(c) < 0) {
      return t("redoNeededSince0");
    }
    return last.length() > 0 ? last : help();
  }

  /** Lance la mesure ; bandeau si elle est refusée. */
  public static void run(Activity a) {
    String no = SensorProbe.start(a);
    if (no == null) {
      Banner.show(a, t("sensorMeasurementStarted"), Banner.INFO);
    } else {
      Banner.show(a, no, Banner.WARN);
    }
  }
}
