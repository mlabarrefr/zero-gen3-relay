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
            t("releaseBike"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                local("/api/release");
                banner(t("bikeReleasedOfficialZero"), Banner.OK);
              }
            });
    root.addView(release);
    resume =
        Ui.button(
            a,
            t("reconnect"),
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
        Ui.withTip(activity, Ui.label(activity, t("bikeLink")), t("releaseMakesRoomOfficial")));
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
