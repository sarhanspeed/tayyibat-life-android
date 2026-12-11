const assert=require("node:assert/strict");
const fs=require("node:fs");
const vm=require("node:vm");
const path=require("node:path");
const root=path.join(__dirname,"../src/main/assets");
const html=fs.readFileSync(path.join(root,"v3.html"),"utf8");
const js=fs.readFileSync(path.join(root,"v3.js"),"utf8");
const dbFile=fs.readFileSync(path.join(root,"adhkar-data.js"),"utf8");
const env={window:{}};vm.runInNewContext(dbFile,env,{timeout:10000});
const data=env.window.RihlatAdhkarData;
for(const [category,min] of [["morning",20],["evening",20],["after",8]]){
 assert(Array.isArray(data[category]),"Missing "+category);
 assert(data[category].length>=min,"Incomplete "+category+": "+data[category].length);
 for(const item of data[category]){
   assert(typeof item.id==="string"&&item.id.length>0);
   assert(typeof item.text==="string"&&item.text.trim().length>=8);
   assert(Number.isInteger(item.count)&&item.count>0);
 }
}
assert(html.includes('id="adhkarList"'),"Adhkar UI missing");
assert(js.includes("data-adhkar-start"),"Adhkar to Tasbih action missing");
assert(js.includes('view("tasbih")'),"Selected dhikr cannot reach the counter");
for(const x of ["prePrayerAlerts","dailyAdhkarAlerts"])assert(html.includes('id="'+x+'"'),"Reminder toggle missing: "+x);
assert(js.includes('case"stopTasmi":if(!callNative("finishMemorization"))'),"Review-only speech stop missing");
assert(js.includes('index===2?1:-1'),"Right-to-left scroll must flip to next page");
assert(!js.includes('flipPage(dx<0?1:-1)'),"Old touchend-only page flip must be removed");
assert(html.includes('scroll-snap-type:x mandatory'),"Native gallery must use horizontal CSS scroll snapping");
const build=fs.readFileSync(path.join(__dirname,"../build.gradle"),"utf8");
assert(build.includes("applicationId 'com.zizo.rihlat.v31'"),"Do not change the installed app ID");
assert(build.includes("versionCode 10"),"App version code must exceed V3.4");
console.log("V3.2 regression tests PASS: adhkar data, counter navigation, alerts, swipe, tasmi, update identity",Object.fromEntries(Object.entries(data).map(([k,a])=>[k,a.length])));
