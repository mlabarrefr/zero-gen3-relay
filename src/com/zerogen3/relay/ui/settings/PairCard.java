package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Ui;

/** Téléphone associé (un seul) et dissociation. */
final class PairCard extends Card {
  private final TextView pairTxt;
  private final TextView unpair;

  PairCard(Activity a, LinearLayout col, boolean local) {
    super(a, col);
    hideIf(local);
    root.addView(Ui.label(a, t("TÉLÉPHONE ASSOCIÉ", "PAIRED PHONE")));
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
    root.addView(
        text(
            t(
                "Un seul téléphone a accès au relais. Pour en changer : le dissocier ici, puis"
                    + " saisir le code sur le nouveau.",
                "Only one phone can access the relay. To change it: unpair it here, then enter the"
                    + " code on the new one."),
            12,
            false,
            Ui.MUT));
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
                  toast(t("Téléphone dissocié", "Phone unpaired"));
                }
              }
            })
        .show();
  }

  @Override
  void update(RelayService s, Snapshot n) {
    String pi = s.pairedInfo();
    pairTxt.setText(
        pi.length() == 0
            ? t(
                "Aucun : le premier appareil qui saisira le code sera associé.",
                "None: the first device that enters the code will be paired.")
            : pi);
    pairTxt.setTextColor(pi.length() == 0 ? Ui.WARN : Ui.TXT);
    unpair.setVisibility(pi.length() == 0 ? View.GONE : View.VISIBLE);
  }
}
