import com.zerogen3.relay.service.HttpsServers;

/** Adresse du réseau mobile ignorée (0.12.6) : nom de l'interface. */
public class IpsTest {
  public static void main(String[] a) {
    int bad = 0;
    for (String n : new String[] {"rmnet0", "rmnet_data0", "v4-rmnet_data2", "ccmni1", "seth_lte0", "sipa_eth0", "pdp0", "ppp0"}) {
      boolean k = HttpsServers.mobile(n);
      System.out.println((k ? "OK " : "KO ") + "réseau mobile : " + n);
      if (!k) bad++;
    }
    for (String n : new String[] {"wlan0", "swlan0", "ap0", "eth0", "rndis0", "usb0", "lo"}) {
      boolean k = !HttpsServers.mobile(n);
      System.out.println((k ? "OK " : "KO ") + "adresse gardée : " + n);
      if (!k) bad++;
    }
    System.out.println(bad + " ÉCHEC");
  }
}
