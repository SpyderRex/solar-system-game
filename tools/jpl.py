#!/usr/bin/env python3
"""Asks JPL Horizons for every moon and spacecraft, one polite request at a time. Usage: jpl.py moons|craft OUTDIR"""
import json,os,re,sys,time,urllib.parse,urllib.request
OUT=sys.argv[2]; H='https://ssd.jpl.nasa.gov/api/horizons.api?'
def get(q):
    for k in range(5):
        try: return urllib.request.urlopen(H+urllib.parse.urlencode(q),timeout=180).read().decode('utf-8','replace')
        except Exception as e: err=e; time.sleep(5*(k+1))
    print('FAILED',err,flush=True); return ''
def table(cmd,center,t0,t1,step,kind='ELEMENTS'):
    s=''
    for _ in range(6):
        q=dict(format='text',COMMAND=f"'{cmd}'",OBJ_DATA="'YES'",MAKE_EPHEM="'YES'",EPHEM_TYPE=f"'{kind}'",CENTER=f"'{center}'",START_TIME=f"'{t0}'",STOP_TIME=f"'{t1}'",STEP_SIZE=f"'{step}'",REF_PLANE="'ECLIPTIC'",OUT_UNITS="'KM-S'",CSV_FORMAT="'YES'")
        if kind=='VECTORS': q['VEC_TABLE']="'2'"
        s=get(q); time.sleep(.3)
        if '$$SOE' in s: break
        a=re.search(r'prior to A\.D\. (\d{4})-([A-Z]{3})-(\d\d)',s,re.I); b=re.search(r'after A\.D\. (\d{4})-([A-Z]{3})-(\d\d)',s,re.I)
        if a: t0=f'{a[1]}-{a[2]}-{a[3]} 23:59'
        elif b: t1=f'{b[1]}-{b[2]}-{b[3]} 00:00'
        else: break
    if '$$SOE' not in s: return None,s[-700:]
    rows=[]
    for l in s[s.index('$$SOE')+5:s.index('$$EOE')].strip().split('\n'):
        p=[x.strip() for x in l.split(',')]
        try: rows.append([float(p[0])]+[float(x) for x in p[2:] if x])
        except ValueError: pass
    return rows,s[:s.index('$$SOE')][:4200]
if sys.argv[1]=='moons':
    mb=open(OUT+'/mb.txt').read(); f=OUT+'/moons.json'; out=json.load(open(f)) if os.path.exists(f) else {}
    for l in mb.split('\n'):
        m=re.match(r'^ {2,7}(\d{3,5})  (.{34}) (.{12}) ?(.*)$',l.ljust(72))
        if not m: continue
        n=int(m[1]); p=n//100 if n<1000 else n//10000 if 50000<=n<100000 else 0
        if p<3 or p>9 or n<1000 and n%100==99 or str(n) in out: continue
        r,h=table(n,f'500@{p}99','1990-01-01','2060-01-01','50 d')
        if r is None: print('none',n,m[2].strip(),h[-200:].replace('\n',' '),flush=True); continue
        o=dict(name=m[2].strip(),des=m[3].strip(),alias=m[4].strip(),planet=p,head=h,rows=r)
        if r[0][12]<20*86400: o['fast'],_=table(n,f'500@{p}99','2026-06-01','2026-06-05','1 h')
        out[str(n)]=o
        if len(out)%25==0: json.dump(out,open(f,'w')); print(len(out),n,o['name'],len(r),flush=True)
    json.dump(out,open(f,'w')); print('moons',len(out),flush=True)
