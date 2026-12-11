(function(){
"use strict";
const $=id=>document.getElementById(id), native=()=>!!window.NativeAndroid;
const store=(key,value)=>localStorage.setItem("rl_"+key,JSON.stringify(value));
const read=(key,fallback)=>{try{const x=JSON.parse(localStorage.getItem("rl_"+key));return x===null?fallback:x}catch{return fallback}};
const S={lat:31.0409,lon:31.3785,city:"المنصورة (افتراضي)",method:"5",mode:"home",heading:null,bearing:0,prayers:null,tomorrow:null,surahs:[],suraId:1,readerSize:27,reciters:[],selected:null,visibleReciters:18,audioActive:false,locateRequested:false,prayerDone:{},tasbihCounters:{},phrase:"سبحان الله",goal:33};
Object.assign(S,read("state",{}));S.prayers=null;S.tomorrow=null;S.heading=null;S.selected=null;S.reciters=[];S.mode="home";
const names=["الفجر","الظهر","العصر","المغرب","العشاء"],keys=["Fajr","Dhuhr","Asr","Maghrib","Isha"],icons=["🌙","☀️","🌤️","🌅","🌌"];
const defaultSuras=["الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس","هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه","الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم","لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر","فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق","الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة","الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج","نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس","التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد","الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات","القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر","المسد","الإخلاص","الفلق","الناس"];
S.surahs=defaultSuras.map((name,i)=>({id:i+1,name:"سورة "+name}));

const V3={
 readerMode:read("readerMode","page"),page:read("mushafPage",1),
 selectedAyah:null,ayahCache:new Map(),favorites:read("favoriteAyahs",[]),
 reciterFavorites:read("favoriteReciters",[]),
 customPhrases:read("customPhrases",[]), adhkarCounts:read("adhkarCounts",{}), activeDhikr:read("activeDhikr",null),
 fontScale:read("fontScale",100), playingVerse:false,
 audioDuration:0, audioPosition:0, focusSura:1, selectedSource:"surah"
};
const juzPages=[1,22,42,62,82,102,121,142,162,182,201,222,242,262,282,302,322,342,362,382,402,422,442,462,482,502,522,542,562,582];
const azkar=window.RihlatAdhkarData||{morning:[],evening:[],after:[]};
function prettyMs(ms){ms=Math.max(0,Math.floor((Number(ms)||0)/1000));return pad(Math.floor(ms/60))+":"+pad(ms%60)}
function v3Font(){document.documentElement.style.setProperty("--appfont",(14*V3.fontScale/100).toFixed(1)+"px");$("appFontSize").textContent=V3.fontScale+"%"}
function textAyahInfo(){const a=V3.selectedAyah;if(!a)return;text("selectedAyahTitle",headingSura(a.surah.number)+" • آية "+a.numberInSurah);text("selectedAyahText",a.text);document.querySelectorAll(".ayah-chip.active").forEach(el=>el.classList.remove("active"));document.querySelector('[data-ayah-global="'+a.number+'"]')?.classList.add("active")}


const QuranIndex=window.RihlatQuranReader?.createIndex(window.RihlatQuranDB) || null;

/* One verified source joins each Quran ayah to precisely one publisher tafsir. */
let StudyIndex=null,studyError="";
try{
 StudyIndex=window.RihlatStudy.makeIndex(window.RihlatQuranDB,window.RihlatTafsirDB);
}catch(error){
 studyError="لا يمكن عرض تفسير غير مكتمل أو غير مطابق للمصحف. أعد تثبيت النسخة السليمة.";
}
let KhatmaPlan=window.RihlatStudy?.validPlan(read("khatmaPlan",null))||null;
let lastReading=StudyIndex
 ?window.RihlatStudy.validPosition(read("lastReading",null),StudyIndex)
 :null;
let currentTafsirGlobal=1,tafsirReturnView="quran",searchVisibleCount=20,searchDebounce=null,readingDebounce=null;

function quranFromDevice(type,id) {
 if(!QuranIndex)return null;
 const ayahs=type==="page"?QuranIndex.page(id):QuranIndex.surah(id);
 return ayahs && ayahs.length ? ayahs : null;
}

/*
 * Noor Al-Youm is read from the validated Uthmani Quran BUNDLED in the APK.
 * No manually retyped ayah, no network, no random reshuffling per app launch.
 * The local calendar date selects one complete ayah from a 48-verse rotation.
 */
const dailyNoorReferences=[
 [13,28],[2,152],[2,153],[3,139],[9,51],[15,99],[16,97],[17,82],
 [20,25],[20,26],[20,27],[20,28],[21,87],[21,88],[25,58],[28,24],
 [29,69],[33,41],[36,58],[39,53],[40,60],[41,30],[42,43],[53,39],
 [55,13],[55,60],[64,11],[65,3],[73,8],[89,27],[89,28],[89,29],
 [89,30],[93,3],[93,4],[93,5],[94,5],[94,6],[94,7],[94,8],
 [99,7],[99,8],[103,1],[103,2],[109,6],[112,1],[113,1],[114,1]
];
let dailyNoorAyah=null;
function dailyNoorIndex(now=new Date()){
 const dateSerial=Math.floor(Date.UTC(now.getFullYear(),now.getMonth(),now.getDate())/86400000);
 return ((dateSerial%dailyNoorReferences.length)+dailyNoorReferences.length)%dailyNoorReferences.length;
}
function renderDailyNoor(){
 if(!QuranIndex)return;
 const [surahId,numberInSurah]=dailyNoorReferences[dailyNoorIndex()];
 const ayah=QuranIndex.surah(surahId).find(a=>a.numberInSurah===numberInSurah);
 if(!ayah)return;
 dailyNoorAyah=ayah;
 const verseText=$("dailyNoorText");
 verseText.textContent="﴿ "+ayah.text+" ﴾";
 verseText.classList.toggle("is-long",ayah.text.length>125);
 $("dailyNoorSource").textContent=(ayah.surah.name||QuranIndex.surahName(surahId))+" — "+
   new Intl.NumberFormat("ar-EG",{useGrouping:false}).format(numberInSurah);
 $("dailyNoorDate").textContent=new Date().toLocaleDateString("ar-EG",{day:"numeric",month:"long"});
 $("dailyNoorOpen").disabled=false;
}
function openDailyNoor(){
 if(!dailyNoorAyah){toast("جارٍ تجهيز آية اليوم من المصحف");return}
 const target=dailyNoorAyah;
 view("quran");
 Promise.resolve(loadPage(target.page)).then(()=>{
  if(S.mode==="quran")chooseAyah(target.number);
 }).catch(()=>toast("تعذر فتح الآية في المصحف"));
}


/* Quran navigation and resume: reading a page is not automatically counted as
 * finishing a Khatma. Reading progress and manually confirmed completed pages
 * are separate objects, both stored on-device and included in backups. */
function rememberReading(ayah,ratio){
 if(!StudyIndex||!ayah)return;
 try{
  const next=window.RihlatStudy.position(ayah,ratio);
  lastReading=next;store("lastReading",next);renderReadingState();
 }catch(error){}
}
function rememberVisibleAyah(){
 const page=currentMushafPage();if(!page||!StudyIndex)return;
 const markers=[...page.querySelectorAll(".ayah-chip[data-ayah-global]")];
 if(!markers.length)return;
 const r=page.getBoundingClientRect();let best=markers[0];
 for(const el of markers){
  if(el.getBoundingClientRect().top<=r.top+Math.min(90,r.height*.25))best=el;
  else break;
 }
 const ay=V3.ayahCache.get(Number(best.dataset.ayahGlobal));
 if(!ay)return;
 const max=Math.max(1,page.scrollHeight-page.clientHeight);
 rememberReading(ay,page.scrollTop/max);
}
function queueRememberVisibleAyah(){
 clearTimeout(readingDebounce);
 readingDebounce=setTimeout(rememberVisibleAyah,350);
}
function renderReadingState(){
 const v=lastReading;
 const label=v?"آخر قراءة: "+headingSura(v.surah)+" • الآية "+v.verse+" • صفحة "+v.page
              :"لم تبدأ القراءة بعد. افتح آية في المصحف وسيُحفظ مكانك تلقائيًا.";
 text("quranLastReadHint",label);
 const studyHome=KhatmaPlan&&window.RihlatStudy.status(KhatmaPlan);
 text("homeStudyState",studyHome?
  "الختمة "+studyHome.percent+"% • "+studyHome.pendingToday+" صفحة للوصول إلى هدف اليوم"
  :v?label:"ابدأ خطة ختمة أو تابع آخر آية قرأتها.");
}
async function openStudyVerse(record,scrollRatio){
 if(!record)return;
 view("quran");
 await loadPage(record.page);
 if(S.mode!=="quran")return;
 const ay=V3.ayahCache.get(record.global);
 if(ay){
  V3.selectedAyah=ay;textAyahInfo();
  const target=$("quranContent").querySelector('[data-ayah-global="'+record.global+'"]');
  const page=currentMushafPage();
  if(page&&target){
   if(typeof scrollRatio==="number")page.scrollTop=Math.max(0,(page.scrollHeight-page.clientHeight)*scrollRatio);
   else {
    const pageRect=page.getBoundingClientRect(),targetRect=target.getBoundingClientRect();
    page.scrollTop+=targetRect.top-pageRect.top-Math.min(115,page.clientHeight*.2);
   }
   requestAnimationFrame(syncMushafRail);
  }
  const currentPage=currentMushafPage();
  const currentRatio=currentPage&&currentPage.scrollHeight>currentPage.clientHeight
   ?currentPage.scrollTop/(currentPage.scrollHeight-currentPage.clientHeight):0;
  rememberReading(ay,currentRatio);
 }
}
function continueReading(){
 const saved=StudyIndex&&window.RihlatStudy.validPosition(lastReading,StudyIndex);
 if(!saved){view("quran");toast("ابدأ قراءة آية أولًا، وسيُحفظ موضعك تلقائيًا.");return}
 const record=StudyIndex.get(saved.surah,saved.verse);
 openStudyVerse(record,saved.ratio).catch(()=>toast("تعذر فتح آخر موضع قراءة"));
}
function saveKhatma(next){
 KhatmaPlan=window.RihlatStudy.validPlan(next);
 store("khatmaPlan",KhatmaPlan);
 renderKhatma();renderReadingState();
}
function renderKhatma(){
 const setup=$("khatmaSetup"),active=$("khatmaActive");
 setup.hidden=Boolean(KhatmaPlan);
 active.hidden=!KhatmaPlan;
 if(!KhatmaPlan)return;
 const st=window.RihlatStudy.status(KhatmaPlan);
 text("khatmaPercent",st.percent+"%");
 $("khatmaProgress").value=st.percent;
 text("khatmaCompleted",st.achieved+" صفحة مكتملة");
 text("khatmaRemaining",st.remainingPages+" صفحة متبقية");
 text("khatmaPlanDates","بدأت "+KhatmaPlan.startDate+" • "+KhatmaPlan.targetDays+" يوم");
 const from=Math.max(st.fromPage,Math.min(604,st.goalRange[0]));
 const target=st.targetToday;
 text("khatmaTodayRange",st.completed?"الحمد لله، أتممت الختمة!"
  :st.pendingToday===0?"أنجزت هدف اليوم ✓"
  :"من الصفحة "+Math.min(st.fromPage,target)+" إلى الصفحة "+target);
 text("khatmaAdvice",st.completed?"تم حفظ إنجاز الختمة في جهازك."
  :st.late?"متأخر عن الجدول؛ المطلوب لتعويض التأخير اليوم: "+st.pendingToday+" صفحة."
  :"ورد اليوم "+st.dailyPages+" صفحة (متوسط "+st.pagesPerDay+" صفحة يوميًا). الإنجاز لا يُسجّل إلا بتأكيدك.");
 text("khatmaScheduleState",st.completed?"مبروك إكمال 604 صفحات."
  :"متبقّي "+st.daysLeft+" يوم من الخطة • المعدل المطلوب الآن "+st.neededPerDay+" صفحة يوميًا.");
 $("khatmaMarkPage").min=String(KhatmaPlan.startPage);
 $("khatmaMarkPage").value=String(Math.min(604,Math.max(KhatmaPlan.completedPage+1,st.targetToday)));
 const actions=["khatmaMarkToday","khatmaMarkToPage"];
 for(const name of actions)document.querySelector('[data-action="'+name+'"]').disabled=st.completed;
 document.querySelector('[data-action="khatmaUndo"]').disabled=!KhatmaPlan.logs.length;
 const history=$("khatmaHistory");history.textContent="";
 if(!KhatmaPlan.logs.length){history.textContent="لم يتم تسجيل صفحات منجزة بعد.";return}
 for(const item of KhatmaPlan.logs.slice(-12).reverse()){
  const p=document.createElement("div");p.className="study-history-item";
  p.textContent=item.date+" • من الصفحة "+(item.before+1)+" إلى "+item.after+
   " • "+(item.after-item.before)+" صفحة";
  history.appendChild(p);
 }
}
function startKhatma(){
 const days=Number($("khatmaDays").value),startPage=Number($("khatmaStartPage").value);
 if(KhatmaPlan&&!confirm("سيتم استبدال خطة الختمة الحالية. هل تريد المتابعة؟"))return;
 try{
  saveKhatma(window.RihlatStudy.createPlan({days,startPage}));
  toast("تم إنشاء خطة الختمة اليومية بنجاح");
 }catch(error){toast("راجع عدد الأيام وصفحة البداية من 1 إلى 604")}
}
function markKhatmaTo(page){
 if(!KhatmaPlan)return;
 const to=Number(page);
 if(!Number.isInteger(to)||to<KhatmaPlan.startPage||to>604){
  toast("اختر صفحة صحيحة بين "+KhatmaPlan.startPage+" و604");return;
 }
 if(to<=KhatmaPlan.completedPage){toast("هذه الصفحات مسجّلة بالفعل.");return}
 if(!confirm("هل أتممت القراءة حتى الصفحة "+to+" بالفعل؟"))return;
 saveKhatma(window.RihlatStudy.markPlan(KhatmaPlan,to));
 toast("تم تسجيل الإنجاز في ختمتك ✓");
}
function startKhatmaReading(){
 if(!KhatmaPlan){view("khatma");return}
 const st=window.RihlatStudy.status(KhatmaPlan);
 if(st.completed){toast("مبارك، ختمتك مكتملة");return}
 const next=Math.min(604,Math.max(KhatmaPlan.startPage,KhatmaPlan.completedPage+1));
 const position=StudyIndex&&window.RihlatStudy.validPosition(lastReading,StudyIndex);
 // Resume the *actual last ayah* only if it lies inside today's unfinished
 // khatma portion. Never skip unconfirmed pages.
 if(position&&position.page>=next&&position.page<=Math.max(next,st.targetToday)){
  const verse=StudyIndex.get(position.surah,position.verse);
  if(verse){openStudyVerse(verse,position.ratio).catch(()=>toast("تعذر استكمال الورد"));return}
 }
 const first=QuranIndex?.page(next)?.[0];
 if(!first){toast("تعذر العثور على الصفحة");return}
 openStudyVerse(StudyIndex.get(first.surah.number,first.numberInSurah))
  .catch(()=>toast("تعذر عرض الورد"));
}
function renderStudySearch(append){
 const query=$("verseSearch").value.trim();
 const results=$("searchResults");
 if(!append){searchVisibleCount=20;results.textContent=""}
 if(!StudyIndex){
  text("searchCount",studyError);$("searchMore").hidden=true;return;
 }
 if(query.length<2){text("searchCount","اكتب كلمة عربية أو عبارة، أو مرجع مثل 2:255");$("searchMore").hidden=true;return}
 const scope=$("searchScope").value,surah=Number($("searchSurah").value)||0,matchMode=$("searchMatchMode").value;
 const page=StudyIndex.search(query,{scope,surah,matchMode,offset:append?searchVisibleCount:0,limit:20});
 const numberShown=append?searchVisibleCount+page.items.length:page.items.length;
 text("searchCount",page.total+" نتيجة في "+(scope==="tafsir"?"التفسير الميسّر":"نص القرآن")+
  " • عرض "+numberShown);
 if(!page.total){
  const empty=document.createElement("p");empty.className="note";
  empty.textContent="لا توجد نتائج مطابقة. جرّب كلمة أخرى أو البحث دون تشكيل.";
  results.appendChild(empty);
 }
 page.items.forEach(item=>{
  const box=document.createElement("article");box.className="study-search-card";
  const head=document.createElement("h3");
  head.textContent=headingSura(item.surah)+" • آية "+item.verse+" • صفحة "+item.page;
  const line=document.createElement("p");line.dir="rtl";line.textContent=item.text;
  const actions=document.createElement("div");actions.className="row wrap";
  const open=document.createElement("button");open.className="btn";
  open.textContent="📖 افتح في المصحف";open.dataset.action="openStudyResult";
  open.dataset.global=String(item.global);
  const tafsir=document.createElement("button");tafsir.className="btn alt";
  tafsir.textContent="📚 التفسير الميسّر";tafsir.dataset.action="studyResultTafsir";
  tafsir.dataset.global=String(item.global);
  actions.append(open,tafsir);box.append(head,line,actions);results.appendChild(box);
 });
 searchVisibleCount=numberShown;
 $("searchMore").hidden=numberShown>=page.total;
}
function showVerseTafsir(global,from){
 if(!StudyIndex){toast(studyError);return}
 const item=StudyIndex.getGlobal(global);
 if(!item){toast("رقم الآية غير صحيح");return}
 if(from)tafsirReturnView=from;
 else if(S.mode!=="tafsir")tafsirReturnView=S.mode;
 currentTafsirGlobal=item.global;
 text("tafsirReference",headingSura(item.surah)+" • الآية "+item.verse+" • صفحة "+item.page);
 text("tafsirQuranText","﴿ "+item.text+" ﴾");
 // Verbatim tafsir and footnotes, no AI paraphrase, truncation or HTML injection.
 text("tafsirExplanation",item.tafsir);
 $("tafsirFootnotes").hidden=!item.footnotes.trim();
 text("tafsirFootnotes",item.footnotes);
 const m=StudyIndex.tafsirMeta;
 text("tafsirAttribution","المصدر: "+m.title+" • "+m.publisher+
  " • موسوعة القرآن الكريم QuranEnc.com • الإصدار "+m.version+
  " • نقل كما ورد دون تعديل");
 view("tafsir");
}
function prepareSearchSurahs(){
 const select=$("searchSurah");
 S.surahs.forEach(s=>{const opt=document.createElement("option");opt.value=s.id;opt.textContent=s.name;select.appendChild(opt)});
}

function showQuranAvailability() {
 const box=$("readerAvailability");
 box.textContent=QuranIndex&&QuranIndex.verseCount===6236
  ?"✅ المصحف العثماني كامل (114 سورة، 604 صفحة)، محفوظ داخل التطبيق ويعمل بلا إنترنت."
  :"⚠️ نسخة المصحف المحلية غير موجودة؛ سيحاول التطبيق جلب الآيات بالإنترنت.";
}


/* On-device cache for 7 days of alarms. The Android BroadcastReceiver refreshes
 * monthly data after reboot/overnight without the WebView being open. */
let cachedPrayerCalendar=read("prayerCalendar",{});
let cachedPrayerTimezone=read("prayerTimezone","");
let cacheLocationKey=read("prayerCacheLocation","");
let prayerFetchGeneration=0;
function locationFingerprint(){return [S.lat.toFixed(4),S.lon.toFixed(4),S.method].join(":")}
function invalidatePrayerCalendar(){
 prayerFetchGeneration++;
 cachedPrayerCalendar={};cachedPrayerTimezone="";cacheLocationKey=locationFingerprint();
 store("prayerCalendar",{});store("prayerTimezone","");store("prayerCacheLocation",cacheLocationKey);
}
if(cacheLocationKey!==locationFingerprint())invalidatePrayerCalendar();
function readNativeAlarmPermissions(){
 try{
  if(native()&&typeof NativeAndroid.getAlarmPermissionState==="function")
   window.onNativeAlarmPermissionState(JSON.parse(NativeAndroid.getAlarmPermissionState()));
 }catch(e){}
}
window.onNativeAlarmPermissionState=function(info){
 try{
  const p=typeof info==="string"?JSON.parse(info):info;
  if(!p)return;
  const parts=[
   "الإشعارات "+(p.notifications?"✓":"غير مسموحة"),
   "المنبّهات الدقيقة "+(p.exact?"✓":"تحتاج إذن"),
   "شاشة الأذان "+(p.fullScreenPermission?"✓":"تحتاج إذن")
  ];
  text("alarmPermissionSummary",parts.join(" • "));
  const problems=[];
  if(!p.notifications)problems.push("إشعارات التطبيق غير مسموحة أو محظورة من إعدادات الهاتف.");
  if(!p.exact)problems.push("المنبهات الدقيقة غير مسموحة؛ قد تتأخر مواقيت الأذان.");
  if(!p.fullScreenPermission&&p.fullScreenEnabled)problems.push("شاشة الأذان الكاملة غير مسموحة؛ سيظهر إشعار بدل الشاشة.");
  if(!p.fullScreenEnabled)problems.push("ظهور شاشة الأذان على القفل مُعطّل من التطبيق.");
  if(p.adhanChannel===false)problems.push("قناة إشعار الأذان مغلقة من أندرويد.");
  if(p.earlyChannel===false)problems.push("قناة التذكير قبل الصلاة مغلقة.");
  if(p.dailyChannel===false)problems.push("قناة الذكر اليومي مغلقة.");
  if(p.scheduleConfigured===false)problems.push("لم يتم حفظ جدول الصلاة بعد؛ اختر مدينة وحدّث المواقيت بالإنترنت.");
  if(p.powerSaver===true)problems.push("وضع توفير الطاقة مفعّل وقد يؤخّر بعض التنبيهات.");
  const box=$("alarmHealthDetails");
  box.classList.toggle("warn",problems.length>0);
  box.textContent=problems.length?problems.join(" • "):
   "✓ الصلاحيات الأساسية تسمح بالتنبيهات على هذا الجهاز. اختبر الأذان بعد دقيقة مع قفل الشاشة؛ بعض الشركات تفرض قيودًا إضافية.";
  if(p.batteryUnrestricted===false&&p.powerSaver===true)
   box.textContent+=" راجع إعدادات بطارية التطبيق إذا ظهر تأخير.";
 }catch(e){}
};
window.onNativePrayerCompletion=function(info){
 try{
  const result=typeof info==="string"?JSON.parse(info):info;
  if(!result||result.date!==dateKey()||!result.items)return;
  const done=getDone();
  for(const key of keys)if(result.items[key]===true)done[key]=true;
  persist();renderPrayers();
 }catch(e){}
};
function syncNativePrayerCompletion(){
 try{
  if(native()&&typeof NativeAndroid.getCompletedPrayers==="function")
   window.onNativePrayerCompletion(JSON.parse(NativeAndroid.getCompletedPrayers()));
 }catch(e){}
}
async function loadMonthlyPrayerCache(generation){
 const dates=[new Date(),new Date()];
 dates[1].setDate(dates[1].getDate()+PrayerCalendarDaysAhead);
 const months=[...new Map(dates.map(d=>[d.getFullYear()+"-"+(d.getMonth()+1),[d.getFullYear(),d.getMonth()+1]])).values()];
 let additions=0;
 for(const [year,month] of months){
  let result;
  try{
   result=await fetchJson("https://api.aladhan.com/v1/calendar/"+year+"/"+month+"?latitude="+S.lat+"&longitude="+S.lon+"&method="+S.method);
  }catch(e){continue}
  if(generation!==prayerFetchGeneration)return;
  const rows=Array.isArray(result.data)?result.data:[];
  if(rows.length<25)continue;
  for(const item of rows){
   const date=item?.date?.gregorian?.date,parts=typeof date==="string"?date.split("-"):[];
   if(parts.length!==3||!item.timings?.Fajr||!item.timings?.Isha)continue;
   const key=parts[2]+"-"+parts[1]+"-"+parts[0];
   if(!/^\d{4}-\d{2}-\d{2}$/.test(key))continue;
   cachedPrayerCalendar[key]=item.timings;additions++;
   if(item.meta?.timezone)cachedPrayerTimezone=item.meta.timezone;
  }
 }
 if(generation!==prayerFetchGeneration)return;
 if(additions){
  store("prayerCalendar",cachedPrayerCalendar);
  store("prayerTimezone",cachedPrayerTimezone);
  store("prayerCacheLocation",locationFingerprint());
  sendSchedule();
 }
}
const PrayerCalendarDaysAhead=6;

const toasts=[];let toastTimeout=0,audioUrl=null,audioPlayer=$("browserAudio"),readerSeq=0,reciterTimeout=0;
function toast(m){$("toast").textContent=m;$("toast").classList.add("show");clearTimeout(toastTimeout);toastTimeout=setTimeout(()=>$("toast").classList.remove("show"),3400);}
function text(id,v){$(id).textContent=v;}
function persist(){const {lat,lon,city,method,readerSize,suraId,prayerDone,tasbihCounters,phrase,goal}=S;store("state",{lat,lon,city,method,readerSize,suraId,prayerDone,tasbihCounters,phrase,goal})}
function callNative(method,...args){try{if(native()&&typeof NativeAndroid[method]==="function"){NativeAndroid[method](...args);return true}}catch(e){toast("تعذر الاتصال بخدمة أندرويد")}return false}
function dateKey(d=new Date()){return [d.getFullYear(),String(d.getMonth()+1).padStart(2,"0"),String(d.getDate()).padStart(2,"0")].join("-")}
function getDone(){let today=dateKey();if(S.prayerDone.date!==today)S.prayerDone={date:today,items:{}};return S.prayerDone.items}
function pad(n){return String(n).padStart(2,"0")}
function timeText(v){const x=/^(\d+):(\d+)/.exec(v||"");return x?pad(+x[1])+":"+pad(+x[2]):"--:--"}
function atLocal(t,addDays){const m=/^(\d+):(\d+)/.exec(t||"");if(!m)return null;const d=new Date();d.setHours(+m[1],+m[2],0,0);if(addDays)d.setDate(d.getDate()+addDays);return d}
function view(name){if(mushafImmersive&&name!=="quran")setMushafFullscreen(false);
 if(S.mode==="tafsirBook"&&name!=="tafsirBook")window.RihlatTafsirBook?.onLeave();
 S.mode=name;document.querySelectorAll(".view").forEach(el=>el.classList.toggle("active",el.dataset.view===name));document.querySelectorAll("nav button").forEach(el=>el.classList.toggle("active",el.dataset.go===name));window.scrollTo(0,0);if(name==="quran"&&!$("quranContent").dataset.loaded)loadPage(V3.page);if(name==="reciters"&&!recitersFetchAttempted)loadReciters();if(name==="qibla"){drawCompass();if(native())callNative("setCompassEnabled",true)}else if(native())callNative("setCompassEnabled",false);if(name==="prayers"){renderPrayers();renderModes();readNativeAlarmPermissions()}if(name==="adhkar")renderAdhkar();if(name==="khatma")renderKhatma();if(name==="quranSearch")renderStudySearch(false);
 if(name==="tafsirBook")window.RihlatTafsirBook?.enter();}
function setSuras(){juzPages.forEach((v,i)=>{const opt=document.createElement("option");opt.value=i+1;opt.textContent="الجزء "+(i+1);$("juzSelect").appendChild(opt)});["surahSelect","audioSurah"].forEach(id=>{const select=$(id);select.textContent="";S.surahs.forEach(s=>{let option=document.createElement("option");option.value=s.id;option.textContent=s.name;select.appendChild(option)})});$("surahSelect").value=S.suraId;$("audioSurah").value=S.suraId}
function headingSura(id){return S.surahs[id-1]?.name||"سورة"}
function renderDate(){text("dateText",new Date().toLocaleDateString("ar-EG",{weekday:"long",day:"numeric",month:"long",year:"numeric"}));text("cityText",S.city);text("locationState","الموقع الحالي: "+S.city)}
function renderPrayers(){const done=getDone();$("prayerTiles").textContent="";$("prayerChecks").textContent="";names.forEach((name,i)=>{const p=document.createElement("button");p.className="prayer"+(done[keys[i]]?" done":"");p.innerHTML='<i>'+icons[i]+'</i><strong>'+name+'</strong><small>'+timeText(S.prayers&&S.prayers[keys[i]])+'</small><span class="check-icon">'+(done[keys[i]]?"✓":"&nbsp;")+'</span>';p.dataset.action="togglePrayer";p.dataset.prayer=keys[i];$("prayerTiles").appendChild(p);
const line=document.createElement("label");line.className="prayer-setting";line.innerHTML='<span><span class="name">'+name+'</span><small>'+timeText(S.prayers&&S.prayers[keys[i]])+'</small></span>';const box=document.createElement("input");box.type="checkbox";box.checked=!!done[keys[i]];box.dataset.prayerCheck=keys[i];line.append(box);$("prayerChecks").appendChild(line)});
text("prayedTotal",Object.values(done).filter(Boolean).length+" من 5");tickCountdown()}
function togglePrayer(key,value){const d=getDone();d[key]=value===undefined?!d[key]:!!value;persist();callNative("setPrayerDoneToday",key,!!d[key]);renderPrayers();toast(d[key]?"تم تسجيل الصلاة ✅":"تم إلغاء علامة الصلاة")}
function tickCountdown(){if(!S.prayers)return;let next=null,n="",t=null;const now=new Date();for(let i=0;i<keys.length;i++){const x=atLocal(S.prayers[keys[i]],0);if(x&&x>now){next=x;n=names[i];t=keys[i];break}}
if(!next&&S.tomorrow){next=atLocal(S.tomorrow.Fajr,1);n="الفجر";t="Fajr"}if(!next){next=atLocal(S.prayers.Fajr,1);n="الفجر";t="Fajr"}if(!next)return;let sec=Math.max(0,Math.floor((next-now)/1000));text("countdown",pad(Math.floor(sec/3600))+":"+pad(Math.floor(sec/60)%60)+":"+pad(sec%60));text("nextPrayer",n);text("nextNote","الوقت القادم • "+timeText(t==="Fajr"&&S.tomorrow&&next.getDate()!==now.getDate()?S.tomorrow.Fajr:S.prayers[t]));document.querySelectorAll(".prayer").forEach(el=>el.classList.toggle("today",el.dataset.prayer===t));}
const networkRequests={};let networkSeq=1;
window.__nativeNetworkResponse=function(id,ok,data){const p=networkRequests[id];if(!p)return;delete networkRequests[id];clearTimeout(p.timer);if(!ok){p.reject(Error(String(data)));return}try{p.resolve(JSON.parse(data))}catch(e){p.reject(e)}};
async function fetchJson(url){
 if(native()&&typeof NativeAndroid.httpGet==="function"){
  return new Promise((resolve,reject)=>{
   const id=networkSeq++;
   const timer=setTimeout(()=>{delete networkRequests[id];reject(Error("انتهت مهلة الاتصال"))},26000);
   networkRequests[id]={resolve,reject,timer};
   try{NativeAndroid.httpGet(id,url)}catch(e){clearTimeout(timer);delete networkRequests[id];reject(e)}
  });
 }
 const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),20000);
 try{const r=await fetch(url,{signal:controller.signal,cache:"no-store"});if(!r.ok)throw Error("HTTP "+r.status);return await r.json()}
 finally{clearTimeout(timer)}
}
function sendSchedule(){if(!S.prayers)return;const modes={};names.forEach((n,i)=>modes[keys[i]]=$("mode"+keys[i])?.value||"adhan");const payload={date:dateKey(),lat:S.lat,lon:S.lon,method:S.method,city:S.city,timezone:cachedPrayerTimezone,calendar:cachedPrayerCalendar,enabled:$("alertsEnabled").checked,prePrayerEnabled:$("prePrayerAlerts").checked,dailyDhikrEnabled:$("dailyAdhkarAlerts").checked,modes,times:S.prayers,tomorrow:S.tomorrow||S.prayers,done:getDone(),adhanSource:$("adhanSource").value};callNative("schedulePrayerAlarms",JSON.stringify(payload));
 if(native())setTimeout(readNativeAlarmPermissions,900);}
