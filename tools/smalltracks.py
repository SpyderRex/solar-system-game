"""Exact paths, 1990 to 2060, for the small worlds you can visit by name."""
import sys,json,re,numpy as np; sys.argv=['x','x','/tmp']; exec(open('jpl.py').read().split("if sys.argv[1]=='moons'")[0])
src=open('assets.py').read(); W=re.search(r"W='''(.*?)'''",src,re.S)[1]; out={}
for l in W.split('\n'):
    pd,id,g=l.split('|')[:3]
    st=100 if g in('Dwarf planets','Kuiper Belt and beyond','Trojans and centaurs') else 30 if g=='Asteroids' else 5
    if pd=='1': st=30
    cmd=f'{pd};' if pd.isdigit() else {'1I':'DES=1I','2I':'DES=2I','3I':'DES=3I'}.get(pd) or f'DES={pd};CAP;NOFRAG'
    r,h=table(cmd,'500@10','1990-01-01','2060-01-01' if pd!='1P' else '2070-01-01',f'{st} d','VECTORS')
    if not r: print('none',pd,h[-300:].replace('\n',' ')); continue
    if pd=='99942':
        a,_=table(cmd,'500@10','2029-02-20','2029-06-10','12 h','VECTORS'); b,_=table(cmd,'500@10','2029-04-11','2029-04-16','20 m','VECTORS'); T={round(x[0],6):x for x in r+a+b}; r=[T[k] for k in sorted(T)]
    out[id]=r; print(id,len(r),flush=True)
json.dump(out,open('/home/claude/solar/jpl/smalltracks.json','w'))
