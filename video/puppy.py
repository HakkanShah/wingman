"""Makes the puppy the mark turns into: res/raw/puppy_mesh.bin, in the order of Part in Puppy.kt. Takes about a minute.

Everything is a sum of round volumes, given as distances: ell an ellipsoid, cap a rod with round ends, su a soft union.
The two halves of the W and the head and the body each get a second shape, half way between the two, where they meet.
"""
import numpy as np,struct
from pathlib import Path
from skimage.measure import marching_cubes
from scipy.spatial import cKDTree
from scipy.ndimage import map_coordinates,gaussian_filter
RAW=Path(__file__).resolve().parent.parent/'app/src/main/res/raw'
R=lambda a:np.array(a,float)
def ell(p,c,r,rot=None):
    q=p-R(c)
    if rot is not None:q=q@rot
    r=R(r);k0=np.linalg.norm(q/r,axis=-1);k1=np.linalg.norm(q/r**2,axis=-1);return k0*(k0-1)/np.maximum(k1,1e-6)
def cap(p,a,b,ra,rb):
    a,b=R(a),R(b);t=np.clip(((p-a)@(b-a))/((b-a)@(b-a)),0,1);return np.linalg.norm(p-a-t[...,None]*(b-a),axis=-1)-(ra+(rb-ra)*t)
def su(k,*d):
    o=d[0]
    for e in d[1:]:
        h=np.maximum(k-abs(o-e),0)/k;o=np.minimum(o,e)-h*h*k/4
    return o
def rz(a):c,s=np.cos(a),np.sin(a);return np.array([[c,-s,0],[s,c,0],[0,0,1.]])
def rx(a):c,s=np.cos(a),np.sin(a);return np.array([[1.,0,0],[0,c,-s],[0,s,c]])
def curve(p,pts,rs,k=4):return su(k,*[cap(p,pts[i],pts[i+1],rs[i],rs[i+1]) for i in range(len(pts)-1)])

S2=lambda p:np.stack([abs(p[...,0]),p[...,1],p[...,2]],-1)
def skull(p):
    q=S2(p)
    d=su(13,ell(p,(0,19,0),(34,28,27.5)),ell(q,(18,5,8),(16,13.5,14.5)))
    d=su(8,d,ell(p,(0,3.5,20),(13,8.5,12.5)));d=su(4.5,d,ell(q,(4.7,1.4,26.6),(7.2,5.9,7.2)))
    return su(4,d,ell(p,(0,-7,20.5),(8.8,6.4,10)))
def ears(p):
    q=S2(p);return su(10,cap(q,(25,37,-3),(37,34,0),8,8),ell(q,(43,11.5,4),(6,20.5,13.2),rz(.07)))
head=skull
def trunk(p):
    q=S2(p);d=su(10,ell(p,(0,-31,-8),(21,19,20)),ell(p,(0,-20,2),(17,15,14.5)));d=su(7,d,ell(q,(17.5,-41,-2),(10.5,11,16)))
    return su(5,d,ell(p,(0,-21,12),(10,11.5,7)))
def hind(p):
    q=S2(p);return su(2.2,ell(q,(22.5,-48.6,10),(8.4,5.8,11)),*[ell(q,(22.5+x+1,-50,19.5+z),(3.5,4,4.5)) for x,z in((-5,0),(0,1),(5,-1))])
def arm(sd):
    def f(p):
        q=p*R((sd,1,1));l=cap(q,(9.3,-25,7.5),(10.6,-45,14.5),8.8,7.4);a=su(2.2,ell(q,(10.8,-47.6,18),(9,6.4,9)),*[ell(q,(10.8+x,-49.3,25+z),(3.7,4.5,4.6)) for x,z in((-5.2,-.8),(0,.6),(5.2,-.8))]);return su(3,l,a)
    return f
