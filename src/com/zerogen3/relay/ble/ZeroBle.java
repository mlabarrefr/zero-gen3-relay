package com.zerogen3.relay.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.ParcelUuid;
import android.os.SystemClock;
import com.zerogen3.relay.ui.I18n;
import java.util.LinkedList;
import java.util.UUID;

/**
 * Liaison BLE avec la Zero Gen3 (service Telit Terminal I/O 0xFEFB). Séquence validée sur une Zero
 * S Gen3 (et identique à ZeroBLE/Connection.kt) : MTU -> indications 0A -> indications 04 ->
 * notifications 02 -> taille de paquet sur 09 -> 20 crédits sur 03, puis une requête à la fois
 * (réponse attendue, ou 2 s maximum). Tout s'exécute sur le Handler fourni (un seul fil).
 */
@SuppressLint("MissingPermission")
public final class ZeroBle extends BluetoothGattCallback {
  static final String TAG = "ZeroRelay";
  static final UUID SVC = UUID.fromString("0000fefb-0000-1000-8000-00805f9b34fb");
  static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

  static UUID ch(int n) {
    return UUID.fromString(String.format("%08x-0000-1000-8000-008025000000", n));
  }

  static final UUID TX = ch(1),
      RX = ch(2),
      CRED_RX = ch(3),
      CRED_TX = ch(4),
      MTU_RX = ch(9),
      MTU_TX = ch(0xA);

  public interface Listener {
    void onFrame(Proto.Frame f);

    void onLink(String text, boolean connected);

    void onLog(String line);

    /** La moto ne répond plus aux demandes de lecture (true), ou répond de nouveau (false). */
    void onStuck(boolean stuck);
  }

  // ---------- Mesure des envois de guidage (compteurs lus par le relais) ----------
  public volatile int statNavFrames, statNavBytes, statCredits, statNavReplies, statNavNoCredit;
  public volatile boolean measure;

  /** Réponse reçue après une trame de guidage : type de trame, pour le journal en mode mesure. */
  private boolean navAwaiting;

  // Détection « moto muette » pendant le guidage : ni crédit rendu ni réponse après les trames de
  // guidage (0.9.31 : une réponse compte ; trajet du 12/12 : 8 fausses alertes avec les crédits
  // seuls)
  static final int NAV_CREDIT_WAIT = 5000, NAV_CREDIT_MISSES = 2;
  private boolean navCreditSeen;
  private int navCreditMisses;
  private final Runnable navCreditCheck =
      new Runnable() {
        public void run() {
          if (!ready) {
            return;
          }
          if (navCreditSeen) {
            navCreditMisses = 0;
            return;
          }
          statNavNoCredit++;
          if (measure) {
            l.onLog(
                I18n.t("Mesure : ni crédit ni réponse ", "Measurement: neither credit nor reply ")
                    + (NAV_CREDIT_WAIT / 1000)
                    + I18n.t(" s après la trame de guidage", " s after the guidance frame"));
          }
          if (++navCreditMisses >= NAV_CREDIT_MISSES) {
            navCreditMisses = 0;
            if (!stuck) {
              stuck = true;
              l.onStuck(true);
            }
            l.onLog(
                I18n.t(
                        "Moto muette : ni crédit ni réponse après ",
                        "Silent bike: neither credit nor reply after ")
                    + NAV_CREDIT_MISSES
                    + I18n.t(
                        " trames de guidage, reconnexion Bluetooth",
                        " guidance frames, reconnecting Bluetooth"));
            closeGatt();
            retryLater(2000);
          }
        }
      };

  /** Réponse de la moto à une trame de guidage : preuve de vie, comme un crédit rendu (0.9.31). */
  void navReplied(int type) {
    navAwaiting = false;
    navCreditSeen = true;
    navCreditMisses = 0;
    if (measure) {
      l.onLog(
          I18n.t(
                  "Mesure : réponse de la moto à la trame de guidage (type ",
                  "Measurement: bike reply to the guidance frame (type ")
              + type
              + ")");
    }
  }