async function fetchTimings(){
 const generation=++prayerFetchGeneration;
 text("nextPrayer","جارٍ التحديث...");
 try{
  const now=new Date();
  const date=pad(now.getDate())+"-"+pad(now.getMonth()+1)+"-"+now.getFullYear();
  const url="https://api.aladhan.com/v1/timings/"+date+"?latitude="+S.lat+"&longitude="+S.lon+"&method="+S.method;
  const today=await fetchJson(url);
  if(generation!==prayerFetchGeneration)return;
  if(!today?.data?.timings)throw Error("لا توجد مواقيت");
  S.prayers=today.data.timings;
  if(today.data.meta?.timezone)cachedPrayerTimezone=today.data.meta.timezone;
  const next=new Date(now);next.setDate(next.getDate()+1);
  try{
   const request=await fetchJson("https://api.aladhan.com/v1/timings/"+
    pad(next.getDate())+"-"+pad(next.getMonth()+1)+"-"+next.getFullYear()+
    "?latitude="+S.lat+"&longitude="+S.lon+"&method="+S.method);
   if(generation!==prayerFetchGeneration)return;
   S.tomorrow=request.data.timings;
  }catch(e){S.tomorrow=S.prayers}
  text("prayerDate","اليوم • "+S.city);
  renderPrayers();sendSchedule();
  // Backfill seven local calendar days for Doze/reboot/offline operation.
  loadMonthlyPrayerCache(generation).catch(()=>{});
 }catch(e){
  if(generation!==prayerFetchGeneration)return;
  text("nextPrayer","تعذّر تحديث المواقيت");
  text("nextNote","سيحتفظ أندرويد بآخر مواعيد محفوظة حتى تتصل بالإنترنت");
  text("countdown","--:--:--");
  toast("تأكّد من الإنترنت لتحديث مواقيت الأيام القادمة");
 }
}

