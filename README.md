# NLauncher 2.0
Lanceur minimaliste (type Niagara Pro) pour usage perso. APK **release** signé.

## Compiler avec GitHub
1. Crée un dépôt **privé** (la clé de signature `app/release.jks` est incluse) et envoie TOUT le contenu, y compris `.github/`.
2. Onglet **Actions** > « Build APK release » (se lance au push, ou « Run workflow »).
3. Télécharge l'artifact `NLauncher-release-apk`, décompresse, installe `app-release.apk`.
4. Accueil > NLauncher > « Toujours ».

## Autorisations (Android 13+)
Infos de l'app NLauncher > ⋮ > « Autoriser les paramètres restreints », puis active :
- Accès aux notifications (widgets notifications + musique)
- Accessibilité > NLauncher (double tap pour verrouiller)

Garde toujours la même clé `release.jks` pour pouvoir mettre à jour sans désinstaller.
