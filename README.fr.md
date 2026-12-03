# JMGO Settings+ (KD11CN) — patchs, module MQTT / Home Assistant et scripts de build

> **Projet non affilié à JMGO, ni approuvé ni supporté par JMGO.** Il modifie une *application système de réglages* d'un projecteur. Vous le faites **à vos risques** ; **aucune garantie** (voir `LICENSE`, sections 7 et 8). Une version défectueuse peut rendre les menus inutilisables et nécessiter une procédure de récupération. Lisez d'abord [Limites](#10-limites) et [Retour arrière](#6-retour-arrière).

**Statut de licence, dit clairement :** le code de *ce* dépôt (client et interface MQTT, classes ajoutées, patchs, scripts, documentation) est sous Apache-2.0. Le résultat du build est un **dérivé d'un logiciel propriétaire** (l'application Réglages de JMGO, via une modification tierce). Ce dérivé n'est **pas** « 100 % open source » et **ne doit pas être redistribué**. Ce dépôt ne contient donc **aucun APK ni code du constructeur ou de tiers** : vous construisez l'APK vous-même à partir d'un APK de base que vous possédez déjà. Voir `NOTICE` et `THIRD_PARTY.md`.

English: [docs/PATCH-BUILD.md](docs/PATCH-BUILD.md)

---

**Démarrage rapide :** voir [docs/QUICKSTART.fr.md](docs/QUICKSTART.fr.md) (`./setup.sh`, puis `./install.sh <IP> --mod <APK>` ; page web locale et Docker inclus).

## 1. Ce que fait le projet

Un ensemble de modifications de l'application Réglages du JMGO KD11CN, livrées sous forme de *patchs source*, pas de binaires :

* **interface 100 % anglaise** (autres langues vidées, anglais forcé) ;
* **Gaming mode** (une touche : VRR + haute fréquence + ALLM + faible latence, dans l'ordre accepté par le firmware) ;
* **AutoRestore d'AI Dynamic Black Level 2.0** (réactive AI DBL quand le firmware l'a coupé à cause du VRR / haute fréquence / faible latence) ;
* **client MQTT 3.1.1 avec découverte Home Assistant** (menu *System ▸ MQTT*) ;
* entrée **Frame Packing (Blu-ray 3D)** restaurée dans *Video ▸ 3D* ;
* quelques retraits (clavier russe, onglet don, garde OTA, mise à jour GitHub, `REQUEST_INSTALL`, menu « Protection ») et petites corrections (météo, Region Guard).

