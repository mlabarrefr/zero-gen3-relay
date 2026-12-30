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
            t("Retour", "Back"),
            false,
            new View.OnClickListener() {
              public void onClick(View v) {
                go(page - 1);
              }
            });
    bNext =
        Ui.button(
            this,
            t("Suivant", "Next"),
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
    bNext.setText(p + 1 >= f.length ? t("Terminer", "Finish") : t("Suivant", "Next"));
    progress.setText(p == 0 ? "" : t("Étape ", "Step ") + p + " / " + (f.length - 1));
    for (Runnable r : live) {
      r.run();
    }
  }

  // ---------- Pages ----------
  private void pageRestore() {
    title(
        t("Restaurer une sauvegarde ?", "Restore a backup?"),
        t(
            "Si vous avez une sauvegarde de Zero Gen3 Relay (carte SD, Téléchargements,"
                + " Drive…), restaurez-la : réglages, journaux, destinations, radars et certificat"
                + " reviennent tels quels.",
            "If you have a Zero Gen3 Relay backup (SD card, Downloads, Drive…), restore it:"
                + " settings, logs, destinations, speed cameras and certificate come back as they"
                + " were."));
    choice(
        t("Restaurer une sauvegarde", "Restore a backup"),
        t(
            "Choisissez le fichier, puis saisissez le mot de passe affiché sur le téléphone client"
                + " (Admin →"
                + " Sauvegarde).",
            "Choose the file, then enter the password shown on the client phone (Admin → Backup)."),
        new Runnable() {
          public void run() {
            RestoreUi.pickFile(WizardActivity.this);
          }
        });
    choice(
        t("Nouvelle installation", "New installation"),
        t(
            "Aucune sauvegarde : on configure le relais pas à pas.",
            "No backup: set up the relay step by step."),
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
    title(
        t("Bienvenue", "Welcome"),
        t(
            "Comment voulez-vous utiliser Zero Gen3 Relay ? Vous pourrez changer plus tard dans"
                + " les Réglages.",
            "How do you want to use Zero Gen3 Relay? You can change this later in Settings."));
    choice(
        t("Relais pour un autre téléphone", "Relay for another phone"),
        t("Recommandé", "Recommended"),
        t(
            "Ce téléphone reste dans le coffre réservoir, branché à la moto. Tout se pilote depuis"
                + " un iPhone ou un autre Android, par son partage de connexion.\n\nTéléphone dédié"
                + " : compte Google séparé, pas de carte SIM, pas de verrouillage d'écran.",
            "This phone stays in the tank storage compartment, plugged into the bike. Everything is"
                + " controlled from an iPhone or another Android phone, through its"
                + " hotspot.\n\nDedicated phone: separate Google account, no SIM card, no screen"
                + " lock."),
        new Runnable() {
          public void run() {
            mode = Checks.MODE_RELAY;
            go(1);
          }
        });
    choice(
        t("Sur ce téléphone", "On this phone"),
        t("Mode de test", "Test mode"),
        t(
            "Ce téléphone Android sert d'écran, avec sa propre connexion internet. Pour essayer"
                + " l'appli, pas pour rouler au quotidien.",
            "This Android phone is the screen, with its own internet connection. To try the app,"
                + " not for everyday riding."),
        new Runnable() {
          public void run() {
            confirmLocal();
          }
        });
  }

  /** « Sur ce téléphone » : mode de test, confirmé avant de continuer (0.12.6). */
  private void confirmLocal() {
    Ui.dialog(this)
        .setTitle(t("Mode de test", "Test mode"))
        .setMessage(
            t(
                "Ce mode sert uniquement aux tests et n'a jamais été essayé en roulant. Si le"
                    + " téléphone se verrouille, le guidage et le suivi peuvent s'arrêter."
                    + " Continuer ?",
                "This mode is for tests only and has never been tried on a real ride. If the phone"
                    + " locks, guidance and tracking may stop. Continue?"))
        .setNegativeButton(t("Annuler", "Cancel"), null)
        .setPositiveButton(
            t("Continuer", "Continue"),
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
    title(
        t("Quel téléphone pilote le relais ?", "Which phone controls the relay?"),
        t(
            "Les étapes de connexion dépendent du téléphone utilisé au quotidien.",
            "The connection steps depend on the phone you use every day."));
    choice(
        "iPhone",
        t(
            "Page dans Safari, par le partage de connexion de l'iPhone.",
            "Page in Safari, through the iPhone's Personal Hotspot."),
        new Runnable() {
          public void run() {
            client = Checks.CLIENT_IPHONE;
            go(2);
          }
        });
    choice(
        "Android",
        t(
            "Page dans Chrome, par le point d'accès Wi-Fi de ce téléphone Android.",
            "Page in Chrome, through that Android phone's Wi-Fi hotspot."),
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
            t("Choisir", "Choose"),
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
      title(
          t("Sur l'iPhone : partage de connexion", "On the iPhone: Personal Hotspot"),
          t(
              "Le relais et l'iPhone communiquent par le Wi-Fi du partage de connexion de"
                  + " l'iPhone.",
              "The relay and the iPhone talk over the iPhone's Personal Hotspot Wi-Fi."));
      c = Ui.card(this, body);
      steps(
          c,
          t("Réglages → Partage de connexion.", "Settings → Personal Hotspot."),
          t("Activer « Autoriser d'autres utilisateurs ».", "Turn on “Allow Others to Join”."),
          t("Noter le mot de passe Wi-Fi affiché.", "Note the Wi-Fi password shown."),
          t(
              "Si l'option « Maximiser la compatibilité » existe, l'activer : elle facilite la"
                  + " connexion des téléphones Android anciens.",
              "If “Maximize Compatibility” is available, turn it on: it helps older Android phones"
                  + " connect."),
          t(
              "Laisser cet écran ouvert sur l'iPhone le temps de connecter ce téléphone (étape"
                  + " suivante).",
              "Keep this screen open on the iPhone while connecting this phone (next step)."));
    } else {
      title(
          t("Sur l'Android client : point d'accès", "On the client Android: hotspot"),
          t(
              "Le relais et le téléphone client communiquent par le point d'accès Wi-Fi du"
                  + " téléphone client.",
              "The relay and the client phone talk over the client phone's Wi-Fi hotspot."));
      c = Ui.card(this, body);
      steps(
          c,
          t(
              "Paramètres → Point d'accès et partage de connexion (le nom varie selon la marque).",
              "Settings → Hotspot & tethering (the name varies by brand)."),
          t(
              "Activer le point d'accès Wi-Fi ; noter son nom et son mot de passe.",
              "Turn on the Wi-Fi hotspot; note its name and password."),
          t(
              "Si l'option « Désactiver automatiquement le point d'accès » existe, la couper :"
                  + " sinon il s'arrête quand aucun appareil n'est connecté.",
              "If “Turn off hotspot automatically” is available, disable it: otherwise it stops"
                  + " when no device is connected."),
          t(
              "Garder les données mobiles actives : le relais s'en sert pour Google Maps et la"
                  + " recherche d'adresse.",
              "Keep mobile data on: the relay uses it for Google Maps and address search."));
    }
  }

  private void pageWifi() {
    title(
        iphone()
            ? t(
                "Sur ce téléphone : rejoindre le Wi-Fi de l'iPhone",
                "On this phone: join the iPhone's Wi-Fi")
            : t("Sur ce téléphone : rejoindre le point d'accès", "On this phone: join the hotspot"),
        t(
            "Choisir le réseau du téléphone client et saisir le mot de passe noté.",
            "Pick the client phone's network and enter the password you noted."));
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
                      ? t(
                              "Connecté au partage de connexion de l'iPhone (",
                              "Connected to the iPhone's hotspot (")
                          + ip
                          + ")"
                      : ip.length() > 0
                          ? t("Connecté à un autre réseau (", "Connected to another network (")
                              + ip
                              + t(") : choisir celui de l'iPhone", "): pick the iPhone's")
                          : t("Pas encore connecté", "Not connected yet"));
            } else {
              boolean ok =
                  ip.length()
                      > 0; // pas de plage d'adresses connue pour les points d'accès Android : on
              // vérifie seulement la présence d'une adresse
              mark(
                  st,
                  ok,
                  ok
                      ? t("Connecté en Wi-Fi (", "Connected to Wi-Fi (")
                          + ip
                          + t(
                              ") : vérifier que c'est le point d'accès du client",
                              "): check it is the client's hotspot")
                      : t("Pas encore connecté", "Not connected yet"));
            }
          }
        });
  }

  private void pageStatic() {
    title(
        t("Adresse fixe (nécessaire)", "Fixed address (required)"),
        t(
            "L'icône de l'écran d'accueil s'ouvre à cette adresse. Sans adresse fixe, l'iPhone peut"
                + " en donner une autre à la connexion suivante, et l'icône ne trouve plus le"
                + " relais.",
            "The home screen icon opens this address. Without a fixed address, the iPhone can give"
                + " another one at the next connection, and the icon no longer finds the relay."));
    LinearLayout c = Ui.card(this, body);
    steps(
        c,
        t(
            "Réglages Wi-Fi → appui long (ou ⚙) sur le réseau de l'iPhone → Modifier.",
            "Wi-Fi settings → long press (or ⚙) on the iPhone's network → Modify."),
        t(
            "Options avancées → Paramètres IP : Statique.",
            "Advanced options → IP settings: Static."),
        t(
                "Adresse IP : celle de votre choix, libre sur ce réseau. Exemple : ",
                "IP address: the one you choose, free on this network. Example: ")
            + Checks.EXAMPLE_IP,
        t(
            "Passerelle : l'adresse de l'iPhone. Exemple : 172.20.10.1",
            "Gateway: the iPhone's address. Example: 172.20.10.1"),
        t("Longueur du préfixe réseau. Exemple : 28", "Network prefix length. Example: 28"),
        t(
            "DNS 1 : en général, comme la passerelle. Exemple : 172.20.10.1",
            "DNS 1: usually the same as the gateway. Example: 172.20.10.1"),
        t("Enregistrer, puis se reconnecter si besoin.", "Save, then reconnect if needed."));
    c.addView(
        Ui.text(
            this,
            t(
                "Les noms des menus varient selon les téléphones. Si la connexion échoue, revenir"
                    + " en « DHCP » et passer cette étape.",
                "Menu names vary between phones. If the connection fails, go back to “DHCP” and"
                    + " skip this step."),
            12,
            false,
            Ui.MUT));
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
      return t("Pas connecté au partage de l'iPhone", "Not connected to the iPhone's hotspot");
    }
    if (kind == WifiAddress.FIXED) {
      return t("Adresse fixe active : ", "Fixed address active: ") + ip;
    }
    String now = t("Adresse actuelle : ", "Current address: ") + ip;
    return kind == WifiAddress.AUTOMATIC
        ? now + t(" (donnée par l'iPhone, à fixer)", " (given by the iPhone, to be fixed)")
        : now
            + t(
                " (Android n'indique pas si elle est fixe : vérifier « Statique »)",
                " (Android does not say if it is fixed: check “Static”)");
  }

  private void pagePerms() {
    title(
        t("Autorisations", "Permissions"),
        t(
            "À accorder une seule fois. Chaque bouton ouvre le bon réglage Android ; revenir"
                + " ensuite ici.",
            "Grant once. Each button opens the right Android setting; then come back here."));
    LinearLayout c = Ui.card(this, body);
    perm(
        c,
        t("Localisation", "Location"),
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
        t("Accès aux notifications", "Notification access"),
        t("Pour lire le guidage Google Maps", "To read Google Maps guidance"),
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
        t("Affichage par-dessus les apps", "Display over other apps"),
        t(
            "Pour lancer Google Maps quand l'appli est en arrière-plan",
            "To start Google Maps while the app is in the background"),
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
        t("Batterie non optimisée", "Battery not optimized"),
        t("Pour qu'Android ne coupe pas l'appli", "So Android does not stop the app"),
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
          t("Écran toujours allumé", "Screen always on"),
          t(
              "Options de développement → « Rester activé » (si elles sont masquées : 7 appuis"
                  + " sur « Numéro de version »)",
              "Developer options → “Stay awake” (if hidden: tap “Build number” 7 times)"),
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
        t("Accès aux données d'utilisation (facultatif)", "Usage access (optional)"),
        t(
            "Pour vérifier que Google Maps démarre bien (et le rouvrir s'il plante)",
            "To check Google Maps starts (and reopen it if it crashes)"),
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
        t("Modifier les paramètres système", "Modify system settings"),
        t(
            "Pour mettre la luminosité au minimum (réglable dans ⚙)",
            "To set brightness to minimum (can be changed in ⚙)"),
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
    x.addView(
        Ui.text(
            this,
            t("Message « Paramètre restreint » ?", "“Restricted setting” message?"),
            16,
            true,
            Ui.WARN));
    x.addView(
        Ui.text(
            this,
            t(
                "Android bloque l'accès aux notifications des applis installées hors d'un magasin.",
                "Android blocks notification access for apps installed outside a store."),
            12,
            false,
            Ui.MUT));
    steps(
        x,
        t(
            "Toucher « Autoriser » ci-dessus et essayer une fois : le message s'affiche. Le"
                + " fermer.",
            "Tap “Allow” above and try once: the message appears. Close it."),
        t(
            "Infos de l'appli → ⋮ en haut à droite → « Autoriser les paramètres restreints ». Ce"
                + " menu n'apparaît qu'après le message.",
            "App info → ⋮ at the top right → “Allow restricted settings”. This menu only appears"
                + " after the message."),
        t("Revenir ici et réessayer.", "Come back here and try again."));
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
    x.addView(
        Ui.text(
            this,
            t("Téléphone Xiaomi / Redmi / Poco", "Xiaomi / Redmi / Poco phone"),
            16,
            true,
            Ui.WARN));
    steps(
        x,
        t(
            "Paramètres → Applications → Permissions → Démarrage automatique : autoriser Zero"
                + " Gen3 Relay.",
            "Settings → Apps → Permissions → Autostart: allow Zero Gen3 Relay."),
        t(
            "Infos de l'appli → Économiseur de batterie : « Aucune restriction ».",
            "App info → Battery saver: “No restrictions”."));
    x.addView(
        Ui.text(
            this,
            t(
                "Ces deux réglages ne peuvent pas être vérifiés automatiquement.",
                "These two settings cannot be checked automatically."),
            12,
            false,
            Ui.MUT));
    x.addView(appInfo());
  }

  private View appInfo() {
    return Ui.button(
        this,
        t("Ouvrir les infos de l'appli", "Open app info"),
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
        iphone()
            ? t("Sur l'iPhone : ouvrir la page", "On the iPhone: open the page")
            : t("Sur l'Android client : ouvrir la page", "On the client Android: open the page"),
        iphone()
            ? t(
                "Dernière étape, à faire dans Safari sur l'iPhone.",
                "Last step, in Safari on the iPhone.")
            : t(
                "Dernière étape, à faire dans Chrome sur le téléphone client.",
                "Last step, in Chrome on the client phone."));
    LinearLayout c = Ui.card(this, body);
    c.addView(Ui.label(this, t("ADRESSE À OUVRIR", "ADDRESS TO OPEN")));
    final TextView url = Ui.text(this, "…", 19, true, Ui.OK);
    url.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
    c.addView(url);
    c.addView(Ui.label(this, t("CODE", "CODE")));
    final TextView pin = Ui.text(this, "····", 34, true, Ui.TXT);
    pin.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
    pin.setLetterSpacing(0.3f);
    c.addView(pin);
    LinearLayout s = Ui.card(this, body);
    if (iphone()) {
      steps(
          s,
          t(
              "Dans Safari, ouvrir l'adresse ci-dessus et toucher « Télécharger le certificat »,"
                  + " puis Autoriser.",
              "In Safari, open the address above and tap “Download the certificate”, then Allow."),
          t(
              "Dans l'app Réglages de l'iPhone (roue dentée, pas dans Safari) : « Profil téléchargé"
                  + " » tout en haut → Installer ; puis Général → Informations → Réglages des"
                  + " certificats → activer « Zero Gen3 Relay CA ».",
              "In the iPhone Settings app (gear icon, not in Safari): “Profile Downloaded” at the"
                  + " top → Install; then General → About → Certificate Trust Settings → turn on"
                  + " “Zero Gen3 Relay CA”."),
          t(
              "Dans Safari, ouvrir le lien https de la page, sans saisir le code : Partager → « Sur"
                  + " l'écran d'accueil », avec « Ouvrir comme app web » activé. Ouvrir la nouvelle"
                  + " icône et y saisir le code si elle le demande.",
              "In Safari, open the page's https link without entering the code: Share → “Add to"
                  + " Home Screen”, with “Open as Web App” on. Open the new icon and enter the code"
                  + " there if it asks for it."));
    } else {
      steps(
          s,
          t(
              "Ouvrir l'adresse dans Chrome, installer le certificat du relais (fichier .crt), puis"
                  + " ouvrir le lien https et saisir le code.",
              "Open the address in Chrome, install the relay certificate (.crt file), then open the"
                  + " https link and enter the code."),
          t(
              "Menu ⋮ → « Ajouter à l'écran d'accueil » : la page devient une icône.",
              "Menu ⋮ → “Add to Home screen”: the page becomes an icon."),
          t(
              "L'adresse peut changer d'une connexion à l'autre : elle reste affichée dans les"
                  + " Réglages de cette appli.",
              "The address may change between connections: it is always shown in this app's"
                  + " Settings."));
    }
    live.add(
        new Runnable() {
          public void run() {
            String ip = iphone() && Checks.onIphoneHotspot() ? Checks.iphoneIp() : Checks.firstIp();
            url.setText(
                ip.length() == 0
                    ? t("— (pas de Wi-Fi)", "— (no Wi-Fi)")
                    : "http://" + ip + ":" + RelayService.PORT);
            RelayService r = RelayService.instance;
            if (r != null) {
              pin.setText(r.pin());
            }
          }
        });
  }

  private void pageReady() {
    title(
        t("C'est prêt", "All set"),
        t(
            "L'écran moto va s'ouvrir. Mettre le contact : l'appli recherche la moto et s'y"
                + " connecte (appairage demandé la première fois).",
            "The bike screen will open. Turn the ignition on: the app finds the bike and connects"
                + " (pairing is requested the first time)."));
    LinearLayout c = Ui.card(this, body);
    steps(
        c,
        t(
            "La moto n'accepte qu'une connexion Bluetooth à la fois : fermer l'appli Zero"
                + " officielle avant.",
            "The bike accepts only one Bluetooth connection at a time: close the official Zero app"
                + " first."),
        t(
            "Le bouton ⚙ en bas à droite ouvre les Réglages (autorisations, journal, langue, thème,"
                + " changement de mode).",
            "The ⚙ button at the bottom right opens Settings (permissions, log, language, theme,"
                + " mode change)."));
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
            t("Ouvrir les réglages Wi-Fi", "Open Wi-Fi settings"),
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
            t("Autoriser", "Allow"),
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
    LinearLayout row = stepRow(m, t("Capteurs (facultatif)", "Sensors (optional)"), sub);
    final TextView btn =
        Ui.pill(
            this,
            t("Mesurer", "Measure"),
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
