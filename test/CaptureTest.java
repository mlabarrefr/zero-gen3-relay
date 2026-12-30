import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.ble.Capture;
import com.zerogen3.relay.ble.Proto;
import java.io.File;
public class CaptureTest {
  public static void main(String[] a) throws Exception {
    File f = new File(System.getProperty("zg.work", "/tmp") + "/cap-test.csv"); f.delete();
    Capture c = new Capture(f); BikeState st = new BikeState(); st.soc = 55; st.charging = true; st.plugged = true; st.chargePowerW = 3300;
    byte[] s = new byte[72]; for (int i = 0; i < 72; i++) s[i] = (byte) i; s[0] = 'V';
    byte[] l = new byte[40]; l[5] = 0x1f;
    c.frame(Proto.T_STATUS, s, st, 8.5, 0); c.frame(Proto.T_STATUS, s, st, 8.5, 5000);   // identique : ignorée
    c.frame(Proto.T_LIVE, l, st, Double.NaN, 6000); s[71] = 99; s[60] = 42; c.frame(Proto.T_STATUS, s, st, 8.5, 7000);
    c.frame(Proto.T_STATUS, s, st, 8.5, 70000);  // 60 s : répétée
    String out = new String(c.csv(), "UTF-8"); System.out.print(out);
    boolean ok = c.lines() == 4 && !out.contains(";0=") && out.contains(";8.5;56=38 71=") && !out.contains("58=") && !out.contains("70=") && out.contains("5=1f") && out.contains("71=63") && out.contains("56=38");
    System.out.println("CaptureTest : " + (ok ? "OK" : "ÉCHEC") + " (" + c.lines() + " lignes, VIN absent)");
    if (!ok) System.exit(1);
  }
}
