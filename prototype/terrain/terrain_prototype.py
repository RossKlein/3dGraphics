import numpy as np
from PIL import Image
from scipy import ndimage as nd
def simplex(x,y,seed):
    p=np.random.default_rng(seed).permutation(256);p=np.r_[p,p]
    a=np.arange(16)*np.pi/8;G=np.c_[np.cos(a),np.sin(a)]
    F=(3**.5-1)/2;K=(3-3**.5)/6
    s=(x+y)*F;i=np.floor(x+s).astype(int);j=np.floor(y+s).astype(int)
    t=(i+j)*K;x0=x-i+t;y0=y-j+t;i1=(x0>y0).astype(int);j1=1-i1;r=0
    for a,b,xx,yy in((0,0,x0,y0),(i1,j1,x0-i1+K,y0-j1+K),(1,1,x0-1+2*K,y0-1+2*K)):
        g=G[p[((i+a)&255)+p[(j+b)&255]]%16];q=np.maximum(.5-xx*xx-yy*yy,0)
        r=r+q**4*(g[...,0]*xx+g[...,1]*yy)
    return r*99

ss=lambda a,b,v:(lambda t:t*t*(3-2*t))(np.clip((v-a)/(b-a),0,1))
from PIL import ImageDraw,ImageFont
s8=np.ones((3,3),bool)
C=dict(sand=(238,216,152),rock=(178,164,140),grass=(150,196,92),scrub=(196,150,84),mead=(128,172,84),light=(66,138,66),dense=(16,80,46),swamp=(92,92,36),cloud=(70,132,128),clear=(196,216,120),coral=(240,120,110))
C={k:np.array(v,float) for k,v in C.items()}
def flood(src,mask,n,S):
    d=np.where(src,0.,9e9);cur=src.copy()
    for k in range(1,n):
        nx=(nd.binary_dilation(cur,structure=s8 if k%2 else None)&mask)|cur
        d[nx&~cur]=k*S;cur=nx
    return d
