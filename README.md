<img src="docs/icon.png" alt="" width="96" align="right">

# John McClean

Une app Android qui repère le démarchage commercial dans une boîte mail IMAP et le range à part, **sans service Google et sans jamais rien supprimer ni envoyer**.

*Yippee-ki-yay, démarcheur !*

**En construction.** La version actuelle affiche les 20 derniers mails, sans rien modifier : elle ne trie encore rien. Le cahier des charges est dans [`CLAUDE.md`](CLAUDE.md), l'avancement dans [`SUIVI.md`](SUIVI.md), les écrans dans [`maquettes/`](maquettes).

## Installer

Les versions publiées sont dans les [Releases](https://github.com/auborddulit/john-mcclean/releases) : ouvrir la dernière sur le téléphone et toucher `JohnMcClean.apk`. Android 10 ou plus récent.

## Vie privée

L'app se connecte seulement à la boîte mail réglée par l'utilisateur, en IMAP, par une liaison toujours chiffrée. L'adresse, le mot de passe et la dernière liste de mails (expéditeur, objet, début du texte) restent sur le téléphone, chiffrés avec une clé d'Android Keystore, et ne partent pas dans les sauvegardes.

Quand le tri par IA existera, elle enverra aussi à l'API Claude (Anthropic) l'expéditeur, l'objet et le début du texte des mails d'expéditeurs inconnus. Ces données sortiront alors du téléphone. Sans clé API, rien ne lui sera envoyé.

## Licence

GPL-3.0 ou ultérieure ([`LICENSE`](LICENSE)). Le dessin de `branding/arcticons/` est sous licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.fr), comme les icônes Arcticons. Le look vient du [kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (MIT, police Outfit sous SIL Open Font License).

---

## English

An Android app that spots cold sales emails in an IMAP mailbox and files them away, with no Google services, and without ever deleting or sending anything.

*Yippee-ki-yay, marketer!*

Work in progress: the current version shows the 20 latest emails and changes nothing. It does not sort mail yet, and it only connects to the mail server you set. License: GPL-3.0 or later.