function requestLocation(){S.locateRequested=true;text("locationState","جارٍ طلب إذن الموقع وتحديد الإحداثيات...");if(callNative("requestLocation"))return;if(navigator.geolocation){navigator.geolocation.getCurrentPosition(p=>window.onNativeLocation(p.coords.latitude,p.coords.longitude,p.coords.accuracy),e=>window.onNativeLocationError(e.message),{enableHighAccuracy:true,timeout:25000,maximumAge:0})}else window.onNativeLocationError("جهازك لا يدعم تحديد الموقع")}
window.onNativeLocation=function(lat,lon,accuracy){lat=Number(lat);lon=Number(lon);if(!isFinite(lat)||!isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180){window.onNativeLocationError("إحداثيات غير صحيحة");return}S.lat=lat;S.lon=lon;S.city="موقعي الحالي";invalidatePrayerCalendar();persist();renderDate();updateBearing();fetchTimings();toast("تم تحديث الموقع بدقة "+Math.round(Number(accuracy)||0)+" متر")};
window.onNativeLocationError=function(message){text("locationState","خطأ في تحديد الموقع: "+message);toast("لم يتم تحديد الموقع: "+message)};

function updateBearing(){
 const lat=S.lat*Math.PI/180,lon=(39.8262-S.lon)*Math.PI/180,m=21.4225*Math.PI/180;
 S.bearing=(Math.atan2(Math.sin(lon),Math.cos(lat)*Math.tan(m)-Math.sin(lat)*Math.cos(lon))*180/Math.PI+360)%360;
 text("bearingText",S.bearing.toFixed(1)+"°");
 const a=2*Math.asin(Math.sqrt(Math.sin((21.4225-S.lat)*Math.PI/360)**2+Math.cos(lat)*Math.cos(21.4225*Math.PI/180)*Math.sin((39.8262-S.lon)*Math.PI/360)**2));
 text("distanceToKaaba",(6371*a).toFixed(0)+" كم");drawCompass();
}
let smoothHeading=null,drawAngle=null,lastCompass=0;
function drawCompass(){
 if(S.bearing===null)return;
 const target=S.bearing-(smoothHeading===null?0:smoothHeading);
 if(drawAngle===null)drawAngle=target;
 else drawAngle+=((target-drawAngle+540)%360)-180;
 $("needle").style.transition="transform 95ms linear";
 $("needle").style.transform="translate(-50%,-50%) rotate("+drawAngle+"deg)";
 $("needle").style.opacity=smoothHeading===null?".22":"1";
 text("compassStatus",smoothHeading===null?"زاوية مكة بالنسبة للشمال محسوبة، لكن اتجاه الهاتف غير متاح بعد؛ السهم ليس اتجاهًا مباشرًا حتى تعمل الحساسات.":"اتجاه الهاتف "+Math.round((smoothHeading+360)%360)+"° — وجّه أعلى الهاتف مع السهم الأخضر");
}
window.onNativeHeading=function(h){
 h=Number(h);if(!Number.isFinite(h))return;
 const now=performance.now();if(now-lastCompass<35)return;lastCompass=now;
 if(smoothHeading===null)smoothHeading=h;
 else smoothHeading+=(((h-smoothHeading+540)%360)-180)*.42;
 S.heading=(smoothHeading+360)%360;drawCompass();
};
window.onNativeCompassDiagnostics=function(code,details){
 const messages={
  waiting:"جارٍ تشغيل حساسات الاتجاه...",
  active:"✅ البوصلة تستقبل قراءات الحركة الآن.",
  fallback:"تم التحويل إلى مستشعر اتجاه بديل.",
  missing:"⚠️ الهاتف لا يحتوي على المستشعرات اللازمة لتحديد الشمال. GPS يحدد موقعك فقط ولا يقيس اتجاه الهاتف. استخدم البوصلة الخارجية أو الخرائط.",
  timeout:"⚠️ المستشعرات موجودة لكن لم ترسل قراءات. جرّب زر «فحص البوصلة»، وافحص وضع توفير الطاقة.",
  blocked:"تعذّر تشغيل المستشعر. حاول إعادة فتح التطبيق.",
  retry:"جارٍ إعادة اختبار الحساسات..."
 };
 text("compassHardware",(messages[code]||"حالة البوصلة")+ (details?" • "+String(details):""));
 if(code==="missing"||code==="timeout")text("sensorAccuracy","تحقق من الحساس");
};
window.onNativeSensorAccuracy=function(state){
 const info={good:"دقيقة ✓",medium:"متوسطة",low:"تحتاج معايرة ⚠️",unavailable:"لا يوجد حساس"};
 text("sensorAccuracy",info[state]||"جارٍ التحسس");
};

