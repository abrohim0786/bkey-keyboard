<p align="center"><a href="README.md">English</a> | <a href="README.ar.md">العربية</a> | <a href="README.es.md">Español</a> | <b>Français</b> | <a href="README.hi.md">हिन्दी</a></p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: light)" srcset="docs/images/banner-light.png?v=11">
    <img src="docs/images/banner.png?v=11" alt="bkey — un clavier Android de style classique : glissez vers le haut pour accepter une suggestion, sur le côté pour effacer" width="100%">
  </picture>
</p>

# <img src="docs/icons/keyboard.svg" width="36" height="36" align="absmiddle" alt=""> bkey

**Un clavier Android basé sur les gestes du clavier classique : glissez vers le haut pour choisir une suggestion, sur le côté pour effacer (direction configurable).**

![Build](https://github.com/snooptiger9/bkey-keyboard/actions/workflows/build.yml/badge.svg)
![Release](https://img.shields.io/github/v/release/snooptiger9/bkey-keyboard)
![Downloads](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fsnooptiger9%2Fbkey-keyboard%2Fmain%2Fstats%2Fdownloads-badge.json)
![Platform](https://img.shields.io/badge/platform-Android%207.0%2B-A4C639?logo=android&logoColor=white)
![Languages](https://img.shields.io/badge/Languages-English%20%2B26-blueviolet)
![License](https://img.shields.io/github/license/snooptiger9/bkey-keyboard?color=yellow)
![Last Commit](https://img.shields.io/github/last-commit/snooptiger9/bkey-keyboard?color=0891B2)
[![Google Play](https://img.shields.io/badge/Google%20Play-v343.0-01875F?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=com.snooptiger9.bkey)
[![APKPure](https://img.shields.io/badge/APKPure-v342.0-orange)](https://apkpure.com/p/com.snooptiger9.bkey)
[![IzzyOnDroid](https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fapt.izzysoft.de%2Ffdroid%2Fapi%2Fv1%2Fshield%2Fcom.snooptiger9.bkey&query=%24.message&prefix=v&label=IzzyOnDroid&color=64748B)](https://apt.izzysoft.de/packages/com.snooptiger9.bkey)
[![Sponsor](https://img.shields.io/badge/Sponsor-Ko--fi-FF5E5B?logo=ko-fi&logoColor=white)](https://ko-fi.com/snooptiger)

<p align="center"><b>bkey</b> (recommandé)<br><sub>La même appli sur Google Play, IzzyOnDroid et GitHub</sub></p>

<p align="center">
<a href="https://play.google.com/store/apps/details?id=com.snooptiger9.bkey"><img src="docs/images/badges/google_play_badge.png" alt="Obtenir bkey sur Google Play" height="56"></a>
&nbsp;
<a href="https://apt.izzysoft.de/packages/com.snooptiger9.bkey"><img src="docs/images/badges/izzyondroid_badge.png" alt="Obtenir bkey sur IzzyOnDroid" height="56"></a>
<br>
<a href="https://github.com/snooptiger9/bkey-keyboard/releases/latest/download/bkey-v343.apk"><img src="docs/images/badges/gh_bkey_fr.png" alt="Télécharger bkey (APK)" height="56"></a>
</p>

<p align="center"><b>bkey Plus</b><br><sub>Ajoute la recherche de GIF, le collage de stickers, les suggestions de codes de vérification et les mises à jour depuis l'appli. Uniquement sur GitHub</sub></p>

<p align="center">
<a href="https://github.com/snooptiger9/bkey-keyboard/releases/latest/download/bkey-plus-v343.apk"><img src="docs/images/badges/gh_plus_fr.png" alt="Télécharger bkey Plus (APK)" height="56"></a>
</p>

Si ce projet vous est utile, une <img src="docs/icons/star.svg" width="22" height="22" align="absmiddle" alt=""> étoile nous ferait très plaisir.


---


<img src="docs/icons/link.svg" width="22" height="22" align="absmiddle" alt=""> **Liens rapides :** [Fonctionnalités](#fr-features) · [Confidentialité et sécurité](#fr-privacy) · [Téléchargement](#fr-download) · [Compiler soi-même](BUILDING.md) · [FAQ](#fr-faq) · [Communauté et bugs](#fr-community) · [Soutien](#fr-support) · [Marque et identité](#fr-trademark)

### Présentation <img src="docs/icons/sparkles.svg" width="24" height="24" align="absmiddle" alt="">

**bkey** est un clavier Android (IME) basé sur les gestes du
**clavier classique**, avec plus de personnalisation et des fonctions en plus : glissez vers le haut sur une
suggestion pour l'accepter aussitôt, et glissez sur le côté le long des lettres (direction
configurable) pour effacer vite, au lieu de taper plusieurs fois sur retour arrière. Il prend en
charge l'arabe, l'anglais, l'anglais (Inde), l'espagnol, l'hindi, le français, l'ourdou, l'indonésien, le bengali, le portugais (Portugal et Brésil), le russe, l'allemand, le persan, le turc, le filipino, l'italien, le malais, le polonais, le néerlandais, l'ukrainien, le roumain, le tchèque, le catalan, le suédois, le swahili et le grec, avec une expérience soignée pour chaque langue.
<br>

<a id="fr-features"></a>

### Fonctionnalités <img src="docs/icons/rocket.svg" width="24" height="24" align="absmiddle" alt="">

<img src="docs/icons/gesture.svg" width="22" height="22" align="absmiddle" alt=""> **Gestes**
- Glisser vers le haut sur une suggestion : l'accepter aussitôt.

  <img src="docs/gifs/swipe_up_suggestion.gif?v=4" alt="Glisser vers le haut pour accepter une suggestion" width="320">
- **Mots au-dessus des lettres** (optionnel) : un mot prévu s'affiche au-dessus de sa lettre suivante ; glissez vers le haut depuis cette lettre pour l'écrire.

  <img src="docs/gifs/words_above_letters.gif?v=4" alt="Mots au-dessus des lettres" width="320">
- Glisser sur le côté au-dessus des touches : supprimer d'un coup le dernier mot entier (la direction se choisit dans les réglages).

  <img src="docs/gifs/swipe_delete_word.gif?v=4" alt="Glisser sur le côté pour supprimer le dernier mot" width="320">
- Glisser dans la direction exactement opposée : sélectionner tout le texte saisi.

  <img src="docs/gifs/swipe_select_all.gif?v=4" alt="Glisser dans la direction opposée pour tout sélectionner" width="320">
- Glisser vers le bas au-dessus des touches : copier/coller ou disposition des symboles (au choix dans Réglages → Gestes de balayage).
- Appui long + glisser sur la barre d'espace : déplacer le curseur caractère par caractère.

  <img src="docs/gifs/cursor_move.gif?v=4" alt="Appui long + glisser sur la barre d'espace pour déplacer le curseur" width="320">
- Glisser la barre d'espace à gauche/droite : passer d'une langue activée à l'autre (arabe/anglais/espagnol/hindi/français/ourdou/indonésien/bengali/portugais/russe/allemand/persan/turc/philippin/italien/malais/polonais/néerlandais) sans bouton de langue séparé.
- Le français utilise la disposition AZERTY par défaut ; QWERTY se choisit dans Réglages → Langues.
- Le néerlandais utilise QWERTY par défaut (AZERTY si le téléphone est réglé en néerlandais de Belgique) ; l'autre disposition se choisit dans Réglages → Langues.
- L'hindi se tape avec des lettres anglaises par défaut (abc → हिन्दी : « kaise ho » devient « कैसे हो », les autres graphies dans la barre de suggestions) ; InScript se choisit dans Réglages → Langues, où l'ourdou a aussi une disposition alphabétique.
- Appui long sur une touche : fenêtre avec des caractères alternatifs (majuscules, accents et symboles adaptés à la langue active).

<br>

<img src="docs/icons/keyboard.svg" width="22" height="22" align="absmiddle" alt=""> **Saisie intelligente et prédiction**
- Correction automatique discrète à l'espace, et prédiction du mot suivant (jusqu'à 3 mots).
- Apprentissage des mots au fil de la frappe, plus un entraîneur manuel qui enregistre une phrase entière aussitôt.
- **Plus il apprend, plus vous glissez :** les suggestions gagnent en précision à mesure qu'il apprend vos mots.
- **Apprentissage :** conserve jusqu'à 10 000 mots appris, avec une page de statistiques de frappe (comptages uniquement), un écran pour rechercher et supprimer les mots appris, et la sauvegarde/restauration dans un fichier JSON.
- **Suggestions d'emojis automatiques** selon le mot ou le contexte de la phrase en cours.

  <img src="docs/gifs/emoji_suggest.gif?v=4" alt="Suggestion d'emoji automatique" width="320">
- Raccourcis de texte : tapez un raccourci (p. ex. « omw ») et il se développe en phrase complète à l'espace.
- Double appui sur espace pour point + espace, et majuscule automatique en début de phrase (anglais/espagnol/français/portugais/russe/allemand).
- Suggestions automatiques de codes de vérification (OTP) depuis les notifications de WhatsApp et de l'application Messages, traitées entièrement sur l'appareil. *(bkey Plus uniquement)*

<br>

<img src="docs/icons/clipboard.svg" width="22" height="22" align="absmiddle" alt=""> **Presse-papiers intelligent**
- Tiroir du presse-papiers : épingler, supprimer, et supprimer automatiquement les anciens éléments après le délai de votre choix.
- Enregistre automatiquement la dernière capture d'écran (une seule miniature qui remplace la précédente). *(bkey Plus uniquement)*
- Le dernier texte copié s'affiche dans l'emplacement central des suggestions pour le recoller vite.

  <img src="docs/gifs/copied_text.gif?v=4" alt="Recoller le dernier texte copié depuis la barre de suggestions" width="320">
- Les numéros de téléphone et adresses e-mail copiés ont un bouton d'appel / de nouveau message en un appui (il n'appelle ni n'envoie jamais à votre place).

<br>

<img src="docs/icons/smile.svg" width="22" height="22" align="absmiddle" alt=""> **Emojis et GIF**
- Panneau d'emojis et de symboles avec une section « Récemment utilisés ».
- Recherche de GIF avec KLIPY. *(bkey Plus uniquement)*

<br>

<img src="docs/icons/palette.svg" width="22" height="22" align="absmiddle" alt=""> **Personnalisation complète**
- 5 thèmes de couleur plus **Auto** (suit le mode clair/sombre d'Android).
- 9 formes de touches et plusieurs polices.
- Réglage de la taille des lettres, du clavier et des suggestions.
- Couleur de la touche Entrée, animations de rebond des touches et de mots volants (chacune activable).

<br>

<img src="docs/icons/speaker.svg" width="22" height="22" align="absmiddle" alt=""> **Son et vibration**
- Sons de frappe et sons de balayage/suppression avec des volumes séparés.
- Vibration haptique facultative à intensité réglable.

<br>

<img src="docs/icons/sliders.svg" width="22" height="22" align="absmiddle" alt=""> **Autres préférences**
- Rangée de chiffres permanente, chiffres arabo-indiens facultatifs (١٢٣), mode une main, saisie vocale (bouton micro facultatif) et aperçu des touches.
- **Aides à la saisie :** une carte Annuler pour récupérer le texte supprimé, et deux réglages facultatifs : une espace après ? et !, et pas d'espace avant . et , après le choix d'une suggestion.
- **La confidentialité d'abord :** le mode navigation privée arrête l'apprentissage et l'enregistrement du presse-papiers ; les mots de passe et les liens ne sont jamais appris.

<br>

<a id="fr-privacy"></a>

### Confidentialité et sécurité <img src="docs/icons/lock.svg" width="24" height="24" align="absmiddle" alt="">

- **bkey** n'a aucun accès à internet et ne peut lire ni SMS, ni notifications, ni photos, ni stockage. La saisie vocale est facultative et passe par le service vocal de votre téléphone (généralement celui de Google), jamais par bkey.

- **bkey Plus** ajoute la recherche de GIF, le collage d'images, les suggestions OTP et la mise à jour intégrée. Les suggestions OTP sont désactivées par défaut, ne lisent que les notifications WhatsApp ou Messages tout juste arrivées, et restent sur votre appareil.

> <img src="docs/icons/alert.svg" width="22" height="22" align="absmiddle" alt=""> **À propos de l'avertissement Play Protect sur bkey Plus**
>
> Son accès à internet et aux photos fait que Google Play Protect la signale comme « application dangereuse ». C'est normal pour une application installée manuellement avec ces autorisations, pas un logiciel malveillant. Pour l'éviter, installez la version standard de bkey.

<details>
<summary><b>Étapes pour suspendre l'analyse Play Protect, si vous voulez quand même installer bkey Plus (appuyez pour voir)</b></summary>

<br>

1. Ouvrez l'application **Google Play Store**.
2. Appuyez sur votre photo de profil, en haut à droite.
3. Appuyez sur **Play Protect**.
4. Appuyez sur l'icône <img src="docs/icons/sliders.svg" width="22" height="22" align="absmiddle" alt=""> de réglages, en haut à droite.
5. Désactivez **Analyser les applications avec Play Protect** ; un message demande « Suspendre plutôt l'analyse des applications ? », choisissez **Suspendre**.
6. Installez l'APK de bkey Plus.
7. La suspension se réactive d'elle-même après un jour, mais il vaut mieux la réactiver vous-même juste après l'installation (il est recommandé de la garder active pour vos autres applications).

</details>

<br>

<a id="fr-download"></a>

### Téléchargement <img src="docs/icons/download.svg" width="24" height="24" align="absmiddle" alt="">

> **Sources officielles uniquement :** bkey est publié uniquement dans les Releases de ce dépôt, sur Google Play, sur IzzyOnDroid et sur APKPure. Les copies provenant d'ailleurs, y compris les versions modifiées issues de forks, ne sont pas officielles et peuvent être dangereuses.

Deux versions, choisissez celle qui vous convient :

| | <img src="docs/icons/dot-green.svg" width="16" height="16" align="absmiddle" alt=""> bkey<br><sub>(recommandé)</sub> | <img src="docs/icons/dot-blue.svg" width="16" height="16" align="absmiddle" alt=""> bkey Plus |
|---|:---:|:---:|
| <sub>S'installe sans avertissement Play Protect</sub> | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> | <img src="docs/icons/alert.svg" width="18" height="18" align="absmiddle" alt=""><br><sub>[voir Confidentialité et sécurité](#fr-privacy)</sub> |
| <sub>Recherche de GIF et collage d'images/stickers</sub> | — | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> |
| <sub>Vérification des mises à jour intégrée</sub> | — | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> |
| <sub>Suggestions de codes de vérification (OTP)</sub> | — | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""><br><sub>(facultatif, désactivé par défaut)</sub> |
| <sub>Capture d'écran vers le presse-papiers</sub> | — | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> |
| <sub>Suggestion du texte copié</sub> | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> |

#### <img src="docs/icons/dot-green.svg" width="18" height="18" align="absmiddle" alt=""> bkey (recommandé)

<p>
<a href="https://github.com/snooptiger9/bkey-keyboard/releases/latest/download/bkey-v343.apk"><img src="docs/images/badges/dl_bkey_fr.png" alt="Télécharger bkey (APK)" width="300"></a>
&nbsp;
<a href="https://play.google.com/store/apps/details?id=com.snooptiger9.bkey"><img src="docs/images/badges/gp_bkey.png" alt="Obtenir bkey sur Google Play" width="300"></a>
&nbsp;
<a href="https://apkpure.com/p/com.snooptiger9.bkey"><img src="docs/images/badges/ap_bkey_fr.png" alt="Obtenir bkey sur APKPure" width="300"></a>
&nbsp;
<a href="https://apt.izzysoft.de/packages/com.snooptiger9.bkey"><img src="docs/images/badges/iz_bkey_fr.png" alt="Obtenir bkey sur IzzyOnDroid" width="300"></a>
</p>

#### <img src="docs/icons/dot-blue.svg" width="18" height="18" align="absmiddle" alt=""> bkey Plus

<p>
<a href="https://github.com/snooptiger9/bkey-keyboard/releases/latest/download/bkey-plus-v343.apk"><img src="docs/images/badges/dl_plus_fr.png" alt="Télécharger bkey Plus (APK)" width="300"></a>
&nbsp;
<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.snooptiger9.bkey%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsnooptiger9%2Fbkey-keyboard%22%2C%22author%22%3A%22snooptiger9%22%2C%22name%22%3A%22bkey%20Plus%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5Ebkey-plus-v%5B0-9%5D%2B%5C%5C%5C%5C.apk%24%5C%22%7D%22%7D"><img src="docs/images/badges/ob_plus_fr.png" alt="Ajouter bkey Plus à Obtainium" width="300"></a>
</p>

> [!NOTE]
> bkey Plus peut aussi se mettre à jour depuis l'application (Réglages → **À propos et sauvegarde** → **Mettre à jour l'application**). N'ajoutez qu'une seule version à Obtainium (les deux ont le même nom de paquet).

> [!TIP]
> Envie des nouveautés en avance ? Les versions de test sont publiées en **pre-release** sur la [page des versions](https://github.com/snooptiger9/bkey-keyboard/releases). Elles s'installent par-dessus votre version GitHub actuelle et gardent vos réglages. Dans bkey Plus, activez **À propos et sauvegarde** → **Inclure les versions de test** pour les recevoir en mise à jour.

<br>

<br>

### [Compiler soi-même](BUILDING.md) <img src="docs/icons/wrench.svg" width="24" height="24" align="absmiddle" alt="">

<br>

<a id="fr-faq"></a>

### FAQ <img src="docs/icons/help.svg" width="24" height="24" align="absmiddle" alt="">

<details>
<summary><b>Le clavier envoie-t-il ce que je tape sur internet ?</b></summary>
<br>

Non, jamais : tout l'apprentissage, la correction et la prédiction se font localement sur votre appareil. Voir [Confidentialité et sécurité](#fr-privacy) pour savoir exactement à quoi bkey et bkey Plus peuvent accéder.

</details>
<details>
<summary><b>Pourquoi Google Play Protect m'avertit-il quand j'installe bkey Plus ?</b></summary>
<br>

L'accès à internet et aux photos réunis le déclenche pour toute application installée manuellement : c'est attendu, ce n'est pas un logiciel malveillant. Voir [Confidentialité et sécurité](#fr-privacy) pour comprendre pourquoi, ou pour suspendre l'analyse.

</details>
<details>
<summary><b>Où sont stockés mes mots appris, et comment les effacer ?</b></summary>
<br>

Ils sont stockés uniquement en local sur votre appareil. Dans les réglages de l'application, dans la section d'entraînement des prédictions, le bouton **« Effacer tous les mots appris »** les supprime aussitôt.

</details>
<details>
<summary><b>Consomme-t-il beaucoup de batterie ou de mémoire ?</b></summary>
<br>

Non : il est léger et fonctionne entièrement sur l'appareil, sans traitement en arrière-plan dans le cloud.

</details>

<br>

<a id="fr-community"></a>

### Communauté et rapports de bugs <img src="docs/icons/users.svg" width="24" height="24" align="absmiddle" alt="">

Réglages → **À propos et sauvegarde** → **Journal d'erreurs** → **« Écrire au développeur »** envoie les détails du plantage directement à **lvl60me@gmail.com**, la même adresse pour les suggestions ou les retours, et le seul moyen de joindre le développeur.

<br>

<a id="fr-support"></a>

### Soutien <img src="docs/icons/mail.svg" width="24" height="24" align="absmiddle" alt="">

Si vous aimez le projet et voulez le soutenir, vous pouvez m'offrir un café sur Ko-fi :

[![Support me on Ko-fi](https://img.shields.io/badge/Ko--fi-Support_bkey-FF5E5B?logo=ko-fi&logoColor=white)](https://ko-fi.com/snooptiger)

<a id="fr-trademark"></a>

### Marque et identité <img src="docs/icons/lock.svg" width="24" height="24" align="absmiddle" alt="">

Le nom « bkey », le logo de l'application et les éléments de marque associés sont exclus de la licence open source du code et ne peuvent pas être utilisés pour nommer, identifier ou promouvoir un fork ou une application dérivée sans autorisation explicite.

---

<p align="center">Fait avec <img src="docs/icons/heart.svg" width="22" height="22" align="absmiddle" alt=""> — bkey</p>
