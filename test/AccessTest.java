import com.zerogen3.relay.model.Access;
import java.util.*;
public class AccessTest {
  static int ok=0, ko=0; static void t(String n, boolean c){ if(c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  public static void main(String[] a){
    final Map<String,String> m = new HashMap<String,String>();
    Access.Store st = new Access.Store(){ public String get(String k){return m.get(k);} public void put(String k,String v){ if(v==null) m.remove(k); else m.put(k,v);} };
    Access ac = new Access(st); long now = 1_000_000L; String[] out = new String[1];
    t("apptoken créé", ac.appToken()!=null && ac.appToken().length()==48);
    t("sans jeton -> 401 association", ac.check("1.1.1.1", false, null, null, now).code==401 && "association".equals(ac.check("1.1.1.1", false, null, null, now).error));
    t("loopback sans jeton interne -> 401", ac.check("127.0.0.1", true, null, null, now).code==401);
    t("loopback jeton interne -> ok", ac.check("127.0.0.1", true, null, ac.appToken(), now).ok());
    t("jeton interne hors loopback -> refus", !ac.check("1.1.1.2", false, null, ac.appToken(), now).ok());
    // forçage du code
    String ip="10.0.0.9";
    for (int i=1;i<=5;i++) t("échec libre "+i, ac.pair(ip,"0000","4321",now,out).code==401);
    t("6e essai juste après -> 401 puis délai", ac.pair(ip,"0001","4321",now,out).code==401);
    Access.Verdict d = ac.pair(ip,"4321","4321",now,out);
    t("délai actif même avec le bon code", d.code==429 && d.retryMs>0 && d.retryMs<=1000);
    long tt = now; for (int i=7;i<=20;i++){ tt += 61_000; ac.pair(ip,"1111","4321",tt,out); }
    Access.Verdict lk = ac.pair(ip,"4321","4321",tt+61_000,out);
    t("verrou 15 min après 20 échecs", lk.code==429 && "verrou".equals(lk.error) && lk.retryMs > 13*60*1000);
    t("autre IP non bloquée, bon code -> jeton", ac.pair("10.0.0.8","4321","4321",tt,out).ok() && out[0]!=null);
    String tok = out[0];
    t("jeton valide -> ok", ac.check("10.0.0.8", false, tok, null, tt).ok());
    t("jeton valide depuis autre IP -> ok (IP peut changer)", ac.check("10.0.0.7", false, tok, null, tt).ok());
    t("2e association, code juste -> nouveau jeton qui remplace l'ancien", ac.pair("10.0.0.6","4321","4321",tt,out).ok() && !out[0].equals(tok));
    String tok2 = out[0];
    t("ancien jeton refusé après remplacement", !ac.check("10.0.0.8", false, tok, null, tt).ok());
    t("nouveau jeton admis", ac.check("10.0.0.6", false, tok2, null, tt).ok());
    t("2e association, code faux -> 401", ac.pair("10.0.0.6","9999","4321",tt,out).code==401);
    t("iPhone du partage (172.20.10.1) sans jeton -> ok", ac.check("172.20.10.1", false, null, null, true, tt).ok());
    t("présence notée (verrou de l'appli relais)", ac.lastSeen() == tt);
    t("172.20.10.1 sans jeton, relais hors partage -> 401", !ac.check("172.20.10.1", false, null, null, false, tt).ok());
    t("autre appareil du partage (172.20.10.5) sans jeton -> 401", !ac.check("172.20.10.5", false, null, null, true, tt).ok());
    t("iPhone du partage avec un vieux jeton -> ok", ac.check("172.20.10.1", false, tok, null, true, tt).ok());
    tok = tok2;
    t("faux jeton -> 401 jeton", "jeton".equals(ac.check("10.0.0.5", false, "abc", null, tt).error));
    String code = ac.lockCode();
    t("code d'accès : 6 chiffres", code != null && code.matches("[0-9]{6}"));
    t("code gardé, distinct du calcul sur le dernier jeton", code.equals(new Access(st).lockCode()) && !code.equals(Access.lockCode(tok)));
    ac.pair("10.0.0.7","4321","4321",tt,out); tok = out[0];
    t("nouvelle association : même code", code.equals(ac.lockCode()));
    ac.unpair();
    t("après dissociation : plus de code", ac.lockCode() == null && m.get("lockCode") == null);
    { Map<String,String> old = new HashMap<String,String>(); old.put("devToken", "ancien-jeton");   // relais associé avant la 0.11.17
      final Map<String,String> o = old; Access.Store os = new Access.Store(){ public String get(String k){return o.get(k);} public void put(String k,String v){ if(v==null) o.remove(k); else o.put(k,v);} };
      Access oa = new Access(os); t("mise à jour : code actuel conservé", Access.lockCode("ancien-jeton").equals(oa.lockCode()));
      oa.pair("10.0.0.6","4321","4321",tt,out); t("mise à jour puis association : toujours le même", Access.lockCode("ancien-jeton").equals(oa.lockCode()));
      oa.unpair(); oa.pair("10.0.0.6","4321","4321",tt,out); t("dissocié puis associé : nouveau code", oa.lockCode() != null && !Access.lockCode("ancien-jeton").equals(oa.lockCode())); }
    t("après dissociation : ancien jeton refusé", !ac.check("10.0.0.8", false, tok, null, tt).ok());
    t("après dissociation : nouvelle association possible", ac.pair("10.0.0.6","4321","4321",tt,out).ok() && !out[0].equals(tok));
    Set<String> ips = new HashSet<String>(Arrays.asList("172.20.10.14"));
    t("Host IP relais", Access.hostOk("172.20.10.14:8080", ips));
    t("Host localhost", Access.hostOk("localhost:8080", ips) && Access.hostOk("127.0.0.1:8080", ips));
    t("Host domaine étranger refusé", !Access.hostOk("evil.example.com:8080", ips));
    t("Host absent refusé", !Access.hostOk(null, ips));
    System.out.println(ok + " OK, " + ko + " échecs");
  }}
