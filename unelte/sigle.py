# Aduce adresele siglelor de la radio-browser.info si le leaga de posturile din aplicatie (assets/sigle.txt: hash adresa post <tab> adresa sigla).
import json,urllib.request,re,unicodedata,os,concurrent.futures as cf
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','core-audio/src/main/assets'))
def h(s):
    x=0
    for c in s: x=(31*x+ord(c))&0xFFFFFFFF
    return '%x'%x
def n(s): return re.sub(r'[^a-z0-9]','',unicodedata.normalize('NFD',s.lower()).encode('ascii','ignore').decode())
def ia(t):
    for srv in ('de1','de2','fi1','at1'):
        try: return json.load(urllib.request.urlopen(urllib.request.Request(f'https://{srv}.api.radio-browser.info/json/stations/bycountrycodeexact/{t}?hidebroken=true&limit=20000',headers={'User-Agent':'RadioVintage/1.0'}),timeout=45))
        except Exception as e: print(srv,t,e)
    return []
P=[]
for f in sorted(os.listdir('.')):
    if f != 'posturi.tsv': continue
    l=[x.rstrip('\n').split('\t') for x in open(f,encoding='utf-8')]
    u=[(x[0],next((y for y in x if y.startswith('http')),None),('RO','US','GB')[int(x[7] or 0)]) for x in l]; u=[x for x in u if x[1]]; print(f,len(l),len(u)); P+=u
with cf.ThreadPoolExecutor(3) as e: R=dict(zip(('RO','US','GB'),e.map(ia,('RO','US','GB'))))
U={};N={}
for t in R:
    for s in R[t]:
        f=(s.get('favicon') or '').strip()
        if not re.match(r'https?://\S+$',f) or len(f)>300 or re.search(r'\.svg(\?|$)|ui-avatars|amperwave|streamtheworld|data:',f,re.I): continue
        for k in (s['url'],s['url_resolved']): U.setdefault(k.strip(),f)
        N.setdefault((t,n(s['name'])),f)
o={}
for nume,u,f in P:
    s=U.get(u) or (N.get((f,n(nume))) if len(n(nume))>5 else None)
    if s: o[h(u)]=s
open('sigle.txt','w',encoding='utf-8',newline='\n').write(''.join(f'{k}\t{v}\n' for k,v in o.items())); print({k:len(v) for k,v in R.items()},'posturi',len(P),'cu sigla',len(o),os.path.getsize('sigle.txt'))
