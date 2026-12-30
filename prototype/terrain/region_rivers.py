"""What one region does to get its rivers: read 9 drainage maps, merge into one network, set widths, smooth."""
from drainage_map import *
RM=16384.
def region_rivers(sd,rx,ry,maps):
    """maps(x,y) -> cached drainage map. Returns {cell:(next_cell,width_m)} plus smoothed points and lake cells."""
    down={};km={};cnt={};lake=set()
    for ax in(-1,0,1):
        for ay in(-1,0,1):
            m=maps(rx+ax,ry+ay);w=m['w'];rset=set()
            for s in m['src']:
                i=int(s[4])
                if not m['ok'][i]:continue
                c,r=trace(m,i)
                if plen(c)<1300:continue
                d=0.
                for k,p in enumerate(map(tuple,c.tolist())):
                    cnt[p]=cnt.get(p,0)+1;km[p]=max(km.get(p,0.),d)
                    if k+1<len(c):
                        q=tuple(c[k+1].tolist());down[p]=q;d+=64*((p[0]-q[0])**2+(p[1]-q[1])**2)**.5
                    rset.add(int(r[k]))
            dip=(m['fill']-m['route']>13)&(m['route']>0);todo=[i for i in rset if dip[i]];seen=set(todo)
            while todo:                                   # whole filled dip a river runs through
                i=todo.pop();lake.add((i%w+m['ox'],i//w+m['oy']))
                for o in(1,-1,w,-w):
                    j=i+o
                    if 0<=j<w*w and dip[j] and j not in seen:seen.add(j);todo.append(j)
    width={p:min(130.,14+22*(km[p]/1000)**.5*cnt[p]**.45) for p in cnt}
    return down,width,lake
def smooth(down,sd,noise):
    """A point depends only on cells DOWNSTREAM of it, so every river sharing a stretch gets the same line."""
    pos={};src=set(down)-set(down.values())
    P=list(set(down)|set(down.values()));A=np.array(P,float)*64
    dx=55*noise(A[:,0]/430,A[:,1]/430,sd+3010);dy=55*noise(A[:,0]/430,A[:,1]/430,sd+3011);D=dict(zip(P,np.c_[dx,dy]))
    for p in P:
        q=p;s=np.zeros(2);W=0.
        for wt in(1.,1.,.7,.4):
            s+=wt*np.array(q)*64;W+=wt
            if q not in down:break
            q=down[q]
        pos[p]=s/W+D[p]
    return pos
