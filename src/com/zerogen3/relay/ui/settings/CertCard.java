package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.ui.Ui;
import com.zerogen3.relay.web.Tls;

/** Certificat HTTPS : empreinte, dates, adresses ; ancienne page HTTP ; nouvelle autorité. */
final class CertCard extends Card {
  private final TextView certTxt;

  CertCard(final Activity a, LinearLayout col) {
    super(a, col);
    root.addView(Ui.label(a, t("httpsCertificate")));
    certTxt = text("", 13, false, Ui.TXT);
    certTxt.setTypeface(Typeface.MONOSPACE);
    root.addView(certTxt);
    root.addView(
        Ui.toggle(
            a,
            t("oldHttpPageFallback"),
            Checks.prefs(a).getBoolean("legacyHttp", false),
            new Ui.Pick() {
              @Override
              public void on(String v) {
                Checks.prefs(a).edit().putBoolean("legacyHttp", "1".equals(v)).apply();
                log(
                    I18n.t("http8080OldPage")
                        + ("1".equals(v) ? I18n.t("allowedFallback") : I18n.t("offLabel")));
              }
            }));
    root.addView(
        Ui.button(
            a,
            t("regenerateAuthority"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                confirm();
              }
            }));
  }

  private void confirm() {
    new AlertDialog.Builder(activity)
        .setTitle(t("regenerateAuthorityLabel"))
        .setMessage(t("certificateInstalledClientPhone"))
        .setNegativeButton(t("cancel"), null)
        .setPositiveButton(
            t("regenerate"),
            new DialogInterface.OnClickListener() {
              @Override
              public void onClick(DialogInterface d, int w) {
                RelayService s = service();
                if (s != null) {
                  s.regenerateCa();
                }
              }
            })
        .show();
  }

  @Override
  void update(RelayService s, Snapshot n) {
    Tls tls = s.https().tls();
    if (tls.ca() == null) {
      certTxt.setText(t("certificateBeingPrepared"));
      return;
    }
    certTxt.setText(
        t("authorityFingerprintSha256")
            + tls.caFingerprint()
            + t("authorityValidUntil")
            + Dates.day(tls.ca().getNotAfter().getTime())
            + leaf(tls));
  }

  private static String leaf(Tls tls) {
    if (tls.leaf() == null) {
      return "";
    }
    return t("serverCertificateUntil")
        + Dates.day(tls.leaf().getNotAfter().getTime())
        + t("renewedAutomaticallyAddressesCovered")
        + TextUtils.join(", ", tls.sanIps());
  }
}