def ear1(sd):return lambda p:(lambda q:su(10,cap(q,(24,36.5,-3),(36,34.5,0),7.5,8),ell(q,(43,11,4),(6.2,20.5,13.4),rz(.07))))(p*R((sd,1,1)))
hair=lambda p:su(3,curve(p,[(2,42,2),(4,49,4),(9,53,7),(13,53,9)],[6,4.6,2.6,.8],4),curve(p,[(-3,42,1),(-4,49,3),(-1,54.5,6),(3,56.5,8)],[5.5,4,2.2,.7],4))
TP=[(0,-39,-22),(0,-39,-33),(0,-33,-42),(0,-23,-47),(0,-12,-47.5),(0,-2,-44),(0,5,-38.5)]
tail=lambda p:curve(p,TP,[7,7.4,8,8.5,8,5.8,1.6],9)
body=lambda p:su(3,trunk(p),hind(p))
def on(x,y,f=skull):
    z=np.linspace(70,-20,3000);q=np.stack([np.full(3000,x),np.full(3000,y),z],-1);d=f(q);return z[np.nonzero(d<0)[0][0]]
EX,EY=16.2,12.6;ez=on(EX,EY);nz=on(0,7.6)
nose=lambda p:su(4,ell(p,(0,8.7,nz+.5),(5.5,3.2,3.8)),ell(p,(0,6.8,nz+.9),(3.1,2.7,3.1)))
# W halves as distance fields
b=(RAW/'mark_mesh.bin').read_bytes();o=0;W=[]
for i in range(2):
    n,c=struct.unpack_from('<ii',b,o);o+=8;v=np.frombuffer(b,'<i2',n*6,o).reshape(n,6).astype(float);o+=n*12;f=np.frombuffer(b,'<u2',c,o).reshape(-1,3);o+=c*2
    W.append((v[:,:3]/256,v[:,3:]/32767,f))
H=1.0;lo=R([-75,-65,-60]);sh=np.array([150,130,120])
G=np.stack(np.meshgrid(*[lo[i]+H*np.arange(sh[i]) for i in range(3)],indexing='ij'),-1)
def field(v,nr,f):
    u=np.random.default_rng(1).dirichlet([1,1,1],size=(len(f),24));P=(v[f][:,None]*u[...,None]).sum(2).reshape(-1,3);N=(nr[f][:,None]*u[...,None]).sum(2).reshape(-1,3)
    d,i=cKDTree(P).query(G.reshape(-1,3),workers=-1);q=G.reshape(-1,3)-P[i];return gaussian_filter((d*np.sign((q*N[i]).sum(-1)+1e-9)).reshape(sh),1.6)
F=[field(*w) for w in W]
def samp(F,p):
    return map_coordinates(F,((p-lo)/H).T,order=1,mode='nearest')
def grad(fn,p,e=.6):
    g=np.stack([fn(p+R(d)*e)-fn(p-R(d)*e) for d in np.eye(3)],-1)/(2*e);return g
def mesh(fn,h):
    # bounds by a coarse look
    d=fn(G);ix=np.argwhere(d<2.5);a=lo+H*ix.min(0)-3;bb=lo+H*ix.max(0)+3;s=np.ceil((bb-a)/h).astype(int)+1
    g=np.stack(np.meshgrid(*[a[i]+h*np.arange(s[i]) for i in range(3)],indexing='ij'),-1);v,f,_,_=marching_cubes(fn(g),0,spacing=(h,)*3);v=v+a
    for _ in range(3):
        g=grad(fn,v,.3);v=v-(fn(v)[:,None]*g/np.maximum((g*g).sum(1,keepdims=True),.05))
    n=grad(fn,v,.3);n/=np.linalg.norm(n,axis=1,keepdims=True)
    t=v[f];cr=np.cross(t[:,1]-t[:,0],t[:,2]-t[:,0]);
    if (cr*n[f[:,0]]).sum()<0:f=f[:,::-1]
    return v,n,f
def advect(v,f0,f1,shift,steps=10):
    """v on f0=0; walk to the half-way shape. shift: from f0's middle to f1's."""
    x=v.copy()
    for k in range(1,steps+1):
        t=.5*k/steps;x=x+shift*.5/steps
        fn=lambda p:(1-t)*f0(p-shift*t)+t*f1(p+shift*(1-t))
        for _ in range(4):
            g=grad(fn,x,1.);d=fn(x)[:,None]*g/np.maximum((g*g).sum(1,keepdims=True),.15);l=np.linalg.norm(d,axis=1,keepdims=True);x=x-d*np.minimum(1,2.5/np.maximum(l,1e-6))
    n=grad(fn,x,3.);n/=np.maximum(np.linalg.norm(n,axis=1,keepdims=True),1e-6);print('left over',abs(fn(x)).max().round(2),abs(fn(x)).mean().round(3));return x,n

