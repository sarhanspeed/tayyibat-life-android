/* Pure offline Uthmani Quran index: no network and no modification of the verses. */
(function(root) {
 "use strict";
 function createIndex(db) {
  if(!db || db.edition!=="quran-uthmani" || !Array.isArray(db.surahs) || !Array.isArray(db.verses))return null;
  const surahs=Array.from({length:115},()=>[]);
  const pages=Array.from({length:605},()=>[]);
  const names=new Map(db.surahs.map(s=>[Number(s[0]),String(s[1])]));
  let previous=0;
  for(const r of db.verses) {
    if(!Array.isArray(r)||r.length<6)return null;
    const [global,surahNumber,inSurah,page,juz,text]=r;
    if(!Number.isInteger(global)||global!==previous+1 ||
       !Number.isInteger(surahNumber)||surahNumber<1||surahNumber>114||
       !Number.isInteger(inSurah)||inSurah<1||
       !Number.isInteger(page)||page<1||page>604||
       !Number.isInteger(juz)||juz<1||juz>30||
       typeof text!=="string"||!text.trim()||!names.has(surahNumber))return null;
    previous=global;
    const ayah={number:global,numberInSurah:inSurah,page,juz,text,surah:{number:surahNumber,name:names.get(surahNumber)}};
    surahs[surahNumber].push(ayah);pages[page].push(ayah);
  }
  if(previous!==db.verses.length || db.surahs.length!==114)return null;
  return {
   verseCount:previous,
   surah:(id)=>surahs[Math.max(1,Math.min(114,Number(id)||1))],
   page:(id)=>pages[Math.max(1,Math.min(604,Number(id)||1))],
   surahName:(id)=>names.get(Number(id))
  };
 }
 const api=Object.freeze({createIndex});
 if(typeof module!=="undefined"&&module.exports)module.exports=api;
 if(root)root.RihlatQuranReader=api;
})(typeof window!=="undefined"?window:null);
