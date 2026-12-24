import ctypes,numpy as np,time
lib=ctypes.CDLL('./drainage.so');lib.drainage.argtypes=[ctypes.c_void_p]+[ctypes.c_int64]*3+[ctypes.c_int]*2+[ctypes.c_void_p]*5+[ctypes.c_int]
lib.land_at.argtypes=[ctypes.c_void_p,ctypes.c_int]+[ctypes.c_void_p]*3
OFF=[0,50,100,200,1600,1500,700,1550,800,3002,3003,3000,3001,300,500,600,1700,1650,1800]
def perms(sd):
    o=[]
    for k in OFF:p=np.random.default_rng(sd+k).permutation(256);o.append(np.r_[p,p])
    return np.array(o,np.int32)
RC=256;v=lambda a:a.ctypes.data
def dmap(sd,rx,ry,tr=64,rc=RC,pm=None):
    pm=perms(sd) if pm is None else pm;w=rc+2*tr
    dn=np.empty(w*w,np.int32);fl=np.empty(w*w,np.float32);rt=fl.copy();ok=np.empty(w*w,np.uint8);s=np.empty((400,5))
    x0,y0=rx*RC,ry*RC;t=time.perf_counter();n=lib.drainage(v(pm),sd,x0,y0,rc,tr,v(dn),v(fl),v(rt),v(ok),v(s),400);t=time.perf_counter()-t
    return dict(w=w,ox=x0-tr,oy=y0-tr,down=dn,fill=fl,route=rt,ok=ok,src=s[:n],t=t)
def trace(m,i):
    i=int(i);r=[i]
    while m['down'][i]>=0:i=int(m['down'][i]);r.append(i)
    r=np.array(r);return np.c_[r%m['w']+m['ox'],r//m['w']+m['oy']],r
def plen(c):return float(np.hypot(*np.diff(c,axis=0).T).sum()*64) if len(c)>1 else 0.
