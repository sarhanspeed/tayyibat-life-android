const assert=require("node:assert/strict");
const fs=require("node:fs");
const vm=require("node:vm");
const path=require("node:path");
const assets=path.join(__dirname,"../src/main/assets");
const source=p=>fs.readFileSync(path.join(assets,p),"utf8");
const html=source("v3.html"),js=source("v3.js"),book=source("tafsir-book.js");
const javaFile=n=>fs.readFileSync(path.join(__dirname,"../src/main/java/com/zizo/muslim/"+n+".java"),"utf8");
const main=javaFile("RihlatMainActivity"),audio=javaFile("RecitationService");
const permissions=fs.readFileSync(path.join(__dirname,"../src/main/AndroidManifest.xml"),"utf8");
const gradle=fs.readFileSync(path.join(__dirname,"../build.gradle"),"utf8");
const context={window:{}};
for(const f of ["quran-data.js","tafsir-data.js","quran-study.js","reciters-data.js"])
 vm.runInNewContext(source(f),context,{timeout:30000,filename:f});
const quran=context.window.RihlatQuranDB,tafsir=context.window.RihlatTafsirDB;
const index=context.window.RihlatStudy.makeIndex(quran,tafsir);
assert.equal(index.rows.length,6236,"Whole Quran and all 6,236 source-mapped explanations required");
assert.equal(index.get(2,255).verse,255);
assert.equal(index.get(114,6).surah,114);
const reciters=context.window.RihlatRecitersDB?.reciters;
assert(Array.isArray(reciters)&&reciters.length>=25&&reciters.length<=180,
 "At least 25 officially verified sheikhs must be bundled for offline browsing");
const seen=new Set();
for(const r of reciters){
 assert(!seen.has(r.id),"Duplicate reciter catalogue entry");
 seen.add(r.id);
 assert(Number.isInteger(r.id)&&r.id>0&&typeof r.name==="string"&&r.name.length>=3);
 assert(Array.isArray(r.moshaf)&&r.moshaf.length);
 for(const m of r.moshaf){
  const url=new URL(m.server);
  assert.equal(url.protocol,"https:","No insecure recitation URLs");
  assert(url.hostname==="mp3quran.net"||url.hostname.endsWith(".mp3quran.net"),
   "Only official MP3Quran streaming hosts allowed");
  assert(/^\d+(,\d+)*$/.test(m.surah_list),"Must list real surah recordings");
  const valid=m.surah_list.split(",").map(Number);
  assert(valid.every(n=>n>=1&&n<=114),"Surah availability outside 1..114");
 }
}
assert.equal(context.window.RihlatRecitersDB.source,"MP3Quran.net");
// Minimal DOM test of the independent book renderer; all Quran text remains
// untouched from the index, and all commentary is kept complete.
class Element {
 constructor(tag="div"){this.tag=tag;this.children=[];this.listeners={};this.options=[];this.dataset={};this.style={};this.className="";this.id="";this.value="";this.max="";this.min="";this.hidden=false;this.disabled=false;this._textContent="";}
 addEventListener(event,handler){this.listeners[event]=handler}
 set textContent(v){this._textContent=String(v);this.children=[]}
 get textContent(){return this._textContent}
 append(...items){items.forEach(x=>this.appendChild(x))}
 appendChild(el){if(el?.tag==="fragment"){el.children.forEach(x=>this.appendChild(x));return el}
  this.children.push(el);if(this.tag==="select")this.options.push(el);return el}
 prepend(el){if(el?.tag==="fragment")this.children.unshift(...el.children);else this.children.unshift(el)}
 setAttribute(){}
 getBoundingClientRect(){return {top:0,bottom:200,height:200}}
 scrollIntoView(){}
}
const dom=new Map();
function get(id){if(!dom.has(id))dom.set(id,new Element());return dom.get(id)}
const win={RihlatQuranDB:quran,localStorage:{
 _data:{},getItem(k){return this._data[k]||null},
 setItem(k,v){this._data[k]=String(v)}},
 addEventListener(){},scrollBy(){},innerHeight:800};
const fakeDocument={getElementById:get,createElement:tag=>new Element(tag),
 createDocumentFragment:()=>new Element("fragment")};
const renderer={window:win,document:fakeDocument,requestAnimationFrame:()=>{},setTimeout:()=>0,clearTimeout:()=>{}};
vm.runInNewContext(book,renderer,{timeout:20000,filename:"tafsir-book.js"});
assert(win.RihlatTafsirBook);
win.RihlatTafsirBook.init({index,onOpenQuran:()=>{}});
assert.equal(get("tafsirBookContent").children.length,7,
 "Al-Fatiha must present seven full verse+explanation cards");
