"""Planet positions around the Sun, 1960 to 2100, straight from JPL Horizons (ecliptic J2000, km)."""
import sys,struct,numpy as np; sys.argv=['x','x','/tmp']; exec(open('jpl.py').read().split("if sys.argv[1]=='moons'")[0])
out=open('/home/claude/solar-system-game/app/src/main/assets/planets.bin','wb')
for n,(c,st) in dict(mercury=('199',2),venus=('299',4),emb=('3',4),mars=('499',5),jupiter=('5',40),saturn=('6',40),uranus=('7',80),neptune=('8',80),pluto=('9',80)).items():
    r,h=table(c,'500@10','1960-01-01','2100-01-01' if c not in('5','6','7','8','9') else '2099-12-01',f'{st} d','VECTORS'); R=np.array(r); print(n,R.shape,R[0,:4],flush=True)
    out.write(n.encode().ljust(8,b'\0')+struct.pack('<idd',len(R),R[0,0],float(st))+R[:,1:4].astype('<f8').tobytes()+R[:,4:7].astype('<f4').tobytes())
