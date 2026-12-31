# Guide d'installation : certificat, icône, tests

Complément du [README](../README.md). À lire après l'étape 1 du README : l'appli est installée sur le téléphone relais (dédié, avec son propre compte Google), votre partage de connexion est actif et le relais, sans carte SIM, y est connecté. Avec un iPhone, le relais a aussi son **adresse fixe**, celle que vous avez choisie (README, étape 1, point 4) : la régler avant de créer l'icône. **[English version](INSTALL.md)**

« Votre téléphone » est celui avec lequel vous pilotez le relais (iPhone ou Android).

## 1. Installer le certificat

La page du relais montre les étapes du téléphone qui l'ouvre, iPhone ou Android. Un lien en haut affiche celles de l'autre.

Le relais crée lui-même un certificat, pour que votre téléphone reconnaisse sa page et chiffre la liaison. Il s'installe **une seule fois**.

**Un certificat installé ainsi donne une confiance étendue au relais.** N'installez que celui de votre propre relais, et comparez son empreinte (étape 3). La clé reste sur le téléphone relais, et dans ses sauvegardes chiffrées.

### Sur iPhone

1. Ouvrir **Safari** (pas un autre navigateur) et saisir l'adresse affichée par le relais, par exemple `http://172.20.10.14:8080`.
2. Toucher **Télécharger le certificat (iPhone)**, puis **Autoriser**, puis **Fermer**.
3. Comparer l'empreinte affichée sur cette page avec celle du relais : appli du relais → ⚙ Réglages → Accès et téléphone associé → **Certificat HTTPS**. Si elles sont différentes, ne pas continuer.
4. Ouvrir l'app **Réglages** de l'iPhone. Tout en haut, toucher **Profil téléchargé** → **Installer**, saisir le code de l'iPhone, puis confirmer. La ligne n'y est pas ? Général → **VPN et gestion de l'appareil** → le profil du relais.
5. **Étape souvent oubliée :** Réglages → Général → Informations → tout en bas, **Réglages des certificats** → activer **Zero Gen3 Relay CA** → Continuer.

### Sur Android

Pas encore testé sur un vrai téléphone client. Le nom des menus change selon la marque.

1. Ouvrir **Chrome** et saisir l'adresse affichée par le relais.
2. Toucher **Télécharger le certificat (Android)**, et comparer l'empreinte avec celle du relais (⚙ Réglages → Accès et téléphone associé → Certificat HTTPS).
3. Ouvrir les **Paramètres** du téléphone → Sécurité → Chiffrement et identifiants → **Installer un certificat** → **Certificat CA** → Installer quand même. Sur Samsung, chercher dans « Autres paramètres de sécurité ».
4. Choisir le fichier téléchargé. Android peut exiger un verrouillage de l'écran.

### Vérifier

Ouvrir le lien **https** de la page d'installation (il finit par `:8443`). La page du relais doit s'ouvrir **sans avertissement de sécurité**. Sinon, reprendre l'étape 5 sur iPhone, ou l'étape 3 sur Android.

## 2. Créer l'icône, comme une app

L'icône ouvre la page en plein écran, sans la barre du navigateur. Une fois la page ouverte par son icône avec le relais, elle peut aussi s'ouvrir sans lui et montrer les dernières valeurs connues.

### Sur iPhone

1. Dans **Safari**, ouvrir le lien **https** (`https://…:8443`). Vérifier qu'il commence bien par `https`. Si la page demande le code, ne pas le saisir ici.
2. Toucher le bouton **Partager** (carré avec une flèche). Selon la disposition de Safari, il est dans le menu de la page.
3. Faire défiler et toucher **Sur l'écran d'accueil**. L'option manque ? Tout en bas, **Modifier les actions**, puis l'ajouter.
4. Laisser **Ouvrir comme app web** activé, puis toucher **Ajouter**.
5. Fermer Safari et ouvrir la **nouvelle icône**. Si elle demande le code, saisir celui affiché par le relais.

L'icône et Safari gardent leurs données séparément : utiliser toujours l'icône.

### Sur Android

1. Dans **Chrome**, ouvrir le lien **https** et saisir le code affiché par le relais.
2. Menu **⋮** → **Ajouter à l'écran d'accueil** (ou « Installer l'application ») → confirmer.
3. Ouvrir la page par sa nouvelle icône.

### L'adresse du relais a changé ?

L'icône garde l'ancienne adresse et ne trouve plus le relais. Fixer l'adresse du relais (étape « Adresse fixe » de l'assistant), ou supprimer l'icône et la recréer avec la nouvelle adresse. Le certificat n'est pas à refaire.

## 3. Tester

À faire à l'arrêt, dans cet ordre. Chaque test s'appuie sur le précédent.

| # | Test | Comment | Résultat attendu |
|---|---|---|---|
| 1 | Liaison avec le relais | Ouvrir l'icône, onglet **Relais** | « Connecté » en haut de l'écran, dernière réponse il y a quelques secondes |
| 2 | Installation complète | Même écran, carte **Installation** | Toutes les étapes faites (par exemple « 7/7 »). Carte orange : elle s'ouvre et indique ce qui manque |
| 3 | Liaison avec la moto | Mettre le contact, onglet **Accueil** | « Connectée », niveau de batterie et mode affichés |
| 4 | Tableau de bord | **Réglages** → Diagnostic → **Afficher le test** | Une flèche s'affiche 15 secondes sur la moto |
| 5 | Guidage | Onglet **GPS** : chercher une adresse, l'envoyer | Google Maps démarre sur le relais, la direction apparaît sur la moto |
| 6 | Fin du guidage | Onglet **GPS** → arrêter le guidage | La direction disparaît |
| 7 | Hors ligne | Couper le partage de connexion, rouvrir l'icône | La page s'ouvre avec « Relais hors de portée » et les dernières valeurs |
| 8 | Retour | Rallumer le partage et garder son écran ouvert | Le relais se reconnecte et la page repasse à « Connecté » |

