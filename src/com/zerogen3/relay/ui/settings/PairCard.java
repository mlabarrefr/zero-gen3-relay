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
    root.addView(Ui.withTip(a, Ui.label(a, t("pairedPhone")), t("onlyOnePhoneCan")));
    pairTxt = text("", 14, false, Ui.TXT);
    root.addView(pairTxt);
    unpair =
        Ui.button(
            a,
            t("unpairPhone"),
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
        .setTitle(t("unpairPhoneLabel"))
        .setMessage(t("pairedPhoneLosesAccess"))
        .setNegativeButton(t("cancel"), null)
        .setPositiveButton(
            t("unpair"),
            new DialogInterface.OnClickListener() {
              @Override
              public void onClick(DialogInterface d, int w) {
                RelayService s = service();
                if (s != null) {
                  s.unpair();
                  banner(t("phoneUnpaired"), Banner.OK);
                }
              }
            })
        .show();
  }

  @Override
  String summary() {
    return paired ? t("phonePaired") : t("noPairedPhone");
  }

  @Override
  boolean alert() {
    return !paired;
  }

  @Override
  void update(RelayService s, Snapshot n) {
    String pi = s.pairedInfo();
    paired = pi.length() > 0;
    pairTxt.setText(paired ? pi : t("noneFirstDeviceEnters"));
    pairTxt.setTextColor(paired ? Ui.TXT : Ui.WARN);
    unpair.setVisibility(paired ? View.VISIBLE : View.GONE);
  }
}
