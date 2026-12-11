/*
 * Tafsir Book — all 114 surahs; each original Uthmani ayah is immediately
 * followed by its ORIGINAL, UNMODIFIED QuranEnc Al-Muyassar explanation.
 * Reuses the exact version-verified StudyIndex, separate from the Mushaf DOM.
 * Long surahs are streamed in 12-ayah blocks for low-memory Android WebViews.
 */
(function(root){
 "use strict";
 const $=id=>document.getElementById(id);
 const BLOCK=12,STATE_KEY="rl_tafsirBookPlace";
 let index=null,onOpenQuran=null,currentSurah=1,nextVerse=1,prevVerse=0;
 let all=[],observer=null,active=false,scrollTimer=null,loading=false;
 let lastVisible=1,hasNavigated=false;
 function label(id){const names=root.RihlatQuranDB?.surahs||[];
  const row=names.find(s=>Number(s[0])===id);
  const name=row?String(row[1]):String(id);
  return name.startsWith("سورة ")?name:"سورة "+name;
 }
 function save(verse){
  const value={schema:1,surah:currentSurah,verse:verse||lastVisible};
  try{root.localStorage.setItem(STATE_KEY,JSON.stringify(value));}catch(e){}
 }
 function saved(){
  try{
   const o=JSON.parse(root.localStorage.getItem(STATE_KEY));
   if(o&&o.schema===1&&Number.isInteger(o.surah)&&Number.isInteger(o.verse)&&
      index.get(o.surah,o.verse))return o;
  }catch(e){}
  return {schema:1,surah:1,verse:1};
 }
 function sourceText(){
  const m=index.tafsirMeta;
  return m.title+" • "+m.publisher+" • QuranEnc.com • الإصدار "+m.version+
    " • النص الكامل دون تعديل";
 }
 function getSurahItems(id){return index.rows.filter(row=>row.surah===id)}
 function updateInfo(){
  const visibleStart=prevVerse+1,visibleEnd=nextVerse-1;
  $("bookRange").textContent=label(currentSurah)+" • الآيات "+visibleStart+"–"+visibleEnd+
   " من "+all.length;
  $("bookPrevMore").hidden=prevVerse===0;
  $("bookNextMore").hidden=nextVerse>all.length;
  $("bookPrevSurah").disabled=currentSurah<=1;
  $("bookNextSurah").disabled=currentSurah>=114;
  $("bookBookmark").textContent="علامة الكتاب: "+label(currentSurah)+" • آية "+lastVisible;
 }
 function verseCard(row){
  const card=document.createElement("article");
  card.className="tafsir-book-verse";
  card.id="book-ayah-"+row.surah+"-"+row.verse;
  card.dataset.global=String(row.global);
  card.dataset.verse=String(row.verse);
  const heading=document.createElement("div");heading.className="tafsir-book-verse-head";
  const ref=document.createElement("strong");
  ref.textContent="۞ الآية "+row.verse;
  const page=document.createElement("span");
  page.textContent="صفحة المصحف "+row.page;
  heading.append(ref,page);
  const quran=document.createElement("div");quran.className="tafsir-book-quran";
  quran.setAttribute("dir","rtl");
  quran.textContent="﴿ "+row.text+" ﴾";
  const sub=document.createElement("div");sub.className="tafsir-book-label";
  sub.textContent="تفسير الآية";
  const meaning=document.createElement("div");meaning.className="tafsir-book-meaning";
  meaning.dir="rtl";meaning.textContent=row.tafsir;
  card.append(heading,quran,sub,meaning);
  if(row.footnotes.trim()){
   const notes=document.createElement("div");notes.className="tafsir-book-footnotes";
   notes.textContent=row.footnotes;card.append(notes);
  }
  const buttons=document.createElement("div");buttons.className="tafsir-book-actions";
  const open=document.createElement("button");open.type="button";open.className="btn alt";
  open.dataset.bookQuran=String(row.global);open.textContent="📖 افتح في المصحف";
  const saveButton=document.createElement("button");saveButton.type="button";
  saveButton.className="btn quiet";saveButton.dataset.bookMark=String(row.verse);
  saveButton.textContent="🔖 احفظ موضعي";
  buttons.append(open,saveButton);card.append(buttons);
  return card;
 }
 function appendMore(){
  if(loading||!active||nextVerse>all.length)return;
  loading=true;
  const frag=document.createDocumentFragment();
  const end=Math.min(all.length,nextVerse+BLOCK-1);
  for(let i=nextVerse;i<=end;i++)frag.appendChild(verseCard(all[i-1]));
  $("tafsirBookContent").appendChild(frag);
  nextVerse=end+1;
  loading=false;updateInfo();
 }
 function prependMore(){
  if(loading||!active||prevVerse===0)return;
  loading=true;
  const start=Math.max(1,prevVerse-BLOCK+1);
  const container=$("tafsirBookContent");
  const anchor=container.firstElementChild;
  const previousTop=anchor?anchor.getBoundingClientRect().top:0;
  const frag=document.createDocumentFragment();
  for(let i=start;i<=prevVerse;i++)frag.appendChild(verseCard(all[i-1]));
  container.prepend(frag);
  prevVerse=start-1;
  loading=false;updateInfo();
  // Keep the first previously visible line at the same screen coordinate.
  if(anchor){
   const delta=anchor.getBoundingClientRect().top-previousTop;
   root.scrollBy(0,delta);
  }
 }
 function go(surah,verse,scroll){
  if(!index){$("tafsirBookStatus").textContent="بيانات التفسير غير متاحة أو غير مكتملة.";return false}
  const number=Number(surah),ref=Number(verse)||1;
  if(!Number.isInteger(number)||number<1||number>114||
     !Number.isInteger(ref)||!index.get(number,ref)){
   $("tafsirBookStatus").textContent="تحقق من رقم السورة أو الآية.";return false;
  }
  currentSurah=number;lastVisible=ref;
  all=getSurahItems(number);
  $("bookSurah").value=String(number);
  $("bookAyah").min="1";$("bookAyah").max=String(all.length);
  $("bookAyah").value=String(ref);
  $("tafsirBookTitle").textContent=label(number);
  $("tafsirBookSource").textContent=sourceText();
  $("tafsirBookContent").textContent="";
  const base=Math.max(1,ref-3);
  prevVerse=base-1;nextVerse=base;
  active=true;appendMore();save(ref);
  $("tafsirBookStatus").textContent="اقرأ النص القرآني ثم تفسيره أسفل كل آية. اسحب لأسفل لاستكمال السورة.";
  if(scroll!==false){
   requestAnimationFrame(()=>{
    const el=$("book-ayah-"+number+"-"+ref);
    if(el)el.scrollIntoView({block:"start",behavior:"auto"});
   });
  }
  return true;
 }
 function nextSurah(delta){
  const n=Math.max(1,Math.min(114,currentSurah+delta));
  if(n!==currentSurah)go(n,1,true);
 }
 function enter(){
  if(!index)return;
  if(!hasNavigated){
   const pos=saved();go(pos.surah,pos.verse,false);
   hasNavigated=true;
  }
  active=true;
 }
 function onScroll(){
  if(!active||!index)return;
  clearTimeout(scrollTimer);
  scrollTimer=setTimeout(()=>{
   if(!active)return;
   const cards=$("tafsirBookContent").querySelectorAll(".tafsir-book-verse");
   let visible=null;
   for(const el of cards){
    const rect=el.getBoundingClientRect();
    if(rect.bottom>100&&rect.top<root.innerHeight*.45){visible=el;break;}
   }
   if(visible){
    const verse=Number(visible.dataset.verse);
    if(verse!==lastVisible){
     lastVisible=verse;save(verse);updateInfo();
    }
   }
   if(nextVerse<=all.length){
    const sentinel=$("bookMoreSentinel").getBoundingClientRect();
    if(sentinel.top<root.innerHeight+500)appendMore();
   }
  },140);
 }
 function init(options){
  if(!options?.index)throw Error("Verified complete StudyIndex is required");
  index=options.index;onOpenQuran=options.onOpenQuran;
  const select=$("bookSurah");if(select.options.length===0){
   for(let n=1;n<=114;n++){
    const option=document.createElement("option");
    option.value=String(n);option.textContent=label(n);select.appendChild(option);
   }
  }
  $("bookOpen").addEventListener("click",()=>go(Number(select.value),Number($("bookAyah").value),true));
  select.addEventListener("change",()=>{
   const n=Number(select.value);
   $("bookAyah").value="1";$("bookAyah").max=String(getSurahItems(n).length);
   go(n,1,true);
  });
  $("bookAyah").addEventListener("keydown",e=>{if(e.key==="Enter"){e.preventDefault();go(Number(select.value),Number(e.target.value),true)}});
  $("bookPrevSurah").addEventListener("click",()=>nextSurah(-1));
  $("bookNextSurah").addEventListener("click",()=>nextSurah(1));
  $("bookPrevMore").addEventListener("click",prependMore);
  $("bookNextMore").addEventListener("click",appendMore);
  $("bookResume").addEventListener("click",()=>{
   const pos=saved();go(pos.surah,pos.verse,true);
  });
  $("tafsirBookContent").addEventListener("click",event=>{
   const mark=event.target.closest("[data-book-mark]");
   if(mark){lastVisible=Number(mark.dataset.bookMark);save(lastVisible);
    updateInfo();$("tafsirBookStatus").textContent="تم حفظ موضعك في كتاب التفسير ✓";return}
   const open=event.target.closest("[data-book-quran]");
   if(open&&typeof onOpenQuran==="function"){
    const row=index.getGlobal(Number(open.dataset.bookQuran));
    if(row)onOpenQuran(row);
   }
  });
  root.addEventListener("scroll",onScroll,{passive:true});
  if(typeof IntersectionObserver==="function"){
   observer=new IntersectionObserver(entries=>{
    if(active&&entries.some(e=>e.isIntersecting))appendMore();
   },{root:null,rootMargin:"400px 0px",threshold:0});
   observer.observe($("bookMoreSentinel"));
  }
  $("tafsirBookStatus").textContent="كتاب التفسير كاملًا: 114 سورة، 6236 آية وتفسيرها. يعمل دون إنترنت.";
  enter();active=false;
 }
 function openAt(surah,verse){
  hasNavigated=true;
  return go(surah,verse,true);
 }
 root.RihlatTafsirBook=Object.freeze({init,enter,go:openAt,onLeave(){active=false},saved});
})(window);
