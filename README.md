# Studio Vidéo IA

Application Android (Java) : un scénario = une vidéo, puis assemblage en un film.

## Obtenir l'APK

1. Créez un dépôt GitHub.
2. Envoyez tous les fichiers à la racine du dépôt.
3. Créez le fichier `.github/workflows/build-apk.yml` (« Add file » puis « Create new file »,
   tapez ce chemin complet, collez le contenu).
4. Onglet **Actions** : ouvrez « Construire l'APK », attendez la coche verte.
5. Téléchargez `StudioVideoIA-apk`, décompressez-le et installez `app-debug.apk`.

Pour installer une nouvelle version, désinstallez l'ancienne d'abord (signature de test différente
à chaque construction). Cela efface le projet : enregistrez votre film avant.

## Clé API

La clé est intégrée dans `Projet.java` et modifiable dans l'application (bouton « Paramètres »).
Gardez le dépôt **privé** et ne partagez pas l'APK.

## Utiliser

1. Écrivez les scénarios (voir « Aide » dans l'application).
2. Les personnages sont créés automatiquement ; modifiables dans « Personnages ».
3. Touchez « Créer mon film » : les vidéos sont générées puis montées automatiquement.
4. Le film est enregistré automatiquement dans **Films/genevideo**. L'application affiche
   l'aperçu et la durée totale.

## Plusieurs clés

Dans « Paramètres », mettez une clé par ligne : si l'une échoue, la suivante prend le relais.
Si des vidéos manquent quand même, le film est monté avec celles déjà générées.

## Limites

- La vidéo gratuite d'Agnes est une promotion « pour une durée limitée » : elle peut devenir payante.
- 720p, 4 à 12 secondes par scénario, environ une vidéo lancée par minute.
- Le serveur peut être saturé ; l'application réessaie, sinon relancez.
- La ressemblance des visages est généralement bonne mais pas garantie à 100 %.
- Les personnages sont inventés par l'IA ; l'application n'importe pas de photos.
