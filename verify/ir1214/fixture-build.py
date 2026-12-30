"""Re-sign two ephemeral test APKs derived from the exact verified public binary. No owner key."""
from pathlib import Path
import struct,zipfile
base=Path("candidate.apk")
for old,name in [(True,"fixture-old.apk"),(False,"fixture-new.apk")]:
 with zipfile.ZipFile(base) as a,zipfile.ZipFile(name,"w") as z:
  for entry in a.infolist():
   if entry.filename.upper().startswith("META-INF/"):continue
   blob=a.read(entry)
   if old and entry.filename=="AndroidManifest.xml":
    blob=bytearray(blob); before=("1.2.14").encode("utf-16le")+b"\0\0"; after=("1.2.13").encode("utf-16le")+b"\0\0"
    assert blob.count(before)==1; blob=bytearray(blob.replace(before,after))
    p=8;patched=0;resmap=[]
    while p<len(blob):
     typ,header,size=struct.unpack_from("<HHI",blob,p)
     if typ==0x180:resmap=list(struct.unpack_from("<"+"I"*((size-header)//4),blob,p+header))
     if typ==0x102:
      attrstart,attrsize,count=struct.unpack_from("<HHH",blob,p+24)
      for i in range(count):
       off=p+16+attrstart+i*attrsize
       ns,key,raw=struct.unpack_from("<III",blob,off)
       if key<len(resmap) and resmap[key]==0x0101021b:
        assert struct.unpack_from("<I",blob,off+16)[0]==18
        struct.pack_into("<I",blob,off+16,17);patched+=1
     p+=size
    assert patched==1,patched
   z.writestr(entry,blob)
