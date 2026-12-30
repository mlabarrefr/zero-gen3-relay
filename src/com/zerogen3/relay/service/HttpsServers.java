package com.zerogen3.relay.service;

import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.web.Tls;
import com.zerogen3.relay.web.WebServer;
import java.io.File;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;

/**
 * Serveurs web du relais : page d'installation sur le port 8080, page et API sur le port 8443 avec
 * l'autorité de certification propre au relais (certificat serveur refait si l'adresse change).
 */
public final class HttpsServers {
  /** Port HTTP (installation du certificat). */
  public static final int PORT = 8080;

  /** Port HTTPS (page et API). */
  public static final int PORT_TLS = 8443;

  static final int FINGERPRINT_SHOWN = 19;

  private final Tls tls;
  private final WebServer.Handler handler;
  private final ExecutorService net;
  private final Logger log;
  private WebServer web;
  private volatile WebServer webTls;
  private volatile String tlsIps = "";

  /** Certificats dans tlsDir ; requêtes traitées par handler. */
  public HttpsServers(File tlsDir, WebServer.Handler handler, ExecutorService net, Logger log) {
    this.tls = new Tls(tlsDir);
    this.handler = handler;
    this.net = net;
    this.log = log;
  }

  /** Autorité et certificat serveur. */
  public Tls tls() {
    return tls;
  }

  /** Démarre le port 8080 puis prépare le HTTPS en arrière-plan. */
  public void start() {
    web = new WebServer(PORT, handler);
    web.start();
    net.execute(
        new Runnable() {
          @Override
          public void run() {
            ensure();
          }
        });
  }

  /** Arrête les deux serveurs. */
  public void stop() {
    web.stop();
    if (webTls != null) {
      webTls.stop();
    }
  }

  /**
   * Interface du réseau mobile, d'après son nom (Qualcomm et Samsung, MediaTek, Unisoc, anciens
   * modems) : son adresse ne sert jamais à joindre le relais (0.12.6).
   */
  public static boolean mobile(String name) {
    return name.matches("(v4-)?(rmnet|ccmni|seth|sipa|pdp|ppp).*");
  }

  /** Adresses IPv4 du téléphone, sans celles du réseau mobile, séparées par des virgules. */
  public static String ips() {
    StringBuilder sb = new StringBuilder();
    try {
      for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
        if (!ni.isUp() || ni.isLoopback() || mobile(ni.getName())) {
          continue;
        }
        for (InetAddress a : Collections.list(ni.getInetAddresses())) {
          if (a instanceof Inet4Address) {
            if (sb.length() > 0) {
              sb.append(", ");
            }
            sb.append(a.getHostAddress());
          }
        }
      }
    } catch (Exception ignored) {
      // pas d'interface lisible : aucune adresse
    }
    return sb.toString();
  }

  /** Adresses du relais (contrôle de l'en-tête Host, adresses du certificat). */
  public static Set<String> ipSet() {
    Set<String> set = new HashSet<String>();
    for (String x : ips().split(",\\s*")) {
      if (x.length() > 0) {
        set.add(x.trim());
      }
    }
    return set;
  }

  /** Toutes les 30 s : adresse changée → certificat vérifié en arrière-plan. */
  public void checkIps() {
    if (!ips().equals(tlsIps)) {
      net.execute(
          new Runnable() {
            @Override
            public void run() {
              ensure();
            }
          });
    }
  }

  /** Vérifie l'autorité et le certificat serveur ; (re)lance le serveur HTTPS si besoin. */
  public synchronized void ensure() {
    String cur = ips();
    try {
      String note = tls.ensure(new ArrayList<String>(ipSet()), System.currentTimeMillis());
      tlsIps = cur;
      if (note.length() > 0 || webTls == null) {
        if (note.length() > 0) {
          log.log(I18n.t("HTTPS : ", "HTTPS: ") + note);
        }
        boolean first = webTls == null;
        restart();
        if (first) {
          log.log(
              I18n.t("HTTPS : page sur le port ", "HTTPS: page on port ")
                  + PORT_TLS
                  + I18n.t(" (autorité ", " (authority ")
                  + tls.caFingerprint().substring(0, FINGERPRINT_SHOWN)
                  + "…)");
        }
      }
    } catch (Throwable e) {
      log.log(I18n.t("HTTPS indisponible : ", "HTTPS unavailable: ") + e);
    }
  }

  /** Nouvelle autorité : à réinstaller sur le téléphone client. */
  public void regenerateCa() {
    net.execute(
        new Runnable() {
          @Override
          public void run() {
            try {
              synchronized (HttpsServers.this) {
                tls.regenerateCa(new ArrayList<String>(ipSet()), System.currentTimeMillis());
              }
              log.log(
                  I18n.t(
                      "HTTPS : nouvelle autorité créée, à réinstaller sur le téléphone client",
                      "HTTPS: new authority created, to be installed again on the client phone"));
              restart();
            } catch (Throwable e) {
              log.log(
                  I18n.t("HTTPS : régénération impossible : ", "HTTPS: could not regenerate: ")
                      + e);
            }
          }
        });
  }

  private synchronized void restart() throws Exception {
    if (webTls != null) {
      webTls.stop();
    }
    webTls = new WebServer(PORT_TLS, handler, tls.sslContext());
    webTls.start();
  }
}
