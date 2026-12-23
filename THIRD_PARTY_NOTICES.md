# Third-party notices

This file records third-party material used by bkey.

## Transliteration engine (MIT)

Ported to Java from `BornoPhonetic.kt` by Wasi Master (wmkeyboard,
https://github.com/wasi-master/wmkeyboard), licensed MIT:
Copyright (c) 2026 Wasi Master. Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions: the above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software. THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

Adapted for bkey: Java port, same package, no Android dependencies, no behaviour change.

## BSTI key mapping (CC-BY-4.0)

The opt-in fixed layout in `BstiLayout.java` follows Ekushey's **Bangla BSTI Mobile** touch layout
(https://github.com/ekushey-org/bangla-bsti-mobile), Copyright (c) 2026 Ekushey, licensed
CC-BY-4.0 (https://creativecommons.org/licenses/by/4.0/), based on the revised National Keyboard
Standard BDS 1738:2018 (BSTI). Full independent vowels and common conjuncts are exposed as
long-press overlays, so no hasanta deadkey or reordering rules are needed in this mode. The key
tables were retyped from the project's published mapping tables; no source code was copied.

## Smart-correction data (GPL-3.0)

The roman-to-roman spelling table in `app/src/main/assets/bn_phonetic_fixes.txt` is derived from `PhoneticAutoCorrectData.kt` in BornoTSF / Kiebord by Jayed Ahsan Saad (Codepotro), https://github.com/JayedAhsan/BornoTSF, SPDX-License-Identifier: GPL-3.0-or-later. bkey is distributed under GPL-3.0. The pairs were extracted mechanically; no Kotlin source was copied. The table rewrites roman input before transliteration (for example `ekta=ekoTa`), matching Borno's smart-correction behaviour.

## Bangla word list (CC-BY-SA-4.0)

`app/src/main/assets/dict_bn.txt` (14,510 words) is derived from the Bengali (`bn`) list of
hermitdave/FrequencyWords (https://github.com/hermitdave/FrequencyWords), licensed
CC-BY-SA-4.0, in its frequency order. Words were kept only if they passed the cleaning rules
described in `DICTIONARY_CREDITS.md`; the lists used there as filters are not included.
See `DICTIONARY_CREDITS.md` for the full credit.

## Extra common words (CC-BY-4.0)

The `app/src/main/assets/extra_*.txt` word lists are derived from the Leipzig Corpora Collection
(https://wortschatz.uni-leipzig.de/en/download), via the aosp-dictionaries repository of HeliBoard
(https://codeberg.org/Helium314/aosp-dictionaries), licensed CC-BY-4.0
(https://creativecommons.org/licenses/by/4.0/). Filtered as described in `DICTIONARY_CREDITS.md`.

## Emoji search keywords (Unicode-3.0)

The files in `app/src/main/assets/emoji_kw/` (one per typing language) hold emoji names and
keywords taken from the Unicode CLDR emoji annotations (CLDR 49, `cldr-annotations-full` and
`cldr-annotations-derived-full` in https://github.com/unicode-org/cldr-json), kept only for the
emoji bkey's panel shows. They are used offline for emoji search.

```
UNICODE LICENSE V3

COPYRIGHT AND PERMISSION NOTICE

Copyright © 2015-2024 Unicode, Inc.

NOTICE TO USER: Carefully read the following legal agreement. BY
DOWNLOADING, INSTALLING, COPYING OR OTHERWISE USING DATA FILES, AND/OR
SOFTWARE, YOU UNEQUIVOCALLY ACCEPT, AND AGREE TO BE BOUND BY, ALL OF THE
TERMS AND CONDITIONS OF THIS AGREEMENT. IF YOU DO NOT AGREE, DO NOT
DOWNLOAD, INSTALL, COPY, DISTRIBUTE OR USE THE DATA FILES OR SOFTWARE.

Permission is hereby granted, free of charge, to any person obtaining a
copy of data files and any associated documentation (the "Data Files") or
software and any associated documentation (the "Software") to deal in the
Data Files or Software without restriction, including without limitation
the rights to use, copy, modify, merge, publish, distribute, and/or sell
copies of the Data Files or Software, and to permit persons to whom the
Data Files or Software are furnished to do so, provided that either (a)
this copyright and permission notice appear with all copies of the Data
Files or Software, or (b) this copyright and permission notice appear in
associated Documentation.

THE DATA FILES AND SOFTWARE ARE PROVIDED "AS IS", WITHOUT WARRANTY OF ANY
KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF
THIRD PARTY RIGHTS.

IN NO EVENT SHALL THE COPYRIGHT HOLDER OR HOLDERS INCLUDED IN THIS NOTICE
BE LIABLE FOR ANY CLAIM, OR ANY SPECIAL INDIRECT OR CONSEQUENTIAL DAMAGES,
OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS,
WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,
ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THE DATA
FILES OR SOFTWARE.

Except as contained in this notice, the name of a copyright holder shall
not be used in advertising or otherwise to promote the sale, use or other
dealings in these Data Files or Software without prior written
authorization of the copyright holder.

SPDX-License-Identifier: Unicode-3.0
```

## Material Symbols icons (Apache-2.0)

The `app/src/main/res/drawable/ms_*.xml` icons are Google's Material Symbols (Rounded style), from
https://github.com/google/material-design-icons, licensed Apache-2.0
(https://www.apache.org/licenses/LICENSE-2.0). Used unchanged apart from removing the default
tint, so bkey can color them for each theme.

## Clicky switch key sound (CC0-1.0)

`app/src/main/res/raw/tap_clicky.wav` is one key press cut from "Typing on a keyboard" by
samsterbirdies (https://freesound.org/people/samsterbirdies/sounds/489424/), released under
CC0 1.0 (https://creativecommons.org/publicdomain/zero/1.0/). Trimmed, filtered and leveled.

## Deep clicky key sound (CC0-1.0)

`app/src/main/res/raw/tap_clicky_deep.wav` is one key press and its key-up cut from "Computer
Keyboard - typing sounds.wav" by yottasounds (https://freesound.org/s/380135/), released under
CC0 1.0 (https://creativecommons.org/publicdomain/zero/1.0/). Trimmed and leveled, otherwise unchanged.
