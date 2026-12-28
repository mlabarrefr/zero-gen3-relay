package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Banner;
import com.zerogen3.relay.ui.Ui;

/** Téléphone associé (un seul) et dissociation. */
final class PairCard extends Card {
  private final TextView pairTxt;
  private final TextView unpair;
  private boolean paired;

  PairCard(Activity a, LinearLayout col) {
    super(a, col);
    root.addView(
        Ui.withTip(
            a,
            Ui.label(a, t("TÉLÉPHONE ASSOCIÉ", "PAIRED PHONE")),
            t(
                "Un seul téléphone a accès au relais. Pour en changer : saisir le code sur le"
                    + " nouveau, qui prend la place de l'ancien.",
                "Only one phone can access the relay. To change it: enter the code on the new"
                    + " one, which replaces the old one.")));
    pairTxt = text("", 14, false, Ui.TXT);
    root.addView(pairTxt);
    unpair =
        Ui.button(
            a,
            t("Dissocier le téléphone…", "Unpair the phone…"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                confirm();
              }
            });
    root.addView(unpair);
  }

  private void confirm() {
    new AlertDialog.Builder(activity)
        .setTitle(t("Dissocier le téléphone ?", "Unpair the phone?"))
        .setMessage(
            t(
                "Le téléphone associé perd l'accès au relais. Le prochain appareil qui saisira le"
                    + " code sera associé à sa place.",
                "The paired phone loses access to the relay. The next device that enters the code"
                    + " will be paired instead."))
        .setNegativeButton(t("Annuler", "Cancel"), null)
        .setPositiveButton(
            t("Dissocier", "Unpair"),
            new DialogInterface.OnClickListener() {
              @Override
              public void onClick(DialogInterface d, int w) {
                RelayService s = service();
                if (s != null) {
                  s.unpair();
                  banner(t("Téléphone dissocié", "Phone unpaired"), Banner.OK);
                }
              }
            })
        .show();
  }

  @Override
  String summary() {
    return paired
        ? t("Téléphone associé", "Phone paired")
        : t("Aucun téléphone associé", "No paired phone");
  }

  @Override
  boolean alert() {
    return !paired;
  }

  @Override
  void update(RelayService s, Snapshot n) {
    String pi = s.pairedInfo();
    paired = pi.length() > 0;
    pairTxt.setText(
        paired
            ? pi
            : t(
                "Aucun : le premier appareil qui saisira le code sera associé.",
                "None: the first device that enters the code will be paired."));
    pairTxt.setTextColor(paired ? Ui.TXT : Ui.WARN);
    unpair.setVisibility(paired ? View.VISIBLE : View.GONE);
  }
}
