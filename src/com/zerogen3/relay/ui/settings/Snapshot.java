package com.zerogen3.relay.ui.settings;

import com.zerogen3.relay.model.BikeState;

/** État lu en une fois sous le verrou, pour mettre à jour les cartes. */
final class Snapshot {
  String ips;
  boolean connected;
  boolean released;
  boolean nav;
  boolean stuck;
  int soc;
  String link;
  String mode;
  String navNext;
  String navShown;
  int navDist;
  int phoneBatt;
  String firstIp = "";

  static Snapshot read(BikeState st, String mode) {
    Snapshot s = new Snapshot();
    synchronized (st) {
      s.stuck = st.bikeStuck;
      s.ips = st.relayIps;
      s.connected = st.connected;
      s.released = st.released;
      s.soc = st.soc;
      s.link = st.link;
      s.mode = mode;
      s.nav = st.navActive;
      s.navNext = st.navNext;
      s.navDist = st.navDistM;
      s.navShown = st.navShown;
      s.phoneBatt = st.phoneBatt;
    }
    for (String ip : s.ips.split(",\\s*")) {
      if (ip.length() > 0) {
        s.firstIp = ip;
        break;
      }
    }
    return s;
  }
}
