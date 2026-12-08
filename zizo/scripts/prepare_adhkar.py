#!/usr/bin/env python3
"""Package the 3 complete adhkar sections from a pinned CC0-1.0 dataset.

Source: ModatherAli/open-azkar commit e88933583a2348c4d60e766de682a1d30193f785
Do not rewrite or paraphrase the dhikr body; counter and stable ID are preserved.
"""
import json, pathlib, urllib.request, hashlib

REV="e88933583a2348c4d60e766de682a1d30193f785"
SOURCE=f"https://raw.githubusercontent.com/ModatherAli/open-azkar/{REV}/json/1_athkar.json"
ROOT=pathlib.Path(__file__).resolve().parents[1]
OUT=ROOT/"src"/"main"/"assets"/"adhkar-data.js"
KEYS={"morning":"أذكار الصباح","evening":"أذكار المساء","after":"الأذكار بعد السلام من الصلاة"}
MIN_COUNT={"morning":20,"evening":20,"after":8}

def main():
    req=urllib.request.Request(SOURCE,headers={"User-Agent":"RihlatAlMuslim-Android-Builder","Accept":"application/json"})
    with urllib.request.urlopen(req,timeout=40) as r: content=r.read(200000)
    if len(content)>180000:raise RuntimeError("Unexpected large adhkar source")
    doc=json.loads(content.decode("utf-8-sig"))
    sections={}
    for key,category in KEYS.items():
        entries=doc.get(category)
        if not isinstance(entries,list) or len(entries)<MIN_COUNT[key]:
            raise RuntimeError(f"Adhkar section '{category}' missing or incomplete")
        converted=[]
        for ordinal,item in enumerate(entries):
            body=item.get("text")
            count=item.get("counter",1)
            ident=item.get("id",f"{key}-{ordinal+1}")
            if not isinstance(body,str) or len(body.strip())<8 or len(body)>4000:
                raise RuntimeError(f"Invalid dhikr text in {category}, record {ordinal+1}")
            if not isinstance(count,int) or count<1 or count>1000:
                raise RuntimeError(f"Invalid repetition count in {category}, record {ordinal+1}")
            converted.append({"id":str(ident),"text":body,"count":count,"category":key})
        sections[key]=converted
    OUT.parent.mkdir(parents=True,exist_ok=True)
    text=json.dumps(sections,ensure_ascii=False,separators=(",",":")).replace("</","<\\/")
    OUT.write_text(
        "/* CC0-1.0 open-azkar, pinned commit "+REV+"; SHA256 "+hashlib.sha256(content).hexdigest()+" */\n"+
        "window.RihlatAdhkarData="+text+";\n",encoding="utf-8")
    print("Adhkar bundled offline:",{key:len(v) for key,v in sections.items()},"size:",OUT.stat().st_size)

if __name__=="__main__":
    main()
