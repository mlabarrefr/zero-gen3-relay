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
import com.zerogen3.relay.ui.Ui;

/** Accès depuis le téléphone client : adresse, code d'association, Wi-Fi. */
final class AccessCard extends Card {
  private final boolean iphone;
  private final TextView urlTxt;
  private final TextView installTxt;
  private final TextView pinTxt;
  private final LinearLayout wifiBox;

  AccessCard(Activity a, LinearLayout col, boolean local, boolean iphone) {
    super(a, col);
    this.iphone = iphone;
    hideIf(local);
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
    addAddressHelp();
    wifiBox = wifiBox();
    root.addView(wifiBox);
  }

  private void addTitle() {
    root.addView(
        Ui.label(
            activity,
            iphone
                ? t("SUR L'IPHONE", "ON THE IPHONE")
                : t("SUR L'ANDROID CLIENT", "ON THE CLIENT ANDROID")));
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
    toast(t("Adresse copiée", "Address copied"));
  }

  private void addAddressHelp() {
    if (!iphone) {
      root.addView(
          text(
              t(
                  "L'adresse peut changer d'une connexion à l'autre : la vérifier ici si la page ne"
                      + " répond plus.",
                  "The address may change between connections: check it here if the page stops"
                      + " responding."),
              12,
              false,
              Ui.MUT));
      return;
    }
    final String fh = t("Toujours la même adresse", "Always the same address");
    final TextView fixHead = text(fh + " ▸", 14, true, Ui.MUT);
    final TextView fixBody = text(staticIpHelp(), 13, false, Ui.MUT);
    fixBody.setVisibility(View.GONE);
    fixHead.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            boolean open = fixBody.getVisibility() != View.VISIBLE;
            fixBody.setVisibility(open ? View.VISIBLE : View.GONE);
            fixHead.setText(fh + (open ? " ▾" : " ▸"));
          }
        });
    root.addView(fixHead);
    root.addView(fixBody);
  }

  private static String staticIpHelp() {
    return t(
        "Le partage de connexion de l'iPhone peut donner une adresse différente à chaque connexion."
            + " Pour la fixer (une seule fois) : Réglages Wi-Fi de l'Android → réseau de l'iPhone →"
            + " Modifier → Options avancées → Paramètres IP : Statique, puis\n"
            + "• Adresse IP : 172.20.10.14\n"
            + "• Passerelle : 172.20.10.1\n"
            + "• Longueur du préfixe : 28\n"
            + "• DNS 1 : 172.20.10.1\n"
            + "Les noms des menus varient selon les téléphones. L'adresse à ouvrir deviendra"
            + " http://172.20.10.14:8080 ; l'enregistrer en favori sur l'iPhone.",
        "The iPhone's hotspot may give a different address at each connection. To fix it (once):"
            + " Android Wi-Fi settings → iPhone network → Modify → Advanced options → IP settings:"
            + " Static, then\n"
            + "• IP address: 172.20.10.14\n"
            + "• Gateway: 172.20.10.1\n"
            + "• Prefix length: 28\n"
            + "• DNS 1: 172.20.10.1\n"
            + "Menu names vary between phones. The address to open becomes"
            + " http://172.20.10.14:8080; bookmark it on the iPhone.");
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
  void update(RelayService s, Snapshot n) {
    String first = n.firstIp;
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
