// Zero Gen3 Relay : mode hors ligne (HTTPS uniquement). Garde la page pour l'ouvrir même relais absent.
// La page elle-même : réseau d'abord (version à jour), copie gardée sinon. L'API n'est jamais mise en cache.
const CACHE = 'zgr-page-v__PAGE_VER__';
// Écran de chargement envoyé tout de suite, puis la page dans la même réponse (relais, sinon copie gardée)
const PREFIX = __PREFIX__;
self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.add(new Request('/', { cache: 'reload' }))).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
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
