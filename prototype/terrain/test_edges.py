"""Checks that a region's rivers match one big map: directions, widths, lines and lakes."""
import functools
from region_rivers import *
from terrain_prototype import simplex
riv=wbad=pbad=dbad=lk=lbad=0;cross=0
for sd in(1,2,4,5):
    pm=perms(sd);maps=functools.lru_cache(None)(lambda x,y:dmap(sd,x,y,pm=pm))
    for rx in range(-2,2):
        for ry in range(-2,2):
            a=region_rivers(sd,rx,ry,maps);pa=smooth(a[0],sd,simplex)
            big=dmap(sd,rx-1,ry-1,rc=3*RC,pm=pm);empty=dict(big,src=big['src'][:0])
            b=region_rivers(sd,rx,ry,lambda x,y:big if (x,y)==(rx,ry) else empty);pb=smooth(b[0],sd,simplex)
            inr=lambda p:p[0]//RC==rx and p[1]//RC==ry
            A={p for p in a[1] if inr(p)};B={p for p in b[1] if inr(p)};riv+=len(A|B);dbad+=len(A^B)
            for p in A&B:
                wbad+=abs(a[1][p]-b[1][p])>1e-9;pbad+=not np.allclose(pa[p],pb[p]);dbad+=a[0].get(p)!=b[0].get(p)
                cross+=p in a[0] and not inr(a[0][p])
            LA={p for p in a[2] if inr(p)};LB={p for p in b[2] if inr(p)};lk+=len(LA|LB);lbad+=len(LA^LB)
print('regions 64 | river cells',riv,'| rivers leaving a region',cross,'| wrong direction',dbad,'width',wbad,'line',pbad,'| lake cells',lk,'wrong',lbad)
