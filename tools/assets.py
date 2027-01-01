"""Puts together everything the game knows: bodies, orbits, profiles, places, stars, satellites."""
import json,re,struct,os,csv,math,glob,hashlib,numpy as np,sys
import ssc,moontab
S='/home/claude/solar/'; A='/home/claude/solar-system-game/app/src/main/assets/'; AU=149597870.7
TEX={f[:-4] for f in os.listdir(A+'tex/s')}; MESH={f[:-4] for f in os.listdir(A+'mesh')}
# ---- profiles
PR={}; cur=None
for l in open('profiles.txt'):
    l=l.rstrip('\n')
    if l.startswith('@'): cur=PR.setdefault(l[1:],{})
    elif ': ' in l: k,v=l.split(': ',1); cur[k]=v
used=set()
def prof(n,alt=None):
    for k in(alt,n):
        if k and k in PR: used.add(k); return dict(PR[k])
    return {}
B=[]
def add(id,name,par,kind,group,r,orb,**k):
    o=dict(id=id,n=name,p=par,k=kind,g=group,r=r,o=orb); o.update({a:b for a,b in k.items() if not(b is None or isinstance(b,(str,int,float)) and b in('',0))}); B.append(o); return o
def flat(R,f): return [R,R,R*(1-f)]
# ---- Sun, planets, Moon, Pluto: kind, radii, GM, tex, mesh color
P=[('sun','Sun','',0,[695700]*3,132712440041.9,609.12,'sun'),('mercury','Mercury','sun',1,[2440.53,2440.53,2438.26],22031.87,1407.5,'mercury'),('venus','Venus','sun',1,[6051.8]*3,324858.59,-5832.6,'venus'),('earth','Earth','sun',1,[6378.14,6378.14,6356.75],398600.44,23.9345,'earth'),('moon','Moon','earth',3,[1737.4]*3,4902.8,655.72,'moon'),('mars','Mars','sun',1,[3396.19,3396.19,3376.2],42828.38,24.6229,'mars'),('jupiter','Jupiter','sun',1,[71492,71492,66854],126686531.9,9.925,'jupiter'),('saturn','Saturn','sun',1,[60268,60268,54364],37931206.2,10.656,'saturn'),('uranus','Uranus','sun',1,[25559,25559,24973],5793951.3,-17.24,'uranus'),('neptune','Neptune','sun',1,[24764,24764,24341],6835099.97,16.11,'neptune'),('pluto','Pluto','sun',2,[1188.3]*3,869.6,-153.2935,'pluto')]
ALB=dict(mercury=.142,venus=.689,earth=.434,moon=.12,mars=.17,jupiter=.538,saturn=.499,uranus=.488,neptune=.442,pluto=.52)
for id,n,p,k,r,gm,rot,t in P: add(id,n,p,k,'Sun and planets' if k<2 else 'Dwarf planets' if k==2 else 'Moon of Earth',r,dict(t='ast'),gm=gm,rot=rot,tex=t,alb=ALB.get(id),i=prof(n))
# ---- moons
strip=lambda x:re.sub(r'\s+',' ',re.sub('<.*?>','',x).replace('&nbsp;',' ')).strip()
def rows(f): return [[strip(c) for c in re.findall(r'<t[dh].*?</t[dh]>',r,re.S)] for r in re.findall(r'<tr.*?</tr>',open(S+'jpl/'+f).read(),re.S)]
key=lambda s:re.sub(r'[^a-z0-9]','',s.lower())
PHY={}
for r in rows('phys.html'):
    if len(r)>=6 and r[2].isdigit():
        f=lambda s:float(m[0]) if (m:=re.match(r'[\d.]+',s)) else None
        PHY[r[2]]=(f(r[3]),f(r[4]),f(r[5]))
DSC={}
for r in rows('disc.html'):
    if len(r)>=5 and r[3][:4].isdigit(): DSC[key(r[1])]=(r[3],r[4],r[2]); DSC.setdefault(key(r[2]),(r[3],r[4],r[2]))
CEL={}
for x in ssc.load('minormoons')+ssc.load('outersys'):
    if isinstance(x[3].get('Radius'),(int,float)) or 'SemiAxes' in x[3]:
        for a in x[1].split(':'): CEL.setdefault(key(a),(x[3].get('SemiAxes') or [x[3]['Radius']]*3,x[3].get('Color')))
