# Suivi

## Étapes
- [x] 1. Projet vide avec le kit, compilé et installé sur le téléphone
  (version 0.1.2, testée sur le téléphone)
- [x] 2. Réglages, stockage chiffré, « Enregistrer et tester »
  (version 0.1.5, testée sur le téléphone avec une boîte de test)
- [x] 3. Lecture et affichage des 20 derniers mails, sans IA
  (version 0.1.7, testée sur le téléphone)
- [x] 4. Classement par IA en mode test
  (version 0.1.11, testée sur le téléphone avec une vraie clé et la boîte de test)
- [x] 5. Passage toutes les 15 min et notification du jour
  (version 0.1.15, testée sur le téléphone)
- [ ] 6. Déplacement et annulation
- [ ] 7. Rapport de tri, essai et versions des consignes
- [ ] 8. Brouillons d'opposition
- [ ] 9. « Copier pour MailCleaner »
- [ ] 10. Notifications des vrais mails (facultatif)

## Décisions prises
- Nom : John McClean. Icône : la tour (une lettre en forme de
  gratte-ciel qui sort d'une enveloppe). Elle remplace le balai depuis le 2026-12-31.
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
- Étape 2 : écrans validés (`maquettes/04-etape-2-*.png`). Un seul bouton, « Enregistrer
  et tester » : rien n'est gardé si la connexion échoue.
- Chaque réglage apparaît avec la fonction qu'il commande : la clé de l'IA à l'étape 4,
  le dossier de rangement à l'étape 6, etc.
- Boîte de test : l'utilisateur en crée une chez son hébergeur.
- Étape 3 : écrans validés (`maquettes/05-etape-3-*.png`), avec le début du texte. L'app relit
  la boîte à chaque ouverture et garde la dernière liste, chiffrée, sur le téléphone.
  « Actualiser » deviendra « Analyser » à l'étape 4.
- Écran Compte complété à la demande de l'utilisateur (`maquettes/06-compte-complet.png`,
  version B) : identifiant, sécurité (SSL/TLS ou STARTTLS) et port, dans « Réglages avancés ».
  Pas de choix « sans chiffrement » (règle 7). Version 0.1.9, testée sur le téléphone.
