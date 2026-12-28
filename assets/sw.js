// Zero Gen3 Relay : mode hors ligne (HTTPS uniquement). Garde la page pour l'ouvrir même relais absent.
// La page elle-même : réseau d'abord (version à jour), copie gardée sinon. L'API n'est jamais mise en cache.
const CACHE = 'zgr-page-v0.12.5';
// Tuiles des fonds de carte (0.9.30) : seulement celles affichées, gardées 7 jours, 1 500 au plus (les plus anciennes
// effacées), jamais de préchargement (règles d'usage d'OSM et d'openmaps.fr). Cache distinct, gardé d'une version à l'autre.
const TILES = 'zgr-tiles';
// Tracés des trajets, écrits par la page (0.12.5) : gardés aussi d'une version à l'autre
const TRACES = 'zgr-traces';
const TILE_HOSTS = /^(tile\.openstreetmap\.org|[abc]\.tile\.openstreetmap\.fr|tile\.openmaps\.fr)$/;
const TILE_MAX = 1500;
const TILE_FRESH_MS = 7 * 24 * 3600 * 1000;
const noCors = new Set();   // serveurs sans en-tête CORS : tuiles servies normalement, non gardées
// Écran de chargement envoyé tout de suite, puis la page dans la même réponse (relais, sinon copie gardée)
const PREFIX = "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover\"><meta name=\"apple-mobile-web-app-capable\" content=\"yes\"><meta name=\"apple-mobile-web-app-title\" content=\"Zero Gen3 Relay\"><link rel=\"apple-touch-icon\" href=\"data:image/png;base64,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\"><title>Zero Gen3 Relay</title></head><body><style>@keyframes zgF{0%{stroke-dashoffset:283}60%,100%{stroke-dashoffset:0}}@keyframes zgB{0%,40%{opacity:.25}55%,100%{opacity:1}}.zgSplash{position:fixed;inset:0;z-index:9999;background:#0E1113;display:flex;align-items:center;justify-content:center}@media (prefers-reduced-motion:reduce){.zgSplash *{animation:none!important}}</style><div class=\"zgSplash\" aria-hidden=\"true\"><svg width=\"96\" height=\"96\" viewBox=\"0 0 100 100\"><circle cx=\"50\" cy=\"50\" r=\"45\" fill=\"none\" stroke=\"#2A3238\" stroke-width=\"6\"/><circle cx=\"50\" cy=\"50\" r=\"45\" fill=\"none\" stroke=\"#9BE564\" stroke-width=\"6\" stroke-linecap=\"round\" stroke-dasharray=\"283\" style=\"transform:rotate(-90deg);transform-origin:50px 50px;animation:zgF 1.6s ease-in-out infinite\"/><path d=\"M56 18 38 52h12l-6 30 22-38H54l8-26z\" fill=\"#9BE564\" style=\"animation:zgB 1.6s ease-in-out infinite\"/></svg></div>";
// relais sans réponse et aucune copie : message lisible sur fond sombre, avec un nouvel essai (0.10.6 ; avant : texte clair sur fond blanc)
const NONE = '<style>.zgSplash{display:none}html,body{background:#0E1113;margin:0}</style>'
  + '<div style="color:#E8ECEF;font:16px/1.5 sans-serif;padding:calc(env(safe-area-inset-top) + 32px) 24px 24px">'
  + '<p>Relais hors de portée et page pas encore enregistrée sur ce téléphone (adresse ' + location.host + ').</p>'
  + '<p style="color:#9AA4AB;font-size:14px">Vérifier que le relais est allumé et sur le même partage de connexion, puis réessayer.</p>'
  + '<button onclick="location.reload()" style="margin-top:8px;padding:12px 20px;border:0;border-radius:12px;background:#2A3238;color:#E8ECEF;font:600 16px sans-serif">Réessayer</button></div>';
self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.add(new Request('/', { cache: 'reload' }))).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE && k !== TILES && k !== TRACES).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
async function tileTrim(c) {
  const ks = await c.keys();
  await Promise.all(ks.slice(0, Math.max(0, ks.length - TILE_MAX)).map(k => c.delete(k)));
}
async function tileNet(c, url) {
  const r = await fetch(url, { mode: 'cors', credentials: 'omit' });
  if (!r.ok) {
    throw new Error('http ' + r.status);
  }
  const keep = new Response(await r.blob(), {
    headers: { 'Content-Type': r.headers.get('Content-Type') || 'image/png', 'X-Zg-At': String(Date.now()) },
  });
  await c.put(url, keep.clone());
  tileTrim(c);
  return keep;
}
async function tile(req, host) {
  const c = await caches.open(TILES);
  const hit = await c.match(req.url);
  if (hit && Date.now() - Number(hit.headers.get('X-Zg-At')) < TILE_FRESH_MS) {
    return hit;
  }
  try {
    return await tileNet(c, req.url);
  } catch (err) {
    if (hit) {
      return hit;   // réseau absent ou refus : copie plus ancienne
    }
    const r = await fetch(req);   // échoue aussi si le réseau est absent (tuile grise)
    if (err instanceof TypeError) {
      noCors.add(host);   // réponse sans CORS : ce serveur n'est plus intercepté pendant cette session
    }
    return r;
  }
}
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
  if (e.request.method === 'GET' && TILE_HOSTS.test(u.hostname) && !noCors.has(u.hostname)) {
    e.respondWith(tile(e.request, u.hostname));
    return;
  }
  if (u.origin !== location.origin || e.request.method !== 'GET' || u.pathname.startsWith('/api/')) return;
  if (u.pathname !== '/' && u.pathname !== '/index.html') return;   // seulement la page : icône, certificat, etc. vont toujours au relais
  e.respondWith((async () => {
    const enc = new TextEncoder(), t0 = Date.now(), c = await caches.open(CACHE);
    const body = new ReadableStream({ async start(ctl) {
      ctl.enqueue(enc.encode(PREFIX));
      let html, src;
      try {
        const ac = new AbortController(), t = setTimeout(() => ac.abort(), 4000);
        const r = await fetch(new Request('/', { cache: 'no-store' }), { signal: ac.signal });
        if (!r.ok) throw new Error('http ' + r.status);
        html = await r.text(); clearTimeout(t); src = 'net';
        c.put('/', new Response(html, { headers: { 'Content-Type': 'text/html; charset=utf-8' } }));
      } catch (err) {
        const r = await c.match('/');
        if (r) { html = await r.text(); src = 'cache'; }
        else { html = NONE; src = 'none'; }
      }
      ctl.enqueue(enc.encode(html + '<script>window.ZG_LOAD={src:"' + src + '",ms:' + (Date.now() - t0) + '}</script>'));
      ctl.close();
    } });
    return new Response(body, { headers: { 'Content-Type': 'text/html; charset=utf-8' } });
  })());
});