def world(sd,S,N,ox=0,oy=0,SC=2.5):
    P=int(1500/S);RAD=round(300/S);Y,X=np.mgrid[-P:N+P,-P:N+P]*float(S);X+=ox;Y+=oy
    ns=lambda wl,o:simplex(X/wl,Y/wl,sd+o)
    base=ns(3000*SC,0)+.1
    c1=base+.22*ns(2400,50);c2=c1+.2*ns(700,100);c=c2+.06*ns(180,200);land=c>0
    a1=abs(base)>.48;a2=abs(c1)>.26;a3=abs(c2)>.06
    calls=np.where(a1,1,np.where(a2,2,np.where(a3,3,4))).mean()
    dl=nd.distance_transform_edt(land)*S;inl=ss(.05,.6,base)
    coast=land&(dl<200+70*ns(1300,300));inn=land&~coast
    w=2*RAD+1;I=np.pad((~land).astype(np.int64).cumsum(0).cumsum(1),((1,0),(1,0)))
    f=np.ones(land.shape);f[RAD:-RAD,RAD:-RAD]=(I[w:,w:]-I[:-w,w:]-I[w:,:-w]+I[:-w,:-w])/w**2
    bw=100+45*ns(1500,2000)+12*ns(180,2050);patchok=coast&(f<.5*ss(-.8,-.2,ns(1600,400)));veg=patchok&(dl>bw);h0=.5+.45*ns(4000,500)+.3*(inl-.5)
    arid=h0<.27;grass=veg&~arid;core=patchok&(h0<.5)&(ns(3200,1900)+.1*ns(700,1950)>.2)
    inw=ss(150,700,dl);h=h0+.05+inw*(.25+.3*ns(1100,600));R=ns(1300,700);rf=ns(140,800);rocky=ss(-.15,.45,R)
    sea=ns(1000,900)>0;dist=flood(core,land,int(580/S),S)
    reach=np.where(inn,300*(1-.55*ss(.5,.7,h)),110)*rocky*(1+.3*rf)
    st=np.where(dist<reach,np.clip(1-dist/np.maximum(reach,1e-6),0,1),0)
    front=sea&coast&(dist<200+60*rf);st[front]=np.maximum(st[front],.8)
    back=~sea&coast&(dl<45+12*rf);st[back|(~sea&coast&~veg)]=0
    top0=((veg|front)&coast);grass=top0&~arid;top=top0&arid;sand=coast&~top0;rb=sand&(R+.3*ns(420,2100)+.08*rf>.42)
    # own mountain regions, away from the coast
    M=ss(.2,.68,.85*ns(4200,1500)+.2*R+.1*ns(500,1550)+.04*rf)*ss(450,1300,dl);hill=ns(3300,1600);hj=hill+.22*ns(800,1650)+.07*rf
    ramp=1-np.exp(-dl/900);H=np.where(land,ramp*(90+75*hill)+460*M+45*st,0)
    stt=np.maximum(st,np.where(inn&(M>.12),M,0))
    jw=h+.16*ns(1700,1700);J=inn&(h>=.6)
    cloud=J&(M>.33);swamp=J&(M<.03)&(hj<-.15)&(jw>.72)&(dl>300);light=J&~cloud&~swamp&(jw<.8)
    dense=J&~cloud&~swamp&~light;clear=(dense|light)&(ns(700,1800)+.12*rf>.76)
    # water
    shore=land&nd.binary_dilation(~land);seacl=shore&(st>0)&coast
    dw,ix=nd.distance_transform_edt(~land,return_indices=True);dw=dw*S
    wid=260+200*ns(1100,1000)+260*(.5-f);wid=np.where(rb,wid*.6,wid)
    wid=np.where(nd.maximum_filter(seacl,2*round(16/S)+1)&land,12,wid);wid=np.clip(wid,12,520)[ix[0],ix[1]]
    for _ in range(2):wid=nd.uniform_filter(wid,2*round(48/S)+1)
    drop=(60+260*ss(-.5,.6,ns(1500,1100)))*np.clip(wid/150,.35,1)
    dep=1+6*np.clip(dw/wid,0,1)**1.3+38*ss(0,1,(dw-wid)/drop)+70*ss(.15,.6,ns(2200,1200))*ss(0,1,(dw-wid-drop)/500)+85*ss(700,2600,dw)
    t=dw/wid;pf=ns(110,1400);ok=~land&(wid>140)&(ns(1700,1300)+1.2*(.5-h0)>.05)&(dw>32)
    coral=ok&(((t>.78)&(t<1.08)&(pf>-.45))|((t>.3)&(t<=.78)&(pf>.5)));dep=np.where(coral,np.minimum(dep,2),dep)
    im=np.zeros(land.shape+(3,));cols=np.array([(150,226,214),(96,204,204),(58,160,190),(38,112,160),(26,72,122),(8,22,52)],float)
    for q in range(3):im[...,q]=np.interp(dep,[0,3,8,20,46,170],cols[:,q])
    im[coral]=C['coral'];im[inn&(h<.29)]=C['scrub'];im[inn&(h>=.29)&(h<.6)]=C['mead']
    for k,m in(('light',light),('dense',dense),('swamp',swamp),('cloud',cloud),('clear',clear),('sand',sand),('rock',rb),('grass',grass),('scrub',top)):im[m]=C[k]
    sl=(slice(P,-P),)*2;D=dict(sand=sand,rb=rb,top=top,land=land,coast=coast,inn=inn,scrub=inn&(h<.29),mead=inn&(h>=.29)&(h<.6),light=light,dense=dense,swamp=swamp,cloud=cloud,clear=clear,J=J,seacl=seacl,shore=shore,st=stt,M=M,H=H,dl=dl,dep=dep,im=im)
    return {k:v[sl] for k,v in D.items()},calls
def draw(o,px,gap,rmin,rmax,line):
    n=o['im'].shape[0];k=px*2/n;big=Image.fromarray(o['im'].astype('uint8')).resize((px*2,px*2),Image.BICUBIC);dd=ImageDraw.Draw(big)
    for r_,y in enumerate(np.arange(gap,px*2,gap*2)):
        for x in np.arange(gap+(r_%2)*gap,px*2,gap*2):
            u,v=int(y/k),int(x/k);q=o['st'][u,v]
            if q>0:
                e=rmin+(rmax-rmin)*q;dd.ellipse((x-e,y-e,x+e,y+e),fill=(255,255,255) if o['inn'][u,v] else (25,20,25))
    for u,v in zip(*np.nonzero(o['seacl'])):
        x,y=(v+.5)*k,(u+.5)*k;dd.ellipse((x-line,y-line,x+line,y+line),fill=(170,20,30))
    return big.resize((px,px),Image.LANCZOS)
def width(m,S):
    l,n=nd.label(m)
    if not n:return 0
    d=nd.distance_transform_edt(m)*S*2;i=range(1,n+1);a=nd.sum(m,l,i);return round(np.average(nd.maximum(d,l,i),weights=a))
