# Génère assets/index.html à partir de page.html en y intégrant les icônes Tabler (MIT)
import json, re, sys, base64
src = sys.argv[1] if len(sys.argv) > 1 else '/home/claude/tabler/package/icons/outline'
names = ["gauge","engine","bolt","recycle","hand-stop","road","shield-check","plug","clock","route","key","map-pin","navigation","map-search","wifi","wifi-off"]
icons = {}
for n in names:
    t = open(f'{src}/{n}.svg').read()
    icons[n] = ''.join(x.replace(' />', '/>') for x in re.findall(r'<path[^>]*/>', t) if 'stroke="none"' not in x)
ver = re.search(r'VERSION = "([^"]+)"', open('src/com/zerogen3/relay/RelayService.java').read()).group(1)
page = open('page.html').read().replace('__ICONS__', json.dumps(icons)).replace('__PAGE_VER__', ver).replace('__TOUCH_ICON__', 'data:image/png;base64,' + base64.b64encode(open('assets/icon-180.png', 'rb').read()).decode())   # icône écran d'accueil iOS intégrée : aucun téléchargement
page = page.replace('__SPLASH__', open('art/splash.html').read())
open('assets/index.html', 'w').write(page)
# service worker : début de document (icône, titre) + écran de chargement, envoyés avant la page
head = re.search(r'<head>(.*?)<style>', page, re.S).group(1)
keep = ''.join(re.findall(r'<meta charset[^>]*>|<meta name="viewport"[^>]*>|<meta name="apple-[^>]*>|<link rel="apple-touch-icon"[^>]*>|<title>[^<]*</title>', head))
prefix = '<!DOCTYPE html><html lang="fr"><head>' + keep + '</head><body>' + open('art/splash.html').read()
open('assets/sw.js', 'w').write(open('sw.src.js').read().replace('__PAGE_VER__', ver).replace('__PREFIX__', json.dumps(prefix)))
print('assets/index.html', len(page))
