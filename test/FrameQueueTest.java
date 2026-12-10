import com.zerogen3.relay.ble.FrameQueue;
import com.zerogen3.relay.ble.Proto;
public class FrameQueueTest {
  static int ok=0, ko=0; static void t(String n, boolean c){ if(c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  static byte[] f(int type){ return Proto.request(type); }
  public static void main(String[] a){
    // 1. connexion : État prioritaire d'abord, puis secondaires dans l'ordre, doublons ignorés
    FrameQueue q = new FrameQueue();
    q.add(f(22),"LiveData"); q.add(f(18),"ModeConfig"); q.add(f(18),"ModeConfig"); q.addPrio(f(3),"Status");
    t("État en premier", q.next(0).label.equals("Status"));
    t("puis Live", q.next(0).label.equals("LiveData")); t("puis Modes", q.next(0).label.equals("ModeConfig")); t("doublon ignoré", q.next(0)==null);
    // 2. guidage : seule la plus récente reste en file
    q = new FrameQueue(); q.addNav(new byte[]{1,0,0,0,0,0,0,0,31,0}, 8000); q.addNav(new byte[]{2,0,0,0,0,0,0,0,31,0}, 8000);
    FrameQueue.Req r = q.next(0); t("guidage le plus récent", r.frame[0]==2 && q.next(0)==null);
    // 3. alternance : après une trame de guidage, une secondaire passe avant le guidage suivant
    q = new FrameQueue(); q.addNav(f(31), 8000); q.add(f(3),"Status"); q.add(f(22),"LiveData");
    t("guidage d'abord", q.next(0).label.equals("Navigation"));
    q.addNav(f(31), 8000);
    t("puis une secondaire", q.next(500).label.equals("Status"));
    t("puis le guidage", q.next(600).label.equals("Navigation"));
    // 4. garde : pas de secondaire à moins de 2,5 s de la répétition
    q = new FrameQueue(); q.addNav(f(31), 8000); q.next(0); q.add(f(3),"Status");
    t("secondaire refusée à 6 s (reste 2 s)", q.next(6000)==null);
    t("secondaire acceptée à 5 s (reste 3 s)", q.next(5000)!=null);
    q.add(f(22),"LiveData"); q.navStopped(); t("fin du guidage : plus de garde", q.next(7000)!=null);
    // 5. simulation 10 min : manœuvres toutes les 1 à 4 s, État/Live toutes les 5 s, liaison : 2 s par trame de guidage (sans réponse), 0,1 s par demande
    q = new FrameQueue(); long now=0, busyUntil=0, lastNavSent=-1, maxGap=0, lastQueuedNav=-1; int sec=0, secStartedInGuard=0; java.util.Random rnd=new java.util.Random(1);
    long nextChange=0, nextPoll=0;
    while (now < 600000) {
      if (now >= nextChange) { q.addNav(f(31), 8000); lastQueuedNav=now; nextChange = now + 1000 + rnd.nextInt(3000); }
      if (lastNavSent>=0 && now - lastNavSent >= 8000 && !q.queued("Navigation")) q.addNav(f(31), 8000);   // répétition
      if (now >= nextPoll) { q.add(f(3),"Status"); q.add(f(22),"LiveData"); nextPoll = now + 5000; }
      if (now >= busyUntil) {
        FrameQueue.Req x = q.next(now);
        if (x != null) {
          if (x.label.equals("Navigation")) { if (lastNavSent>=0) maxGap=Math.max(maxGap, now-lastNavSent); lastNavSent=now; busyUntil=now+2000; }
          else { sec++; if (lastNavSent>=0 && lastNavSent+8000-now < 2500) secStartedInGuard++; busyUntil=now+100; }
        }
      }
      now += 100;
    }
    System.out.println("simulation : écart max entre deux trames de guidage = " + maxGap + " ms ; demandes secondaires servies = " + sec);
    t("guidage toujours sous 15 s", maxGap < 15000);
    t("secondaires servies", sec > 100);
    t("aucune secondaire dans la garde", secStartedInGuard==0);
    System.out.println("FrameQueueTest : " + ok + " OK, " + ko + " échec(s)"); if (ko>0) System.exit(1);
  }
}
