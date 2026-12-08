package com.zerogen3.relay;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Journaux des charges et des trajets (Java pur, testable), 500 entrées au plus chacun.
 * Trajet : du contact mis (alimentation USB du relais) au contact coupé, moto non branchée au chargeur.
 * Trajet complet : données de la moto reçues dans les 2 min après le début et dans la dernière minute avant la fin.
 * Portée estimée : % actuel × (km ÷ % consommés) des 10 derniers trajets complets d'au moins 5 km et 3 %.
 */
public final class Journal {
    public static final int MAX = 500, RANGE_TRIPS = 10;
    public static final double MIN_KM = 5, MIN_PCT = 3;

    public static final class Charge { public long at; public int from, to, durMin; public boolean exact; }
    public static final class Trip {
        public long start, end; public double km; public int from, to, min; public double tempC = Double.NaN; public boolean ok;
        public int pct() { return from - to; }
        public double kmh() { return min > 0 ? km * 60.0 / min : 0; }
        public boolean usable() { return ok && km >= MIN_KM && pct() >= MIN_PCT; }
    }

    private final Access.Store store;
    public Journal(Access.Store store) { this.store = store; }

    // ---------- Charges ----------
    public synchronized void addCharge(long at, int from, int to, int durMin, boolean exact) {
        add("jr.c", at + "|" + from + "|" + to + "|" + durMin + "|" + (exact ? 1 : 0));
    }
    public synchronized List<Charge> charges() {
        List<Charge> out = new ArrayList<Charge>();
        for (String l : lines("jr.c")) {
            try { String[] p = l.split("\\|"); Charge c = new Charge(); c.at = Long.parseLong(p[0]); c.from = Integer.parseInt(p[1]);
                c.to = Integer.parseInt(p[2]); c.durMin = Integer.parseInt(p[3]); c.exact = "1".equals(p[4]); out.add(c); } catch (Exception ignored) {}
        }
        return out;
    }

    // ---------- Trajets ----------
    private boolean powered, active, have, late;
    private long powerAt, startAt, lastSeen;
    private double startOdo, lastOdo; private int startSoc, lastSoc;
    private double tempSum; private int tempN;

    /** Alimentation USB du relais (contact mis / coupé). */
    public synchronized void power(boolean on, long now) {
        if (on == powered) return;
        powered = on;
        if (on) { powerAt = now; begin(now); }
        else finish(now);
    }
    private void begin(long now) { active = true; have = false; late = false; startAt = now; tempSum = 0; tempN = 0; }

    /** Trame d'état ou Live reçue : branchée au chargeur, %, compteur (km, -1 si inconnu). */
    public synchronized void bike(boolean plugged, int soc, double odoKm, long now) {
        if (!powered) return;
        if (plugged) { if (active) finish(now); active = false; return; }
        if (!active) begin(now);                          // chargeur débranché, contact toujours mis
        if (soc < 0 || soc > 100 || odoKm < 0) return;
        if (!have) { have = true; late = now - startAt > 120000; startOdo = odoKm; startSoc = soc; }
        lastOdo = odoKm; lastSoc = soc; lastSeen = now;
    }
    public synchronized void temp(double c) { if (active && !Double.isNaN(c)) { tempSum += c; tempN++; } }
    public synchronized boolean tripActive() { return active; }

    private void finish(long now) {
        boolean wasActive = active; active = false;
        if (!wasActive || !have) return;
        double km = Math.round((lastOdo - startOdo) * 10) / 10.0;
        if (km < 0.1) return;                             // contact mis sans rouler
        boolean ok = !late && now - lastSeen <= 60000;
        int min = (int) Math.round((now - startAt) / 60000.0);
        String t = tempN > 0 ? String.format(Locale.ROOT, "%.1f", tempSum / tempN) : "";
        add("jr.t", startAt + "|" + now + "|" + String.format(Locale.ROOT, "%.1f", km) + "|" + startSoc + "|" + lastSoc + "|" + min + "|" + t + "|" + (ok ? 1 : 0));
    }
    public synchronized List<Trip> trips() {
        List<Trip> out = new ArrayList<Trip>();
        for (String l : lines("jr.t")) {
            try { String[] p = l.split("\\|", -1); Trip t = new Trip(); t.start = Long.parseLong(p[0]); t.end = Long.parseLong(p[1]);
                t.km = Double.parseDouble(p[2]); t.from = Integer.parseInt(p[3]); t.to = Integer.parseInt(p[4]); t.min = Integer.parseInt(p[5]);
                t.tempC = p[6].length() > 0 ? Double.parseDouble(p[6]) : Double.NaN; t.ok = "1".equals(p[7]); out.add(t); } catch (Exception ignored) {}
        }
        return out;
    }
    /** km par % consommé (10 derniers trajets utilisables), 0 si aucun ; n = nombre de trajets retenus. */
    public synchronized double kmPerPct(int[] n) {
        List<Trip> all = trips(); double km = 0; int pct = 0, k = 0;
        for (int i = all.size() - 1; i >= 0 && k < RANGE_TRIPS; i--) { Trip t = all.get(i); if (t.usable()) { km += t.km; pct += t.pct(); k++; } }
        if (n != null) n[0] = k;
        return pct > 0 ? km / pct : 0;
    }

    public synchronized void clear(String which) { if ("charges".equals(which)) store.put("jr.c", null); else if ("trips".equals(which)) store.put("jr.t", null); }

    // ---------- Stockage : une entrée par ligne ----------
    private List<String> lines(String k) {
        List<String> out = new ArrayList<String>(); String v = store.get(k);
        if (v != null) for (String l : v.split("\n")) if (l.length() > 0) out.add(l);
        return out;
    }
    private void add(String k, String line) {
        List<String> l = lines(k); l.add(line);
        while (l.size() > MAX) l.remove(0);
        StringBuilder sb = new StringBuilder(); for (String s : l) sb.append(s).append('\n');
        store.put(k, sb.toString());
    }
}
