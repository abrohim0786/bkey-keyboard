package com.bbgboard.keyboard;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Spanish and French words written without accents that are real words of their own ("acabare",
 * "abonne") even though the bundled dictionary only has the accented form. Accent restoration
 * never changes these. Built from the Hunspell dictionaries of LibreOffice (every Spanish regional
 * variant, and French): a form is listed when any of them accepts it.
 */
final class AccentExceptions {
    private AccentExceptions() {}

    private static final String[] ES = {
            "abalanzo abandonare abofeteo abrazalo abrazame abrazare abrigate abrochate acabalo acabare " +
            "acabareis acabate acelerara aceptala aceptalo aceptame acercame acercaran acercare aclarara " +
            "aclarare acobarde acobardo acomodate acompañala acompañalo acompañame acompañanos acompañare " +
            "acordaran acordaras acordare acorralo acostare acostumbrara acostumbraras acostumbrare " +
            "acostumbrate activara activare actuaran actuare actuaria acuchillo acumulo acusaran acusare " +
            "adelantare adivinalo adivinaras adivinare admire adopto adorara adoraran adultera adultero " +
            "afectaran afeitare aferre aflojo agache agarrala agarrale agarralo agarrame agarraran agarrare " +
            "agitalo agotara agoto agradara agradecele agregale agregare aguantalo aguantaran aguantaras " +
            "aguantare aguantate ahogaran ahogare ahorcaran ahorco ahorrame ahorrara ahorraras ahorrare " +
            "ahorrate ahuyento ajustare ajustate alargo alcanzame alcanzaran alcanzaras alcanzare alego " +
            "alegrara alegraran alegraras alegrare alegrate alejalo alejare alerto alfeizar alimentara " +
            "alimentaran alimentare alistate alisto aliviara allano alquilare alterara alzara amarro " +
            "analizare andale andate animara animate anotare anulara anulo anunciara anunciaran anunciare " +
            "apagala apagalas apagalo apagare apartalo apartare apañare apiadate aplastalo aplastara " +
            "aplastaran aplastare aplicara apodero apostare aposte aposto apoyame apoyaran apoyaras apoyare " +
            "apoyate apreciara apreciaran apretare aprobaran aprobare apropio aprovechalo aprovechara " +
            "aprovechare apuntalo apuntame apuntare apuñalare aqui- araño armara armare arrancaran arrancare " +
            "arraso arrastrare arrastrate arreglala arreglalo arreglate arrestare arriesgara arriesgare " +
            "arriesgate arrodillate arrojara arrojare arrollo arruinaran arruinare aseguraran aseguraras " +
            "asesinare asignara asignare asomate asustaras atacame atacare atala atale atalo atame atare ate " +
            "aterrorizo atoro atraganto atraparas atrapare atrase atravesare atrevete atribuyo auditoria " +
            "aumentara aumentaran aumentare ausento autenticas avanzara avergonzare averigualo averiguaran " +
            "averiguare avisale avisales avisame avisanos avisaran avisaras avisare ayudale ayudales ayudame " +
            "ayudanos ayudate azoto azucares bailaran bailaras bailare bajala bajale bajalo bajame bajare " +
            "barbaras barrabas bascula bastaran bautice bañate bebela bebelo beneficiara besala besalo besame " +
            "besare bloqueara borrare brillara brindara brindare bufe burlaran burlate buscala buscale " +
            "buscalo buscalos buscame buscate cabalgo cabria cabrio caduco caete calentara calentare califico " +
            "callare calmaran calmare cambiala cambialo cambiate caminaran caminaras caminare cancelare " +
            "canceres cansara cansaras cansare cantame cantanos cantaran cantare cantaros cantones capsulas " +
            "caratula cardiacas cargala cargalo cargare cascaras cascaron castigame castigara castigaran " +
            "castigare causaran causaras causare cave cazaran cazare cedula celebrara celebraran celebrare " +
            "celebres cenara cenaras cenare centrate centrifuga cerrare cesara cesaran ceso chale chantajeo " +
            "chequee chocara chupame chupare chupate ciencia-ficcion citara clausulas clavare coagulo " +
            "cobraran cobraras cobrare cocinare cogela cogelas cogelo cogelos cogeme cogete colaboro " +
            "colapsara colgare colo colocala colocalo colocara colocaran colocare colocate comela comelo " +
            "comeme comentare comenzaras comenzare comisarias compensara compensare completara complete " +
            "complicara complico comportare compralo comprame comprate comprendelo comprobare comunicame " +
            "comunicara comunicare comunicate concedeme concedenos concentrare concentrate condenara " +
            "condenaran conectara conectare conectate confesare confiaran confiare confirmaran confirmare " +
            "confisco conformare confronto congelara conmociono conquistara conquiste conquisto conservara " +
            "conservare consideraran considerare considerate conspiro consultare consulto contactare " +
            "contamino contestale contestame contestare continuaran continuaras continuare contrataran " +
            "contratare contribuyo controlare controlate convocare cooperara cooperare coopero copie coran " +
            "cornea corneas correte cortala cortalo cortate costaran crealo creame crearan creare creelo " +
            "criare crie cruzaran cruzare cuadricula cubico cubrios cucharon cuidala cuidalo cuidalos cuidame " +
            "culpara culparan culpare curaran curaras curate debilitara debilito decapito decepcionara " +
            "decepcionaras decepcionare declararan declarare declare decrepito dedicare dedicate defraudare " +
            "defraude defraudo dejala dejalas dejale dejales dejalo dejalos dejame dejanos dejareis delatare " +
            "demandara demandaran demandare demorara demorare demostraran demostraras demostrare denunciara " +
            "denunciare derramara derribara derribare derrotara derrotare derrumbara derrumbo desactivo " +
            "desahogate desangrara desangro desarmo desarrollara desatara desato desayune descansaran " +
            "descansaras descansare descarrilo descifre descifro descontare descontrolo deseame desearan " +
            "deseare desencadeno deserto deshonro designo desintegro desmorono desnudate despegara despego " +
            "despejara despejo despertare desplazo desplomo despreocupate destaco destrozara destrozaran " +
            "destrozare determinara determino detonara detono devorara devoro diacono dibujare dictamino " +
            "digito disculpame disculpanos disculparas disculpare disfrazo disfrutala disfrutalo disfrutaran " +
            "disfrutare disipo disloco disminuyo divorciare doblara doblare domesticas domestico dominara " +
            "donare done duchate dudara dudare dude duplico duraran duraras durare echala echale echales " +
            "echalo echame echanos echate educo eduque ejecutara ejecutaran ejecutare elaboro electrocuto " +
            "elevara eliminaran eliminare embarace embolo emborrachare emborrachate emigro empacare empeorara " +
            "empeoro empeñe empujare enamorare encantaran encarcelo encargaran encerrara encerrare enfadaras " +
            "enfadare enfadate enfermaras enfrentaran enfrentaras enfrentare enfrentate enfriara engañaras " +
            "engañare engordo enojare enrollo enseñale enseñales enseñame enseñanos ensucio enterare enterate " +
            "enterrara enterrare entrabamos entregala entregale entregalo entregame entreganos entregate " +
            "entrenare envenene enveneno enviala enviale enviales envialo envialos enviame envianos epilogo " +
            "erase erro escabullo escale escalo escapare escapate escoces escoltara escoltaran escoltare " +
            "escondela escondelo escuchale escuchame escuchanos escuchare esforzare esfumate esfumo esparrago " +
            "especificas esperalo esperame esperanos esplendida esplendidas esplendidos espontanea " +
            "espontaneas espontaneo esquive esta- estafo estallo estas- estate estimulo estirate estrangulare " +
            "estrangule estropeara estropearas estudiaras estudiare evaporo evitaran evitaras evitare " +
            "evoluciono examinare excavo expiro explicale explicales explicame explicanos explicaras " +
            "explicate explicita explicitas explicito explotaran expulsara extrañara extrañaras fabula " +
            "fabulas facilitara facilito fallaran fallaras fallare falsifico falsifique faltaran faltare " +
            "fascino fiate fie figurate fijare filosofo filtre finalizo financio firmaran firmare floto fluyo " +
            "folle follo forjo formaran formare formula formulas forzara fracturo frustro fugo fumare fumate " +
            "fusilaran ganare ganate garantizara gastara gastare generara girara gobernara grabalo grabare " +
            "grafica graficas grafico gritalo gritaran gritaras gritare guardala guardalas guardalo guardalos " +
            "guardare guardate guiame guianos guiaran guiaras guiare guio gustare hablale hablales hablame " +
            "hablanos hablareis hallaras hallare heredara heredaran hincho hipnotizo honorifico honrara " +
            "honraras honrare huira huiras humero humillo ideo ignorala ignoralo ignoralos ignorara ignorare " +
            "ilegitima ilegitimo iluminara ilumino imaginara imaginaras imagine implanto implico impresionara " +
            "inauguro incito inclinate incomodas incorporo incrementara incrimino inculpo indicare indice " +
            "indices infecto infiltro influencio influyo informaran informaras informare inhalo iniciara " +
            "iniciare inmuto instalare instruyo integro intensifico intentalo intercepto interpretara " +
            "interpretare interrogare intimido inundara inundo inventare investigaran investigare invitala " +
            "invitalo invitame invitare iras irrito jodete jubilo jugare juralo jurame jurare juzgara " +
            "juzgaran juzgare lamentara lamentaran lamentaras lamentare lamina laminas lamparas lanzala " +
            "lanzalo lanzaran lanzare lanzate lapices lapida lapidas largare lastimaras lastimare lavaras " +
            "lavare lavate lave leela leelo leeme legitimas lesione lesiono levantala levantalas levantalo " +
            "levantare liberaras liberare liberate librame libranos librara libraras librare librate liderara " +
            "lidiare limitare limitate limite limites limpiare limpiate llamala llamalo llamalos llamame " +
            "llamanos llegareis llenala llenalo llename llenaran llenare llevala llevalas llevale llevales " +
            "llevalo llevalos llevame llevanos llevareis lloraran lloraras llorare lograre lucharan lucharas " +
            "luchare lucias lucida mache magnificas malinterpreto manche mancho mandala mandalo mandalos " +
            "mandame mandaras mane manejaras manejare manipulo marcara marcare marcharan marchare marchate " +
            "maree margenes marques mas- masacro masturbe matala matale matalo matalos matate matriculas " +
            "mejoraran mejoraras mejorare mejorate memorice mencionare metela metelo metelos milanes mirala " +
            "miralas mirale mirales miralo miralos mirame miranos misera misero miseros mitines modifico " +
            "modifique molestare monologo montare montate mudare murmuro musicas mutilo nadare naufrago " +
            "nausea necesitareis negaran negaras negare negociara negociare nombrara nombrare nominas noqueo " +
            "notaran notaria notarias note notificare notifico obligaran obligaras obligare observalo " +
            "observare obsesiono ocasiono ocultare odiame odiaran odiare oleo oleos olio olvidala olvidalo " +
            "olvidalos operare optima optimas optimo opto orbitas ordenare ore organizara organizare origino " +
            "orquesto oseo otorgara ovulo oxido pacificas pagareis pagares paralitica paralitico paralizo " +
            "parare pario parpado parpados participaran participaras participare pasala pasalo pasame " +
            "pasareis pasate pegale pegaras pegare pegate pelearas peleare penetro pense- percate percato " +
            "perdonala perdonale perdonalo perdonalos perdoname perdonanos perdonaran perdurara perfecciono " +
            "perforo perjudicara perjudico perturbo pesara picara picaros pillare pintare pirate pisoteo " +
            "pixeles placido planifico plantare plantee platicas podria- policiacas policiacos portare " +
            "portate practicare precipito preguntale preguntales preguntame preguntate preocupare prepararas " +
            "prepare presencie presencio presentame presentate presionare prestame prestare probaran probo " +
            "procurare prodiga prodigo programo prologo prolongo prometeme pronostico propago proporcionara " +
            "proporcionare prorroga protegeme protegenos protegete publicare publique purpuras quebrara " +
            "quedareis quejara quejare quejate quemala quemalo quemalos quemaras quemare quite rape rastreare " +
            "reaccionaran reaccionaria reaccionarias realizaran realizare reanudara rebelo reboto recetare " +
            "recete receto rechazare reciproca reciproco reclamara reclute recluto recobrara recobro recogela " +
            "recogelo recogeme recomendare recompensara recompensare reconstruyo recordareis recuperalo " +
            "recuperaran recuperare recuperate redactare redacto reemplazare reflejara refrescara regalare " +
            "registrara registraran registrare registrate registre reinara relajara relajare rente rento " +
            "renunciaras renunciare reparare repase replicas reportara reportare reportate representare " +
            "rescatare reservare reserve respaldara respetaran respetaras respetare respondele respondeme " +
            "restauro resucito reten retiralo retirare retirate retorica retorico retrasara retrasare " +
            "retrograda retrogrado revelaran revelare reventare revisare revoluciono rezare robalo robare " +
            "robe rodara rogare rotula rotulas rotulo rozo rustica rustico s-si saboteo sabre sacala sacalas " +
            "sacale sacalo sacalos sacame sacanos sacrificare salias salpico saltaran saltaras saltare " +
            "saltate saludala saludalo saludame saludare salvame salvanos salvare salvate sanara sandia " +
            "sandias sangrara se- secara secare secate secuestre selecciono sentaran sentare separare " +
            "separate seras servia servios silaba silabas simulo simultanea sincope soborne sobrepase " +
            "sobrepaso sobro solicitare solidas soltare solucionara solucionare sonaran soportara soportare " +
            "sospecharan soñare subestimo suicidare sujetala sujetalo sujetame sujetare superaran superaras " +
            "superare supervisara supervisare suplicare tapate tardaran tardaras tardare telefoneare " +
            "telefoneo tempano terminate tes testificare tirala tiralas tirale tiralo tiralos tirare tirate " +
            "tirela tiño tocala tocalo tocame tocare tocate tolerara tolerare tomala tomalas tomalo tomalos " +
            "tomame torturo toxica toxicas toxico trabo traela traelas traele traelo traelos traeme traenos " +
            "traete tragare tragate traicionare tramite tramites tranquilizara tranquilizo transformara " +
            "transporto trasladaran tratame trepo triunfara tumbate tupe ulcera ulceras unisono usala usalo " +
            "usalos utilizaran utilizare vacilo validas validos vendela vendelo vendeme vengara vengare " +
            "verificare vertebra vertebras viajaran viajaras viajare vigilaran vigilare visitaran visitaras " +
            "visitare visite vividos volaras volteate vomitare votaras votare zafo zarpara zarpo "
    };

