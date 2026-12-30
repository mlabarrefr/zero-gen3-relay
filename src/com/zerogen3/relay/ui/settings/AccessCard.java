package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Banner;
import com.zerogen3.relay.ui.Ui;

/** Accès depuis le téléphone client : adresse, code d'association, Wi-Fi. */
final class AccessCard extends Card {
  private final boolean iphone;
  private final TextView urlTxt;
  private final TextView installTxt;
  private final TextView pinTxt;
  private final LinearLayout wifiBox;
  private boolean wifi;

  AccessCard(Activity a, LinearLayout col, boolean iphone) {
    super(a, col);
    this.iphone = iphone;
    addTitle();
    urlTxt = urlView();
    root.addView(urlTxt);
    installTxt = text("", 13, false, Ui.WARN);
    root.addView(installTxt);
    root.addView(text(t("thenEnterCodeOnce"), 14, false, Ui.MUT));
    pinTxt = text("····", 34, true, Ui.TXT);
    pinTxt.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
    pinTxt.setLetterSpacing(0.3f);
    root.addView(pinTxt);
    wifiBox = wifiBox();
    root.addView(wifiBox);
  }

  private void addTitle() {
    root.addView(
        Ui.withTip(
            activity,
            Ui.label(activity, iphone ? t("iphone") : t("clientAndroid")),
            addressHelp()));
    root.addView(
        text(iphone ? t("openAddressSafariTap") : t("openAddressChromeTap"), 14, false, Ui.MUT));
  }

  private TextView urlView() {
    final TextView url =
        text("…", 19, true, Ui.OK); // 23 caractères en chasse fixe : tient sur 360 dp
    url.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
    url.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            copy(url.getText().toString());
          }
        });
    return url;
  }

  private void copy(String txt) {
    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
    cm.setPrimaryClip(ClipData.newPlainText(t("relayAddress"), txt));
    banner(t("addressCopied"), Banner.OK);
  }

  /** Aide de la bulle « i » : adresse qui change, et sur l'iPhone comment la fixer. */
  private String addressHelp() {
    if (!iphone) {
      return t("addressMayChangeBetweenConnections");
    }
    return staticIpHelp();
  }

  private static String staticIpHelp() {
    return t("iphonesHotspotMayGive");
  }

  private LinearLayout wifiBox() {
    LinearLayout box = Ui.vbox(activity);
    box.addView(text(iphone ? t("noWiFiTurn") : t("noWiFiTurnClient"), 14, false, Ui.WARN));
    box.addView(
        Ui.button(
            activity,
            t("openWiFiSettings"),
            true,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                activity.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
              }
            }));
    return box;
  }

  @Override
  String summary() {
    return wifi ? "" : t("noWiFiLabel");
  }

  @Override
  boolean alert() {
    return !wifi;
  }

  @Override
  void update(RelayService s, Snapshot n) {
    String first = n.firstIp;
    wifi = first.length() > 0;
    urlTxt.setText(first.length() == 0 ? "—" : "https://" + first + ":" + RelayService.PORT_TLS);
    installTxt.setText(first.length() == 0 ? "" : t("firstTimeOpenHttp", first, RelayService.PORT));
    pinTxt.setText(s.pin());
    wifiBox.setVisibility(first.length() == 0 ? View.VISIBLE : View.GONE);
  }
}
