import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.web.Tls;
import java.io.File;
public class LockTlsTest {
  public static void main(String[] a) throws Exception {
    int ok=0, ko=0;
    String c = Access.lockCode("jeton-de-test-123");
    System.out.println("code Java : " + c);
    if (c != null && c.matches("\\d{6}")) ok++; else ko++;
    if (!c.equals(Access.lockCode("autre-jeton"))) ok++; else ko++;
    // certificat serveur jamais après la fin de l'autorité
    File d = new File(System.getProperty("zg.work", "/tmp") + "/locktls"); for (File f : d.listFiles() == null ? new File[0] : d.listFiles()) f.delete();
    Tls t = new Tls(d); long DAY = 86400000L, t0 = System.currentTimeMillis();
    t.ensure(Tls.list("192.168.1.10"), t0);
    long caEnd = t.ca().getNotAfter().getTime();
    boolean a1 = t.leaf().getNotAfter().getTime() <= caEnd; System.out.println("début : fin certificat <= fin autorité : " + a1);
    t.ensure(Tls.list("192.168.1.11"), caEnd - 100 * DAY);   // nouvelle IP 100 jours avant la fin de l'autorité
    long leafEnd = t.leaf().getNotAfter().getTime();
    boolean a2 = leafEnd <= caEnd; System.out.println("100 j avant la fin : fin certificat = fin autorité : " + a2 + " (écart " + (caEnd - leafEnd) / 1000 + " s)");
    if (a1) ok++; else ko++; if (a2) ok++; else ko++;
    System.out.println("LockTlsTest : " + ok + " OK, " + ko + " échec(s)"); if (ko > 0) System.exit(1);
  }
}