/*
 * Fullscreen reuses the SAME quranContent DOM and current V3.page,
 * keeping the horizontal photo-like swipe and the vertical reading rail.
 * Android's native bridge hides both system bars only while reading.
 */
let mushafImmersive=false;
function setMushafFullscreen(enable){
 const next=Boolean(enable);
 if(next&&S.mode!=="quran")view("quran");
 if(mushafImmersive===next)return;
 mushafImmersive=next;
 document.body.classList.toggle("mushaf-immersive",next);
 callNative("setMushafImmersive",next);
 text("mushafFullscreenPage","صفحة "+V3.page+" / 604");
 requestAnimationFrame(()=>{
  resetMushafGallery();
  syncMushafRail();
  requestAnimationFrame(syncMushafRail);
 });
}
window.onNativeMushafFullscreenChange=function(isFullscreen){
 if(!isFullscreen&&mushafImmersive)setMushafFullscreen(false);
};

function showReaderMode(){
 $("modePage").classList.toggle("chosen",V3.readerMode==="page");$("modeSurah").classList.toggle("chosen",V3.readerMode==="surah");
 $("modeSurah").classList.toggle("alt",V3.readerMode!=="surah");$("modePage").classList.toggle("alt",V3.readerMode!=="page");
 text("mushafPageLabel","صفحة "+V3.page+" من 604");
 text("mushafFullscreenPage","صفحة "+V3.page+" / 604");$("pageJump").value=V3.page;
 let part=0;for(let i=0;i<juzPages.length;i++){if(juzPages[i]<=V3.page)part=i}$("juzSelect").value=Math.max(1,part+1);
}

/*
 * Real horizontally draggable page gallery.
 * Three physical pages stay side by side: previous | current | next.
 * The browser's native horizontal scroll + snap follows the user's finger,
 * unlike the old touchend callback that swapped the page only after a swipe.
 * LTR is used for the horizontal TRACK only, so dragging right-to-left goes
 * to the next Mushaf page; all Arabic page CONTENT remains RTL.
 */
const mushafGallery={rebuilding:false,touching:false,settleTimer:null};

/* Separate vertical reading inside each Mushaf page from horizontal page swipes.
 * The slim rail from the reference image tracks scrollTop and can be dragged. */
function currentMushafPage(){
 return $("quranContent").querySelector(".mushaf-slide:nth-child(2) .page");
}
function syncMushafRail(){
 const page=currentMushafPage(),rail=$("mushafScrollbar"),track=$("mushafScrollTrack"),thumb=$("mushafScrollThumb");
 if(!page||!rail||!track||!thumb)return;
 const max=Math.max(0,page.scrollHeight-page.clientHeight);
 const trackHeight=track.clientHeight||1;
 const thumbHeight=Math.max(25,Math.min(trackHeight,max?trackHeight*page.clientHeight/page.scrollHeight:trackHeight));
 const progress=max?Math.min(1,Math.max(0,page.scrollTop/max)):0;
 thumb.style.height=thumbHeight+"px";
 thumb.style.transform="translateY("+Math.round(progress*(trackHeight-thumbHeight))+"px)";
 track.setAttribute("aria-valuenow",String(Math.round(progress*100)));
 rail.classList.toggle("is-idle",max<2);
}
function scrollMushafVertically(amount){
 const page=currentMushafPage();if(!page)return;
 page.scrollBy({top:amount,behavior:"smooth"});
}
(function installMushafRail(){
 const track=$("mushafScrollTrack");
 let dragging=false,pointerId=null;
 function moveTo(clientY){
  const page=currentMushafPage();if(!page)return;
  const rect=track.getBoundingClientRect(),thumb=$("mushafScrollThumb");
  const thumbH=thumb.getBoundingClientRect().height;
  const fraction=Math.max(0,Math.min(1,(clientY-rect.top-thumbH/2)/Math.max(1,rect.height-thumbH)));
  page.scrollTop=Math.round(fraction*Math.max(0,page.scrollHeight-page.clientHeight));
  syncMushafRail();
 }
 track.addEventListener("pointerdown",event=>{
  dragging=true;pointerId=event.pointerId;
  try{track.setPointerCapture(pointerId)}catch(_){}
  moveTo(event.clientY);event.preventDefault();
 });
 track.addEventListener("pointermove",event=>{if(dragging&&event.pointerId===pointerId){moveTo(event.clientY);event.preventDefault()}});
 function end(event){if(dragging&&event.pointerId===pointerId){dragging=false;pointerId=null}}
 track.addEventListener("pointerup",end);track.addEventListener("pointercancel",end);
 track.addEventListener("keydown",event=>{
  const page=currentMushafPage();if(!page)return;
  let top=null;
  if(event.key==="ArrowDown")top=page.scrollTop+90;
  if(event.key==="ArrowUp")top=page.scrollTop-90;
  if(event.key==="PageDown")top=page.scrollTop+page.clientHeight*.8;
  if(event.key==="PageUp")top=page.scrollTop-page.clientHeight*.8;
  if(event.key==="Home")top=0;
  if(event.key==="End")top=page.scrollHeight;
  if(top!==null){page.scrollTop=top;event.preventDefault()}
 });
 window.addEventListener("resize",()=>requestAnimationFrame(syncMushafRail),{passive:true});
})();

