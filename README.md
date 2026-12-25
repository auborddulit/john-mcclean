<img src="docs/icon.png" alt="" width="96" align="right">

# John McClean

Une app Android qui repère le démarchage commercial dans une boîte mail IMAP et le range à part, **sans service Google et sans jamais rien supprimer ni envoyer**.

*Yippee-ki-yay, démarcheur !*

**En construction.** La version actuelle n'a qu'un accueil vide et le choix du thème et de la couleur : elle ne lit encore aucun mail. Le cahier des charges est dans [`CLAUDE.md`](CLAUDE.md), l'avancement dans [`SUIVI.md`](SUIVI.md), les écrans dans [`maquettes/`](maquettes).

## Installer

Les versions publiées sont dans les [Releases](https://github.com/auborddulit/john-mcclean/releases) : ouvrir la dernière sur le téléphone et toucher `JohnMcClean.apk`. Android 10 ou plus récent.

## Vie privée

**Aujourd'hui, rien ne sort du téléphone :** l'app n'a pas accès à Internet.

Quand le tri existera, elle se connectera :

- à la boîte mail réglée par l'utilisateur, en IMAP ;
- à l'API Claude (Anthropic), pour lui envoyer l'expéditeur, l'objet et le début du texte des mails d'expéditeurs inconnus. Ces données sortiront du téléphone. Sans clé API, rien ne lui sera envoyé.

## Licence

GPL-3.0 ou ultérieure ([`LICENSE`](LICENSE)). Le dessin de `branding/arcticons/` est sous licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.fr), comme les icônes Arcticons. Le look vient du [kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (MIT, police Outfit sous SIL Open Font License).

---

## English

An Android app that spots cold sales emails in an IMAP mailbox and files them away, with no Google services, and without ever deleting or sending anything.

*Yippee-ki-yay, marketer!*

Work in progress: the current version only has an empty home screen and appearance settings. It reads no mail and has no Internet access. License: GPL-3.0 or later.