M=json.load(open(S+'jpl/moons.json')); M.pop('301',None); idx,_=moontab.build(M,A+'moons.bin')
PL={4:'mars',5:'jupiter',6:'saturn',7:'uranus',8:'neptune',9:'pluto'}; RET={4:0}
POLE={p:moontab.ecl(*moontab.P[p][3]) for p in PL}
tex_alias=dict(titan='titan')
nm=0
for k,m in M.items():
    p=m['planet']; n=m['name'] or m['des']; n=re.sub(r'^S(\d{4})_([A-Z])(\d+)$',r'S/\1 \2 \3',n); pn=PL[p].title()
    if not n: n=f'{pn} moon {k}'
    d=DSC.get(key(n)) or DSC.get(key(m['des'])); q=key(n); gm,mr,rho=PHY.get(k,(None,None,None)); ax=None
    h=re.search(r'Radius \(km\)\s*=\s*([\d.]+)\s*x\s*([\d.]+)\s*x\s*([\d.]+)',m['head'])
    if h: ax=[float(x) for x in h.groups()]
    c=CEL.get(q) or CEL.get(key(m['des'])); 
    if not ax and c and not mr: ax=list(c[0])
    if c and mr and not ax and max(c[0])>min(c[0])*1.02: s=mr/np.prod(c[0])**(1/3); ax=[x*s for x in c[0]]
    est=0
    if not ax and not mr: ax=[1.6 if p==6 else 1.1 if p==5 else 6]*3; est=1
    if not ax: ax=[mr]*3
    R=np.array(m['rows']); per=m['_per']; a=m['_a']; r,v=moontab.state(R[:1],float(re.search(r'Keplerian GM\s*:\s*([\d.E+-]+)',m['head'])[1])); w=np.cross(r,v)[0]; ret=w[2]<0 if per>60 else float(w@POLE[p])*(-1 if p==7 else 1)<0
    reg=per<20 and p!=9 and k!='801' or n in('Iapetus','Titan','Hyperion'); i=prof(n); nm+=1
    if 'about' not in i:
        dd=f'{per:.1f} days' if per<700 else f'{per/365.25:.1f} years'
        if reg: i['about']=f'One of the small inner moons of {pn}, going around every {per*24:.1f} hours.' if per<2 else f'A small moon of {pn} that goes around once every {dd}.'
        else: i['about']=f'One of the small outer moons of {pn}, probably a piece of something captured long ago. It goes around {"backward, against the way the planet turns," if ret else "in the same direction as the planet turns"} once every {dd}.'
        i['kind']=f'{"Inner" if reg and per<2 else "Outer" if not reg else "Small"} moon of {pn}'; i['made']='Mostly water ice, with some rock' if p in(6,9) and reg else 'Dark rock and ice, by its color' if not reg else 'Dark ice and rock'
        if n[:2]=='S/' and not reg: i['know']='Nobody has given it a name yet.'
    if 'by' not in i and d: i['by']=f'{d[1]}, {d[0]}'
    i['des']=' · '.join(x for x in(f'{pn} {m["alias"]}' if 0 else '',d[2] if d and d[2]!=n else '') if x)
    mesh='r_'+q if 'r_'+q in MESH and n not in('Mimas',) else None; tx=q if q in TEX else None
    if p==7 and q not in TEX: tx=None
    add('m'+k,n,PL[p],3,f'Moons of {pn}',[round(x,3) for x in sorted(ax,reverse=True)],dict(t='moon',i=idx[k],bary=m.get('bary',0)),gm=gm if gm else None,rho=rho,est=est,per=round(per,4),sync=1 if (reg or k=='801') and n!='Hyperion' or n in('Charon','Triton') else 0,rot=9.2735 if n=='Phoebe' else 3.2 if n=='Himalia' else None,tex=tx,mesh=mesh,col=list(map(float,c[1])) if c and isinstance(c[1],(list,tuple)) else [.62,.6,.57] if reg else [.42,.38,.34],i=i)
# ---- the 90,000 smaller worlds
F='spkid,full_name,pdes,name,class,neo,pha,epoch,e,a,q,i,om,w,ma,tp,H,diameter,extent,albedo,rot_per,GM,density,spec_B,spec_T,first_obs,condition_code'.split(',')
seen={}; 
for f in('big','named','neo','tno','cen','com'):
    for x in json.load(open(S+f'jpl/{f}.json'))['data']:
        d=dict(zip(F,x)); 
        if d['name']=='Pluto' or d['pdes'] in seen: continue
        if f=='com' and re.search(r'-[A-Z]{1,2}$',d['pdes']) : continue # broken-off pieces
        d['com']=f=='com'; seen[d['pdes']]=d
for s,nme in(('1I',"1I/'Oumuamua"),('2I','2I/Borisov'),('3I','3I/ATLAS')):
    j=json.load(open(S+f'jpl/{s}.json')); e={x['name']:x['value'] for x in j['orbit']['elements']}; d=dict.fromkeys(F); d.update(e); d.update(pdes=s,name=nme,full_name=nme,epoch=j['orbit']['epoch'],com=s!='1I',H='22.4' if s=='1I' else None,diameter={'1I':'0.11','2I':'0.5','3I':'1.0'}[s],first_obs={'1I':'2017','2I':'2019','3I':'2025'}[s]); d['class']='INT'; d['ma']=None; seen[s]=d
    for k in list(seen):
        if k!=s and seen[k]['com'] and (('2019 Q4' in k and s=='2I') or ('2025 N1' in k and s=='3I')): del seen[k]
CL=['MBA','IMB','OMB','MCA','APO','ATE','AMO','IEO','TJN','CEN','TNO','AST','HYA','JFC','JFc','HTC','ETc','CTc','COM','PAR','HYP','INT']
names=bytearray(); rec=bytearray(); N=0; SI={}; fl=lambda x,z=0.:float(x) if x not in(None,'') else z
for pd,d in seen.items():
    try:
        e=float(d['e']); q=float(d['q']); ep=float(d['epoch'])
        if e<1 and d['ma'] is not None: a=float(d['a']); n=.9856076686/a**1.5; ma=float(d['ma']); ma-=360*(ma>180); tp=ep-ma/n
        else: tp=float(d['tp'])
        if abs(e-1)<1e-6: e=1-1e-6 if e<1 else 1+1e-6
    except (TypeError,ValueError): continue
    nm_=d['name'] if d['name'] else re.sub(r'^\(|\)$','',d['full_name'].strip()); 
    if d['com'] and d['class']!='INT': nm_=d['full_name'].strip()
    elif d['name'] and pd.isdigit(): nm_=f"{pd} {d['name']}"
    b=nm_.encode(); sp=(d['spec_B'] or d['spec_T'] or '')[:2].encode().ljust(2,b' '); H=fl(d['H'],99.); D=fl(d['diameter']); al=fl(d['albedo'])
    rec+=struct.pack('<6d5fIHBB2sh',q,e,math.radians(float(d['i'])),math.radians(float(d['om'])),math.radians(float(d['w'])),tp,H,D,al,fl(d['rot_per']),fl(d['GM']),len(names),len(b),CL.index(d['class']) if d['class'] in CL else 0,(1 if d['com'] else 0)|(2 if d['neo']=='Y' else 0)|(4 if d['pha']=='Y' else 0)|(8 if fl(d['condition_code'],0)>5 else 0),sp,int((d['first_obs'] or '0')[:4] or 0) if not str(d['first_obs']).startswith('-') else 0); names+=b; SI[pd]=N; N+=1