Le nom de paquet reste `com.jmgo.setting.clone` (celui de l'application de base : votre build la **remplace**).

## 2. Matériel et firmware

| | |
|---|---|
| Projecteur | JMGO KD11CN |
| Firmware visé | **1.1.52.6** (un contrôle dans le code vérifie le modèle `KD11CN` et un firmware ≥ 1.1.52.6 pour les fonctions récentes) |
| Firmware antérieur | 1.1.31.25 (les variantes A–I1 y ont été validées ; la série L de ce dépôt vise 1.1.52.6) |
| Côté Android | minSdk 21, targetSdk 28 (hérités de la base) |

Autres modèles ou firmwares : **non testés, non supportés**. Plusieurs écritures matérielles sont protégées par un contrôle modèle/firmware ; ne retirez pas cette protection.

## 3. Fonctions ajoutées

| Fonction | Où | Remarques |
|---|---|---|
| Interface anglaise | partout | `values-en` fusionné dans les ressources par défaut ; autres langues vidées |
| Gaming mode (bascule) | listes d'affectation de touches (« Gaming mode ON/OFF »), interrupteur MQTT | ON = VRR 1, haute fréquence 1, ALLM 1, faible latence niveau 2. Ordre OFF = VRR → HFR → ALLM → faible latence 0 (le firmware refuse HFR off tant que VRR est on), jusqu'à 3 reprises vérifiées. N'écrit jamais de valeur thermique/ventilateur |
| AutoRestore AI DBL | arrière-plan (démarrage de l'appli) | sonde toutes les 1,5 s (lecture seule), mémorise *votre* choix, réactive AI DBL ≈ 3 s après la levée de **toutes** les conditions bloquantes. Ne réactive pas si vous l'avez coupé à la main ou éteint l'iris ; abandonne si Contrast Auto a été activé ou la luminosité changée entre-temps. Tag journal `AutoRestore` |
| Icône AI DBL « en pause » | page Video | affiche ON (grisé) tant qu'une condition bloquante est active |
| MQTT / Home Assistant | *System ▸ MQTT* | voir §7 |
| Frame Packing (Blu-ray 3D) | *Video ▸ 3D* | entrée plus masquée par `jmgo.option.3dpage` ni verrouillée sans signal ; envoie la valeur 3D « AUTO » ; le service OEM décide de l'accepter (un toast indique le refus) |
| MEMC Extreme Speed (DLP 0x3b3) | page Video | logique de disponibilité réimplémentée d'après le comportement du constructeur |
| Region Guard | activité de lancement | version fiabilisée (conservée telle quelle, non modifiée par la suite) |
| Météo | accueil | Open-Meteo, orientée France (voir `patches/60-weather`), clavier de ville latin |

État par défaut des options : **OFF** (MQTT désactivé, « Allow hardware controls » OFF, « Publish sensitive data » OFF). *Allow control from MQTT* est ON par défaut mais sans effet tant que MQTT n'est pas activé.

## 4. Volontairement exclu

* **Thermique / ventilateur / laser / seuils de protection :** le projet n'écrit **aucune** valeur de ventilateur, thermique, laser ou protection. MQTT expose températures, ventilateurs et lasers en **lecture seule**. Aucun changement du firmware, des seuils ni de la logique du *moteur* d'iris.
* **Menu d'iris dynamique :** les pages d'iris dynamique expérimentales des builds du mainteneur sont portées depuis du code du constructeur. Elles **ne sont pas dans ce dépôt** (overlay privé). Sans overlay, vous obtenez un build **sans** cet ensemble de fonctions, **non vérifié** (voir §10).
* Mise à jour / OTA : le programme de mise à jour GitHub est neutralisé et la garde OTA retirée.
* Tout ce qui obligerait à publier le code décodé de l'APK du constructeur.

## 5. Installation pas à pas

1. **Procurez-vous l'APK de base.** Il faut `JMGO_SettingsPlus_EN.apk` (version « 1.19-hotfix-en9 », versionCode 3851) de SHA-256 `b1140a1b4cbf7961da6673a89a8f3ce59994006da9ffb206ee9582566aa499d7`. C'est un logiciel tiers ; ce dépôt ne peut pas le fournir. `apply.sh` refuse tout autre fichier.
2. `./setup.sh` — installe JDK 17 (**obligatoire**, mis par défaut sur le système ; voir [Pourquoi JDK 17](#pourquoi-jdk-17)), zipalign, apksigner, aapt, télécharge apktool 3.0.3, r8 8.0.40 et android.jar 34 (SHA-256 vérifiés ; < 5 min).
3. `./apply.sh --base /chemin/JMGO_SettingsPlus_EN.apk [--frameworks DIR] [--overlay DIR]`
   * `--frameworks` : dossier avec le framework de l'appareil sous le nom apktool `1.apk` (optionnel ; à utiliser si le décodage échoue faute de ressources framework).
   * Sortie : `out/JMGO_SettingsPlus_<versionCode>.apk`, signé avec **votre propre clé** générée dans `keys/` au premier lancement (mot de passe aléatoire dans `keys/password.txt`). **Sauvegardez-la** : avec une autre clé, il faut désinstaller d'abord et perdre les données.
4. Installation : `adb install -r out/JMGO_SettingsPlus_3862.apk`. Si une version signée avec une autre clé est installée, désinstallez-la d'abord (réglages perdus).
5. Accordez les permissions que l'application de base demande (réglages sécurisés, superposition, accessibilité, écoute des notifications selon les invites). Le module n'ajoute **aucune nouvelle permission**.
6. Ouvrez l'application et testez : Video ▸ 3D, la liste d'affectation des touches, *System ▸ MQTT*.

## 6. Retour arrière

* **Rapide :** désactivez *Enable MQTT* ; toutes les autres fonctions sont passives tant qu'on ne les utilise pas.
* **Version précédente :** réinstallez l'APK précédent **construit avec la même clé** (`adb install -r`) ; pas de désinstallation.
* **Propre :** `adb uninstall com.jmgo.setting.clone` (perd tous les réglages ; les identifiants MQTT sont dans le stockage privé de l'appli et le Keystore Android).
* Home Assistant garde les messages de découverte retenus : supprimez l'appareil dans HA ou videz les sujets retenus (`mosquitto_pub -t 'homeassistant/+/jmgo_<id>/+/config' -r -n`, sujet par sujet).
* Si les menus sont inutilisables et adb injoignable : procédure de récupération/réflash de JMGO (non testée ni documentée par ce projet).

## 7. MQTT et Home Assistant

**Menu :** *System ▸ MQTT* (dernier élément). Page principale : Enable MQTT (OFF), Broker host, Port (1883), Username, Password (stocké en AES-GCM, clé dans le Keystore Android), Test connection, Status, *Advanced*. Advanced : Client ID, Topic prefix, HA discovery prefix (`homeassistant`), Publish interval (30 s – 10 min, 60 s par défaut), interrupteurs par groupe de données, Allow control from MQTT, Allow hardware controls, Publish sensitive data, compteurs du module.

**Client :** petit client MQTT 3.1.1 (QoS 0, retain, last-will, keep-alive 90 s), un seul thread NIO `MqttPub`, reconnexion 5→10→30→60→300 s avec gigue. **TCP en clair uniquement, pas de TLS** — à utiliser sur un LAN de confiance ou via un pont de broker. Préfixe de sujets / ID client : identifiant aléatoire persistant de 6 hexa (jamais le numéro de série).

**Sujets :** disponibilité `<préfixe>/status` (LWT `offline`, retenu) · état `<préfixe>/<clé>/state` · commande `<préfixe>/<clé>/set` · réponse `<préfixe>/<clé>/result` (`ok`, `busy`, `blocked…`, `invalid`, `out of range`, `denied`, `rate limited`). Découverte : `homeassistant/<type>/jmgo_<id>/<clé>/config` (retenu), un appareil « JMGO Projector ».

**Entités (≈ 55) :**

| Groupe | Exemples |
|---|---|
| État | alimentation, entrée/signal/fps, VRR, ALLM, haute fréquence, faible latence, AI DBL, iris, Contrast Auto, mode d'image, MEMC, HDR détecté/mapping, CCT, Gaming mode, appli au premier plan |
| Thermique (lecture seule) | températures système/DMD/objectif/lasers, CPU usage/fréquence/bridage, ventilateurs duty/rpm/mode, courant laser, mémoire, stockage, dernier démarrage |
| Image/audio | luminosité, contraste (lecture seule), volume (number), mute, source (select) |
| Automatisation | mémoire AutoRestore / en attente, Region Guard |
| Réseau/versions | RSSI Wi-Fi, SSID, BSSID, IP, firmware, version/modèle DLP, version de l'appli |
| Diagnostic | temps CPU du module, messages publiés, reconnexions, trafic |

Les commandes (switch/select/number) ne sont créées **que** si *Allow control* est activé ; sinon ce sont des capteurs en lecture seule. Les commandes matérielles exigent *Allow hardware controls*. Les exclusions reflètent l'interface : AI DBL ON refusé si VRR / haute fréquence / office overlap actif ; Contrast Auto et iris sont exclusifs. *Publish sensitive data* (SSID, BSSID, IP, appli au premier plan) est OFF par défaut.

**Home Assistant :** activez l'intégration MQTT, pointez-la vers le même broker : l'appareil apparaît par découverte. Les messages de découverte retenus peuvent être supprimés depuis HA.

**Mesure de la consommation du module** (sur l'appareil, via adb) : `adb shell top -H -b -n 1 | grep -i MqttPub` (thread nommé) · `adb shell dumpsys cpuinfo | grep jmgo.setting.clone` · `adb shell dumpsys meminfo com.jmgo.setting.clone` · `adb shell dumpsys alarm | grep -i jmgo` (aucune alarme attendue). Le module publie aussi ses propres compteurs (ms CPU, messages, reconnexions, octets).

## 8. Dépannage

| Symptôme | À vérifier |
|---|---|
| `apply.sh` : « SHA-256 mismatch » | mauvais APK de base ; il faut exactement le fichier ci-dessus |
| apktool ne décode pas | passez `--frameworks` avec le framework de l'appareil en `1.apk` |
| `aapt2 … Permission denied` | votre dossier temporaire est monté `noexec` ; lancez depuis un dossier normal (`--out` sous votre home) |
| Échec d'installation (signature) | un APK signé avec une autre clé est installé → désinstallez d'abord |
| « Test connection » MQTT échoue | hôte/port/identifiants ; TLS non supporté ; le broker doit autoriser l'utilisateur |
| Pas d'entités dans HA | même broker, préfixe `homeassistant`, messages retenus autorisés |
| Toast Gaming mode « (partial) » | `adb logcat -d -s GamingMode` (ce que le firmware a refusé) |
| AI DBL ne revient pas | `adb logcat -d -s AutoRestore` (raison de l'abandon de la restauration) |
| Menu figé / plantage | `adb logcat -b crash -d` ; retour arrière |

## 9. FAQ

* **Pourquoi pas d'APK ?** Il redistribuerait du code propriétaire. Construisez-le vous-même.
* **Pourquoi une base tierce ?** Le travail s'appuie sur le correctif communautaire de l'application du constructeur ; le fichier exact est fixé par SHA-256.
* **Puis-je briquer mon projecteur ?** C'est un changement au niveau applicatif, réinstallable ; il n'écrit aucune valeur thermique/ventilateur/laser. Mais : aucune garantie.
* **TLS pour MQTT ?** Pas encore.
* **Frame Packing ne fait rien ?** L'application envoie la valeur 3D « AUTO » ; son association à Frame Packing par le service OEM n'est pas vérifiable depuis l'application. Un toast apparaît si le système refuse.

## 10. Limites

* Analyse statique et tests sur appareil par le mainteneur uniquement ; **la vérification ART du smali écrit à la main ne peut pas être faite hors appareil**.
* Le niveau de preuve par fonction est dans `CHANGELOG.md` (« proved / compiled / to test »).
* Le build sans l'overlay privé (sans les fichiers iris/ouverture) n'a **pas** été compilé ni testé ; le build avec overlay reproduit l'arbre source décodé du mainteneur fichier pour fichier (voir `docs/BUILD.md`).
* MQTT : TCP en clair, QoS 0, pas de persistance hors connexion.
* Seul le firmware KD11CN 1.1.52.6 est visé.

## 11. Build et contribution

* Organisation : `src/java` (client/UI/service MQTT, table d'entités `Ent`), `test/` (test JVM + mini-broker local), `smali-added/` (classes écrites à la main), `patches/` (diffs sans contexte + liste de suppressions), `scripts/` (étape anglaise, contrôles statiques), `apply.sh`, `setup.sh`, `CLAUDE.md`.
* Tests : `./test/run_client_test.sh` (9 contrôles contre un broker Python local sur 127.0.0.1).
* Contrôles statiques après build : voir `CLAUDE.md` (« Checks »).
* Contribuer : un seul bug par changement, ne jamais modifier une livraison existante, options facultatives OFF par défaut, joindre une note « proved / compiled / to test ». Ne jamais committer APK, clés, journaux, arbres décodés ni textes du constructeur. Lancez les greps d'audit de `CLAUDE.md` avant chaque push.

### Pourquoi JDK 17

Tous les scripts qui lancent Java (`setup.sh`, `apply.sh`, `install.sh`, `tools/build_java.sh`, `test/run_client_test.sh`, `web/server.py`, l'image Docker) passent par `tools/jdk17.sh` : il met JDK 17 en premier (`JAVA_HOME`, `PATH`, `LC_ALL=C.UTF-8`, `-Dfile.encoding=UTF-8`) et **s'arrête avec un message d'erreur si `java`/`javac` ne sont pas en version 17**. Il n'y a aucun repli sur une autre version. `setup.sh` installe `openjdk-17-jdk-headless` (même si un autre JDK est déjà présent) et le met par défaut avec `update-alternatives`. Indiquez `JDK17_HOME` si votre JDK 17 est installé ailleurs.

Pourquoi pas un JDK plus récent (constaté avec JDK 21) :
* apktool écrit les constantes flottantes en *commentaire* smali avec `Float.toString` de Java, dont le résultat a changé au JDK 19 (JDK-4511638). Le même APK décodé avec JDK 21 donne `# 3.3229018E9f` là où JDK 17 donne `# 3.32290176E9f`. L'APK est identique, mais l'arbre décodé ne correspond plus aux empreintes enregistrées : les vérifications de reproductibilité échouent.
* r8/d8 8.0.40 plante (`NullPointerException`) sur les classes MQTT quand elles sont compilées par le `javac` du JDK 21.
* La locale ne change rien (C.UTF-8 et POSIX donnent des arbres identiques) ; elle est tout de même fixée.

## 12. Crédits

L'application de base est une modification communautaire des Réglages JMGO ; crédits affichés dans l'appli : « Settings+ based on work by Avlaak and rrrr44; testing by Yurilla ». « JMGO » est une marque de son propriétaire ; elle n'est utilisée ici que pour identifier le produit compatible.
