"""Tables of slowly changing orbits for the 19 best-known moons, from the published theories (Lainey L1.2, MarsSat, TASS 1.7, GUST86)."""
import subprocess,numpy as np,struct
AU=149597870.7; DAY=86400.
GM=dict(Mars=42828.37,Jupiter=126686534.,Saturn=37931206.,Uranus=5793951.)
L=[('Phobos','m',0,'Mars'),('Deimos','m',1,'Mars'),('Io','j',0,'Jupiter'),('Europa','j',1,'Jupiter'),('Ganymede','j',2,'Jupiter'),('Callisto','j',3,'Jupiter'),('Mimas','s',0,'Saturn'),('Enceladus','s',1,'Saturn'),('Tethys','s',2,'Saturn'),('Dione','s',3,'Saturn'),('Rhea','s',4,'Saturn'),('Titan','s',5,'Saturn'),('Iapetus','s',6,'Saturn'),('Hyperion','s',7,'Saturn'),('Miranda','u',0,'Uranus'),('Ariel','u',1,'Uranus'),('Umbriel','u',2,'Uranus'),('Titania','u',3,'Uranus'),('Oberon','u',4,'Uranus')]
def state(t,b,jd):
    r=subprocess.run(['/home/claude/solar/work/dump'],input='\n'.join(f'{t} {b} {x:.9f}' for x in jd),capture_output=True,text=True).stdout
    a=np.array([[float(q) for q in l.split()] for l in r.strip().split('\n')]); return a[:,:3]*AU,a[:,3:]*AU/DAY
def elems(r,v,mu):
    R=np.linalg.norm(r,axis=1); h=np.cross(r,v); H=np.linalg.norm(h,axis=1)[:,None]; w=h/H; a=1/(2/R-(v*v).sum(1)/mu); e=np.cross(v,h)/mu-r/R[:,None]
    q=w[:,0]/(1+w[:,2]); p=-w[:,1]/(1+w[:,2]) # tan(i/2) sin/cos of node
    s=1+p*p+q*q; f=np.stack([(1-q*q*-1*-1+0*q if False else (1+p*p-q*q)),2*p*q,-2*q],1)/s[:,None]; g=np.stack([2*p*q,(1-p*p+q*q),2*p],1)/s[:,None]
    # f,g: equinoctial basis; p=tan(i/2)cosO, q=tan(i/2)sinO
    k=(e*f).sum(1); hh=(e*g).sum(1); X=(r*f).sum(1); Y=(r*g).sum(1); b=1/(1+np.sqrt(np.clip(1-hh*hh-k*k,0,1)))
    c=np.sqrt(np.clip(1-hh*hh-k*k,1e-12,1)); cF=k+((1-k*k*b)*X-hh*k*b*Y)/(a*c); sF=hh+((1-hh*hh*b)*Y-hh*k*b*X)/(a*c); F=np.arctan2(sF,cF); lam=F+hh*cF-k*sF; return a,hh,k,p,q,lam
def pos(a,hh,k,p,q,lam):
    F=lam.copy(); 
    for _ in range(12): F-=(F+hh*np.cos(F)-k*np.sin(F)-lam)/(1-hh*np.sin(F)-k*np.cos(F))
    b=1/(1+np.sqrt(1-hh*hh-k*k)); X=a*((1-hh*hh*b)*np.cos(F)+hh*k*b*np.sin(F)-k); Y=a*((1-k*k*b)*np.sin(F)+hh*k*b*np.cos(F)-hh); s=1+p*p+q*q
    f=np.stack([1+p*p-q*q,2*p*q,-2*q],1)/s[:,None]; g=np.stack([2*p*q,1-p*p+q*q,2*p],1)/s[:,None]; return X[:,None]*f+Y[:,None]*g
J0,J1,ST=2447892.5,2473459.5,8.
def build(path):
    out=open(path,'wb'); n=int((J1-J0)/ST)+1; T=J0+ST*np.arange(n); out.write(struct.pack('<iidd',len(L),n,J0,ST)); worst=[]
    for name,t,b,pl in L:
        r,v=state(t,b,T); E=elems(r,v,GM[pl]); a=np.median(E[0]); 
        # mean rate: refine from ever longer spans
        r2,v2=state(t,b,J0+np.array([0,.01,.02,.05,.1,.2,.5,1,2,4,8])); l2=elems(r2,v2,GM[pl])[5]; rate=np.sqrt(GM[pl]/a**3)*DAY; d=np.array([0,.01,.02,.05,.1,.2,.5,1,2,4,8]); phi=l2[0]
        for i in range(1,len(d)): m=np.round((l2[0]+rate*d[i]-l2[i])/(2*np.pi)); rate=(l2[i]+2*np.pi*m-l2[0])/d[i]
        lam=E[5].copy(); D=T-J0; i=1
        while i<n: m=np.round((lam[0]+rate*D[i]-E[5][i])/(2*np.pi)); rate=(E[5][i]+2*np.pi*m-lam[0])/D[i]; i=max(i+1,int(i*1.5))
        res=E[5]-(lam[0]+rate*D); res=np.unwrap(res); rate+=np.polyfit(D,res,1)[0]; res=np.unwrap(E[5]-(lam[0]+rate*D)); res-=2*np.pi*np.round(res.mean()/(2*np.pi))
        tab=np.stack([E[0]/a,E[1],E[2],E[3],E[4],res],1).astype('<f4'); nm=name.encode().ljust(16,b'\0'); out.write(nm+struct.pack('<ddd',a,lam[0],rate)+tab.tobytes())
        q=np.random.RandomState(1).uniform(J0,J1-ST,400); x=(q-J0)/ST; i=x.astype(int); fr=(x-i)[:,None]; w=tab[i]*(1-fr)+tab[i+1]*fr; P=pos(w[:,0]*a,w[:,1],w[:,2],w[:,3],w[:,4],lam[0]+rate*(q-J0)+w[:,5]); tr=state(t,b,q)[0]; er=np.linalg.norm(P-tr,axis=1); print(f'{name:10s} a={a:12.0f} km  worst {er.max():8.0f} km  typical {np.median(er):7.0f} km  period {2*np.pi/rate:.6f} d')
if __name__=='__main__': build('/home/claude/solar/work/moons.bin')
