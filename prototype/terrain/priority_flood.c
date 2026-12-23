#include <stdlib.h>
#include <string.h>
// priority flood from sea/border: fill[] = height with dips filled, down[] = next cell toward the sea
typedef struct{float h;int i;}N;static N*q;static int n;
static void push(float h,int i){int k=n++;while(k){int p=(k-1)/2;if(q[p].h<=h)break;q[k]=q[p];k=p;}q[k].h=h;q[k].i=i;}
static N pop(){N r=q[0],l=q[--n];int k=0;for(;;){int c=2*k+1;if(c>=n)break;if(c+1<n&&q[c+1].h<q[c].h)c++;if(q[c].h>=l.h)break;q[k]=q[c];k=c;}q[k]=l;return r;}
void flood(int w,const float*H,const unsigned char*land,float*fill,int*down){int m=w*w;q=malloc(sizeof(N)*(m+8));n=0;char*s=calloc(m,1);
 static const int dx[8]={1,-1,0,0,1,1,-1,-1},dy[8]={0,0,1,-1,1,-1,1,-1};
 for(int i=0;i<m;i++){int x=i%w,y=i/w;down[i]=-1;fill[i]=H[i];if(!land[i]||!x||!y||x==w-1||y==w-1){s[i]=1;push(land[i]?H[i]:-1e3f,i);}}
 while(n){N c=pop();int x=c.i%w,y=c.i/w;for(int k=0;k<8;k++){int a=x+dx[k],b=y+dy[k];if(a<0||b<0||a>=w||b>=w)continue;int j=b*w+a;if(s[j])continue;s[j]=1;down[j]=c.i;float base=c.h<-900?0:c.h;fill[j]=H[j]>base?H[j]:base+1e-4f;push(fill[j],j);}}
 free(q);free(s);}
