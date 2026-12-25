# Suivi

## Étapes
- [ ] 1. Projet vide avec le kit, compilé et installé sur le téléphone
  (code écrit ; reste la clé de signature et le test sur le téléphone)
- [ ] 2. Réglages, stockage chiffré, « Tester la connexion »
- [ ] 3. Lecture et affichage des 20 derniers mails, sans IA
- [ ] 4. Classement par IA en mode test
- [ ] 5. Passage toutes les 15 min et notification du jour
- [ ] 6. Déplacement et annulation
- [ ] 7. Rapport de tri, essai et versions des consignes
- [ ] 8. Brouillons d'opposition
- [ ] 9. « Copier pour MailCleaner »
- [ ] 10. Notifications des vrais mails (facultatif)

## Décisions prises
- Nom : John McClean. Icône : une enveloppe et un balai.
- L'app n'envoie rien, ne supprime rien et démarre en mode test.
- Un seul compte surveillé pour commencer, toutes les 15 min.
- Tri quotidien par Claude Haiku. Consignes améliorées de temps en temps avec
  Claude Fable, à partir d'un rapport copié à la main.
- MailCleaner : copier-coller, sans connexion automatique.

- Étape 1 : accueil vide et réglages d'apparence seulement (`maquettes/03-etape-1.png`).
- Tests sur la vraie version : l'utilisateur fusionne, puis installe. Ses réglages
  restent d'une version à l'autre. Un défaut se corrige dans la version suivante.
- Clé de signature : neuve, propre à cette app, créée sur le téléphone de
  l'utilisateur. Deux secrets suffisent : `KEYSTORE_BASE64` et `KEYSTORE_PASSWORD`.
- Boîte mail : hébergeur classique, connexion par adresse et mot de passe.

Choix techniques :
- Android 10 au minimum (minSdk 29), comme l'app d'essai du kit. Les modules du kit
  acceptent plus ancien (24), mais son guide part d'Android 10.
- Icône : fond gris très sombre et un détail en sarcelle, comme les autres apps.
- Rien ne part dans les sauvegardes du téléphone (`allowBackup="false"`).
- Pas de permission Internet avant l'étape 2.

## Questions en attente
- Étape 2 : le bouton s'appelle « Tester la connexion » (étapes) ou « Enregistrer et
  tester » (écrans et guide du kit) ? Et il faut une boîte mail de test.
- Étape 4 : IA en panne, le mail va-t-il dans « À vérifier » (règle 4) ou est-il
  réessayé plus tard (classement) ? Que faire des inconnus sans clé API ?
- Étape 4 : au premier lancement, trier les anciens mails ou seulement les nouveaux ?
- Étape 4 : les boutons « Garder » / « Écarter », la pastille « À vérifier » et
  l'encadré du mode test de la maquette n'existent pas tels quels dans le kit.
- Étape 5 : à quelle heure envoyer la notification du jour ?
- Étape 8 : peut-on créer un brouillon en mode test, qui promet de ne rien modifier ?
- Publication : le dépôt est public, donc chaque version publiée est téléchargeable
  par tous, alors que l'app est décrite comme personnelle.
- Kit : avec la plus grande taille de texte, le sélecteur coupe « Système » et
  « Sombre ». À corriger dans le kit, pas ici.
- MailCleaner accepte-t-il plusieurs domaines collés d'un coup ?
- Quelles offres sont utiles à l'utilisateur ? La réponse va dans l'app, jamais
  dans ce dépôt.
