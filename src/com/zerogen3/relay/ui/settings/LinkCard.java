package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Banner;
import com.zerogen3.relay.ui.Ui;

/** Liaison moto en mode autonome : libérer, reprendre (sinon : dans la page, 0.12.4). */
final class LinkCard extends Card {
  private final TextView release;
  private final TextView resume;

  LinkCard(Activity a, LinearLayout col) {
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
                        "Bike released: the official Zero app can connect"),
                    Banner.OK);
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
  }

  private void addTitle() {
    root.addView(
        Ui.withTip(
            activity,
            Ui.label(activity, t("LIAISON MOTO", "BIKE LINK")),
            t(
                "« Libérer » laisse la place à l'appli Zero officielle ou à Bluefy : la moto"
                    + " n'accepte qu'une connexion à la fois.",
                "“Release” makes room for the official Zero app or Bluefy: the bike accepts only"
                    + " one connection at a time.")));
  }

  private void local(String path) {
    RelayService s = service();
    if (s != null) {
      s.handleLocal(path);
    }
  }

  @Override
  void update(RelayService s, Snapshot n) {
    release.setVisibility(n.released ? View.GONE : View.VISIBLE);
    resume.setVisibility(n.released ? View.VISIBLE : View.GONE);
  }
}
