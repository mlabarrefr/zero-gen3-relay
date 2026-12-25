import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.model.FaultCodes;

/** 0.11.12 : codes défaut (trame 12) : demande vide, réponse aucune, plusieurs codes, illisible. */
public class FaultCodesTest {
  static int ok = 0, ko = 0;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  static byte[] b(int... v) { byte[] r = new byte[v.length]; for (int i = 0; i < v.length; i++) r[i] = (byte) v[i]; return r; }

  public static void main(String[] a) {
    byte[] f = Proto.request(Proto.T_FAULTS);
    t("demande : trame 12 sans corps", Proto.T_FAULTS == 12 && f.length == 20 && f[8] == 12 && f[4] == 0);
    t("aucun code", "".equals(FaultCodes.parse(b(0, 0, 0, 0))));
    t("deux codes", "25,41".equals(FaultCodes.parse(b(2, 0, 0, 0, 25, 0, 41, 0))));
    t("bourrage final ignoré", "25".equals(FaultCodes.parse(b(1, 0, 0, 0, 25, 0, 0, 0))));
    t("code 0 ignoré", "41".equals(FaultCodes.parse(b(2, 0, 0, 0, 0, 0, 41, 0))));
    t("code sur 2 octets", "300".equals(FaultCodes.parse(b(1, 0, 0, 0, 0x2C, 1))));
    t("réponse trop courte", FaultCodes.parse(b(1, 0)) == null && FaultCodes.parse() == null);
    t("nombre annoncé plus grand que la réponse", FaultCodes.parse(b(3, 0, 0, 0, 25, 0)) == null);
    t("plus de 256 codes : refusé", FaultCodes.parse(b(1, 1, 0, 0)) == null && FaultCodes.parse(b(0, 0, 1, 0)) == null);
    System.out.println("FaultCodesTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
