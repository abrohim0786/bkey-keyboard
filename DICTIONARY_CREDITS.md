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
is not auto-corrected: its words show as suggestions.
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
the list is about 11,800 words. A few country and place names are kept with their capital
(Pilipinas, Maynila, Cebu). Both lists were used only as filters and are not included. Filipino is
never silently auto-corrected: spellings vary a lot ("kasi/kase"), and English words are mixed in.
