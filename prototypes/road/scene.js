function createRoadScene(canvas,env) {
"use strict";
const gl=canvas.getContext("webgl",{alpha:false,preserveDrawingBuffer:true,antialias:true});
if(!gl)throw Error("WebGL 1");
function shader(v,f,attrs){
 let p=gl.createProgram();
 for(let [kind,s] of [[gl.VERTEX_SHADER,v],[gl.FRAGMENT_SHADER,f]]){
 const h=gl.createShader(kind);gl.shaderSource(h,"precision highp float;\n"+s);gl.compileShader(h);
 if(!gl.getShaderParameter(h,gl.COMPILE_STATUS))throw Error(gl.getShaderInfoLog(h));gl.attachShader(p,h);gl.deleteShader(h);}
 attrs.forEach((n,i)=>gl.bindAttribLocation(p,i,n));gl.linkProgram(p);
 if(!gl.getProgramParameter(p,gl.LINK_STATUS))throw Error(gl.getProgramInfoLog(p));return p;
}
const common=`
uniform vec3 eye,side,up,front;uniform vec2 zoom;uniform vec4 weather;uniform float t;
float hash(vec2 p){vec3 a=fract(p.xyx*vec3(.1031,.103,.0973));a+=dot(a,a.yzx+33.33);return fract((a.x+a.y)*a.z);}
float n(vec2 p){vec2 a=floor(p),b=fract(p);b=b*b*(3.-2.*b);
return mix(mix(hash(a),hash(a+vec2(1,0)),b.x),mix(hash(a+vec2(0,1)),hash(a+vec2(1)),b.x),b.y);}
const vec3 sun=vec3(.375,.281,-.883);
vec3 air(vec3 d){
vec3 h=mix(vec3(.865,.765,.657),vec3(1.,.831,.534),pow(max(dot(d,sun),0.),5.));
return mix(mix(mix(h,vec3(.595,.66,.682),weather.x),vec3(.782,.831,.872),weather.z),vec3(.128,.18,.265),weather.y);}
`;
const sky=shader("attribute vec2 a;varying vec2 q;void main(){q=a;gl_Position=vec4(q,0.,1.);}",common+`
varying vec2 q;void main(){
vec3 d=normalize(front+side*q.x/zoom.x+up*q.y/zoom.y);float a=max(0.,d.y);
vec3 h=air(d),high=mix(mix(vec3(.195,.398,.538),vec3(.33,.424,.49),weather.x+weather.z),vec3(.01,.024,.067),weather.y);
vec3 c=mix(h,high,smoothstep(-.07,.63,a));float noon=max(dot(sun,d),0.);
c+=vec3(1.,.54,.16)*weather.w*pow(noon,13.)*.6;
float m=dot(normalize(vec3(.83,.33,-.51)),d);
c+=weather.y*(vec3(.17,.21,.25)*pow(max(0.,m),24.)+vec3(.81,.82,.77)*smoothstep(.9996,.99968,m));
vec2 p=d.xz/(a+.096)+vec2(t*.006,0.);
float cloud=.55*n(p)+.28*n(p*2.8)+.12*n(p*6.)+.05*n(p*14.);
vec3 vapor=mix(high*.8+h*.25,mix(vec3(.99,.847,.679),vec3(.451,.472,.52),smoothstep(.39,.81,cloud)),weather.w);
c=mix(c,vapor,smoothstep(.429,.732,cloud)*smoothstep(.02,.21,a)*.78);
c+=vec3(1.,.9,.61)*smoothstep(.99921,.99943,noon)*weather.w;
for(int i=0;i<3;i++){
float k=float(i);vec2 b=d.xz/(length(d.xz)+.0001)*(6.+3.*k)+k*24.;
float ridge=.055+.173*n(b)+.075*n(b*3.2)+.018*n(b*14.)-.073*k;
vec2 slope=b*1.56+vec2(12.,-16.)*d.y;
float rock=.69*n(slope)+.31*n(slope*2.72);
vec3 face=mix(vec3(.385,.437,.462),vec3(.57,.62,.661),rock*.42);
float cap=smoothstep(.123,.223,ridge)*smoothstep(.064,.19,d.y);
float ice=cap*(1.-smoothstep(.011,.034,(ridge-d.y)-.068*(rock-.48)));
face=mix(face,vec3(1.,.875,.714),.82*ice);
face=mix(face,vec3(.057,.096,.14),weather.y);
c=mix(c,mix(h,face,(.43+.149*k)*(1.-.88*weather.x-.45*weather.z)),smoothstep(-.001,.0006,ridge-d.y));}
gl_FragColor=vec4(mix(h,c,smoothstep(-.091,.035,d.y)),1.);}`,["a"]);
const land=shader(common+`
attribute vec3 pos,col;attribute vec4 data;varying vec3 w,base;varying vec4 meta;
void main(){vec3 v=pos-eye;float z=dot(front,v);gl_Position=vec4(dot(side,v)*zoom.x,dot(up,v)*zoom.y,z*1.00028-.11,z);w=pos;base=col;meta=data;}`,common+`
varying vec3 w,base;varying vec4 meta;uniform sampler2D shade;
void main(){
vec3 v=w-eye;float l=length(v);vec3 d=v/max(.001,l);
float lit=meta.x,snow=weather.z*meta.y;vec3 c=base;
if(meta.z>.5&&meta.z<1.5){
float h=hash(floor(w.xz*4.));c*=.93+h*.141;
float r=abs(meta.w)+.38*(h-.5);
float wheel=1.-smoothstep(.08,.26,abs(r-.73));
vec3 road=mix(vec3(.434,.318,.197),vec3(.70,.574,.375),.21+.62*h)*(1.-wheel*.22);
float f=1.-smoothstep(2.38,3.24,r);
c=mix(c,road,f);snow*=1.-f*.78-wheel*.16;
lit*=texture2D(shade,w.xz/512.+.5).r;
}else if(meta.z>1.5&&meta.z<2.5)c*=.913+.17*hash(floor(w.xz*5.)+floor(w.y*5.));
c=mix(c,vec3(.886,.901,.928),snow*.96);
vec3 result=c*(mix(vec3(.719,.782,.845),vec3(.564,.65,.767),weather.w)+lit*mix(vec3(.194,.181,.16),vec3(.943,.621,.311),weather.w));
result=mix(result,c*vec3(.284,.399,.588)*(.71+.46*lit),weather.y);if(meta.z>2.5)result=c*1.35;
float haze=1.-exp(-pow(max(0.,l-6.)*dot(weather,vec4(.032,.010,.018,.0055)),1.47));
gl_FragColor=vec4(mix(result,air(d),max(haze,smoothstep(234.,256.,max(abs(w.x),abs(w.z))))),1.);}`,["pos","col","data"]);
const {abs,floor,round,sin,cos,min,max,sqrt,hypot,PI}=Math;
let seed=1023;function rand(){seed=(Math.imul(seed,1664525)+1013904223)>>>0;return seed/4294967296;}
const clip=(x,l,r)=>min(max(x,l),r),H=(x,z)=>env.height(clip(x,-256,256),clip(z,-256,256));
function road(x,z){
 let r=999,u=.707,v=-.707;
 for(let i=1;i<env.road.length;i++){
 let [X,Z]=env.road[i-1],a=env.road[i][0]-X,b=env.road[i][1]-Z,l=a*a+b*b;if(!l)continue;
 let s=clip(((x-X)*a+(z-Z)*b)/l,0,1),dx=x-X-a*s,dz=z-Z-b*s,f=dx*dx+dz*dz;
 if(f<r*r){u=a/sqrt(l);v=b/sqrt(l);r=sqrt(f)*(u*dz-v*dx<0?-1:1);}
 }return [r,u,v];
}
function color(k,f=1){return [(k>>16)*f/255,(k>>8&255)*f/255,(k&255)*f/255];}
const chunks=Array.from({length:256},(_,i)=>({x:(i%16)*32-240,z:floor(i/16)*32-240,a:[]}));
let out;
function cell(x,z){out=chunks[clip(floor((x+256)/32),0,15)+16*clip(floor((z+256)/32),0,15)].a;}
function pt(p,c,l,s,m,r=0){out.push(p[0],p[1],p[2],c[0],c[1],c[2],l,s,m,r);}
function quad(a,b,c,d,k,l,s=0,m=0,f=1){let t=color(k,f);for(let p of [a,b,c,c,d,a])pt(p,t,l,s,m);}
let X,Y,Z,U,V;
function origin(x,y,z,u=0,v=1){X=x;Y=y;Z=z;U=u;V=v;}
function P(x,y,z){return [X+V*x+U*z,Y+y,Z-U*x+V*z];}
function box(x,y,z,w,h,d,k,m=0,tilt=0){
 const a=x-w/2,b=x+w/2,i=z-d/2,j=z+d/2,l=y-h/2,r=y+h/2;
 const A=P(a,l,i),B=P(b,l,i),C=P(b,l,j),D=P(a,l,j),E=P(a+tilt,r,i),F=P(b+tilt,r,i),G=P(b+tilt,r,j),I=P(a+tilt,r,j);
 let q=.375*V+.883*U,g=.375*U-.883*V;
 quad(E,F,G,I,k,.83,.94,m);quad(A,B,F,E,k,max(0,-g),.04,m,.92);quad(B,C,G,F,k,max(q,0),.06,m,.8);
 quad(C,D,I,G,k,max(0,g),.04,m,.87);quad(A,D,I,E,k,max(0,-q),.03,m,.81);
 if(m!==2)quad(A,B,C,D,k,.06,0,m,.52);
}
const shadows=new Uint8Array(1024*1024);shadows.fill(255);
function shade(x,z,r,k){
 let a=round(512+2*x),b=round(512+2*z),s=2*r;
 for(let i=-floor(s);i<=s;i++)for(let j=-floor(s);j<=s;j++){
 if(a+i<0||a+i>=1024||b+j<0||b+j>=1024)continue;
 let t=a+i+1024*(b+j),p=1-(i*i+j*j)/(s*s);
 if(p>0)shadows[t]=min(shadows[t],255-k*min(1,p*2.1));}
}
const points=[],colors=[0x888e4b,0x596b3a,0x847e6a,0x386e76,0x967852,0xbd9e67,0x8c884c];
for(let j=0;j<=256;j++)for(let i=0;i<=256;i++){
 let x=2*i-256,z=2*j-256,y=H(x,z),kind=env.kind(x,z),r=clip(road(x,z)[0],-12,12);
 if(kind===6&&abs(r)>4)r=Math.sign(r)*2.3;
 let u=(H(x+2,z)-H(x-2,z))*.25,v=(H(x,z+2)-H(x,z-2))*.25,L=clip((.55-.43*u+.93*v)/sqrt(1+u*u+v*v),.05,1);
 let c=kind===2&&abs(r)<9?0x8b874e:colors[kind]||colors[0];
 if(abs(u)+abs(v)>1.12)c=0x837765;
 points.push([[x,y,z],color(c,.9+.16*rand()+.066*sin(x*.197-z*.24)*sin(z*.17)),L,1,kind===3?0:1,r]);
 if(i&&j){let k=i+j*257;cell(x-1,z-1);for(let q of [k-258,k-257,k,k,k-1,k-258])pt(...points[q]);}
}
const floorGrid=Float32Array.from(points,p=>p[0][1]);
points.length=0;
// Match the NW-SE diagonal of the actual ground triangles. Bilinear heights
// can float by a metre or more on the steep bank above the pass.
function floorAt(x,z){
 const i=clip((x+256)/2,0,255.99999),j=clip((z+256)/2,0,255.99999);
 const n=floor(i)+floor(j)*257,u=i-floor(i),v=j-floor(j);
 return floorGrid[n]*(1-max(u,v))+floorGrid[n+258]*min(u,v)+floorGrid[n+(u>v?1:257)]*abs(u-v);
}
for(const [x,z,h,r] of env.trees){
 const rr=abs(road(x,z)[0]);if(rr<2.78||!h||!r)continue;
 cell(x,z);origin(x,floorAt(x,z),z);
 let w=clip(h*.043,.27,.8);
 box(0,h*.305-.48,0,w,h*.61+1.3,w,0x62442c,2);
 const k=[0x244637,0x2c4e3d,0x365642,0x304636][floor(rand()*4)];
 const count=rr<65?5:3;
 for(let i=0;i<count;i++){
  let f=i/count,rad=(1-f*.86)*r;
  let y=h*(.31+f*.69);
  box(0,y+.34*h/count,0,rad*1.53,h*.8/count,rad*1.53,k,2);
  if(count>3){
   box(0,y+.21*h/count,0,rad*2,h*.53/count,rad*1.04,k,2);
   box(0,y+.2*h/count,0,rad*.9,h*.49/count,rad*2,k,2);
  }
 }
 for(let i=0;i<14;i++)shade(x-.46*i*h/8,z+1.16*i*h/8,r*(1.21-i*.043),215);
 shade(x,z,1.23*r,176);
}
for(let i=0;i<21000;i++){
 let k=1+floor(rand()*(env.road.length-1));if(!env.road[k])continue;
 const [a,b]=env.road[k-1],[c,d]=env.road[k],len=hypot(c-a,d-b);if(len<.01)continue;
 let unit=rand(),r=(rand()<.5?-1:1)*(rand()<.23?rand()*3:2.7+rand()**2*20);
 const x=a+(c-a)*unit-r*(d-b)/len,z=b+(d-b)*unit+r*(c-a)/len;
 if(abs(x)>254||abs(z)>254||env.kind(x,z)===3)continue;
 const y=floorAt(x,z),j=rand()*PI;
 const rise=hypot(floorAt(x+.5,z)-floorAt(x-.5,z),floorAt(x,z+.5)-floorAt(x,z-.5));
 if(rise>1.15||rise>.76&&rand()<.91)continue;
 cell(x,z);origin(x,y,z,cos(j),sin(j));
 if(abs(r)<2.95||rand()<.14){
  let w=abs(r)<2.95?.055+rand()*.136:.14+rand()**3*1.17;
  const root=rise*w*.76;
  box(0,-.08*w-root*.5,0,w,w*.72+root,w*1.31,rand()<.57?0x897e65:0x645a47,2);
  if(w>.41)shade(x,z,w,158);
 }else {
  let k=[0xa9a34a,0x7c8e36,0x565f27,0xac8738,0x797638][floor(rand()*5)];
  for(let n=0;n<3;n++){
   let X=(n-1)*.12,h=.11+rand()*.32,f=X*1.56;
   quad(P(X,-.24,0),P(X+.084,-.24,0),P(f+.043,h,0),P(f,h,0),k,.61,.6);
  }
  if(rand()<.058){
   box(0,.103,0,.029,.366,.03,0x4b6626);
   box(0,.31,0,.087,.115,.09,rand()<.53?0xd4ab45:0x956ea3);
  }
 }
}
for(const [x,z] of env.posts){
 cell(x,z);let [r,a,b]=road(x,z);origin(x,floorAt(x,z),z,-a,-b);
 box(0,1.28,0,.22,3.2,.22,0x583a23);
 box(0,2.86,0,.32,.14,.32,0x60402b);
 box(.24,2.47,.148,1.54,.31,.096,0x9b6031);
 box(-.19,2.06,.148,1.48,.277,.096,0x75502d);
 for(let h of [2.06,2.47])box(0,h,.203,.059,.059,.028,0x302e2b);
 for(let i=0;i<3;i++){
   box(1.038+i*.086,2.47,.148,.09,.316-i*.095,.096,0x9b6031);
   box(-.97-i*.079,2.06,.148,.09,.272-i*.084,.096,0x75502d);
 }
 box(-.688,1.81,.16,.033,.3,.033,0x302321);
 box(-.688,1.541,.16,.19,.28,.211,0xffab42,3);
 for(let h of [1.39,1.701])box(-.688,h,.16,.244,.072,.237,0x41332b);
 shade(x,z,.8,228);
}
function man(x,z,u,v,j,merchant=false){
 origin(x,floorAt(x,z)-.038,z,u,v);const wood=0x503523,metal=0x7c8789,red=merchant?0x41604e:0xa23724;
 for(let f of [-1,1]){
  box(f*.124,.42,0,.217,.82,.212,0x463830);
  box(f*.124,.19,.048,.236,.394,.32,0x32261d);
  box(f*.331,1.131,0,.169,.53,.238,red);
  box(f*.331,1.01,.085,.18,.257,.216,wood);
  box(f*.331,1.343,0,.203,.156,.342,merchant?wood:metal);
 }
 box(0,1.065,0,.491,.775,.346,red);
 box(0,1.206,0,.5,.384,.363,merchant?0x6f5830:0x626667);
 box(0,.969,0,.555,.102,.39,wood);
 box(.013,.969,.204,.099,.089,.04,0xb48a42);
 box(0,1.618,0,.376,.383,.373,0xc08256);
 box(0,1.765,-.057,.403,.158,.344,wood);
 for(let f of [-1,1])box(.093*f,1.636,.19,.06,.045,.017,0x372a21);
 box(0,1.59,.211,.061,.078,.055,0xa4623d);
 box(0,1.491,.175,.252,.098,.04,0x5c3924);
 box(0,1.815,0,.429,.243,.425,merchant?0x9b633e:metal);
 box(0,1.746,0,.49,.056,.489,merchant?wood:0x43494d);
 if(merchant){
  box(0,1.221,-.291,.51,.578,.32,0x8d5430);box(0,1.552,-.29,.673,.199,.206,0xc59655);return;
 }
 box(-.367,1.392,.184,.054,2.87,.055,wood);
 box(-.367,2.932,.184,.122,.253,.086,0xb1b9ae);
 box(-.367,3.097,.184,.056,.126,.053,0xa9b8c1);
 box(.333,1.08,.26,.498,.576,.087,red);
 box(.333,.756,.26,.311,.096,.084,red);
 box(.333,1.08,.312,.085,.57,.02,0xe0bb73);
 box(.333,1.16,.315,.397,.071,.026,0xe0bb73);
 if(j===1){
   for(let k=0;k<10;k++){
     let w=.75-.024*k;
     box(-.447-k*.13,2.755-w/2-k*.007,.184+.081*sin(k*.66),.136,w,.072,0xa0271b);
   }
   box(-.884,2.36,.315,.28,.262,.08,0xdfad45);
 }
}
function cart(x,z,u,v){
 origin(x,floorAt(x,z),z,u,v);const wood=0x6d4126;
 box(0,.735,0,1.442,.214,2.318,wood);
 for(let s of [-1,1]){
  for(let k=0;k<4;k++)box(.698*s,.86+k*.118,0,.078,.106,2.25,k%2?0x825534:0x946033);
  box(.503*s,.806,1.848,.105,.095,2.85,wood);
  for(let dir of [-1,1]){
   let a=.862*s,b=dir*.831;
   let [xx,,zz]=P(a,0,b),y=floorAt(xx,zz)-Y+.479;
   for(let n=0;n<14;n++){
     let angle=n*PI/7;
     box(a,y+.422*cos(angle),b+.422*sin(angle),.159,.185,.183,0x422b1c);
     if(!(n%2))for(let m=1;m<4;m++)box(a,y+.104*m*cos(angle),b+.104*m*sin(angle),.082,.121,.111,0x946639);
   }
   box(a,y,b,.264,.221,.212,0x735033);
  }
 }
 for(let n=0;n<4;n++)box(0,1.451+.195*n,0,1.609-.058*n*n,.212,2.207,0xd1b17e);
 for(let dir of [-1,1])for(let n=0;n<4;n++)box(0,1.467+.195*n,dir*.831,1.628-.058*n*n,.224,.077,wood);
 let [px,,pz]=P(0,0,2.63);origin(px,floorAt(px,pz),pz,u,v);
 for(let a of [-1,1])for(let b of [-1,1]){
  let [ex,,ez]=P(.201*a,0,.496*b),lo=floorAt(ex,ez)-Y;
  box(.201*a,.515+lo*.5,.496*b,.129,1.17-lo,.167,wood);
 }
 box(0,1.135,0,.551,.568,1.544,0x82441f);
 box(0,1.524,.64,.341,.91,.461,0x854928);
 box(0,1.764,.942,.341,.345,.68,0x914c27);
 box(0,1.727,1.218,.35,.311,.237,0x432a1c);
 for(let f of [-1,1]){
  box(f*.118,2.007,.745,.086,.218,.122,0x54331f);
  box(f*.173,1.819,.859,.039,.076,.065,0x271d17);
 }
 box(0,1.599,.405,.193,.822,.141,0x3d271e);
 box(0,.903,-.79,.169,.932,.16,0x35271e);
 box(0,1.189,.281,.591,.656,.12,0x402d22);
 man(x+v*1.256+u*.612,z-u*1.256+v*.612,u,v,0,true);
}
function actors(){
 out=[];
 for(let g of env.groups){
  let [r,u,v]=road(g.x,g.z);
  if(g.type==="cart"){cart(g.x,g.z,-u,-v);continue;}
  for(let j=0;j<3;j++){
    let k=(-2.46-r)-(j===1?.33:0);
    man(g.x-v*k+u*(j-1)*1.713,g.z+u*k+v*(j-1)*1.713,-u,-v,j);
  }
 }
 return new Float32Array(out);
}
const tex=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,tex);
gl.texImage2D(gl.TEXTURE_2D,0,gl.LUMINANCE,1024,1024,0,gl.LUMINANCE,gl.UNSIGNED_BYTE,shadows);
for(const key of [gl.TEXTURE_MIN_FILTER,gl.TEXTURE_MAG_FILTER])gl.texParameteri(gl.TEXTURE_2D,key,gl.LINEAR);
for(const key of [gl.TEXTURE_WRAP_S,gl.TEXTURE_WRAP_T])gl.texParameteri(gl.TEXTURE_2D,key,gl.CLAMP_TO_EDGE);
function buffer(arr){let b=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,b);gl.bufferData(gl.ARRAY_BUFFER,arr,gl.STATIC_DRAW);return b;}
const quadBuf=buffer(new Float32Array([-1,-1,3,-1,-1,3])),dynamic=gl.createBuffer();
for(let c of chunks){c.size=c.a.length/10;c.b=buffer(new Float32Array(c.a));c.a=null;}
out=null;
function bind(b){
 gl.bindBuffer(gl.ARRAY_BUFFER,b);
 gl.vertexAttribPointer(0,3,gl.FLOAT,false,40,0);
 gl.vertexAttribPointer(1,3,gl.FLOAT,false,40,12);
 gl.vertexAttribPointer(2,4,gl.FLOAT,false,40,24);
}
let positions="",count=0;
return function(state){
 let {x,y,z,dx,dz,pitch=0,weather="sun",time=0}=state;
 const w=canvas.width,h=canvas.height,aspect=w/h;
 const zoom=max(1.166,1.59/aspect),c=cos(pitch),s=sin(pitch);
 gl.viewport(0,0,w,h);gl.clear(gl.DEPTH_BUFFER_BIT);
 function use(p){
  gl.useProgram(p);
  const u=n=>gl.getUniformLocation(p,n);
  gl.uniform3f(u("eye"),x,y,z);gl.uniform3f(u("side"),-dz,0,dx);
  gl.uniform3f(u("up"),-s*dx,c,-s*dz);gl.uniform3f(u("front"),dx*c,s,dz*c);
  gl.uniform2f(u("zoom"),zoom,zoom*aspect);gl.uniform1f(u("t"),time);
  gl.uniform4f(u("weather"),+(weather==="fog"),+(weather==="night"),+(weather==="snow"),+(weather==="sun"));
 }
 use(sky);gl.disable(gl.DEPTH_TEST);
 gl.enableVertexAttribArray(0);gl.disableVertexAttribArray(1);gl.disableVertexAttribArray(2);
 gl.bindBuffer(gl.ARRAY_BUFFER,quadBuf);gl.vertexAttribPointer(0,2,gl.FLOAT,false,0,0);gl.drawArrays(gl.TRIANGLES,0,3);
 use(land);gl.enable(gl.DEPTH_TEST);gl.enableVertexAttribArray(1);gl.enableVertexAttribArray(2);
 gl.bindTexture(gl.TEXTURE_2D,tex);
 for(let chunk of chunks){
  let a=chunk.x-x,b=chunk.z-z,d=a*dx+b*dz;
  if(d< -34||abs(b*dx-a*dz)>d*1.29+57||d>320)continue;
  bind(chunk.b);gl.drawArrays(gl.TRIANGLES,0,chunk.size);
 }
 let id=env.groups.map(g=>g.x+","+g.z+g.type).join(";");
 if(id!==positions){
  let arr=actors();count=arr.length/10;gl.bindBuffer(gl.ARRAY_BUFFER,dynamic);
  gl.bufferData(gl.ARRAY_BUFFER,arr,gl.DYNAMIC_DRAW);positions=id;
 }
 if(count){bind(dynamic);gl.drawArrays(gl.TRIANGLES,0,count);}
};
}
