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

  CertCard(final Activity a, LinearLayout col, boolean local) {
    super(a, col);
    hideIf(local);
    root.addView(Ui.label(a, t("CERTIFICAT HTTPS", "HTTPS CERTIFICATE")));
    certTxt = text("", 13, false, Ui.TXT);
    certTxt.setTypeface(Typeface.MONOSPACE);
    root.addView(certTxt);
    root.addView(
        Ui.toggle(
            a,
            t("Ancienne page HTTP (secours, moins sûre)", "Old HTTP page (fallback, less secure)"),
            Checks.prefs(a).getBoolean("legacyHttp", false),
            new Ui.Pick() {
              @Override
              public void on(String v) {
                Checks.prefs(a).edit().putBoolean("legacyHttp", "1".equals(v)).apply();
                log(
                    I18n.t("HTTP 8080 : ancienne page ", "HTTP 8080: old page ")
                        + ("1".equals(v)
                            ? I18n.t("autorisée (secours)", "allowed (fallback)")
                            : I18n.t("désactivée", "off")));
              }
            }));
    root.addView(
        Ui.button(
            a,
            t("Régénérer l'autorité…", "Regenerate the authority…"),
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
        .setTitle(t("Régénérer l'autorité ?", "Regenerate the authority?"))
        .setMessage(
            t(
                "Le certificat installé sur le téléphone client ne sera plus reconnu : il faudra"
                    + " installer le"
                    + " nouveau (http://…:8080) et supprimer l'ancien profil.",
                "The certificate installed on the client phone will no longer be recognised:"
                    + " install the"
                    + " new one (http://…:8080) and remove the old profile."))
        .setNegativeButton(t("Annuler", "Cancel"), null)
        .setPositiveButton(
            t("Régénérer", "Regenerate"),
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
      certTxt.setText(t("Certificat en préparation…", "Certificate being prepared…"));
      return;
    }
    certTxt.setText(
        t("Empreinte de l'autorité (SHA-256) :\n", "Authority fingerprint (SHA-256):\n")
            + tls.caFingerprint()
            + t("\nAutorité valable jusqu'au ", "\nAuthority valid until ")
            + Dates.day(tls.ca().getNotAfter().getTime())
            + leaf(tls));
  }

  private static String leaf(Tls tls) {
    if (tls.leaf() == null) {
      return "";
    }
    return t("\nCertificat serveur jusqu'au ", "\nServer certificate until ")
        + Dates.day(tls.leaf().getNotAfter().getTime())
        + t(
            " (renouvelé automatiquement)\nAdresses couvertes : ",
            " (renewed automatically)\nAddresses covered: ")
        + TextUtils.join(", ", tls.sanIps());
  }
}