whole=lambda p:np.min([head(p),body(p),nose(p),ears(p),arm(1)(S2(p)),tail(p),hair(p)],axis=0)
def occ(v,n):
    o=np.zeros(len(v))
    for h,w in((1.5,.18),(3.5,.24),(7,.28),(13,.26)):o+=w*np.clip((h-whole(v+n*h))/h,0,1)
    return np.clip(1-1.25*o,.12,1)
out=[]
def add(name,color,v,n,f,v2=None,n2=None,mask=None,bone=None,ao=None):
    v2=v if v2 is None else v2;n2=n if n2 is None else n2;z=np.zeros(len(v));mask=z-9 if mask is None else mask;bone=z if bone is None else bone;ao=z+1 if ao is None else ao
    out.append(dict(name=name,color=color,d=np.concatenate([v,n,v2,n2,mask[:,None],ao[:,None],bone[:,None]],1).round(3).ravel().tolist(),f=f.astype(int).ravel().tolist()));print(name,len(v),len(f))
cl=lambda x:np.clip(x,0,1)
def hmask(v):return np.maximum(-ell(v,(18,17.5,24),(13,16,16),rz(-.25)),-9)
def bmask(v):
    q=S2(v);return np.minimum(np.clip(ell(v,(0,-24,17),(12.5,18,15)),-9,9),np.where(v[:,2]>-22,np.where((q[:,0]>17)|(v[:,2]>3),v[:,1]+43.5,9),9))
def amask(v):return np.clip(v[:,1]+43.2,-9,9)
def tmask(v):return np.where(v[:,2]<-34,-(v[:,1]+11.5),9)
def smooth(x):x=cl(x);return x*x*(3-2*x)
def ebone(v):return smooth((abs(v[:,0])-24)/15)+cl((30-v[:,1])/30)*.9
def abone(v):return smooth((-22-v[:,1])/14)
def tbone(v):
    P=R(TP);L=np.cumsum([0]+[np.linalg.norm(P[i+1]-P[i]) for i in range(6)]);w=0;t=0
    for i in range(6):
        d=P[i+1]-P[i];u=cl(((v-P[i])@d)/(d@d));r=np.linalg.norm(v-P[i]-u[:,None]*d,axis=1);k=np.exp(-r*r/18);w=w+k;t=t+k*(L[i]+u*(L[i+1]-L[i]))/L[-1]
    return cl(t/np.maximum(w,1e-9)*1.15-.1)*3
def tube(pts,rs,closed=False,m=12):
    """A smooth round line through the points."""
    P=R(pts);n=len(P);rs=np.broadcast_to(rs,(n,)).astype(float);T=np.roll(P,-1,0)-np.roll(P,1,0)
    if not closed:T[0]=P[1]-P[0];T[-1]=P[-1]-P[-2]
    T/=np.linalg.norm(T,axis=1,keepdims=True);A=np.cross(T,R((0.01,.02,1)) if not closed else R((0,1,0)));A/=np.linalg.norm(A,axis=1,keepdims=True);B=np.cross(T,A);a=np.arange(m)*2*np.pi/m
    N=np.cos(a)[None,:,None]*A[:,None]+np.sin(a)[None,:,None]*B[:,None];V=(P[:,None]+N*rs[:,None,None]).reshape(-1,3);N=N.reshape(-1,3);f=[]
    for i in range(n if closed else n-1):
        for k in range(m):p,q=i*m+k,i*m+(k+1)%m;p2,q2=((i+1)%n)*m+k,((i+1)%n)*m+(k+1)%m;f+=[[p,q,p2],[q,q2,p2]]
    if not closed:
        for e,(i,t) in enumerate(((0,-T[0]),(n-1,T[-1]))):
            c=len(V);V=np.vstack([V,P[i]+t*rs[i]*.8]);N=np.vstack([N,t])
            for k in range(m):f.append([i*m+k,i*m+(k+1)%m,c])
    f=np.array(f);t=V[f];cr=np.cross(t[:,1]-t[:,0],t[:,2]-t[:,0]);fl=(cr*N[f].sum(1)).sum(1)<0;f[fl]=f[fl][:,::-1];return V,N,f
