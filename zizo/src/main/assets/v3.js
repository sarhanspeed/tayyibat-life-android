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
 customPhrases:read("customPhrases",[]), adhkarCounts:read("adhkarCounts",{}),
 fontScale:read("fontScale",100), playingVerse:false,
 audioDuration:0, audioPosition:0, focusSura:1, selectedSource:"surah"
};
const juzPages=[1,22,42,62,82,102,121,142,162,182,201,222,242,262,282,302,322,342,362,382,402,422,442,462,482,502,522,542,562,582];
const azkar={
 morning:[["سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",100],["أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ",100],["اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ",10]],
 evening:[["سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",100],["اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ",10],["لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",100]],
 after:[["سُبْحَانَ اللَّهِ",33],["الْحَمْدُ لِلَّهِ",33],["اللَّهُ أَكْبَرُ",34]]
};
function prettyMs(ms){ms=Math.max(0,Math.floor((Number(ms)||0)/1000));return pad(Math.floor(ms/60))+":"+pad(ms%60)}
function v3Font(){document.documentElement.style.setProperty("--appfont",(14*V3.fontScale/100).toFixed(1)+"px");$("appFontSize").textContent=V3.fontScale+"%"}
function textAyahInfo(){const a=V3.selectedAyah;if(!a)return;text("selectedAyahTitle",headingSura(a.surah.number)+" • آية "+a.numberInSurah);text("selectedAyahText",a.text);document.querySelectorAll(".ayah-chip.active").forEach(el=>el.classList.remove("active"));document.querySelector('[data-ayah-global="'+a.number+'"]')?.classList.add("active")}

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
function view(name){S.mode=name;document.querySelectorAll(".view").forEach(el=>el.classList.toggle("active",el.dataset.view===name));document.querySelectorAll("nav button").forEach(el=>el.classList.toggle("active",el.dataset.go===name));window.scrollTo(0,0);if(name==="quran"&&!$("quranContent").dataset.loaded)loadPage(V3.page);if(name==="reciters"&&!S.reciters.length)loadReciters();if(name==="qibla")drawCompass();if(name==="prayers"){renderPrayers();renderModes()}if(name==="adhkar")renderAdhkar();}
function setSuras(){juzPages.forEach((v,i)=>{const opt=document.createElement("option");opt.value=i+1;opt.textContent="الجزء "+(i+1);$("juzSelect").appendChild(opt)});["surahSelect","audioSurah"].forEach(id=>{const select=$(id);select.textContent="";S.surahs.forEach(s=>{let option=document.createElement("option");option.value=s.id;option.textContent=s.name;select.appendChild(option)})});$("surahSelect").value=S.suraId;$("audioSurah").value=S.suraId}
function headingSura(id){return S.surahs[id-1]?.name||"سورة"}
function renderDate(){text("dateText",new Date().toLocaleDateString("ar-EG",{weekday:"long",day:"numeric",month:"long",year:"numeric"}));text("cityText",S.city);text("locationState","الموقع الحالي: "+S.city)}
function renderPrayers(){const done=getDone();$("prayerTiles").textContent="";$("prayerChecks").textContent="";names.forEach((name,i)=>{const p=document.createElement("button");p.className="prayer"+(done[keys[i]]?" done":"");p.innerHTML='<i>'+icons[i]+'</i><strong>'+name+'</strong><small>'+timeText(S.prayers&&S.prayers[keys[i]])+'</small><span class="check-icon">'+(done[keys[i]]?"✓":"&nbsp;")+'</span>';p.dataset.action="togglePrayer";p.dataset.prayer=keys[i];$("prayerTiles").appendChild(p);
const line=document.createElement("label");line.className="prayer-setting";line.innerHTML='<span><span class="name">'+name+'</span><small>'+timeText(S.prayers&&S.prayers[keys[i]])+'</small></span>';const box=document.createElement("input");box.type="checkbox";box.checked=!!done[keys[i]];box.dataset.prayerCheck=keys[i];line.append(box);$("prayerChecks").appendChild(line)});
text("prayedTotal",Object.values(done).filter(Boolean).length+" من 5");tickCountdown()}
function togglePrayer(key,value){const d=getDone();d[key]=value===undefined?!d[key]:!!value;persist();renderPrayers();toast(d[key]?"تم تسجيل الصلاة ✅":"تم إلغاء علامة الصلاة")}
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
function sendSchedule(){if(!S.prayers)return;const modes={};names.forEach((n,i)=>modes[keys[i]]=$("mode"+keys[i])?.value||"adhan");const payload={date:dateKey(),lat:S.lat,lon:S.lon,method:S.method,city:S.city,enabled:$("alertsEnabled").checked,modes,times:S.prayers,tomorrow:S.tomorrow||S.prayers,done:getDone()};callNative("schedulePrayerAlarms",JSON.stringify(payload));}
async function fetchTimings(){text("nextPrayer","جارٍ التحديث...");try{let data=await fetchJson("https://api.aladhan.com/v1/timings/"+dateKey().split("-").reverse().join("-")+"?latitude="+S.lat+"&longitude="+S.lon+"&method="+S.method);S.prayers=data.data.timings;let t=new Date();t.setDate(t.getDate()+1);try{let next=await fetchJson("https://api.aladhan.com/v1/timings/"+pad(t.getDate())+"-"+pad(t.getMonth()+1)+"-"+t.getFullYear()+"?latitude="+S.lat+"&longitude="+S.lon+"&method="+S.method);S.tomorrow=next.data.timings}catch(e){S.tomorrow=S.prayers}text("prayerDate","اليوم • "+S.city);renderPrayers();sendSchedule();}catch(e){text("nextPrayer","تعذر جلب المواقيت");text("nextNote","تحقق من اتصال الإنترنت");text("countdown","--:--:--");toast("المواقيت تحتاج اتصالًا بالإنترنت، أو افتح الإعدادات لاختيار المدينة")}}
function requestLocation(){S.locateRequested=true;text("locationState","جارٍ طلب إذن الموقع وتحديد الإحداثيات...");if(callNative("requestLocation"))return;if(navigator.geolocation){navigator.geolocation.getCurrentPosition(p=>window.onNativeLocation(p.coords.latitude,p.coords.longitude,p.coords.accuracy),e=>window.onNativeLocationError(e.message),{enableHighAccuracy:true,timeout:25000,maximumAge:0})}else window.onNativeLocationError("جهازك لا يدعم تحديد الموقع")}
window.onNativeLocation=function(lat,lon,accuracy){lat=Number(lat);lon=Number(lon);if(!isFinite(lat)||!isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180){window.onNativeLocationError("إحداثيات غير صحيحة");return}S.lat=lat;S.lon=lon;S.city="موقعي الحالي";persist();renderDate();updateBearing();fetchTimings();toast("تم تحديث الموقع بدقة "+Math.round(Number(accuracy)||0)+" متر")};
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
 text("compassStatus",smoothHeading===null?"لا توجد قراءة اتجاه بعد، افحص وجود حساس المغناطيسية.":"اتجاه الهاتف "+Math.round((smoothHeading+360)%360)+"° — وجّه أعلى الهاتف مع السهم الأخضر");
}
window.onNativeHeading=function(h){
 h=Number(h);if(!Number.isFinite(h))return;
 const now=performance.now();if(now-lastCompass<35)return;lastCompass=now;
 if(smoothHeading===null)smoothHeading=h;
 else smoothHeading+=(((h-smoothHeading+540)%360)-180)*.42;
 S.heading=(smoothHeading+360)%360;drawCompass();
};
window.onNativeSensorAccuracy=function(state){
 const info={good:"دقيقة ✓",medium:"متوسطة",low:"تحتاج معايرة ⚠️",unavailable:"لا يوجد حساس"};
 text("sensorAccuracy",info[state]||"جارٍ التحسس");
};
function showReaderMode(){
 $("modePage").classList.toggle("chosen",V3.readerMode==="page");$("modeSurah").classList.toggle("chosen",V3.readerMode==="surah");
 $("modeSurah").classList.toggle("alt",V3.readerMode!=="surah");$("modePage").classList.toggle("alt",V3.readerMode!=="page");
 text("mushafPageLabel","صفحة "+V3.page+" من 604");$("pageJump").value=V3.page;
 const part=juzPages.findLastIndex(p=>p<=V3.page);$("juzSelect").value=Math.max(1,part+1);
}
function renderQuranAyahs(ayahs,kind){
 $("quranContent").textContent="";
 V3.ayahCache.clear();
 let pageNum=-1,holder=null,total=0;
 ayahs.forEach(ay=>{
   V3.ayahCache.set(ay.number,ay);
   if(ay.page!==pageNum){
    pageNum=ay.page;total++;
    const page=document.createElement("article");page.className="page";page.id="reader-page-"+pageNum;
    let h=document.createElement("h3");h.textContent=kind==="page"?"المصحف الشريف • صفحة "+pageNum:headingSura(ay.surah.number);
    page.appendChild(h);
    holder=document.createElement("div");holder.className="ayahs";holder.style.fontSize=S.readerSize+"px";page.appendChild(holder);
    const foot=document.createElement("div");foot.className="page-num";foot.textContent="صفحة "+pageNum+" / 604";page.appendChild(foot);
    $("quranContent").appendChild(page);
   }
   if(ay.numberInSurah===1&&kind==="page"){
      const h=document.createElement("h3");h.textContent=headingSura(ay.surah.number);holder.appendChild(h);
   }
   const element=document.createElement("span");element.className="ayah-chip";element.dataset.ayahGlobal=String(ay.number);
   element.textContent=ay.text+" ۞"+ay.numberInSurah+"۞ ";holder.appendChild(element);
 });
 text("readerInfo",ayahs.length+" آية • "+total+" صفحة");
 $("quranContent").dataset.loaded="1";
 if(!V3.selectedAyah||!V3.ayahCache.has(V3.selectedAyah.number)){V3.selectedAyah=ayahs[0]||null}
 textAyahInfo();
}
async function loadPage(page){
 page=Math.max(1,Math.min(604,Number(page)||1));
 V3.page=page;store("mushafPage",page);V3.readerMode="page";store("readerMode","page");showReaderMode();
 const seq=++readerSeq;$("quranContent").dataset.loaded="";
 $("quranContent").innerHTML='<div class="reader-status">جارٍ تحميل الصفحة '+page+'...</div>';
 try{
  const j=await fetchJson("https://api.alquran.cloud/v1/page/"+page+"/quran-uthmani");
  if(seq!==readerSeq)return;
  const a=j.data?.ayahs;if(!a?.length)throw Error("صفحة فارغة");
  S.suraId=a[0].surah.number;persist();$("surahSelect").value=S.suraId;renderQuranAyahs(a,"page");showReaderMode();
 }catch(e){if(seq!==readerSeq)return;$("quranContent").innerHTML='<div class="reader-status">تعذّر تحميل الصفحة، تحقق من اتصال الإنترنت ثم أعد المحاولة.</div>';toast("تعذر تحميل المصحف")}
}
async function loadSurah(){
 const id=Math.max(1,Math.min(114,Number($("surahSelect").value)||1));S.suraId=id;persist();
 const seq=++readerSeq;$("quranContent").dataset.loaded="";
 $("quranContent").innerHTML='<div class="reader-status">جارٍ تحميل '+headingSura(id)+'...</div>';
 try{
  const j=await fetchJson("https://api.alquran.cloud/v1/surah/"+id+"/quran-uthmani");
  if(seq!==readerSeq)return;
  const ayahs=j.data?.ayahs;if(!ayahs?.length)throw Error("سورة فارغة");
  V3.page=ayahs[0].page;store("mushafPage",V3.page);showReaderMode();
  if(V3.readerMode==="page")await loadPage(V3.page);
  else {renderQuranAyahs(ayahs,"surah");showReaderMode();}
 }catch(e){if(seq!==readerSeq)return;$("quranContent").innerHTML='<div class="reader-status">تعذّر تحميل السورة. تأكد من الإنترنت.</div>';toast("تعذر تحميل السورة")}
}
function chooseAyah(global){
 const ay=V3.ayahCache.get(Number(global));if(!ay)return;
 V3.selectedAyah=ay;V3.page=ay.page;store("mushafPage",ay.page);showReaderMode();textAyahInfo();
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

function initReciters(){// first item is a verified sample from MP3Quran's API documentation
S.reciters=[{id:1,name:"إبراهيم الأخضر",moshaf:[{server:"https://server6.mp3quran.net/akdr/",surah_list:"1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35,36,37,38,39,40,41,42,43,44,45,46,47,48,49,50,51,52,53,54,55,56,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75,76,77,78,79,80,81,82,83,84,85,86,87,88,89,90,91,92,93,94,95,96,97,98,99,100,101,102,103,104,105,106,107,108,109,110,111,112,113,114"}]}];S.selected=S.reciters[0];renderReciters();}
async function loadReciters(){initReciters();text("reciterCount","جارٍ تحميل مكتبة القرّاء…");let data;try{data=await fetchJson("https://mp3quran.net/api/v3/reciters?language=ar");if(!Array.isArray(data.reciters)||!data.reciters.length)throw Error("empty");S.reciters=data.reciters.filter(x=>Array.isArray(x.moshaf)&&x.moshaf.some(m=>m.server));let previous=read("reciterId",null);S.selected=S.reciters.find(r=>String(r.id)===String(previous))||S.reciters[0];renderReciters();toast("تم تحميل "+S.reciters.length+" قارئًا");}catch(e){text("reciterCount","تعذر تحميل المزيد — متاح قارئ احتياطي");toast("تأكد من الإنترنت لتحديث قائمة القراء")}}
function availableMoshaf(r,sura){return r.moshaf.find(m=>{if(!m.server)return false;const list=(m.surah_list||"").split(",").map(Number);return !list.length||list.includes(sura)})}
function renderReciters(){const search=$("reciterSearch").value.trim();const items=S.reciters.filter(r=>r.name.includes(search));const shown=items.slice(0,S.visibleReciters);$("reciterList").textContent="";shown.forEach(r=>{const item=document.createElement("button");item.className="reciter-item"+(S.selected?.id===r.id?" current":"");item.dataset.reciter=String(r.id);const main=document.createElement("span");main.textContent=r.name;const arrow=document.createElement("span");arrow.textContent=S.selected?.id===r.id?"✓":"▶";item.append(main,arrow);$("reciterList").appendChild(item)});text("reciterCount",shown.length+" / "+items.length+" قارئ");text("selectedReciter",S.selected?.name||"اختر قارئًا");text("selectedSurah",headingSura(Number($("audioSurah").value)||1))}
function selectedAudio(){let n=Number($("audioSurah").value)||1;const m=availableMoshaf(S.selected,n);if(!m){toast("السورة غير متاحة لهذا القارئ؛ اختر قارئًا آخر");return null}let base=m.server.trim();if(!base.endsWith("/"))base+="/";if(!base.startsWith("https://")){toast("تعذر اختيار مصدر آمن للصوت");return null}return base+String(n).padStart(3,"0")+".mp3"}
function audioStatus(s){text("audioStatus",s)}
function toggleAudio(){if(!S.selected){toast("اختر قارئًا أولًا");return}const url=selectedAudio();if(!url)return;if(audioUrl!==url){audioUrl=url;S.audioActive=false}
if(S.audioActive){if(!callNative("pauseRecitation"))audioPlayer.pause();S.audioActive=false;text("playToggle","▶");audioStatus("متوقف مؤقتًا");return}
if(!callNative("playRecitation",url,S.selected.name,headingSura(Number($("audioSurah").value)))){audioPlayer.style.display="block";audioPlayer.src=url;audioPlayer.play().catch(()=>toast("الصوت غير متاح، تحقق من اتصال الإنترنت"))}
S.audioActive=true;text("playToggle","Ⅱ");audioStatus("جارٍ تحميل التلاوة أو تشغيلها…");
}
function stopAudio(){callNative("stopRecitation");audioPlayer.pause();audioPlayer.removeAttribute("src");audioPlayer.load();audioUrl=null;S.audioActive=false;text("playToggle","▶");audioStatus("تم إيقاف التلاوة")}
window.onNativeAudio=function(state){if(state==="error"){S.audioActive=false;text("playToggle","▶");audioStatus("فشل تشغيل القارئ. اختر قارئًا آخر أو تحقق من الإنترنت.");toast("تعذر تشغيل الصوت")}if(state==="playing"){S.audioActive=true;text("playToggle","Ⅱ");audioStatus("التلاوة تعمل الآن")}if(state==="ended"||state==="stopped"){S.audioActive=false;text("playToggle","▶");audioStatus("توقفت التلاوة")}};
function renderTasbih(){const k=S.phrase;text("phraseText",k);text("tasbihCount",S.tasbihCounters[k]||0);text("tasbihGoal","الهدف: "+S.goal+" • المتبقي "+Math.max(0,S.goal-(S.tasbihCounters[k]||0)));$("tasbihPhrase").value=k}
function renderModes(){const modes=read("modes",{});$("prayerModes").textContent="";names.forEach((name,i)=>{let item=document.createElement("div");item.className="prayer-setting";const label=document.createElement("div");label.innerHTML='<span class="name">'+name+'</span><small>'+timeText(S.prayers&&S.prayers[keys[i]])+'</small>';let sel=document.createElement("select");sel.id="mode"+keys[i];for(const [v,title] of [["adhan","🔊 أذان"],["tone","🔔 رنّة"],["vibrate","📳 اهتزاز"],["off","🔕 إيقاف"]]){let opt=document.createElement("option");opt.value=v;opt.textContent=title;sel.appendChild(opt)}sel.value=modes[keys[i]]||"adhan";sel.addEventListener("change",()=>{const obj=read("modes",{});obj[keys[i]]=sel.value;store("modes",obj);sendSchedule();toast("تم تحديث تنبيه "+name)});item.append(label,sel);$("prayerModes").appendChild(item)});}
function action(name,target){switch(name){
case"locate":requestLocation();break;
case"maps":if(!callNative("openMaps",S.lat,S.lon))window.open("https://www.google.com/maps/search/?api=1&query="+S.lat+","+S.lon,"_blank");break;
case"locationSettings":if(!callNative("openLocationSettings"))toast("افتح إعدادات الموقع من جهازك");break;
case"selectCity":{const a=$("citySelect").value.split(",");S.lat=Number(a[0]);S.lon=Number(a[1]);S.city=a[2]+" (يدوي)";persist();renderDate();updateBearing();fetchTimings();toast("تم اختيار "+a[2]);break}
case"saveMethod":S.method=$("methodSelect").value;persist();fetchTimings();toast("تم تحديث طريقة الحساب");break;
case"loadSurah":loadSurah();break;
case"saveBookmark":store("bookmark",{surah:Number($("surahSelect").value),page:Math.max(1,parseInt(Array.from(document.querySelectorAll(".page")).find(x=>x.getBoundingClientRect().bottom>0)?.id.replace("reader-page-","")||"1",10))});toast("تم حفظ موضع القراءة");break;
case"openBookmark":{const b=read("bookmark",null);if(!b){toast("لا توجد علامة محفوظة");return}$("surahSelect").value=b.surah;loadSurah().then(()=>{$("reader-page-"+b.page)?.scrollIntoView({block:"start"})});break}
case"fontUp":S.readerSize=Math.min(46,S.readerSize+2);persist();document.querySelectorAll(".ayahs").forEach(x=>x.style.fontSize=S.readerSize+"px");break;
case"fontDown":S.readerSize=Math.max(18,S.readerSize-2);persist();document.querySelectorAll(".ayahs").forEach(x=>x.style.fontSize=S.readerSize+"px");break;
case"loadMoreReciters":S.visibleReciters+=20;renderReciters();break;
case"toggleAudio":toggleAudio();break;case"stopAudio":stopAudio();break;
case"tasbihTap":{const k=S.phrase;S.tasbihCounters[k]=(S.tasbihCounters[k]||0)+1;if(S.tasbihCounters[k]%S.goal===0){toast("ما شاء الله! وصلت إلى "+S.goal+" تسبيحة")}callNative("haptic");persist();renderTasbih();break}
case"changeGoal":S.goal=S.goal===33?99:33;persist();renderTasbih();break;
case"resetTasbih":if(confirm("تصفير عدد "+S.phrase+"؟")){S.tasbihCounters[S.phrase]=0;persist();renderTasbih()}break;
case"togglePrayer":togglePrayer(target.dataset.prayer);break;
case"permissions":if(!callNative("requestNotificationPermission"))toast("من المتصفح لا يمكن منح إذن أندرويد");break;
case"exactAlarms":if(!callNative("requestExactAlarmPermission"))toast("اذهب إلى الإعدادات لتفعيل المنبهات");break;
case"testAdhan":if(!callNative("testAdhan"))toast("تجربة الأذان متاحة في تطبيق أندرويد");break;
case"testTone":if(!callNative("testTone"))toast("نغمة الاختبار متاحة في تطبيق أندرويد");break;
}}
document.addEventListener("click",e=>{const a=e.target.closest("[data-action]");if(a){action(a.dataset.action,a);return}const go=e.target.closest("[data-go]");if(go){view(go.dataset.go);return}const rec=e.target.closest("[data-reciter]");if(rec){S.selected=S.reciters.find(r=>String(r.id)===rec.dataset.reciter)||S.selected;store("reciterId",S.selected.id);stopAudio();renderReciters()}});
document.addEventListener("change",e=>{const t=e.target;if(t.id==="surahSelect"){S.suraId=Number(t.value);persist();loadSurah()}if(t.id==="audioSurah"){stopAudio();renderReciters()}if(t.id==="tasbihPhrase"){S.phrase=t.value;persist();renderTasbih()}if(t.dataset.prayerCheck)togglePrayer(t.dataset.prayerCheck,t.checked);if(t.id==="alertsEnabled"){store("enabled",t.checked);sendSchedule();toast(t.checked?"تم تفعيل التنبيهات":"تم إيقاف التنبيهات")}if(t.id==="night"){document.body.classList.toggle("night",t.checked);store("night",t.checked)}});
$("reciterSearch").addEventListener("input",()=>{S.visibleReciters=18;renderReciters()});
window.onAlarmStatus=s=>text("alarmStatus",s);
window.handleBack=()=>{if(S.mode!=="home"){view("home");return true}return false};
window.addEventListener("keydown",e=>{if(e.key==="Escape"&&S.mode!=="home"){view("home")}});
$("methodSelect").value=S.method;$("night").checked=read("night",false);document.body.classList.toggle("night",$("night").checked);$("alertsEnabled").checked=read("enabled",true);
const clock={day:dateKey()};setInterval(()=>{tickCountdown();const today=dateKey();if(today!==clock.day){clock.day=today;renderDate();renderPrayers();fetchTimings()}},1000);
renderDate();setSuras();renderModes();renderTasbih();renderPrayers();updateBearing();fetchTimings();
if(native())callNative("requestLocationSilently");
})();