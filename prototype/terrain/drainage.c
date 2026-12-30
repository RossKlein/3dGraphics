// Drainage map for ONE region, from noise and shore distance only. 64 m cells on a world-aligned grid.
#include <math.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#define CELL 64.0
#define CAP 2600.0
typedef const int*Perm;               // 512 entries per layer; swap simplex() for hash-based noise in the engine
enum{BASE,C2400,C700,C180,HILLS,MTN,ROCK,M500,FINE,V2300,V700,R620,R210,COAST,HUM,WET,JUN,BAS,CLR,NL};
static const double WL[NL]={7500,2400,700,180,3300,4200,1300,500,140,2300,700,620,210,1300,4000,1100,1700,800,700};
static double GX[16],GY[16];
static double simplex(double x,double y,Perm p){const double F=.36602540378443865,K=.21132486540518713;
 double s=(x+y)*F;long i=(long)floor(x+s),j=(long)floor(y+s);double t=(i+j)*K,x0=x-i+t,y0=y-j+t;int a=x0>y0,b=!a;double r=0;
 double X[3]={x0,x0-a+K,x0-1+2*K},Y[3]={y0,y0-b+K,y0-1+2*K};int I[3]={0,a,1},J[3]={0,b,1};
 for(int k=0;k<3;k++){double q=.5-X[k]*X[k]-Y[k]*Y[k];if(q>0){int g=p[((i+I[k])&255)+p[(j+J[k])&255]]&15;q*=q;r+=q*q*(GX[g]*X[k]+GY[g]*Y[k]);}}
 return r*99;}
static const int*P0;
static inline double n(int l,double x,double y){return simplex(x/WL[l],y/WL[l],P0+512*l);}
static inline double ss(double a,double b,double v){double t=(v-a)/(b-a);t=t<0?0:t>1?1:t;return t*t*(3-2*t);}
static int island(double x,double y,double*bs){double c=n(BASE,x,y)+.1;*bs=c;if(fabs(c)<=.48){c+=.22*n(C2400,x,y);if(fabs(c)<=.26){c+=.2*n(C700,x,y);if(fabs(c)<=.06)c+=.06*n(C180,x,y);}}return c>0;}
void land_at(const int*perm,int m,const double*x,const double*y,unsigned char*o){for(int k=0;k<16;k++){GX[k]=cos(k*M_PI/8);GY[k]=sin(k*M_PI/8);}P0=perm;double b;for(int i=0;i<m;i++)o[i]=island(x[i],y[i],&b);}
static double mountain(double x,double y,double d){double w=ss(450,1300,d);return w<=0?0:w*ss(.2,.68,.85*n(MTN,x,y)+.2*n(ROCK,x,y)+.1*n(M500,x,y)+.04*n(FINE,x,y));}
static double rough(double x,double y,double d,double M){return (1-exp(-d/900))*(90+75*n(HILLS,x,y))+460*M;}
static double hsh(int64_t a,int64_t b,int64_t k,int64_t sd){uint32_t v=(uint32_t)(a*374761393LL+b*668265263LL+k*2147483647LL+sd*1274126177LL);v=(v^(v>>13))*1274126177u;v^=v>>16;v*=2246822519u;return ((v^(v>>13))&0xffffff)/16777215.0;}
typedef struct{double h;int i;}N;
#define LT(a,b) ((a).h<(b).h||((a).h==(b).h&&(a).i<(b).i))   // ties: row-major order, same in every window
static void push(N*q,int*c,double h,int i){int k=(*c)++;N v={h,i};while(k){int p=(k-1)/2;if(!LT(v,q[p]))break;q[k]=q[p];k=p;}q[k]=v;}
static N pop(N*q,int*c){N r=q[0],l=q[--*c];int k=0;for(;;){int d=2*k+1;if(d>=*c)break;if(d+1<*c&&LT(q[d+1],q[d]))d++;if(!LT(q[d],l))break;q[k]=q[d];k=d;}q[k]=l;return r;}
static void edt(int w,const unsigned char*land,float*d){ // exact distance to water, capped
 double*g=malloc(sizeof(double)*w*w);for(int x=0;x<w;x++){double r=1e6;for(int y=0;y<w;y++){r=land[y*w+x]?r+1:0;g[y*w+x]=r;}r=1e6;for(int y=w-1;y>=0;y--){r=land[y*w+x]?r+1:0;if(r<g[y*w+x])g[y*w+x]=r;}}
 int*v=malloc(4*w);double*z=malloc(8*(w+1));for(int y=0;y<w;y++){double*f=g+y*w;int k=0;v[0]=0;z[0]=-1e18;z[1]=1e18;
  #define FF(q) (f[q]*f[q])
  for(int q=1;q<w;q++){double s;while(1){s=((FF(q)+(double)q*q)-(FF(v[k])+(double)v[k]*v[k]))/(2.0*q-2*v[k]);if(s<=z[k]&&k>0)k--;else break;}k++;v[k]=q;z[k]=s;z[k+1]=1e18;}
  k=0;for(int q=0;q<w;q++){while(z[k+1]<q)k++;double e=sqrt((double)(q-v[k])*(q-v[k])+FF(v[k]))*CELL;d[y*w+q]=e>CAP?CAP:e;}}
 free(g);free(v);free(z);}
