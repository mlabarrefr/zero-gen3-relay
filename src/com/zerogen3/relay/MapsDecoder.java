package com.zerogen3.relay;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Décodage des notifications de guidage Google Maps.
 * Portage Java de ZeroNavBridge (Belkaar, licence MIT) : NavNotificationListener.kt, MapsIconMatcher.kt, MatchableImage.kt.
 * Partie Java pure ; l'extraction des pixels de l'icône est faite côté Android (NavListener).
 */
public final class MapsDecoder {

    public static final class Result {
        public int maneuver = 1;          // Tout droit par défaut, comme ZeroNavBridge
        public int distM;
        public String next = "";
        public int etaMin;
        public int destM;
    }

    /** Titre : « 250 m · Avenue X » ; sous-titre : « 18 min · 12 km · … ». Retourne null si inexploitable. */
    public static Result parse(String title, String subText, String text) {
        if (title == null) return null;
        Result r = new Result();
        String[] t = title.split(" · ");
        try { r.distM = distance(t[0]); } catch (Exception e) { return null; }
        if (t.length >= 2) r.next = t[1];
        if (subText != null) {
            String[] s = subText.split(" · ");
            r.etaMin = minutes(s[0]);
            if (s.length >= 2) { try { r.destM = distance(s[1]); } catch (Exception ignored) {} }
        }
        if (r.next.length() == 0 && text != null) r.next = text;
        if (r.next.length() == 0) return null;
        // ZeroNavBridge ignore « 0 m » ; Maps l'affiche tant que le téléphone ne bouge pas (vu sur Galaxy J5) :
        // on l'accepte si la ligne « 22 min · 19 km » est lisible, pour détecter le guidage dès l'arrêt
        if (r.distM == 0 && r.etaMin <= 0 && r.destM <= 0) return null;
        return r;
    }

    private static final java.util.regex.Pattern DIST = java.util.regex.Pattern.compile("^\\d+([.,]\\d+)?\\s?(m|km|mi|ft)$", java.util.regex.Pattern.CASE_INSENSITIVE);

    /**
     * Lecture de secours quand la notification n'a pas de titre standard (mise en page personnalisée, vu sur Galaxy J5 / Android 7) :
     * textes de la mise en page dans l'ordre d'affichage. Distance = premier texte « 250 m » / « 1,2 km » ; rue = texte suivant
     * qui n'est ni une durée ni un bouton ; ligne « 22 min · 19 km » = premier texte contenant « min » et « · ».
     */
    public static Result fromTexts(java.util.List<String> texts) {
        if (texts == null) return null;
        int di = -1; String street = null, sub = null;
        for (int i = 0; i < texts.size(); i++) {
            String t = texts.get(i) == null ? "" : texts.get(i).trim();
            if (t.length() == 0) continue;
            if (di < 0 && DIST.matcher(t).matches()) { di = i; continue; }
            if (sub == null && t.contains(" · ") && t.toLowerCase(Locale.ROOT).matches(".*\\d+\\s?(min|h).*")) { sub = t; continue; }
            if (di >= 0 && street == null && !isButton(t)) street = t;
        }
        if (di < 0 || street == null) return null;
        return parse(texts.get(di).trim() + " · " + street, sub, null);
    }
    static boolean isButton(String t) {
        String l = t.toLowerCase(Locale.ROOT);
        return l.contains("quitter") || l.contains("exit") || l.equals("puis") || l.equals("then") || l.startsWith("arrivée") || l.startsWith("arrival");
    }

    /** Raison pour laquelle parse() a rendu null (pour le journal, sans contenu des rues). */
    public static String why(String title, String subText, String text) {
        if (title == null) return "pas de titre";
        try { distance(title.split(" · ")[0]); } catch (Exception e) { return "distance illisible dans le titre"; }
        Result r = new Result();
        String[] t = title.split(" · ");
        if (t.length >= 2) r.next = t[1];
        if (r.next.length() == 0 && text != null) r.next = text;
        if (r.next.length() == 0) return "pas de rue";
        return "distance 0 sans durée lisible";
    }

