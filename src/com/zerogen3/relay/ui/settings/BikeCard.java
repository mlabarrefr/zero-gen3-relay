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
    root.addView(Ui.label(a, t("savedBike")));
    root.addView(
        Ui.button(
            activity,
            t("forgetBike"),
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
        .setTitle(t("forgetBikeLabel"))
        .setMessage(t("relayWillForgetSaved"))
        .setNegativeButton(t("cancel"), null)
        .setPositiveButton(
            t("forget"),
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