from scipy.interpolate import CubicSpline
def line(xy,n=26,f=skull,out=.1):
    xy=R(xy);u=np.linspace(0,1,len(xy));c=CubicSpline(u,xy);q=c(np.linspace(0,1,n));z=np.array([on(x,y,f) for x,y in q]);z=gaussian_filter(z,1.);return np.c_[q,z+out]
P=[head,body];C=[R((-2,14,4)),R((0,-30,-6))]
for i,nm in enumerate(('head','body')):
    wf=lambda p,i=i:samp(F[i],p);cw=(W[i][0].min(0)+W[i][0].max(0))/2;s=C[i]-cw
    v,n,f=W[i];x,nn=advect(v,wf,P[i],s);add('w'+nm,'wr'[i],v,n,f,x,nn)
    v,n,f=mesh(P[i],2.6);x,nn=advect(v,P[i],wf,-s,14);add(nm,'w',v,n,f,x,nn,(hmask,bmask)[i](v),None,occ(v,n))
# a lid is half a shell, open below; its edge is dark
def lidm():
    th=np.linspace(0,np.pi,17);ph=np.linspace(0,np.pi,17);v=np.array([[np.cos(t),np.sin(t)*np.sin(q),np.sin(t)*np.cos(q)] for q in ph for t in th]);n=v.copy();f=[]
    for i in range(16):
        for j in range(16):
            k=i*17+j;f+=[[k,k+1,k+17],[k+1,k+18,k+17]]
    f=np.array(f);t=v[f];cr=np.cross(t[:,1]-t[:,0],t[:,2]-t[:,0]);fl=(cr*t.mean(1)).sum(1)<0;f[fl]=f[fl][:,::-1];q=np.repeat(ph,17);return v,n,f,q
v,n,f,q=lidm();add('lid','w',v,n,f,mask=q)
def ball(): v,f,_,_=marching_cubes(np.linalg.norm(np.stack(np.meshgrid(*[np.linspace(-1.2,1.2,17)]*3,indexing='ij'),-1),axis=-1),1.0,spacing=(.15,)*3);v=v-1.2;v/=np.linalg.norm(v,axis=1,keepdims=True);t=v[f];cr=np.cross(t[:,1]-t[:,0],t[:,2]-t[:,0]);return v,v,(f if (cr*t.mean(1)).sum()>0 else f[:,::-1])
v,n,f=ball();add('ball','k',v,n,f)
add('nose','k',*mesh(nose,1.))
x=mesh(hair,1.5);add('hair','w',*x,ao=cl(occ(x[0],x[1])+.25))
LIP=[(0,4.6),(0,1.4),(.45,-1.1),(2.3,-3.2),(4.9,-3.7),(7.4,-2.5),(9.3,-.3)]
for sd,a in((-1,'L'),(1,'R')):
    x=mesh(ear1(sd),2.5);add('ear'+a,'r',*x,bone=ebone(x[0]),ao=occ(x[0],x[1]))
    x=mesh(arm(sd),2.3);add('arm'+a,'w',*x,mask=amask(x[0]),bone=abone(x[0]),ao=occ(x[0],x[1]))
    add('lip'+a,'b',*tube(line([(sd*x,y) for x,y in LIP],out=.45),np.r_[np.full(18,.62),np.linspace(.62,.3,8)]))
    for nm,up in(('joy',1),('nap',-1)):
        l=[(sd*EX+x*7,EY-1+up*(5*(1-abs(x)**2)-2.2)) for x in np.linspace(-1,1,9)];add(nm+a,'b',*tube(line(l,24,out=.2),np.r_[np.linspace(.45,1.1,8),np.full(8,1.1),np.linspace(1.1,.45,8)]))
def grid(V,flip=False):
    a,b,_=V.shape;i=np.arange(a*b).reshape(a,b);f=np.concatenate([np.stack([i[:-1,:-1],i[1:,:-1],i[:-1,1:]],-1).reshape(-1,3),np.stack([i[1:,:-1],i[1:,1:],i[:-1,1:]],-1).reshape(-1,3)]);v=V.reshape(-1,3)
    if flip:f=f[:,::-1]
    t=v[f];c=np.cross(t[:,1]-t[:,0],t[:,2]-t[:,0]);n=np.zeros_like(v)
    for k in range(3):np.add.at(n,f[:,k],c)
    return v,n/np.maximum(np.linalg.norm(n,axis=1,keepdims=True),1e-9),f
