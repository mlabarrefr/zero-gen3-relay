package com.zerogen3.relay.service;

import android.content.Context;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;

/** Adresse Wi-Fi fixe ou donnée par le réseau (0.12.7), quelle que soit l'adresse choisie. */
public final class WifiAddress {
  private WifiAddress() {}

  /** Android ne le dit pas : à vérifier par l'utilisateur. */
  public static final int UNKNOWN = 0;

  public static final int FIXED = 1;
  public static final int AUTOMATIC = 2;

  /** Origine de l'adresse Wi-Fi actuelle. */
  public static int kind(Context c) {
    WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    DhcpInfo d = w == null ? null : w.getDhcpInfo();
    return d == null ? UNKNOWN : kind(d.ipAddress, d.serverAddress);
  }

  /** Une adresse fixe n'a pas de serveur DHCP ; sans adresse, rien à conclure. */
  public static int kind(int address, int server) {
    if (address == 0) {
      return UNKNOWN;
    }
    return server == 0 ? FIXED : AUTOMATIC;
  }
}
