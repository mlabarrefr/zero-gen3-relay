# Conventions de code – Zero Gen3 Relay

Règles validées le 10/12/2026. Elles s'appliquent à tout code nouveau ou modifié. Le contrôle qualité de `build.sh` les fait respecter.

## Java (application Android)

- **Style** : Google Java Style (vérifié par Checkstyle, `qa/checkstyle.xml`).
  - Une instruction par ligne, une déclaration par ligne.
  - Accolades toujours, même pour un `if` d'une ligne.
  - Indentation de 2 espaces, lignes de 100 caractères au plus.
  - Noms explicites : pas de variables d'une lettre, sauf compteurs de boucle.
  - Formatage avec google-java-format.
- **Taille et complexité** : 40 lignes au plus par méthode (hors lignes vides), complexité cyclomatique de 10 au plus.
- **Organisation (MVC)**, un dossier par rôle :
  - `model/` : données et règles métier, sans code Android si possible (testables sur ordinateur).
  - `ble/` : liaison et protocole de la moto.
  - `web/` : serveur HTTPS et contrôleurs, une classe par sujet de routes.
  - `service/` : service Android qui orchestre, une classe par sujet (énergie, guidage, zones de danger…).
  - `ui/` : écrans Android (vues), sans logique métier.
  - `ui/settings/` : cartes de l'écran Réglages (une classe par carte).
  - Dossier racine : `RelayService` (crée et relie les composants), `NavListener` et `MapsDecoder` (détection Maps, modifiée seulement avec un accord explicite : lecture des distances confiée à `MapsDistance` en 0.12.7 ; Android lie l'accès aux notifications au nom de la classe), `MapsAccess` (accès public à NavListener depuis les autres dossiers).
  - L'icône d'accueil garde le nom d'origine `.LauncherActivity` (alias dans le manifeste), pour que l'icône déjà posée reste valable.
- **Erreurs** : pas de `catch` vide sans commentaire qui dit pourquoi l'erreur est ignorée ; ressources fermées avec `try (…)`.
- **Textes** : tout texte affiché en français et en anglais (`t("…", "…")`).

## JavaScript (page iPhone)

- ESLint (`qa/eslint.config.mjs`) et Prettier (`qa/.prettierrc.json`).
- Accolades toujours, une instruction par ligne, `===`, fonctions de 40 lignes au plus, complexité de 10 au plus.
- Tout texte externe passe par `esc()` ou `textContent`, jamais directement dans `innerHTML`.
- Organisation : données (API, état, stockage), écrans, navigation.

## Python (outils de build)

- ruff (`qa/ruff.toml`) : toutes les règles sauf documentation et annotations, lignes de 100 caractères, complexité de 10 au plus, formatage ruff.
- Fichiers lus et écrits en UTF-8 explicite.

## Règles du projet

- KISS : la solution la plus simple qui répond au besoin.
- Pas de logique dupliquée (0.11.10) : un même traitement écrit à deux endroits devient une fonction, un objet ou une classe réutilisés (ex. : `Geo.dist`, `Hex.of`, `RelayActivity` ; dans la page `stored`, `setting`, `shareFile`, `upload`, `fetchWithin`, `geoKm`, `Dates.hhmm`, `showScreen`).
- Aucune donnée personnelle réelle dans le code, les tests ou les documents (exemples génériques).
- Aucun secret dans les sources : le mot de passe du keystore est dans `relay.jks.pass`, hors du zip sources.
- Après chaque build : README (version, français et anglais), `DETAILS.md` et `DETAILS.fr.md` (un titre par version, la plus récente en haut, mêmes lignes dans les deux langues), notes de version et backlog à jour.
- Texte de chaque release GitHub : nouveautés utiles au motard, puis comment mettre à jour (renvoi à la section « Mettre à jour » du README), puis SHA-256 de l'APK, en anglais et en français.
- Tests : tout nouveau calcul ou format dans `model/` a son test unitaire dans `test/`.
- Tests de la page : dans `test/page/` (Playwright), un fichier par sujet. Un écran ajouté ou modifié a son test. Avant chaque livraison : `./test/unit.sh` puis `python3 test/page/run.py`, tout doit passer. Aucun chemin ni numéro de version écrit en dur : voir `test/page/env.py`.

## Contrôle qualité bloquant

- `build.sh` lance `qa/qa.sh` après la compilation : Checkstyle, PMD, SpotBugs, ESLint, Prettier, ruff, et deux détecteurs de doublons : PMD CPD sur le Java (40 jetons) et jscpd sur la page (25 jetons, 2 lignes). Aucun doublon admis : la référence en compte 0.
- Les alertes sont comptées par outil, fichier et règle, et comparées à `qa/baseline.txt`.
- Le build échoue si une alerte apparaît ou augmente. Quand des alertes sont corrigées, `./qa/qa.sh --update` resserre la référence. Elle ne doit jamais remonter.
- Référence : 9 478 alertes le 10/12/2026 (ancien code), 1 768 après le refactoring MVC de la 0.9.17, 1 766 en 0.9.19, 1 761 en 0.9.23. Elle doit continuer à baisser.
- Outils attendus dans `$QA_HOME` (défaut `/opt/qa`). `SKIP_QA=1 ./build.sh` saute le contrôle (déconseillé, à signaler).

## Textes (0.13.0)
- Aucun texte affiché dans le code, même provisoire : une clé, `tr('cle')` ou `data-i="cle"` dans la page, `t("cle")` dans l'appli du relais. Le texte va dans `assets/lang`, dans chaque langue : `page.xx.json` ou `app.xx.json`.
- Une valeur dans une phrase : `{0}`, `{1}`… dans le texte, jamais une phrase coupée en morceaux (l'ordre des mots change d'une langue à l'autre). Singulier et pluriel : deux clés.
- Nombres et dates : format de la langue (`nf`, `Dates`, `Lang.locale()`), jamais écrit en dur.
- Ajouter une langue : les trois fichiers (`page`, `app`, `dash`) et `install-xx.html`. Contrôle bloquant : `qa/textes.py` ; les rares exceptions (noms propres, états échangés, exemples) sont dans `qa/textes-permis.txt`.
- Changement interne sans effet visible demandé : photos avant et après avec `test/page/ecrans.py`.

- Tableau de bord : `dash.xx.json` donne l'équivalent des lettres qu'il n'affiche pas, une table par langue, avec les mêmes lettres partout (source : CLDR d'Unicode).

## Chargements (0.13.1)
- Pendant un appel, jamais d'ancienne valeur ni de zone vide : barres grises (`putSk`, `skRows`) à la place exacte du résultat, dès l'appui. Une copie datée affichée comme telle n'a pas besoin de barres.
- Une action avec bandeau de progression (mise à jour, fichier, sauvegarde) garde son bandeau.
- Une limite de temps pour chaque appel, puis un message ; aucune barre ne reste.
- Animations coupées avec « Réduire les animations ».
- Nouveau chargement : l'ajouter à `test/page/chargements.py`, qui ralentit l'appel et vérifie les barres.

## Styles de la page (0.11.14)
- Aucun `style="…"` ni `cssText` fixe : une classe existante d'abord, sinon une nouvelle. Seule une valeur calculée par le script reste en ligne.
- Tailles de texte, arrondis et espaces : uniquement les variables `--t…`, `--r…`, `--s…`.
- Aucune règle sans emploi. Contrôle bloquant : `qa/page_css.py`.
- Changement de style sans changement visible demandé : comparer images et styles calculés avant et après.