    public static int distance(String s) {
        String[] p = s.trim().split("\\s+");
        float d = Float.parseFloat(p[0].replace(',', '.').replace(' ', ' ').trim());
        String u = p.length > 1 ? p[1].toLowerCase(Locale.ROOT) : "m";
        if (u.equals("km")) d *= 1000; else if (u.equals("mi")) d *= 1609.34f; else if (u.equals("ft")) d *= 0.3048f;
        return (int) d;
    }

    /** « 18 min », « 1 h 30 min », « 1,5 h »… (heures absolues non gérées : retourne ce qui est lisible). */
    public static int minutes(String s) {
        String[] tok = s.trim().toLowerCase(Locale.ENGLISH).split("[\\s·,; ]+");
        int res = 0;
        for (int i = 0; i < tok.length; i++) {
            float v;
            try { v = Float.parseFloat(tok[i].replace(',', '.')); } catch (NumberFormatException e) { continue; }
            String u = i + 1 < tok.length ? tok[i + 1] : "";
            if (u.equals("h") || u.equals("hr") || u.equals("hrs") || u.startsWith("heure")) res += (int) (v * 60);
            else if (u.startsWith("min") || u.equals("m")) res += (int) v;
            else if (u.startsWith("s")) res += (int) (v / 60);
            else if (u.equals("d") || u.startsWith("j") || u.startsWith("day")) res += (int) (v * 1440);
            else res += (int) v;
            i++;
        }
        return res;
    }

    // ---------- Reconnaissance du pictogramme (empreinte 32x32 de l'icône) ----------
    static final int DIM = 32;

    public static final class Print {
        final int[] data; final float lum;
        Print(int[] d, float l) { data = d; lum = l; }

        /** alphas : 32x32 valeurs d'opacité 0..255, ligne par ligne. */
        public static Print fromAlpha(int[] alphas) {
            int[] d = new int[DIM]; float lum = 0;
            for (int line = 0; line < DIM; line++) {
                int cur = 0;
                for (int bit = 0; bit < DIM; bit++) {
                    int a = alphas[line * DIM + bit];
                    if (a > 0) { cur |= 1; lum += a / 255f; }
                    cur = Integer.rotateLeft(cur, 1);
                }
                d[line] = cur;
            }
            return new Print(d, lum / (DIM * DIM));
        }

        static Print parse(String s) {
            String[] parts = s.split("\\|");
            String[] nums = parts[0].split(",");
            int[] d = new int[nums.length];
            for (int i = 0; i < nums.length; i++) d[i] = Integer.parseInt(nums[i].trim());
            float l = parts.length == 2 ? Float.parseFloat(parts[1].replace("f", "")) : 0f;
            return new Print(d, l);
        }

        float match(Print o) {
            if (data.length != o.data.length) return 0f;
            int px = DIM * DIM;
            for (int i = 0; i < data.length; i++) px -= Integer.bitCount(data[i] ^ o.data[i]);
            return px / (float) (DIM * DIM) - Math.abs(lum - o.lum);
        }
    }

    private final List<Print> prints = new ArrayList<Print>();
    private final List<Integer> maneuvers = new ArrayList<Integer>();

    /** Charge la table d'empreintes de ZeroNavBridge (mapsimagemapping.dat : « empreinte;manœuvre » par ligne). */
    public MapsDecoder(InputStream table) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(table, "UTF-8"));
        String line;
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (line.length() == 0) continue;
            int sep = line.lastIndexOf(';');
            prints.add(Print.parse(line.substring(0, sep)));
            maneuvers.add(Integer.parseInt(line.substring(sep + 1).trim()));
        }
        r.close();
    }

    public int size() { return prints.size(); }

    public int maneuverFor(Print p) {
        float best = 0f; int m = 0;
        for (int i = 0; i < prints.size(); i++) {
            float v = p.match(prints.get(i));
            if (v > best) { best = v; m = maneuvers.get(i); }
        }
        return m;
    }

    /** Pour les tests : empreinte n°i de la table. */
    public Print printAt(int i) { return prints.get(i); }
    public int maneuverAt(int i) { return maneuvers.get(i); }
}
