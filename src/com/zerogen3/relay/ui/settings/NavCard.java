package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Ui;

/** Guidage en cours (affiché seulement pendant un guidage). */
final class NavCard extends Card {
  private final TextView navTxt;

  NavCard(Activity a, LinearLayout col) {
    super(a, col);
    root.addView(Ui.label(a, t("GUIDAGE EN COURS", "GUIDANCE ACTIVE")));
    navTxt = text("", 15, false, Ui.TXT);
    root.addView(navTxt);
  }

  @Override
  void update(RelayService s, Snapshot n) {
    root.setVisibility(n.nav ? View.VISIBLE : View.GONE);
    if (n.nav) {
      String shown =
          n.navShown.length() > 0
              ? t("\n\nSur la moto :\n", "\n\nOn the bike:\n") + n.navShown
              : "";
      navTxt.setText(n.navDist + " m · " + n.navNext + shown);
    }
  }
}
