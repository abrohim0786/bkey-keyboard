package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain Dutch misspellings (never right on their own), each with its standard spelling. Two
 * kinds:
 * 1. Everyday mistakes: words written together that are written apart ("opzich" → "op zich",
 *    "nogsteeds" → "nog steeds"), wrong forms ("geprobeert" → "geprobeerd") and misspellings of
 *    common words ("interresant" → "interessant", "mischien" → "misschien").
 * 2. Words typed without their accents or diaeresis ("ideeen" → "ideeën", "geinteresseerd" →
 *    "geïnteresseerd"), taken from the accented words of dict_nl.txt.
 * Every pair was checked twice. First automatically: the misspelling is rejected by the Dutch
 * OpenTaal word list (also with a capital letter) and is not a word in any of the keyboard's
 * dictionaries; the correction is accepted by OpenTaal and is in dict_nl.txt (each word of it,
 * for a correction of two or three words). For the second kind, the correction is also the only
 * OpenTaal word with that spelling once its accents are added, so there is one clear answer
 * ("een" and "één" are both words, so "een" is never changed). Then by reading each pair again:
 * real words, accepted variants, chat abbreviations and two-letter forms were left out. Every
 * other word typed without its accents only shows the right word as a suggestion.
 */
final class DutchTypos {
    private DutchTypos() {}

    // "typo=fix" pairs joined by "|", kept as text so the list stays small in the app.
    private static final String[] EVERYDAY = {
            "interresant=interessant|interressant=interessant|"
            + "interresante=interessante|eigelijk=eigenlijk|eigenlyk=eigenlijk|"
            + "mischien=misschien|misschein=misschien|misshien=misschien|mishien=misschien|opzich=op zich|"
            + "nogsteeds=nog steeds|zometeen=zo meteen|inprincipe=in principe|allebij=allebei|"
            + "geprobeert=geprobeerd|zowiezo=sowieso|zowieso=sowieso|sowiezo=sowieso|uberhaubt=überhaupt|"
            + "bijvoorbeelt=bijvoorbeeld|bijvoorbeel=bijvoorbeeld|sucses=succes|alstublief=alstublieft|"
            + "asjeblieft=alsjeblieft|alsjeblift=alsjeblieft|gefeliciteert=gefeliciteerd|"
            + "gefelicteerd=gefeliciteerd|gefeliciterd=gefeliciteerd|gefelicideerd=gefeliciteerd|"
            + "hoeso=hoezo|waneer=wanneer|verjaarsdag=verjaardag|restaurent=restaurant|resturant=restaurant|"
            + "restaraunt=restaurant|difinitief=definitief|definitef=definitief|catagorie=categorie|"
            + "comissie=commissie|proffesioneel=professioneel|profesioneel=professioneel|"
            + "proffesor=professor|carière=carrière|geintresseerd=geïnteresseerd|"
            + "geïnterreseerd=geïnteresseerd|chaufeur=chauffeur|paraplue=paraplu|vrijwiliger=vrijwilliger|"
            + "ziekehuis=ziekenhuis|pannekoeken=pannenkoeken|kippesoep=kippensoep|ruggegraat=ruggengraat|"
            + "vervelent=vervelend|spannent=spannend|belangerijk=belangrijk|belanrijk=belangrijk|"
            + "fantastich=fantastisch|praktich=praktisch|logich=logisch|tipisch=typisch|typies=typisch|"
            + "automatich=automatisch|ongever=ongeveer|hellemaal=helemaal|iederen=iedereen|niemant=niemand|"
            + "iemant=iemand|tegewoordig=tegenwoordig|tegenwoording=tegenwoordig|verschilende=verschillende|"
            + "makelijk=makkelijk|moelijk=moeilijk|moeielijk=moeilijk|duidelik=duidelijk|"
            + "warschijnlijk=waarschijnlijk|waarschijnlik=waarschijnlijk|waarschijlijk=waarschijnlijk|"
            + "uiteindlijk=uiteindelijk|uitendelijk=uiteindelijk|binnekort=binnenkort|gisterren=gisteren|"
            + "natuurluk=natuurlijk|natuurlik=natuurlijk|evetjes=eventjes|ofzo=of zo|ofso=of zo|"
            + "zoalsaltijd=zoals altijd|zodirect=zo direct|inieder=in ieder|iniedergeval=in ieder geval|"
            + "dankjwel=dank je wel|welterusen=welterusten|weltrusten=welterusten|goedemorge=goedemorgen|"
            + "excusses=excuses|exuses=excuses|excuzes=excuses|probleen=probleem|afspaak=afspraak|"
            + "afsrpaak=afspraak|volgensmij=volgens mij|hoelaat=hoe laat|beejte=beetje|inderdaat=inderdaad|"
            + "inderdad=inderdaad|evantueel=eventueel|eventuel=eventueel|presies=precies|"
            + "volgede=volgende|vanavont=vanavond|vanmorgend=vanmorgen|vanochtent=vanochtend|"
            + "morgenochtent=morgenochtend|gisteravont=gisteravond|weekent=weekend|verjaardach=verjaardag|"
            + "kadootje=cadeautje|kadotje=cadeautje|cadotje=cadeautje|cadeutje=cadeautje|resept=recept|"
            + "medecijnen=medicijnen|medisijnen=medicijnen|dockter=dokter|huisweerk=huiswerk|"
            + "vakansie=vakantie|vakantsie=vakantie|vakatie=vakantie"
    };