open(A+'small.bin','wb').write(struct.pack('<ii',N,len(names))+rec+names); print('small worlds',N,len(rec)/N)
# ---- the well-known small worlds, by hand: number, id, group, half-axes km, GM, tex, mesh, color, spin hours
G1,G2,G3,G4,G5,G6='Dwarf planets','Asteroids','Near-Earth asteroids','Comets','Visitors from other stars','Trojans and centaurs'
W='''1|ceres|Dwarf planets|487.3,487.3,454.7|62.63|ceres||
136199|eris|Dwarf planets|1163,1163,1163|1108|eris||
136108|haumea|Dwarf planets|1050,840,537|267.4|haumea||
136472|makemake|Dwarf planets|717,717,710|207|eris||.9,.72,.55
225088|gonggong|Dwarf planets|615,615,600|117|rocky||.7,.4,.3
50000|quaoar|Dwarf planets|643,540,495|80|rocky||.75,.55,.45
90377|sedna|Dwarf planets|498,498,498||icy||.8,.4,.28
90482|orcus|Dwarf planets|455,455,455|42.3|icy||.7,.7,.72
120347|salacia|Dwarf planets|423,423,423|32.9|asteroid||.45,.42,.4
2|pallas|Asteroids|284,266,225|13.63||r_pallas|.55,.56,.58
3|juno|Asteroids|144,125,102|1.8||r_juno|.68,.6,.52
4|vesta|Asteroids|286.3,278.6,223.2|17.29|vesta|r_vesta|
10|hygiea|Asteroids|225,215,212|7||r_hygiea|.4,.39,.38
16|psyche|Asteroids|139,119,85|1.53|asteroid|r_psyche|.62,.58,.54
7|iris|Asteroids|134,115,95|||r_iris|.7,.62,.52
15|eunomia|Asteroids|150,128,110|||asteroid|.7,.62,.52
21|lutetia|Asteroids|62,50.5,46.5|.1134|lutetia|r_lutetia|
44|nysa|Asteroids|56,35,30|||r_nysa|.8,.78,.74
45|eugenia|Asteroids|116,98,87|||r_eugenia|.36,.35,.35
52|europa52|Asteroids|189,165,124||asteroid||.38,.37,.36
87|sylvia|Asteroids|187,135,113|.99||r_sylvia|.36,.34,.33
130|elektra|Asteroids|131,103,82|||r_elektra|.38,.37,.36
216|kleopatra|Asteroids|138,47,39|.198||r_kleopatra|.62,.56,.5
243|ida|Asteroids|29.9,12.7,9.3|.0028|ida|r_ida|
253|mathilde|Asteroids|33,24,23|.00689|mathilde|r_mathilde|
433|eros|Near-Earth asteroids|17.2,5.6,5.6|.000446|eros|r_eros|
704|interamnia|Asteroids|181,174,159|2.5||r_interamnia|.38,.37,.36
951|gaspra|Asteroids|9.1,5.25,4.45||gaspra|r_gaspra|
1620|geographos|Near-Earth asteroids|2.5,1,1.05|||r_geographos|.66,.6,.52
2063|bacchus|Near-Earth asteroids|.55,.27,.26|||r_bacchus|.64,.58,.5
2867|steins|Asteroids|3.3,2.9,2.2|||r_steins|.82,.8,.76
4179|toutatis|Near-Earth asteroids|2.3,1,.95|||r_toutatis|.64,.58,.5
4769|castalia|Near-Earth asteroids|.9,.5,.42|||r_castalia|.64,.58,.5
6489|golevka|Near-Earth asteroids|.35,.25,.25|||r_golevka|.66,.62,.56
25143|itokawa|Near-Earth asteroids|.268,.147,.104|2.1e-9|itokawa|r_itokawa|
52246|donaldjohanson|Asteroids|4.3,1.9,1.6||donaldjohanson|r_donaldjohanson|
65803|didymos|Near-Earth asteroids|.425,.42,.31|3.5e-8|didymos|r_didymos|
66391|moshup|Near-Earth asteroids|.77,.75,.67|1.6e-7||r_moshup|.6,.55,.48
98943|torifune|Near-Earth asteroids|.35,.2,.2||torifune|r_torifune|
99942|apophis|Near-Earth asteroids|.225,.16,.15|||r_apophis|.66,.6,.52
101955|bennu|Near-Earth asteroids|.283,.272,.249|4.9e-9|bennu|r_bennu|
152830|dinkinesh|Asteroids|.43,.4,.35||dinkinesh|r_dinkinesh|
153591|sn263|Near-Earth asteroids|1.43,1.4,1.27|6.1e-7||r_153591alpha|.38,.37,.36
162173|ryugu|Near-Earth asteroids|.504,.502,.438|3e-8|ryugu|r_ryugu|
367943|duende|Near-Earth asteroids|.02,.01,.01|||r_golevka|.66,.6,.52
469219|kamooalewa|Near-Earth asteroids|.013,.009,.008|||r_kamooalewa|.62,.55,.5
486958|arrokoth|Kuiper Belt and beyond|18,10,5||arrokoth|r_arrokoth|
15760|albion|Kuiper Belt and beyond|60,60,55||asteroid||.7,.45,.35
20000|varuna|Kuiper Belt and beyond|430,320,240||rocky||.7,.45,.38
28978|ixion|Kuiper Belt and beyond|355,355,350||rocky||.65,.42,.36
174567|varda|Kuiper Belt and beyond|370,360,340|17.7|rocky||.66,.5,.44
229762|gkun|Kuiper Belt and beyond|342,324,290|9.1|asteroid||.45,.38,.34
2060|chiron|Trojans and centaurs|126,109,68||asteroid||.42,.42,.43
10199|chariklo|Trojans and centaurs|143,135,92||asteroid||.44,.4,.37
5145|pholus|Trojans and centaurs|120,80,70||asteroid||.7,.36,.24
588|achilles|Trojans and centaurs|67,65,60||asteroid||.42,.36,.32
617|patroclus|Trojans and centaurs|63,58,49|.0908|asteroid||.4,.35,.32
624|hektor|Trojans and centaurs|208,95,92|.53||r_kleopatra|.4,.34,.3
3548|eurybates|Trojans and centaurs|33,32,30||asteroid||.38,.37,.37
11351|leucus|Trojans and centaurs|30,20,13||asteroid||.42,.34,.3
15094|polymele|Trojans and centaurs|13.5,12,5||asteroid||.42,.37,.34
21900|orus|Trojans and centaurs|30,26,24||asteroid||.42,.34,.3
1P|halley|Comets|7.6,4.1,4.1|||r_halley|.3,.28,.26
2P|encke|Comets|3,2.3,2.2|||r_mathilde|.3,.28,.26
9P|tempel1|Comets|3.8,2.9,2.5|||r_bacchus|.34,.31,.29
19P|borrelly|Comets|4,1.6,1.6|||r_toutatis|.3,.28,.26
67P|67p|Comets|2.4,1.6,1.3|6.66e-7|67p|r_67p|
81P|wild2|Comets|2.75,2,1.65|||r_steins|.33,.3,.28
103P|hartley2|Comets|1.15,.4,.4|||r_bacchus|.33,.3,.28
1995 O1|halebopp|Comets|37,30,28|||r_mathilde|.34,.31,.29
29P|schwassmann1|Comets|30,30,28||asteroid||.5,.4,.34
1I|oumuamua|Visitors from other stars|.115,.11,.019|||r_kamooalewa|.5,.34,.26
2I|borisov|Visitors from other stars|.25,.22,.2|||r_bennu|.4,.36,.33
3I|atlas3i|Visitors from other stars|.5,.45,.4|||r_bennu|.46,.38,.33'''
DN={'52':'Europa (asteroid)','153591':'2001 SN263','66391':'Moshup','67P':'Churyumov-Gerasimenko','1995 O1':'Hale-Bopp','1P':'Halley','2P':'Encke','9P':'Tempel 1','19P':'Borrelly','81P':'Wild 2','103P':'Hartley 2','29P':'Schwassmann-Wachmann 1','1I':"'Oumuamua",'2I':'Borisov','3I':'ATLAS','229762':"G!kun||'homdima",'16':'Psyche','469219':"Kamo'oalewa"}
X={'Eunomia':'One of the biggest stony asteroids, and the leader of a large family of fragments.','Iris':'One of the brightest asteroids in our sky, with a crater near its south pole nearly as wide as the asteroid is thick.','Nysa':'Unusually bright: it may be a piece of the mantle of a broken small world.','Eugenia':'In 1998 it became the second asteroid found with a moon, and the first seen from the ground. It has two.','Europa (asteroid)':'A large dark asteroid that shares its name with a more famous moon of Jupiter.','Sylvia':'A dark, spinning loaf of rubble with two moons named for the founders of Rome.','Elektra':'The first asteroid found to have three moons.','Interamnia':'The fifth largest body in the main belt, and one of the least known.','Geographos':'A splinter more than twice as long as it is wide, named for the National Geographic Society.','Bacchus':'A small bowling pin of rock whose path crosses ours.','Castalia':'The first asteroid ever seen as a shape, by radar, in 1989: two lumps in contact.','Golevka':'An angular chip about half a kilometer wide. Radar showed that sunlight alone is slowly changing its path.','Moshup':'A spinning top with a moon, Squannit. Loose rubble on its equator is almost weightless.','Torifune':'A small asteroid made of two lumps touching. Hayabusa2 flew past it on July 5, 2026, and sent back the first close pictures.','2001 SN263':'A near-Earth asteroid with two moons.','Duende':'In February 2013 it passed 27,700 kilometers above Earth. The same day, by coincidence, a different rock blew up over Chelyabinsk in Russia.','Salacia':'A large, dark, unexplored world in the Kuiper Belt with a moon called Actaea.','Albion':'The first Kuiper Belt object found after Pluto and Charon, in 1992. It proved that Pluto was not alone.','Varuna':'A large, fast-spinning world stretched out of round by its own turning.','Ixion':'A large reddish world that goes around the Sun twice while Neptune goes around three times, as Pluto does.','Varda':'A distant world with a large moon, Ilmare, named from the stories of Tolkien.',"G!kun||'homdima":'A dark, lightweight world with a moon. It may have empty space inside. Its name comes from the Juhoansi people of Namibia.','Pholus':'One of the reddest things known, coated in organic tar.','Achilles':'The first of the Trojan asteroids to be found, in 1906.','Hektor':'The largest Trojan: two bodies leaning on each other, with a small moon.','Leucus':'A very slow spinner: one turn takes about 19 days. Lucy is due there in April 2028.','Polymele':'A small, flat Trojan with a tiny moon. Lucy is due there in September 2027.','Orus':'A Trojan about 60 kilometers wide. Lucy is due there in November 2028.','Schwassmann-Wachmann 1':'A restless comet on a nearly round path beyond Jupiter that flares up, without warning, several times a year.'}
byid={}
for l in W.split('\n'):
    pd,id,g,r,gm,tx,mesh,col=(l.split('|')+['']*8)[:8]; 
    if tx=='asteroid' and not mesh: pass
    if mesh=='asteroid': tx,mesh='asteroid',''
    c0=pd if pd in SI else next((k for k in SI if k.replace('C/','')==pd or k.startswith(pd+'/')),None)
    if c0 is None: print('missing',pd); continue
    d=seen[c0]; n=DN.get(pd) or d['name']; i=prof(n if pd!='16' else 'Psyche'); 
    if n in X: i['about']=X[n]
    if d['first_obs'] and 'by' not in i: i['first']=d['first_obs'][:4]
    i.setdefault('kind',{'Kuiper Belt and beyond':'Kuiper Belt object','Near-Earth asteroids':'Near-Earth asteroid','Asteroids':'Asteroid','Comets':'Comet','Trojans and centaurs':'Trojan asteroid' if d['class']=='TJN' else 'Centaur','Dwarf planets':'Dwarf planet candidate'}.get(g,'Small world'))
    o=add(id,n,'sun',2 if g==G1 else 5 if d['com'] else 4,g,[float(x) for x in r.split(',')],dict(t='small',i=SI[c0]),gm=float(gm) if gm else None,rot=fl(d['rot_per']) or None,alb=fl(d['albedo']) or None,tex=tx or None,mesh=mesh or None,col=[float(x) for x in col.split(',')] if col else None,i=i); byid[n]=o
    i['des']=d['full_name'].strip() if d['full_name'].strip()!=n else ''
