package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.widget.LinearLayout;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Ui;

/** Moto mémorisée par le relais : l'oublier. */
final class BikeCard extends Card {
  BikeCard(Activity a, LinearLayout col) {
    super(a, col);
    root.addView(Ui.label(a, t("MOTO MÉMORISÉE", "SAVED BIKE")));
    root.addView(
        Ui.button(
            activity,
            t("Oublier la moto…", "Forget the bike…"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                confirmForget();
              }
            }));
  }

  private void confirmForget() {
    new AlertDialog.Builder(activity)
        .setTitle(t("Oublier la moto ?", "Forget the bike?"))
        .setMessage(
            t(
                "Le relais oubliera la moto mémorisée, supprimera son appairage Bluetooth dans"
                    + " Android, puis la recherchera à nouveau (contact mis, à proximité). Le code"
                    + " affiché sur le tableau de bord sera demandé.",
                "The relay will forget the saved bike, remove its Bluetooth pairing in Android,"
                    + " then search again (ignition on, nearby). The code shown on the dashboard"
                    + " will be requested."))
        .setNegativeButton(t("Annuler", "Cancel"), null)
        .setPositiveButton(
            t("Oublier", "Forget"),
            new DialogInterface.OnClickListener() {
              @Override
              public void onClick(DialogInterface d, int w) {
                RelayService s = service();
                if (s != null) {
                  s.forgetBike();
                }
              }
            })
        .show();
  }
}
