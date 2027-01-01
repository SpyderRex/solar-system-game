"""Bakes the planet maps. Every map: left edge 180 W, middle longitude 0, east to the right."""
import os,sys,numpy as np
from PIL import Image,ImageFilter
Image.MAX_IMAGE_PIXELS=None
S='/home/claude/solar/'; T=S+'git_CelestiaContent/textures/'; O='/home/claude/solar-system-game/app/src/main/assets/tex/'; os.makedirs(O+'s',exist_ok=True)
ROLL=dict(pluto=1,charon=0)
def H(n): p=T+'hires/'+n; return p if os.path.exists(p) else T+'medres/'+n
def lin(a): return (a/255.)**2.2
def save(name,im,w,q=82,gain=True):
    im=im.convert('RGB').resize((w,w//2),Image.LANCZOS)
    if gain:
        a=lin(np.asarray(im).astype('f4')); g=.62/max(np.percentile(a.max(2),97),1e-3); a=np.clip(a*g,0,None); a=np.where(a>.6,.6+.4*(1-np.exp(-(a-.6)/.4)),a); im=Image.fromarray((np.clip(a,0,1)**(1/2.2)*255).astype('u1'))
    im.save(O+name+'.jpg',quality=q,optimize=True,progressive=False); im.resize((512,256),Image.LANCZOS).save(O+'s/'+name+'.jpg',quality=84)
def blank(im,c): # unseen black areas become a plain average tone, softly
    a=np.asarray(im.convert('L')).astype('f4'); return a
L=dict(mercury=4096,venus=4096,moon=4096,mars=4096,phobos=2048,deimos=2048,ceres=4096,vesta=4096,jupiter=4096,europa=4096,ganymede=4096,callisto=4096,saturn=2048,mimas=2048,enceladus=4096,tethys=4096,dione=4096,rhea=4096,iapetus=4096,phoebe=2048,hyperion=2048,miranda=4096,ariel=4096,umbriel=2048,titania=2048,oberon=2048,neptune=2048,triton=4096,bennu=2048,ryugu=2048,eros=2048,itokawa=2048,arrokoth=2048,icy=2048,rocky=2048,asteroid=2048,gstar=2048)
if __name__=='__main__':
    for n,w in L.items(): save('sun' if n=='gstar' else n,Image.open(H(n+'.jpg')),w,gain=n not in('jupiter','saturn','neptune'))
    for n in '67p janus epimetheus ida gaspra mathilde lutetia pandora prometheus telesto helene atlas nix didymos dimorphos dinkinesh donaldjohanson torifune'.split(): save(n,Image.open(H(n+'.jpg')),1024)
    save('io',Image.open(H('io.png')).convert('RGBA').convert('RGB'),4096); ti=Image.open(H('titan.png')); save('titan',Image.merge('RGB',ti.split()[:3]),4096)
    save('titan_air',Image.open(H('titan-clouds.jpg')),1024,gain=False); save('venus_air',Image.open(H('venus-clouds.jpg')),2048,90,gain=False)
    e=Image.open(H('earth.png')); save('earth',Image.merge('RGB',e.split()[:3]),4096,86,gain=False); e.split()[3].resize((2048,1024)).save(O+'earth_sea.jpg',quality=80)
    Image.open(H('earth-clouds.png')).split()[-1].resize((4096,2048)).convert('L').save(O+'earth_clouds.jpg',quality=78); Image.open(H('earth-night.jpg')).convert('RGB').save(O+'earth_night.jpg',quality=85)
    for n in 'moon mars mercury ceres dione tethys earth venus'.split(): Image.open(H(n+'-normal.png')).convert('RGB').resize((2048,1024),Image.LANCZOS).save(O+n+'_n.jpg',quality=86)
    st=S+'git_stellarium/textures/'; u=Image.open(st+'uranus.png').convert('RGB').resize((1024,512),Image.LANCZOS).filter(ImageFilter.GaussianBlur(3)); save('uranus',u,1024,92,gain=False)
    for n in('haumea','eris'): save(n,Image.open(st+n+'.png'),512)
    for n,w in(('pluto',4096),('charon',4096)): # real New Horizons mosaic, colored from the low-resolution color map
        m=Image.open(S+f'work/{n}.tif').convert('L').resize((w,w//2),Image.LANCZOS); a=np.asarray(m).astype('f4'); c=np.asarray(Image.open(st+n+'.png').convert('RGB').resize((w,w//2),Image.LANCZOS)).astype('f4')
        ok=a>6; low=np.where(ok.any(0),a.shape[0]-1-np.argmax(ok[::-1],0),0); k=Image.fromarray(((np.arange(a.shape[0])[:,None]<low[None,:]-6)).astype('u1')*255).filter(ImageFilter.MinFilter(9)).filter(ImageFilter.GaussianBlur(14)); k=np.asarray(k).astype('f4')/255; k=np.clip(k*2-1,0,1)[:,:,None]
        cl=c.mean(2); a=a/np.mean(a[a>6])*cl[a>6].mean(); hue=c/np.maximum(cl,1)[:,:,None]; plain=np.median(c[a>6],0) if (a>6).any() else c.mean((0,1)); r_=ROLL[n]; im=(a[:,:,None]*(.6*hue+.4*hue.mean((0,1))))*k+plain*.9*(1-k); save(n,Image.fromarray(np.roll(np.clip(im,0,255),r_*w//2,1).astype('u1')),w)
    save('milkyway',Image.open(st+'milkyway.png'),2048,80,gain=False)
    for n in('saturn','uranus','neptune','quaoar'): # ring strips: color + see-through, inner edge to outer edge
        Image.open(H(n+'-rings.png')).convert('RGBA').resize((4096 if n in('saturn','uranus') else 2048,1)).resize((4096 if n in('saturn','uranus') else 2048,4)).save(O+n+'_rings.png')
    import subprocess; print(subprocess.run(['du','-sh',O],capture_output=True,text=True).stdout)