# ---- moons of the smaller worlds
def kep(a,per,e=0,inc=0,om=0,w=0,ml=0,ep=2451545.0,eq=0): return dict(t='kep',a=a,per=per,e=e,inc=inc,om=om,w=w,ma=ml,ep=ep,eq=eq)
DW={}
for x in ssc.load('dwarfplanets'):
    o=x[3].get('EllipticalOrbit')
    if o and x[2].count('/')==1 and 'Pluto' not in x[2]:
        nme=x[1].split(':')[0]; om=o.get('AscendingNode',0); w=o.get('ArgOfPericenter',o.get('LongOfPericenter',om)-om); ma=o.get('MeanAnomaly',o.get('MeanLongitude',om+w)-om-w); DW[nme]=(x[2].split('/')[1],kep(o['SemiMajorAxis'],o['Period'],o.get('Eccentricity',0),o.get('Inclination',0),om,w,ma,o.get('Epoch',2451545.),1 if 'EquatorJ2000' in x[3].get('OrbitFrame',{}) else 0),x[3].get('SemiAxes') or [x[3].get('Radius',50)]*3,x[3].get('Color'))
ab={"Hi'iaka":'The larger of the two icy moons of Haumea, thrown off in the same ancient crash that set it spinning.','Namaka':"The smaller inner moon of Haumea, tugged into odd loops by its big sister Hi'iaka.",'Weywot':'The moon of Quaoar. Its pull may be part of why the rings here have not become a moon.','Dysnomia':'The dark moon of bright Eris, named for the spirit of lawlessness. By measuring its path, astronomers weighed Eris.','Vanth':'Nearly half as wide as Orcus itself, and named for the Etruscan guide of the dead.','Xiangliu':'The moon of Gonggong, named for the nine-headed snake that served him.','S 2015 (136472) 1':'Makemake is one of the brightest worlds out here, and its moon is as dark as charcoal.'}
NM={'S 2015 (136472) 1':'MK2'}
for n,(p,o,r,c) in DW.items():
    pp=next((b for b in B if b['n']==p and b['k']==2),None)
    if pp and n in ab: add('d'+key(n),NM.get(n,n),pp['id'],3,'Moons of small worlds',sorted(map(float,r),reverse=True),o,per=o['per'],tex='icy' if n in("Hi'iaka",'Namaka','Vanth') else 'asteroid',col=c if isinstance(c,list) else None,sync=1,i=dict(kind=f'Moon of {p}',about=ab[n],made='Water ice' if n in("Hi'iaka",'Namaka') else 'Ice and dark rock'))
