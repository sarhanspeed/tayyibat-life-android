/* Pure, deterministic Quran search + reading / Khatma models. No external SDK. */
(function(root){
 "use strict";
 const MAX_PAGE=604;
 const TOTAL_AYAHS=6236;
 function clamp(n,low,high){return Math.max(low,Math.min(high,Math.trunc(Number(n)||0)))}
 function normalizeArabic(value){
  return String(value||"").normalize("NFKD")
   .replace(/[\u064b-\u065f\u0670\u06d6-\u06ed\u08d3-\u08ff\u0610-\u061a\u200c-\u200f]/g,"")
   .replace(/\u0640/g,"")
   .replace(/[\u0622\u0623\u0625\u0671\u0672\u0673]/g,"ا")
   .replace(/[\u0649\u06cc]/g,"ي")
   .replace(/[\u0629\u06c0]/g,"ه")
   // Common Uthmani spellings differ from everyday user queries.
   .replace(/صلو[هة]/g,"صلاه").replace(/زكو[هة]/g,"زكاه")
   .replace(/حيو[هة]/g,"حياه")
   .replace(/[\u0600-\u0605\u060c\u061b\u061f\u06dd\u06de\u06e9\u06fd\u06fe]/g," ")
   .replace(/[^\u0621-\u063a\u0641-\u064a\u0660-\u0669\u06f0-\u06f90-9a-zA-Z ]/g," ")
   .replace(/\s+/g," ").trim().toLowerCase();
 }
 function makeIndex(quran,tafsir){
  if(!quran||quran.edition!=="quran-uthmani"||!Array.isArray(quran.verses)||
     quran.verses.length!==TOTAL_AYAHS||!Array.isArray(quran.surahs)||quran.surahs.length!==114)
   throw Error("The complete 6,236-ayah verified Quran is required");
  if(!tafsir||tafsir.edition!=="arabic_moyassar"||!Array.isArray(tafsir.rows)||
     tafsir.rows.length!==TOTAL_AYAHS||!String(tafsir.version||"").trim())
   throw Error("Complete QuranEnc tafsir metadata is required; never fabricate missing tafsir");
  const byRef=new Map(),rows=[];
  const names=new Map(quran.surahs.map(s=>[Number(s[0]),String(s[1])]));
  quran.verses.forEach((item,i)=>{
   const [global,surah,number,page,juz,text]=item;
   const t=tafsir.rows[i];
   if(global!==i+1||!Array.isArray(t)||Number(t[0])!==surah||Number(t[1])!==number||
      typeof t[2]!=="string"||t[2].trim().length<4||
      typeof t[3]!=="string"||typeof text!=="string"||!names.has(surah))
    throw Error("Tafsir/Quran verse mismatch at global ayah "+(i+1));
   const record={
    global,surah,verse:number,page,juz,text,tafsir:t[2],footnotes:t[3],
    surahName:names.get(surah),
    normalizedVerse:normalizeArabic(text),normalizedTafsir:normalizeArabic(t[2])
   };
   rows.push(record);
   byRef.set(String(surah)+":"+String(number),record);
  });
  function get(surah,verse){return byRef.get(String(Number(surah))+":"+String(Number(verse)))||null}
  function getGlobal(number){return rows[Number(number)-1]||null}
  function search(query,opts){
   opts=opts||{};
   const raw=String(query||"").trim();
   const offset=clamp(opts.offset,0,TOTAL_AYAHS);
   const limit=clamp(opts.limit||20,1,50);
   if(raw.length<2)return {total:0,items:[],query:raw};
   const ref=/^(\d{1,3})\s*[:/\-]\s*(\d{1,3})$/.exec(raw);
   if(ref){
    const found=get(Number(ref[1]),Number(ref[2]));
    return {total:found?1:0,items:found&&offset===0?[found]:[],query:raw};
   }
   const needle=normalizeArabic(raw);
   if(needle.length<2)return {total:0,items:[],query:raw};
   const terms=needle.split(" ").filter(Boolean);
   const surahFilter=clamp(opts.surah||0,0,114);
   const searchTafsir=opts.scope==="tafsir";
   const allowAllWords=opts.matchMode==="words";
   const exact=[],loose=[];
   for(const row of rows){
    if(surahFilter&&row.surah!==surahFilter)continue;
    const source=searchTafsir?row.normalizedTafsir:row.normalizedVerse;
    if(source.includes(needle))exact.push(row);
    else if(allowAllWords&&terms.length>1&&terms.every(x=>source.includes(x)))loose.push(row);
   }
   const total=exact.length+loose.length;
   return {total,items:exact.concat(loose).slice(offset,offset+limit),query:raw};
  }
  return Object.freeze({rows,get,getGlobal,search,normalizeArabic,tafsirMeta:{
   source:"QuranEnc.com",edition:tafsir.edition,version:tafsir.version,
   title:tafsir.title,publisher:tafsir.publisher,archiveSha256:tafsir.archiveSha256
  }});
 }
 function dateKey(date){
  const d=date instanceof Date?date:new Date();
  return [d.getFullYear(),String(d.getMonth()+1).padStart(2,"0"),String(d.getDate()).padStart(2,"0")].join("-");
 }
 function dateSerial(key){
  if(!/^\d{4}-\d{2}-\d{2}$/.test(String(key)))throw Error("Invalid local date key");
  const [y,m,d]=key.split("-").map(Number);
  const date=new Date(Date.UTC(y,m-1,d));
  if(date.getUTCFullYear()!==y||date.getUTCMonth()!==m-1||date.getUTCDate()!==d)throw Error("Nonexistent date");
  return Math.floor(date.getTime()/86400000);
 }
 function createPlan(options){
  options=options||{};
  const days=Number(options.days),start=Number(options.startPage);
  if(!Number.isInteger(days)||days<1||days>365||
     !Number.isInteger(start)||start<1||start>MAX_PAGE)
   throw Error("Choose a valid number of days (1–365) and a page (1–604)");
  const startDate=String(options.date||dateKey());
  dateSerial(startDate);
  return {schema:1,startPage:start,targetDays:days,startDate,completedPage:start-1,
   logs:[],createdAt:new Date().toISOString()};
 }
 function validPlan(data){
  if(!data||data.schema!==1||!Number.isInteger(data.startPage)||data.startPage<1||
     data.startPage>MAX_PAGE||!Number.isInteger(data.targetDays)||data.targetDays<1||
     data.targetDays>365||!Number.isInteger(data.completedPage)||
     data.completedPage<data.startPage-1||data.completedPage>MAX_PAGE||
     !Array.isArray(data.logs)||data.logs.length>3000)return null;
  try{dateSerial(data.startDate)}catch(e){return null}
  return data;
 }
 function status(plan,date){
  plan=validPlan(plan);
  if(!plan)return null;
  const today=date||dateKey();
  const elapsed=Math.max(0,dateSerial(today)-dateSerial(plan.startDate));
  const remaining=MAX_PAGE-plan.startPage+1;
  const pagesPerDay=Math.ceil(remaining/plan.targetDays);
  // Evenly spread 604 pages across exactly the requested duration.
  // Integer boundaries guarantee day N ends on page 604, never day N-1.
  const targetToday=plan.startPage-1+Math.floor(
    remaining*Math.min(elapsed+1,plan.targetDays)/plan.targetDays);
  const targetYesterday=plan.startPage-1+Math.floor(
    remaining*Math.min(elapsed,plan.targetDays)/plan.targetDays);
  const achieved=plan.completedPage-plan.startPage+1;
  const unfinished=Math.max(0,MAX_PAGE-plan.completedPage);
  const daysLeft=Math.max(0,plan.targetDays-elapsed);
  const pendingToday=Math.max(0,targetToday-plan.completedPage);
  return {
   pagesPerDay,dailyPages:targetToday-targetYesterday,achieved,totalPages:remaining,remainingPages:unfinished,
   percent:Math.round(10000*achieved/remaining)/100,
   targetToday,targetYesterday,pendingToday,elapsedDays:elapsed,
   daysLeft,neededPerDay:unfinished?Math.ceil(unfinished/Math.max(1,daysLeft)):0,
   fromPage:Math.min(MAX_PAGE,plan.completedPage+1),completed:unfinished===0,
   late:elapsed>0&&plan.completedPage<targetYesterday,
   goalRange:[Math.min(MAX_PAGE,targetYesterday+1),targetToday]
  };
 }
 function markPlan(plan,throughPage,date){
  if(!validPlan(plan))throw Error("Khatma plan missing or corrupted");
  const page=Number(throughPage);
  if(!Number.isInteger(page)||page<plan.startPage||page>MAX_PAGE)throw Error("Invalid completed page");
  if(page<=plan.completedPage)return plan;
  const clone=JSON.parse(JSON.stringify(plan));
  clone.logs.push({before:clone.completedPage,after:page,date:date||dateKey()});
  clone.completedPage=page;
  return clone;
 }
 function undoPlan(plan){
  if(!validPlan(plan)||!plan.logs.length)return plan;
  const clone=JSON.parse(JSON.stringify(plan));
  const last=clone.logs.pop();
  clone.completedPage=clamp(last.before,clone.startPage-1,MAX_PAGE);
  return clone;
 }
 function position(aya,ratio){
  if(!aya||!Number.isInteger(aya.number)||!Number.isInteger(aya.page)||
     aya.page<1||aya.page>MAX_PAGE||!Number.isInteger(aya.numberInSurah)||
     !aya.surah||!Number.isInteger(aya.surah.number))throw Error("Invalid reading position");
  return {schema:1,global:aya.number,surah:aya.surah.number,verse:aya.numberInSurah,
   page:aya.page,ratio:Math.min(1,Math.max(0,Number(ratio)||0)),savedAt:new Date().toISOString()};
 }
 function validPosition(raw,quran){
  if(!raw||raw.schema!==1||!quran)return null;
  if(!Number.isInteger(raw.global)||!Number.isInteger(raw.surah)||
     !Number.isInteger(raw.verse)||!Number.isInteger(raw.page)||raw.page<1||raw.page>604)return null;
  const match=quran.get(raw.surah,raw.verse);
  if(!match||match.global!==raw.global||match.page!==raw.page)return null;
  return {...raw,ratio:Math.min(1,Math.max(0,Number(raw.ratio)||0))};
 }
 const api=Object.freeze({normalizeArabic,makeIndex,dateKey,dateSerial,createPlan,validPlan,status,
  markPlan,undoPlan,position,validPosition});
 if(typeof module!=="undefined"&&module.exports)module.exports=api;
 root.RihlatStudy=api;
})(typeof window!=="undefined"?window:globalThis);
