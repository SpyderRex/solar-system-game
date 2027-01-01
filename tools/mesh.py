"""Turns Celestia .cmod shapes and NASA .glb spacecraft into the game's small mesh files."""
import struct,numpy as np,os,sys,glob
def cmod(path):
    b=open(path,'rb').read(); assert b[:16]==b'#celmodel_binary',path; i=16; P=[];N=[];C=[];F=[];mats=[];cur=None;nb=0; U=[]
    def u(f):
        nonlocal i; v=struct.unpack_from('<'+f,b,i); i+=struct.calcsize('<'+f); return v if len(v)>1 else v[0]
    def tv():
        t=u('h')
        if t in(1,2,3,4): return u('f'*t)
        if t==5: n=u('H'); nonlocal i; s=b[i:i+n]; i+=n; return s.decode('latin1')
        if t==6: return u('I')
        if t==7: return u('fff')
    while i<len(b):
        t=u('h')
        if t==1001: cur=dict(d=(1,1,1))
        elif t==1002: mats.append(cur)
        elif t==1003: cur['d']=tv()
        elif t in(1004,1005,1006,1014): tv()
        elif t==1007: k=u('h'); cur['tex']=tv()
        elif t==1015: u('h')
        elif t==1009: pass
        elif t==1010: pass
        elif t==1011:
            desc=[]
            while 1:
                s=u('h')
                if s==1012: break
                desc.append((s,u('h')))
        elif t==1013:
            n=u('I'); dt=[(f's{s}','<f4',(f+1,)) if f<4 else (f's{s}','u1',(4,)) for s,f in desc]; a=np.frombuffer(b,np.dtype(dt),n,i); i+=a.nbytes; base=nb; nb+=n
            P.append(a['s0'].astype('f8')); N.append(a['s3'] if 's3' in a.dtype.names else np.zeros((n,3),'f4')); U.append(a['s5'] if 's5' in a.dtype.names else np.zeros((n,2),'f4')); C.append(np.ones((n,3),'f4'))
        elif t in range(6):
            m=u('I'); c=u('I'); x=np.frombuffer(b,'<u4',c,i).astype('i8'); i+=4*c
            if t==0: f=x.reshape(-1,3)
            elif t==1: f=np.array([[x[k],x[k+1],x[k+2]] if k%2==0 else [x[k+1],x[k],x[k+2]] for k in range(c-2)])
            elif t==2: f=np.array([[x[0],x[k],x[k+1]] for k in range(1,c-1)])
            else: continue
            if m<len(mats): C[-1][np.unique(f)]=mats[m]['d']
            F.append(f+base)
        else: raise ValueError((path,t,i))
    return np.concatenate(P),np.concatenate(F),np.concatenate(C),np.concatenate(U)
def weld(P,F,tol=1e-6):
    s=np.abs(P).max()*tol; q,ix,inv=np.unique(np.round(P/s).astype('i8'),axis=0,return_index=True,return_inverse=True); F=inv.reshape(-1)[F]; F=F[(F[:,0]!=F[:,1])&(F[:,1]!=F[:,2])&(F[:,0]!=F[:,2])]; return P[ix],F
def simplify(P,F,n):
    import fast_simplification as fs
    if len(F)<=n: return P,F
    a,f=fs.simplify(P.astype('f4'),F.astype('i4'),target_reduction=1-n/len(F),agg=3); return a.astype('f8'),f
def normals(P,F):
    n=np.cross(P[F[:,1]]-P[F[:,0]],P[F[:,2]]-P[F[:,0]]); N=np.zeros_like(P); [np.add.at(N,F[:,k],n) for k in range(3)]; return N/np.maximum(np.linalg.norm(N,axis=1),1e-30)[:,None]
def write(path,P,N,C,F):
    r=np.linalg.norm(P,axis=1).max(); q=np.zeros(len(P),dtype=[('p','<i2',(4,)),('n','i1',(4,)),('c','u1',(4,))]); q['p'][:,:3]=np.round(P/r*32000); q['n'][:,:3]=np.round(N*127); q['c'][:,:3]=np.clip(np.round(C*255),0,255); q['c'][:,3]=255; big=len(P)>65535
    open(path,'wb').write(b'MSH1'+struct.pack('<iiif',len(P),len(F)*3,int(big),r)+q.tobytes()+F.astype('<u4' if big else '<u2').tobytes()); return r
def rock(src,dst,center=(0,0,0),n=9000):
    P,F,C,U=cmod(src); P,F=weld(P,F); P=P-0; P,F=simplify(P,F,n)
    # Celestia models: y up, longitude 0 toward +x ... turn to z up like the maps
    P=np.stack([P[:,0],-P[:,2],P[:,1]],1); return write(dst,P,normals(P,F),np.ones_like(P),F),len(F)
