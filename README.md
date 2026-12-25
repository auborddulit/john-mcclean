<img src="docs/icon.png" alt="" width="96" align="right">

# John McClean

Une app Android qui repère le démarchage commercial dans une boîte mail IMAP et le range à part, **sans service Google et sans jamais rien supprimer ni envoyer**.

*Yippee-ki-yay, démarcheur !*

**En construction.** La version actuelle trie les mails toute seule, en mode test : elle montre ce qu'elle ferait, sans rien modifier dans la boîte. Le cahier des charges est dans [`CLAUDE.md`](CLAUDE.md), l'avancement dans [`SUIVI.md`](SUIVI.md), les écrans dans [`maquettes/`](maquettes).

## Installer

Les versions publiées sont dans les [Releases](https://github.com/auborddulit/john-mcclean/releases) : ouvrir la dernière sur le téléphone et toucher `JohnMcClean.apk`. Android 10 ou plus récent.

## Vie privée

L'app se connecte à deux endroits au plus, toujours par une liaison chiffrée, y compris quand elle est fermée (toutes les 15 minutes par défaut) :

- la boîte mail réglée par l'utilisateur, en IMAP ;
- l'API Claude (Anthropic), seulement si l'utilisateur a enregistré une clé et donné son accord. Elle reçoit l'expéditeur, l'objet et le début du texte (1 500 caractères) des mails d'expéditeurs inconnus, avec les consignes de tri. **Ces données sortent du téléphone.** Jamais les pièces jointes, ni les mails des personnes à qui l'utilisateur a déjà écrit. Sans clé API, l'app trie avec les seules listes d'expéditeurs, et rien ne lui est envoyé.

Le mot de passe, la clé API et le contenu des mails triés restent sur le téléphone, chiffrés avec une clé d'Android Keystore, et ne partent pas dans les sauvegardes. La notification du jour, facultative, ne contient que des chiffres.

## Licence

GPL-3.0 ou ultérieure ([`LICENSE`](LICENSE)). Le dessin de `branding/arcticons/` est sous licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.fr), comme les icônes Arcticons. Le look vient du [kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (MIT, police Outfit sous SIL Open Font License).

---

## English

An Android app that spots cold sales emails in an IMAP mailbox and files them away, with no Google services, and without ever deleting or sending anything.

*Yippee-ki-yay, marketer!*

Work in progress: the current version sorts mail by itself, even when closed, in test mode, and changes nothing in the mailbox. It connects to the mail server you set and, only with your API key and your consent, to the Claude API (Anthropic): the sender, the subject and the first 1,500 characters of emails from unknown senders then leave the phone. License: GPL-3.0 or later.