// x0,y0: world cell index of the region corner. rc: region cells. tr: trace margin in cells.
// down[], fill[], ok[] cover the flood window (rc+2tr)^2. src: x,y,score,height,cell. Returns number of sources owned by the region.
int drainage(const int*perm,int64_t sd,int64_t x0,int64_t y0,int rc,int tr,int*down,float*fill,float*route,unsigned char*ok,double*src,int maxs){
 for(int k=0;k<16;k++){GX[k]=cos(k*M_PI/8);GY[k]=sin(k*M_PI/8);}P0=perm;
 int dp=(int)ceil(CAP/CELL)+1,w=rc+2*tr,W=w+2*dp;unsigned char*L=malloc(W*W);float*D=malloc(4*W*W);double b;
 for(int y=0;y<W;y++)for(int x=0;x<W;x++)L[y*W+x]=island((x0-tr-dp+x)*CELL,(y0-tr-dp+y)*CELL,&b);
 edt(W,L,D);
 double*fl=malloc(8*w*w);unsigned char*st=calloc(w*w,1);N*q=malloc(sizeof(N)*(w*w+8));int c=0;
 for(int y=0;y<w;y++)for(int x=0;x<w;x++){int i=y*w+x,I=(y+dp)*W+x+dp;double X=(x0-tr+x)*CELL,Y=(y0-tr+y)*CELL;down[i]=-1;ok[i]=0;
  if(!L[I]){fl[i]=-1;route[i]=-1;st[i]=1;ok[i]=1;push(q,&c,-1000,i);continue;}
  double d=D[I],M=mountain(X,Y,d),r=d/700;if(r>1)r=1;
  double h=.6*rough(X,Y,d,M)+r*(190*fabs(n(V2300,X,Y)+.25*n(V700,X,Y))+14*n(R620,X,Y)+7*n(R210,X,Y));if(h<.5)h=.5;route[i]=h;fl[i]=h;
  if(!x||!y||x==w-1||y==w-1){st[i]=1;ok[i]=0;push(q,&c,h,i);}}      // window edge = "unknown", at its own height
 static const int dx[8]={1,-1,0,0,1,1,-1,-1},dy[8]={0,0,1,-1,1,-1,1,-1};
 while(c){N e=pop(q,&c);int x=e.i%w,y=e.i/w;for(int k=0;k<8;k++){int a=x+dx[k],B=y+dy[k];if(a<0||B<0||a>=w||B>=w)continue;int j=B*w+a;if(st[j])continue;st[j]=1;down[j]=e.i;ok[j]=ok[e.i];double bb=e.h<-900?0:e.h;fl[j]=route[j]>bb?route[j]:bb+1e-6;push(q,&c,fl[j],j);}}
 for(int i=0;i<w*w;i++)fill[i]=fl[i];
 // pond candidates in the region plus a 900 m rim, so the "best within 900 m" rule is local
 double gx=x0*CELL,gy=y0*CELL,ge=rc*CELL;int cap=4096,m=0;double(*pc)[4]=malloc(sizeof(double)*4*cap);
 for(int64_t cy=(int64_t)floor((gy-900)/400);cy<=(int64_t)floor((gy+ge+900)/400);cy++)for(int64_t cx=(int64_t)floor((gx-900)/400);cx<=(int64_t)floor((gx+ge+900)/400);cx++){
  double X=(cx+.15+.7*hsh(cx,cy,1,sd))*400,Y=(cy+.15+.7*hsh(cx,cy,2,sd))*400;int ix=(int)((int64_t)floor(X/CELL+.5)-x0+tr),iy=(int)((int64_t)floor(Y/CELL+.5)-y0+tr);
  if(ix<0||iy<0||ix>=w||iy>=w)continue;int I=(iy+dp)*W+ix+dp;if(!L[I]||!island(X,Y,&b))continue;double d=D[I];if(d<200+70*n(COAST,X,Y))continue;
  double h0=.5+.45*n(HUM,X,Y)+.3*(ss(.05,.6,b)-.5),wet=h0+.05+ss(150,700,d)*(.25+.3*n(WET,X,Y));if(wet<.6)continue;
  double M=mountain(X,Y,d),H=rough(X,Y,d,M),pr=0;
  if(M>.33)pr=.6;else{double jw=wet+.16*n(JUN,X,Y),fi=n(FINE,X,Y);if(M<.03&&n(HILLS,X,Y)+.22*n(BAS,X,Y)+.07*fi<-.15&&jw>.72&&d>300)continue;
   if(n(CLR,X,Y)+.12*fi>.76)pr=.5;else if(jw>=.8)pr=.22;else continue;if(H<=115)continue;}
  if(hsh(cx,cy,3,sd)>=pr)continue;if(m<cap){pc[m][0]=X;pc[m][1]=Y;pc[m][2]=H+120*hsh(cx,cy,5,sd);pc[m][3]=H;m++;}}
 int ns=0;for(int i=0;i<m;i++){if(pc[i][0]<gx||pc[i][1]<gy||pc[i][0]>=gx+ge||pc[i][1]>=gy+ge)continue;int best=1;
  for(int j=0;j<m&&best;j++)if(j!=i){double ax=pc[i][0]-pc[j][0],ay=pc[i][1]-pc[j][1];if(ax*ax+ay*ay<=810000&&pc[j][2]>=pc[i][2])best=0;}
  if(best&&ns<maxs){int ix=(int)((int64_t)floor(pc[i][0]/CELL+.5)-x0+tr),iy=(int)((int64_t)floor(pc[i][1]/CELL+.5)-y0+tr);memcpy(src+5*ns,pc[i],32);src[5*ns+4]=iy*w+ix;ns++;}}
 free(L);free(D);free(fl);free(st);free(q);free(pc);return ns;}