- Étape 4 : écrans validés (`maquettes/07-etape-4-*.png`).
  - Premier tri : les 20 derniers mails, puis seulement les nouveaux, à chaque ouverture et
    avec « Analyser ». Un mail déjà trié ne repart jamais vers l'IA.
  - IA en panne, crédit épuisé ou pas de clé : le mail reste « Pas encore trié », et l'accueil
    dit quoi faire. « À vérifier » est réservé aux mails vraiment douteux (et à une réponse
    de l'IA inutilisable).
  - Les mails normaux sont repliés en bas, dans « Gardés » ; « Écarter » y corrige une erreur.
  - L'historique attend l'étape 6 : pas encore de sélecteur sur l'accueil.
  - L'utilisateur a un forfait Claude Max, qui comprend un crédit pour l'API.
- Étape 5 : écrans validés (`maquettes/08-etape-5-*.png`).
  - L'app trie toute seule, même fermée : toutes les 15 min, 1 h ou 1 jour. Avec une clé et
    l'accord, les mails d'inconnus partent alors vers Claude sans qu'on ouvre l'app (100 par jour
    au plus).
  - Notification du jour vers 18 h, du lundi au vendredi. L'heure se choisit sur une horloge et
    les jours un par un. Les mails d'un jour sans notification sont annoncés la fois suivante.
  - Des chiffres seulement, jamais de nom : elle peut s'afficher sur l'écran verrouillé.
  - Jour calme : aucune notification. Tri arrêté (clé refusée, crédit épuisé…) : la
    notification du jour le dit, sans en ajouter une autre.
  - L'accueil pose la question une seule fois ; Android demande ensuite l'autorisation.

Choix techniques :
- Android 10 au minimum (minSdk 29), comme l'app d'essai du kit. Les modules du kit
  acceptent plus ancien (24), mais son guide part d'Android 10.
- Icône : fond gris très sombre et un détail en sarcelle, comme les autres apps.
- Rien ne part dans les sauvegardes du téléphone (`allowBackup="false"`).
- IMAP : Angus Mail 2.0.5, module `imap` seul (licence EDL/BSD, compatible GPL). Le module
  d'envoi (SMTP) est absent, et la fabrication s'arrête s'il revient.
- D'après son code, Angus Mail demande la vérification du nom du serveur d'une façon
  qu'Android ignorerait : l'app la fait elle-même (`ConnexionImap`). À garder à chaque mise à jour.
- `SurTelephoneTest` : essais à lancer à la main sur un téléphone virtuel (coffre et nom du
  serveur). Réussis sur Android 11 le 2026-12-25 ; GitHub ne les lance pas.
- L'ancien mot de passe n'est jamais envoyé à un autre serveur : il faut le retaper.
- L'app vise Android 16 (targetSdk 36) : Android 17 bloquerait un serveur du réseau local.
- Les en-têtes des mails sont lus par l'app (`EnTetes`) et non résumés par le serveur : un seul
  expéditeur mal écrit faisait échouer toute la liste.
- Les mails sont rangés par ordre d'arrivée sur le serveur, pas selon la date écrite par l'expéditeur.
- Appel à l'IA en HTTPS direct : la bibliothèque officielle (56 Mo) est trop lourde pour un
  téléphone. Modèles proposés : Haiku 5.5 (par défaut), Sonnet 5.6 et Opus 5.6.
- Base Room 2.8.5 (Apache 2.0) pour le tri et les listes. Le contenu des mails y est chiffré ;
  seuls le numéro et la date du mail, et les listes d'expéditeurs, sont lisibles.
- Une offre moins sûre que la certitude choisie s'affiche « À vérifier ».
- Si le dossier Envoyés est introuvable, aucun inconnu ne part vers l'IA tant que
  l'utilisateur n'a pas montré le bon dossier (encadré ajouté, absent des maquettes).
- « Effacer la clé » a été ajouté sous la clé API, comme « Oublier ce compte » (absent des maquettes).
- En mode test, « Garder », « Écarter » et les listes s'enregistrent dans l'app ; rien ne part vers la boîte.
- Passages : WorkManager 2.12.0 (Apache 2.0), sans service permanent. Après un échec, l'attente
  double à chaque fois, de 15 min à 5 h ; un passage réussi à la main remet le rythme normal.
- Notification : deux alarmes d'Android sans autorisation spéciale, l'une à dix minutes près, l'autre
  pour un téléphone endormi (retard possible). Elle raconte les derniers passages sans se
  connecter. Téléphone éteint à l'heure dite : elle est rattrapée ensuite, un jour choisi.
- Un mail marqué « supprimé » mais encore dans la boîte (Thunderbird et d'autres le cachent jusqu'au
  nettoyage) est traité comme absent. Un mail jugé puis rangé ailleurs n'est plus montré ; son avis
  reste, pour le rapport de l'étape 7.
- `PassagesSurTelephoneTest` réussi sur Android 11 le 2026-12-25, ainsi qu'un passage et une
  notification app fermée. La demande d'autorisation (Android 13 et plus) reste à voir sur le téléphone.
- En sombre, les panneaux du bas sont gris comme sur les maquettes (`fondFenetre`), et non plus noirs.
- Une coupure de réseau ou de serveur n'est annoncée que si elle dure plus de 3 h.
- Un mail refusé par l'API n'est représenté qu'une fois par jour, pour ne pas user la limite.
- Permissions en plus : notifications, démarrage du téléphone, état du réseau et veille (les deux
  dernières viennent de WorkManager).
- « Bloquée » et « Ouvrir les réglages d'Android » ont été ajoutés pour le cas où Android
  empêche la notification (absents des maquettes).
- Un champ dans une fenêtre bloque l'outil de test de l'ordinateur : `AjoutSurTelephoneTest`
  se lance à la main, comme `SurTelephoneTest` et `PassagesSurTelephoneTest`.
- `Champ` (champ à remplir) n'existe pas dans le kit : à y proposer un jour.
- Étape 6 : l'utilisateur choisit un dossier existant, l'app n'en crée pas. En coupant le mode test,
  elle demande s'il faut ranger les démarchages déjà repérés. « Annuler » remet le mail et propose
  « Toujours garder », sans l'ajouter d'office. La notification du jour dit combien de mails ont été
  rangés, même s'il n'y a rien à vérifier.
  - Écrans validés (`maquettes/09-etape-6-*.png`). L'historique reste 3 mois. La certitude se règle de
    70 à 99 %, avec un retour au réglage conseillé (90 %).
  - Hors mode test, « Écarter » range tout de suite. « Toujours écarter » ne range pas les mails déjà
    dans « Gardés », sauf celui qu'on a touché : c'est peut-être une facture.
  - Ajoutés, absents des maquettes : « En attente » en haut de l'historique (mail pas encore déplacé),
    l'encadré « Dossier de rangement introuvable » et « Relire la liste » des dossiers.
- Déplacement : un mail à la fois, noté aussitôt dans l'historique. MOVE si le serveur le permet ; sinon
  copie, vérification de la copie, puis retrait de l'original par son numéro. Jamais de nettoyage
  général. Un serveur qui ne sait faire ni l'un ni l'autre garde l'original caché, marqué « supprimé ».
- Après une coupure, l'app retrouve un mail déjà parti grâce à son identifiant (Message-ID). Au pire,
  une copie en double dans le dossier de rangement, jamais un mail perdu.
- Un mail que l'utilisateur remet lui-même dans sa boîte est reconnu et n'est plus déplacé.
- « Annuler » marche aussi en mode test. Changer de boîte remet le mode test et vide l'historique.
- Base Room en version 2 (historique) : la mise à jour garde le tri et les listes. À chaque nouvelle
  version de la base, écrire la migration et son essai.
- `RangementSurTelephoneTest` : à lancer à la main, comme les autres essais sur téléphone. Réussi sur
  Android 11 le 2026-12-26, ainsi que l'aller-retour d'un mail contre un faux serveur.

## Questions en attente
- Étape 8, demandé par l'utilisateur le 2026-12-25 : envisager que l'app **envoie** elle-même la
  réponse RGPD qui demande des comptes sur ses données. Le brouillon prévu pose déjà la
  question (art. 15), mais l'envoi contredit la règle 1 (« n'envoie aucun mail »). À trancher
  avec lui avant l'étape 8 ; ne rien changer d'ici là.
- Étape 8 : peut-on créer un brouillon en mode test, qui promet de ne rien modifier ?
- Publication : le dépôt est public, donc chaque version publiée est téléchargeable
  par tous, alors que l'app est décrite comme personnelle.
- Kit : avec la plus grande taille de texte, le sélecteur coupe « Système » et
  « Sombre », et l'en-tête coupe « McClean » sur un petit écran. À corriger dans le kit.
- Kit : le bouton flottant n'a pas de nom pour le lecteur d'écran (contourné dans l'app).
- MailCleaner accepte-t-il plusieurs domaines collés d'un coup ?
- Quelles offres sont utiles à l'utilisateur ? La réponse va dans l'app, jamais
  dans ce dépôt.

## Palette Conflent (31/12/2026)
- L'utilisateur a changé les six accents du kit pour toutes ses apps : Grenat,
  Abricot, Genêt, Sapin, Torrent, Gentiane. Un choix déjà fait devient celui qui
  le remplace (Prune → Grenat, Sarcelle → Torrent…). L'icône garde sa sarcelle.
- Les images de `maquettes/` montrent encore l'ancienne palette.