for id,n,p,r,a,per,mesh,tx,ab_ in [('dactyl','Dactyl','ida',[.8,.7,.6],90,1.54,'','asteroid',''),('dimorphos','Dimorphos','didymos',[.088,.087,.058],1.15,.4736,'r_dimorphos','dimorphos',''),('selam','Selam','dinkinesh',[.24,.115,.11],3.1,2.19,'r_selam','','Two small bodies touching: the first contact binary ever found circling an asteroid. Nobody expected it until Lucy flew by in 2023.'),('squannit','Squannit','moshup',[.295,.225,.172],2.54,.7264,'r_squannit','','The moon of Moshup, a third as wide as its partner.'),('sn263b','2001 SN263 Beta','sn263',[.39,.4,.36],16.6,6.225,'r_153591beta','','The larger of the two moons of 2001 SN263.'),('sn263g','2001 SN263 Gamma','sn263',[.23,.23,.18],3.8,.686,'r_153591gamma','','The smaller, closer moon of 2001 SN263.'),('alexhelios','Alexhelios','kleopatra',[4.5,4.4,4.2],655,2.7,'','asteroid','The outer moon of Kleopatra, named for a son of Cleopatra and Mark Antony.'),('cleoselene','Cleoselene','kleopatra',[3.5,3.4,3.3],499,1.8,'','asteroid','The inner moon of Kleopatra, named for a daughter of Cleopatra and Mark Antony.'),('romulus','Romulus','sylvia',[5.4,5.2,5],1357,3.65,'','asteroid','The larger moon of Sylvia. With Remus, it made this the first asteroid known to have two moons.'),('remus','Remus','sylvia',[3.5,3.4,3.3],706,1.37,'','asteroid','The smaller, closer moon of Sylvia.'),('menoetius','Menoetius','patroclus',[58.5,54,45],688,4.283,'','asteroid','It is nearly as big as Patroclus itself. The two go around each other like dancers holding hands.'),('petitprince','Petit-Prince','eugenia',[4,3.8,3.5],1164,4.766,'','asteroid','Named for the Little Prince, who lived on an asteroid, and for the young son of the Empress Eugénie.'),('actaea','Actaea','salacia',[143,143,143],5619,5.4938,'','asteroid','The moon of Salacia, about a third as wide.'),('ilmare','Ilmarë','varda',[163,163,160],4809,5.7506,'','asteroid','The moon of Varda, named for her handmaid in the stories of Tolkien.')]:
    i=prof(n); i.setdefault('about',ab_); pp=next(b for b in B if b['id']==p); i.setdefault('kind',f'Moon of {pp["n"]}'); i.setdefault('made','The same material as '+pp['n']); add(id,n,p,3,'Moons of small worlds',r,kep(a,per,0,8,40,0,int(hashlib.md5(n.encode()).hexdigest()[:2],16)),per=per,tex=tx or None,mesh=mesh or None,col=pp.get('col'),sync=1,i=i)