  /**
   * Refus définitif (statut 5 après un nouvel appairage) : plus aucune tentative jusqu'à resume()
   * ou forgetBike().
   */
  private boolean refused, bondWiped;

  private final Context ctx;
  private final Handler h;
  private final Listener l;
  private final SharedPreferences prefs;

  private BluetoothGatt gatt;
  private BluetoothGattService svc;
  private BluetoothLeScanner scanner;
  private boolean scanning, running, ready, released, asleep;

  /**
   * Refus d'abonnement alors que le téléphone est déjà appairé (gardé d'une connexion à l'autre).
   */
  private int authRetries;

  /** Appairage qui vient de réussir : un nouveau refus déclenche une reconnexion propre. */
  private boolean justBonded;

  /**
   * Échecs 133 d'affilée, et alimentation présente (contact mis) : relance du Bluetooth après 10
   * échecs.
   */
  private int fails133;

  private volatile boolean powered;

  /** Alimentation (contact mis) ; contact mis : échecs 133 de la veille remis à 0. */
  public void setPowered(boolean p) {
    if (p && !powered) {
      fails133 = 0;
    }
    powered = p;
  }

  private int attMtu = 23, termMtu = 0, remoteCredits = 0, pendingLocal = 0;
  private final Proto.Parser parser = new Proto.Parser();

  // File des opérations GATT (Android n'en accepte qu'une à la fois)
  private final LinkedList<Runnable> ops = new LinkedList<Runnable>();
  private boolean opBusy;
  // Deux piles de trames applicatives, une trame à la fois sur la liaison :
  //  - prioritaire : première demande d'État à la connexion, puis le guidage (une seule trame en
  // file, la plus récente) ;
  //  - secondaire : toutes les autres demandes, une seule par type ; droit à une trame après chaque
  // trame prioritaire.
  // Pendant le guidage, une demande secondaire ne part pas s'il reste moins de 2,5 s avant la
  // prochaine répétition du guidage.
  private final FrameQueue q = new FrameQueue();
  private int curType = -1;
  private final java.util.HashMap<Integer, Long> unsolicitedLog =
      new java.util.HashMap<Integer, Long>();
  private boolean awaitingReply;
  // Moto bloquée : déjà observé (le Bluetooth de la moto reste connecté mais ne répond plus ; seul
  // un cycle du contact a réparé)
  static final int STUCK_AFTER = 6; // demandes de lecture consécutives sans réponse (2 s chacune)
  private String curLabel = "";
  private int misses;
  private boolean stuck;
  // Priorité de connexion : rapide pendant le guidage, équilibrée sinon
  private boolean wantFast, appliedFast;
  private final LinkedList<byte[]> chunks = new LinkedList<byte[]>();

