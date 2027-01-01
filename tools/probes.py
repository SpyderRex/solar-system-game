"""Builds the models nobody publishes (simple, recognizable ones) and packs every mesh at a sensible size."""
import numpy as np,struct,glob,os,sys
from mesh import write
A='/home/claude/solar-system-game/app/src/main/assets/mesh/'; W='/home/claude/solar/work/mesh/'; os.makedirs(A,exist_ok=True)
GOLD=(.85,.6,.2);WHITE=(.85,.86,.88);GRAY=(.5,.52,.55);DARK=(.13,.14,.17);SOLAR=(.07,.1,.3);SOL2=(.1,.14,.38);RED=(.62,.04,.05)
class M:
    def __init__(s): s.P=[];s.N=[];s.C=[]
    def tri(s,a,b,c,col,two=False):
        a,b,c=map(np.array,(a,b,c)); n=np.cross(b-a,c-a); l=np.linalg.norm(n)
        if l<1e-12: return
        n=n/l; s.P+=[a,b,c]; s.N+=[n]*3; s.C+=[col]*3
        if two: s.tri(a,c,b,col)
    def quad(s,a,b,c,d,col,two=False): s.tri(a,b,c,col,two); s.tri(a,c,d,col,two)
    def box(s,c,h,col):
        c=np.array(c,float); h=np.array(h,float)
        for ax in range(3):
            u,v=(ax+1)%3,(ax+2)%3
            for sg in(1,-1):
                q=[]
                for x,y in((-1,-1),(1,-1),(1,1),(-1,1)): p=c.copy(); p[ax]+=sg*h[ax]; p[u]+=x*h[u]; p[v]+=y*h[v]; q.append(p)
                s.quad(*(q if sg>0 else q[::-1]),col)
    def cyl(s,a,b,r0,r1,col,n=14,cap=True):
        a,b=np.array(a,float),np.array(b,float); d=(b-a)/np.linalg.norm(b-a); u=np.cross(d,[0,0,1] if abs(d[2])<.9 else [1,0,0]); u/=np.linalg.norm(u); v=np.cross(d,u); t=np.linspace(0,2*np.pi,n+1); R=[np.cos(x)*u+np.sin(x)*v for x in t]
        for i in range(n):
            s.quad(a+r0*R[i],a+r0*R[i+1],b+r1*R[i+1],b+r1*R[i],col)
            if cap: s.tri(a,a+r0*R[i+1],a+r0*R[i],col); s.tri(b,b+r1*R[i],b+r1*R[i+1],col)
    def dish(s,c,d,r,col=WHITE,dep=.3,n=18):
        c=np.array(c,float); d=np.array(d,float)/np.linalg.norm(d); u=np.cross(d,[0,0,1] if abs(d[2])<.9 else [1,0,0]); u/=np.linalg.norm(u); v=np.cross(d,u)
        f=lambda k,t:c+d*dep*r*(k/3)**2+r*k/3*(np.cos(t)*u+np.sin(t)*v)
        for k in range(3):
            for i in range(n): a,b=2*np.pi*i/n,2*np.pi*(i+1)/n; s.quad(f(k,a),f(k+1,a),f(k+1,b),f(k,b),col,True)
        s.cyl(c,c+d*r*.8,.03*r,.03*r,GRAY,6); s.cyl(c+d*r*.75,c+d*r*.85,.1*r,.06*r,GRAY,8)
    def wing(s,c,ax,ln,wd,n,nrm=(1,0,0),col=SOLAR):
        c=np.array(c,float); ax=np.array(ax,float); w=np.cross(nrm,ax); nrm=np.array(nrm,float); g=ln/n
        for i in range(n):
            o=c+ax*(g*(i+.04)); e=c+ax*(g*(i+.96)); m=4
            for j in range(m):
                y0,y1=-wd/2+wd*j/m+.02*wd/m,-wd/2+wd*(j+1)/m-.02*wd/m; s.quad(o+w*y0+nrm*.02,e+w*y0+nrm*.02,e+w*y1+nrm*.02,o+w*y1+nrm*.02,col if (i+j)%2 else SOL2)
            s.quad(o-w*wd/2,o+w*wd/2,e+w*wd/2,e-w*wd/2,GRAY)
    def save(s,n): P=np.array(s.P); F=np.arange(len(P)).reshape(-1,3); return write(A+n+'.msh',P,np.array(s.N),np.array(s.C),F)