# the open mouth: from the lips down; its second shape is shut
cs=CubicSpline([x for x,_ in LIP[2:]],[y for _,y in LIP[2:]]);U=np.linspace(-1,1,29);O=[];K=[]
for u in U:
    x=7.*u;top=float(cs(max(abs(x),.45)));bot=min(top,-2.9-8.3*(1-abs(u)**2.4)**.62);o=[];k=[]
    for w in np.linspace(0,1,13):
        y=top+(bot-top)*w;o.append((x,y,on(x,y)+.55));k.append((x,top-.05*w,on(x,top)+.02))
    O.append(o);K.append(k)
v,n,f=grid(R(O));
if n[:,2].mean()<0:v,n,f=grid(R(O),True)
add('mouth','m',v,n,f,R(K).reshape(-1,3),n)
# the tongue lies over the lip, thin at the rim, with a fold along its middle
mz=on(0,-9);Z=CubicSpline([0,.3,.6,1],[(-6.4,on(0,-6.4)-1.6),(-9.2,mz+1.0),(-12.6,mz+2.),(-17.4,mz+1.5)]);V=[]
for t in np.linspace(0,1,22):
    y,z=Z(t);dy,dz=Z(t,1);l=np.hypot(dy,dz);ny,nz_=dz/l,-dy/l
    e=max(0,1-max(0,(t-.45)/.55)**2.4)**.5;w=(3.9+.7*np.sin(np.pi*t))*e+.02;h=1.35*(.35+.65*e)*(e>.05)+.02;ro=[]
    for a in np.linspace(0,2*np.pi,25):
        x=w*np.sin(a);o=h*np.cos(a);o-=(.75*np.exp(-(x/.8)**2)*e*cl(1.15-t)*(np.cos(a)>0));ro.append((x,y+ny*o,z+nz_*o))
    V.append(ro)
v,n,f=grid(R(V))
if (n*(v-v.mean(0)))[:,2].mean()<0:v,n,f=grid(R(V),True)
add('tongue','t',v,n,f)
x=mesh(tail,2.5);add('tail','w',*x,mask=tmask(x[0]),bone=tbone(x[0]),ao=occ(x[0],x[1]))
ring=[]
for a in np.arange(56)*2*np.pi/56:
    t=np.linspace(4,40,1500);y=-15.5+0*t;q=np.stack([t*np.sin(a),y-.17*t*np.cos(a),t*np.cos(a)],-1);d=trunk(q);k=np.nonzero(d<.9)[0][-1];ring.append(q[k])
ring=R(ring);add('collar','r',*tube(ring,2.2,True,14));tg=ring[0]

ORDER='whead wbody head body armL armR tail earL earR hair collar ball lid nose lipL lipR joyL joyR napL napR mouth tongue'.split()
MORPH={'whead','wbody','head','body','mouth'};D={o['name']:o for o in out};w=open(RAW/'puppy_mesh.bin','wb')
# These stand in PuppyLook as well.
print('eyes',ez,'mouth',on(0,-6.4),'tag',tg[1]-6.2,tg[2]+2.6)
for nm in ORDER:
    o=D[nm];d=np.array(o['d']).reshape(-1,15);f=np.array(o['f'],'<u2');m=nm in MORPH
    P_=lambda x:np.clip(np.round(x*256),-32767,32767).astype('<i2');N_=lambda x:np.clip(np.round(x*32767),-32767,32767).astype('<i2');B=lambda x:np.clip(np.round(x),0,255).astype('u1')
    rec=[P_(d[:,0:3]).view('u1').reshape(-1,6),B(d[:,13:14]*255),B(d[:,14:15]*85),N_(d[:,3:6]).view('u1').reshape(-1,6),np.clip(np.round(d[:,12:13]*1024),-32767,32767).astype('<i2').view('u1').reshape(-1,2)]
    if m:z=np.zeros((len(d),2),'u1');rec+=[P_(d[:,6:9]).view('u1').reshape(-1,6),z,N_(d[:,9:12]).view('u1').reshape(-1,6),z]
    b=np.concatenate(rec,1).tobytes();w.write(struct.pack('<iii',len(d),len(f),int(m))+b+f.tobytes())
w.close()
