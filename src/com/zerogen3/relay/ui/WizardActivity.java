package com.zerogen3.relay.ui;

import static com.zerogen3.relay.ui.I18n.t;

import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Backup;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.service.SensorProbe;
import com.zerogen3.relay.service.WifiAddress;
import com.zerogen3.relay.ui.settings.SensorSteps;
import java.util.ArrayList;
import java.util.List;

/**
 * Assistant du premier lancement : « sur ce téléphone » ou « relais », puis, en relais, le
 * téléphone client (iPhone ou Android) et les étapes correspondantes, avec vérifications en direct
 * (✓ / !). Relançable depuis les Réglages.
 */
public class WizardActivity extends RelayActivity {
  private LinearLayout body;
  private TextView progress, bBack, bNext;
  private String mode = "", client = "";
  private int page = 0;
  private boolean offerRestore; // premier lancement : proposer une restauration d'abord
  private final List<Runnable> live =
      new ArrayList<Runnable>(); // vérifications de la page affichée

  // Enchaînement des pages selon les choix
  private static final int ANDROID_13 = 33;
  private static final int P_CHOICE = 0,
      P_CLIENT = 1,
      P_HOTSPOT = 2,
      P_WIFI = 3,
      P_STATIC = 4,
      P_PERMS = 5,
      P_OPEN = 6,
      P_READY = 7;

  private int[] flow() {
    if (Checks.MODE_LOCAL.equals(mode)) {
      return new int[] {P_CHOICE, P_PERMS, P_READY};
    }
    if (Checks.MODE_RELAY.equals(mode)) {
      if (Checks.CLIENT_IPHONE.equals(client)) {
        return new int[] {P_CHOICE, P_CLIENT, P_HOTSPOT, P_WIFI, P_STATIC, P_PERMS, P_OPEN};
      }
      if (Checks.CLIENT_ANDROID.equals(client)) {
        return new int[] {P_CHOICE, P_CLIENT, P_HOTSPOT, P_WIFI, P_PERMS, P_OPEN};
      }
      return new int[] {P_CHOICE, P_CLIENT};
    }
    return new int[] {P_CHOICE};
  }

