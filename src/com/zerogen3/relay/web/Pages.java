package com.zerogen3.relay.web;

import android.content.res.AssetManager;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.service.Http;
import com.zerogen3.relay.service.HttpsServers;
import com.zerogen3.relay.ui.I18n;

/**
 * Pages servies sans code : page d'installation (HTTP 8080), certificat de l'autorité, page iPhone,
 * service worker et icône.
 */
public final class Pages {
  static final String HTML = "text/html; charset=utf-8";

  private final AssetManager assets;
  private final Tls tls;

  /** Fichiers de l'appli (assets) et certificats du relais. */
  public Pages(AssetManager assets, Tls tls) {
    this.assets = assets;
    this.tls = tls;
  }

  /** Réponse pour une page ou un fichier connu, sinon null. */
  public WebServer.Resp handle(Request r, boolean installHome) {
    String path = r.path;
    if (path.equals("/install") || installHome) {
      return install(r.headers.get("host"));
    }
    if (path.equals("/relais.mobileconfig") || path.equals("/relais-ca.crt")) {
      return certificate(path);
    }
    return file(path);
  }

  /** Page iPhone, service worker, icône ; null sinon. */
  private WebServer.Resp file(String path) {
    if (path.equals("/") || path.equals("/index.html")) {
      return asset("index.html", HTML);
    }
    if (path.equals("/sw.js")) {
      return asset("sw.js", "application/javascript; charset=utf-8"); // mode hors ligne (HTTPS)
    }
    if (path.equals("/icon-180.png")
        || path.equals("/apple-touch-icon.png")
        || path.equals("/apple-touch-icon-precomposed.png")) {
      return asset("icon-180.png", "image/png"); // icône de l'écran d'accueil
    }
    return null;
  }

  private WebServer.Resp certificate(String path) {
    if (tls == null || tls.ca() == null) {
      return WebServer.Resp.json(503, "{\"error\":\"certificat en préparation\"}");
    }
    try {
      if (path.endsWith(".crt")) {
        return new WebServer.Resp(200, "application/x-x509-ca-cert", tls.ca().getEncoded());
      }
      return new WebServer.Resp(
          200, "application/x-apple-aspen-config", tls.mobileconfig().getBytes(Proto.UTF8));
    } catch (Exception e) {
      return WebServer.Resp.json(500, "{\"error\":\"certificat\"}");
    }
  }

  /** Page d'installation : certificat à installer, étapes, lien vers la page HTTPS. */
  private WebServer.Resp install(String host) {
    String h = host == null ? "" : host.replaceAll(":\\d+$", "");
    String https = "https://" + h + ":" + HttpsServers.PORT_TLS + "/";
    String fp = tls == null || tls.ca() == null ? "…" : tls.caFingerprint();
    WebServer.Resp page = asset(I18n.en ? "install-en.html" : "install-fr.html", HTML);
    if (page == null) {
      return null;
    }
    String html =
        new String(page.body, Proto.UTF8).replace("{{FP}}", fp).replace("{{HTTPS}}", https);
    return new WebServer.Resp(200, HTML, html.getBytes(Proto.UTF8));
  }

  private WebServer.Resp asset(String name, String type) {
    try {
      return new WebServer.Resp(200, type, Http.readAll(assets.open(name)));
    } catch (Exception e) {
      return null;
    }
  }
}