    private static final String[] FR = {
            "abonne abonnes absorbes abuses accables accidente accule accumules achemine acquittes adjuge " +
            "administres adoptes adule affale affames affectes affile affilie affilies affliges affoles " +
            "affuble age ages aiguises aines ajourne ajuste ajustes alcoolise alignes alimentes alite allies " +
            "alloue amenage amines amoche amoches amputes ancres animes annihile apeure apeures apprivoise " +
            "appropries argente argentes argumente assaisonne assembles assermente assignes assoiffe " +
            "assoiffes assume attardes attitre attribues authentifie automatise autoproclame bailler balayes " +
            "ballonne baptises barbouille basane basanes bernes beurres bidouille blase blases blindes " +
            "bloques bombardes bonde bondes borde bouleverses bourlingue bourres bouscules branle bride " +
            "brides briefes bronzes brouilles cabosse cafeteria cafouille cafte calamite calamites calcine " +
            "calcines cambrioles came camera cameras carbonise carbonises carre carres castre cavite cavites " +
            "chevronne chevronnes chipe choques choure cingle cingles civilise civilises clamse classes " +
            "classifie classifies cliche cliches climatise cloues coache coche colonise colore colores comite " +
            "comites commandite commercialise communiques compares composes comprimes concocte condense " +
            "conditionnes confectionne configure confine confines confisques confrontes connectes consterne " +
            "constipe constitues consume contamines contrecarre contreplaque convies convoques coordonnes " +
            "corriges crames craner cranes crematorium crucifie cryptes cuirasses cultives damne damnes " +
            "designer destines destitue devances diffuses dilapide dilue disculpe disloque disperses " +
            "disproportionne disqualifie disqualifies dissimules distingues diversifie divises doigte " +
            "domicilie domines dompte dope dore dores dote dotes dresses effectues effondres effrayes embaume " +
            "embroche embrume embusque embusques empaffe empaille empailles empale empares empiles " +
            "empoisonnes empote empotes emprisonnes encastre encercles enchantes encode encourages endette " +
            "endettes endommages endure enfante enflammes enfles enfume engendres engrosse enjoue enlace " +
            "enlaces enneige enracine enrages enrhume enrobe enroules ensanglante ensanglantes ensoleille " +
            "ensoleilles entache entasses entiche entoures entrelaces escompte estropie estropies ether " +
            "exalte examines exauces excepte excommunie exhume exiles explore exposes expulses extermines " +
            "extirpe extorque extrade falsifies fascines fauches fermente ferre fiance fiances fieffe figes " +
            "files finalise focalises fomente fondes fore fouettes fringue fripe frique friques frises " +
            "froisses frustres fusilles gave gaves gazes givres grade grades griffonne guinde habilite " +
            "habilites handicape handicapes hantes happe herpes heurtes honores horrifie horrifies " +
            "hospitalise hospitalises huppe hypnotises identifies illumines imbibe immatricule immerge " +
            "immigre immigres immobilises immortalise immunise immunises implante implantes importes imprimes " +
            "improvises incorpore incrustes inculpes inculque indiques indisciplines indispose infectes " +
            "infeste infestes infiltres informatise informe informes ingurgite inhale inhume inities injectes " +
            "inocule inondes insonorise inspectes inspires institue insuffle insurge insurges interceptes " +
            "intoxique inverses irradies isoles jonche justifies kidnappes licencies lie lies ligotes " +
            "lobotomise localises lynche macule maltraites mandate martyrise mats medium mediums memorandum " +
            "migre mobilises modifies moities moleste morfle mortifie motive motives motorise motorises " +
            "mouvemente multiplies mure mures musque mute mutiles naufrages navres neutralises nique nomines " +
            "notifie noues obnubile obstrue ondules opiaces opposes opprime opprimes oriente orthographie " +
            "outrepasse pactise pale pane paralyses pare pares parfumes passionnes pave paves pecan perces " +
            "percutes perfore periodique periodiques perquisitionne personnalise personnalises personnifie " +
            "persuade persuades pilles pimente pistonne placarde plagie plane pointilles pole positionnes " +
            "potasse pourchasses pressurise prieure profile prohibe prostitues put qualifies raccorde radie " +
            "raffine raffines rafistole ranges rapatrie rapatries rassasie ratatine rates ratifie ravise " +
            "rayes rebaptise recale recommandes reconfigure recopie recroqueville recrutes recycles " +
            "referendum reformes refoules regroupes relaye relies rembarre rembourre rencarde renforces " +
            "renfrogne renomme renommes renoue reparais reparties repartit reporte reprouve ressuscites " +
            "retranche retrousse revigore ricoche ride rodait rodant rode rodent ronges rouilles sacres " +
            "salarie salaries sanctifie sanctionne satane satanes satures saupoudre scalpe scandalise scannes " +
            "scelles scenario scenarios scotche scotches sculptes sectionne select sequoia sermonne signales " +
            "siphonne situes sodomise sollicites sophistique sophistiques soudes souilles soul soulages " +
            "soutire stationne stationnes stockes stoppes stresses subjugue submerges subordonne subordonnes " +
            "subtilise subventionne superpose superposes supplies supprimes surcharges surdimensionne sure " +
            "surexcite surexcites surligne surnommes surpasses synchronises syndique syndiques tachera " +
            "tacherai tachons tague taillade tapisse tarde tatoue tatoues teflon termines terrifies " +
            "terrorises tiraille tourmentes transplante transporte transportes traumatise traumatises " +
            "triangule tries troque trouble troues truques tuyaute unifie use uses usurpe vaccine vaccines " +
            "vandalise varies veloute verrouilles verses volatilises voues "
    };

    private static final Set<String> ES_SET = build(ES);
    private static final Set<String> FR_SET = build(FR);

    private static Set<String> build(String[] data) {
        Set<String> s = new HashSet<>();
        for (String chunk : data) {
            for (String w : chunk.trim().split(" +")) if (!w.isEmpty()) s.add(w);
        }
        return s;
    }

    static boolean isRealSpanish(String bare) {
        return ES_SET.contains(bare);
    }

    static boolean isRealFrench(String bare) {
        return FR_SET.contains(bare);
    }

    static Set<String> spanish() {
        return Collections.unmodifiableSet(ES_SET);
    }

    static Set<String> french() {
        return Collections.unmodifiableSet(FR_SET);
    }
}
