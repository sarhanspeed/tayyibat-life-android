const assert=require("node:assert/strict");
const fs=require("node:fs"),path=require("node:path"),vm=require("node:vm");
const asset=path.join(__dirname,"../src/main/assets");
const markup=fs.readFileSync(path.join(asset,"v3.html"),"utf8");
const app=fs.readFileSync(path.join(asset,"v3.js"),"utf8");
const files=["quran-data.js","quran-reader.js","tafsir-data.js","quran-study.js"];
const context={window:{},globalThis:{}};
for(const f of files)vm.runInNewContext(fs.readFileSync(path.join(asset,f),"utf8"),context,{timeout:25000,filename:f});
const quran=context.window.RihlatQuranDB;
const tafsir=context.window.RihlatTafsirDB;
const api=context.window.RihlatStudy;
assert(quran?.verses?.length===6236&&quran?.surahs?.length===114,"Full Uthmani Quran required");
assert(tafsir.edition==="arabic_moyassar","Wrong tafsir resource");
assert(tafsir.version==="1.0.1","Publisher edition must be attributed");
assert(tafsir.archiveSha256==="049132bb6f4671250c7f23104dad26e34e6de71c2e279699fb0312519e5a7833","Wrong official source SHA");
assert(tafsir.rows.length===6236,"No verse may lack an official commentary");
const study=api.makeIndex(quran,tafsir);
assert(study.rows.length===6236);
for(const r of study.rows){
 const row=tafsir.rows[r.global-1];
 assert.equal(row[0],r.surah,"Tafsir surah mismatch");
 assert.equal(row[1],r.verse,"Tafsir ayah mismatch");
 assert.equal(row[2],r.tafsir,"Never transform the full official tafsir");
 assert.equal(row[3],r.footnotes,"Never drop original footnotes");
}
assert(study.get(1,1).tafsir.includes("الله"),"Tafsir Al-Fatiha 1 not loaded");
assert(study.get(2,255)?.verse===255,"Ayat al Kursi reference broken");
assert(study.get(18,10)?.surah===18,"Al-Kahf 10 reference broken");
assert(study.get(112,1)?.surah===112,"Al-Ikhlas reference broken");
assert(study.get(114,6)?.global===6236,"Last verse reference broken");
assert(study.get(114,7)===null,"Must reject invalid verse numbers");
assert(study.get(0,1)===null,"Must reject invalid surah numbers");
assert(api.normalizeArabic("ٱللَّهُ")===api.normalizeArabic("الله"),"Harakat/alif normalization failed");
assert(api.normalizeArabic("ٱلصَّلَوٰةَ")===api.normalizeArabic("الصلاة"),"Uthmani prayer spelling search failed");
const klass=study.search("قل هو الله أحد",{scope:"quran",limit:20});
assert(klass.items.some(r=>r.surah===112&&r.verse===1),"Unvoweled Quran phrase search failed");
assert(klass.total===1,"Default Quran phrase search must avoid unrelated all-words results");
assert(study.search("قل هو الله أحد",{scope:"quran",matchMode:"words"}).total>=klass.total,
 "All-words search mode should be an explicit broadened search");
