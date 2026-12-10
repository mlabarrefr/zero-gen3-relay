import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.ChargeLog;
import java.util.*;
public class ChargeLogTest {
  static int ok=0, ko=0; static void t(String n, boolean c){ if(c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  public static void main(String[] a){
    final Map<String,String> m = new HashMap<String,String>();
    Access.Store st = new Access.Store(){ public String get(String k){return m.get(k);} public void put(String k,String v){ if(v==null) m.remove(k); else m.put(k,v);} };
    ChargeLog cl = new ChargeLog(st);
    t("rien au départ", cl.last()==null);
    cl.update(false,false,32,1000);                 // garée, 32 %
    cl.update(true,false,32,2000);                  // branchée
    cl.update(true,true,33,3000); cl.update(true,true,60,4000); cl.update(true,true,78,5000);
    t("pas de dernière charge pendant la charge", cl.last()==null);
    cl.update(true,false,78,6000);                  // fin de charge (cible atteinte)
    cl.update(true,false,78,9000);
    cl.update(false,false,78,10000);                // débranchée
    ChargeLog.Last l = cl.last();
    t("charge exacte 32→78 finie à 6000", l!=null && l.exact && l.from==32 && l.to==78 && l.at==6000);
    t("durée 3000→6000 = 3000", l.durMs==3000);
    // pause puis reprise : même charge
    cl.update(false,false,50,20000);
    cl.update(true,true,51,21000); cl.update(true,false,60,22000); cl.update(true,true,61,23000); cl.update(true,false,90,24000); cl.update(false,false,90,30000);
    l = cl.last(); t("pause puis reprise : 50→90 finie à 24000", l.exact && l.from==50 && l.to==90 && l.at==24000);
    t("durée pause exclue : 1000+1000", l.durMs==2000);
    // relais déconnecté pendant une charge
    cl.update(false,false,40,40000); cl.update(false,false,85,50000);
    l = cl.last(); t("charge constatée 40→85", !l.exact && l.from==40 && l.to==85 && l.at==50000 && l.durMs==0);
    // petites variations : pas de charge
    cl.update(false,false,84,60000); cl.update(false,false,86,61000);
    l = cl.last(); t("+2 % ignoré", l.at==50000);
    // relais lancé en pleine charge (aucun % vu avant)
    m.clear(); cl.update(true,true,70,1000); cl.update(false,false,80,2000);
    l = cl.last(); t("début manqué : 70→80, fin = débranchement", l.exact && l.from==70 && l.to==80 && l.at==2000 && l.durMs==1000);
    System.out.println("ChargeLogTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko>0) System.exit(1);
  }
}
