# Démarrage rapide

Il vous faut : un ordinateur (Linux/macOS/WSL) avec `adb`, le projecteur sur le même réseau avec le **débogage réseau activé**, et l'APK du mod communautaire `JMGO_SettingsPlus_EN.apk` (SHA-256 `b1140a1b…499d7`) **que vous avez obtenu vous-même** — il n'est pas distribué ici. Ce projet ne télécharge rien de propriétaire.

```
git clone <ce dépôt> && cd jmgo-settings-plus-kd11cn
./setup.sh                                              # JDK, outils de build, apktool, r8 (< 5 min)
./install.sh 192.168.x.y --mod /chemin/JMGO_SettingsPlus_EN.apk --dry-run   # d'abord, contrôles en lecture seule
./install.sh 192.168.x.y --mod /chemin/JMGO_SettingsPlus_EN.apk             # build, signature avec VOTRE nouvelle clé, installation
```
Ce que fait `install.sh` : connexion (`adb connect IP:5555`, port optionnel en 2e argument) → refuse tout sauf le modèle **KD11CN** et le firmware **1.1.52.6** (`--force-firmware` à vos risques) → récupère l'APK d'origine de vos Réglages dans `out/stock/` (identification seulement) → construit → compare le signataire d'un Settings+ déjà installé avec votre clé ; s'il diffère, explique que la mise à jour est impossible et que la désinstallation **efface ses réglages**, et exige de taper `UNINSTALL` (l'option `--yes` ne confirme jamais cette étape) → `adb install -r`.

**Page web locale (anglais) :** `python3 web/server.py` puis <http://127.0.0.1:8080/>. **Docker :** `docker compose up --build` (page sur 127.0.0.1:8080 ; déposez l'APK du mod dans `./inputs/`, votre clé reste dans `./keys/` — sauvegardez-la).

Retour arrière : réinstaller l'APK précédent construit avec la même clé (`adb install -r`), ou `adb uninstall com.jmgo.setting.clone`. Voir `README.fr.md`.
Tests sans appareil : `./test/test_install.sh` (faux adb), `./test/run_client_test.sh` (client MQTT).
Non testé ici : build Docker, installateur sur un vrai projecteur, téléchargements de `setup.sh`.