const first=get("tafsirBookContent").children[0];
assert.equal(first.children[1].textContent,"﴿ "+index.get(1,1).text+" ﴾");
assert.equal(first.children[3].textContent,index.get(1,1).tafsir,
 "The book must NOT rewrite or truncate the publisher's commentary");
win.RihlatTafsirBook.go(2,255);
const target=get("tafsirBookContent").children.find(x=>x.dataset.verse==="255");
assert(target,"Jump to ayah 2:255 must render the exact reference");
assert.equal(target.children[1].textContent,"﴿ "+index.get(2,255).text+" ﴾");
assert.equal(target.children[3].textContent,index.get(2,255).tafsir,
 "Ayat Al-Kursi tafsir must be complete and correctly mapped");
assert.equal(win.RihlatTafsirBook.saved().verse,255);
const initialCount=get("tafsirBookContent").children.length;
get("bookNextMore").listeners.click();
assert(get("tafsirBookContent").children.length>initialCount,
 "Reading next tafsir verses must append more of surah, not require search");
// Visible in navigation immediately after Mushaf, never replacing existing one.
assert(/data-go="quran"[^>]*>[\s\S]{0,100}?المصحف<\/button><button data-go="tafsirBook"/.test(html),
 "Book must be a separate tab directly next to the existing Mushaf");
for(const id of ["bookSurah","bookAyah","bookMoreSentinel","bookResume",
 "tafsirBookContent","tafsirBookSource","bookPrevMore","bookNextMore",
 "lastRecitationInfo","resumeLastRecitation","alarmHealthDetails"]){
 assert(html.includes('id="'+id+'"'),"Missing interactive control: "+id);
}
for(const label of ["يزيد محمد","حقوق النشر","دليل رحلة المسلم","المصحف العادي",
 "التفسير الميسّر","MP3Quran","السبحة","التسميع","مواقيت الصلاة"]){
 assert(html.includes(label),"Missing in-app attribution or complete guide topic: "+label);
}
for(const marker of ["RihlatTafsirBook.init","RihlatTafsirBook?.enter()",
 "RihlatTafsirBook?.onLeave","continueReading","startKhatmaReading",
 "saveListening(true)","resumeLastRecitation()","audioPaused&&",
 "playRecitationAt","getAlarmPermissionState","readNativeAlarmPermissions",
 "openBatterySettings","rl_tafsirBookPlace","rl_lastListening"]){
 assert(js.includes(marker), "Missing app behavior: "+marker);
}
for(const marker of ["ACTION_RESUME","MEDIA_INFO_BUFFERING_START",
 "int startAt","getIntExtra(\"position\",0)","Math.min(startAt",
 "player.setOnPreparedListener","startForeground("]){
 assert(audio.includes(marker.replace("int startAt","final int startAt")),"Native recitation support missing "+marker);
}
assert(main.includes("playRecitationAt(String url,String title,int position,boolean repeat)"));
assert(main.includes("boolean approvedAudio(String value)")&&main.includes("openBatterySettings()"));
assert(main.includes("manager.areNotificationsEnabled()")&&main.includes("getNotificationChannel"));
assert(main.includes("PrayerScheduler.hasExactPermission(this)"));
for(const required of ["POST_NOTIFICATIONS","SCHEDULE_EXACT_ALARM","USE_FULL_SCREEN_INTENT",
 "RECEIVE_BOOT_COMPLETED","FOREGROUND_SERVICE_MEDIA_PLAYBACK"]){
 assert(permissions.includes("android.permission."+required),"Android permission missing "+required);
}
assert(!permissions.includes("android.permission.QUERY_ALL_PACKAGES"),
 "Do not introduce invasive app inventory permission");
assert(!permissions.includes("android.permission.ACCESS_BACKGROUND_LOCATION"),
 "Do not introduce background location monitoring");
assert(gradle.includes("applicationId 'com.zizo.rihlat.v31'"),"Never install a second app");
assert(gradle.includes("versionCode 10"),"V3.7 version must advance over V3.6");
console.log("V3.7 PASS: all 114 surahs, 6236 publisher-mapped offline verse-tafsir pairs, direct book navigation, 25+ vetted sheikhs, resumable media controls, permission audits, full Arabic guide and stable Android app ID.");
