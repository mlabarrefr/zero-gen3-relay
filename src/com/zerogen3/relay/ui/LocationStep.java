package com.zerogen3.relay.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import com.zerogen3.relay.service.Checks;

/** Étape « Localisation » (0.12.5) : même texte et même bouton dans l'assistant et les Réglages. */
public final class LocationStep {
  private LocationStep() {}

  /** Raison de l'étape, et où trouver « Toujours autoriser ». */
  public static String why() {
    return I18n.t(
        "« Toujours autoriser » est nécessaire (GPS, arrivée, limites de vitesse) : Autorisations"
            + " → Position → Toujours autoriser, position exacte activée",
        "“Allow all the time” is required (GPS, arrival, speed limits): Permissions → Location →"
            + " Allow all the time, with precise location on");
  }

  /** Ouvre ce qui manque : demande d'Android, fiche de l'appli, ou position du téléphone. */
  public static void fix(Activity a) {
    if (!Checks.fineLocation(a)) {
      a.requestPermissions(
          new String[] {
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
          },
          1);
    } else if (!Checks.backgroundLocation(a)) {
      a.startActivity(
          new Intent(
              Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
              Uri.parse("package:" + a.getPackageName())));
    } else {
      a.startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
    }
  }
}
