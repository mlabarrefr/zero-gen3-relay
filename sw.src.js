// Zero Gen3 Relay : mode hors ligne (HTTPS uniquement). Garde la page pour l'ouvrir même relais absent.
// La page elle-même : réseau d'abord (version à jour), copie gardée sinon. L'API n'est jamais mise en cache.
const CACHE = 'zgr-page-v__PAGE_VER__';
// Tuiles des fonds de carte (0.9.30) : seulement celles affichées, gardées 7 jours, 1 500 au plus (les plus anciennes
// effacées), jamais de préchargement (règles d'usage d'OSM et d'openmaps.fr). Cache distinct, gardé d'une version à l'autre.
const TILES = 'zgr-tiles';
const TILE_HOSTS = /^(tile\.openstreetmap\.org|[abc]\.tile\.openstreetmap\.fr|tile\.openmaps\.fr)$/;
const TILE_MAX = 1500;
const TILE_FRESH_MS = 7 * 24 * 3600 * 1000;
const noCors = new Set();   // serveurs sans en-tête CORS : tuiles servies normalement, non gardées
// Écran de chargement envoyé tout de suite, puis la page dans la même réponse (relais, sinon copie gardée)
const PREFIX = __PREFIX__;
self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.add(new Request('/', { cache: 'reload' }))).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE && k !== TILES).map(k => caches.delete(k)))).then(() => self.clients.claim()));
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
        else { html = '<p style="color:#E8ECEF;font:16px sans-serif;padding:24px">Relais hors de portée et page pas encore enregistrée sur ce téléphone.</p><style>.zgSplash{display:none}</style>'; src = 'none'; }
      }
      ctl.enqueue(enc.encode(html + '<script>window.ZG_LOAD={src:"' + src + '",ms:' + (Date.now() - t0) + '}</script>'));
      ctl.close();
    } });
    return new Response(body, { headers: { 'Content-Type': 'text/html; charset=utf-8' } });
  })());
});