function slideAyahs(pageNumber,kind,surahAyahs,activeAyahs){
 if(pageNumber<1||pageNumber>604)return null;
 if(kind==="surah"){
  if(!V3.surahPages.includes(pageNumber))return null;
  const result=surahAyahs.filter(a=>a.page===pageNumber);
  return result.length?result:null;
 }
 const local=quranFromDevice("page",pageNumber);
 return local||(pageNumber===V3.page?activeAyahs:null);
}
function makeMushafSlide(pageNumber,ayahs,kind,selected){
 const slide=document.createElement("div");
 slide.className="mushaf-slide";
 slide.dataset.page=String(pageNumber);
 slide.dataset.available=ayahs?.length?"yes":"no";
 slide.setAttribute("role","group");
 if(!ayahs?.length){
  slide.setAttribute("aria-hidden","true");
  const blank=document.createElement("div");blank.className="page mushaf-page-boundary";
  const label=document.createElement("div");label.className="reader-status";
  label.textContent=pageNumber<1?"بداية المصحف":"لا توجد صفحة أخرى في هذا الاتجاه";
  blank.appendChild(label);slide.appendChild(blank);return slide;
 }
 const page=document.createElement("article");page.className="page";
 if(selected)page.id="reader-page-"+pageNumber;
 const title=document.createElement("h3");
 title.textContent=kind==="surah"?headingSura(ayahs[0].surah.number):"المصحف الشريف • صفحة "+pageNumber;
 page.appendChild(title);
 const holder=document.createElement("div");holder.className="ayahs";holder.style.fontSize=S.readerSize+"px";
 page.appendChild(holder);
 ayahs.forEach(ay=>{
  if(selected)V3.ayahCache.set(ay.number,ay);
  if(kind==="page"&&ay.numberInSurah===1){
   const section=document.createElement("h3");section.textContent=headingSura(ay.surah.number);holder.appendChild(section);
  }
  const verse=document.createElement("span");verse.className="ayah-chip";
  verse.dataset.ayahGlobal=String(ay.number);
  verse.textContent=ay.text+" ۞"+ay.numberInSurah+"۞ ";
  holder.appendChild(verse);
 });
 const footer=document.createElement("div");footer.className="page-num";
 footer.textContent="صفحة "+pageNumber+" من 604 • اسحب للتقليب يمينًا ويسارًا";
 page.appendChild(footer);slide.appendChild(page);
 return slide;
}
function resetMushafGallery(){
 const content=$("quranContent");
 if(!content.clientWidth)return;
 mushafGallery.rebuilding=true;
 content.style.scrollBehavior="auto";
 content.scrollLeft=content.clientWidth;
 requestAnimationFrame(()=>{
  content.scrollLeft=content.clientWidth;
  requestAnimationFrame(()=>{
   content.style.scrollBehavior="";
   mushafGallery.rebuilding=false;
  });
 });
}
function renderQuranAyahs(ayahs,kind){
 const content=$("quranContent");
 clearTimeout(mushafGallery.settleTimer);
 mushafGallery.rebuilding=true;
 content.textContent="";
 V3.ayahCache.clear();
 let active=ayahs;
 if(kind==="surah"){
  V3.cachedSurahAyahs=ayahs;
  V3.surahPages=[...new Set(ayahs.map(a=>a.page))];
  if(!V3.surahPages.includes(V3.page))V3.page=V3.surahPages[0];
  active=ayahs.filter(a=>a.page===V3.page);
 }else{
  V3.cachedSurahAyahs=null;
  V3.surahPages=[];
 }
 if(!active.length){content.textContent="تعذر عرض الصفحة المختارة.";mushafGallery.rebuilding=false;return;}
 for(const pageNumber of [V3.page-1,V3.page,V3.page+1]){
  content.appendChild(makeMushafSlide(
   pageNumber,slideAyahs(pageNumber,kind,ayahs,active),kind,pageNumber===V3.page
  ));
 }
 const total=kind==="surah"?V3.surahPages.length:1;
 text("readerInfo",kind==="surah"?total+" صفحة للسورة • اسحب يمينًا أو شمالًا":"حرّك الصفحة بإيدك يمينًا أو شمالًا");
 content.dataset.loaded="1";
 showReaderMode();
 if(!V3.selectedAyah||!V3.ayahCache.has(V3.selectedAyah.number))V3.selectedAyah=active[0];
 textAyahInfo();
 const activePage=currentMushafPage();
 if(activePage)activePage.addEventListener("scroll",()=>{
  syncMushafRail();queueRememberVisibleAyah();
 },{passive:true});
 // Initial/re-rendered UI must not overwrite a saved reading position.
 // The position changes only after user navigation, selection or scrolling.
 if(V3.selectedAyah&&!lastReading)rememberReading(V3.selectedAyah,0);
 resetMushafGallery();
 requestAnimationFrame(syncMushafRail);
}
function flipPage(direction){
 if(direction!==1&&direction!==-1)return;
 const next=V3.page+direction;
 if(next<1||next>604){resetMushafGallery();return;}
 if(V3.readerMode==="surah"&&Array.isArray(V3.cachedSurahAyahs)){
  if(!V3.surahPages.includes(next)){resetMushafGallery();return;}
  V3.page=next;store("mushafPage",next);
  renderQuranAyahs(V3.cachedSurahAyahs,"surah");
 }else{
  const nextAyahs=quranFromDevice("page",next);
  if(nextAyahs?.length){
   V3.page=next;store("mushafPage",next);
   S.suraId=nextAyahs[0].surah.number;persist();$("surahSelect").value=S.suraId;
   renderQuranAyahs(nextAyahs,"page");
  }else loadPage(next);
 }
 if(V3.page===next){
  const first=quranFromDevice("page",next)?.[0];
  if(first)rememberReading(first,0);
 }
}
function settleMushafGallery(){
 if(mushafGallery.rebuilding||mushafGallery.touching||S.mode!=="quran")return;
 const content=$("quranContent"),width=content.clientWidth;
 if(!width||content.children.length!==3)return;
 const index=Math.round(content.scrollLeft/width);
 if(index===0||index===2){
  const slide=content.children[index];
  if(slide.dataset.available==="yes")flipPage(index===2?1:-1);
  else resetMushafGallery();
 }
}
function queueMushafSettle(delay){
 clearTimeout(mushafGallery.settleTimer);
 mushafGallery.settleTimer=setTimeout(settleMushafGallery,delay);
}

async function loadPage(page){
 page=Math.max(1,Math.min(604,Number(page)||1));
 V3.page=page;store("mushafPage",page);V3.readerMode="page";store("readerMode","page");showReaderMode();
 const seq=++readerSeq;$("quranContent").dataset.loaded="";
 $("quranContent").innerHTML='<div class="reader-status">جارٍ تحميل الصفحة '+page+'...</div>';
 try{
  const local=quranFromDevice("page",page);
  const a=local || (await fetchJson("https://api.alquran.cloud/v1/page/"+page+"/quran-uthmani")).data?.ayahs;
  if(seq!==readerSeq)return;
  if(!a?.length)throw Error("صفحة فارغة");
  S.suraId=a[0].surah.number;persist();$("surahSelect").value=S.suraId;renderQuranAyahs(a,"page");showReaderMode();
 }catch(e){if(seq!==readerSeq)return;$("quranContent").innerHTML='<div class="reader-status">تعذّر تحميل الصفحة، تحقق من اتصال الإنترنت ثم أعد المحاولة.</div>';toast("تعذر تحميل المصحف")}
}
async function loadSurah(){
 const id=Math.max(1,Math.min(114,Number($("surahSelect").value)||1));S.suraId=id;persist();
 const seq=++readerSeq;$("quranContent").dataset.loaded="";
 $("quranContent").innerHTML='<div class="reader-status">جارٍ تحميل '+headingSura(id)+'...</div>';
 try{
  const local=quranFromDevice("surah",id);
  const ayahs=local || (await fetchJson("https://api.alquran.cloud/v1/surah/"+id+"/quran-uthmani")).data?.ayahs;
  if(seq!==readerSeq)return;
  if(!ayahs?.length)throw Error("سورة فارغة");
  V3.page=ayahs[0].page;store("mushafPage",V3.page);showReaderMode();
  if(V3.readerMode==="page")await loadPage(V3.page);
  else {renderQuranAyahs(ayahs,"surah");showReaderMode();}
 }catch(e){if(seq!==readerSeq)return;$("quranContent").innerHTML='<div class="reader-status">تعذّر تحميل السورة. تأكد من الإنترنت.</div>';toast("تعذر تحميل السورة")}
}
function chooseAyah(global){
 const ay=V3.ayahCache.get(Number(global));if(!ay)return;
 V3.selectedAyah=ay;V3.page=ay.page;store("mushafPage",ay.page);
 const page=currentMushafPage(),ratio=page&&page.scrollHeight>page.clientHeight?
  page.scrollTop/(page.scrollHeight-page.clientHeight):0;
 rememberReading(ay,ratio);showReaderMode();textAyahInfo();$("readerExtras").open=true;
}
function playVerse(repeat){
 const a=V3.selectedAyah;if(!a){toast("اضغط على آية أولًا");return}
 const edition=$("verseEdition").value;
 const url="https://cdn.islamic.network/quran/audio/128/"+edition+"/"+a.number+".mp3";
 V3.playingVerse=true;V3.selectedSource="verse";V3.audioDuration=0;
 callNative("setRepeatRecitation",!!repeat);
 playAudioUrl(url,headingSura(a.surah.number)+" - آية "+a.numberInSurah,!!repeat);
}
function playContinuous(){
 const number=V3.selectedAyah?.surah.number||S.suraId;
 $("audioSurah").value=number;view("reciters");
 V3.playingVerse=false;V3.selectedSource="surah";
 callNative("setRepeatRecitation",false);
 if(S.selected&&availableMoshaf(S.selected,number)){toggleAudio(true)}
 else {const url="https://cdn.islamic.network/quran/audio-surah/128/ar.alafasy/"+number+".mp3";playAudioUrl(url,headingSura(number),false)}
}
function favoriteAyah(){
 const a=V3.selectedAyah;if(!a){toast("اختر آية أولًا");return}
 const k=a.number;const idx=V3.favorites.findIndex(x=>x.number===k);
 if(idx>=0)V3.favorites.splice(idx,1);
 else V3.favorites.push({number:k,surah:a.surah.number,page:a.page,verse:a.numberInSurah,text:a.text});
 store("favoriteAyahs",V3.favorites);toast(idx>=0?"أُزيلت الآية من المفضلة":"حُفظت الآية في المفضلة");
}
function showFavorites(){
 const panel=$("favoriteVerses");panel.hidden=!panel.hidden;
 if(panel.hidden)return;
 panel.textContent="";
 if(!V3.favorites.length){panel.textContent="لا توجد آيات مفضلة بعد";return}
 V3.favorites.forEach(a=>{
  const b=document.createElement("button");b.className="btn quiet";b.style.margin="5px";b.textContent=headingSura(a.surah)+" • "+a.verse;
  b.dataset.favoritePage=String(a.page);b.dataset.favoriteAyah=String(a.number);panel.appendChild(b);
 });
}


let recitersFetchAttempted=false,audioPaused=false,lastAudioSave=0;
let lastListening=read("lastListening",null),currentAudioTitle="",currentAudioSurah=1,currentAudioReciterId=null;
function validAudioServer(base){
 try{
  const u=new URL(String(base||""));
  return u.protocol==="https:"&&!u.username&&!u.password&&
   (u.hostname==="mp3quran.net"||u.hostname.endsWith(".mp3quran.net"));
 }catch(e){return false}
}
function cleanReciters(data){
 const seen=new Set(),out=[];
 for(const raw of Array.isArray(data)?data:[]){
  if(!raw||!Number.isInteger(Number(raw.id))||!String(raw.name||"").trim()||!Array.isArray(raw.moshaf))continue;
  const moshaf=raw.moshaf.filter(m=>m&&validAudioServer(m.server)&&
   /^\d+(,\d+)*$/.test(String(m.surah_list||m.suras||""))).map(m=>({
    server:m.server,surah_list:String(m.surah_list||m.suras),name:String(m.name||"")
   }));
  if(!moshaf.length||seen.has(String(raw.id)))continue;
  const id=Number(raw.id);out.push({id,name:String(raw.name).slice(0,100),moshaf});
  seen.add(String(id));
 }
 return out;
}
function initReciters(){
 if(S.reciters.length)return;
 const bundled=cleanReciters(window.RihlatRecitersDB?.reciters||[]);
 // Leave a single known static demo only if build artefact lacks catalogue.
 S.reciters=bundled.length?bundled:[{id:1,name:"إبراهيم الأخضر",moshaf:[{
  server:"https://server6.mp3quran.net/akdr/",
  surah_list:Array.from({length:114},(_,i)=>i+1).join(",")
 }]}];
 const previous=read("reciterId",null);
 S.selected=S.reciters.find(r=>String(r.id)===String(previous))||S.reciters[0];
 renderReciters();
}
async function loadReciters(force=false){
 if(recitersFetchAttempted&&!force)return;
 recitersFetchAttempted=true;
 initReciters();
 text("reciterCount","جارٍ تحديث مكتبة القراء...");
 try{
  const data=await fetchJson("https://mp3quran.net/api/v3/reciters?language=ar");
  const verified=cleanReciters(data.reciters);
  if(verified.length<25)throw Error("Invalid or incomplete official catalogue");
  const previous=S.selected?.id||read("reciterId",null);
  S.reciters=verified;
  S.selected=S.reciters.find(r=>String(r.id)===String(previous))||S.reciters[0];
  renderReciters();
  toast("تم تحديث قائمة "+verified.length+" قارئًا من MP3Quran");
 }catch(error){
  renderReciters();
  audioStatus(S.audioActive?"التلاوة تعمل":"القائمة محفوظة • تشغيل التلاوات يحتاج الإنترنت");
 }
}

