from terrain_prototype import *
import ctypes
lib=ctypes.CDLL('./priority_flood.so');S=16;N=1250;VA=190;DIP=13;SPC=900
def hsh(a,b,k,sd):
    v=(int(a)*374761393+int(b)*668265263+k*2147483647+sd*1274126177)&0xffffffff
    v=((v^(v>>13))*1274126177)&0xffffffff;v^=v>>16;v=(v*2246822519)&0xffffffff;return ((v^(v>>13))&0xffffff)/0xffffff
def hydro(o,sd):
    Y,X=np.mgrid[0:N,0:N]*float(S);ns=lambda wl,k:simplex(X/wl,Y/wl,sd+k)
    L=o['land'];Hr=(.6*o['H']+(VA*np.abs(ns(2300,3002)+.25*ns(700,3003))+14*ns(620,3000)+7*ns(210,3001))*np.clip(o['dl']/700,0,1)).astype(np.float32);Hr[L]=np.maximum(Hr[L],.5)
    fill=np.empty((N,N),np.float32);down=np.empty((N,N),np.int32)
    lib.flood(N,Hr.ctypes.data_as(ctypes.c_void_p),L.astype(np.uint8).copy().ctypes.data_as(ctypes.c_void_p),fill.ctypes.data_as(ctypes.c_void_p),down.ctypes.data_as(ctypes.c_void_p))
    down=down.ravel()
    # one candidate pond per 400 m cell; jungle type sets the odds
    odds=[('cloud',.6,18,34),('swamp',.65,24,62),('clear',.5,18,40),('dense',.22,16,34),('light',.08,14,28),('mead',.05,14,28)]
    ponds=[]
    for cy in range(N*S//400):
        for cx in range(N*S//400):
            x=(cx+.15+.7*hsh(cx,cy,1,sd))*400;y=(cy+.15+.7*hsh(cx,cy,2,sd))*400;u,v=int(y/S),int(x/S)
            for k,p,a,b in odds:
                if o[k][u,v]:
                    if hsh(cx,cy,3,sd)<p:ponds.append(dict(x=x,y=y,u=u,v=v,k=k,r=a+(b-a)*hsh(cx,cy,4,sd),pr=o['H'][u,v]+120*hsh(cx,cy,5,sd),h=o['H'][u,v],src=False))
                    break
    def path(p):
        i=p['u']*N+p['v'];r=[i]
        while down[i]>=0:
            i=down[i];r.append(i)
            if not L.flat[i]:break
        return r
    cand=[p for p in ponds if (p['k']=='cloud' or (p['k'] in('dense','clear') and p['h']>115))]
    riv=[]
    for p in cand:   # local rule: best candidate within 900 m, so it needs no global sort
        if all(q is p or q['pr']<p['pr'] or (q['x']-p['x'])**2+(q['y']-p['y'])**2>SPC**2 for q in cand):
            r=path(p)
            if len(r)*S*1.2>1300:p['src']=True;riv.append(r)
    cnt=np.zeros(N*N,int);far=np.zeros(N*N)
    for r in riv:
        d=0
        for a,b in zip(r,r[1:]+[r[-1]]):
            cnt[a]+=1;far[a]=max(far[a],d);d+=S*(1.414 if abs(a-b) not in(1,N) else 1)
    wx=55*ns(430,3010);wy=55*ns(430,3011);done=set();segs=[]
    for r in sorted(riv,key=len,reverse=True):
        s=[]
        for i in r:
            s.append(i)
            if i in done:break
            done.add(i)
        s_=np.array(s);xy=np.c_[(s_%N+.5)*S,(s_//N+.5)*S].astype(float)
        sm=np.c_[nd.gaussian_filter1d(xy[:,0],3.2,mode='nearest'),nd.gaussian_filter1d(xy[:,1],3.2,mode='nearest')];sm[0]=xy[0];sm[-1]=xy[-1];tp=np.clip(np.arange(len(sm))/8,0,1);sm=sm+np.c_[wx.flat[s_],wy.flat[s_]]*tp[:,None]
        wd=14+22*np.sqrt(far[s_]/1000)*np.sqrt(np.maximum(cnt[s_],1))**.9;
        if L.flat[s[-1]] and segs and s[-1]!=r[-1]:
            al=np.concatenate([q[0] for q in segs]);sm[-1]=al[((al-sm[-1])**2).sum(1).argmin()]
        segs.append((sm,np.minimum(wd,130),s_,r))
    # lakes: filled dips a river runs through
    dip=(fill-Hr>DIP)&L;l,n=nd.label(dip);on=np.unique(l.ravel()[list(done)]) if done else [];lake=np.isin(l,[i for i in on if i]);
    rv=np.zeros((N,N),bool)
    if done:rv.flat[list(done)]=True
    rv&=L;return ponds,segs,lake,rv,cnt.reshape(N,N),riv,L
def green(o,rv,lake,ponds):
    w=rv|lake
    d=nd.distance_transform_edt(~w)*S;im=o['im'];sc=(o['scrub']|o['top']);im[sc&(d<150)]=C['mead'];im[(o['mead']|(sc&(d<60)))&(d<85)]=C['light']
WAT=(92,190,240)
def paint(o,h,px,x0,y0,span,sym,sd,dots):
    ponds,segs,lake,rv,cnt,riv,L=h;c=lambda a:a[int(y0/S):int((y0+span)/S),int(x0/S):int((x0+span)/S)]
    im=o['im'].copy();im[lake]=WAT
    sub={k:c(v) for k,v in dict(im=im,st=o['st'],inn=o['inn'],seacl=o['seacl']).items()}
    b=draw(sub,px*2,*dots);D=ImageDraw.Draw(b);k=px*2/span
    for xy,wd,s_,r in segs:
        p=(xy-[x0,y0])*k
        for (a,b_),q in zip(zip(p[:-1],p[1:]),wd):
            e=max(q*k,sym*2)/2;D.line([*a,*b_],fill=WAT,width=max(2,round(e*2)));D.ellipse((b_[0]-e,b_[1]-e,b_[0]+e,b_[1]+e),fill=WAT)
    for p in ponds:
        x,y=(p['x']-x0)*k,(p['y']-y0)*k;e=max(p['r']*k,sym*3.2);t=np.linspace(0,2*np.pi,24,endpoint=False);a=hsh(p['u'],p['v'],7,sd)*6
        e2=e*(1+.22*np.sin(2*t+a)+.12*np.sin(3*t+2*a))
        if p['src']:
            z=e+sym*3.2;D.ellipse((x-z,y-z,x+z,y+z),fill=(255,236,90),outline=(60,50,0),width=max(1,int(sym)))
        D.polygon([(x+q*np.cos(w),y+q*np.sin(w)) for q,w in zip(e2,t)],fill=WAT if not p['src'] else (40,130,210))
    for xy,wd,s_,r in segs:
        i=s_[-1]
        if not L.flat[i] and nd.binary_dilation(o['seacl'],s8,iterations=2).flat[i]:
            x,y=(xy[-1]-[x0,y0])*k;e=sym*6;D.polygon([(x,y-e),(x-e,y+e),(x+e,y+e)],fill='white',outline='black')
    return b.resize((px,px),Image.LANCZOS)
if __name__=='__main__':
    pc=lambda a,b:round(100*a.sum()/max(1,b.sum()))
    for sd in(1,2,4,5):
        o,_=world(sd,S,N);h=hydro(o,sd);ponds,segs,lake,rv,cnt,riv,L=h
        ln=[len(r)*S*1.2/1000 for r in riv];mouth={r[-1] for r in riv if not L.flat[r[-1]]};wf=sum(nd.binary_dilation(o['seacl'],s8,iterations=2).flat[i] for i in mouth)
        ex=sum(bool(L.flat[r[-1]]) for r in riv)
        print(sd,'ponds',len(ponds),{k:sum(p['k']==k for p in ponds) for k in('cloud','dense','clear','swamp','light','mead')},'sources',len(riv),'mouths',len(mouth),'offmap',ex,'len km med %.1f max %.1f'%(np.median(ln),max(ln)),
          'max mouth width',round(max(w.max() for _,w,_,_ in segs)),'median',round(np.median([w[-1] for _,w,s,_ in segs if not L.flat[s[-1]]])),'lakes',nd.label(lake)[1],'lake ha',round(lake.sum()*256/1e4),'biggest',round(max(np.bincount(nd.label(lake)[0].ravel())[1:],default=0)*256/1e4),'thru swamp',sum(any(o['swamp'].flat[i] for i in r) for r in riv),'waterfalls',wf,'srcH',round(np.mean([p['h'] for p in ponds if p['src']])))
        green(o,rv,lake,ponds)
        if sd==1:
            a=paint(o,h,1200,0,0,20000,1.15,sd,(14*2,2.4,6,4));a.save('r_full.png');import pickle;pickle.dump((o,h),open('r1.pkl','wb'))