Pour un premier trajet, choisir une route connue et régler la destination avant de partir.

**Sans moto :** Réglages → Diagnostic → mode démo montre toute la page avec des données inventées. Rien n'est envoyé au relais.

## 4. En cas de problème

| Constat | Cause probable | Solution |
|---|---|---|
| « Application bloquée pour protéger votre appareil » à l'installation | Google Play Protect bloque l'appli à cause de l'accès aux notifications | Voir « Application bloquée » à l'étape 1 du README |
| Le relais ne rejoint pas le partage de l'iPhone au départ | Le partage peut n'être visible que peu de temps, surtout s'il est activé depuis le centre de contrôle | Mettre d'abord le contact, attendre une dizaine de secondes, puis activer le partage (ou le couper et le rallumer). Sinon, rester sur Réglages → Partage de connexion jusqu'à la connexion. Sur le relais, vérifier que la reconnexion automatique est activée pour ce réseau |
| Aucune page à l'adresse `http` | Votre téléphone et le relais ne sont pas sur le même réseau | Vérifier le partage de connexion et l'adresse affichée par le relais. Carte SIM dans le relais : la retirer ou couper les données mobiles |
| Le guidage ou le suivi s'arrête, avec un seul téléphone Android | « Sur ce téléphone » est un mode de test : le téléphone s'est verrouillé ou mis en veille | Utiliser un relais dédié : voir « Un relais avant tout » dans le README |
| « Connexion non privée » sur le lien `https` | Certificat non installé, ou pas activé (iPhone) | Section 1, étape 5 sur iPhone, étape 3 sur Android |
| L'icône ouvre une page avec la barre de Safari | « Ouvrir comme app web » désactivé | Supprimer l'icône et la recréer |
| Le test n° 4 est grisé | Moto non connectée, ou guidage en cours | Mettre le contact, ou arrêter le guidage |
| Test n° 4 réussi, mais rien au n° 5 | Le relais ne lit pas les notifications de Google Maps | Appli du relais → ⚙ Réglages → Installation → accès aux notifications. Android 13 et plus : voir « Paramètre restreint » dans l'assistant ou dans le README |
| « GPS - » sur le tableau de bord, ou arrivée non détectée | Localisation autorisée seulement quand l'appli du relais est à l'écran | Sur le relais : Paramètres → Applications → Zero Gen3 Relay → Autorisations → Position → **Toujours autoriser**, puis redémarrer le téléphone |
| La moto n'est jamais trouvée | Appli Zero officielle connectée, ou appairage à refaire | Fermer l'appli Zero, puis étape 3 du README |

Le **journal du relais** note chaque étape de connexion : page → Réglages → Diagnostic, ou appli du relais → Réglages → Journal du relais. Le relire avant de le partager : il peut contenir l'adresse de votre réseau et le nom des appareils.

## 5. Sauvegarder

- **Carte SD :** appli du relais → ⚙ Réglages → **Sauvegarde** → **Choisir le dossier**. Ensuite, tout est automatique. Mais la carte part avec le relais s'il est volé.
- **Copie externe (facultatif), avant de commencer :** l'appli Google Drive (ou celle du service choisi) doit être installée, activée et connectée à un compte sur le téléphone relais. Sinon, elle n'apparaît pas dans le sélecteur d'Android.
- **Copie externe :** même carte, **Choisir un fichier**, puis Google Drive ou un autre service en ligne, et enregistrer. À faire une seule fois : ensuite, le relais réécrit ce fichier tout seul, une fois par jour au plus, s'il a internet. Vérifier une fois, depuis un autre appareil, que le fichier est bien arrivé : le relais le remet au service, mais ne peut pas confirmer l'envoi.
- **Mot de passe :** page → Réglages → Sauvegarde → **Copier**. Le garder ailleurs que sur le relais : sans lui, aucune restauration possible.
- **Compte Google :** en utiliser un réservé au relais, avec votre numéro ou votre e-mail personnel en récupération.
- **Restaurer :** appli du relais → Réglages → Sauvegarde → **Restaurer…**, choisir le fichier, puis saisir le mot de passe.

## 6. Mettre à jour

**Depuis votre téléphone (le plus simple)**

1. Télécharger le nouvel APK depuis la page [Releases](https://github.com/mlabarrefr/zero-gen3-relay/releases), sur votre téléphone.
2. Couper le contact de la moto. Aucun guidage ni mesure de performance en cours.
3. Sur la page, onglet **Relais** → **Appli** → **Mettre à jour l'appli…**, puis choisir le fichier `.apk`.
4. Confirmer sur l'écran du relais. La première fois, activer « Autoriser depuis cette source ».
5. Le relais redémarre et la page se reconnecte seule. Si **Mettre à jour** apparaît en haut de la page, appuyer dessus pour la recharger.

**Depuis le téléphone relais :** télécharger l'APK depuis Releases et l'ouvrir, comme à la première installation.

Ne pas désinstaller l'ancienne version : les réglages, l'association et les journaux seraient perdus. Le relais refuse un fichier plus ancien ou signé avec une autre clé.

## 7. Tout retirer

- **iPhone :** Réglages → Général → VPN et gestion de l'appareil → le profil du relais → Supprimer. Puis supprimer l'icône.
- **Android :** Paramètres → Sécurité → Chiffrement et identifiants → certificats de l'utilisateur → supprimer « Zero Gen3 Relay CA ». Puis supprimer l'icône.
- **Relais :** désinstaller l'appli. Ses réglages et ses journaux sont effacés : faire une sauvegarde avant, si besoin.
