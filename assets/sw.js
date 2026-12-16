// Zero Gen3 Relay : mode hors ligne (HTTPS uniquement). Garde la page pour l'ouvrir même relais absent.
// La page elle-même : réseau d'abord (version à jour), copie gardée sinon. L'API n'est jamais mise en cache.
const CACHE = 'zgr-page-v0.11.0';
// Tuiles des fonds de carte (0.9.30) : seulement celles affichées, gardées 7 jours, 1 500 au plus (les plus anciennes
// effacées), jamais de préchargement (règles d'usage d'OSM et d'openmaps.fr). Cache distinct, gardé d'une version à l'autre.
const TILES = 'zgr-tiles';
const TILE_HOSTS = /^(tile\.openstreetmap\.org|[abc]\.tile\.openstreetmap\.fr|tile\.openmaps\.fr)$/;
const TILE_MAX = 1500;
const TILE_FRESH_MS = 7 * 24 * 3600 * 1000;
const noCors = new Set();   // serveurs sans en-tête CORS : tuiles servies normalement, non gardées
// Écran de chargement envoyé tout de suite, puis la page dans la même réponse (relais, sinon copie gardée)
const PREFIX = "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover\"><meta name=\"apple-mobile-web-app-capable\" content=\"yes\"><meta name=\"apple-mobile-web-app-title\" content=\"Zero Gen3 Relay\"><link rel=\"apple-touch-icon\" href=\"data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAALQAAAC0CAIAAACyr5FlAAAABmJLR0QA/wD/AP+gvaeTAAAWFUlEQVR4nO2deVxTR9fHbyAEAiEBFAi4FAQUaR+1rQvI4lLEhcW6otZ936h1t4/L2/fVqk8/LgjuYlutj4jaKiAqWKsgCLTqRxQXCEvFhUV2ISQBkvePaAhJ7r1DMjdJufP9K4lzZ8bwy7lzzpw5l8G17YIhEJowMfQEEMYLEgcCFyQOBC5IHAhckDgQuCBxIHBB4kDggsSBwAWJA4ELEgcCFyQOBC5IHAhckDgQuCBxIHBB4kDggsSBwAWJA4ELEgcCFyQOBC5IHAhckDgQuCBxIHBB4kDggsSBwAWJA4ELEgcCF6ahJ2DU9PF1dPbkYRgma5Gmni6QyQw9If2CxIELi206Y+fnnC7mGIYVP6i8farA0DPSN+i2govf9F5yZWAY9jzjraGnYwCQODTDYpsOm+OheJuXUWbQ6RgGJA7NKJuNxhrxq6d1hp6RAUDi0ICK2XieXiGT0mwtimFIHJpRNhsYhuXdLTfodAwGEocqKmZDJpXl3a0w6IwMBhKHKipm49XTuoYqsUFnZDCQONqhYjZo66fIQeJoh4rZoG2EQw4SRxvqZkPU0FLyqNpwMzIwSBxtqJuN/Mzy1hap4WZkYJA43qNuNjAMy0unqZ8iB4njPepmA8Ow53R1YuUgcWB4ZqNUUF9bKjTQjIwCJA4M12xk0NpsIHFgeGYDw7C8dJpGzRUgcWg2G5Km1uIHlQaakbFAd3HgmY2CP9+2SOjrxMqhuzg0mg0Mw/Iy6H5Pobs48MwGhmHPab/goLs48MxG9avGypJGQ8zIuKCvOAjMxtM0ZDYwWosDz2ygBYcCmoqDwGy0NEsL/qK7EyuHpuIgMBvF9yslwha9z8gYoaM4CMwGCowqQ0dxEJgNtKWiDO3EQWw26sqbygrq9Tsj44V24iA2G8/Sy+l2lJ4AeomD2Gyg1C8V6CUOYrMhbZUV/EnfXHN1aCQOUrPxIqdKWCfR44yMHRqJg9hs0PyIikboIg5Ss0Hzw20aoYs4SM0GbYtwEEALcYCYDdoW4SCAFuIgNRt0LsJBQOcXB4jZoHMRDgI6vzh8p5GbjTfP6VuEg4BOLg4W23T4XBKzgWFY9WuUFKiBTi4OELOBYdhHn3Y1t0L1elVhcG27GHoOVMFim26+PhpEHBiGleTW3DopaHrXDNL47d/vasuadJ6gsdOZxTFyvkfwmk+gdysRtuwOvlH3VgS9Z2Oj095WQJwU7bgZk08HZXRmcYDENrSgtqwp9TRdKuR3TnFQZzYS9+Q2i1qp6NkI6ZzioMhs/J1TnZP8Cnq3Rksn9N9MmSafBDpXvSQpysNkMXiObPBuZVLZ5V2PaJVE2Jm9FVLcBnZZcGgoYITjXkJJ7L/vK94ymcx9+/b36NGD+CqxRJKT8/D06dOvX/3zTA6txYFhWMjqj0cs6E3aTN19jYj4OuLrrwFHEQqFEStX3rmTpsNMDUDnXHOAU1sOFMu6eVKgrAy+k9OixYvBR7G0tDwQFWXftatWczQYdBeHvYs1aZuaN8LUnwXKn6xbt97CwqJDA3E4nFmz53R8goaEhuJot6R08uCSXnBl/5NmcZv7OmDAgNDQUC0GnjBhgqmpqRYXGgoaioOh/MapN4k4/s6pzrnebi25cdO3DAYD/wpcHPl8H5+hWlxoKGgojjZ4jmxLHouggUwqi2/vvtrZ2X7++edajzhx0iStr9U/tBaHM5nZuJdQUpJbo/xJdXVNamqq1iMGjhplbU2+yjESaC0Ofm8ewb9KhC3XDjxV/mTxosW/3/yDY21dWlqq3YgW5ubjxgVrd63+6YQRUnCcCVejKruvjnz+iogINpvds2dPxYdlZaXp6XdaW9tVLLW1tQsKCsLrdsLESXFx53Seuz6gtTgIVqPqu68bNmxks1XD7Xy+k4MDf8WypWJJ2zlKMxYr/U66rZ2dxp4/++zTKVOnXjh/XufpUw59bysmTBOCIIfK7uuAAQNCQkI0tgwICDhy7JiFeds+X7NEcuXKFYKhv9+xc/r06dpOXH/QVxwOLhwmS/N/X2X3lcFgELuvfn7+h48eVdbHb5d+IxqbgW3d9j+f/OtfWk5dX9BXHHj3FHX3dfz48aTuq4o+nuTm1tbWErRnMpkrVqzUZt56hMbi8NDsqqi4rxbm5qtXrwHp0M/P/+DhI+as94ETExOS73bYsGFduxj1bguNxaHJcqi7r4sWL3FydgbsU7H+MDEx4XBI4hlMJnNciFG7tXQRB4PBcHN3U/5E466Kuvu6cNGiDg0kv7+wzMyamsgfARYWFtahzvUMha6sq2svn6E+/fsPcHd3s7bmcrlcpuG2nRgmJpMmTlC8Nbdi2jhZqrQBdF9Jkd9fHuXk+Awl2Unp16+/q4tr8d/FHR1CP1AijpEjRy5YuGjQoEFUdK4dIpGopKRE8da5N0/d+QB3X0kJCAgQCICS1ENCQ6Ojo7QbhWog31a4XG5kZOTRY8eNShkYhgkE+VJpWxyTr3ZP6aj7SoqHh7tMRv6sp/FffqnLKJQCUxxsNvvosePjgrX8tVFKXl6e8luVLTf15GEQ95WUly/J80Z79uzZr19/HQeiCJji2LVr18CBAyF2CJH8/Hzlt/z2fuy9hJKXWrmvBNTV1h4+chikpdEuS6GJY9CgQcZpM+SoWA6+e5ufqWH3dclScPcVj6joqKSEhPp68mLZwSEhZmZmOg5HBdDEMWVqOKyuqCBfSRwqOT7q7uuChQt1HK6wsPBcbKxYIklJSSZtbGdnR+rXGARo4hg+bBisrqBTWVVZVVWleKu84IDlvqqwa9fO5uZmDMMSEhJA2oeFjddxRCqAIw4Oh2NjawulKyrIV7mnKOX4QHRfFaSmpqZ9yBb7Mzu7vIy8vGlQUJClpWrcxeDAEYcVhwOlH4pQdVU++LHQ3VcMw1paWnbv2ql4K5VKE5OItu/lWFhYBAYG6jIuFcARx9uKipcvX0LpigpUXBX5rgpF7mvs2bOFhYXKnyTGx4NcaIR3FjjikEqlK5YvUw5BGhXKlkOR40OR+xqlFu589uyZijo1MtTX19g2aaEtSJ8/fz5u7JgN69fdvHkTxH/TG62trQWCtvNqjq4cJsuEIvc15UZKnaY0jsRE8mWpEW7SwtxbkUgkly9fvnz5svw0qYuLi42NrTWHY8G2YLPZPK5qxNrCgm1jw7OysmKZmTNZzBZJi7hZ3NDwrq6uTiwiqQrK5fGmTg0HWR+UvCwRiZSOuXpwKXJf5RZU4+cJCQmrV68hzfCYPWu2WCS2tLQUCoUNDe/Ky8uLioqqq6t1n5h2ULUrW1ZaWqYpf9/KyiooKMjPP2CIt7eDvT3e5a9evszOzk5NS7t183fl3F1lHj96/H/bt5N+4yquipMHjyL3lYDSN2/uP3gwiCx83POjj7bv2KHyYXlFRXZWVvqdtBs3bjQ26rVeqv6yzz08PBYuXDR23DiQI8jde/To3qPHpMmT6+vrExMSYk7GqNe3OH8+DsMwUn2or0apcF9JSYyPJxWHRhwdHMLCwsLCwpqamq5dvRoTc6KgQE9FyfSR7MN3coqKikq8kjRh4sSOHk7ncrlfzZyZknJjx/ffqyf7nz8ft23rVjxjLkfFjxU3tkB3X0G4eu2qBMcEAsJmsydOmnQl6WpkZKQjnw9varhQKw4GgzF33rzk5JQxY8eR2n8CzMzMpk4NT0lOGT++nb9nZWXV1b5rXR3Rc1KUbyssS2bqaQF09xWE+ro6QYEAoCEJJiYm44JDkpNTZs+ZQ7WmTc3ZVAXmeDY2B6KiZ8+eDWtXycLCIihotLOzc0b6nZbW1qCgoOMxJwMDAzUsF2TvD9OLRKIffviP7IMcpC3SugqRcodHjhzlwIvgPXmSe+uPPzTO/PuduwICAmANZGZmFhAwrG9frzt30sRiqkr6U7XmcLC3P/njT308PaH3PGny5L4fe1W+rST6rj/8ogSC/NbWtuWFSrm3xYuX6ME+c7nco8eODxw4sE2zkAgMDDwXd37evLkgEXotoOS24sjnx52/QIUy5Hj19QL8FaosOJSB5b4Sw+Xxzpz574c0F/h3AXd399izsXxHR+g9UyIOno3NTz/93K17d+g9awFBaJJq91UedT127Lhn376UjtK9R48TJ3/kqoWRdAeyOBgMxu7d/3F3d4fbrdbgWQ79uK/bvvtOP6vdPn367Nm7D/r6FLI4Fsxf8MUXX8DtUxfyNYlDP+5raGjo5MlTKB1CmeHDh8+dOw9unzDF4eTsHLFqFcQOdUQlx0eBHtxXno3N5i1bKR1CndVr13YnK5rbIWCKY+vWbVTfxTuERrMBZfeVlNWr19jh1OegDgtz840bN0LsEJo4PD09jeqGgrfggLL7Sowjnz9l8mRKh8AjKGg0RCcRWpxj6dKlHb2Ll5WXx1+6dDfzbqFAIJJILC0t+/frt3z5yr5eOi/vZRjG0OCq6Md9nT9/vhmLqEghIG8rKqQY5ujgAH4Jg8FYsmTpmtXf6D46NHHwbGwCR+FWwVJHLBEf2Lf/1C+nm5W2G7y9vTdv3QbHZWdgGi2HHtxXMzOzL8d/SdoMJBxm7+AQEhw8bPjwVatWsYDVNipoFJfLhZJSA+e2MnbMWPDZV1VVTQsPjzkZo1CGo4NDdHT0wYOHIAZzpFKpco6P3txXf39/vGpgygDa2NGjR584fmzG9Ok1wFkd5izzMWPGAjYmBo44/Pz9AVuKRKIF8+c9yc2Vv2UymXPmzr2ecmM0hP9Pu9j469evlXN8GAzG5i1b9LD76u8PvoFC/uwW+UnaR49yFixcIJaA7qH4+/sBz4EICOIwMTEZMngwYOO9e/c8ffo+P8/VtdeFCxc3b95iZWWl+zRUfo3KWyryI4f9+w+AMQoJQ7y9AVu+ePGCtI3iJG3u48eRe/cB9jx48BAoPwMI4nDu1o1nYwPS8vWrV/89c0b+2s3NLS4u7uNP4D7as+236OLiMmLECPlrB3v7tes3QB1IM6ampr169QJpWV9ff+hQx07Snv7ldOmbNyCX2NrZQfHIIIijl6srYMuLv15saWmRG/k9e/ZScA6q3c/l0OEjkZGR3333vwlXkijamlLB2toaMG0lKSnpWtKVDp2kbW5u/vXXXwFn0ssVSKPEQBCHkxOoSDPS0+UvvH18YNsMDTCZzHHBITO++kpv8SjwU2sZGengJ2mHDPFWXAXYv7ORWA4O8IqhqKhI/sLH20eHAY33GXxMJmhooKiwEPwk7eAPSzoBcPYolAwmCOIwZ4OmhSqSp+266PJTNtI6OBiGmQKLo6GxUX6Stqy8nLSx4usSAmefWwD/UQiAIA5xE+izuxVeSXVVB85ivDOmI1LEtLa0ALaUm1upVHrlSiJpY8XXBX4mWQT8RyEAgjgagOXs5va+2GNmViZIe5lMdunSpZ27dukwO73SAiwON7f3KS/xly6RNlZ8XR7AiTINDQ2ALQmAII43YP4VhmG+fu+DM1mZmYo4GB7FfxfPmTN744b1n36qj/gEFOpqifLglfH185W/yMvLu3XrFkHLJ7m5WZnvxeHrCxrdev36NWBLAiCIo6i4CLDl5EmT5V6ZTCZbt25tbU2NxmYSieRgdHRYcHBWZiaXyx07dhzwXAy8Vi0sKiQ+RKMgODhE8cimbVs2v8H5W9bW1Kxbt1aePW/GYk0CfgoY+B+FAAjiKH3zRuPpYXWcu3WbOXOW/HVhYWF4ePjDhw9V2mTevRsWGhIVdUB+CnLlyoiOPPfKwGvV7KwshUdGjLW19bIVK+SvyysqwqeFp6ffUWnz8OHD8PBwRUGHuXPm8p2cQDqvqa7WeBa1o8B5IvXBQ4cJnk2kjFginj5tWu7jx4pPPvvssyHe3tZcbk1VdUZGuiK4jmFY0OjR0dEHjbZMpwoCgSA0JHjr1m1fzZwJ0l4qlS5etDAtre0x1V5eXr6+frZd7N7V12dnZT148EDxTwMHDjx16jRgJkDy9WsRERFa/SfaAUcc4eHT1E8A41FTXb1o0aJHj3KIm40aNWrP3n3gO+zlFeWODvoIg2qkubl5zuxZ9+7dGzFixLHjJwCvampqWrtm9e+//07cbPDgwQcPHgIPKP/7228vXrwA2JgAOLuy165fAz8IamtndzY2dvGSJXi7/FZWVhs2bYo+eAhcGZVVlV/NmKFsdfRJfV3d8mVL7927h2FYeno6eNEENpt98NDh9evX44VWzVmspcuW/fTzKXBliCXi5OTrwHMnAo7lwDBs3/7IjmZLVLx9G3/50t2MuwWFBU1NTRwOp7eHR0DAsNDQUMCdPAUxJ2N+2L3b1NQ0ODh49Jixnp6e6uVAoCMUiV6WlKSm3j537ly90nndTd9+O3/+gg51VVtTk5iYmJaWKigoaGhoYLPZHu4eQ/18w8LGExSq0EhCQsK6tXCSZKGJw9PTMz4h0SDrA4lEEjhyBEioUT842NvfvH3bnGUO0BYyMpksLDSE4Jxfh4BZ9iklJQVWbx3iXGys8ShDbhEvxBnm4Y/J16/BUgZMyyE/t3L9erKeTydUVlWOCQoyqipk8iOyyckpXbpA+25BEIlEY8eOUa9yozUwSzA0vHsnFon9gVMGdUcmk23csMFQ61ACxGJxaWnZmDFj9Dnojh3b72ZkQOwQcn2OnJyHfft6AWZD6c7B6OjYs2f1M1ZHEQjyHfmOH39MedqKnF8vXozcvx9unzBvK3K4PN7Zs7G9e/eG2606ycnXv46IkMmMN73DnMX68edTengu0V9//TV37pxm3cpKqQNfHBiG8R0dz8aeg3tuU4UnubkzZkxvamqibggocLnc07+c8fLyom6IFy9ehE+dQkVFSkqKt5SVl4dPnfLs2TMqOpdXnp81a6bxK0OeSDxj+jTq/Lj79+9PC59KUa1SqmqCCYXCq0lJrr16KXI4oCCTyY4cPrx1y2bqCmFBp7m5+dq1q5gMGzx4MNw40Pnzcd98swpK6oZGKCwYJxaLr129WltbO2jQICg142qqqzdu2nTmzC/GvM7A488/s4uKir2HDLGA4eo3Njbu2L49KuqAtP3xHLhQKA45j3JyLl/6zd7B0d3dXevfTbNEEhcXt2LF8ie5jwGaGykCQf6Fixetra379PE01fYRu1KpNCEhYfnSJdnZ2bAnqAolC1KNuLm5ySsYd+ipM/V1dfHx8TEnYwDP8/wjcO7WbeGChWFhYVweD6D5e4RC4dWrSSeOnyiGkcgDgv7EIYfNZgcGBvoHDPP28SE4aFRSUpKVlZmWmnr79m0dC/8aLSwWa/iIEQEBAT4+Q3vge3blZWV3MzPvpKXevHlTz2twfYtDGVs7u16uro58J2sOh23JFjYK6+rry0pLi4uLjC0cTjVcLtfFxdXJ2dmGx2NbspuETfXv3lWUlxUWFeElU+oBQ4oDYeToozA+4h8KEgcCFyQOBC5IHAhckDgQuCBxIHBB4kDggsSBwAWJA4ELEgcCFyQOBC5IHAhckDgQuCBxIHBB4kDggsSBwAWJA4ELEgcCFyQOBC5IHAhckDgQuCBxIHBB4kDggsSBwAWJA4HL/wMFefts1rs2GgAAAABJRU5ErkJggg==\"><title>Zero Gen3 Relay</title></head><body><style>@keyframes zgF{0%{stroke-dashoffset:283}60%,100%{stroke-dashoffset:0}}@keyframes zgB{0%,40%{opacity:.25}55%,100%{opacity:1}}.zgSplash{position:fixed;inset:0;z-index:9999;background:#0E1113;display:flex;align-items:center;justify-content:center}@media (prefers-reduced-motion:reduce){.zgSplash *{animation:none!important}}</style><div class=\"zgSplash\" aria-hidden=\"true\"><svg width=\"96\" height=\"96\" viewBox=\"0 0 100 100\"><circle cx=\"50\" cy=\"50\" r=\"45\" fill=\"none\" stroke=\"#2A3238\" stroke-width=\"6\"/><circle cx=\"50\" cy=\"50\" r=\"45\" fill=\"none\" stroke=\"#9BE564\" stroke-width=\"6\" stroke-linecap=\"round\" stroke-dasharray=\"283\" style=\"transform:rotate(-90deg);transform-origin:50px 50px;animation:zgF 1.6s ease-in-out infinite\"/><path d=\"M56 18 38 52h12l-6 30 22-38H54l8-26z\" fill=\"#9BE564\" style=\"animation:zgB 1.6s ease-in-out infinite\"/></svg></div>";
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
        else { html = NONE; src = 'none'; }
      }
      ctl.enqueue(enc.encode(html + '<script>window.ZG_LOAD={src:"' + src + '",ms:' + (Date.now() - t0) + '}</script>'));
      ctl.close();
    } });
    return new Response(body, { headers: { 'Content-Type': 'text/html; charset=utf-8' } });
  })());
});