  public ZeroBle(Context ctx, Handler h, Listener l) {
    this.ctx = ctx;
    this.h = h;
    this.l = l;
    prefs = ctx.getSharedPreferences("relay", Context.MODE_PRIVATE);
    ctx.registerReceiver(bondRx, new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED));
  }

  public boolean isReady() {
    return ready;
  }

  public boolean isReleased() {
    return released;
  }

  // ---------- Cycle de vie ----------
  public void start() {
    h.post(
        new Runnable() {
          public void run() {
            running = true;
            released = false;
            refused = false;
            bondWiped = false;
            connectOrScan();
          }
        });
  }

  public boolean isRefused() {
    return refused;
  }

  /** Libère la moto (pour l'app Zero officielle) jusqu'à resume(). */
  public void release() {
    h.post(
        new Runnable() {
          public void run() {
            released = true;
            stopScan();
            closeGatt();
            l.onLink("Moto libérée (reprise à la demande)", false);
          }
        });
  }

  public void resume() {
    start();
  }

  /**
   * Veille automatique (téléphone sur batterie, moto injoignable) : plus aucune tentative jusqu'à
   * wake().
   */
  public void sleep(final String why) {
    h.post(
        new Runnable() {
          public void run() {
            asleep = true;
            stopScan();
            closeGatt();
            l.onLink(why, false);
          }
        });
  }

  public void wake() {
    h.post(
        new Runnable() {
          public void run() {
            if (!asleep) {
              return;
            }
            asleep = false;
            if (running && !released) {
              connectOrScan();
            }
          }
        });
  }

  public void forgetBike() {
    h.post(
        new Runnable() {
          public void run() {
            String addr = prefs.getString("addr", null);
            prefs.edit().remove("addr").apply();
            closeGatt();
            refused = false;
            bondWiped = false;
            authRetries = 0;
            BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
            if (addr != null && ad != null) {
              BluetoothDevice dev = ad.getRemoteDevice(addr);
              if (dev.getBondState() != BluetoothDevice.BOND_NONE) {
                try {
                  dev.getClass().getMethod("removeBond").invoke(dev);
                  l.onLog(
                      I18n.t(
                          "Appairage Android de la moto supprimé",
                          "Android pairing with the bike removed"));
                } catch (Exception e) {
                  l.onLog(
                      I18n.t(
                              "Suppression de l'appairage Android impossible : ",
                              "Could not remove the Android pairing: ")
                          + e);
                }
              }
            }
            l.onLog(I18n.t("Moto oubliée : nouvelle recherche", "Bike forgotten: searching again"));
            retryLater(1500);
          }
        });
  }

  public void shutdown() {
    h.post(
        new Runnable() {
          public void run() {
            running = false;
            stopScan();
            closeGatt();
            try {
              ctx.unregisterReceiver(bondRx);
            } catch (Exception ignored) {
            }
          }
        });
  }

  private void connectOrScan() {
    if (!running || released || asleep || refused || gatt != null) {
      return;
    }
    BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
    if (ad == null) {
      l.onLink("Pas de Bluetooth sur ce téléphone", false);
      return;
    }
    if (!ad.isEnabled()) {
      l.onLink("Bluetooth désactivé", false);
      retryLater(5000);
      return;
    }
    String addr = prefs.getString("addr", null);
    if (addr != null) {
      connect(ad.getRemoteDevice(addr));
    } else {
      startScan(ad);
    }
  }

  private void retryLater(long ms) {
    h.postDelayed(
        new Runnable() {
          public void run() {
            connectOrScan();
          }
        },
        ms);
  }

  private void startScan(BluetoothAdapter ad) {
    if (scanning) {
      return;
    }
    scanner = ad.getBluetoothLeScanner();
    if (scanner == null) {
      retryLater(5000);
      return;
    }
    l.onLink("Recherche de la moto (ZERO_…)", false);
    scanning = true;
    ScanSettings set =
        new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
    try {
      scanner.startScan(null, set, scanCb);
    } catch (Exception e) {
      scanning = false;
      l.onLog(I18n.t("Scan impossible : ", "Scan failed: ") + e);
      retryLater(10000);
      return;
    }
    h.postDelayed(
        new Runnable() {
          public void run() {
            if (scanning) {
              stopScan();
              l.onLink("Moto introuvable, nouvel essai", false);
              retryLater(5000);
            }
          }
        },
        30000);
  }

  private void stopScan() {
    if (scanning && scanner != null) {
      try {
        scanner.stopScan(scanCb);
      } catch (Exception ignored) {
      }
    }
    scanning = false;
  }

  private final ScanCallback scanCb =
      new ScanCallback() {
        @Override
        public void onScanResult(int type, final ScanResult r) {
          String name = r.getDevice().getName();
          if (name == null && r.getScanRecord() != null) {
            name = r.getScanRecord().getDeviceName();
          }
          boolean fefb = false;
          if (r.getScanRecord() != null && r.getScanRecord().getServiceUuids() != null) {
            for (ParcelUuid u : r.getScanRecord().getServiceUuids()) {
              if (SVC.equals(u.getUuid())) {
                fefb = true;
              }
            }
          }
          if ((name != null && name.startsWith("ZERO_")) || fefb) {
            h.post(
                new Runnable() {
                  public void run() {
                    if (!scanning) {
                      return;
                    }
                    stopScan();
                    prefs.edit().putString("addr", r.getDevice().getAddress()).apply();
                    l.onLog(I18n.t("Moto trouvée", "Bike found"));
                    connect(r.getDevice());
                  }
                });
          }
        }
      };

  private void connect(BluetoothDevice d) {
    l.onLink("Connexion à la moto…", false);
    gatt = d.connectGatt(ctx, false, this, BluetoothDevice.TRANSPORT_LE);
    // Garde-fou : si rien ne se passe en 20 s, on recommence
    final BluetoothGatt g = gatt;
    h.postDelayed(
        new Runnable() {
          public void run() {
            if (gatt == g && !ready) {
              l.onLog(I18n.t("Délai de connexion dépassé", "Connection timed out"));
              closeGatt();
              retryLater(3000);
            }
          }
        },
        20000);
  }

  private void closeGatt() {
    ready = false;
    svc = null;
    ops.clear();
    opBusy = false;
    q.clear();
    chunks.clear();
    awaitingReply = false;
    remoteCredits = 0;
    pendingLocal = 0;
    termMtu = 0;
    appliedFast = false;
    misses = 0;
    h.removeCallbacks(navCreditCheck);
    navCreditMisses = 0;
    navAwaiting = false;
    if (gatt != null) {
      try {
        gatt.disconnect();
        gatt.close();
      } catch (Exception ignored) {
      }
    }
    gatt = null;
  }

  // ---------- Callbacks GATT (fil Bluetooth -> renvoyés sur h) ----------
  @Override
  public void onConnectionStateChange(final BluetoothGatt g, final int status, final int state) {
    h.post(
        new Runnable() {
          public void run() {
            if (g != gatt) {
              return;
            }
            if (state == BluetoothGatt.STATE_CONNECTED) {
              l.onLog(I18n.t("GATT connecté", "GATT connected"));
              if (!g.requestMtu(247)) {
                g.discoverServices();
              }
            } else if (state == BluetoothGatt.STATE_DISCONNECTED) {
              l.onLog(I18n.t("Déconnecté (statut ", "Disconnected (status ") + status + ")");
              closeGatt();
              if (status == 133) {
                fails133++;
              } else {
                fails133 = 0;
              }
              if (!asleep) {
                l.onLink(
                    released
                        ? "Moto libérée (reprise à la demande)"
                        : status == 133
                            ? "Connexion refusée par la moto (erreur 133), nouvel essai"
                            : "Moto hors de portée, nouvel essai",
                    false);
              }
              if (!released && !asleep) {
                if (fails133 >= 10 && powered) {
                  fails133 = 0;
                  restartBluetooth();
                } else {
                  retryLater(5000);
                }
              }
            }
          }
        });
  }

  @Override
  public void onMtuChanged(final BluetoothGatt g, final int mtu, int status) {
    h.post(
        new Runnable() {
          public void run() {
            if (g != gatt) {
              return;
            }
            attMtu = mtu;
            l.onLog(I18n.t("MTU ATT : ", "ATT MTU: ") + mtu);
            g.discoverServices();
          }
        });
  }

  @Override
  public void onServicesDiscovered(final BluetoothGatt g, int status) {
    h.post(
        new Runnable() {
          public void run() {
            if (g != gatt) {
              return;
            }
            svc = g.getService(SVC);
            if (svc == null) {
              l.onLink("Service FEFB absent (ce n'est pas une Zero Gen3 ?)", false);
              closeGatt();
              retryLater(10000);
              return;
            }
            setup();
          }
        });
  }

  /** Abonnements puis taille de paquet et crédits. */
  private void setup() {
    termMtu = 0;
    subscribe(MTU_TX, true);
    subscribe(CRED_TX, true);
    subscribe(RX, false);
    op(
        new Runnable() {
          public void run() {
            // attendre l'indication 0A (taille de paquet) jusqu'à 2 s
            waitTermMtu(0);
          }
        });
  }

  private void waitTermMtu(final int tries) {
    if (termMtu > 0 || tries >= 20) {
      int m = termMtu > 0 ? termMtu : 20;
      writeChar(MTU_RX, new byte[] {(byte) m, (byte) (m >> 8)}, true);
      writeChar(CRED_RX, new byte[] {20}, true);
      op(
          new Runnable() {
            public void run() {
              ready = true;
              authRetries = 0;
              justBonded = false;
              fails133 = 0;
              bondWiped = false;
              opDone();
              applyPriority();
              l.onLink("Connectée", true);
              l.onLog(
                  I18n.t("Prête (paquets de ", "Ready (packets of ")
                      + m
                      + I18n.t(" octets, MTU ", " bytes, MTU ")
                      + attMtu
                      + ")");
              pump();
            }
          });
      opDone();
      return;
    }
    h.postDelayed(
        new Runnable() {
          public void run() {
            waitTermMtu(tries + 1);
          }
        },
        100);
  }

  /** Caractéristique de la moto, ou null (opération terminée) si absente (0.11.10). */
  private BluetoothGattCharacteristic charOrDone(UUID u) {
    BluetoothGattCharacteristic c = svc == null ? null : svc.getCharacteristic(u);
    if (c == null || gatt == null) {
      opDone();
      return null;
    }
    return c;
  }

  /** Lectures sans corps : état (en tête si prio), données en direct, modes (0.11.10). */
  public void askState(boolean prio) {
    if (prio) {
      sendPrio(Proto.request(Proto.T_STATUS), "Status");
    } else {
      send(Proto.request(Proto.T_STATUS), "Status");
    }
    send(Proto.request(Proto.T_LIVE), "LiveData");
    send(Proto.request(Proto.T_MODES), "ModeConfig");
  }

  private void subscribe(final UUID u, final boolean indicate) {
    op(
        new Runnable() {
          public void run() {
            BluetoothGattCharacteristic c = charOrDone(u);
            if (c == null) {
              return;
            }
            gatt.setCharacteristicNotification(c, true);
            BluetoothGattDescriptor d = c.getDescriptor(CCCD);
            if (d == null) {
              opDone();
              return;
            }
            d.setValue(
                indicate
                    ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                    : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            if (!gatt.writeDescriptor(d)) {
              l.onLog(I18n.t("Abonnement refusé : ", "Subscription refused: ") + u);
              opDone();
            }
          }
        });
  }

  private void writeChar(final UUID u, final byte[] v, final boolean withResponse) {
    op(
        new Runnable() {
          public void run() {
            BluetoothGattCharacteristic c = charOrDone(u);
            if (c == null) {
              return;
            }
            c.setWriteType(
                withResponse
                    ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
            c.setValue(v);
            if (!gatt.writeCharacteristic(c)) {
              l.onLog(I18n.t("Écriture refusée : ", "Write refused: ") + u);
              opDone();
            }
          }
        });
  }

  @Override
  public void onDescriptorWrite(
      final BluetoothGatt g, BluetoothGattDescriptor d, final int status) {
    h.post(
        new Runnable() {
          public void run() {
            if (g != gatt) {
              return;
            }
            if (status == 5 || status == 15 || status == 137) {
              l.onLog(
                  I18n.t(
                          "Abonnement refusé par la moto (statut ",
                          "Subscription refused by the bike (status ")
                      + status
                      + ")");
              int bond = g.getDevice().getBondState();
              if (bond == BluetoothDevice.BOND_NONE) {
                // Lien non chiffré : la moto demande l'appairage (code à 6 chiffres affiché sur le
                // tableau de bord)
                l.onLink("Appairage requis : saisir le code affiché sur le tableau de bord", false);
                g.getDevice().createBond();
                return; // on reprendra la configuration une fois appairé (bondRx)
              }
              if (bond == BluetoothDevice.BOND_BONDING) {
                return; // appairage en cours : bondRx prendra la suite
              }
              // Déjà appairé : le chiffrement n'est peut-être pas encore actif, ou la moto ne
              // reconnaît plus cet appairage
              if (justBonded) {
                justBonded = false;
                l.onLog(
                    I18n.t(
                        "Appairage tout neuf pas encore actif : reconnexion",
                        "New pairing not active yet: reconnecting"));
                closeGatt();
                retryLater(1500);
                return;
              }
              authRetries++;
              if (authRetries <= 3) {
                l.onLog(
                    I18n.t(
                            "Déjà appairé : nouvel essai dans 1,5 s (",
                            "Already paired: trying again in 1.5 s (")
                        + authRetries
                        + "/3)");
                h.postDelayed(
                    new Runnable() {
                      public void run() {
                        if (gatt == g && !ready) {
                          ops.clear();
                          opBusy = false;
                          setup();
                        }
                      }
                    },
                    1500);
                return;
              }
              authRetries = 0;
              if (bondWiped) {
                // Déjà effacé et refait une fois : on s'arrête (pas de boucle)
                refused = true;
                closeGatt();
                l.onLink("La moto refuse ce téléphone (statut " + status + ")", false);
                l.onLog(
                    I18n.t(
                            "Arrêt des essais. À faire : 1) sur le tableau de bord, supprimer ce"
                                + " téléphone",
                            "No more tries. To do: 1) on the dashboard, remove this phone")
                        + I18n.t(
                            " des appareils Bluetooth ; 2) dans l'appli, « Oublier la moto » ; 3)",
                            " from the Bluetooth devices; 2) in the app, “Forget the bike”; 3)")
                        + I18n.t(
                            " contact mis, saisir le code affiché. Si le refus persiste, la puce",
                            " with the ignition on, enter the code shown. If it is still refused,"
                                + " the phone's")
                        + I18n.t(
                            " Bluetooth du téléphone est peut-être trop ancienne (4.2 ou plus"
                                + " récente",
                            " Bluetooth chip may be too old (4.2 or later")
                        + I18n.t(" conseillée).", " recommended)."));
                return;
              }
              bondWiped = true;
              l.onLog(
                  I18n.t(
                          "Appairage non reconnu par la moto : il est effacé (une seule fois),"
                              + " nouvel",
                          "Pairing not recognised by the bike: it is erased (only once), new")
                      + I18n.t(" appairage demandé", " pairing requested"));
              l.onLink("Appairage requis : saisir le code affiché sur le tableau de bord", false);
              BluetoothDevice dev = g.getDevice();
              closeGatt();
              try {
                dev.getClass().getMethod("removeBond").invoke(dev);
              } catch (Exception e) {
                l.onLog(
                    I18n.t(
                            "Effacement de l'appairage impossible : ",
                            "Could not erase the pairing: ")
                        + e);
              }
              retryLater(2000);
              return;
            }
            opDone();
          }
        });
  }

  /**
   * Pile Bluetooth du téléphone bloquée (erreurs 133 répétées, contact mis) : on coupe et on
   * rallume le Bluetooth.
   */
  private void restartBluetooth() {
    final BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
    if (ad == null) {
      retryLater(5000);
      return;
    }
    l.onLog(
        I18n.t(
            "10 erreurs 133 d'affilée : Bluetooth du téléphone coupé puis rallumé",
            "10 errors 133 in a row: phone Bluetooth turned off and on again"));
    try {
      ad.disable();
    } catch (Exception e) {
      l.onLog(
          I18n.t("Coupure du Bluetooth impossible : ", "Could not turn Bluetooth off: ")
              + e.getMessage());
      retryLater(5000);
      return;
    }
    h.postDelayed(
        new Runnable() {
          public void run() {
            try {
              ad.enable();
            } catch (Exception ignored) {
            }
            retryLater(6000);
          }
        },
        3000);
  }

  @Override
  public void onCharacteristicWrite(
      final BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
    h.post(
        new Runnable() {
          public void run() {
            if (g == gatt) {
              opDone();
            }
          }
        });
  }

  @Override
  public void onCharacteristicChanged(final BluetoothGatt g, BluetoothGattCharacteristic c) {
    final UUID u = c.getUuid();
    final byte[] v = c.getValue() == null ? new byte[0] : c.getValue().clone();
    h.post(
        new Runnable() {
          public void run() {
            if (g != gatt) {
              return;
            }
            if (MTU_TX.equals(u) && v.length >= 2) {
              termMtu = (v[0] & 0xFF) | ((v[1] & 0xFF) << 8);
            } else if (CRED_TX.equals(u) && v.length >= 1) {
              int n = v[0] & 0xFF;
              remoteCredits += n;
              statCredits += n;
              if (!navCreditSeen) {
                navCreditSeen = true;
                navCreditMisses = 0;
                if (stuck) {
                  stuck = false;
                  l.onStuck(false);
                }
              }
              pumpChunks();
            } else if (RX.equals(u)) {
              pendingLocal++;
              for (Proto.Frame f : parser.feed(v)) {
                if (!navAwaiting && (!awaitingReply || f.type != curType)) {
                  Long last = unsolicitedLog.get(f.type);
                  long now = SystemClock.elapsedRealtime();
                  if (last == null || now - last > 60000) {
                    unsolicitedLog.put(f.type, now);
                    l.onLog(
                        I18n.t(
                                "Trame reçue sans demande : type ",
                                "Frame received without a request: type ")
                            + f.type
                            + " ("
                            + f.payload.length
                            + " octets)");
                  }
                }
                if (navAwaiting) {
                  statNavReplies++;
                  navReplied(f.type);
                }
                l.onFrame(f);
                misses = 0;
                if (stuck) {
                  stuck = false;
                  l.onStuck(false);
                }
                if (awaitingReply) {
                  awaitingReply = false;
                  h.removeCallbacks(replyTimeout);
                  h.postDelayed(nextReq, 100);
                }
              }
              if (pendingLocal >= 10 && ready) {
                int n = pendingLocal;
                pendingLocal = 0;
                writeChar(CRED_RX, new byte[] {(byte) n}, true);
              }
            }
          }
        });
  }

  private final BroadcastReceiver bondRx =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
          final int st = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1);
          h.post(
              new Runnable() {
                public void run() {
                  if (gatt == null) {
                    return;
                  }
                  if (st == BluetoothDevice.BOND_BONDED) {
                    l.onLog(I18n.t("Appairage réussi", "Pairing successful"));
                    authRetries = 0;
                    justBonded = true;
                    final BluetoothGatt g = gatt;
                    // laisser 1 s au chiffrement pour s'activer avant de reprendre la configuration
                    h.postDelayed(
                        new Runnable() {
                          public void run() {
                            if (gatt == g && g != null && !ready) {
                              ops.clear();
                              opBusy = false;
                              setup();
                            }
                          }
                        },
                        1000);
                  } else if (st == BluetoothDevice.BOND_NONE) {
                    l.onLink("Appairage échoué ou refusé", false);
                  }
                }
              });
        }
      };

  // ---------- File GATT ----------
  private void op(Runnable r) {
    ops.add(r);
    if (!opBusy) {
      nextOp();
    }
  }

  private void opDone() {
    opBusy = false;
    nextOp();
  }

  private void nextOp() {
    if (opBusy || ops.isEmpty()) {
      return;
    }
    opBusy = true;
    ops.removeFirst().run();
  }

  // ---------- Requêtes ----------
  /**
   * Pile secondaire : une seule demande de chaque type en file (la demande en double est ignorée).
   */
  public void send(final byte[] frame, final String label) {
    h.post(
        new Runnable() {
          public void run() {
            if (!ready) {
              return;
            }
            q.add(frame, label);
            pump();
          }
        });
  }

  /** Pile prioritaire (connexion). */
  public void sendPrio(final byte[] frame, final String label) {
    h.post(
        new Runnable() {
          public void run() {
            if (!ready) {
              return;
            }
            q.addPrio(frame, label);
            pump();
          }
        });
  }

  /**
   * Guidage : pile prioritaire, la trame la plus récente remplace celle encore en file. keepMs :
   * répétition.
   */
  public void sendNav(final byte[] frame, final long keepMs) {
    h.post(
        new Runnable() {
          public void run() {
            if (!ready) {
              return;
            }
            q.addNav(frame, keepMs);
            pump();
          }
        });
  }

  /** Fin du guidage : la pile secondaire n'attend plus l'échéance du guidage. */
  public void navStopped() {
    h.post(
        new Runnable() {
          public void run() {
            q.navStopped();
            pump();
          }
        });
  }

  public boolean queued(String labelPrefix) {
    return q.queued(labelPrefix);
  }

  private final Runnable nextReq =
      new Runnable() {
        public void run() {
          pump();
        }
      };
  private final Runnable replyTimeout =
      new Runnable() {
        public void run() {
          awaitingReply = false;
          navAwaiting = false;
          // l'écran de navigation (type 31) n'appelle pas forcément de réponse : seules les
          // lectures comptent
          if (!curLabel.startsWith("Navigation") && ++misses >= STUCK_AFTER) {
            misses = 0;
            if (!stuck) {
              stuck = true;
              l.onStuck(true);
            }
            l.onLog(
                I18n.t("Moto muette après ", "Silent bike after ")
                    + STUCK_AFTER
                    + I18n.t(
                        " demandes : reconnexion Bluetooth", " requests: reconnecting Bluetooth"));
            closeGatt();
            retryLater(2000);
            return;
          }
          pump();
        }
      };

  /** Connexion plus réactive pendant le guidage (Android : priorité de connexion BLE). */
  public void setFast(final boolean on) {
    h.post(
        new Runnable() {
          public void run() {
            wantFast = on;
            applyPriority();
          }
        });
  }

  private void applyPriority() {
    if (gatt == null || !ready || appliedFast == wantFast) {
      return;
    }
    boolean ok =
        gatt.requestConnectionPriority(
            wantFast
                ? BluetoothGatt.CONNECTION_PRIORITY_HIGH
                : BluetoothGatt.CONNECTION_PRIORITY_BALANCED);
    if (ok) {
      appliedFast = wantFast;
    }
    l.onLog(
        I18n.t("Priorité Bluetooth ", "Bluetooth priority ")
            + (wantFast
                ? I18n.t("haute (guidage)", "high (guidance)")
                : I18n.t("équilibrée", "balanced"))
            + (ok ? "" : I18n.t(" refusée", " refused")));
  }

  private void pump() {
    if (!ready || awaitingReply || !chunks.isEmpty()) {
      return;
    }
    FrameQueue.Req r = q.next(SystemClock.elapsedRealtime());
    if (r == null) {
      if (!q.isEmpty()) {
        h.removeCallbacks(nextReq);
        h.postDelayed(nextReq, 500);
      } // attente de la répétition du guidage
      return;
    }
    curLabel = r.label;
    curType = r.type;
    int size = Math.max(20, Math.min(attMtu - 3, termMtu > 0 ? termMtu : 20));
    for (int i = 0; i < r.frame.length; i += size) {
      byte[] c = new byte[Math.min(size, r.frame.length - i)];
      System.arraycopy(r.frame, i, c, 0, c.length);
      chunks.add(c);
    }
    awaitingReply = true;
    h.postDelayed(replyTimeout, 2000);
    if (curLabel.startsWith("Navigation")) {
      statNavFrames++;
      statNavBytes += r.frame.length;
      navAwaiting = true;
      navCreditSeen = false;
      h.removeCallbacks(navCreditCheck);
      h.postDelayed(navCreditCheck, NAV_CREDIT_WAIT);
    } else {
      navAwaiting = false;
    }
    pumpChunks();
  }

  private void pumpChunks() {
    while (ready && !chunks.isEmpty() && remoteCredits > 0) {
      remoteCredits--;
      writeChar(TX, chunks.removeFirst(), false);
    }
  }
}
