# Dictionary credits
app/src/main/assets/dict_ar.txt, dict_en.txt, dict_es.txt, dict_fr.txt and dict_hi.txt are derived from the
OpenSubtitles-based frequency lists of hermitdave/FrequencyWords
(https://github.com/hermitdave/FrequencyWords), licensed CC-BY-SA-4.0. Lists were filtered
(length, characters) and re-ranked. dict_es.txt and dict_fr.txt (letters only, a short list of vulgar words removed) have not been fully filtered for profanity the way
dict_ar.txt and dict_en.txt were. For dict_es.txt, 112 more vulgar and offensive words and their forms were removed by hand, using the
Spanish list of https://github.com/LDNOOBW/List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words (CC-BY-4.0) as a starting point;
the list was used only as a filter and is not included.
A further pass removed vulgar words, slurs and their forms by hand from dict_en.txt (89), dict_fr.txt (33), dict_hi.txt (13), dict_ar.txt (3) and dict_ur.txt (3); dict_id.txt and dict_bn.txt were checked and left unchanged. This is manual curation and not a complete filter.

dict_hi.txt (Hindi, Devanagari) combines two sources: the Hindi list of the same FrequencyWords
project (CC-BY-SA-4.0), keeping only Devanagari words that appear at least three times or are also
in the spell-checker list below, and stems from the GNU Aspell Hindi dictionary by the
Janabhaaratii team (GPL), as converted to Hunspell by Laszlo Nemeth
(https://github.com/LibreOffice/dictionaries/tree/master/hi_IN), limited to 5-10 character
words. Obvious vulgar words were removed. Because this list is smaller than the English and
Spanish ones, Hindi is only auto-corrected for a short list of certain misspellings.

dict_es.txt and dict_fr.txt were later checked against the Hunspell spell-checker dictionaries of
LibreOffice (https://github.com/LibreOffice/dictionaries, es_ES/es_MX and fr_FR): words they do not
accept (English names and words from subtitles, misspellings without accents, French words glued
without their apostrophe) were removed and replaced by the next most frequent accepted words of the
same FrequencyWords lists, so each list keeps its size. The spell-checker dictionaries were only used
as a filter and are not included. Common French elisions (c'est, j'ai, d'accord...) were added.

dict_ur.txt (Urdu) combines the word frequencies of the Makhzan corpus
(https://github.com/zeerakahmed/makhzan, statistics under the MIT license, Copyright (c) Zeerak
Ahmed), a curated corpus of edited Urdu text, with the Urdu list of the same FrequencyWords project
(CC-BY-SA-4.0) for everyday conversational words. Vowel marks were removed, known word-breaking
errors of the corpus were dropped, only Urdu letters were kept, and obvious vulgar words were removed.
The most common word pairs of Makhzan seed the next-word suggestions. Because this list is smaller,
Urdu, like Hindi, is not auto-corrected; its words show as suggestions.

dict_id.txt (Indonesian) is derived from the Indonesian (id) list of the same FrequencyWords project
(CC-BY-SA-4.0), in frequency order, and kept only words that passed three rules: (1) lowercase
letters a-z only, 2 to 20 letters, seen at least 5 times; (2) accepted by the Hunspell Indonesian
dictionary of LibreOffice (hunspell-id, LGPL-3.0) and also found, alone or with a -ku/-mu/-nya/-lah/
-kah/-pun ending, in the public-domain Indonesian Wordlist (https://github.com/za/id-wordlist);
(3) not a vulgar, offensive or sexual word (checked against the MIT-licensed indonesian-badwords list,
https://github.com/drizki/indonesian-badwords, plus a hand-made list), and not an English word that
is more common in English than in Indonesian subtitles. Names and two-letter abbreviations were
removed. Words the rules were unsure about were dropped, so the list is smaller but clean. The
spell-checker and word lists were only used as filters and are not included. Like Hindi and Urdu,
Indonesian is not auto-corrected; its words show as suggestions.
dict_bn.txt (Bangla) is derived from the Bengali (bn) list of the same FrequencyWords project
(CC-BY-SA-4.0), in its frequency order, and cleaned with the same three rules as Indonesian; any
word the rules were unsure about was dropped:
1. Form: Bengali letters only, 2 to 20 characters, seen at least 5 times.
2. Validity: accepted by the LibreOffice bn_BD Hunspell dictionary (GPL-2.0) and also found in the
   Bengali word lists of https://github.com/MinhasKamal/BengaliDictionary (GPL-3.0), with common
   endings removed. A short list of very common words that only one of the two lists knows
   (for example অবশ্যই, কেবল, হঠাৎ) was added after a manual check.
3. Safety: vulgar and offensive words, and words built on them, were dropped, using the Bengali lists
   of https://github.com/readme-SVG/Banned-words (Apache-2.0) and
   https://github.com/4troDev/profanity.csv (MIT) as a starting point.
These lists were used only as filters and are not included. Words are stored with য়, ড় and ঢ়
written as two characters, the way the phonetic keyboard types them. As with Hindi and Urdu, Bangla
is not auto-corrected: its words show as suggestions. 10,490 more words were added below these, up to
25,000: the most frequent Bengali words of wordfreq (data CC-BY-SA-4.0) that also appear in the
Leipzig-based Bengali list described under "Extra common words", are accepted by the same Hunspell
dictionary, and are found, alone or with a common ending, in the same Bengali word lists and in their
English-Bengali dictionaries. Names of people and offensive words were dropped.
EnglishTypos.java (English auto-correct fixes) is derived from Wikipedia's "Lists of common
misspellings/For machines" (https://en.wikipedia.org/wiki/Wikipedia:Lists_of_common_misspellings/For_machines),
licensed CC-BY-SA-4.0. Only entries with a single lowercase correction were kept, and only when the
misspelling is rejected by both the en_US and en_GB Hunspell dictionaries of LibreOffice, is not a
word in any bundled dictionary, and its correction is accepted by both Hunspell dictionaries and is
in dict_en.txt. Only misspellings that actually appear in English text (per the wordfreq word
lists, https://github.com/rspeer/wordfreq) are kept, and none that is a word in another bundled
language. The Hunspell dictionaries and word lists were only used as filters and are not included.

AccentExceptions.java lists Spanish and French words written without accents that are real words
on their own. It was built by checking the unaccented forms of accented dictionary words against
the Hunspell dictionaries of LibreOffice (all Spanish regional variants, and French); the
dictionaries were only used as a filter and are not included.

dict_pt.txt (Portuguese, Portugal) and dict_pt_br.txt (Portuguese, Brazil) are derived from the pt and
pt_br lists of the same FrequencyWords project (CC-BY-SA-4.0), in frequency order, and cleaned with
the same three rules as Indonesian; any word the rules were unsure about was dropped:
1. Form: Portuguese letters only (a-z and á à â ã é ê í ó ô õ ú ü ç), 2 to 20 letters (plus the
   one-letter words a, e, o, é and à), seen at least 5 times, no hyphenated forms.
2. Validity: accepted by the LibreOffice Hunspell dictionary of that variant (pt_PT by Natura,
   GPL/LGPL/MPL; pt_BR by the VERO project, LGPL-3.0/MPL) and also present in the Portuguese data of
   wordfreq (https://github.com/rspeer/wordfreq, data CC-BY-SA-4.0).
3. Safety: vulgar, sexual and offensive words and their forms were dropped, using the Portuguese list
   of https://github.com/LDNOOBW/List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words (CC-BY-4.0)
   as a starting point plus a hand-made list; words that are ordinary in Portugal but vulgar or
   slurs in Brazil were removed from the Brazilian list only. English words that are more than 12
   times as common in English, two-letter abbreviations and names (checked with the proper nouns of
   both Hunspell dictionaries and https://github.com/dominictarr/random-name) were removed.
These dictionaries and lists were used only as filters and are not included. Portuguese is not
silently auto-corrected except for a word typed without its accents (PortugueseTypos.java: "nao" ->
"não"), listed only when the accent-less form is rejected by both Hunspell dictionaries; other words
show as suggestions.

dict_ru.txt (Russian) is derived from the Russian (ru) list of the same FrequencyWords project
(CC-BY-SA-4.0), in frequency order, and cleaned with the same three rules as Indonesian; any word
the rules were unsure about was dropped:
1. Form: Russian letters only (а-я and ё), 2 to 20 letters (plus the one-letter words а, в, и, к,
   о, с, у and я), seen at least 5 times; words with no vowel (abbreviations) were removed.
2. Validity: accepted by the LibreOffice ru_RU Hunspell dictionary (Alexander I. Lebedev,
   BSD-style license) in lower case, which also leaves out names, and also present in the word list
   of https://github.com/danakt/russian-words.
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped using a
   hand-made list of stems, and ordinary words that only contain such a stem by chance (for
   example "команда", "страх", "себе") were checked and kept.
These lists were used only as filters and are not included. Russian is not silently auto-corrected
except for the certain misspellings in RussianTypos.java (for example "здраствуйте" ->
"здравствуйте"); other words show as suggestions.

dict_de.txt (German) is derived from the German (de) list of the same FrequencyWords project
(CC-BY-SA-4.0), in frequency order, limited to the 30,000 most common words, and cleaned with the
same three rules as Indonesian; any word the rules were unsure about was dropped:
1. Form: German letters only (a-z, ä, ö, ü and ß), 2 to 20 letters, seen at least 5 times, at
   least one vowel, no letter three times in a row.
2. Validity: accepted by the LibreOffice de_DE Hunspell dictionary (igerman98 by Björn Jacke and
   frami, GPL-2.0/GPL-3.0) and also present in the German data of wordfreq. Nouns get their capital
   back: a word Hunspell only accepts with a capital is stored that way ("Haus"). For a word that is
   right both ways ("Leben", "leben"), the capital is kept only when the Universal Dependencies
   German treebanks (UD_German-HDT and UD_German-GSD, CC-BY-SA-4.0) write it with a capital in the
   middle of a sentence nearly every time; spoken verb forms and adverbs were checked by hand.
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped, using the
   German list of https://github.com/LDNOOBW/List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words
   (CC-BY-4.0) as a starting point plus a hand-made list of stems; ordinary words that only contain
   such a stem by chance (for example "Warschau", "Haarschnitt", "mitunter") were checked and kept.
   English words that are clearly more common in English, two-letter abbreviations and names of
   people (checked with the Hunspell entries, the treebanks and
   https://github.com/dominictarr/random-name) were removed.
These dictionaries, treebanks and lists were used only as filters and are not included. German is
not silently auto-corrected except for the certain misspellings in GermanTypos.java (for example
"standart" -> "Standard", "daß" -> "dass"); each was checked twice, with Hunspell (de_DE, de_AT,
de_CH and en_US) and again with a second spell-checker engine, so Swiss and Austrian spellings
are never changed. Other words show as suggestions.

dict_fa.txt (Persian) is ranked by the Persian (fa) frequencies of wordfreq (by Robyn Speer,
data CC-BY-SA-4.0) together with the Persian list of the same FrequencyWords project
(CC-BY-SA-4.0), limited to the 25,000 most common words, and cleaned with the same three rules as
Indonesian; any word the rules were unsure about was dropped:
1. Form: Persian letters only (Arabic ي and ك written as ی and ک), 2 to 20 letters, seen at least 5
   times, no letter three times in a row. Words keep their half-space (می‌خواهم, کتاب‌ها) where
   that is the standard spelling.
2. Validity: accepted by the Lilak Persian Hunspell dictionary (by Mostafa Sedaghat Joo,
   Apache-2.0) and also present in both frequency lists; a word found in only one list was kept
   only when it is a known word plus a common Persian ending.
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped, using the
   Persian list of https://github.com/LDNOOBW/List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words
   (CC-BY-4.0) and https://github.com/amirshnll/Persian-Swear-Words (Apache-2.0) as a starting
   point; ordinary words that only contain such a stem by chance (for example "مسکونی", "تخمین",
   "چسب") were checked and kept. Names of people were removed with the Universal Dependencies
   Persian treebanks (UD_Persian-PerDT, CC-BY-SA-4.0, and UD_Persian-Seraji, CC-BY-SA-4.0);
   countries, cities, months and common words those treebanks tag as names were kept.
The Persian next-word pairs in PredictionEngine.java are everyday phrases plus the most common word
pairs of the same two treebanks. These dictionaries, treebanks and lists were used only as filters
and are not included. Persian is not silently auto-corrected except for the certain misspellings
in FarsiTypos.java (for example "خاهش" -> "خواهش", "گزشته" -> "گذشته"); each was checked twice,
with Lilak, wordfreq and every dictionary of the keyboard, then again by reading each pair. Other
words show as suggestions.

dict_tr.txt (Turkish) comes from the Turkish list of the same FrequencyWords project (CC-BY-SA-4.0),
limited to the 25,000 most common words, and cleaned with the same three rules as Indonesian; any
word the rules were unsure about was dropped:
1. Form: Turkish letters only, 2 to 20 letters, seen at least 5 times, no letter three times in a
   row. Capital İ and I were lowered the Turkish way (İ → i, I → ı) before counting.
2. Validity: accepted by the Turkish Hunspell dictionary (by Harun Reşit Zafer, MIT) and also found
   in the Turkish frequencies of wordfreq (by Robyn Speer, data CC-BY-SA-4.0). Spellings without
   ç ğ ı ö ş ü ("simdi") were dropped when the Turkish spelling is far more common.
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped (ordinary
   words that only contain such a stem by chance, like "eksiktir", were kept), along with English
   words that are more common in English than in Turkish and first names. Country, city and
   language names are kept with their capital (Türkiye, İstanbul, Türkçe).
These lists were used only as filters and are not included. Turkish is not silently auto-corrected
except for the certain misspellings in TurkishTypos.java (for example "herkez" -> "herkes",
"yanlız" -> "yalnız"); each was checked twice, with Hunspell and every dictionary of the keyboard,
then again by reading each pair. Words typed without ç ğ ı ö ş ü show the Turkish spelling as a
suggestion.

dict_fil.txt (Filipino) is ranked by the Filipino frequencies of wordfreq (by Robyn Speer, data
CC-BY-SA-4.0), because the Tagalog subtitle list of FrequencyWords is too small. A word is kept only
if it is also in the Tagalog word list of aspell-tl / hunspell-tl (by Ramil Sagum and Kevin P.
Scannell, GPL, from jmalonzo/tl-wordlist), written there in small letters (names are capitalised
there and were left out). The list then had vulgar and offensive words and their forms removed,
English words that are more common in English than in Filipino removed, and Spanish words that are
not used in Filipino or first names dropped. Any word the rules were unsure about was dropped, so
the first part of the list is about 11,800 words. About 6,000 more were added below them, under the same safety rules: words
of the tl-wordlist also found in the word list of https://github.com/raymelon/tagalog-dictionary-scraper
(GPL-3.0), words of that second list also seen in wordfreq, and forms in the tl-wordlist whose root is in
either list. A few country and place names are kept with their capital
(Pilipinas, Maynila, Cebu). These lists were used only as filters and are not included. About 70
everyday words (iba't, uusapan, diskarte) were added by hand. Filipino is never silently auto-corrected
for doubled or swapped letters: spellings vary a lot ("kasi/kase"), and English words are mixed in.
dict_it.txt (Italian) comes from the Italian list of the same FrequencyWords project (CC-BY-SA-4.0),
limited to the 25,000 most common words, and cleaned with the same three rules as Indonesian; any
word the rules were unsure about was dropped:
1. Form: Italian letters only (with à è é ì ò ù), 1 to 20 letters, seen at least 5 times, no letter
   three times in a row. Single letters are kept only when they are words (a, e, è, i, o).
2. Validity: accepted by the Italian Hunspell dictionary of LibreOffice (by Gianluca Turconi, Davide
   Prina, Andrea Pescetti and LibreItalia, GPL-3.0) and also found in the Italian frequencies of
   wordfreq (by Robyn Speer, data CC-BY-SA-4.0). Spellings without their accent ("perche", "piu")
   are rejected by Hunspell, so they are not in the list.
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped, using the
   Italian list of https://github.com/LDNOOBW/List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words
   (CC-BY-4.0) as a starting point; ordinary words on that list ("pesce", "regina", "scopa") and
   words that only contain such a stem by chance ("orecchioni", "stronzio") were not counted. English words
   that are more common in English than in Italian were dropped, along with first names. Country
   and city names and a few feasts are kept with their capital (Italia, Roma, Natale).
These lists were used only as filters and are not included. Italian is not silently auto-corrected
except for the certain misspellings in ItalianTypos.java (for example "perchè" -> "perché",
"propio" -> "proprio"); each was checked twice, with Hunspell, wordfreq and dict_it.txt, then again
by reading each pair. Words typed without their accent show the accented word as a suggestion.
The Italian next-word pairs in PredictionEngine.java are everyday phrases.
dict_ms.txt (Malay) comes from the Malay list of the same FrequencyWords project (CC-BY-SA-4.0),
cleaned with the same three rules as Indonesian; any word the rules were unsure about was dropped,
so the first part of the list keeps about 12,700 words:
1. Form: plain Latin letters, 2 to 20 letters, seen at least 5 times, no letter three times in a row.
2. Validity: accepted by the MyEja Malay Hunspell dictionary (https://github.com/xanda/MyEja,
   GPL) and also found in the Malay frequencies of wordfreq (by Robyn Speer, data CC-BY-SA-4.0).
   Indonesian-only and slang spellings that Hunspell rejects are not in the list. Three everyday
   words missing from Hunspell were added back by hand (keretapi, temujanji, jom).
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped, using the
   same lists as Indonesian plus Malay-only words; words that only contain such a stem by chance
   ("ganjaran", "keizinan") were kept. English words that are more common in English than in Malay
   were dropped. Country names and a few others are kept with their capital (Malaysia, Allah, Islam).
About 4,500 more words were added below these, all accepted by the same Hunspell dictionary and either found
in the Malay frequencies of wordfreq or seen at least 5 times in the Malay subtitle list, with the same safety rules.
These lists were used only as filters and are not included. Malay is not auto-corrected silently and
has no typo list; words still show as suggestions. The Malay next-word pairs in PredictionEngine.java
are everyday phrases.
dict_pl.txt (Polish) comes from the Polish list of the same FrequencyWords project (CC-BY-SA-4.0),
cleaned with three rules; any word the rules were unsure about was dropped, so the list keeps
19,996 words:
1. Form: Polish letters only, up to 20 letters, seen at least 5 times, no letter three times in a
   row; words of one or two letters only from a short checked list (w, z, na, że, co...).
2. Validity: accepted by the LibreOffice Polish Hunspell dictionary (pl_PL, from the sjp.pl project)
   and also found in the Polish frequencies of wordfreq (by Robyn Speer, data CC-BY-SA-4.0).
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped; words that
   only contain such a stem by chance were kept. English words that are more common in English than
   in Polish were dropped.
These lists were used only as filters and are not included. PolishTypos.java fixes everyday
misspellings ("wogóle" -> "w ogóle", "napewno" -> "na pewno", "ktury" -> "który") and common words
typed without their Polish letters ("dziekuje" -> "dziękuję") only when that word is the one
spelling Hunspell accepts. Each pair was checked twice: the typo is rejected by Hunspell and is not a
word in any of the keyboard's dictionaries while the fix is accepted, then again by reading each
pair; two-letter words are never changed. Other words are not auto-corrected silently and show as
suggestions. The Polish next-word pairs in PredictionEngine.java are everyday phrases.
dict_nl.txt (Dutch) comes from the Dutch list of the same FrequencyWords project (CC-BY-SA-4.0),
cleaned with three rules; any word the rules were unsure about was dropped, so the list keeps
19,994 words:
1. Form: Dutch letters only (with é è ë ï ü), up to 20 letters, seen at least 5 times, no letter
   three times in a row; words of one or two letters only from a short checked list (u, de, ik, je...).
2. Validity: found in the OpenTaal Dutch word list (https://github.com/OpenTaal/opentaal-wordlist,
   BSD / CC-BY-3.0) and also in the Dutch frequencies of wordfreq (by Robyn Speer, data CC-BY-SA-4.0).
3. Safety: vulgar, sexual and offensive words were dropped (checked against the Dutch list of
   LDNOOBW and by reading). English words that are more common in English than in Dutch and first
   names were dropped; country, city and language names keep their capital (Nederland, Frans).
These lists were used only as filters and are not included. DutchTypos.java fixes everyday
misspellings ("mischien" -> "misschien", "nogsteeds" -> "nog steeds", "zowiezo" -> "sowieso") and
common words typed without their accents ("ideeen" -> "ideeën") only when that word is the one
spelling OpenTaal accepts. Each pair was checked twice: the typo is not in OpenTaal and is not a word in any of the keyboard's
dictionaries while the fix is in the Dutch list, then again by reading each pair; two-letter words
are never changed. Other words are not auto-corrected silently and show as suggestions ("cafe"
shows "café"). The Dutch next-word pairs in PredictionEngine.java are everyday phrases.
dict_uk.txt (Ukrainian) comes from the Ukrainian list of the same FrequencyWords project
(CC-BY-SA-4.0), with the everyday words that list misses (України, український, words with an
apostrophe) taken from the Ukrainian frequencies of wordfreq; it was cleaned with three rules and any
word the rules were unsure about was dropped, so the list keeps 19,994 words:
1. Form: Ukrainian letters only (with ґ є і ї and the apostrophe), seen at least 5 times; words that
   lost their apostrophe in the source get it back only when exactly one place for it is accepted.
2. Validity: accepted by the Ukrainian Hunspell dictionary of LibreOffice (uk_UA, MPL 1.1) and also
   found in the Ukrainian frequencies of wordfreq. Words that are much more common in Russian than in
   Ukrainian were dropped.
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped; words that
   only contain such a stem by chance were kept. Names of the country, cities and God keep their
   capital (Україна, Київ); names of people and words used as ethnic slurs were dropped.
These lists were used only as filters and are not included. UkrainianTypos.java fixes everyday words
typed without their apostrophe ("обовязково" -> "обов'язково", "компютер" -> "комп'ютер") only when the
word without it is rejected by the Ukrainian and the Russian Hunspell dictionaries, is never seen as
a Russian word and is not a word in any of the keyboard's dictionaries; each pair was checked twice.
Other words are not auto-corrected silently and show as suggestions. The Ukrainian next-word pairs in
PredictionEngine.java are everyday phrases.
dict_ro.txt (Romanian) comes from the Romanian list of the same FrequencyWords project
(CC-BY-SA-4.0), with the old cedilla letters (ş ţ) written as the standard comma letters (ș ț). It
was cleaned with three rules and any word the rules were unsure about was dropped, so the list keeps
19,895 words:
1. Form: Romanian letters only (with ă â î ș ț), seen at least 5 times.
2. Validity: accepted by the Romanian Hunspell dictionary of LibreOffice (ro_RO, by the Rospell
   team, MPL 1.1 / LGPL / GPL) and found in the Romanian frequencies of wordfreq. Words typed without
   their diacritics (asa, pana) were dropped when the form with diacritics is clearly the common one.
3. Safety: vulgar, sexual and offensive words and slurs were dropped. Names of the country, cities
   and God keep their capital (România, București).
These lists were used only as filters and are not included. RomanianTypos.java fixes the 250 most
used words typed without their diacritics ("stiu" -> "știu", "multumesc" -> "mulțumesc") only when the plain
form is rejected by the Romanian Hunspell dictionary, is not a word in any of the keyboard's
dictionaries and only one word gives it; each pair was checked twice. Other words typed without
diacritics are not changed silently and show the form with diacritics as a suggestion. The Romanian
next-word pairs in PredictionEngine.java are everyday phrases.
dict_cs.txt (Czech) comes from the Czech list of the same FrequencyWords project (CC-BY-SA-4.0). It
was cleaned with three rules and any word the rules were unsure about was dropped, so the list keeps
20,000 words:
1. Form: Czech letters only (with á č ď é ě í ň ó ř š ť ú ů ý ž), seen at least 5 times.
2. Validity: accepted by the Czech Hunspell dictionary of LibreOffice (cs_CZ, GPL) and found in the
   Czech frequencies of wordfreq; words much more common in Slovak were dropped. Words typed without
   their marks (dekuji, muzu) are rejected by Hunspell, so they are not in the list.
3. Safety: vulgar, sexual and offensive words, slurs and personal names were dropped. Names of the
   country, cities and God keep their capital (Česko, Praha, Bůh).
These lists were used only as filters and are not included. CzechTypos.java fixes the 250 most used
words typed without their marks ("dekuji" -> "děkuji", "protoze" -> "protože") only when the plain
form is rejected by the Czech Hunspell dictionary, is not a word in any of the keyboard's
dictionaries nor common in another language, and only one word gives it; each pair was checked
twice. Other words typed without marks are not changed silently and show the form with marks as a
suggestion. The Czech next-word pairs in PredictionEngine.java are everyday phrases.
dict_ca.txt (Catalan) comes from the Catalan list of the same FrequencyWords project (CC-BY-SA-4.0). It
was cleaned with three rules and any word the rules were unsure about was dropped, so the list keeps
15,000 words:
1. Form: Catalan letters only (with à è é í ï ò ó ú ü ç and the middle dot of l·l), seen at least 5
   times. Words with l·l (col·legi, pel·lícula) were taken from the Catalan frequencies of wordfreq.
2. Validity: accepted by the Catalan Hunspell dictionary of LibreOffice (Softcatalà, GPL/LGPL) and
   found in the Catalan frequencies of wordfreq; words much more common in Spanish or English were
   dropped. Words typed without their accents (perque, tambe) are rejected by Hunspell, so they are
   not in the list.
3. Safety: vulgar, sexual and offensive words, slurs and personal names were dropped. Names of
   places and feasts keep their capital (Catalunya, Barcelona, València, Nadal).
These lists were used only as filters and are not included. CatalanTypos.java fixes 200 common words
typed without their accents ("perque" -> "perquè", "tambe" -> "també") only when the plain form is
rejected by the Catalan Hunspell dictionary, is not a word in any of the keyboard's dictionaries nor
common in another language (Spanish "facil" and Portuguese "aqui" stay as typed), and only one word
gives it. Words like "mes"/"més" or "que"/"què" are never changed silently and show the other form as
a suggestion. extra_ca.txt holds common Catalan words that dict_ca.txt lacks, taken from the 25,000
most common words of the Catalan frequencies of wordfreq (data CC-BY-SA-4.0) and kept only when the
Catalan Hunspell dictionary accepts them, with the same safety rules; they are only used as known
words, ranked below every word of the main list. The Catalan next-word pairs in PredictionEngine.java
are everyday phrases.
dict_sv.txt (Swedish) comes from the Swedish list of the same FrequencyWords project (CC-BY-SA-4.0). It
was cleaned with three rules and any word the rules were unsure about was dropped, so the list keeps
15,000 words:
1. Form: Swedish letters only (with å ä ö and é), seen at least 5 times, no more than 20 letters.
2. Validity: accepted by the Swedish Hunspell dictionary of LibreOffice (Göran Andersson, LGPL-3.0,
   taken from wooorm/dictionaries) and found in the Swedish frequencies of wordfreq; words much more
   common in English, Norwegian or Danish were dropped, and so were short abbreviations. Words typed
   without their Å Ä Ö (varfor, nagot) are rejected by Hunspell, so they are not in the list.
3. Safety: vulgar, sexual and offensive words, slurs and personal names were dropped. Names of
   places keep their capital (Sverige, Stockholm, Göteborg, Malmö).
These lists were used only as filters and are not included. SwedishTypos.java fixes 466 common words
typed without their Å Ä Ö ("varfor" -> "varför", "ocksa" -> "också") only when the plain form is
rejected by the Swedish Hunspell dictionary, is not a word in any of the keyboard's dictionaries nor
common in another language, and only one word gives it. Words like "for"/"för" or "har"/"här" are
never changed silently and show the other form as a suggestion. extra_sv.txt holds common Swedish
words that dict_sv.txt lacks, taken from the 25,000 most common words of the Swedish frequencies of
wordfreq (data CC-BY-SA-4.0) and kept only when the Swedish Hunspell dictionary accepts them, with
the same safety rules; they are only used as known words, ranked below every word of the main list.
The Swedish next-word pairs in PredictionEngine.java are everyday phrases.
dict_sw.txt (Swahili) comes from the word list of the Swahili web corpus swa_community_2017 of the
Leipzig Corpora Collection (https://corpora.uni-leipzig.de, downloads under CC BY 4.0). It was cleaned
with three rules and any word the rules were unsure about was dropped, so the list keeps about 15,200
words:
1. Form: plain Latin letters only (no q or x), 2 to 20 letters, seen at least 5 times, and written in
   lower case more often than with a capital (names are dropped).
2. Validity: accepted by the Swahili Hunspell dictionary of LibreOffice (sw_TZ, Jason M Githeko,
   LGPL-2.1) and also found in the Swahili Wikipedia corpus of the Leipzig Corpora Collection
   (swa_wikipedia_2021). Words much more common in English were dropped, and so were misspellings of a
   far more common word (one letter added, dropped or swapped) unless checked by hand to be a real
   word.
3. Safety: vulgar, sexual and offensive words and slurs were dropped.
These lists were used only as filters and are not included. About 30 everyday conversation words that
news text rarely holds (asante, samahani, hujambo, ninakupenda...) were added by hand.
SwahiliTypos.java fixes 218 misspellings of everyday words found in the same web corpus ("ambyo" ->
"ambayo", "srikali" -> "serikali"); each one is rejected by the Swahili Hunspell dictionary, is not a
word in any of the keyboard's dictionaries nor seen in English, comes from one word only, and was
checked by hand so that other forms of a verb are never listed. The Swahili next-word pairs in
PredictionEngine.java are everyday phrases.
dict_el.txt (Greek) comes from the Greek (el) list of the same FrequencyWords project (CC-BY-SA-4.0),
in frequency order, and keeps the 15,000 most frequent words that passed three rules; any word the
rules were unsure about was dropped:
1. Form: Greek letters only (with the tonos and dialytika), at most 20 letters, seen at least 5 times;
   ς only at the end of a word and σ never there. Single letters are kept only when they are words
   (ο, η, ή, ω), and two-letter pieces of elided words (απ, γι, δω...) were dropped.
2. Validity: accepted by the Greek Hunspell dictionary of LibreOffice (el_GR, MPL 1.1/GPL 2.0/LGPL 2.1).
   Words it only accepts with a capital are mostly names and were dropped, except checked days, months,
   holidays, countries, cities and peoples, which keep their capital (Ελλάδα, Αθήνα, Σάββατο).
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped by hand; words
   that only contain such a stem by chance were kept (γάμος, μαλακός).
These lists were used only as filters and are not included. GreekTypos.java adds the tonos to an
everyday word (from the 3,000 most used) typed without it ("ευχαριστω" -> "ευχαριστώ") only when the
form without the tonos is rejected by the Greek Hunspell dictionary even with a capital, is not a word
of the Greek list, and the list holds no other word with the same letters (so "αλλα", which could be
αλλά or άλλα, is never changed). Other words are not auto-corrected silently and show as suggestions.
The Greek next-word pairs in PredictionEngine.java are everyday phrases.
dict_vi.txt (Vietnamese) holds 20,000 words in frequency order: about 5,200 single syllables and 14,800 words
of two to four syllables written apart ("cảm ơn", "gia đình"). They were counted in the Vietnamese subtitles of
OpenSubtitles v2018 (http://www.opensubtitles.org/, from OPUS, https://opus.nlpl.eu/), the source of the
FrequencyWords lists, and kept only when they passed three rules; any word the rules were unsure about was dropped:
1. Form: every syllable is a possible Vietnamese syllable (consonants, vowels, ending and tone), seen at least 5
   times. The tone is written in one place only (hòa, thúy).
2. Validity: a syllable is accepted by the Vietnamese Hunspell dictionary of LibreOffice (vi_VN,
   by Ivan Garcia and Nguyễn Xuân Minh, GPL-2.0) or is in two dictionaries; a longer word is in at least two of three dictionaries: the word list of
   Hồ Ngọc Đức (https://github.com/duyet/vietnamese-wordlist, GPL), tudientv and the Vietnamese Wiktionary
   (both as listed in https://github.com/undertheseanlp/dictionary).
3. Safety: vulgar, sexual and offensive words and the words built on them were dropped by hand, and so were names,
   except checked countries, cities and holidays, which keep their capital (Việt Nam, Hà Nội).
These lists were used only as filters and are not included. The words of several syllables also give
next-word suggestions, after those of pairs_vi.txt (see "Next-word pairs"). VietnameseTypos.java fixes ươ written uơ ("nguời" -> "người") and syllables ending in c, ch, p
or t without the tone they must have ("viêc" -> "việc"), only when one word has those letters and Hunspell rejects the wrong
form. Words typed without any mark are never changed silently and show the marked words as suggestions.
keytypos_xx.txt (German, Portuguese, Brazilian Portuguese, Indonesian, Turkish, Italian, Malay,
Polish, Dutch, Ukrainian, Romanian, Czech, Catalan, Swedish, Swahili, Greek, Filipino, Russian, Persian, Vietnamese) are slips onto a neighbouring key in the 100 most common everyday words
(5 letters or more) of each language's own list, made from the keyboard's own key positions. A slip
is kept only when it is not a word in any of the keyboard's dictionaries, is rejected by the
language's Hunspell dictionary (the Tagalog word list for Filipino, OpenTaal for Dutch; Ukrainian slips are also rejected by the
Russian one) even with a capital letter, is
never seen as a word in wordfreq (in the language or in English; for Swahili, in its two Leipzig corpora), is not one letter away from any
other word of the language, and comes from one word only. The first letter is never changed.

## Hinglish

app/src/main/assets/dict_hi_latn.txt and extra_hi_latn.txt (Hindi in Latin letters) take their order from dict_hi.txt
(see above) and their spellings from the Dakshina dataset of Google Research
(https://github.com/google-research-datasets/dakshina, CC-BY-SA-4.0), where native speakers wrote Hindi words in Latin
letters. A word was kept only if it passed the three rules:
1. Form: letters a-z only, and the spelling matches the sounds of the Hindi word letter by letter.
2. Validity: the Hindi word is also known to wordfreq, and at least two people wrote it that way (or it is also in the
   Aksharantar dataset, https://github.com/AI4Bharat/IndicXlit).
3. Safety: no crude or sexual words, no names of people, and no English words written by sound, all checked by hand.
   Names were found with Aksharantar and the names-dataset package, used only as filters.
The usual chat spellings (theek, zindagi, kyun) and about 160 spoken forms were added by hand. Other known spellings
(nhi, thik, jindagi) are in extra_hi_latn.txt: never suggested and never changed. pairs_hi_latn.txt is pairs_hi.txt in
these spellings plus everyday phrases written by hand, and emoji_kw/hi_latn.txt is the Hindi and English CLDR lists.

## Next-word pairs

app/src/main/assets/pairs_xx.txt hold words that often follow each other: 500 pairs for each language and 5,000 for
Vietnamese, whose words are written as separate syllables. They were counted in the subtitles of OpenSubtitles
(http://www.opensubtitles.org/, v2024 from OPUS, https://opus.nlpl.eu/; v2018 for Vietnamese) and, so that a pair has to be
common outside films too, in the sentences of Tatoeba (https://tatoeba.org, CC-BY 2.0 FR) and the TED talks of TED2020
(from OPUS); for Swahili, Filipino, Urdu, Malay and Hindi also in the web sentences of CCMatrix (from OPUS), because many of
their subtitles are machine translations. Only the most frequent pairs were kept, at most three for each word (six for
Vietnamese), both words are in the language's own list above, and offensive or violent pairs were dropped by hand.

## Extra common words (CC-BY-4.0)

app/src/main/assets/extra_xx.txt (Arabic, English, Spanish, French, German, Italian, Portuguese,
Russian, Turkish, Indonesian, Polish, Dutch, Czech, Persian and Bangla) hold common words that the main
lists lack. They are taken from the word lists of the Leipzig Corpora Collection
(https://wortschatz.uni-leipzig.de/en/download), as published in the aosp-dictionaries repository of
HeliBoard (https://codeberg.org/Helium314/aosp-dictionaries), source lists under CC BY 4.0
(https://creativecommons.org/licenses/by/4.0/). Only frequent words were kept (the 25,000 most common of
each list; 12,000 for Indonesian; 60,000 for Arabic), at most 20,000 per language. Words already in the
main list, words with capitals (names), words of other scripts, English words, known misspellings,
forms of a main-list word without its accents, and vulgar words (checked against the LDNOOBW lists,
used only as a filter) were left out. For Arabic, Persian and Bangla a word was kept only when it is
a word of the main list with a prefix or an ending (و، ال، ـها...). These words are only used as known
words, ranked below every word of the main list. The everyday spoken words at the end of extra_ar.txt
were written for bkey.

All the dictionaries except Swahili and Vietnamese (checked, nothing to remove) went through one more
pass. Names of people, misspelled or joined words, very rare words and words the rules were unsure
about were taken out of the suggestions; countries and cities stay. Most of them were moved to
extra_xx.txt, so a name that is typed is never changed. Names were found with the capital letters and
the translations of the OpenSubtitles corpus (https://opus.nlpl.eu, http://www.opensubtitles.org) and
the names-dataset package (https://github.com/philipperemy/name-dataset), rare words with wordfreq,
Tatoeba and TED, and spelling with the LibreOffice Hunspell dictionaries; places were recognised with
GeoNames (CC-BY-4.0). These were used only as filters and are not included.

## Words added to Ukrainian, Greek and Persian

dict_uk.txt got 5,000 more words and dict_el.txt 8,000, placed by their frequency in wordfreq (by Robyn
Speer, data CC-BY-SA-4.0); the next 15,000 and 11,600 are in extra_uk.txt and extra_el.txt, known but
never suggested. A word was kept only when it is accepted in small letters by the LibreOffice Hunspell
dictionary (uk_UA, el_GR) and is written in small letters in the word list of the AOSP LatinIME
keyboard (Apache-2.0), which leaves names out; vulgar and offensive words were dropped. dict_fa.txt got
about 590 everyday spoken and joined words (باشه, خونه, می‌دونم), picked one by one from the most
frequent wordfreq words the list lacked. The capital cities of each language's countries, two at most,
are in its list.

The Spanish, French and Russian lists suggest 35,000 words each: the words rarest in both the
FrequencyWords and the wordfreq lists were moved to extra_xx.txt, known but no longer suggested. The English and
Arabic words seen less than once in two million words in both lists went the same way.

## Doubled and swapped letters

In every language except Vietnamese, Hinglish and Filipino, a letter pressed twice ("moolto") or two
swapped letters ("nciht") are corrected when one common word is clearly meant. The rule was tried on
the words of wordfreq, the 12,000 most common English words, first names and the Hunspell dictionaries
(LibreOffice; Persian and Swedish from https://github.com/wooorm/dictionaries); real words it would
have changed were added to extra_xx.txt, so they stay as typed. These lists were used only as filters
and are not included.

## Hungarian

dict_hu.txt (20,000 words) was made for bkey. Words were ranked by how often they appear in the
Hungarian OpenSubtitles v2024 (https://opus.nlpl.eu, http://www.opensubtitles.org), Tatoeba
(CC-BY 2.0 FR, https://tatoeba.org), TED2020 and wordfreq (by Robyn Speer, data CC-BY-SA-4.0). A word was
kept only when it is accepted by the LibreOffice Hunspell dictionary (hu_HU, by László Németh and
Ferenc Godó; GPL, LGPL or MPL, https://github.com/LibreOffice/dictionaries). Names of people, found by their capital
letters in the subtitles, English words and vulgar words (the LDNOOBW list and their other forms) were left out;
the common places keep their capital. extra_hu.txt holds the next words and the common names, known but never suggested.

HungarianTypos.java holds common misspellings, partly written for bkey and partly found in the same subtitles, and
common words typed without their marks. keytypos_hu.txt was made from the neighbours of each key on the QWERTZ
layout. pairs_hu.txt was counted in Tatoeba, TED2020 and the subtitles. The emoji words in emoji_kw/hu.txt come from
Unicode CLDR (Unicode License). The Hunspell dictionary was used only as a filter and is not included.