    private static final String[] NO_ACCENTS = {
            "argentinie=Argentinië|azie=Azië|belgie=België|brazilie=Brazilië|brittannie=Brittannië|"
            + "ethiopie=Ethiopië|gallie=Gallië|galliers=Galliërs|geneve=Genève|hawai=Hawaï|"
            + "indonesie=Indonesië|iraniers=Iraniërs|joegoslavie=Joegoslavië|kroatie=Kroatië|libie=Libië|"
            + "maleisie=Maleisië|munchen=München|oekraine=Oekraïne|roemenie=Roemenië|serviers=Serviërs|"
            + "siberie=Siberië|sicilie=Sicilië|tsjetsjenie=Tsjetsjenië|tunesie=Tunesië|venetie=Venetië|"
            + "allergieen=allergieën|anomalieen=anomalieën|apprecieren=appreciëren|audientie=audiëntie|"
            + "bacterien=bacteriën|beeindig=beëindig|beeindigd=beëindigd|beeindigde=beëindigde|"
            + "beeindigen=beëindigen|beeindigt=beëindigt|beinvloed=beïnvloed|beinvloeden=beïnvloeden|"
            + "beinvloedt=beïnvloedt|cafeine=cafeïne|calorieen=calorieën|carrieres=carrières|"
            + "chemicalien=chemicaliën|clienten=cliënten|commerciele=commerciële|"
            + "creeer=creëer|creeerde=creëerde|creeerden=creëerden|creeert=creëert|creeren=creëren|"
            + "decollete=decolleté|dinosauriers=dinosauriërs|discussieren=discussiëren|drieen=drieën|"
            + "efficienter=efficiënter|efficientie=efficiëntie|essentiele=essentiële|"
            + "familiereunie=familiereünie|fantasieen=fantasieën|feeen=feeën|financiele=financiële|"
            + "financien=financiën|gecreeerd=gecreëerd|gedesorienteerd=gedesoriënteerd|genieen=genieën|"
            + "geruineerd=geruïneerd|getatoeeerd=getatoeëerd|gevreeen=gevreeën|geeerd=geëerd|"
            + "geeerde=geëerde|geeindigd=geëindigd|geeist=geëist|geelektrocuteerd=geëlektrocuteerd|"
            + "geelimineerd=geëlimineerd|geerfd=geërfd|geergerd=geërgerd|geevacueerd=geëvacueerd|"
            + "geevolueerd=geëvolueerd|geexecuteerd=geëxecuteerd|geexperimenteerd=geëxperimenteerd|"
            + "geidentificeerd=geïdentificeerd|geinfecteerd=geïnfecteerd|geinfecteerde=geïnfecteerde|"
            + "geinfiltreerd=geïnfiltreerd|geinformeerd=geïnformeerd|geinjecteerd=geïnjecteerd|"
            + "geinspireerd=geïnspireerd|geinstalleerd=geïnstalleerd|geinteresseerd=geïnteresseerd|"
            + "geinterviewd=geïnterviewd|geintimideerd=geïntimideerd|geintrigeerd=geïntrigeerd|"
            + "geintroduceerd=geïntroduceerd|geinvesteerd=geïnvesteerd|geirriteerd=geïrriteerd|"
            + "geisoleerd=geïsoleerd|geisoleerde=geïsoleerde|geupload=geüpload|ideeen=ideeën|"
            + "industriele=industriële|ingeent=ingeënt|ingredienten=ingrediënten|intuitie=intuïtie|"
            + "knieen=knieën|kopieen=kopieën|materiele=materiële|naief=naïef|naieve=naïeve|neurien=neuriën|"
            + "officiele=officiële|onderzeeer=onderzeeër|onderzeeers=onderzeeërs|opgeeist=opgeëist|"
            + "orchideeen=orchideeën|orientatie=oriëntatie|porien=poriën|potentiele=potentiële|"
            + "presidentiele=presidentiële|privedetective=privédetective|"
            + "priveleven=privéleven|proteinen=proteïnen|reeel=reëel|reincarnatie=reïncarnatie|"
            + "reunie=reünie|ruzien=ruziën|ruineerde=ruïneerde|ruineert=ruïneert|ruineren=ruïneren|"
            + "skien=skiën|strategieen=strategieën|suicidaal=suïcidaal|technologieen=technologieën|"
            + "theorieen=theorieën|trofeeen=trofeeën|tweeen=tweeën|tweeenhalf=tweeënhalf|"
            + "verifieren=verifiëren|waanideeen=waanideeën|weeen=weeën|zeeen=zeeën|uberhaupt=überhaupt"
    };

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        for (String[] list : new String[][]{EVERYDAY, NO_ACCENTS}) {
            for (String chunk : list) {
                for (String pair : chunk.split("\\|")) {
                    int eq = pair.indexOf('=');
                    if (eq > 0 && !MAP.containsKey(pair.substring(0, eq))) MAP.put(pair.substring(0, eq), pair.substring(eq + 1));
                }
            }
        }
    }

    /** The standard spelling for a certain misspelling, or null. */
    static String get(String word) {
        return MAP.get(word);
    }

    static Map<String, String> all() {
        return MAP;
    }
}
