import com.zerogen3.relay.web.WebServer;
import java.io.*;
import java.net.*;
import java.util.Map;

/**
 * Envoi d'un gros fichier au relais (0.9.37) : corps lu au fil de l'eau par la route d'envoi. À
 * lancer avec une petite mémoire (-Xmx48m) : un envoi de 120 Mo gardé en mémoire échouerait.
 */
public class UploadTest {
  static int ok, ko;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }

  public static void main(String[] a) throws Exception {
    final long[] got = {0};
    WebServer.Handler h = new WebServer.Handler() {
      public WebServer.Resp authorize(String m, String p, Map<String, String> hd, InetAddress f, boolean s) {
        return "secret".equals(hd.get("x-token")) ? null : WebServer.Resp.json(401, "{\"error\":\"code\"}");
      }
      public WebServer.Resp upload(String p, InputStream in, long len, Map<String, String> hd) {
        if (!p.equals("/up")) return null;
        try { byte[] b = new byte[65536]; long n = 0; int k; while (n < len && (k = in.read(b, 0, (int) Math.min(b.length, len - n))) > 0) n += k; got[0] = n; }
        catch (IOException e) { return WebServer.Resp.json(500, "{}"); }
        return WebServer.Resp.json(200, "{\"ok\":true}");
      }
      public WebServer.Resp handle(String m, String p, Map<String, String> pr, Map<String, String> hd, InetAddress f, boolean s) {
        return WebServer.Resp.json(200, "{\"x\":\"" + pr.get("x") + "\"}");
      }
      public void served(String p, long a1, long a2) {}
    };
    int port = 18000 + (int) (Math.random() * 1000);
    WebServer ws = new WebServer(port, h); ws.start(); Thread.sleep(300);
    long len = 120L << 20;
    t("envoi de 120 Mo accepté", post(port, "/up", len, "secret") == 200);
    t("120 Mo reçus au fil de l'eau (mémoire max " + (Runtime.getRuntime().maxMemory() >> 20) + " Mo)", got[0] == len);
    got[0] = 0;
    int code = post(port, "/up", 8L << 20, "faux");
    t("sans jeton : refusé avant lecture (" + code + ")", code != 200 && got[0] == 0);
    HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/api/x").openConnection();
    c.setDoOutput(true); c.setRequestMethod("POST"); c.setRequestProperty("X-Token", "secret"); c.getOutputStream().write("x=1".getBytes());
    t("requête ordinaire toujours servie", c.getResponseCode() == 200 && new String(c.getInputStream().readAllBytes()).contains("\"x\":\"1\""));
    ws.stop();
    System.out.println("UploadTest : " + ok + " OK, " + ko + " échec(s)");
    System.exit(ko > 0 ? 1 : 0);
  }

  static int post(int port, String path, long len, String token) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + port + path).openConnection();
    c.setDoOutput(true); c.setRequestMethod("POST"); c.setFixedLengthStreamingMode(len);
    c.setRequestProperty("X-Token", token); c.setRequestProperty("Content-Type", "application/octet-stream");
    try (OutputStream o = c.getOutputStream()) { byte[] b = new byte[65536]; for (long n = 0; n < len; n += b.length) o.write(b, 0, (int) Math.min(b.length, len - n)); }
    catch (IOException e) { /* refus avant lecture : le relais coupe */ }
    try { return c.getResponseCode(); } catch (IOException e) { return -1; } // coupé par le relais
  }
}
