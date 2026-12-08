package com.zerogen3.relay;

/**
 * Suivi des charges (Java pur, testable) : à partir des trames d'état de la moto (branchée, en charge, %), mémorise la dernière charge.
 * Charge vue par le relais : heure de fin exacte (dernier arrêt de la charge avant le débranchement).
 * Charge manquée (relais déconnecté) : « constatée » au débranchement suivant grâce à la hausse du % (3 points au moins).
 */
public final class ChargeLog {
    public static final class Last { public long at; public int from, to; public boolean exact; }
    private final Access.Store store;
    public ChargeLog(Access.Store store) { this.store = store; }

    private long num(String k, long d) { try { String v = store.get(k); return v == null ? d : Long.parseLong(v); } catch (Exception e) { return d; } }
    private void put(String k, long v) { String s = Long.toString(v); if (!s.equals(store.get(k))) store.put(k, s); }

    public synchronized void update(boolean plugged, boolean charging, int soc, long now) {
        if (soc < 0 || soc > 100) return;
        boolean active = num("cl.active", 0) == 1;
        long seen = num("cl.seenSoc", -1);
        if (!active && charging) {                                   // début de charge
            active = true;
            put("cl.active", 1); put("cl.from", seen >= 0 && seen < soc ? seen : soc); put("cl.endAt", 0); put("cl.to", soc);
            return;
        }
        if (active) {
            if (charging) { put("cl.endAt", 0); put("cl.to", soc); return; }
            if (plugged) { if (num("cl.endAt", 0) == 0) put("cl.endAt", now); put("cl.to", soc); return; }
            // débranchée : charge terminée
            long end = num("cl.endAt", 0);
            save(end > 0 ? end : now, (int) num("cl.from", soc), (int) Math.max(num("cl.to", soc), soc), true);
            put("cl.active", 0); put("cl.seenSoc", soc);
            return;
        }
        if (!plugged) {
            if (seen >= 0 && soc >= seen + 3) save(now, (int) seen, soc, false);   // charge faite sans le relais
            put("cl.seenSoc", soc);
        }
    }
    private void save(long at, int from, int to, boolean exact) { store.put("cl.last", at + "," + from + "," + to + "," + (exact ? 1 : 0)); }

    public synchronized Last last() {
        String v = store.get("cl.last");
        if (v == null) return null;
        try {
            String[] p = v.split(",");
            Last l = new Last(); l.at = Long.parseLong(p[0]); l.from = Integer.parseInt(p[1]); l.to = Integer.parseInt(p[2]); l.exact = "1".equals(p[3]);
            return l;
        } catch (Exception e) { return null; }
    }
}
