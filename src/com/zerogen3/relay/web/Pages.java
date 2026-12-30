package com.zerogen3.relay.web;

import android.content.res.AssetManager;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.service.Http;
import com.zerogen3.relay.service.HttpsServers;
import java.io.IOException;

/**
 * Pages servies sans code : page d'installation (HTTP 8080), certificat de l'autorité, page iPhone,
 * service worker et icône.
 */
public final class Pages {
  static final String HTML = "text/html; charset=utf-8";

  private final AssetManager assets;
  private final Tls tls;
  private final PageLang lang;

  /** Fichiers livrés avec l'appli. */
  private static final class AppFiles implements PageLang.Source {
    private final AssetManager assets;

    AppFiles(AssetManager assets) {
      this.assets = assets;
    }

    @Override
    public byte[] read(String name) throws IOException {
      return Http.readAll(assets.open(name));
    }
  }

  /** Fichiers de l'appli (assets) et certificats du relais. */
  public Pages(AssetManager assets, Tls tls) {
    this.assets = assets;
    this.tls = tls;
    this.lang = new PageLang(new AppFiles(assets), Lang.known());
  }

  /** Réponse pour une page ou un fichier connu, sinon null. */
  public WebServer.Resp handle(Request r, boolean installHome) {
    String path = r.path;
    if (path.equals("/install") || installHome) {
      return install(r);
    }
    if (path.equals("/relais.mobileconfig") || path.equals("/relais-ca.crt")) {
      return certificate(path);
    }
    return file(r);
  }

  /** Page, service worker, textes d'une langue, icône ; null sinon. */
  private WebServer.Resp file(Request r) {
    String path = r.path;
    if (path.equals("/icon-180.png")
        || path.equals("/apple-touch-icon.png")
        || path.equals("/apple-touch-icon-precomposed.png")) {
      return asset("icon-180.png", "image/png"); // icône de l'écran d'accueil
    }
    try {
      return lang.serve(r, Lang.now());
    } catch (IOException e) {
      return null;
    }
  }

  private WebServer.Resp certificate(String path) {
    if (tls == null || tls.ca() == null) {
      return Json.error(503, "certificateBeingPreparedWord");
    }
    try {
      if (path.endsWith(".crt")) {
        return new WebServer.Resp(200, "application/x-x509-ca-cert", tls.ca().getEncoded());
      }
      return new WebServer.Resp(
          200, "application/x-apple-aspen-config", tls.mobileconfig().getBytes(Proto.UTF8));
    } catch (Exception e) {
      return Json.error(500, "certificate");
    }
  }

  /**
   * Étapes à montrer (0.12.1) : celles du téléphone demandé par le lien de la page, sinon celles du
   * téléphone qui l'ouvre, d'après son navigateur. « android » ou « iphone », jamais autre chose.
   */
  public static String phone(String asked, String agent) {
    if ("android".equals(asked) || "iphone".equals(asked)) {
      return asked;
    }
    return agent != null && agent.contains("Android") ? "android" : "iphone";
  }

  /** Page d'installation : certificat à installer, étapes, lien vers la page HTTPS. */
  private WebServer.Resp install(Request r) {
    String host = r.headers.get("host");
    String h = host == null ? "" : host.replaceAll(":\\d+$", "");
    String https = "https://" + h + ":" + HttpsServers.PORT_TLS + "/";
    String fp = tls == null || tls.ca() == null ? "…" : tls.caFingerprint();
    WebServer.Resp page = asset("install-" + Lang.now() + ".html", HTML);
    if (page == null) {
      return null;
    }
    String html =
        new String(page.body, Proto.UTF8)
            .replace("{{FP}}", fp)
            .replace("{{HTTPS}}", https)
            .replace("{{PHONE}}", phone(r.params.get("phone"), r.headers.get("user-agent")));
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