# ---- spacecraft
C=json.load(open(S+'jpl/craft.json')); out=bytearray(); CI={}
ST=json.load(open(S+'jpl/smalltracks.json'))
for id,r in ST.items():
    R=np.array(r); CI[id]=(len(out)//56,len(R)); out+=R.astype('<f8').tobytes()
    b=next(x for x in B if x['id']==id); b['o']=dict(t='vec',s=CI[id][0],l=CI[id][1],c='sun',end='kep',small=b['o']['i'])
MSH={'Voyager 1':'voyager','Voyager 2':'voyager','Pioneer 10':'pioneer','Pioneer 11':'pioneer','New Horizons':'probe','Parker Solar Probe':'parker','Lucy':'lucy','Europa Clipper':'bigwing','JUICE':'bigwing','Psyche':'bigwing','Juno':'juno','STEREO-A':'stereo','OSIRIS-APEX':'osiris','Tesla Roadster':'roadster','James Webb':'jwst','Roman':'roman','Wind':'wind','DSCOVR':'dscovr','Kepler':'kepler','Spitzer':'spitzer','Cassini':'cassini','Galileo':'galileo','Dawn':'dawn','Rosetta':'rosetta','MESSENGER':'messenger','Mars Reconnaissance Orbiter':'mro','MAVEN':'maven','Mars Odyssey':'odyssey','Lunar Reconnaissance Orbiter':'lro','CAPSTONE':'cubesat','Chandra':'chandra','TESS':'tess','Euclid':'scope','Gaia':'scope'}
T1='Space telescopes and Sun watchers'; T2='Space probes'; T3='Orbiters at other worlds'; T4='Missions of the past'
PAST={'Cassini','Galileo','Rosetta','MESSENGER','Ulysses','Kepler','Spitzer','Dawn','Gaia'}; L12={'James Webb','SOHO','Euclid','Roman','ACE','Wind','DSCOVR','Aditya-L1','IMAP','Carruthers','SWFO-L1'}; GONE={'Cassini':0,'Galileo':0,'Rosetta':0,'MESSENGER':0}
cen={'500@10':'sun','500@399':'earth','500@499':'mars','500@599':'jupiter','500@301':'moon','500@199':'mercury'}
for n,r in json.load(open(S+'jpl/flybys.json')): # the close passes, in finer steps
    a,b=r[0][0],r[-1][0]; C[n]['rows']=[x for x in C[n]['rows'] if x[0]<a-.01]+r+[x for x in C[n]['rows'] if x[0]>b+.01]
for n,c in C.items():
    R=np.array(c['rows']); 
    if c.get('osc'): # these came as orbits: turn the last one back into a place and a speed
        R=R[-1:]; rr,vv=moontab.state(R,{'599':126686531.9,'499':42828.375,'301':4902.8,'399':398600.436,'199':22031.868}[c['center'][-3:]]); R=np.concatenate([R[:,:1],rr,vv],1)
    if n=='BepiColombo': R=R[R[:,0]<2461366.0]
    if n=='Hera': R=R[R[:,0]<2461373.0]
    CI[n]=(len(out)//56,len(R)); out+=R.astype('<f8').tobytes()
open(A+'craft.bin','wb').write(out); print('craft MB',len(out)/1e6)
for n,c in C.items():
    if n=='BepiColombo at Mercury': continue
    al={'Juno':'Juno (spacecraft)','Psyche':'Psyche (spacecraft)'}.get(n,n); i=prof(al,al); sp=float(i.pop('span',5)); s,l=CI[n]; o=dict(t='vec',s=s,l=l,c=cen[c['center']],end='osc' if c.get('osc') else 'gone' if n in GONE else 'halo' if n in L12 else 'kep')
    if n=='BepiColombo': s2,_=CI['BepiColombo at Mercury']; o.update(then=s2,tc='mercury')
    if n=='Hera': o.update(hover='didymos',hd=22)
    if n in('Cassini','Galileo','Dawn','Rosetta','MESSENGER'): o['near']={'Cassini':'saturn','Galileo':'jupiter','Dawn':'ceres','Rosetta':'67p','MESSENGER':'mercury'}[n]
    HV={'MESSENGER':[['mercury',4093.5,5599,3900]],'Dawn':[['vesta',4214,4631,900],['ceres',5543,99999,2400]],'Rosetta':[['67p',5331,6117,18]]}
    if n in HV: o['hov']=HV[n]
    add('c'+key(n),n if n not in('Juno','Psyche') else n+' (spacecraft)',cen[c['center']],6,T4 if n in PAST else T3 if c.get('osc') else T1 if n in L12 or n=='STEREO-A' else T2,[sp/2000]*3,o,mesh=MSH.get(n,'probe'),i=i)
# ---- satellites of Earth
cat={}
for r in csv.DictReader(open(S+'jpl/satcat.csv')): cat[int(r['NORAD_CAT_ID'])]=r
desc={}
try:
    for k,v in json.load(open(S+'git_stellarium/plugins/Satellites/resources/satellites.json'))['satellites'].items():
        if v.get('description') and len(v['description'])>40: desc[int(k)]=re.sub('<.*?>','',v['description']).strip()
except Exception as e: print('sat desc',e)
L=[l.rstrip() for l in open(S+'jpl/a2')]; sats=[]; skip={'ISS','CSS','HST'}
SPC={25544:('iss','ISS','International Space Station','iss'),48274:('tiangong','Tiangong','Tiangong Space Station','tiangong'),20580:('hubble','Hubble','Hubble Space Telescope','hubble')}
def tle(a,b):
    y=int(a[18:20]); y+=2000 if y<57 else 1900; d=float(a[20:32]); ep=2451544.5+365*(y-2000)+math.ceil((y-2000)/4)+d-1
    return [round(ep,8),float(b[8:16]),float(b[17:25]),float('.'+b[26:33].strip()),float(b[34:42]),float(b[43:51]),float(b[52:63]),float(a[33:43])]
for j in range(0,len(L)-2,3):
    n,a,b=L[j].strip(),L[j+1],L[j+2]; num=int(a[2:7]) if a[2:7].strip().isdigit() else 0; e=tle(a,b); c=cat.get(num,{})
    if num in SPC: id,pk,full,me=SPC[num]; i=prof(pk); sp=float(i.pop('span')); add(id,full,'earth',7,'Space stations and Hubble',[sp/2000]*3,dict(t='tle',e=e,num=num),mesh=me,i=i); continue
    if e[6]<.05 or n.startswith(('ISS (','CSS (')): continue
    sats.append('|'.join([str(num),n]+[repr(x) for x in e]+[c.get('OWNER',''),c.get('LAUNCH_DATE',''),c.get('OBJECT_TYPE',''),desc.get(num,'').replace('|','/').replace('\n',' ')]))
open(A+'sats.txt','w').write('\n'.join(sats)); print('satellites',len(sats),'described',sum(1 for s in sats if not s.endswith('|')))
json.dump(B,open(A+'bodies.json','w'),default=float,ensure_ascii=False,separators=(',',':')); print('bodies',len(B),'moons',nm,'unused',set(PR)-used)
# ---- named places
NB=dict(Moon=260,Mars=200,Venus=140,Mercury=120,Titan=90,Io=90,Ganymede=80,Callisto=70,Ceres=60,Rhea=50,Europa=70,Vesta=50,Dione=50,Enceladus=50,Pluto=73,Iapetus=45,Triton=45,Tethys=40,Mimas=35); F=[]; cnt={}; name2id={b['n']:b['id'] for b in B}
rw=[]
for l in open(S+'git_stellarium/data/nomenclature.fab'):
    if l[0]=='#' or l.count('\t')<6: continue
    c=l.split('\t'); nme=re.search(r'_\("(.*?)"',c[2])[1]; org=re.search(r'_\("(.*?)"',c[7]) if len(c)>7 else None; rw.append((c[0],nme,c[3],float(c[4]),float(c[5]),float(c[6]),(org[1] if org else '')))
rw.sort(key=lambda r:-r[5]); MUST={'Tycho','Copernicus','Kepler','Plato','Aristarchus','Clavius','Olympus Mons','Gale','Jezero','Elysium Mons','Occator','Kwan','Herschel','Loki Patera','Pele','Sputnik Planitia','Ligeia Mare','Kraken Mare','Inktomi','Creusa','Pwyll','Caloris Planitia','Shackleton','Hili','Ahuna Mons','Rheasilvia','Ithaca Chasma','Odysseus'}
TY=dict(AA='crater',MO='mountain',PL='plain',ME='sea',MA='sea',CM='canyon',RE='region',VA='valley',PE='volcano',ER='volcano',LG='ringed basin',LC='lake',RU='cliff',DO='ridges',FO='trough',LI='line',TE='highland',SI='bay',OC='ocean',PU='plume',FA='bright spot',MC='dark spot',SU='grooves',VS='plain',CR='corona',LA='labyrinth',CA='crater chain',PR='cape',PA='low plain',CH='chaos',FL='lava flow',TA='rough land',UN='dunes',IN='island')
for b,nme,ty,la,lo,sz,org in rw:
    if b not in name2id or ty in('SF','AL','LF','XX'): continue
    k=cnt.get(b,0)
    if (k>=NB.get(b,40) or ty=='AA' and k>=NB.get(b,40)*.8) and nme not in MUST: continue
    cnt[b]=k+1; F.append('|'.join([name2id[b],nme,f'{la:.2f}',f'{(lo+180)%360-180:.2f}',f'{sz:.0f}',TY.get(ty,''),org.replace('|','/')]))
F+=[l for l in open('places.txt').read().strip().split('\n') if l]; open(A+'places.txt','w').write('\n'.join(F)); print('places',len(F))
# ---- stars, in ecliptic coordinates
ob=math.radians(23.4392911)
def ec(ra,de): x,y,z=math.cos(ra)*math.cos(de),math.sin(ra)*math.cos(de),math.sin(de); return x,math.cos(ob)*y+math.sin(ob)*z,-math.sin(ob)*y+math.cos(ob)*z
st=[];nmst=[]
for r in csv.DictReader(open(glob.glob(S+'astronexus*.csv')[0])):
    mg=float(r['mag']); 
    if r['proper']=='Sol' or mg>7.6: continue
    v=ec(math.radians(float(r['ra'])*15),math.radians(float(r['dec']))); ci=float(r['ci'] or .6); st.append((mg,v,ci))
    if r['proper'] and mg<3.2: nmst.append(f"{r['proper']}|{v[0]:.5f}|{v[1]:.5f}|{v[2]:.5f}|{mg}|{float(r['dist'])*3.26156:.0f}")
st.sort(); b=struct.pack('<i',len(st))
for mg,v,ci in st: b+=struct.pack('<3hbB',*[round(x*32000) for x in v],max(-127,min(127,round(mg*12))),max(0,min(255,round((ci+.4)*100))))
open(A+'stars.bin','wb').write(b); open(A+'starnames.txt','w').write('\n'.join(nmst)); print('stars',len(st),len(nmst))
CN=dict(x.split(':') for x in "And:Andromeda Ant:Antlia Aps:Apus Aqr:Aquarius Aql:Aquila Ara:Ara Ari:Aries Aur:Auriga Boo:Boötes Cae:Caelum Cam:Camelopardalis Cnc:Cancer CVn:Canes_Venatici CMa:Canis_Major CMi:Canis_Minor Cap:Capricornus Car:Carina Cas:Cassiopeia Cen:Centaurus Cep:Cepheus Cet:Cetus Cha:Chamaeleon Cir:Circinus Col:Columba Com:Coma_Berenices CrA:Corona_Australis CrB:Corona_Borealis Crv:Corvus Crt:Crater Cru:Southern_Cross Cyg:Cygnus Del:Delphinus Dor:Dorado Dra:Draco Equ:Equuleus Eri:Eridanus For:Fornax Gem:Gemini Gru:Grus Her:Hercules Hor:Horologium Hya:Hydra Hyi:Hydrus Ind:Indus Lac:Lacerta Leo:Leo LMi:Leo_Minor Lep:Lepus Lib:Libra Lup:Lupus Lyn:Lynx Lyr:Lyra Men:Mensa Mic:Microscopium Mon:Monoceros Mus:Musca Nor:Norma Oct:Octans Oph:Ophiuchus Ori:Orion Pav:Pavo Peg:Pegasus Per:Perseus Phe:Phoenix Pic:Pictor Psc:Pisces PsA:Piscis_Austrinus Pup:Puppis Pyx:Pyxis Ret:Reticulum Sge:Sagitta Sgr:Sagittarius Sco:Scorpius Scl:Sculptor Sct:Scutum Ser:Serpens Sex:Sextans Tau:Taurus Tel:Telescopium Tri:Triangulum TrA:Triangulum_Australe Tuc:Tucana UMa:Ursa_Major UMi:Ursa_Minor Vel:Vela Vir:Virgo Vol:Volans Vul:Vulpecula".split())
lines=[]
for f in json.load(open(glob.glob(S+'ofrohn*lines.json')[0]))['features']:
    seg=[];c=np.zeros(3)
    for pl in f['geometry']['coordinates']:
        v=[ec(math.radians(x),math.radians(y)) for x,y in pl]; c+=np.sum(v,0); seg+=[(v[i],v[i+1]) for i in range(len(v)-1)]
    c/=np.linalg.norm(c); lines.append(CN.get(f['id'],f['id']).replace('_',' ')+'|'+','.join(f'{x:.4f}' for x in c)+'|'+','.join(f'{x:.4f}' for a,b_ in seg for x in(*a,*b_)))
open(A+'constellations.txt','w').write('\n'.join(lines)); os.system('du -sh '+A+'; ls -la '+A)