def build():
    m=M(); m.box((0,0,0),(1,1,1.3),GOLD); m.dish((1.0,0,.2),(1,0,0),1.1); m.cyl((0,0,-1.3),(0,0,-1.8),.3,.5,DARK); [m.wing((0,y*1.2,0),(0,y,0),5,2,4) for y in(1,-1)]; m.cyl((0,-1.3,0),(0,1.3,0),.08,.08,GRAY,6); m.box((-.6,.5,1.5),(.25,.25,.3),WHITE); m.cyl((-.2,-.5,1.3),(-.2,-.5,2.2),.25,.25,DARK); m.save('probe')
    m=M(); m.box((0,0,0),(1.3,1.3,2.2),GRAY); m.box((0,0,1),(1.34,1.34,.5),GOLD); m.dish((0,0,2.3),(0,0,1),1.5); [m.wing((0,y*1.6,0),(0,y,0),13.5,4,5) for y in(1,-1)]; m.cyl((0,-1.7,0),(0,1.7,0),.1,.1,GRAY,6); m.cyl((1.3,0,-1),(8,0,-1),.05,.05,WHITE,6); m.cyl((0,0,-2.2),(0,0,-2.9),.4,.7,DARK); m.save('bigwing')
    m=M(); m.box((0,0,0),(.9,.9,1.4),GOLD); m.dish((0,0,1.5),(0,0,1),1)
    for y in(1,-1): # Lucy's round wings
        c=np.array((0,y*5.2,0.)); 
        for i in range(20): a,b=i*np.pi/10,(i+1)*np.pi/10; p=lambda t:c+3.6*np.array((0,np.cos(t),np.sin(t))); m.tri(c,p(a),p(b),SOLAR if i%2 else SOL2,True)
        m.cyl((0,0,0),c,.08,.08,GRAY,6)
    m.save('lucy')
    m=M(); m.box((0,0,0),(1.4,.2,.75),GRAY); m.box((0,.22,0),(1.3,.03,.7),WHITE); m.wing((0,0,.8),(0,0,1),8,2.8,6,(0,1,0)); m.save('starlink')
    m=M(); m.box((0,0,0),(1,1,1.2),GOLD); m.dish((1.0,.4,.6),(1,0,.4),.7); m.cyl((0,0,1.2),(0,0,1.8),.35,.35,DARK); [m.wing((0,y*1.2,0),(0,y,0),4.5,1.7,4) for y in(1,-1)]; m.cyl((0,-1.3,0),(0,1.3,0),.07,.07,GRAY,6); m.save('sat')
    m=M() # Tiangong: a T of three modules
    m.cyl((-8,0,0),(3,0,0),2.1,2.1,WHITE,20); m.cyl((3,0,0),(7,0,0),1.4,1.4,WHITE,16); m.cyl((7,0,0),(8.6,0,0),1.5,1.5,GRAY,16)
    for y in(1,-1):
        m.cyl((7.8,y*1.4,0),(7.8,y*17.5,0),2.0,2.0,WHITE,18); m.cyl((7.8,y*17.5,0),(7.8,y*20,0),.3,.3,GRAY,8); [m.wing((7.8,y*19.5,z*1.),(0,0,z),26,5,7,(1,0,0),(.35,.16,.05)) for z in(1,-1)]
        m.wing((-5.5,y*2.2,0),(0,y,0),11,3,4)
    m.cyl((8.6,0,0),(16,0,0),1.5,1.5,GRAY,16); m.cyl((-8,0,0),(-17,0,0),1.6,1.6,GRAY,16); [m.wing((-13,y*1.7,0),(0,y,0),6,2.4,3) for y in(1,-1)]; m.save('tiangong')
    m=M() # a red convertible with someone in it
    m.box((0,0,.45),(1.95,.85,.28),RED); m.box((-1.45,0,.8),(.5,.8,.1),RED); m.box((1.1,0,.76),(.8,.75,.05),RED); m.box((-.2,0,.75),(.75,.68,.06),DARK); m.quad((.55,-.65,.8),(.2,-.6,1.2),(.2,.6,1.2),(.55,.65,.8),(.45,.55,.6),True)
    for x in(1.2,-1.2):
        for y in(.82,-.82): m.cyl((x,y-.1,.32),(x,y+.1,.32),.33,.33,DARK,18); m.cyl((x,y-.11,.32),(x,y+.11,.32),.18,.18,GRAY,10)
    m.box((-.35,.33,.98),(.16,.22,.26),WHITE); m.box((-.33,.33,1.36),(.15,.15,.15),WHITE); m.box((-.2,.33,1.37),(.05,.11,.09),DARK); m.box((-.05,.15,1.0),(.3,.06,.06),WHITE); m.box((-.1,.5,.95),(.25,.06,.06),WHITE); m.box((-.5,-.33,.95),(.12,.25,.3),DARK); m.box((-.5,.33,.95),(.1,.28,.3),DARK); m.cyl((-1.9,0,.5),(-3.1,0,.5),1.0,.9,WHITE,18); m.save('roadster')
    m=M(); m.box((0,0,0),(.8,.8,1),WHITE); m.cyl((0,0,1),(0,0,2.6),1,1.1,DARK,20); m.cyl((0,0,-1),(0,0,-1.5),.5,.7,GRAY); m.quad((1.1,-2,-1.4),(1.1,2,-1.4),(1.1,2,3),(1.1,-2,3),SOLAR,True); m.save('scope')
