import hashlib,base64,gzip,json,struct,pathlib,subprocess,zlib
url='https://github.com/tbzmike/PulseIR/releases/download/v1.2.12/TebzaIR-1.2.12.apk'
subprocess.check_call(['curl','-fLsS','--retry','3',url,'-o','baseline.apk'])
prior=pathlib.Path('baseline.apk').read_bytes()
d=json.loads(gzip.decompress(base64.b64decode(pathlib.Path('verify/ir1214/patch.b64').read_text())))
assert hashlib.sha256(prior).hexdigest()==d['old']
def part(v):
 if isinstance(v,dict):
  a=zlib.decompress(prior[v['meta'][0]:sum(v['meta'])],-15)
  b=b''.join(a[x[0]:sum(x)] if isinstance(x,list) else base64.b64decode(x) for x in v['ops'])
  c=zlib.compressobj(9,zlib.DEFLATED,-15)
  return c.compress(b)+c.flush()
 if not isinstance(v,list):return base64.b64decode(v)
 a=bytearray(prior[v[0]:v[0]+v[1]])
 if len(v)==3:
  i=0
  while i<len(a):
   assert a[i:i+4]==b'PK\x01\x02'
   struct.pack_into('<I',a,i+42,struct.unpack_from('<I',a,i+42)[0]+v[2])
   n,e,c=struct.unpack_from('<HHH',a,i+28);i+=46+n+e+c
  assert i==len(a)
 return a
new=b''.join(part(v) for v in d['ops'])
assert hashlib.sha256(new).hexdigest()==d['new']=='513d2d7734b968500fe73385e452c7465eb9270baa5c24b5673be312f6ed4775'
pathlib.Path('candidate.apk').write_bytes(new)
print('Exact signed APK reconstructed',len(new))
