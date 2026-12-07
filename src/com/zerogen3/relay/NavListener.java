package com.zerogen3.relay;

import android.app.Notification;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Lit les notifications de guidage de Google Maps et transmet la manœuvre au service relais.
 * Même méthode que ZeroNavBridge (Belkaar, MIT) : titre, sous-titre et empreinte de l'icône.
 */
public class NavListener extends NotificationListenerService {
    static final String MAPS = "com.google.android.apps.maps";
    static final String WAZE = "com.waze";
    private MapsDecoder decoder;
    /** Instance connectée (pour « Quitter la navigation » à distance). */
    static volatile NavListener instance;
    /** Clé de la notification de guidage en cours (Maps publie aussi d'autres notifications, ex. téléchargement de cartes). */
    private volatile String navKey;

    @Override public void onListenerConnected() { instance = this; }
    /* API 24+ */ public void onListenerDisconnected() { if (instance == this) instance = null; }
    @Override public void onDestroy() { if (instance == this) instance = null; super.onDestroy(); }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        try { decoder = new MapsDecoder(getAssets().open("mapsimagemapping.dat")); } catch (Exception e) { decoder = null; }
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        RelayService svc = RelayService.instance;
        if (svc == null) return;
        if (WAZE.equals(sbn.getPackageName())) { svc.inspectWaze(sbn); return; }   // inspection seulement (v0.2)
        if (!MAPS.equals(sbn.getPackageName())) return;
        try {
            Bundle x = sbn.getNotification().extras;
            CharSequence title = x.getCharSequence("android.title");
            CharSequence sub = x.getCharSequence("android.subText");
            CharSequence text = x.getCharSequence("android.text");
            String ti = title == null ? null : title.toString(), su = sub == null ? null : sub.toString(), te = text == null ? null : text.toString();
            MapsDecoder.Result r = MapsDecoder.parse(ti, su, te);
            String how = "";
            if (r == null && ti == null) {                 // mise en page personnalisée : lecture de secours dans ses textes
                List<String> tx = viewTexts(sbn.getNotification());
                r = MapsDecoder.fromTexts(tx);
                how = r != null ? " (mise en page personnalisée)" : "";
                if (r == null) { svc.noteMapsNotif(false, tx.isEmpty() ? "pas de titre, pas de texte lisible" : "pas de titre ; " + tx.size() + " textes dans la mise en page, format non reconnu"); return; }
            }
            svc.noteMapsNotif(r != null, r != null ? how : MapsDecoder.why(ti, su, te));
            if (r == null) return;
            if (decoder != null) {
                int[] alpha = iconAlpha(x.get("android.largeIcon"));
                if (alpha != null) r.maneuver = decoder.maneuverFor(MapsDecoder.Print.fromAlpha(alpha));
            }
            navKey = sbn.getKey();
            svc.onNavUpdate(r);
        } catch (Exception e) {
            svc.log("Notification Maps illisible : " + e);
        }
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null || !MAPS.equals(sbn.getPackageName())) return;
        boolean nav = sbn.getKey().equals(navKey) || quitAction(sbn.getNotification()) != null;
        if (!nav) return;                       // autre notification Maps (téléchargement…) : le guidage continue
        navKey = null;
        if (RelayService.instance != null) RelayService.instance.onNavEnded();
    }

    /** Bouton « Quitter la navigation » / « Exit navigation » de la notification de guidage, ou null. */
    static Notification.Action quitAction(Notification n) {
        if (n == null || n.actions == null) return null;
        for (Notification.Action a : n.actions) {
            String t = a.title == null ? "" : a.title.toString().toLowerCase(java.util.Locale.ROOT);
            if (t.contains("quitter") || t.contains("exit") || t.contains("arrêter") || t.contains("stop")) return a;
        }
        return null;
    }

    /** Notification de guidage Maps actuellement affichée (repérée par son bouton « Quitter »), ou null. */
    StatusBarNotification mapsNav() {
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all == null) return null;
            for (StatusBarNotification n : all)
                if (MAPS.equals(n.getPackageName()) && (n.getKey().equals(navKey) || quitAction(n.getNotification()) != null)) return n;
            // guidage jamais lu (format inconnu) : une notification Maps permanente est probablement celle du guidage
            for (StatusBarNotification n : all)
                if (MAPS.equals(n.getPackageName()) && n.isOngoing()) return n;
        } catch (Exception ignored) {}
        return null;
    }

    /** Appuie sur « Quitter la navigation ». Résultat : "clicked", "no_notif", "no_button" ou "error:…". */
    String quitMaps() {
        StatusBarNotification n = mapsNav();
        if (n == null) return "no_notif";
        Notification.Action a = quitAction(n.getNotification());
        if (a != null && a.actionIntent != null) {
            try { a.actionIntent.send(); return "clicked"; } catch (Exception e) { return "error:" + e.getMessage(); }
        }
        // secours : bouton « Quitter » dessiné dans la mise en page personnalisée (appui simulé sur une copie de la vue)
        final Notification nn = n.getNotification();
        final String[] res = {"no_button"};
        onMain(new Runnable() { public void run() {
            for (RemoteViews rv : layouts(nn)) {
                View v = inflate(rv); if (v == null) continue;
                View b = findQuit(v);
                if (b != null) { try { res[0] = b.performClick() ? "clicked_view" : "no_click_handler"; } catch (Exception e) { res[0] = "error:" + e.getMessage(); } return; }
            }
        } });
        return res[0];
    }

    // ---------- Mise en page personnalisée (RemoteViews) ----------
    @SuppressWarnings("deprecation")
    private static List<RemoteViews> layouts(Notification n) {
        List<RemoteViews> l = new ArrayList<RemoteViews>();
        if (n.bigContentView != null) l.add(n.bigContentView);
        if (n.contentView != null) l.add(n.contentView);
        if (Build.VERSION.SDK_INT >= 21 && n.headsUpContentView != null) l.add(n.headsUpContentView);
        return l;
    }
    private View inflate(RemoteViews rv) {
        try { return rv.apply(this, new FrameLayout(this)); } catch (Throwable e) { return null; }
    }
    private static void collect(View v, List<String> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) { CharSequence t = ((TextView) v).getText(); if (t != null && t.toString().trim().length() > 0) out.add(t.toString().trim()); }
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out); }
    }
    private static View findQuit(View v) {
        CharSequence t = v instanceof TextView ? ((TextView) v).getText() : null, d = v.getContentDescription();
        String s = ((t == null ? "" : t) + " " + (d == null ? "" : d)).toLowerCase(java.util.Locale.ROOT);
        if (s.contains("quitter") || s.contains("exit")) {
            View c = v;   // l'action est souvent posée sur un parent cliquable
            while (c != null && !c.isClickable() && c.getParent() instanceof View) c = (View) c.getParent();
            return c != null && c.isClickable() ? c : v;
        }
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) { View f = findQuit(g.getChildAt(i)); if (f != null) return f; } }
        return null;
    }
    /** Textes visibles de la mise en page personnalisée (grande vue d'abord), dans l'ordre d'affichage. */
    List<String> viewTexts(final Notification n) {
        final List<String> out = new ArrayList<String>();
        onMain(new Runnable() { public void run() {
            for (RemoteViews rv : layouts(n)) { View v = inflate(rv); if (v != null) { collect(v, out); if (!out.isEmpty()) return; } }
        } });
        return out;
    }
    private void onMain(final Runnable r) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) { r.run(); return; }
        final CountDownLatch done = new CountDownLatch(1);
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() { public void run() { try { r.run(); } finally { done.countDown(); } } });
        try { done.await(3, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
    }

    /** Diagnostic : tout le contenu des notifications Maps actives, pour le journal. */
    List<String> capture() {
        List<String> out = new ArrayList<String>();
        StatusBarNotification[] all;
        try { all = getActiveNotifications(); } catch (Exception e) { out.add("Lecture impossible : " + e); return out; }
        int k = 0;
        for (StatusBarNotification sb : all == null ? new StatusBarNotification[0] : all) {
            if (!MAPS.equals(sb.getPackageName())) continue;
            Notification n = sb.getNotification(); k++;
            out.add("— Notification Maps " + k + (sb.getKey().equals(navKey) ? " (guidage repéré)" : "") + " · en cours=" + sb.isOngoing());
            Bundle x = n.extras;
            if (x != null) for (String key : x.keySet()) {
                Object v = x.get(key);
                String sv = v == null ? "null" : (v instanceof CharSequence || v instanceof Number || v instanceof Boolean) ? v.toString() : v.getClass().getSimpleName();
                if (sv.length() > 120) sv = sv.substring(0, 120) + "…";
                out.add("  extra " + key + " = " + sv.replace('\n', '/'));
            }
            out.add("  boutons standard : " + (n.actions == null ? 0 : n.actions.length));
            if (n.actions != null) for (Notification.Action a : n.actions) out.add("    · " + a.title);
            @SuppressWarnings("deprecation") boolean big = n.bigContentView != null, small = n.contentView != null;
            out.add("  mise en page personnalisée : grande=" + big + ", normale=" + small);
            for (String t : viewTexts(n)) out.add("    texte : " + t);
        }
        if (k == 0) out.add("Aucune notification Google Maps affichée");
        return out;
    }

    /** Icône de la notification -> 32x32 valeurs d'opacité (comme drawable.toBitmap(32, 32) dans ZeroNavBridge). */
    private int[] iconAlpha(Object o) {
        Bitmap b = null;
        if (o instanceof Bitmap) b = (Bitmap) o;
        else if (Build.VERSION.SDK_INT >= 23 && o instanceof Icon) {
            Drawable d = ((Icon) o).loadDrawable(this);
            if (d instanceof BitmapDrawable) b = ((BitmapDrawable) d).getBitmap();
            else if (d != null) {
                b = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(b); d.setBounds(0, 0, 32, 32); d.draw(c);
            }
        }
        if (b == null) return null;
        Bitmap s = (b.getWidth() == 32 && b.getHeight() == 32) ? b : Bitmap.createScaledBitmap(b, 32, 32, true);
        int[] a = new int[32 * 32];
        for (int y = 0; y < 32; y++) for (int xx = 0; xx < 32; xx++) a[y * 32 + xx] = Color.alpha(s.getPixel(xx, y));
        return a;
    }
}