def read(p):
    b=open(p,'rb').read(); nv,ni,big,r=struct.unpack_from('<iiif',b,4); q=np.frombuffer(b,np.dtype([('p','<i2',(4,)),('n','i1',(4,)),('c','u1',(4,))]),nv,20); F=np.frombuffer(b,'<u4' if big else '<u2',ni,20+16*nv).reshape(-1,3).astype('i8'); return q['p'][:,:3]/32000.,q['n'][:,:3]/127.,q['c'][:,:3]/255.,F
def cluster(P,F,n):
    lo=P.min(0); a,b=8,260; best=None
    while b-a>1:
        m=(a+b)//2; g=np.round((P-lo)*m).astype('i8'); k=g[:,0]*10**8+g[:,1]*10**4+g[:,2]; u,inv=np.unique(k,return_inverse=True); inv=inv.reshape(-1); G=inv[F]; G=G[(G[:,0]!=G[:,1])&(G[:,1]!=G[:,2])&(G[:,0]!=G[:,2])]
        if len(G)<=n: a=m; Q=np.zeros((len(u),3)); np.add.at(Q,inv,P); Q/=np.bincount(inv)[:,None]; best=(Q,G)
        else: b=m
    return best
if __name__=='__main__':
    from mesh import normals
    build()
    for f in sorted(glob.glob(W+'*.msh')):
        n=os.path.basename(f)[:-4]; P,N,C,F=read(f)
        if n[:2]=='r_':
            if len(F)>13000: P,F=cluster(P,F,12000)
            write(A+n+'.msh',P,normals(P,F),np.ones_like(P),F)
        else: write(A+n+'.msh',P-(P.min(0)+P.max(0))/2,N,C,F)
    os.system('du -sh '+A)
def rocket(): # the player's ship: 12 m of pale hull, brass nose, blue glass and red fins, in the blocky style of Sigilwild
    m=M(); PALE=(.9,.92,.93);BRASS=(.86,.64,.28);R=(.72,.16,.14);GLASS=(.25,.68,.95);IRON=(.36,.39,.44)
    m.box((0,0,0),(3.4,.95,.62),PALE); m.box((0,0,.62),(2.6,.7,.3),PALE); m.box((3.9,0,-.05),(.6,.72,.46),PALE); m.box((4.75,0,-.08),(.4,.5,.34),R); m.box((5.35,0,-.1),(.3,.28,.2),BRASS); m.box((5.85,0,-.1),(.3,.08,.07),BRASS)
    m.box((2.1,0,.95),(1.0,.52,.34),GLASS); m.box((2.1,0,1.31),(.9,.44,.05),PALE); m.box((3.05,0,.72),(.35,.5,.16),GLASS); m.box((.2,0,.97),(.9,.5,.08),R); m.box((-1.9,0,1.0),(1.0,.3,.14),BRASS)
    for y in(1,-1):
        m.box((-.6,y*1.6,-.1),(1.7,.75,.1),R); m.box((-1.3,y*2.75,-.1),(1.15,.5,.1),PALE); m.box((-1.7,y*3.3,-.02),(1.4,.14,.2),BRASS); m.box((-2.9,y*.95,0),(1.1,.42,.44),IRON); m.box((-4.05,y*.95,0),(.18,.5,.52),BRASS); m.box((-4.25,y*.95,0),(.1,.36,.38),(.1,.12,.16))
        m.box((-2.9,y*.5,1.15),(.8,.07,.65),R); m.box((-3.4,y*.5,1.75),(.45,.07,.3),PALE); [m.box((x,y*.97,.18),(.17,.03,.17),GLASS) for x in(1.5,.8,.1,-.6)]
    m.box((-3.5,0,0),(.35,.5,.5),IRON); m.save('rocket')
if __name__=='__main__': rocket()
