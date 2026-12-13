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

/** Moto : libérer, reprendre la connexion, oublier. */
final class BikeCard extends Card {
  private final TextView release;
  private final TextView resume;

  BikeCard(Activity a, LinearLayout col) {
    super(a, col);
    addTitle();
    release =
        Ui.button(
            a,
            t("Libérer la moto", "Release the bike"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                local("/api/release");
                banner(
                    t(
                        "Moto libérée : l'appli Zero officielle peut s'y connecter",
                        "Bike released: the official Zero app can connect"), Banner.OK);
              }
            });
    root.addView(release);
    resume =
        Ui.button(
            a,
            t("Reprendre la connexion", "Reconnect"),
            true,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                local("/api/resume");
              }
            });
    root.addView(resume);
    addForget();
  }


  private void addTitle() {
    root.addView(
        Ui.withTip(
            activity,
            Ui.label(activity, t("MOTO", "BIKE")),
            t(
                "« Libérer » laisse la place à l'appli Zero officielle ou à Bluefy : la moto"
                    + " n'accepte qu'une connexion à la fois.",
                "“Release” makes room for the official Zero app or Bluefy: the bike accepts only"
                    + " one connection at a time.")));
  }

  private void addForget() {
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

  private static void local(String path) {
    RelayService s = service();
    if (s != null) {
      s.handleLocal(path);
    }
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

  @Override
  void update(RelayService s, Snapshot n) {
    release.setVisibility(n.released ? View.GONE : View.VISIBLE);
    resume.setVisibility(n.released ? View.VISIBLE : View.GONE);
  }
}
