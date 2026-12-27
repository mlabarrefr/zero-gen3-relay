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
    {" (mise en page personnalisée)", " (custom layout)"},
    {"distance illisible dans le titre", "unreadable distance in the title"},
    {"distance 0 sans durée lisible", "distance 0 without a readable duration"},
    {"pas de titre, pas de texte lisible", "no title, no readable text"},
    {"textes dans la mise en page, format non reconnu", "texts in the layout, unknown format"},
    {"pas de titre", "no title"},
    {"pas de rue", "no street"},
  };

  static String mapsReason(String fr) {
    String out = fr;
    for (String[] w : WHY) {
      out = I18n.en ? out.replace(w[0], w[1]) : out;
    }
    return out;
  }

  static String tariff(Tariff t) {
    return I18n.t("Prix du kWh : ", "Price per kWh: ")
        + (t.priced() ? prices(t.describe()) : I18n.t("non renseigné", "not set"))
        + String.format(
            Locale.ROOT,
            I18n.t(", capacité nominale %.1f kWh", ", nominal capacity %.1f kWh"),
            t.capKwh);
  }

  /** Prix enregistrés (en français) dans la langue du journal. */
  private static String prices(String described) {
    if (!I18n.en) {
      return described;
    }
    String single = described.replace("Base ", "single price ");
    return single.replace("HP ", "peak ").replace(" HC ", " off-peak ");
  }

  static String chargeEnergy(ChargeLog.Last l) {
    return String.format(
        Locale.ROOT,
        I18n.t(
            "Charge : %.2f kWh (HP %.2f, HC %.2f), %s%s",
            "Charge: %.2f kWh (peak %.2f, off-peak %.2f), %s%s"),
        l.kwhHp + l.kwhHc,
        l.kwhHp,
        l.kwhHc,
        cost(l),
        l.complete ? "" : I18n.t(" (mesure incomplète)", " (incomplete measurement)"));
  }

  private static String cost(ChargeLog.Last l) {
    return l.tariff.isEmpty()
        ? I18n.t("coût non calculé", "cost not calculated")
        : String.format(Locale.ROOT, "%.2f %s", l.cost, Tariff.currencyOf(l.tariff));
  }

  static String chargeEnd(boolean exact, int from, int to, int minutes) {
    String how =
        exact
            ? I18n.t("Charge terminée : ", "Charge finished: ")
            : I18n.t(
                "Charge constatée (relais déconnecté pendant la charge) : ",
                "Charge noticed (relay disconnected during the charge): ");
    String time = minutes >= 0 ? I18n.t(" en ", " in ") + minutes + " min" : "";
    return how + from + " → " + to + " %" + time;
  }

  static String trip(Journal.Trip x) {
    String line =
        String.format(
            Locale.ROOT,
            I18n.t(
                "Trajet enregistré : %.1f km, %d → %d %%, %d min",
                "Trip recorded: %.1f km, %d → %d %%, %d min"),
            x.km,
            x.from,
            x.to,
            x.min);
    return line
        + (Double.isNaN(x.tempC) ? "" : String.format(Locale.ROOT, ", %.1f °C", x.tempC))
        + (x.ok ? "" : I18n.t(" (incomplet)", " (incomplete)"));
  }
}
