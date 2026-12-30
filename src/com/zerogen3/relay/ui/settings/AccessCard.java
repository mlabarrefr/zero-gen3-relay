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
    root.addView(
        text(
            t(
                "Puis saisir le code (une seule fois, pour associer le téléphone) :",
                "Then enter the code (once, to pair the phone):"),
            14,
            false,
            Ui.MUT));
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
            Ui.label(
                activity,
                iphone
                    ? t("SUR L'IPHONE", "ON THE IPHONE")
                    : t("SUR L'ANDROID CLIENT", "ON THE CLIENT ANDROID")),
            addressHelp()));
    root.addView(
        text(
            iphone
                ? t(
                    "Ouvrir cette adresse dans Safari (toucher pour copier) :",
                    "Open this address in Safari (tap to copy):")
                : t(
                    "Ouvrir cette adresse dans Chrome (toucher pour copier) :",
                    "Open this address in Chrome (tap to copy):"),
            14,
            false,
            Ui.MUT));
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
    cm.setPrimaryClip(ClipData.newPlainText(t("Adresse du relais", "Relay address"), txt));
    banner(t("Adresse copiée", "Address copied"), Banner.OK);
  }

  /** Aide de la bulle « i » : adresse qui change, et sur l'iPhone comment la fixer. */
  private String addressHelp() {
    if (!iphone) {
      return t(
          "L'adresse peut changer d'une connexion à l'autre : la vérifier ici si la page ne"
              + " répond plus.",
          "The address may change between connections: check it here if the page stops"
              + " responding.");
    }
    return staticIpHelp();
  }

  private static String staticIpHelp() {
    return t(
        "Le partage de connexion de l'iPhone peut donner une adresse différente à chaque connexion."
            + " Pour la fixer (une seule fois) : Réglages Wi-Fi de l'Android → réseau de l'iPhone →"
            + " Modifier → Options avancées → Paramètres IP : Statique, puis (exemples, l'adresse"
            + " est au choix)\n"
            + "• Adresse IP : 172.20.10.14\n"
            + "• Passerelle : 172.20.10.1\n"
            + "• Longueur du préfixe : 28\n"
            + "• DNS 1 : 172.20.10.1\n"
            + "Les noms des menus varient selon les téléphones. L'adresse à ouvrir s'affiche"
            + " ensuite ici ; recréer l'icône de l'iPhone avec elle.",
        "The iPhone's hotspot may give a different address at each connection. To fix it (once):"
            + " Android Wi-Fi settings → iPhone network → Modify → Advanced options → IP settings:"
            + " Static, then (examples, the address is your choice)\n"
            + "• IP address: 172.20.10.14\n"
            + "• Gateway: 172.20.10.1\n"
            + "• Prefix length: 28\n"
            + "• DNS 1: 172.20.10.1\n"
            + "Menu names vary between phones. The address to open is then shown"
            + " here; create the iPhone icon again with it.");
  }

  private LinearLayout wifiBox() {
    LinearLayout box = Ui.vbox(activity);
    box.addView(
        text(
            iphone
                ? t(
                    "Pas de Wi-Fi : activer le partage de connexion de l'iPhone, puis s'y connecter"
                        + " ici.",
                    "No Wi-Fi: turn on the iPhone's hotspot, then join it here.")
                : t(
                    "Pas de Wi-Fi : activer le point d'accès du téléphone client, puis s'y"
                        + " connecter ici.",
                    "No Wi-Fi: turn on the client phone's hotspot, then join it here."),
            14,
            false,
            Ui.WARN));
    box.addView(
        Ui.button(
            activity,
            t("Ouvrir les réglages Wi-Fi", "Open Wi-Fi settings"),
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
    return wifi ? "" : t("Pas de Wi-Fi", "No Wi-Fi");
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
    installTxt.setText(
        first.length() == 0
            ? ""
            : t(
                "Première fois : ouvrir http://"
                    + first
                    + ":"
                    + RelayService.PORT
                    + " pour installer le certificat du relais.",
                "First time: open http://"
                    + first
                    + ":"
                    + RelayService.PORT
                    + " to install the relay certificate."));
    pinTxt.setText(s.pin());
    wifiBox.setVisibility(first.length() == 0 ? View.VISIBLE : View.GONE);
  }
}
