<p align="center"><b>English</b> | <a href="README.ar.md">العربية</a> | <a href="README.es.md">Español</a> | <a href="README.fr.md">Français</a> | <a href="README.hi.md">हिन्दी</a></p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: light)" srcset="docs/images/banner-light.png?v=14">
    <img src="docs/images/banner.png?v=14" alt="bkey — a classic-style Android keyboard, swipe up to accept a suggestion and swipe sideways to delete" width="100%">
  </picture>
</p>

# <img src="docs/icons/keyboard.svg" width="36" height="36" align="absmiddle" alt=""> bkey

**An Android keyboard built on Classic's swipe gestures — swipe up to pick a suggestion, swipe sideways to delete (direction configurable).**

<div align="center">
  
![Build](https://github.com/snooptiger9/bkey-keyboard/actions/workflows/build.yml/badge.svg)
![Release](https://img.shields.io/github/v/release/snooptiger9/bkey-keyboard)
![Downloads](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fsnooptiger9%2Fbkey-keyboard%2Fmain%2Fstats%2Fdownloads-badge.json)
![Platform](https://img.shields.io/badge/platform-Android%207.0%2B-A4C639?logo=android&logoColor=white)
![Languages](https://img.shields.io/badge/Languages-English%20%2B27-blueviolet)
![License](https://img.shields.io/github/license/snooptiger9/bkey-keyboard?color=yellow)
![Last Commit](https://img.shields.io/github/last-commit/snooptiger9/bkey-keyboard?color=0891B2)
[![Google Play](https://img.shields.io/badge/Google%20Play-v348.0-01875F?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=com.snooptiger9.bkey)
[![APKPure](https://img.shields.io/badge/APKPure-v346.0-orange)](https://apkpure.com/p/com.snooptiger9.bkey)
[![IzzyOnDroid](https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fapt.izzysoft.de%2Ffdroid%2Fapi%2Fv1%2Fshield%2Fcom.snooptiger9.bkey&query=%24.message&prefix=v&label=IzzyOnDroid&color=64748B)](https://apt.izzysoft.de/fdroid/index/apk/com.snooptiger9.bkey)
[![F-Droid](https://img.shields.io/f-droid/v/com.snooptiger9.bkey?label=F-Droid&logo=fdroid&logoColor=white&color=1976D2)](https://f-droid.org/packages/com.snooptiger9.bkey/)
[![Sponsor](https://img.shields.io/badge/Sponsor-Ko--fi-FF5E5B?logo=ko-fi&logoColor=white)](https://ko-fi.com/snooptiger)

</div>

<p align="center">
<a href="https://play.google.com/store/apps/details?id=com.snooptiger9.bkey"><img src="docs/images/badges/gp_bkey.png" alt="Get bkey on Google Play" height="48"></a>
&nbsp;
<a href="https://f-droid.org/packages/com.snooptiger9.bkey/"><img src="docs/images/badges/fd_bkey.png" alt="Get bkey on F-Droid" height="48"></a>
<br>
<a href="https://apt.izzysoft.de/fdroid/index/apk/com.snooptiger9.bkey"><img src="docs/images/badges/izp_bkey.png" alt="Get bkey on IzzyOnDroid" height="48"></a>
<br>
<a href="https://github.com/snooptiger9/bkey-keyboard/releases/latest/download/bkey-v348.apk"><img src="docs/images/badges/dl_bkey_en.png" alt="Download bkey (APK)" height="48"></a>
&nbsp;
<a href="https://github.com/snooptiger9/bkey-keyboard/releases/latest/download/bkey-plus-v348.apk"><img src="docs/images/badges/dl_plus_en.png" alt="Download bkey Plus (APK)" height="48"></a>
</p>

<p align="center"><sub><a href="#en-download">Compare the three builds</a></sub></p>

If you find this useful, a <img src="docs/icons/star.svg" width="22" height="22" align="absmiddle" alt=""> star would mean a lot.


---


<img src="docs/icons/link.svg" width="22" height="22" align="absmiddle" alt=""> **Quick links:** [Features](#en-features) · [Privacy & security](#en-privacy) · [Download](#en-download) · [Build it yourself](BUILDING.md) · [FAQ](#en-faq) · [Community & bug reports](#en-community) · [Support](#en-support) · [Trademark & Branding](#en-trademark)

### Overview <img src="docs/icons/sparkles.svg" width="24" height="24" align="absmiddle" alt="">

**bkey** is an Android keyboard (IME) built on the swipe gestures of the
**classic keyboard**, with more customization and extra features: swipe up on any suggestion to accept it
instantly, and swipe sideways across the letter row (direction configurable) for quick deletion
instead of repeated backspace taps. Fully supports Arabic, English, Spanish, French, Hindi, Urdu, Portuguese, Russian, German and +18 more, with a carefully
tailored experience for each.
<br>


<br>
<a id="en-features"></a>


### Features <img src="docs/icons/rocket.svg" width="24" height="24" align="absmiddle" alt="">

<p align="center"><a href="https://youtu.be/Pky9FMUrWlQ"><img src="docs/images/video.jpg" alt="bkey video" width="100%"></a></p>

<table>
<tr>
<td width="50%"><img src="docs/gifs/swipe_up_suggestion.gif?v=4" alt="Swipe up to accept a suggestion" width="100%"><br><sub><b>Swipe up</b> on a suggestion to accept it</sub></td>
<td width="50%"><img src="docs/gifs/words_above_letters.gif?v=4" alt="Words above the letters" width="100%"><br><sub><b>Flick up</b> from a letter to type the word above it</sub></td>
</tr>
<tr>
<td><img src="docs/gifs/swipe_delete_word.gif?v=4" alt="Swipe sideways to delete the last word" width="100%"><br><sub><b>Swipe sideways</b> to delete the last word</sub></td>
<td><img src="docs/gifs/swipe_select_all.gif?v=4" alt="Swipe the opposite way to select all" width="100%"><br><sub><b>Swipe the other way</b> to select all</sub></td>
</tr>
<tr>
<td><img src="docs/gifs/emoji_suggest.gif?v=4" alt="Automatic emoji suggestion" width="100%"><br><sub><b>Emoji suggestions</b> from what you type</sub></td>
<td><img src="docs/gifs/copied_text.gif?v=4" alt="Paste the last copied text" width="100%"><br><sub><b>Copied text</b> ready to paste in the bar</sub></td>
</tr>
</table>

- **More gestures:** swipe down for copy/paste or symbols, drag the space bar to move the cursor, swipe it to switch language.
- **Prediction:** silent autocorrect, next-word prediction, learns your words, text shortcuts.
- **Clipboard:** pin items, auto-delete old ones, one-tap call or email for copied numbers and addresses.
- **Emoji & GIF:** emoji and symbols with Recent, plus GIF search *(Plus and Google Play)*.
- **Look & feel:** 8 themes plus Auto, 9 key shapes, fonts, sizes, sounds and vibration.
- **More:** number row, one-handed mode, voice typing, incognito mode, backup and restore.

<sub>[See every feature in detail](docs/FEATURES.md)</sub>

<br>

<a id="en-privacy"></a>

### Privacy & security <img src="docs/icons/lock.svg" width="24" height="24" align="absmiddle" alt="">

- **bkey:** no internet, and no access to SMS, notifications, photos or storage. Voice typing goes through your phone's speech service.

- **bkey for Google Play:** adds GIF and sticker search. Internet is used only for that, with no access to photos, storage or notifications.

- **bkey Plus:** adds GIF search, image pasting, OTP suggestions and the in-app updater. OTP is off by default and stays on your device.

Full privacy policies: [bkey](PRIVACY-LITE.md) · [Google Play](PRIVACY.md) · [bkey Plus](PRIVACY-PLUS.md) · [Report a security issue](SECURITY.md)

<br>

<a id="en-download"></a>

### Download <img src="docs/icons/download.svg" width="24" height="24" align="absmiddle" alt="">

> **Official sources only:** bkey is published only on this repository's Releases, Google Play, F-Droid, IzzyOnDroid and APKPure. Copies anywhere else, including modified versions from forks, are not official and may be unsafe.

Three builds — pick the one that fits you:

| | <img src="docs/icons/dot-green.svg" width="16" height="16" align="absmiddle" alt=""> bkey | <img src="docs/icons/dot-orange.svg" width="16" height="16" align="absmiddle" alt=""> bkey for Google Play | <img src="docs/icons/dot-blue.svg" width="16" height="16" align="absmiddle" alt=""> bkey Plus |
|---|:---:|:---:|:---:|
| <sub>GIF search & image/sticker pasting</sub> | — | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> |
| <sub>In-app update checker</sub> | — | — | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> |
| <sub>Verification-code (OTP) suggestions</sub> | — | — | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""><br><sub>(optional, off by default)</sub> |
| <sub>Screenshot-to-clipboard</sub> | — | — | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> |
| <sub>Copied-text suggestion</sub> | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> | <img src="docs/icons/check.svg" width="16" height="16" align="absmiddle" alt=""> |

#### <img src="docs/icons/dot-green.svg" width="16" height="16" align="absmiddle" alt=""> bkey

<a href="https://github.com/snooptiger9/bkey-keyboard/releases/latest/download/bkey-v348.apk"><img src="docs/images/badges/dl_bkey_en.png" alt="Download bkey (APK)" height="44"></a>
&nbsp;
<a href="https://f-droid.org/packages/com.snooptiger9.bkey/"><img src="docs/images/badges/fd_bkey.png" alt="Get bkey on F-Droid" height="44"></a>
&nbsp;
<a href="https://apt.izzysoft.de/fdroid/index/apk/com.snooptiger9.bkey"><img src="docs/images/badges/izp_bkey.png" alt="Get bkey on IzzyOnDroid" height="44"></a>

#### <img src="docs/icons/dot-orange.svg" width="16" height="16" align="absmiddle" alt=""> bkey for Google Play

<a href="https://play.google.com/store/apps/details?id=com.snooptiger9.bkey"><img src="docs/images/badges/gp_bkey.png" alt="Get bkey on Google Play" height="44"></a>
&nbsp;
<a href="https://apkpure.com/p/com.snooptiger9.bkey"><img src="docs/images/badges/app_bkey.png" alt="Get bkey on APKPure" height="44"></a>

#### <img src="docs/icons/dot-blue.svg" width="16" height="16" align="absmiddle" alt=""> bkey Plus

<a href="https://github.com/snooptiger9/bkey-keyboard/releases/latest/download/bkey-plus-v348.apk"><img src="docs/images/badges/dl_plus_en.png" alt="Download bkey Plus (APK)" height="44"></a>

> [!NOTE]
> bkey Plus can also update from inside the app (Settings → **About & backup** → **Update the app**).

> [!TIP]
> Want new features early? Test versions are published as **pre-releases** on the [Releases page](https://github.com/snooptiger9/bkey-keyboard/releases). They install over your current GitHub build and keep your settings. In bkey Plus, turn on **About & backup** → **Include pre-releases** to get them as updates.

<br>

<br>

### [Build it yourself](BUILDING.md) <img src="docs/icons/wrench.svg" width="24" height="24" align="absmiddle" alt="">

<br>

<a id="en-faq"></a>

### FAQ <img src="docs/icons/help.svg" width="24" height="24" align="absmiddle" alt="">

<details>
<summary><b>Does the keyboard send anything I type to the internet?</b></summary>
<br>

No. All learning, correction and prediction happen on your device. The one exception is GIF and sticker search in the Google Play build and bkey Plus: the words you type in that search box go to KLIPY to find results. The standard bkey has no internet access at all.

</details>
<details>
<summary><b>How do I check that my APK is the original?</b></summary>
<br>

Every official build is signed with the same certificate. Run `apksigner verify --print-certs bkey.apk` and compare the SHA-256 with this one:

```
4b805884f23886f28b0ce4c53fd4b0a147c77f79d0840e964279cca75fc445d4
```

</details>
<details>
<summary><b>Where are my learned words stored, and how do I wipe them?</b></summary>
<br>

They're stored locally on your device only. In the app's settings, under the predictions-training section, the **"Clear all learned words"** button wipes them instantly.

</details>
<details>
<summary><b>Does it use a lot of battery or memory?</b></summary>
<br>

No — it's lightweight and runs fully on-device, with no background cloud processing.

</details>

<br>

<a id="en-community"></a>

### Community & bug reports <img src="docs/icons/users.svg" width="24" height="24" align="absmiddle" alt="">

- **Bug or idea:** [open an issue](https://github.com/snooptiger9/bkey-keyboard/issues/new/choose) on GitHub.
- **Question or chat:** [Discussions](https://github.com/snooptiger9/bkey-keyboard/discussions).
- **Email:** Settings → **About & backup** → **Error log** → **"Email developer"** sends crash details to **lvl60me@gmail.com**. Use the same address for anything you'd rather keep private.

<br>

<a id="en-support"></a>

### Support <img src="docs/icons/mail.svg" width="24" height="24" align="absmiddle" alt="">

If you like the project and want to support it, you can buy me a coffee on Ko-fi:

[![Support me on Ko-fi](https://img.shields.io/badge/Ko--fi-Support_bkey-FF5E5B?logo=ko-fi&logoColor=white)](https://ko-fi.com/snooptiger)

<a id="en-trademark"></a>

### Trademark & Branding <img src="docs/icons/lock.svg" width="24" height="24" align="absmiddle" alt="">

The name "bkey", the app logo, and related branding assets are excluded from the open-source code license and may not be used to name, brand, or promote any fork or derivative application without explicit permission.

---

<p align="center">Made with <img src="docs/icons/heart.svg" width="22" height="22" align="absmiddle" alt=""> — bkey</p>
