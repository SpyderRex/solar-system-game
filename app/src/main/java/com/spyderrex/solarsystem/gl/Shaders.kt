package com.spyderrex.solarsystem.gl

/** The drawing programs. Worlds are perfect balls drawn by following each line of sight to where it meets them, so they stay smooth however close you come. */
object Shaders {
    private const val H = "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2D;\n"
    /** Fine noise, craters, and shadows of other worlds. */
    private const val LIB = """
float h1(vec3 p){ p=fract(p*.3183099+vec3(.71,.113,.419)); p*=17.; return fract(p.x*p.y*p.z*(p.x+p.y+p.z)); }
vec3 h3(vec3 p){ return vec3(h1(p),h1(p+17.3),h1(p+41.7)); }
float vn(vec3 x){ vec3 i=floor(x),f=fract(x); f=f*f*(3.-2.*f); return mix(mix(mix(h1(i),h1(i+vec3(1,0,0)),f.x),mix(h1(i+vec3(0,1,0)),h1(i+vec3(1,1,0)),f.x),f.y),mix(mix(h1(i+vec3(0,0,1)),h1(i+vec3(1,0,1)),f.x),mix(h1(i+vec3(0,1,1)),h1(i+vec3(1,1,1)),f.x),f.y),f.z); }
float crater(vec3 p){ vec3 i=floor(p); float h=0.; for(int k=0;k<8;k++){ vec3 o=vec3(float(k&1),float((k>>1)&1),float(k>>2)); vec3 c=i+o+(h3(i+o)-.5)*.9+.0; float r=.16+.3*h1(i+o+9.1); float d=length(p-c)/r; if(d<1.6){ float b=d<1.?(d*d-1.)*.8+.25:.25*exp(-(d-1.)*5.); h+=b*r; } } return h; }
uniform vec4 uOcc[4]; uniform int uNOcc; uniform float uSunA; uniform vec3 uShTint;
/** How much of the Sun can be seen from p, past the other worlds. */
vec3 shade(vec3 p,vec3 L){ vec3 s=vec3(1.); for(int i=0;i<uNOcc;i++){ vec3 x=uOcc[i].xyz-p; float a=dot(x,L); if(a<=0.)continue; float d=length(x-L*a),r=uOcc[i].w,w=max(a*uSunA,1e-5); float m=min(1.,r*r/(w*w)); float k=m*(1.-smoothstep(abs(r-w),r+w,d)); s*=1.-k*(1.-uShTint); } return s; }
"""
    const val BODY_VS = H + """
uniform mat4 uP; uniform vec3 uQ[3]; uniform float uFull; out vec3 vV; layout(location=0) in vec2 a;
void main(){ vec3 v= uFull>.5 ? vec3(a.x/uP[0][0],a.y/uP[1][1],-1.) : uQ[0]+uQ[1]*a.x+uQ[2]*a.y; vV=v; gl_Position= uFull>.5 ? vec4(a,0.,1.) : vec4(uP[0][0]*v.x,uP[1][1]*v.y,0.,-v.z); }
"""
    const val BODY_FS = H + LIB + """
in vec3 vV; out vec4 o; uniform mat3 uB; uniform vec3 uO,uL,uR; uniform sampler2D uT,uN,uC,uE,uS; uniform vec4 uAir; uniform vec3 uTint; uniform float uHasN,uCl,uStyle,uRing,uOct,uTime,uTexel,uDetail,uLun,uCx,uBright; uniform vec2 uRr; uniform sampler2D uRg;
vec4 tex(sampler2D s,vec2 uv,vec2 gx,vec2 gy){ return textureGrad(s,uv,gx,gy); }
void main(){
  vec3 d=normalize(uB*vV); float b=dot(d,uO); vec3 pp=uO-d*b; float p2=dot(pp,pp); float e=sqrt(p2); vec3 col=vec3(0.); float al=0.;
  float px=max(fwidth(e),1e-7); float cov=b<0.?clamp((1.-e)/px+.5,0.,1.):0.;
  float glow=0.; vec3 gc=vec3(0.);
  if(uAir.w>0. && b<0. ){ float h=max(0.,e-1.); vec3 t=normalize(pp); float mu=dot(t,uL); float lit=smoothstep(-.22,.35,mu); glow=exp(-h/uAir.w)*lit; gc=mix(uAir.rgb*vec3(1.5,.75,.45),uAir.rgb,smoothstep(-.1,.3,mu)); glow*=smoothstep(7.,1.5,h/uAir.w); }
  if(cov>0.){
    float t=-b-sqrt(max(0.,1.-min(p2,1.))); vec3 h=uO+d*t; h=normalize(h); vec3 n=normalize(h/uR); vec3 V=normalize(-d*uR);
    float lon=atan(h.y,h.x),lat=asin(clamp(h.z,-1.,1.)); vec2 uv=vec2(lon*.15915494+.5,.5-lat*.31830989);
    vec2 gx=dFdx(uv),gy=dFdy(uv); float u2=fract(uv.x+.5); float ax=dFdx(u2),ay=dFdy(u2); if(abs(ax)<abs(gx.x))gx.x=ax; if(abs(ay)<abs(gy.x))gy.x=ay;
    vec3 c=tex(uT,uv,gx,gy).rgb; c=c*c*uTint; vec3 geo=n; float foot=max(length(dFdx(h)),length(dFdy(h)));
    vec3 E=normalize(vec3(-h.y,h.x,1e-6)),N=cross(geo,E);
    if(uHasN>.5){ vec3 m=tex(uN,uv,gx,gy).xyz*2.-1.; n=normalize(E*m.x+N*m.y+geo*max(m.z,.05)); }
    float close=smoothstep(uTexel*.9,uTexel*.12,foot)*uDetail; float hh=0.;
    if(close>0. && uStyle>.5){
      if(uStyle<2.5){ float f=.55/uTexel; float amp=1.; for(int k=0;k<5;k++){ float fw=f*foot; if(fw>.7||float(k)>=uOct)break; float w=smoothstep(.7,.2,fw); vec3 q=h*f+float(k)*7.1; float r=uStyle<1.5?crater(q)*1.1+(vn(q*2.3)-.5)*.35:(vn(q)-.5)*.9+abs(vn(q*.7+3.)-.5)*.9; hh+=r*w*amp/f*(uStyle<1.5?1.:.2); c*=1.+(vn(q*1.7)-.5)*.16*w*close; f*=2.9; amp*=.92; }
        vec3 sx=dFdx(h),sy=dFdy(h); vec3 r1=cross(sy,geo),r2=cross(geo,sx); float det=dot(sx,r1); vec3 g=sign(det)*(dFdx(hh)*r1+dFdy(hh)*r2); n=normalize(abs(det)*n-g*close*1.5+geo*1e-20); }
      else if(uStyle<3.5){ float f=.35/uTexel; float s=0.; for(int k=0;k<4;k++){ float w=smoothstep(.8,.2,f*foot); vec3 q=h*vec3(f*.35,f*.35,f)+vec3(0.,0.,uTime*.02); s+=(vn(q+vn(q*.6)*2.)-.5)*w; f*=2.3; } c*=1.+s*.12*close; }
    }
    float mu0=dot(n,uL),g0=dot(geo,uL),mv=max(dot(geo,V),1e-3); float soft=uAir.w>0.?.12:.012; float li=uAir.w>0.? smoothstep(-soft,1.,mu0)*1.02 : max(0.,mu0); li*=smoothstep(-soft,soft,g0);
    if(uLun>0.){ float ls=2.*max(mu0,0.)/(max(mu0,0.)+mv+.05); li=mix(li,ls*.72,uLun)*smoothstep(-.01,.02,mu0); }
    vec3 sh=shade(h*uR,uL);
    if(uRing>.5 && uL.z*h.z<0.){ vec3 q=h*uR; float tt=-q.z/uL.z; float r=length(q.xy+uL.xy*tt); float k=(r-uRr.x)/(uRr.y-uRr.x); if(k>0.&&k<1.) sh*=1.-.85*texture(uRg,vec2(k,.5)).a; }
    if(uStyle>3.5){ // Earth
      float w=texture(uS,uv).r; vec3 hv=normalize(uL+V); float gl=pow(max(dot(geo,hv),0.),140.)*w*.75+pow(max(dot(geo,hv),0.),14.)*w*.06; c=mix(vec3(dot(c,vec3(.3,.6,.1))),c,1.25)*1.2+vec3(.002,.007,.016)*w; vec3 lights=tex(uE,uv,gx,gy).rgb; lights=vec3(dot(lights,vec3(.5,.35,.15))); lights*=lights*3.2; if(close>0.){ float ln=vn(h*(.5/uTexel))*vn(h*(1.7/uTexel)+5.)*2.6; lights*=mix(1.,ln*ln*1.4,close); } 
      float cl=0.; if(uCl>.5){ vec2 cu=vec2(uv.x+uCx,uv.y); cl=tex(uC,cu,gx,gy).r; if(close>0.){ float f=.3/uTexel,s=0.; for(int k=0;k<4;k++){ s+=(vn(h*f+vec3(uTime*.01))-.5)*smoothstep(.8,.2,f*foot); f*=2.4; } cl=clamp(cl+s*.3*close*smoothstep(.02,.3,cl),0.,1.); } cl=smoothstep(.06,1.05,cl); vec2 su=cu-vec2(dot(uL,E),-dot(uL,N))*.0012/max(g0,.2); float cs=tex(uC,su,gx,gy).r; c*=1.-.45*cs; gl*=1.-cl; }
      col=c*li*sh+gl*li*sh*vec3(1.,.93,.8); col=mix(col,vec3(.93,.96,1.)*li*sh*.8,cl*.95); col+=lights*vec3(1.,.72,.4)*smoothstep(.06,-.12,g0)*(1.-cl*.8)*1.6;
    } else { if(uCl>.5){ float cl=tex(uC,vec2(uv.x+uCx,uv.y),gx,gy).r; c=mix(c,vec3(.85,.86,.9),cl*.5); } col=c*li*sh; }
    if(uAir.w>0.){ float r=pow(1.-mv,2.6); float day=smoothstep(-.2,.35,g0); vec3 ac=mix(uAir.rgb*vec3(1.55,.7,.4),uAir.rgb,smoothstep(-.05,.35,g0)); col=mix(col,ac*day*sh,clamp(r*.85*min(1.,uAir.w*70.),0.,.9)); }
    al=cov;
  }
  vec3 a2=gc*glow*.9; col=mix(a2,col,al); float ga=max(max(a2.r,a2.g),a2.b); al=al+(1.-al)*clamp(ga*1.1,0.,1.); 
  col*=uBright; col=col/(1.+max(0.,max(col.r,max(col.g,col.b))-.8)*.55); o=vec4(pow(max(col,0.),vec3(.4545)),al); if(al<=.001)discard;
}
"""
    const val SUN_FS = H + """
in vec3 vV; out vec4 o; uniform mat3 uB; uniform vec3 uO; uniform sampler2D uT; uniform float uTime;
float h1(vec3 p){ p=fract(p*.3183099+.1); p*=17.; return fract(p.x*p.y*p.z*(p.x+p.y+p.z)); }
float vn(vec3 x){ vec3 i=floor(x),f=fract(x); f=f*f*(3.-2.*f); return mix(mix(mix(h1(i),h1(i+vec3(1,0,0)),f.x),mix(h1(i+vec3(0,1,0)),h1(i+vec3(1,1,0)),f.x),f.y),mix(mix(h1(i+vec3(0,0,1)),h1(i+vec3(1,0,1)),f.x),mix(h1(i+vec3(0,1,1)),h1(i+vec3(1,1,1)),f.x),f.y),f.z); }
void main(){ vec3 d=normalize(uB*vV); float b=dot(d,uO); vec3 pp=uO-d*b; float e=length(pp); float cov=b<0.?clamp((1.-e)/max(fwidth(e),1e-7)+.5,0.,1.):0.; vec3 c=vec3(0.);
  if(cov>0.){ float t=-b-sqrt(max(0.,1.-min(e*e,1.))); vec3 h=normalize(uO+d*t); float foot=max(length(dFdx(h)),length(dFdy(h))); vec2 uv=vec2(atan(h.y,h.x)*.15915494+.5,.5-asin(clamp(h.z,-1.,1.))*.31830989); float s=textureLod(uT,uv,clamp(log2(foot*2048.*.16),0.,8.)).r; float mu=sqrt(max(0.,1.-min(e*e,1.))); float g=0.,f=60.,a=.5; for(int k=0;k<5;k++){ g+=(vn(h*f+uTime*.05*float(k+1))-.5)*a*smoothstep(.8,.2,f*foot); f*=2.7; a*=.8; }
    float l=.42+.58*mu; c=mix(vec3(1.,.5,.16),vec3(1.,.95,.84),pow(l,.9))*(.62+.5*l)*(.35+.68*s)*(1.+g*.42); }
  float r=max(e-1.,0.); vec3 q=normalize(pp); float ray=.75+.25*vn(q*5.+uTime*.03)+.3*(vn(q*13.)-.5); float k=b<0.?(.55*exp(-r*7.)+.28*exp(-r*1.9)+.05/(1.+r*r*3.))*ray:0.; vec3 co=vec3(1.,.72,.42)*k; c=mix(co,c,cov); o=vec4(c,cov); if(cov<=0.&&k<.003)discard; }
"""
    const val MESH_VS = H + """
layout(location=0) in vec3 a; layout(location=1) in vec3 n; layout(location=2) in vec4 c; uniform mat4 uM; uniform vec3 uS; out vec3 vP,vN,vC; void main(){ vP=a; vN=n; vC=c.rgb; gl_Position=uM*vec4(a*uS,1.); }
"""
    const val MESH_FS = H + LIB + """
in vec3 vP,vN,vC; out vec4 o; uniform vec3 uL,uEye,uS,uTint,uGlowC; uniform sampler2D uT; uniform float uOct,uTex,uRock,uK,uAmb,uShiny; 
void main(){ vec3 n=normalize(vN); vec3 p=vP*uS; vec3 V=normalize(uEye-p); vec3 c=vC*vC*uTint; vec3 h=normalize(vP);
  if(uTex>.5){ vec2 uv=vec2(atan(h.y,h.x)*.15915494+.5,.5-asin(clamp(h.z,-1.,1.))*.31830989); vec2 gx=dFdx(uv),gy=dFdy(uv); float u2=fract(uv.x+.5); float ax=dFdx(u2),ay=dFdy(u2); if(abs(ax)<abs(gx.x))gx.x=ax; if(abs(ay)<abs(gy.x))gy.x=ay; vec3 t=textureGrad(uT,uv,gx,gy).rgb; c=t*t; }
  if(uRock>.5){ vec3 q=vP*uK; float foot=length(fwidth(q)); float hh=0.,f=1.6; for(int k=0;k<6;k++){ float w=smoothstep(.8,.15,f*foot); if(w<=0.||float(k)>=uOct)break; hh+=(crater(q*f+float(k)*5.3)*.9+(vn(q*f*2.1)-.5)*.5)*w/f; c*=1.+(vn(q*f*1.3+4.)-.5)*.16*w; f*=2.6; } vec3 sx=dFdx(q),sy=dFdy(q); vec3 r1=cross(sy,n),r2=cross(n,sx); float det=dot(sx,r1); vec3 g=sign(det)*(dFdx(hh)*r1+dFdy(hh)*r2); n=normalize(abs(det)*n-g*.9+n*1e-20); }
  float m=max(dot(n,uL),0.); vec3 sh=shade(p,uL); float li=uRock>.5?mix(m,1.5*m/(m+max(dot(n,V),0.)+.1),.6):m; vec3 col=c*li*sh*1.15; if(uRock<.5){ vec3 r=normalize(uL+V); col+=(c*.6+.1)*pow(max(dot(n,r),0.),40.)*sh*uShiny; } col+=c*uAmb*(.6+.4*n.z)+uGlowC*c*max(-dot(n,normalize(p)),0.); 
  col=col/(1.+max(0.,max(col.r,max(col.g,col.b))-.8)*.55); o=vec4(pow(max(col,0.),vec3(.4545)),1.); }
"""
    const val RING_VS = H + """
layout(location=0) in vec2 a; uniform mat4 uM; uniform vec2 uRr; out vec3 vP; void main(){ float r=mix(uRr.x,uRr.y,a.y)*(a.y>.5?1.004:.998); vP=vec3(cos(a.x)*r,sin(a.x)*r,0.); gl_Position=uM*vec4(vP,1.); gl_Position.z=0.; }
"""
    const val RING_FS = H + LIB + """
in vec3 vP; out vec4 o; uniform vec3 uO,uL,uR; uniform vec2 uRr; uniform sampler2D uT; uniform float uGain,uKm,uSat;
void main(){ float r=length(vP.xy); float k=(r-uRr.x)/(uRr.y-uRr.x); if(k<0.||k>1.)discard; float fw=max(fwidth(k),1e-7); vec4 t=textureLod(uT,vec2(k,.5),max(0.,log2(fw*float(textureSize(uT,0).x)))); float a=clamp(t.a*uGain,0.,1.); 
  vec3 s=(vP-uO)/uR,q=uO/uR; float A=dot(s,s),B=dot(s,q),C=dot(q,q)-1.; float D=B*B-A*C; if(D>0.){ float h=(-B-sqrt(D))/A; if(h>0.&&h<1.)discard; }
  float km=uKm*fw*(uRr.y-uRr.x); float fine=0.; float f=.02; for(int i=0;i<5;i++){ fine+=(vn(vec3(r*uKm*f,float(i)*9.,0.))-.5)*smoothstep(.7,.1,f*km); f*=3.1; } a*=1.+fine*.5*uSat; 
  vec3 l=uL/uR,pl=vP/uR; A=dot(l,l);B=dot(l,pl);C=dot(pl,pl)-1.; D=B*B-A*C; float sun=(D>0.&&B<0.)?smoothstep(.02,0.,D):1.; 
  float side=uO.z*uL.z>0.?1.:.0; float inc=clamp(abs(uL.z)*3.,.25,1.); float view=abs(normalize(uO-vP).z); float op=1.-pow(1.-min(a,.995),1./max(view,.06)); vec3 c=t.rgb*t.rgb*1.35; float li=mix((1.-a)*.75*a*2.2+.03,1.,side)*(.55+.45*inc); c*=li*sun; c=c/(1.+max(0.,max(c.r,max(c.g,c.b))-.8)*.55); o=vec4(pow(c,vec3(.4545)),op); }
"""
    /** Stars, faraway worlds, asteroids and satellites: round dots of light. */
    const val DOT_VS = H + """
layout(location=0) in vec3 a; layout(location=1) in vec3 v; layout(location=2) in vec4 c; layout(location=3) in float s; uniform mat4 uPV; uniform vec3 uOff; uniform float uDt,uMode,uPx,uMax,uNear; out vec4 vC; out float vS;
void main(){ vec3 p=a+v*uDt-uOff; if(uMode<.5)p=a; vec4 q=uPV*vec4(p,uMode<.5?0.:1.); gl_Position=vec4(q.xy,0.,q.w); float z=s; vec4 k=c; if(uMode>.5){ float d=length(p); float f=clamp(uNear/d,0.,1.); z=max(s*mix(1.,2.4,f),1.); k.a*=mix(.35,1.,sqrt(f))*smoothstep(uMax,uMax*.6,d); } vS=z*uPx; gl_PointSize=vS+1.; vC=k; if(k.a<=.004)gl_Position=vec4(2.,2.,2.,1.); }
"""
    const val DOT_FS = H + """
in vec4 vC; in float vS; out vec4 o; void main(){ float r=length(gl_PointCoord-.5)*2.; float a=exp(-r*r*3.2)*smoothstep(1.,.7,r); o=vec4(vC.rgb*vC.a*a*1.25,0.); }
"""
    /** A soft glow around a bright thing, facing you; or a comet's tail. */
    const val GLOW_VS = H + """
layout(location=0) in vec2 a; uniform mat4 uP; uniform vec3 uC,uX,uY; out vec2 vA; void main(){ vA=a; vec3 v=uC+uX*a.x+uY*a.y; gl_Position=vec4(uP[0][0]*v.x,uP[1][1]*v.y,0.,-v.z); }
"""
    const val GLOW_FS = H + """
in vec2 vA; out vec4 o; uniform vec4 uCol; uniform float uKind,uTime;
float h1(vec2 p){ p=fract(p*vec2(.1031,.113)); p+=dot(p,p.yx+33.3); return fract((p.x+p.y)*p.x); } float vn(vec2 x){ vec2 i=floor(x),f=fract(x); f=f*f*(3.-2.*f); return mix(mix(h1(i),h1(i+vec2(1,0)),f.x),mix(h1(i+vec2(0,1)),h1(i+1.),f.x),f.y); }
void main(){ float k; if(uKind<.5){ float r=length(vA); k=r<1.?(exp(-r*r*9.)+.25*pow(1.-r,3.))*smoothstep(1.,.8,r):0.; } else if(uKind<1.5){ float y=(vA.y+1.)*.5; float w=mix(.14,1.,pow(y,.7)); float x=vA.x/w; k=exp(-x*x*3.5)*pow(1.-y,1.6)*smoothstep(0.,.006,y)*(.8+.35*vn(vec2(vA.x*9./w,y*5.-uTime*.2))); } else { float y=(vA.y+1.)*.5; float x=vA.x/(1.-y*.8); k=exp(-x*x*4.)*(1.-y)*(.8+.3*vn(vec2(vA.x*4.,y*8.-uTime*14.))); }
  o=vec4(uCol.rgb*k*uCol.a,0.); }
"""
    const val LINE_VS = H + """
layout(location=0) in vec4 a; uniform mat4 uPV; uniform vec3 uOff; uniform float uW; out float vF; void main(){ vec4 q=uPV*vec4(a.xyz-uOff*uW,uW); gl_Position=vec4(q.xy,0.,q.w); vF=a.w; }
"""
    const val LINE_FS = H + """
in float vF; out vec4 o; uniform vec4 uCol; void main(){ o=vec4(uCol.rgb*uCol.a*vF,0.); }
"""
    const val SKY_FS = H + """
in vec3 vV; out vec4 o; uniform mat3 uB; uniform sampler2D uT; uniform float uBright; void main(){ vec3 d=normalize(uB*vV); vec2 uv=vec2(.25-atan(d.y,d.x)*.15915494,.5-asin(clamp(d.z,-1.,1.))*.31830989); vec2 gx=dFdx(uv),gy=dFdy(uv); float u2=fract(uv.x+.5); float ax=dFdx(u2),ay=dFdy(u2); if(abs(ax)<abs(gx.x))gx.x=ax; if(abs(ay)<abs(gy.x))gy.x=ay; vec3 c=textureGrad(uT,uv,gx,gy).rgb; c=mix(vec3(dot(c,vec3(.33))),c,.55); o=vec4(pow(c,vec3(1.25))*uBright,1.); }
"""
}