  private boolean iphone() {
    return Checks.CLIENT_IPHONE.equals(client);
  }

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);

    LinearLayout root = Ui.vbox(this);
    root.setBackgroundColor(Ui.BG);
    ScrollView sv = new ScrollView(this);
    body = Ui.vbox(this);
    body.setPadding(dp(16), dp(20), dp(16), dp(16));
    sv.addView(body);
    root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

    LinearLayout bar = Ui.hbox(this);
    bar.setPadding(dp(16), dp(8), dp(16), dp(16));
    bBack =
        Ui.button(
            this,
            t("back"),
            false,
            new View.OnClickListener() {
              public void onClick(View v) {
                go(page - 1);
              }
            });
    bNext =
        Ui.button(
            this,
            t("next"),
            true,
            new View.OnClickListener() {
              public void onClick(View v) {
                next();
              }
            });
    LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1);
    half.setMargins(0, 0, dp(8), 0);
    bar.addView(bBack, half);
    bar.addView(bNext, new LinearLayout.LayoutParams(0, -2, 1));
    progress = Ui.text(this, "", 12, false, Ui.MUT);
    progress.setGravity(Gravity.CENTER);
    root.addView(progress);
    root.addView(bar);
    setContentView(root);
    offerRestore = Checks.mode(this).length() == 0;
    go(0);
  }

  @Override
  protected long tick() {
    for (Runnable r : live) {
      r.run();
    }
    return 1000;
  }

  private void next() {
    int n = flow().length;
    if (page + 1 >= n && page > 0) { // dernière page : on enregistre les choix et on part
      Checks.setMode(this, mode);
      if (client.length() > 0) {
        Checks.setClient(this, client);
      }
      startActivity(
          new Intent(
              this, Checks.MODE_LOCAL.equals(mode) ? MotoActivity.class : MainActivity.class));
      finish();
      return;
    }
    go(page + 1);
  }

  private void go(int p) {
    if (p < 0) {
      return;
    }
    page = p;
    live.clear();
    body.removeAllViews();
    int[] f = flow();
    if (p == 0 && offerRestore) {
      pageRestore();
      bBack.setVisibility(View.INVISIBLE);
      bNext.setVisibility(View.GONE);
      progress.setText("");
      return;
    }
    switch (f[Math.min(p, f.length - 1)]) {
      case P_CHOICE:
        pageChoice();
        break;
      case P_CLIENT:
        pageClient();
        break;
      case P_HOTSPOT:
        pageHotspot();
        break;
      case P_WIFI:
        pageWifi();
        break;
      case P_STATIC:
        pageStatic();
        break;
      case P_PERMS:
        pagePerms();
        break;
      case P_OPEN:
        pageOpen();
        break;
      default:
        pageReady();
    }
    boolean choosing =
        p == 0 || (p == 1 && Checks.MODE_RELAY.equals(mode)); // pages à boutons « Choisir »
    bBack.setVisibility(p == 0 ? View.INVISIBLE : View.VISIBLE);
    bNext.setVisibility(choosing ? View.GONE : View.VISIBLE);
    bNext.setText(p + 1 >= f.length ? t("finish") : t("next"));
    progress.setText(p == 0 ? "" : t("step") + p + " / " + (f.length - 1));
    for (Runnable r : live) {
      r.run();
    }
  }

  // ---------- Pages ----------
  private void pageRestore() {
    title(t("restoreBackupLabel"), t("ifYouHaveZero"));
    choice(
        t("restoreBackup2"),
        t("chooseFileThenEnter"),
        new Runnable() {
          public void run() {
            RestoreUi.pickFile(WizardActivity.this);
          }
        });
    choice(
        t("newInstallation"),
        t("noBackupSetUp"),
        new Runnable() {
          public void run() {
            offerRestore = false;
            go(0);
          }
        });
  }

  /**
   * Après une restauration : choix repris de la sauvegarde, on passe aux étapes propres à ce
   * téléphone (autorisations…).
   */
  @Override
  protected void onActivityResult(int req, int res, Intent data) {
    super.onActivityResult(req, res, data);
    RestoreUi.onResult(
        this,
        req,
        res,
        data,
        new RestoreUi.Done() {
          public void restored(Backup.Snapshot sn) {
            offerRestore = false;
            mode = Checks.mode(WizardActivity.this);
            client = Checks.MODE_RELAY.equals(mode) ? Checks.client(WizardActivity.this) : "";
            int[] f = flow();
            int to = 0;
            for (int i = 0; i < f.length; i++) {
              if (f[i] == P_PERMS) {
                to = i;
              }
            }
            go(to);
          }
        });
  }

  private void pageChoice() {
    title(t("welcome"), t("howDoYouWant"));
    choice(
        t("relayAnotherPhone"),
        t("recommendedLabel"),
        t("phoneStaysTankStorage"),
        new Runnable() {
          public void run() {
            mode = Checks.MODE_RELAY;
            go(1);
          }
        });
    choice(
        t("phone"),
        t("testMode"),
        t("androidPhoneScreenOwn"),
        new Runnable() {
          public void run() {
            confirmLocal();
          }
        });
  }

  /** « Sur ce téléphone » : mode de test, confirmé avant de continuer (0.12.6). */
  private void confirmLocal() {
    Ui.dialog(this)
        .setTitle(t("testMode"))
        .setMessage(t("modeTestsOnlyHas"))
        .setNegativeButton(t("cancel"), null)
        .setPositiveButton(
            t("continue"),
            new DialogInterface.OnClickListener() {
              @Override
              public void onClick(DialogInterface d, int w) {
                mode = Checks.MODE_LOCAL;
                client = "";
                go(1);
              }
            })
        .show();
  }

  private void pageClient() {
    title(t("whichPhoneControlsRelay"), t("connectionStepsDependPhone"));
    choice(
        "iPhone",
        t("pageSafariThroughIphones"),
        new Runnable() {
          public void run() {
            client = Checks.CLIENT_IPHONE;
            go(2);
          }
        });
    choice(
        "Android",
        t("pageChromeThroughAndroid"),
        new Runnable() {
          public void run() {
            client = Checks.CLIENT_ANDROID;
            go(2);
          }
        });
  }

  private void choice(String tt, String d, Runnable r) {
    choice(tt, "", d, r);
  }

  /** Choix en carte ; tag : mention sous le titre (« Recommandé »…), vide pour aucune. */
  private void choice(String tt, String tag, String d, final Runnable r) {
    LinearLayout c = Ui.card(this, body);
    c.addView(Ui.text(this, tt, 18, true, Ui.TXT));
    if (tag.length() > 0) {
      c.addView(Ui.text(this, tag, 14, true, Ui.TXT));
    }
    c.addView(Ui.text(this, d, 14, false, Ui.MUT));
    c.addView(
        Ui.button(
            this,
            t("choose"),
            true,
            new View.OnClickListener() {
              public void onClick(View v) {
                r.run();
              }
            }));
  }

  private void pageHotspot() {
    LinearLayout c;
    if (iphone()) {
      title(t("iphonePersonalHotspot"), t("relayIphoneTalkOver"));
      c = Ui.card(this, body);
      steps(
          c,
          t("settingsPersonalHotspot"),
          t("turnAllowOthersJoin"),
          t("noteWiFiPassword"),
          t("ifMaximizeCompatibilityAvailable"),
          t("keepScreenOpenIphone"));
    } else {
      title(t("clientAndroidHotspot"), t("relayClientPhoneTalk"));
      c = Ui.card(this, body);
      steps(
          c,
          t("settingsHotspotTetheringName"),
          t("turnWiFiHotspot"),
          t("ifTurnOffHotspot"),
          t("keepMobileDataRelay"));
    }
  }

  private void pageWifi() {
    title(iphone() ? t("phoneJoinIphonesWi") : t("phoneJoinHotspot"), t("pickClientPhonesNetwork"));
    LinearLayout c = Ui.card(this, body);
    wifiButton(c, true);
    final TextView st = status(c);
    live.add(
        new Runnable() {
          public void run() {
            String ip = Checks.firstIp();
            if (iphone()) {
              boolean ok = Checks.onIphoneHotspot();
              mark(
                  st,
                  ok,
                  ok
                      ? t("connectedIphonesHotspot") + ip + ")"
                      : ip.length() > 0
                          ? t("connectedAnotherNetwork") + ip + t("pickIphones")
                          : t("notConnectedYet"));
            } else {
              boolean ok =
                  ip.length()
                      > 0; // pas de plage d'adresses connue pour les points d'accès Android : on
              // vérifie seulement la présence d'une adresse
              mark(
                  st,
                  ok,
                  ok ? t("connectedWiFi") + ip + t("checkClientsHotspot") : t("notConnectedYet"));
            }
          }
        });
  }

  private void pageStatic() {
    title(t("fixedAddressRequired"), t("homeScreenIconOpens"));
    LinearLayout c = Ui.card(this, body);
    steps(
        c,
        t("wiFiSettingsLong"),
        t("advancedOptionsIpSettings"),
        t("ipAddressOneYou") + Checks.EXAMPLE_IP,
        t("gatewayIphonesAddressExample"),
        t("networkPrefixLengthExample"),
        t("dns1UsuallySame"),
        t("saveThenReconnectIf"));
    c.addView(Ui.text(this, t("menuNamesVaryBetween"), 12, false, Ui.MUT));
    wifiButton(c, false);
    final TextView st = status(c);
    live.add(
        new Runnable() {
          public void run() {
            int kind = WifiAddress.kind(WizardActivity.this);
            mark(st, kind == WifiAddress.FIXED && Checks.onIphoneHotspot(), addressState(kind));
          }
        });
  }

  /** État de l'étape « Adresse fixe » : n'importe quelle adresse convient (0.12.7). */
  private String addressState(int kind) {
    String ip = Checks.iphoneIp();
    if (ip.length() == 0) {
      return t("notConnectedIphonesHotspot");
    }
    if (kind == WifiAddress.FIXED) {
      return t("fixedAddressActive") + ip;
    }
    String now = t("currentAddress") + ip;
    return kind == WifiAddress.AUTOMATIC
        ? now + t("givenIphoneFixed")
        : now + t("androidDoesNotSay");
  }

  private void pagePerms() {
    title(t("permissions"), t("grantOnceEachButton"));
    LinearLayout c = Ui.card(this, body);
    perm(
        c,
        t("locationLabel"),
        LocationStep.why(),
        new Check() {
          public boolean ok() {
            return Checks.locationOk(WizardActivity.this);
          }
        },
        new Runnable() {
          public void run() {
            LocationStep.fix(WizardActivity.this);
          }
        });
    sensors(c);
    perm(
        c,
        t("notificationAccessLabel"),
        t("readGoogleMapsGuidance"),
        new Check() {
          public boolean ok() {
            return Checks.notifOk(WizardActivity.this);
          }
        },
        new Runnable() {
          public void run() {
            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
          }
        });
    perm(
        c,
        t("displayOverOtherApps"),
        t("startGoogleMapsWhile"),
        new Check() {
          public boolean ok() {
            return Checks.overlayOk(WizardActivity.this);
          }
        },
        new Runnable() {
          public void run() {
            startActivity(
                new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
          }
        });
    perm(
        c,
        t("batteryNotOptimized"),
        t("soAndroidDoesNot"),
        new Check() {
          public boolean ok() {
            return Checks.batteryOk(WizardActivity.this);
          }
        },
        new Runnable() {
          public void run() {
            startActivity(
                new Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
          }
        });
    if (Checks.stayAwakeNeeded()) { // option absente sous Android 14 (0.11.1)
      perm(
          c,
          t("screenAlways"),
          t("developerOptionsStayAwake"),
          new Check() {
            public boolean ok() {
              return Checks.stayAwakeOk(WizardActivity.this);
            }
          },
          new Runnable() {
            public void run() {
              Checks.openDevOptions(WizardActivity.this);
            }
          });
    }
    perm(
        c,
        t("usageAccessOptional"),
        t("checkGoogleMapsStarts"),
        new Check() {
          public boolean ok() {
            return Checks.usageOk(WizardActivity.this);
          }
        },
        new Runnable() {
          public void run() {
            Checks.openUsageSettings(WizardActivity.this);
          }
        });
    perm(
        c,
        t("modifySystemSettings"),
        t("setBrightnessMinimumCan"),
        new Check() {
          public boolean ok() {
            return !Checks.dimWanted(WizardActivity.this)
                || Checks.writeSettingsOk(WizardActivity.this);
          }
        },
        new Runnable() {
          public void run() {
            Checks.openWriteSettings(WizardActivity.this);
          }
        });
    restricted();
    if (Checks.isXiaomi()) {
      xiaomi();
    }
  }

  /** Aide « Paramètre restreint » (0.12.1) : Android 13 et plus, tant que l'accès manque. */
  private void restricted() {
    if (Build.VERSION.SDK_INT < ANDROID_13) {
      return;
    }
    LinearLayout x = Ui.card(this, body);
    x.addView(Ui.text(this, t("restrictedSettingMessage"), 16, true, Ui.WARN));
    x.addView(Ui.text(this, t("androidBlocksNotificationAccess"), 12, false, Ui.MUT));
    steps(x, t("tapAllowAboveTry"), t("appInfoTopRight"), t("comeBackHereTry"));
    x.addView(appInfo());
    untilNotifOk(x);
  }

  /** Bloc affiché tant que l'accès aux notifications manque. */
  private void untilNotifOk(final View x) {
    live.add(
        new Runnable() {
          @Override
          public void run() {
            x.setVisibility(Checks.notifOk(WizardActivity.this) ? View.GONE : View.VISIBLE);
          }
        });
  }

  /** Réglages propres aux téléphones Xiaomi, non vérifiables. */
  private void xiaomi() {
    LinearLayout x = Ui.card(this, body);
    x.addView(Ui.text(this, t("xiaomiRedmiPocoPhone"), 16, true, Ui.WARN));
    steps(x, t("settingsAppsPermissionsAutostart"), t("appInfoBatterySaver"));
    x.addView(Ui.text(this, t("theseTwoSettingsCannot"), 12, false, Ui.MUT));
    x.addView(appInfo());
  }

  private View appInfo() {
    return Ui.button(
        this,
        t("openAppInfo"),
        false,
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            startActivity(
                new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
          }
        });
  }

  private void pageOpen() {
    title(
        iphone() ? t("iphoneOpenPage") : t("clientAndroidOpenPage"),
        iphone() ? t("lastStepSafariIphone") : t("lastStepChromeClient"));
    LinearLayout c = Ui.card(this, body);
    c.addView(Ui.label(this, t("addressOpen")));
    final TextView url = Ui.text(this, "…", 19, true, Ui.OK);
    url.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
    c.addView(url);
    c.addView(Ui.label(this, t("code")));
    final TextView pin = Ui.text(this, "····", 34, true, Ui.TXT);
    pin.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
    pin.setLetterSpacing(0.3f);
    c.addView(pin);
    LinearLayout s = Ui.card(this, body);
    if (iphone()) {
      steps(s, t("safariOpenAddressAbove"), t("iphoneSettingsAppGear"), t("safariOpenPagesHttps"));
    } else {
      steps(s, t("openAddressChromeInstall"), t("menuAddHomeScreen"), t("addressMayChangeBetween"));
    }
    live.add(
        new Runnable() {
          public void run() {
            String ip = iphone() && Checks.onIphoneHotspot() ? Checks.iphoneIp() : Checks.firstIp();
            url.setText(ip.length() == 0 ? t("noWiFi") : "http://" + ip + ":" + RelayService.PORT);
            RelayService r = RelayService.instance;
            if (r != null) {
              pin.setText(r.pin());
            }
          }
        });
  }

  private void pageReady() {
    title(t("allSet"), t("bikeScreenWillOpen"));
    LinearLayout c = Ui.card(this, body);
    steps(c, t("bikeAcceptsOnlyOne"), t("buttonBottomRightOpens"));
  }

  // ---------- Éléments ----------
  private interface Check {
    boolean ok();
  }

  private void title(String tt, String sub) {
    body.addView(Ui.text(this, tt, 22, true, Ui.TXT));
    body.addView(Ui.text(this, sub, 14, false, Ui.MUT));
  }

  private void steps(LinearLayout c, String... lines) {
    for (int i = 0; i < lines.length; i++) {
      LinearLayout r = Ui.hbox(this);
      r.setGravity(Gravity.TOP);
      TextView n = Ui.text(this, (i + 1) + ".", 14, true, Ui.OK);
      r.addView(n, new LinearLayout.LayoutParams(dp(24), -2));
      r.addView(
          Ui.text(this, lines[i], 14, false, Ui.TXT), new LinearLayout.LayoutParams(0, -2, 1));
      c.addView(r);
    }
  }

  private TextView status(LinearLayout c) {
    TextView tv = Ui.text(this, "", 15, true, Ui.MUT);
    tv.setPadding(0, dp(10), 0, 0);
    c.addView(tv);
    return tv;
  }

  private void mark(TextView tv, boolean ok, String s) {
    tv.setText((ok ? "✓ " : "! ") + s);
    tv.setTextColor(ok ? Ui.OK : Ui.WARN);
  }

  /** Ligne d'étape : marque à gauche, titre et texte d'aide (une seule logique, 0.11.10). */
  private LinearLayout stepRow(TextView m, String title, TextView sub) {
    LinearLayout row = Ui.hbox(this);
    row.setPadding(0, dp(10), 0, dp(10));
    m.setGravity(Gravity.CENTER);
    row.addView(m, new LinearLayout.LayoutParams(dp(28), -2));
    LinearLayout tb = Ui.vbox(this);
    tb.addView(Ui.text(this, title, 15, true, Ui.TXT));
    tb.addView(sub);
    row.addView(tb, new LinearLayout.LayoutParams(0, -2, 1));
    return row;
  }

  /** Bouton « Ouvrir les réglages Wi-Fi ». */
  private void wifiButton(LinearLayout c, boolean primary) {
    c.addView(
        Ui.button(
            this,
            t("openWiFiSettings"),
            primary,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
              }
            }));
  }

  private void perm(
      LinearLayout c, String title, String help, final Check check, final Runnable fix) {
    final TextView m = Ui.text(this, "!", 18, true, Ui.WARN);
    LinearLayout row = stepRow(m, title, Ui.text(this, help, 12, false, Ui.MUT));
    final TextView btn =
        Ui.pill(
            this,
            t("allow"),
            new View.OnClickListener() {
              public void onClick(View v) {
                fix.run();
              }
            });
    row.addView(btn);
    c.addView(row);
    live.add(
        new Runnable() {
          public void run() {
            boolean ok = check.ok();
            m.setText(ok ? "✓" : "!");
            m.setTextColor(ok ? Ui.OK : Ui.WARN);
            btn.setVisibility(ok ? View.GONE : View.VISIBLE);
          }
        });
  }

  /** Étape « Capteurs » (0.10.3) : facultative, n'empêche pas de continuer. */
  private void sensors(LinearLayout c) {
    final TextView m = Ui.text(this, "–", 18, true, Ui.MUT);
    final TextView sub = Ui.text(this, SensorSteps.help(), 12, false, Ui.MUT);
    LinearLayout row = stepRow(m, t("sensorsOptional"), sub);
    final TextView btn =
        Ui.pill(
            this,
            t("measure"),
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                SensorSteps.run(WizardActivity.this);
              }
            });
    row.addView(btn);
    c.addView(row);
    live.add(
        new Runnable() {
          @Override
          public void run() {
            boolean busy = SensorProbe.busy();
            boolean ok = !busy && SensorProbe.last(WizardActivity.this).length() > 0;
            m.setText(ok ? "✓" : "–");
            m.setTextColor(ok ? Ui.OK : Ui.MUT);
            btn.setVisibility(busy ? View.GONE : View.VISIBLE);
            sub.setText(SensorSteps.detail(WizardActivity.this));
          }
        });
  }

  private int dp(int v) {
    return Ui.dp(this, v);
  }
}
