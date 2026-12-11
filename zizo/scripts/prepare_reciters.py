#!/usr/bin/env python3
"""Bundle a compact official MP3Quran catalogue for offline *browsing*.

Audio streams remain online on their original HTTPS servers. Do not imply
copyright ownership, downloaded audio files, or offline audio playback.
"""
import json
from pathlib import Path
from urllib.parse import urlparse
from urllib.request import Request, urlopen

SOURCE="https://mp3quran.net/api/v3/reciters?language=ar"
OUT=Path(__file__).resolve().parents[1]/"src/main/assets/reciters-data.js"
def safe_base(url):
    try:
        p=urlparse(str(url).strip())
        return p.scheme=="https" and p.hostname and (
            p.hostname=="mp3quran.net" or p.hostname.endswith(".mp3quran.net")
        ) and not p.username and not p.password
    except Exception:
        return False
def normalized(item):
    if not isinstance(item,dict):return None
    try:id_=int(item.get("id"))
    except (TypeError,ValueError):return None
    name=str(item.get("name") or "").strip()
    if id_<=0 or id_>1000000 or len(name)<3:return None
    groups=[]
    for m in item.get("moshaf",[]):
        if not isinstance(m,dict):continue
        base=str(m.get("server") or "").strip()
        if not safe_base(base):continue
        raw=str(m.get("surah_list") or m.get("suras") or "")
        available=sorted(set(int(v) for v in raw.split(",") if v.strip().isdigit() and 1<=int(v)<=114))
        if not available and int(m.get("surah_total") or 0)==114:
            available=list(range(1,115))
        if not available:continue
        groups.append({
          "server":base if base.endswith("/") else base+"/",
          "surah_list":",".join(map(str,available)),
          "name":str(m.get("name") or "")[:100],
        })
    if not groups:return None
    groups.sort(key=lambda m:len(m["surah_list"].split(",")),reverse=True)
    return {"id":id_,"name":name,"moshaf":groups[:5]}
def main():
    req=Request(SOURCE,headers={"Accept":"application/json","User-Agent":"RihlatMuslim/3.7"})
    with urlopen(req,timeout=35) as response:
        data=json.loads(response.read(3_000_000).decode("utf-8"))
    rows=data.get("reciters",[])
    result=[]
    seen=set()
    for row in rows:
        item=normalized(row)
        if item and item["id"] not in seen:
            result.append(item);seen.add(item["id"])
        if len(result)==180:break
    if len(result)<25:
        raise ValueError("Incomplete MP3Quran API: fewer than 25 valid reciters. Fail build, don't invent data.")
    packed={"source":"MP3Quran.net", "api":SOURCE,"reciters":result}
    OUT.write_text("/* Official MP3Quran catalogue: audio requires internet. */\n"+
                   "window.RihlatRecitersDB="+json.dumps(packed,ensure_ascii=False,separators=(",",":"))+";\n",
                   encoding="utf-8")
    print("Official reciter catalogue ready:",len(result),"sheikhs",OUT.stat().st_size,"bytes")
if __name__=="__main__":main()
