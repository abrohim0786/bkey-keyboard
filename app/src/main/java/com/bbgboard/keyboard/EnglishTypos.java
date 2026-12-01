package com.bbgboard.keyboard;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Common English misspellings, each with its one correct spelling. Taken from Wikipedia's
 * "Lists of common misspellings" (CC BY-SA 4.0) and kept only when the misspelling is rejected by
 * both the US and UK Hunspell dictionaries of LibreOffice, is not a word in any bundled
 * dictionary, and its correction is accepted by both Hunspell dictionaries and is in dict_en.txt.
 * Only misspellings people actually write are kept (each one appears in real English text, per the
 * wordfreq word lists), and none that is a word in another bundled language.
 */
final class EnglishTypos {
    private EnglishTypos() {}

    private static final String[] DATA = {
            "abandonned abandoned abilty ability abondoned abandoned abotu about abscence absence " +
            "absolutly absolutely absorbtion absorption acadamy academy accesories accessories " +
            "accessable accessible accidentaly accidentally accomodated accommodated " +
            "accomodating accommodating accomodations accommodations accordian accordion accoring according " +
            "accoustic acoustic accussed accused acheivement achievement acheivements achievements " +
            "acheiving achieving achievments achievements achivement achievement achivements achievements " +
            "acomplished accomplished acording according activites activities actualy actually " +
            "additionaly additionally additonal additional addtion addition addtional additional " +
            "adminstration administration adminstrative administrative adminstrator administrator " +
            "admissable admissible admited admitted adres address adressed addressed " +
            "advertisment advertisement advertisments advertisements adviced advised agains against " +
            "agaisnt against aganist against agian again agianst against agin again aginst against " +
            "agre agree aiport airport airbourne airborne aircrafts aircraft albiet albeit alchol alcohol " +
            "alcholic alcoholic alledged alleged alledgedly allegedly allegience allegiance " +
            "alligned aligned allthough although alltogether altogether almsot almost alos also " +
            "alotted allotted alowed allowed alse else altho although althought although altough although " +
            "alwasy always amatuer amateur ammend amend ammended amended ammendment amendment " +
            "ammendments amendments ammount amount amoung among andd and aniversary anniversary " +
            "annointed anointed annouced announced anomoly anomaly anounced announced " +
            "anouncement announcement aplication application appartments apartments appearences appearances " +
            "apperance appearance apperances appearances appologies apologies appology apology " +
            "appropiate appropriate apropriate appropriate aproximately approximately aquaduct aqueduct " +
            "aquaintance acquaintance aquainted acquainted aquire acquire aquired acquired " +
            "aquiring acquiring aquisition acquisition aquitted acquitted arbitary arbitrary " +
            "archaelogical archaeological aready already arguements arguments arised arose aroud around " +
            "arrangment arrangement arrangments arrangements arround around artical article " +
            "artifical artificial artifically artificially aslo also assasin assassin " +
            "assasinated assassinated assasination assassination assasins assassins assitant assistant " +
            "assocation association assualt assault assualted assaulted assymetrical asymmetrical " +
            "asthetic aesthetic attemp attempt attemped attempted attendence attendance " +
            "attendents attendants attrocities atrocities auther author authorative authoritative " +
            "authorites authorities automaticly automatically auxilary auxiliary auxillary auxiliary " +
            "auxilliary auxiliary availabe available availablity availability availble available " +
            "availiable available availible available avalable available avaliable available " +
            "avilable available bandwith bandwidth bankrupcy bankruptcy basicaly basically " +
            "beatiful beautiful becouse because beeing being beginnig beginning beleagured beleaguered " +
            "beleif belief beng being benificial beneficial benifit benefit benifits benefits " +
            "beseiged besieged betwen between beween between bewteen between boundry boundary " +
            "bouyant buoyant breif brief breifly briefly bretheren brethren briliant brilliant " +
            "broady broadly burried buried busines business busness business caligraphy calligraphy " +
            "camoflage camouflage campagin campaign campain campaign candiate candidate cannnot cannot " +
            "captial capital carreer career casue cause catagories categories cemetaries cemeteries " +
            "certian certain challange challenge challanged challenged challege challenge " +
            "charachter character charactor character chariman chairman cheif chief cheifs chiefs " +
            "childen children choclate chocolate choosen chosen chuch church churchs churches " +
            "circut circuit civillian civilian clas class clasic classic coctail cocktail " +
            "collegues colleagues collosal colossal comany company comback comeback comision commission " +
            "comission commission comissioned commissioned comissioner commissioner comissions commissions " +
            "comitting committing commandoes commandos commerical commercial commericial commercial " +
            "commision commission commisioned commissioned commisioner commissioner commisions commissions " +
            "commitee committee commiting committing committment commitment committments commitments " +
            "communites communities comparision comparison comparitive comparative " +
            "comparitively comparatively compatable compatible competative competitive " +
            "competive competitive competiveness competitiveness concider consider concieved conceived " +
            "conciousness consciousness conected connected conection connection conjuction conjunction " +
            "conquerer conqueror conquerers conquerors considerd considered consious conscious " +
            "consistantly consistently consitution constitution consitutional constitutional " +
            "constuction construction consumate consummate continous continuous continously continuously " +
            "continueing continuing contributer contributor contributers contributors controled controlled " +
            "controling controlling controll control contruction construction convenant covenant " +
            "convertion conversion conviced convinced convienient convenient copywrite copyright " +
            "coucil council countires countries creedence credence criterias criteria currenly currently " +
            "daed dead daugher daughter debateable debatable decendants descendants decidely decidedly " +
            "decieved deceived decribe describe decribed described defendent defendant " +
            "defendents defendants definetly definitely definiton definition defintion definition " +
            "deparment department dependance dependence dependancy dependency descibed described " +
            "descision decision deside decide desireable desirable destory destroy detatched detached " +
            "devasted devastated develope develop developement development developped developed " +
            "develpment development devestated devastated devestating devastating devide divide " +
            "devided divided diaster disaster dieties deities diety deity differnt different " +
            "dificulty difficulty dimention dimension dimentional dimensional disapeared disappeared " +
            "disapointing disappointing disasterous disastrous discribe describe discribed described " +
            "disolved dissolved dispair despair dispicable despicable dispite despite " +
            "dissapeared disappeared dissapearing disappearing dissapears disappears dissappear disappear " +
            "dissappointed disappointed distruction destruction divison division durring during " +
            "ealier earlier earnt earned effeciency efficiency effecient efficient efficency efficiency " +
            "efficent efficient electricty electricity eligable eligible embarassment embarrassment " +
            "embarrased embarrassed embarrasing embarrassing embarrasment embarrassment emporer emperor " +
            "ened need engagment engagement enourmous enormous entrepeneurs entrepreneurs " +
            "enviorment environment enviornment environment enviromental environmental " +
            "enviroments environments epsiode episode equiped equipped esle else especialy especially " +
            "essense essence eventualy eventually everyting everything exagerated exaggerated " +
            "exagerating exaggerating excelent excellent excell excel excellant excellent excells excels " +
            "exellent excellent exept except exibition exhibition expecially especially expell expel " +
            "expierence experience explaination explanation explaning explaining extemely extremely " +
            "extention extension extentions extensions extremly extremely facist fascist familes families " +
            "faught fought ficticious fictitious fictious fictitious finacial financial firends friends " +
            "folowing following forbad forbade forhead forehead formost foremost forseeable foreseeable " +
            "fourty forty fouth fourth foward forward freindly friendly frome from fullfilled fulfilled " +
            "funtion function futher further futhermore furthermore ganster gangster gaurantee guarantee " +
            "gauranteed guaranteed geneology genealogy generaly generally glamourous glamorous " +
            "godess goddess godesses goddesses goign going gonig going govenment government " +
            "govenrment government governer governor graet great grafitti graffiti grat great greif grief " +
            "guage gauge guarenteed guaranteed guidence guidance gurantee guarantee guranteed guaranteed " +
            "gutteral guttural halarious hilarious halp help hapened happened happended happened " +
            "happenned happened harras harass harrased harassed harrasing harassing harrasment harassment " +
            "harrassed harassed harrassing harassing harrassment harassment headquaters headquarters " +
            "heirarchy hierarchy helpfull helpful heroe hero heros heroes hierachy hierarchy higer higher " +
            "higest highest hillarious hilarious hinderance hindrance howver however htis this " +
            "husban husband hypocracy hypocrisy hypocricy hypocrisy hypocrit hypocrite hypocrits hypocrites " +
            "idealogy ideology imagin imagine immediatley immediately immidiately immediately " +
            "impliment implement inadvertantly inadvertently inappropiate inappropriate inbalance imbalance " +
            "inbetween between includ include inconsistant inconsistent incuding including " +
            "indepedence independence independance independence independantly independently " +
            "indipendent independent infinit infinite inflamation inflammation influencial influential " +
            "infomation information ingenius ingenious inheritence inheritance inital initial " +
            "initally initially inlcuding including inmigrants immigrants inot into inseperable inseparable " +
            "institue institute insurence insurance inteligence intelligence inteligent intelligent " +
            "intepretation interpretation interchangable interchangeable intergrated integrated " +
            "intergration integration interm interim intial initial intially initially intrest interest " +
            "intrusted entrusted involvment involvement irrelevent irrelevant irreplacable irreplaceable " +
            "irresistable irresistible iwth with journies journeys judical judicial " +
            "kindergarden kindergarten knive knife knwo know konw know larg large lattitude latitude " +
            "layed laid leage league leval level lieing lying liek like likelyhood likelihood " +
            "liquify liquefy literaly literally littel little litterally literally lonley lonely lsat last " +
            "mackeral mackerel magnificient magnificent maintainence maintenance maintance maintenance " +
            "maintenence maintenance managment management markes marks marketting marketing " +
            "marrage marriage marraige marriage masterbation masturbation memeber member " +
            "messanger messenger metalic metallic milion million millenia millennia millenial millennial " +
            "millitary military millon million miltary military ministery ministry minstry ministry " +
            "minumum minimum mischievious mischievous mispelled misspelled missle missile " +
            "misterious mysterious mistery mystery morgage mortgage mortage mortgage mounth month " +
            "movment movement mroe more muder murder neccesarily necessarily neccessarily necessarily " +
            "necesarily necessarily negociate negotiate negociation negotiation negociations negotiations " +
            "nestin nesting neverthless nevertheless nightime nighttime nineth ninth ninty ninety " +
            "nonsence nonsense nontheless nonetheless northen northern noteable notable nothern northern " +
            "nowdays nowadays nowe now nucular nuclear nuturing nurturing obession obsession " +
            "obssessed obsessed ocassion occasion ocassionally occasionally ocassions occasions " +
            "occassional occasional occassionally occasionally occassions occasions occurances occurrences " +
            "occurences occurrences occurr occur offically officially officals officials " +
            "officialy officially offred offered oftenly often ommitted omitted onyl only openess openness " +
            "oposite opposite oposition opposition oppinion opinion opression oppression " +
            "opthalmologist ophthalmologist orded ordered orginal original orginally originally " +
            "originaly originally origional original orignally originally otherwordly otherworldly " +
            "oustanding outstanding oxigen oxygen paide paid pallete palette parrallel parallel " +
            "particuarly particularly particularily particularly particulary particularly pary party " +
            "pased passed pavillion pavilion peaple people penninsula peninsula peopel people " +
            "percieved perceived perfomance performance performence performance permanant permanent " +
            "permenant permanent permenantly permanently permissable permissible perogative prerogative " +
            "personell personnel persue pursue persued pursued persuing pursuing persuit pursuit " +
            "phenomenom phenomenon philosphy philosophy physicaly physically pich pitch pinapple pineapple " +
            "plagarism plagiarism planation plantation pleasent pleasant plesant pleasant polical political " +
            "politicans politicians poltical political polution pollution posess possess posessed possessed " +
            "posesses possesses posessions possessions posion poison posseses possesses possibile possible " +
            "possibilty possibility possiblities possibilities possiblity possibility postion position " +
            "postive positive potrait portrait potrayed portrayed poweful powerful powerfull powerful " +
            "practicaly practically practicioners practitioners practioner practitioner " +
            "practioners practitioners prarie prairie pratice practice preceeded preceded " +
            "preceeding preceding preceeds precedes prefering preferring preferrably preferably " +
            "preperation preparation preperations preparations presidental presidential " +
            "prespective perspective prestigous prestigious prevelant prevalent primarly primarily " +
            "primative primitive priveleged privileged priveleges privileges privilage privilege " +
            "priviledge privilege priviledges privileges privledge privilege probelm problem " +
            "proccess process proceedure procedure proces process proffesor professor " +
            "proffessional professional proffessor professor prominant prominent pronouced pronounced " +
            "proove prove prooved proved propoganda propaganda propogate propagate propogation propagation " +
            "propper proper protocal protocol pumkin pumpkin pursuade persuade puting putting " +
            "quizes quizzes reasearch research reccomendations recommendations reccomended recommended " +
            "reccommended recommended receving receiving reciever receiver recievers receivers " +
            "recived received recomended recommended recompence recompense reconcilation reconciliation " +
            "rediculous ridiculous reenforced reinforced referal referral refering referring " +
            "reffered referred reffering referring refridgerator refrigerator regularily regularly " +
            "rehersal rehearsal reknown renown reknowned renowned remaing remaining " +
            "rememberance remembrance rendevous rendezvous repentence repentance reponsible responsible " +
            "representive representative republi republic requirment requirement resevoir reservoir " +
            "residental residential resistent resistant responce response responsibile responsible " +
            "responsibilites responsibilities responsiblities responsibilities responsiblity responsibility " +
            "ressurection resurrection resteraunt restaurant resturants restaurants reveiw review " +
            "reversable reversible rigourous rigorous rythem rhythm rythmic rhythmic sacrafice sacrifice " +
            "saftey safety safty safety sargant sergeant sargeant sergeant satelite satellite " +
            "satelites satellites sattelite satellite saxaphone saxophone scince science seach search " +
            "seeked sought seing seeing seldomly seldom senstive sensitive seperated separated " +
            "seperately separately seperates separates seperating separating seperation separation " +
            "seperatist separatist severly severely sevice service sheild shield shiping shipping " +
            "shrinked shrunk signficant significant similarily similarly similiarly similarly " +
            "simplier simpler slighly slightly smae same sofware software soilders soldiers soley solely " +
            "soliders soldiers somene someone somtimes sometimes somwhere somewhere sorceror sorcerer " +
            "sorrounding surrounding sovereignity sovereignty soverign sovereign specfic specific " +
            "sponser sponsor sponsered sponsored spreaded spread spred spread spritual spiritual " +
            "sqaure square stange strange stateman statesman statment statement steriods steroids " +
            "sterotypes stereotypes stiring stirring stlye style stomache stomach stong strong " +
            "strenghten strengthen strnad strand stucture structure studdy study studing studying " +
            "stuggling struggling subsidary subsidiary substract subtract succeded succeeded " +
            "successfull successful suceed succeed suceeded succeeded sucessfully successfully " +
            "sucide suicide supose suppose suppy supply supress suppress supressed suppressed " +
            "supressing suppressing suprising surprising suprisingly surprisingly surpress suppress " +
            "surprized surprised surprizing surprising surviver survivor swiming swimming syas says " +
            "symetrical symmetrical synonomous synonymous sytem system tabacco tobacco tahn than tast taste " +
            "tatoo tattoo teached taught technolgy technology tehy they temperment temperament " +
            "tendancies tendencies terrestial terrestrial theese these theif thief theives thieves " +
            "themselfs themselves theri their thigns things thoughout throughout threatend threatened " +
            "threatning threatening threee three thrid third throughly thoroughly througout throughout " +
            "thta that toghether together tomatos tomatoes trafficing trafficking transfering transferring " +
            "translater translator transporation transportation triology trilogy troup troupe " +
            "tution tuition twon town uncertainity uncertainty unconcious unconscious " +
            "undesireable undesirable unforgetable unforgettable unforgiveable unforgivable " +
            "unfortunatley unfortunately univeral universal univeristy university univerity university " +
            "univesity university unkown unknown unneccesary unnecessary unneccessary unnecessary " +
            "unprecendented unprecedented unsuccesful unsuccessful upcomming upcoming usally usually " +
            "useing using usualy usually ususally usually valuble valuable varities varieties " +
            "varity variety vehicule vehicle vell well venemous venomous vengance vengeance " +
            "vengence vengeance verison version villian villain visting visiting vistors visitors " +
            "warrent warrant wass was weas was wehn when whant want whcih which wheras whereas " +
            "whereever wherever whic which whith with wholey wholly whta what wief wife wille will " +
            "witheld withheld withh with witht with witn with wnat want wonderfull wonderful worls world " +
            "wtih with yatch yacht yeild yield yera year yeras years "
    };

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        for (String chunk : DATA) {
            String[] p = chunk.trim().split(" +");
            for (int i = 0; i + 1 < p.length; i += 2) MAP.put(p[i], p[i + 1]);
        }
    }

    static String get(String lowerWord) {
        return MAP.get(lowerWord);
    }

    static Map<String, String> all() {
        return Collections.unmodifiableMap(MAP);
    }
}