else:
    S,E='500@10','500@399'; L=[(-31,'Voyager 1',S,'1977-09-08','20 d'),(-32,'Voyager 2',S,'1977-08-23','20 d'),(-23,'Pioneer 10',S,'1972-03-05','20 d'),(-24,'Pioneer 11',S,'1973-04-08','20 d'),(-98,'New Horizons',S,'2006-01-21','20 d'),(-96,'Parker Solar Probe',S,'2018-08-14','1 d'),(-144,'Solar Orbiter',S,'2020-02-12','3 d'),(-49,'Lucy',S,'2021-10-18','5 d'),(-255,'Psyche',S,'2023-10-15','5 d'),(-159,'Europa Clipper',S,'2024-10-16','5 d'),(-91,'Hera',S,'2024-10-09','5 d'),(-28,'JUICE',S,'2023-04-16','5 d'),(-121,'BepiColombo',S,'2018-10-22','3 d'),(-234,'STEREO-A',S,'2006-12-28','8 d'),(-37,'Hayabusa2',S,'2014-12-05','5 d'),(-64,'OSIRIS-APEX',S,'2016-09-10','5 d'),(-143205,'Tesla Roadster',S,'2018-02-08','8 d'),(-82,'Cassini',S,'1997-10-16','4 d'),(-77,'Galileo',S,'1989-10-20','4 d'),(-203,'Dawn',S,'2007-09-29','5 d'),(-226,'Rosetta',S,'2004-03-04','5 d'),(-236,'MESSENGER',S,'2004-08-05','3 d'),(-55,'Ulysses',S,'1990-10-08','5 d'),(-227,'Kepler',S,'2009-03-08','8 d'),(-79,'Spitzer',S,'2003-08-26','8 d'),(-239,'MMX',S,'2026-10-01','4 d'),(-9,'ESCAPADE Blue',S,'2025-11-15','4 d'),(-10,'ESCAPADE Gold',S,'2025-11-15','4 d'),
     (-170,'James Webb',E,'2021-12-27','2 d'),(-21,'SOHO',E,'1996-01-01','4 d'),(-139479,'Gaia',E,'2013-12-20','4 d'),(-680,'Euclid',E,'2023-07-03','2 d'),(-211,'Roman',E,'2026-09-01','1 d'),(-92,'ACE',E,'1998-01-01','4 d'),(-8,'Wind',E,'2005-01-01','4 d'),(-78,'DSCOVR',E,'2015-07-01','4 d'),(-156,'Aditya-L1',E,'2024-01-10','4 d'),(-43,'IMAP',E,'2025-10-01','2 d'),(-171,'Carruthers',E,'2025-10-01','2 d'),(-231,'SWFO-L1',E,'2025-10-01','2 d'),(-39487,'Spektr-RG',E,'2019-07-20','3 d')]
    O=[(-74,'Mars Reconnaissance Orbiter',499),(-202,'MAVEN',499),(-53,'Mars Odyssey',499),(-41,'Mars Express',499),(-143,'ExoMars Trace Gas Orbiter',499),(-62,'Hope',499),(-61,'Juno',599),(-85,'Lunar Reconnaissance Orbiter',301),(-152,'Chandrayaan-2',301),(-155,'Danuri',301),(-1176,'CAPSTONE',301),(-192,'ARTEMIS-P1',301),(-193,'ARTEMIS-P2',301),(-151,'Chandra',399),(-95,'TESS',399),(-121,'BepiColombo at Mercury',199)]
    out={}
    for n,nm,c,t0,st in L:
        r,h=table(n,c,t0,'2040-01-01',st,'VECTORS')
        if r: out[nm]=dict(id=n,center=c,head=h,rows=r); print(nm,len(r),r[-1][0],flush=True)
        else: print('none',nm,h[-250:].replace('\n',' '),flush=True)
    for n,nm,c in O:
        r=None
        for t0,t1 in(('2027-01-01','2027-01-03'),('2026-12-28','2026-12-30'),('2026-12-20','2026-12-22'),('2026-11-01','2026-11-03'),('2026-07-01','2026-07-03'),('2025-11-01','2025-11-03'),('2025-01-01','2025-01-03')):
            r,h=table(n,f'500@{c}',t0,t1,'1 h')
            if r: out[nm]=dict(id=n,center=f'500@{c}',head=h,rows=r,osc=1); print('orbit',nm,t0,len(r),flush=True); break
        if not r: print('none',nm,h[-250:].replace('\n',' '),flush=True)
    json.dump(out,open(OUT+'/craft.json','w')); print('done')
