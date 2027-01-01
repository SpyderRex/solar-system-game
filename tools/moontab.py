"""Moon orbit tables from Horizons (moons.json): slowly changing orbits at 50-day steps, 1990 to 2060, for every known moon.
Close-in moons use 'geometric' elements (Renner & Sicardy 2006), which leave out the wobble an oblate planet gives the plain ones."""
import json,re,struct,sys,numpy as np
from moons import elems,pos
DAY=86400.; RD=np.pi/180
P={3:(6378.14,0,0,(0,90)),4:(3396.19,1.9566e-3,-1.54e-5,(317.68,52.89)),5:(71492,1.46965e-2,-5.866e-4,(268.057,64.495)),6:(60330,1.62907e-2,-9.358e-4,(40.583,83.538)),7:(25559,3.5107e-3,-3.42e-5,(77.311,15.175)),8:(25225,3.408e-3,-3.34e-5,(299.36,43.46)),9:(1188,0,0,(132.99,-6.16))}
def ecl(ra,de):
    x=np.array([np.cos(ra*RD)*np.cos(de*RD),np.sin(ra*RD)*np.cos(de*RD),np.sin(de*RD)]); o=23.4392911*RD
    return np.array([x[0],np.cos(o)*x[1]+np.sin(o)*x[2],-np.sin(o)*x[1]+np.cos(o)*x[2]])
def basis(p):
    z=ecl(*P[p][3]); x=np.cross([0,0,1.],z); x/=np.linalg.norm(x); return np.stack([x,np.cross(z,x),z])
def state(R,mu):
    e,i,om,w,ma,a=R[:,1],R[:,3]*RD,R[:,4]*RD,R[:,5]*RD,R[:,8]*RD,R[:,10]; E=ma.copy()
    for _ in range(60): E-=(E-e*np.sin(E)-ma)/(1-e*np.cos(E))*(.8)
    c,s=np.cos(E),np.sin(E); b=np.sqrt(1-e*e); n=np.sqrt(mu/a**3); q=n/(1-e*c); X,Y,U,V=a*(c-e),a*b*s,-a*s*q,a*b*c*q
    Px=np.stack([np.cos(w)*np.cos(om)-np.sin(w)*np.cos(i)*np.sin(om),np.cos(w)*np.sin(om)+np.sin(w)*np.cos(i)*np.cos(om),np.sin(w)*np.sin(i)],1)
    Qx=np.stack([-np.sin(w)*np.cos(om)-np.cos(w)*np.cos(i)*np.sin(om),-np.sin(w)*np.sin(om)+np.cos(w)*np.cos(i)*np.cos(om),np.cos(w)*np.sin(i)],1)
    return X[:,None]*Px+Y[:,None]*Qx,U[:,None]*Px+V[:,None]*Qx
def geom(r,v,mu,p):
    Re,J2,J4,_=P[p]; B=basis(p); r=r@B.T; v=v@B.T; x,y,z=r.T; u,w,zd=v.T; R=np.hypot(x,y); L=np.arctan2(y,x); Rd=(x*u+y*w)/R; Ld=(x*w-y*u)/R**2
    a=R.copy(); e=i=rc=Lc=zc=rdc=Ldc=zdc=np.zeros(len(R))
    for _ in range(40):
        g=mu/a**3; A=J2*(Re/a)**2; C=J4*(Re/a)**4
        n2=g*(1+1.5*A-15/8*C); k2=g*(1-1.5*A+45/8*C); nu2=g*(1+4.5*A-75/8*C); et2=g*(1-2*A+75/8*C); ch2=g*(1+7.5*A-175/8*C); n,ka,nu=np.sqrt(n2),np.sqrt(k2),np.sqrt(nu2); a1=(2*nu+ka)/3; a2=2*nu-ka; al2=a1*a2
        an=(R-rc)/(1-(Ld-Ldc-n)/(2*n)); e=np.sqrt(((Ld-Ldc-n)/(2*n))**2+((Rd-rdc)/(an*ka))**2); i=np.sqrt(((z-zc)/an)**2+((zd-zdc)/(an*nu))**2)
        lam=L-Lc-2*n/ka*(Rd-rdc)/(an*ka); M=np.arctan2(Rd-rdc,an*ka*(1-(R-rc)/an)); W=np.arctan2(nu*(z-zc),zd-zdc) # M=lam-varpi, W=lam-Omega
        rc=an*e*e*(1.5*et2/k2-1-.5*et2/k2*np.cos(2*M))+an*i*i*(.75*ch2/k2-1+.25*ch2/al2*np.cos(2*W))
        Lc=e*e*(.75+.5*et2/k2)*n/ka*np.sin(2*M)-i*i*.25*ch2/al2*n/nu*np.sin(2*W)
        zc=an*i*e*(.5*ch2/(ka*a1)*np.sin(2*W-(W-M)-0*W)*0)
        rdc=an*e*e*et2/ka*np.sin(2*M)-an*i*i*.5*ch2/al2*nu*np.sin(2*W)
        Ldc=e*e*n*(3.5-3*et2/k2-k2/(2*n2)+(1.5+et2/k2)*np.cos(2*M))+i*i*n*(2-k2/(2*n2)-1.5*ch2/k2-.5*ch2/al2*np.cos(2*W)); a=an
    Om=lam-W; vp=lam-M # back to directions in the ecliptic
    nrm=np.stack([np.sin(i)*np.sin(Om),-np.sin(i)*np.cos(Om),np.cos(i)],1)
    def d(t,inc,O): q=t-O; return np.stack([np.cos(O)*np.cos(q)-np.sin(O)*np.sin(q)*np.cos(inc),np.sin(O)*np.cos(q)+np.cos(O)*np.sin(q)*np.cos(inc),np.sin(q)*np.sin(inc)],1)
    nE=nrm@B; eE=(d(vp,i,Om)*e[:,None])@B; lE=d(lam,i,Om)@B
    q=nE[:,0]/(1+nE[:,2]); pp=-nE[:,1]/(1+nE[:,2]); s=1+pp*pp+q*q
    # the axes used by moons.pos
    f=np.stack([1+pp*pp-q*q,2*pp*q,-2*q],1)/s[:,None]; gg=np.stack([2*pp*q,1-pp*pp+q*q,2*pp],1)/s[:,None]
    return a,(eE*gg).sum(1),(eE*f).sum(1),pp,q,np.arctan2((lE*gg).sum(1),(lE*f).sum(1)),n