function renderReciters(){
 const search=$("reciterSearch").value.trim();
 const favOnly=$("favoritesOnly").checked;
 const items=S.reciters.filter(r=>r.name.includes(search)&&(!favOnly||V3.reciterFavorites.includes(String(r.id))));
 const shown=items.slice(0,S.visibleReciters);$("reciterList").textContent="";
 shown.forEach(r=>{
  const row=document.createElement("div");row.className="reciter-item"+(S.selected?.id===r.id?" current":"");
  const choose=document.createElement("button");choose.style.cssText="border:0;background:none;color:inherit;flex:1;text-align:right;padding:0";choose.dataset.reciter=String(r.id);choose.textContent=r.name;
  const star=document.createElement("button");star.className="fav";star.style.cssText="border:0;background:transparent";star.dataset.reciterFav=String(r.id);
  star.textContent=V3.reciterFavorites.includes(String(r.id))?"★":"☆";
  row.append(choose,star);$("reciterList").appendChild(row)
 });
 text("reciterCount",shown.length+" / "+items.length+" قارئ");
 text("selectedReciter",S.selected?.name||"اختر قارئًا");text("selectedSurah",headingSura(Number($("audioSurah").value)||1));
}
function availableMoshaf(r,sura){
 if(!r||!Array.isArray(r.moshaf))return null;
 return r.moshaf.find(m=>{
  if(!validAudioServer(m.server))return false;
  const raw=String(m.surah_list||m.suras||"").trim();
  const list=raw.split(",").map(Number).filter(n=>Number.isInteger(n)&&n>=1&&n<=114);
  // Do not pretend a reciter owns a recording when the catalogue lacks a
  // concrete chapter number; avoid a broken HTTP request.
  return list.includes(sura);
 });
}
function selectedAudio(){
 const n=Number($("audioSurah").value)||1;
 const m=availableMoshaf(S.selected,n);
 if(!m){toast("هذه السورة غير متوفرة بصوت القارئ المختار");return null}
 const base=m.server.endsWith("/")?m.server:m.server+"/";
 return base+String(n).padStart(3,"0")+".mp3";
}

function audioStatus(s){text("audioStatus",s)}
function validSavedListening(o){
 return o&&o.schema===1&&typeof o.url==="string"&&o.url.length<1024&&
  (o.url.startsWith("https://cdn.islamic.network/")||validAudioServer(o.url))&&
  Number.isInteger(o.surah)&&o.surah>=1&&o.surah<=114&&
  Number.isFinite(o.position)&&o.position>=0&&o.position<=21600000;
}
function renderLastListening(){
 const label=$("lastRecitationInfo"),button=$("resumeLastRecitation");
 const o=lastListening;
 if(!validSavedListening(o)){
  button.disabled=true;label.textContent="لم يتم حفظ تلاوة سابقة بعد.";return;
 }
 button.disabled=false;
 label.textContent="آخر استماع: "+String(o.title||headingSura(o.surah))+
  " • عند "+prettyMs(o.position)+" • اضغط «أكمل آخر تلاوة»";
}

window.onNativeSavedAudioPosition=function(data){
 try{
  const state=typeof data==="string"?JSON.parse(data):data;
  if(!state||!validSavedListening(lastListening)||state.url!==lastListening.url)return;
  const recorded=Date.parse(lastListening.savedAt||"")||0;
  if(!Number.isFinite(state.savedAt)||state.savedAt<=recorded)return;
  if(!Number.isInteger(state.position)||state.position<0||state.position>21600000)return;
  lastListening.position=state.position;
  if(Number.isFinite(state.duration)&&state.duration>0)
   lastListening.duration=state.duration;
  lastListening.savedAt=new Date(state.savedAt).toISOString();
  store("lastListening",lastListening);
  renderLastListening();
 }catch(error){}
};
function refreshNativeAudioBookmark(){
 try{
  if(native()&&typeof NativeAndroid.getLastNativeRecitation==="function")
   window.onNativeSavedAudioPosition(JSON.parse(NativeAndroid.getLastNativeRecitation()));
 }catch(error){}
}

function saveListening(force){
 if(V3.playingVerse||!audioUrl||!validAudioServer(audioUrl)&&
    !audioUrl.startsWith("https://cdn.islamic.network/"))return;
 if(!force&&Date.now()-lastAudioSave<4500)return;
 const pos=Math.max(0,Math.floor(Number(V3.audioPosition)||0));
 if(pos<1000&&!force)return;
 lastAudioSave=Date.now();
 lastListening={
  schema:1,url:audioUrl,title:currentAudioTitle||headingSura(currentAudioSurah),
  reciterId:currentAudioReciterId,surah:currentAudioSurah,
  position:pos,duration:Math.max(0,Number(V3.audioDuration)||0),
  savedAt:new Date().toISOString()
 };
 store("lastListening",lastListening);renderLastListening();
}
function playAudioUrl(url,title,repeat,initialPosition){
 if(!url||url.length>1024)return;
 audioUrl=url;audioPaused=false;S.audioActive=false;
 V3.audioPosition=Math.max(0,Number(initialPosition)||0);V3.audioDuration=0;
 currentAudioTitle=title;currentAudioSurah=Number($("audioSurah").value)||1;
 currentAudioReciterId=S.selected?.id||null;
 const startAt=Math.max(0,Math.min(21600000,Math.floor(Number(initialPosition)||0)));
 const n= startAt>0
   ?callNative("playRecitationAt",url,title,startAt,!!repeat)
   :callNative("playRecitation",url,title,"",!!repeat);
 if(!n){
  audioPlayer.style.display="block";audioPlayer.loop=!!repeat;
  audioPlayer.src=url;audioPlayer.load();
  if(startAt){
   audioPlayer.addEventListener("loadedmetadata",()=>{
    if(Number.isFinite(audioPlayer.duration)&&audioPlayer.duration>0)
     audioPlayer.currentTime=Math.min(startAt/1000,Math.max(0,audioPlayer.duration-1));
   },{once:true});
  }
  audioPlayer.play().catch(()=>window.onNativeAudio("error"));
 }
 audioStatus(startAt?"جارٍ استكمال التلاوة من "+prettyMs(startAt):"جارٍ تحميل التلاوة...");
 text("playToggle","Ⅱ");S.audioActive=true;
}
function toggleAudio(forceStart){
 if(!S.selected){toast("اختر قارئًا أولًا");return}
 const url=selectedAudio();if(!url)return;
 if(S.audioActive&&!forceStart&&audioUrl===url){
  saveListening(true);
  if(!callNative("pauseRecitation"))audioPlayer.pause();
  S.audioActive=false;audioPaused=true;
  text("playToggle","▶");audioStatus("متوقف مؤقتًا — اضغط تشغيل للاستكمال");return;
 }
 if(audioPaused&&!forceStart&&url===audioUrl){
  // Android's same-URL PLAY resumes its existing MediaPlayer without resetting
  // the seek position; HTMLAudioElement.play() works the same on web.
  if(!callNative("playRecitation",url,currentAudioTitle,"",false))
   audioPlayer.play().catch(()=>window.onNativeAudio("error"));
  audioPaused=false;S.audioActive=true;
  text("playToggle","Ⅱ");audioStatus("جارٍ متابعة التلاوة...");return;
 }
 if(V3.playingVerse||url!==audioUrl)V3.playingVerse=false;
 playAudioUrl(url,S.selected.name+" • "+headingSura(Number($("audioSurah").value)),false,0);
}
function resumeLastRecitation(){
 if(!validSavedListening(lastListening)){
  toast("لا توجد تلاوة سابقة صالحة للاستكمال");return;
 }
 const item=lastListening;
 const reciter=S.reciters.find(r=>String(r.id)===String(item.reciterId));
 if(reciter){S.selected=reciter;store("reciterId",reciter.id)}
 $("audioSurah").value=String(item.surah);
 V3.playingVerse=false;V3.selectedSource="surah";
 view("reciters");renderReciters();
 const from=item.duration>0&&item.position>=item.duration-2500?0:item.position;
 playAudioUrl(item.url,item.title||headingSura(item.surah),false,from);
}
function stopAudio(){
 saveListening(true);
 callNative("stopRecitation");
 audioPlayer.pause();audioPlayer.removeAttribute("src");audioPlayer.load();
 S.audioActive=false;audioPaused=false;audioUrl=null;text("playToggle","▶");
 audioStatus("تم إيقاف التلاوة");
}
window.onNativeAudio=function(state){
 if(state==="error"){
  S.audioActive=false;audioPaused=false;text("playToggle","▶");
  audioStatus("تعذر تشغيل الصوت. جرّب الاتصال أو قارئًا آخر.");
  toast("فشل تشغيل التلاوة من مصدر الصوت");
 }else if(state==="buffering"){
  audioStatus("جارٍ تحميل الصوت... تحقق من اتصال الإنترنت");
 }else if(state==="playing"){
  S.audioActive=true;audioPaused=false;text("playToggle","Ⅱ");
  audioStatus(V3.playingVerse?"تشغيل الآية المحددة":"تشغيل متواصل للسورة");
 }else if(state==="paused"){
  saveListening(true);S.audioActive=false;audioPaused=true;
  text("playToggle","▶");audioStatus("متوقف مؤقتًا — اضغط تشغيل للاستكمال");
 }else if(state==="ended"||state==="stopped"){
  // "ended" is not saved as a completed-surah check-in to avoid false progress.
  if(state==="stopped")saveListening(true);
  S.audioActive=false;audioPaused=false;text("playToggle","▶");
  audioStatus(state==="ended"?"انتهت التلاوة":"تم إيقاف التلاوة");
 }
};
window.onNativeAudioProgress=function(position,duration){
 V3.audioPosition=Math.max(0,Number(position)||0);
 V3.audioDuration=Math.max(0,Number(duration)||0);
 $("audioSeek").max=Math.max(1,V3.audioDuration);
 if(!$("audioSeek").matches(":active"))
  $("audioSeek").value=Math.min(V3.audioPosition,V3.audioDuration);
 text("audioPosition",prettyMs(V3.audioPosition));
 text("audioDuration",prettyMs(V3.audioDuration));
 if(S.audioActive)saveListening(false);
};
audioPlayer.addEventListener("timeupdate",()=>{
 if(!native())window.onNativeAudioProgress(audioPlayer.currentTime*1000,
  Number.isFinite(audioPlayer.duration)?audioPlayer.duration*1000:0);
});
audioPlayer.addEventListener("ended",()=>{if(!native())window.onNativeAudio("ended")});
audioPlayer.addEventListener("error",()=>{if(!native())window.onNativeAudio("error")});

function renderTasbih(){V3.customPhrases.forEach(x=>{if(!Array.from($("tasbihPhrase").options).some(opt=>opt.value===x)){const opt=document.createElement("option");opt.value=x;opt.textContent=x.length>65?x.slice(0,62)+"…":x;$("tasbihPhrase").appendChild(opt)}});const k=S.phrase;text("phraseText",k);text("tasbihCount",S.tasbihCounters[k]||0);text("tasbihGoal","الهدف: "+S.goal+" • المتبقي "+Math.max(0,S.goal-(S.tasbihCounters[k]||0)));$("tasbihPhrase").value=k}
function renderModes(){const modes=read("modes",{});$("prayerModes").textContent="";names.forEach((name,i)=>{let item=document.createElement("div");item.className="prayer-setting";const label=document.createElement("div");label.innerHTML='<span class="name">'+name+'</span><small>'+timeText(S.prayers&&S.prayers[keys[i]])+'</small>';let sel=document.createElement("select");sel.id="mode"+keys[i];for(const [v,title] of [["adhan","🔊 أذان"],["tone","🔔 رنّة"],["vibrate","📳 اهتزاز"],["off","🔕 إيقاف"]]){let opt=document.createElement("option");opt.value=v;opt.textContent=title;sel.appendChild(opt)}sel.value=modes[keys[i]]||"adhan";sel.addEventListener("change",()=>{const obj=read("modes",{});obj[keys[i]]=sel.value;store("modes",obj);sendSchedule();toast("تم تحديث تنبيه "+name)});item.append(label,sel);$("prayerModes").appendChild(item)});}

