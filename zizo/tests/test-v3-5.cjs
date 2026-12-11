const assert=require("node:assert/strict");
const fs=require("node:fs"),vm=require("node:vm"),path=require("node:path");
const asset=path.join(__dirname,"../src/main/assets");
const ui=fs.readFileSync(path.join(asset,"v3.html"),"utf8");
const js=fs.readFileSync(path.join(asset,"v3.js"),"utf8");
const android=fs.readFileSync(path.join(__dirname,"../src/main/java/com/zizo/muslim/RihlatMainActivity.java"),"utf8");
const gradle=fs.readFileSync(path.join(__dirname,"../build.gradle"),"utf8");
function has(src,x,message){assert(src.includes(x),message||"Missing "+x)}
has(gradle,"applicationId 'com.zizo.rihlat.v31'","Do not create another app");
has(gradle,"versionCode 10","V3.5 must be a new version");
for(const id of ["dailyNoorText","dailyNoorDate","dailyNoorSource","dailyNoorOpen",
                 "enterMushafFullscreen","mushafFullscreenBar","mushafFullscreenBottom",
                 "mushafFullscreenPage","quranContent","mushafScrollbar"]){
 has(ui,'id="'+id+'"',"HTML id missing "+id);
}
for(const action of ['data-action="enterMushafFullscreen"','data-action="exitMushafFullscreen"',
                     'data-action="readDailyVerse"'])has(ui,action);
for(const x of ['.mushaf-immersive','body.mushaf-immersive #quran.view',
                'height:100dvh','overflow:hidden','scroll-snap-type:x mandatory'])
 has(ui,x,"Missing immersive CSS feature "+x);
for(const x of ['function renderDailyNoor()','QuranIndex.surah(surahId)',
  'dailyNoorIndex(now=new Date())','Date.UTC(now.getFullYear(),now.getMonth(),now.getDate())',
  'verseText.textContent="﴿ "+ayah.text+" ﴾"','if(today!==clock.day){clock.day=today;renderDate();renderDailyNoor()',
  'document.addEventListener("visibilitychange"','function setMushafFullscreen(enable)',
  'callNative("setMushafImmersive",next)','resetMushafGallery()',
  'if(mushafImmersive){setMushafFullscreen(false);return true}'])
 has(js,x,"JS contract failed "+x);
for(const x of ["setMushafImmersive(boolean enabled)","WindowInsetsController",
                 "WindowInsets.Type.systemBars()","SYSTEM_UI_FLAG_IMMERSIVE_STICKY",
                 "BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE"])
 has(android,x,"Native fullscreen missing "+x);
const matches=js.match(/const dailyNoorReferences=\[([\s\S]*?)\];/);
assert(matches,"Noor references not defined");
const refs=[...matches[1].matchAll(/\[(\d+),(\d+)\]/g)].map(m=>[Number(m[1]),Number(m[2])]);
assert.equal(refs.length,48,"Daily verse should offer 48 authentic references");
assert.equal(new Set(refs.map(x=>x.join(":"))).size,refs.length,"Duplicate references");
for(const [s,a] of refs){assert(s>=1&&s<=114);assert(a>=1)}
const context={window:{}};
vm.runInNewContext(fs.readFileSync(path.join(asset,"quran-data.js"),"utf8"),context,{timeout:20000});
vm.runInNewContext(fs.readFileSync(path.join(asset,"quran-reader.js"),"utf8"),context,{timeout:10000});
const quran=context.window.RihlatQuranReader.createIndex(context.window.RihlatQuranDB);
assert(quran&&quran.verseCount===6236,"Offline Quran must be complete before Noor selection");
for(const [surah,number] of refs){
 const aya=quran.surah(surah).find(item=>item.numberInSurah===number);
 assert(aya&&aya.text.trim().length>0,"Invalid Noor reference "+surah+":"+number);
}
assert.equal([...ui.matchAll(/\bid="([^"]+)"/g)].length,
  new Set([...ui.matchAll(/\bid="([^"]+)"/g)].map(m=>m[1])).size,"Duplicate HTML IDs");
console.log("V3.5 PASS: all 48 daily Noor references match offline Uthmani Quran, same-day rotation, native immersive Mushaf UI, shared gallery and exit support.");