def cubic(t,i,f):
    n=len(t); g=lambda j:t[np.clip(j,0,n-1)]; a,b,c,d=g(i-1),g(i),g(i+1),g(i+2); return b+.5*f*(c-a+f*(2*a-5*b+4*c-d+f*(3*(b-c)+d-a)))
def build(M,path,only=None):
    out=open(path,'wb'); T0,ST=2447892.5,50.; N=512; out.write(struct.pack('<iidd',0,N,T0,ST)); idx={}; c=0; bad=[]
    for k,m in M.items():
        if only and k not in only: continue
        R=np.array(m['rows']); mu=float(re.search(r'Keplerian GM\s*:\s*([\d.E+-]+)',m['head'])[1]); p=m['planet']; per=R[0][12]/DAY
        r,v=state(R,mu); w=np.cross(r,v); w=w/np.linalg.norm(w,axis=1)[:,None]; ge=p in(4,5,6,7,8) and per<20 and R[:,1].max()<.08 and (w@basis(p)[2]).min()>.985
        El=(lambda r,v:geom(r,v,mu,p)) if ge else (lambda r,v:elems(r,v,mu)+(np.sqrt(mu/elems(r,v,mu)[0]**3),))
        E=El(r,v); T=R[:,0]; a=np.median(E[0]); rate=np.median(E[6])*DAY; lam=E[5]; 
        if m.get('fast'):
            F=np.array(m['fast']); rf,vf=state(F,mu); l=El(rf,vf)[5]; t=F[:,0]; x=np.unwrap(l-rate*(t-t[0])); rate+=np.polyfit(t-t[0],x,1)[0]; j=np.searchsorted(T,t[0]); 
        # walk outward so the turns never slip
        D=T-T[0]; j=len(T)//2; res=np.zeros(len(T)); sm=rate
        for sgn in(1,-1):
            pr=0.;rt=rate; q=j
            while 0<=q+sgn<len(T):
                g=q+sgn; dt=T[g]-T[q]; d=(lam[g]-lam[q]-rt*dt+np.pi)%(2*np.pi)-np.pi; rt+=d/dt*.5; res[g]=res[q]+(rt-d/dt*.5+d/dt-rate)*dt; q=g
        pf=np.polyfit(D-D[j],res,1); rate+=pf[0]; L0=lam[j]-rate*(T[j]-2451545.0); res=res-pf[0]*(D-D[j]); res-=0
        tab=np.stack([E[0]/a,E[1],E[2],E[3],E[4],res],1); tab=np.stack([np.interp(T0+ST*np.arange(N),T,tab[:,j]) for j in range(6)],1) if len(T)!=N or T[0]!=T0 else tab
        def at(t,tb=tab,st=ST):
            x=(t-T0)/st; i=np.clip(x.astype(int),0,len(tb)-2); w=cubic(tb,i,(x-i)[:,None]); return pos(w[:,0]*a,w[:,1],w[:,2],w[:,3],w[:,4],L0+rate*(t-2451545.0)+w[:,5])
        half=tab[::2]; er=np.linalg.norm(at(T[1:-3:2],half,ST*2)-r[1:-3:2],axis=1) if len(T)==N else np.zeros(1); ef=np.linalg.norm(at(F[:,0])-rf,axis=1) if m.get('fast') else np.zeros(1)
        idx[k]=c; c+=1; out.write(struct.pack('<ddd',a,L0%(2*np.pi),rate)+tab.astype('<f4').tobytes()); m['_a']=a; m['_per']=2*np.pi/rate
        if only or ef.max()>.004*a or np.median(er)>.02*a: bad.append((m['name'],round(a),round(per,2),'geo' if ge else 'osc','hourly max',round(ef.max()),'halved typical',round(np.median(er)),'max',round(er.max())))
    out.seek(0); out.write(struct.pack('<i',c)); return idx,bad
if __name__=='__main__':
    M=json.load(open('/home/claude/solar/jpl/moons.json')); o='401 402 501 502 503 504 505 515 516 601 602 603 605 606 607 608 609 610 615 617 618 635 701 705 706 715 801 802 808 301 901 903 904 905'.split()
    for b in build(M,'/tmp/m.bin',o)[1]: print(*b)
    i,b=build(M,'/home/claude/solar/work/moons2.bin'); print(len(i),'bad',len(b)); [print(*x) for x in b[:40]]