function compareTasmi(expected,heard){return window.RihlatTasmiScore.compare(expected,heard)}
window.onTasmiResult=function(status,transcript){
 const box=$("tasmiResult");
 if(status==="listening"){box.textContent="🎙️ بدأ الاستماع. اقرأ الآية ثم اضغط «إنهاء ومراجعة» لظهور النتيجة.";return}
 if(status==="partial"){box.textContent="🎙️ جاري الاستماع: "+String(transcript||"")+"\nهذه معاينة مؤقتة؛ المقارنة النهائية بعد إنهاء التسميع.";return}
 if(status==="reviewing"){box.textContent="⏳ انتهى التسجيل، جاري تحويل الكلام إلى نص ومراجعته...";return}
 if(status==="unsupported"){box.textContent="التسميع الصوتي على الجهاز غير متاح. يلزم وجود خدمة تعرف صوت عربي محلي على هاتفك.";return}
 if(status==="error"){box.textContent="تعذر التعرف على الكلام: "+String(transcript||"جرّب مرة أخرى");return}
 if(status==="done"){
  const a=V3.selectedAyah;if(!a){box.textContent="اختر آية أولًا";return}
  const result=compareTasmi(a.text,transcript);
  box.textContent="📝 الكلمات المتعرف عليها: "+transcript+"\n\nمطابقة الكلمات المرصودة: "+result.score+"% ("+result.match+"/"+result.expected+")"+
   "\nكلمات لم يتعرف عليها النظام: "+(result.missing.join("، ")||"لا توجد")+
   "\nكلمات زائدة أو مختلفة: "+(result.extra.join("، ")||"لا توجد")+
   "\n\n⚠️ هذه مقارنة تقريبية لنص التعرف الصوتي، وليست حكمًا على التشكيل أو مخارج الحروف أو التجويد.";
 }
};

function renderAdhkar(){
 const cat=$("adhkarCategory").value,container=$("adhkarList");container.textContent="";
 const entries=azkar[cat]||[];
 text("adhkarOverview",entries.length+" ذكرًا ودعاءً في هذا القسم • اضغط «ابدأ التسبيح» للانتقال إلى العداد • يعمل دون إنترنت");
 if(entries.length===0){text("adhkarOverview","⚠️ مكتبة الأذكار غير متاحة، يرجى التحقق من ملفات التطبيق.");return}
 const day=dateKey();
 entries.forEach((item,index)=>{
  const phrase=item.text,goal=item.count,id=item.id||String(index);
  const count=Number(V3.adhkarCounts[day+":"+cat+":"+id]||0);
  const box=document.createElement("article");box.className="adhkar-entry";
  const title=document.createElement("div");title.className="tiny";title.textContent="الذكر "+(index+1)+" من "+entries.length+" • التكرار "+goal+" مرة";
  const para=document.createElement("p");para.textContent=phrase;
  const actions=document.createElement("div");actions.className="row wrap";
  const start=document.createElement("button");start.className="btn";start.dataset.adhkarStart=String(index);start.textContent="📿 ابدأ التسبيح";
  const progress=document.createElement("span");progress.className="tiny";progress.textContent="اليوم: "+Math.min(count,goal)+" / "+goal;
  actions.append(start,progress);box.append(title,para,actions);container.appendChild(box);
 });
}
function startDhikrCounter(index){
 const category=$("adhkarCategory").value,entry=azkar[category]?.[index];
 if(!entry){toast("لم يُعثر على هذا الذكر");return}
 const phrase=entry.text;
 const goal=Math.max(1,Math.min(1000,Number(entry.count)||1));
 S.phrase=phrase;
 S.goal=goal;
 V3.activeDhikr={category,id:entry.id||String(index),phrase};
 store("activeDhikr",V3.activeDhikr);
 if(!V3.customPhrases.includes(phrase)){V3.customPhrases.push(phrase);store("customPhrases",V3.customPhrases)}
 // The same phrase always resumes its persistent counter; the source repetition count sets the goal.
 persist();renderTasbih();view("tasbih");toast("تم اختيار الذكر • الهدف "+goal+" مرة");
}
window.onAdhanFileSelected=function(name){text("customAdhanStatus","تم اختيار الملف: "+name);$("adhanSource").value="custom";sendSchedule();toast("تم حفظ الأذان من جهازك")};
window.onBackupImported=function(raw){
 try{
  const o=JSON.parse(raw);
  if(o.schema!=="rihlat-backup-v3"||typeof o.data!=="object"||Array.isArray(o.data))throw Error("صيغة غير مدعومة");
  const allowed=["rl_state","rl_bookmark","rl_favoriteAyahs","rl_favoriteReciters","rl_customPhrases","rl_adhkarCounts","rl_activeDhikr","rl_fontScale","rl_enabled","rl_modes","rl_night","rl_readerMode","rl_mushafPage","rl_dailyAdhkarAlerts","rl_prePrayerAlerts","rl_adhanSource","rl_fullScreenAdhan","rl_khatmaPlan","rl_lastReading","rl_lastListening","rl_tafsirBookPlace"];
  allowed.forEach(k=>{if(Object.prototype.hasOwnProperty.call(o.data,k)&&typeof o.data[k]==="string"&&o.data[k].length<500000){JSON.parse(o.data[k]);localStorage.setItem(k,o.data[k])}});
  alert("تم استيراد البيانات، سيُعاد فتح الواجهة الآن.");location.reload();
 }catch(e){toast("ملف النسخة الاحتياطية غير صالح")}
};
function exportData(){
 const data={};for(let i=0;i<localStorage.length;i++){const k=localStorage.key(i);if(k&&k.startsWith("rl_"))data[k]=localStorage.getItem(k)}
 const payload=JSON.stringify({schema:"rihlat-backup-v3",created:new Date().toISOString(),data},null,2);
 if(!callNative("exportBackup",payload))navigator.clipboard?.writeText(payload).then(()=>toast("تم نسخ البيانات للحافظة")).catch(()=>toast("النسخ الاحتياطي متاح في تطبيق أندرويد"));
}

function action(name,target){switch(name){
case"continueReading":continueReading();break;
case"startKhatma":startKhatma();break;
case"khatmaUseCurrentPage":$("khatmaStartPage").value=String(V3.page);toast("تم تحديد صفحة "+V3.page);break;
case"khatmaReadToday":startKhatmaReading();break;
case"khatmaMarkToday":if(KhatmaPlan)markKhatmaTo(window.RihlatStudy.status(KhatmaPlan).targetToday);break;
case"khatmaMarkToPage":markKhatmaTo($("khatmaMarkPage").value);break;
case"khatmaUndo":if(KhatmaPlan&&KhatmaPlan.logs.length){saveKhatma(window.RihlatStudy.undoPlan(KhatmaPlan));toast("تم التراجع عن آخر تسجيل");}break;
case"khatmaReset":if(KhatmaPlan&&confirm("هل تريد إلغاء خطة الختمة الحالية؟ لن تُحذف آخر قراءة للمصحف.")){saveKhatma(null);toast("تم إلغاء خطة الختمة");}break;
case"runQuranSearch":renderStudySearch(false);break;
case"searchMore":renderStudySearch(true);break;
case"openStudyResult":{const record=StudyIndex?.getGlobal(target.dataset.global);if(record)openStudyVerse(record).catch(()=>toast("تعذر فتح الآية"));break;}
case"studyResultTafsir":showVerseTafsir(Number(target.dataset.global),"quranSearch");break;
case"showSelectedTafsir":if(V3.selectedAyah)showVerseTafsir(V3.selectedAyah.number,"quran");else toast("اختر آية من المصحف");break;
case"openTafsirBookAtAyah":if(V3.selectedAyah){const a=V3.selectedAyah;
 view("tafsirBook");window.RihlatTafsirBook?.go(a.surah.number,a.numberInSurah);}else view("tafsirBook");break;
case"tafsirPrev":showVerseTafsir(Math.max(1,currentTafsirGlobal-1));break;
case"tafsirNext":showVerseTafsir(Math.min(6236,currentTafsirGlobal+1));break;
case"tafsirOpenQuran":{const record=StudyIndex?.getGlobal(currentTafsirGlobal);if(record)openStudyVerse(record).catch(()=>toast("تعذر فتح المصحف"));break;}
case"tafsirBack":view(tafsirReturnView==="tafsir"?"quran":tafsirReturnView);break;
case"locate":requestLocation();break;
case"sensorRefresh":smoothHeading=null;drawAngle=null;drawCompass();text("compassHardware","جارٍ إعادة اختبار حساسات الهاتف...");if(!callNative("restartCompass"))window.onNativeCompassDiagnostics("missing","غير مدعوم هنا");break;
case"maps":if(!callNative("openMaps",S.lat,S.lon))window.open("https://www.google.com/maps/search/?api=1&query="+S.lat+","+S.lon,"_blank");break;
case"locationSettings":if(!callNative("openLocationSettings"))toast("افتح إعدادات الموقع من جهازك");break;
case"selectCity":{const a=$("citySelect").value.split(",");S.lat=Number(a[0]);S.lon=Number(a[1]);S.city=a[2]+" (يدوي)";invalidatePrayerCalendar();persist();renderDate();updateBearing();fetchTimings();toast("تم اختيار "+a[2]);break}
case"saveMethod":S.method=$("methodSelect").value;invalidatePrayerCalendar();persist();fetchTimings();toast("تم تحديث طريقة الحساب");break;
case"loadSurah":V3.readerMode="surah";store("readerMode","surah");loadSurah();break;
case"pageMode":V3.readerMode="page";store("readerMode","page");loadPage(V3.page);break;
case"surahMode":V3.readerMode="surah";store("readerMode","surah");loadSurah();break;
case"readDailyVerse":openDailyNoor();break;
case"enterMushafFullscreen":setMushafFullscreen(true);break;
case"exitMushafFullscreen":setMushafFullscreen(false);break;
case"prevMushafPage":flipPage(-1);break;
case"mushafScrollUp":scrollMushafVertically(-Math.max(160,currentMushafPage()?.clientHeight*.65||160));break;
case"mushafScrollDown":scrollMushafVertically(Math.max(160,currentMushafPage()?.clientHeight*.65||160));break;
case"nextMushafPage":flipPage(1);break;
case"jumpPage":loadPage($("pageJump").value);break;
case"playSelectedAyah":playVerse(false);break;
case"repeatSelectedAyah":playVerse(true);break;
case"playWholeSurah":playContinuous();break;
case"favoriteAyah":favoriteAyah();break;
case"showFavorites":showFavorites();break;
case"startTasmi":if(!V3.selectedAyah)toast("اختر آية للتسميع");else if(!callNative("startMemorization",V3.selectedAyah.number,String(V3.selectedAyah.text),$("allowOnlineRecognition").checked))window.onTasmiResult("unsupported","");break;
case"stopTasmi":if(!callNative("finishMemorization"))text("tasmiResult","لا توجد جلسة تسميع نشطة.");break;
case"addPhrase":{const p=$("customPhrase").value.trim();if(p.length<3||p.length>100){toast("اكتب ذكرًا من 3 إلى 100 حرف");break}if(!V3.customPhrases.includes(p))V3.customPhrases.push(p);store("customPhrases",V3.customPhrases);S.phrase=p;persist();$("customPhrase").value="";renderTasbih();toast("تم إضافة الذكر");break}
case"chooseAdhan":if(!callNative("chooseAdhanSound"))toast("اختيار الصوت متاح داخل تطبيق أندرويد");break;
case"exportData":exportData();break;
case"importData":if(!callNative("importBackup"))toast("الاستيراد متاح داخل تطبيق أندرويد");break;
case"saveBookmark":store("bookmark",{surah:Number($("surahSelect").value),page:V3.page});toast("تم حفظ موضع القراءة");break;
case"openBookmark":{const b=read("bookmark",null);if(!b){toast("لا توجد علامة محفوظة");return}$("surahSelect").value=b.surah;loadPage(b.page);break}
case"fontUp":S.readerSize=Math.min(46,S.readerSize+2);persist();document.querySelectorAll(".ayahs").forEach(x=>x.style.fontSize=S.readerSize+"px");break;
case"fontDown":S.readerSize=Math.max(18,S.readerSize-2);persist();document.querySelectorAll(".ayahs").forEach(x=>x.style.fontSize=S.readerSize+"px");break;
case"loadMoreReciters":S.visibleReciters+=20;renderReciters();break;
case"refreshReciters":loadReciters(true);break;
case"resumeLastRecitation":resumeLastRecitation();break;
case"toggleAudio":toggleAudio();break;case"stopAudio":stopAudio();break;
case"tasbihTap":{const k=S.phrase;S.tasbihCounters[k]=(S.tasbihCounters[k]||0)+1;
if(V3.activeDhikr&&V3.activeDhikr.phrase===k){const dayKey=dateKey()+":"+V3.activeDhikr.category+":"+V3.activeDhikr.id;V3.adhkarCounts[dayKey]=(V3.adhkarCounts[dayKey]||0)+1;store("adhkarCounts",V3.adhkarCounts)}
if(S.tasbihCounters[k]%S.goal===0){toast("ما شاء الله! وصلت إلى "+S.goal+" تسبيحة")}
callNative("haptic");persist();renderTasbih();break}
case"changeGoal":S.goal=S.goal===33?99:33;persist();renderTasbih();break;
case"resetTasbih":if(confirm("تصفير عدد "+S.phrase+"؟")){S.tasbihCounters[S.phrase]=0;persist();renderTasbih()}break;
case"togglePrayer":togglePrayer(target.dataset.prayer);break;
case"permissions":if(!callNative("requestNotificationPermission"))toast("من المتصفح لا يمكن منح إذن أندرويد");break;
case"exactAlarms":if(!callNative("requestExactAlarmPermission"))toast("اذهب إلى الإعدادات لتفعيل المنبهات");break;
case"fullScreenPermission":if(!callNative("requestFullScreenAdhanPermission"))toast("هذا الإذن متاح داخل تطبيق أندرويد فقط");break;
case"previewAdhanScreen":if(!callNative("previewAdhanScreen"))toast("المعاينة متاحة داخل تطبيق أندرويد");break;
case"testAdhanInMinute":if(!callNative("scheduleAdhanTestInMinute"))toast("اختبار الأذان متاح داخل تطبيق أندرويد");break;
case"refreshAlarmPermission":readNativeAlarmPermissions();break;
case"openBatterySettings":if(!callNative("openBatterySettings"))toast("افتح إعدادات البطارية في الهاتف");break;
case"testAdhan":if(!callNative("testAdhan"))toast("تجربة الأذان متاحة في تطبيق أندرويد");break;
case"testTone":if(!callNative("testTone"))toast("نغمة الاختبار متاحة في تطبيق أندرويد");break;
}}
document.addEventListener("click",e=>{
 const ay=e.target.closest("[data-ayah-global]");if(ay){chooseAyah(ay.dataset.ayahGlobal);return}
 const fav=e.target.closest("[data-favorite-page]");if(fav){loadPage(fav.dataset.favoritePage);return}
 const rFav=e.target.closest("[data-reciter-fav]");if(rFav){const id=rFav.dataset.reciterFav;V3.reciterFavorites=V3.reciterFavorites.includes(id)?V3.reciterFavorites.filter(x=>x!==id):V3.reciterFavorites.concat(id);store("favoriteReciters",V3.reciterFavorites);renderReciters();return}
 const dh=e.target.closest("[data-adhkar-start]");if(dh){startDhikrCounter(Number(dh.dataset.adhkarStart));return}
 const a=e.target.closest("[data-action]");if(a){action(a.dataset.action,a);return}const go=e.target.closest("[data-go]");if(go){view(go.dataset.go);return}const rec=e.target.closest("[data-reciter]");if(rec){S.selected=S.reciters.find(r=>String(r.id)===rec.dataset.reciter)||S.selected;store("reciterId",S.selected.id);stopAudio();renderReciters()}});