def craft(src,dst,n=9000,scale=None,spin=None):
    import trimesh
    if src.endswith('.cmod'):
        P,F,C,U=cmod(src); q=[trimesh.Trimesh(P,F,vertex_colors=np.concatenate([C*255,np.full((len(C),1),255)],1).astype('u1'),process=False)]; s=trimesh.Scene(q)
    else: s=None
    s=s or trimesh.load(src,force='scene'); PP=[];FF=[];CC=[];NN=[];k=0; geo=s.dump(concatenate=False); tot=sum(len(g.faces) for g in geo if hasattr(g,'faces'))
    for g in geo:
        if not hasattr(g,'faces') or len(g.faces)==0: continue
        c=None; mt=getattr(g.visual,'material',None)
        if getattr(mt,'baseColorTexture',None) is not None and getattr(g.visual,'uv',None) is not None:
            im=np.asarray(mt.baseColorTexture.convert('RGB'))/255.; uv=np.asarray(g.visual.uv); uv=np.nan_to_num(uv)%1.; c=im[((1-uv[:,1])*(im.shape[0]-1)).astype(int),(uv[:,0]*(im.shape[1]-1)).astype(int)]
        elif mt is not None and mt.main_color is not None: c=np.tile(np.asarray(mt.main_color)[:3]/255.,(len(g.vertices),1))
        else:
            try: c=np.asarray(g.visual.vertex_colors)[:,:3]/255.
            except Exception: pass
        if c is None or len(c)!=len(g.vertices): c=np.full((len(g.vertices),3),.6)
        P=np.asarray(g.vertices,'f8'); F=np.asarray(g.faces); fc=c[F].mean(1); m=max(12,int(len(F)*n/tot)) if tot>n else len(F)
        if len(F)>m+20:
            from scipy.spatial import cKDTree
            ce=P[F].mean(1); Q,G=weld(P,F,1e-5)
            if len(G)>m: Q,G=simplify(Q,G,m)
            if len(G)==0: continue
            fc=fc[cKDTree(ce).query(Q[G].mean(1))[1]]; P,F=Q,G
        # flat shaded: every face its own corners
        T=P[F]; nn=np.cross(T[:,1]-T[:,0],T[:,2]-T[:,0]); l=np.linalg.norm(nn,axis=1); ok=l>0; T=T[ok]; nn=nn[ok]/l[ok][:,None]; fc=fc[ok]
        PP.append(T.reshape(-1,3)); NN.append(np.repeat(nn,3,0)); CC.append(np.repeat(fc,3,0))
    P=np.concatenate(PP);N=np.concatenate(NN);C=np.concatenate(CC)
    if len(P)//3>n*1.35: # thousands of tiny parts: snap to a grid until it fits
        lo,hi=P.min(0),P.max(0); a,b=60,900; R=(hi-lo).max(); best=None
        for _ in range(9):
            m=(a+b)//2; T=np.round((P-lo)/R*m).astype('i8').reshape(-1,3,3); ok=~((T[:,0]==T[:,1]).all(1)|(T[:,1]==T[:,2]).all(1)|(T[:,0]==T[:,2]).all(1)); k=np.sort((T[...,0]*4000000+T[...,1]*2000+T[...,2]),1); _,ix=np.unique(k,axis=0,return_index=True); keep=np.zeros(len(ok),bool); keep[ix]=1; ok&=keep
            if ok.sum()<=n*1.3: a=m; best=(T[ok]*R/m+lo,C.reshape(-1,3,3)[ok])
            else: b=m
        T,c=best; nn=np.cross(T[:,1]-T[:,0],T[:,2]-T[:,0]); l=np.linalg.norm(nn,axis=1); q=l>0; T=T[q]; P=T.reshape(-1,3); N=np.repeat(nn[q]/l[q][:,None],3,0); C=c[q].reshape(-1,3)
    mid=(P.max(0)+P.min(0))/2; P=P-mid; P=np.stack([P[:,0],-P[:,2],P[:,1]],1); N=np.stack([N[:,0],-N[:,2],N[:,1]],1)
    q=np.concatenate([np.round(P/np.abs(P).max()*32000),np.round(N*127),np.round(C*255)],1).astype('i8'); u,ix,inv=np.unique(q,axis=0,return_index=True,return_inverse=True); return write(dst,P[ix],N[ix],C[ix],inv.reshape(-1,3)),len(inv)//3,P.max(0)-P.min(0),C.mean(0)
