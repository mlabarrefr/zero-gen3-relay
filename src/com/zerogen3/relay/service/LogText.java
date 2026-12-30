package com.zerogen3.relay.service;

import com.zerogen3.relay.model.ChargeLog;
import com.zerogen3.relay.model.Journal;
import com.zerogen3.relay.model.Tariff;
import com.zerogen3.relay.ui.I18n;
import java.util.Locale;

/** Lignes du journal du relais pour les charges, les trajets, les prix et Maps (0.11.15). */
final class LogText {
  private LogText() {}

  /** Raisons données par NavListener et MapsDecoder (français dans le code, fichiers figés). */
  private static final String[][] WHY = {
    {" (mise en page personnalisée)", "customLayout"},
    {"distance illisible dans le titre", "unreadableDistanceTitle"},
    {"distance 0 sans durée lisible", "distance0WithoutReadable"},
    {"pas de titre, pas de texte lisible", "noTitleNoReadable"},
    {"textes dans la mise en page, format non reconnu", "textsLayoutUnknownFormat"},
    {"pas de titre", "noTitle"},
    {"pas de rue", "noStreet"},
  };

  static String mapsReason(String fr) {
    String out = fr;
    for (String[] w : WHY) {
      out = out.replace(w[0], I18n.t(w[1]));
    }
    return out;
  }

  static String tariff(Tariff t) {
    return I18n.t("pricePerKwh")
        + (t.priced() ? prices(t.describe()) : I18n.t("notSet"))
        + String.format(Locale.ROOT, I18n.t("nominalCapacityKwh"), t.capKwh);
  }

  /** Prix enregistrés (en français) dans la langue du journal. */
  private static String prices(String described) {
    return described
        .replace("Base ", I18n.t("singlePrice"))
        .replace("HP ", I18n.t("peak"))
        .replace(" HC ", I18n.t("offPeak"));
  }

  static String chargeEnergy(ChargeLog.Last l) {
    return String.format(
        Locale.ROOT,
        I18n.t("chargeKwhPeakOff"),
        l.kwhHp + l.kwhHc,
        l.kwhHp,
        l.kwhHc,
        cost(l),
        l.complete ? "" : I18n.t("incompleteMeasurement"));
  }

  private static String cost(ChargeLog.Last l) {
    return l.tariff.isEmpty()
        ? I18n.t("costNotCalculated")
        : String.format(Locale.ROOT, "%.2f %s", l.cost, Tariff.currencyOf(l.tariff));
  }

  static String chargeEnd(boolean exact, int from, int to, int minutes) {
    String how = exact ? I18n.t("chargeFinished") : I18n.t("chargeNoticedRelayDisconnected");
    String time = minutes >= 0 ? I18n.t("in") + minutes + " min" : "";
    return how + from + " → " + to + " %" + time;
  }

  static String trip(Journal.Trip x) {
    String line =
        String.format(Locale.ROOT, I18n.t("tripRecordedKmMin"), x.km, x.from, x.to, x.min);
    return line
        + (Double.isNaN(x.tempC) ? "" : String.format(Locale.ROOT, ", %.1f °C", x.tempC))
        + (x.ok ? "" : I18n.t("incomplete"));
  }
}