document.addEventListener("change",e=>{const t=e.target;if(t.id==="surahSelect"){S.suraId=Number(t.value);persist();loadSurah()}if(t.id==="audioSurah"){stopAudio();renderReciters()}if(t.id==="tasbihPhrase"){S.phrase=t.value;if(V3.activeDhikr&&V3.activeDhikr.phrase!==S.phrase){V3.activeDhikr=null;store("activeDhikr",null)}persist();renderTasbih()}if(t.dataset.prayerCheck)togglePrayer(t.dataset.prayerCheck,t.checked);if(t.id==="alertsEnabled"){store("enabled",t.checked);callNative("setDailyReminderEnabled",t.checked&&$("dailyAdhkarAlerts").checked);sendSchedule();toast(t.checked?"تم تفعيل التنبيهات":"تم إيقاف التنبيهات")}
if(t.id==="prePrayerAlerts"||t.id==="dailyAdhkarAlerts"){store(t.id==="prePrayerAlerts"?"prePrayerAlerts":"dailyAdhkarAlerts",t.checked);if(t.id==="dailyAdhkarAlerts")callNative("setDailyReminderEnabled",t.checked&&$("alertsEnabled").checked);sendSchedule();toast("تم تحديث إعدادات التذكير اليومي")}if(t.id==="night"){document.body.classList.toggle("night",t.checked);store("night",t.checked)}
if(t.id==="juzSelect"){loadPage(juzPages[Math.max(0,Number(t.value)-1)])}
if(t.id==="favoritesOnly")renderReciters();
if(t.id==="adhkarCategory")renderAdhkar();
if(t.id==="adhanSource"){store("adhanSource",t.value);callNative("saveAdhanSource",t.value);sendSchedule()}
if(t.id==="adhanFullscreen"){store("fullScreenAdhan",t.checked);callNative("setFullScreenAdhanEnabled",t.checked);readNativeAlarmPermissions()}
});
$("audioSeek").addEventListener("change",e=>{
 if(V3.audioDuration>0){
  const ms=Math.round(Number(e.target.value));
  V3.audioPosition=ms;
  if(!callNative("seekRecitation",ms)){
   try{audioPlayer.currentTime=ms/1000}catch(error){}
  }
  saveListening(true);
 }
});
$("audioSeek").addEventListener("input",e=>text("audioPosition",prettyMs(e.target.value)));
$("fontScale").addEventListener("input",e=>{V3.fontScale=Math.max(85,Math.min(145,Number(e.target.value)||100));store("fontScale",V3.fontScale);v3Font()});
$("reciterSearch").addEventListener("input",()=>{S.visibleReciters=18;renderReciters()});
$("verseSearch").addEventListener("input",()=>{
 clearTimeout(searchDebounce);searchDebounce=setTimeout(()=>renderStudySearch(false),230);
});
$("searchScope").addEventListener("change",()=>renderStudySearch(false));
$("searchSurah").addEventListener("change",()=>renderStudySearch(false));
$("searchMatchMode").addEventListener("change",()=>renderStudySearch(false));
$("verseSearch").addEventListener("keydown",event=>{if(event.key==="Enter"){event.preventDefault();renderStudySearch(false)}});

window.onAlarmStatus=s=>text("alarmStatus",s);
window.handleBack=()=>{if(mushafImmersive){setMushafFullscreen(false);return true}
 if(S.mode==="tafsir"){view(tafsirReturnView==="tafsir"?"quran":tafsirReturnView);return true}
 if(S.mode==="tafsirBook"){view("quran");return true}
 if(S.mode==="guide"){view("more");return true}
 if(S.mode==="khatma"||S.mode==="quranSearch"){view("quran");return true}
 if(S.mode!=="home"){view("home");return true}return false};
window.addEventListener("keydown",e=>{if(e.key==="Escape"){
 if(mushafImmersive){setMushafFullscreen(false);e.preventDefault()}
 else if(S.mode!=="home"){view("home")}
}});
$("methodSelect").value=S.method;$("night").checked=read("night",false);document.body.classList.toggle("night",$("night").checked);$("alertsEnabled").checked=read("enabled",true);$("prePrayerAlerts").checked=read("prePrayerAlerts",true);$("dailyAdhkarAlerts").checked=read("dailyAdhkarAlerts",true);
$("adhanFullscreen").checked=read("fullScreenAdhan",true);

(function setupQuranSwipe(){
 const gallery=$("quranContent");
 // Native overflow scrolling tracks the finger; scroll-snap selects a full page.
 // Process the final settled slide, never a gesture threshold on touchend.
 gallery.addEventListener("touchstart",()=>{mushafGallery.touching=true;clearTimeout(mushafGallery.settleTimer)},{passive:true});
 gallery.addEventListener("touchend",()=>{mushafGallery.touching=false;queueMushafSettle(220)},{passive:true});
 gallery.addEventListener("touchcancel",()=>{mushafGallery.touching=false;queueMushafSettle(220)},{passive:true});
 gallery.addEventListener("scroll",()=>{if(!mushafGallery.touching&&!mushafGallery.rebuilding)queueMushafSettle(170)},{passive:true});
 if("onscrollend" in gallery)gallery.addEventListener("scrollend",()=>queueMushafSettle(35),{passive:true});
 gallery.addEventListener("keydown",event=>{
  if(event.key==="ArrowLeft"){event.preventDefault();flipPage(1)}
  if(event.key==="ArrowRight"){event.preventDefault();flipPage(-1)}
 });
 gallery.setAttribute("tabindex","0");
})();

const clock={day:dateKey()};setInterval(()=>{tickCountdown();const today=dateKey();if(today!==clock.day){clock.day=today;renderDate();renderDailyNoor();renderKhatma();renderReadingState();renderPrayers();fetchTimings()}},1000);
if(StudyIndex&&window.RihlatTafsirBook)
 window.RihlatTafsirBook.init({index:StudyIndex,onOpenQuran:row=>
  openStudyVerse(row).catch(()=>toast("تعذر فتح موضع الآية"))});
initReciters();renderLastListening();refreshNativeAudioBookmark();
renderDate();renderDailyNoor();setSuras();prepareSearchSurahs();renderReadingState();renderKhatma();renderModes();renderTasbih();renderPrayers();updateBearing();showReaderMode();showQuranAvailability();renderAdhkar();$("fontScale").value=V3.fontScale;v3Font();$("adhanSource").value=read("adhanSource","adhan");callNative("setFullScreenAdhanEnabled",$("adhanFullscreen").checked);readNativeAlarmPermissions();syncNativePrayerCompletion();callNative("setDailyReminderEnabled",$("alertsEnabled").checked&&$("dailyAdhkarAlerts").checked);fetchTimings();
document.addEventListener("visibilitychange",()=>{if(!document.hidden){renderDailyNoor();renderKhatma();renderReadingState()}});
if(native())callNative("requestLocationSilently");
})();