const reference=study.search("2:255",{scope:"quran"});
assert(reference.total===1&&reference.items[0].global===study.get(2,255).global,"Exact verse-reference search failed");
const verse=study.search("بسم الله الرحمن الرحيم",{scope:"quran",limit:20});
assert(verse.total>0,"Full Quran phrase search failed");
const commentaryTerm=api.normalizeArabic(study.get(112,1).tafsir).split(" ").find(x=>x.length>=5);
assert(study.search(commentaryTerm,{scope:"tafsir"}).total>0,"Tafsir full-text search failed");
assert(study.search("عدموجودعبارةفيمعانيالقرآن",{scope:"quran"}).total===0,"False search results");
const filtered=study.search("الله",{scope:"quran",surah:112,limit:30});
assert(filtered.items.every(r=>r.surah===112),"Surah filter broken");
const indexed=study.search("الله",{scope:"quran",limit:20,offset:20});
const first=study.search("الله",{scope:"quran",limit:20,offset:0});
assert(first.total>=20&&indexed.items.length>0,"Pagination failed");
assert(first.items[0].global!==indexed.items[0].global,"Pagination duplicates");
const created=api.createPlan({days:30,startPage:1,date:"2026-12-11"});
const st=api.status(created,"2026-12-11");
assert(st.pagesPerDay===21&&st.dailyPages===20&&st.goalRange[0]===1&&st.targetToday===20,"First Khatma target wrong");
assert(api.status(created,"2026-12-12").targetToday===40,"Day-two Khatma target wrong");
assert(api.status(created,"2027-01-09").targetToday===604,"30-day plan must end on last page on day 30");
const partial=api.markPlan(created,20,"2026-12-11");
assert(api.status(partial,"2026-12-11").pendingToday===0,"Completed daily target should be zero");
const undo=api.undoPlan(partial);
assert.equal(undo.completedPage,0,"Undo should restore previous checkpoint");
const edge=api.createPlan({days:1,startPage:603,date:"2026-02-28"});
assert(api.status(edge,"2026-02-28").targetToday===604,"Final two pages plan failed");
assert(api.dateSerial("2028-03-01")-api.dateSerial("2028-02-28")===2,"Leap-year day calculation wrong");
assert.throws(()=>api.createPlan({days:0,startPage:1}),"Zero days must be rejected");
assert.throws(()=>api.createPlan({days:7,startPage:605}),"Invalid page must be rejected");
assert(api.validPlan({schema:1,startPage:1,targetDays:30,completedPage:999,logs:[],startDate:"2026-01-01"})===null,"Corrupt plan must be rejected");
const aya=context.window.RihlatQuranReader.createIndex(quran).page(604)[0];
const pos=api.position(aya,.72);
assert(api.validPosition(pos,study)?.ratio===.72,"Last reading position not valid");
assert(api.validPosition({...pos,global:0},study)===null,"Corrupted reading reference must be rejected");
const requiredIds=[
 "homeStudyState","quranLastReadHint","khatmaDays","khatmaStartPage","khatmaActive",
 "khatmaTodayRange","khatmaPercent","khatmaProgress","khatmaHistory","khatmaMarkPage",
 "verseSearch","searchScope","searchSurah","searchMatchMode","searchCount","searchResults","searchMore",
 "tafsirReference","tafsirQuranText","tafsirExplanation","tafsirFootnotes","tafsirAttribution"
];
for(const id of requiredIds)assert(markup.includes('id="'+id+'"'),"HTML control missing "+id);
const ids=[...markup.matchAll(/\bid="([^"]+)"/g)].map(x=>x[1]);
assert(ids.length===new Set(ids).size,"Duplicate HTML IDs");
for(const name of ["continueReading","startKhatma","khatmaMarkToday","khatmaUndo",
 "khatmaReadToday","runQuranSearch","searchMore","studyResultTafsir",
 "showSelectedTafsir","tafsirNext","tafsirOpenQuran","tafsirBack"]){
 assert(app.includes('case"'+name+'"'),"Missing action handler "+name);
}
assert(app.includes('"rl_khatmaPlan","rl_lastReading"'),"Khatma+last reading must be in backup allowlist");
assert(app.includes("rememberReading(ay,ratio)"),"Selecting an exact ayah must persist resume");
assert(app.includes("queueRememberVisibleAyah()"),"Scrolling the Mushaf must update exact last-visible verse");
assert(markup.includes('src="tafsir-data.js"')&&markup.includes('src="quran-study.js"'),"Tafsir/study scripts not loaded");
const gradle=fs.readFileSync(path.join(__dirname,"../build.gradle"),"utf8");
assert(gradle.includes("applicationId 'com.zizo.rihlat.v31'"),"Must not create a duplicate app");
assert(gradle.includes("versionCode 10"),"Version must advance over 3.5");
console.log("V3.6 PASS: 6,236 publisher-authenticated Al-Muyassar tafsir entries mapped exactly, Arabic text and tafsir search, full surah/ayah navigation, Khatma goals/undo/leap years, real last-ayah resume and backup.");
