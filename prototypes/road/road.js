'use strict';
const el=id=>document.getElementById(id),clamp=(v,a,b)=>Math.min(b,Math.max(a,v)),abs=Math.abs;
const field=el('field'),cv=el('view'),fx=el('fx').getContext('2d'),chart=el('chart').getContext('2d'),graph=el('graph').getContext('2d');
const count=257*257,H=new Uint16Array(count),K=new Uint8Array(count),T=new Uint8Array(count),fog=new Uint8Array(count),seen=new Uint8Array(count);
const unpack=atob(sample);for(let i=0;i<count;i++){H[i]=unpack.charCodeAt(i*2);K[i]=unpack.charCodeAt(i*2+1)}
function index(x,z){return clamp(Math.round(x/2)+128,0,256)+clamp(Math.round(z/2)+128,0,256)*257}
function height(x,z){
 let a=clamp(x/2+128,0,255.999),b=clamp(z/2+128,0,255.999);
 let i=Math.floor(a)+Math.floor(b)*257, u=a%1,v=b%1;
 return (H[i]*(1-u)+H[i+1]*u)*(1-v)+(H[i+257]*(1-u)+H[i+258]*u)*v;
}
function kind(x,z){return K[index(x,z)]}
let rng=849;
function rand(){rng=(Math.imul(rng,1664525)+1013904223)>>>0;return rng/4294967296}
const path=pathSamples.map(([d,x,z,h])=>[d,x+3232,z+1792,h]);
function onroad(d){
 const k=clamp(path.findIndex(p=>p[0]>=d),1,path.length-1),[s,x,z]=path[k-1],[t,a,b]=path[k];
 let f=(d-s)/(t-s);return [x+(a-x)*f,z+(b-z)*f];
}
const posts=[[-77,83],[-5,10],[39,-45],[91,-69]],trees=[],groups=[{x:-44,z:47,type:'cart'},{x:66,z:-65,type:'guard'}];
const road=path.filter(p=>Math.max(abs(p[1]),abs(p[2]))<=254).map(p=>p.slice(1,3));
for(let z=-248;z<=248;z+=8)for(let x=-248;x<=248;x+=8){
 const a=x+rand()*6-3,b=z+rand()*6-3,k=kind(a,b);
 if(k===3||k===6||rand()>(k===1?.62:k===2?.09:.18))continue;
 if(Math.min(...[-5,0,5].flatMap(u=>[-5,0,5].map(v=>kind(a+u,b+v)===6?0:1)))===0)continue;
 if(posts.some(([xx,zz])=>Math.hypot(a-xx,b-zz)<6))continue;
 const h=(k===1?8:5)+rand()*7,r=1.3+h*.095;
 trees.push([a,b,h,r]);
 for(let i=-1;i<=1;i++)for(let j=-1;j<=1;j++)if(Math.hypot(i,j)<r*.58)T[index(a+i*2,b+j*2)]=h*.8;
}
const env={height,kind,groups,trees,posts,road};
const climates={
 sun:[1,'晴朗 · 斜阳','路面干燥。上坡要留住马力，别把赶路的耐力用尽。'],
 fog:[.52,'小雨 · 浓雾','雾里先听见车轮，旗号要再靠近才能认清。草地比石路更容易打滑。'],
 snow:[.39,'风雪 · 逆风','雪线降低，足迹留不久。找背风处停歇，先照看湿透的士兵。'],
 night:[.46,'夜间 · 微风','火光能指路，也会暴露自己的位置。远方的一盏灯不能说明对方是谁。']
};
const START=2105,END=2409;
let d=START,weather='sun',horse=false,automove=false,opened=false,look=0,pressed={},skill=2,now=0,walkingTime=0,marker=[],lastSeen=[],scene=null,fullMapNote=false;
const radius=()=>Math.round((64+12*skill)*climates[weather][0]);
function position(){
 let [x,z]=onroad(d),[a,b]=onroad(d-8),[c,f]=onroad(d+8);
 let angle=Math.atan2(c-a,-(f-b))+look,pitch=clamp(Math.atan2(height(c,f)-height(a,b),16)*.78-.012,-.36,.22);
 return {x,z,y:height(x,z)+(horse?2.85:1.72),dx:Math.sin(angle),dz:-Math.cos(angle),pitch,horse,weather,time:now};
}
function clear(s,x,z,top=1.7,land=false){
 const u=x-s.x,v=z-s.z,m=Math.hypot(u,v);
 if(m>radius())return false;
 if(land&&m<=Math.min(17,radius()*.54))return true;
 if(m>14&&(u*s.dx+v*s.dz)<-.03*m)return false;
 const y=height(x,z)+top;
 const n=Math.ceil(m/1.75);
 for(let j=1;j<n;j++){
  const t=j/n,wx=s.x+t*u,wz=s.z+t*v;
  if(height(wx,wz)+(land?0:T[index(wx,wz)])>s.y+(y-s.y)*t+(land?.92:.05))return false
 }
 return true;
}
function historyTrail(){
 for(let u=2000;u<=START;u+=6){
  let [x,z]=onroad(u);
  for(let a=-20;a<=20;a+=2)for(let b=-20;b<=20;b+=2)if(Math.hypot(a,b)<15+(Math.sin((a+x)/5)+Math.cos((b+z)/5))*2)seen[index(x+a,z+b)]=1;
 }
}
function observe(s){
 const R=radius(),px=Math.round(s.x/2)+128,pz=Math.round(s.z/2)+128;
 fog.fill(0);
 for(let a=Math.max(0,px-(R>>1));a<=Math.min(256,px+(R>>1));a++)for(let b=Math.max(0,pz-(R>>1));b<=Math.min(256,pz+(R>>1));b++){
  const i=b*257+a;
  if(clear(s,a*2-256,b*2-256,3.6+T[i],true))fog[i]=seen[i]=1
 }
 marker=[];let actual=[],lost=[];
 for(const [i,g] of groups.entries()){
  const n=Math.round(Math.hypot(g.x-s.x,g.z-s.z));
  if(clear(s,g.x,g.z,g.type==='cart'?2.1:1.9)){
   const name=n>radius()*.84?'路上有人':g.type==='cart'?'行商的车':'持矛的守兵';
   const team={name,x:g.x,z:g.z,t:now,kind:i,identified:name!=='路上有人'};
   lastSeen[i]=team;marker.push({...team,live:true});
   actual.push(name+'　'+n+' 格');
  }else if(lastSeen[i]&&now-lastSeen[i].t<40){
   const old=lastSeen[i];marker.push({...old,live:false});
   lost.push(old.name+'，'+(Math.floor(now-old.t)||1)+' 秒前见过');
  }
 }
 el('intel').textContent=actual.join('　')||'没有辨认出队伍';
 el('memory').textContent=lost.join('。')||(actual.length?'离开视线后，这里只保留最后一次目击。':'眼前没看见人。路的另一头还不清楚。');
}
historyTrail();
const cache=document.createElement('canvas');cache.width=cache.height=257;
const ctx=cache.getContext('2d'),pixels=ctx.createImageData(257,257),palette=[[173,166,106],[108,133,89],[167,151,117],[85,136,150],[185,131,76],[194,158,111],[237,203,137]];
const hue=new Int16Array(count*3),waves=new Float32Array(count);
for(let i=0;i<count;i++){
 waves[i]=Math.sin(i%257*.09+Math.sin((i/257)*.145)*.8)+Math.cos(i/257*.17+Math.sin(i%257*.115));
 let shade=clamp(((H[i+1]||H[i])-(H[i-1]||H[i]))*7+((H[i+257]||H[i])-(H[i-257]||H[i]))*7,-31,30)+rand()*12-6-(T[i]?37:0);
 if(H[i]%12===0&&K[i]!==6)shade-=12;
 for(let l=0;l<3;l++)hue[3*i+l]=palette[K[i]][l]+shade;
}
function paintMap(s){
 const n=opened?720:456;
 if(chart.canvas.width!==n)chart.canvas.width=chart.canvas.height=n;
 const data=pixels.data;
 for(let i=0;i<count;i++){
  const j=i*4,u=i*3;
  if(fog[i]){data[j]=hue[u];data[j+1]=hue[u+1];data[j+2]=hue[u+2]}
  else if(seen[i]){const a=(hue[u]+hue[u+1]+hue[u+2])*.157;data[j]=a+31;data[j+1]=a+31;data[j+2]=a+22}
  else {const v=(i*7643%7177)%5+2.5*waves[i];data[j]=37+v;data[j+1]=50+v;data[j+2]=47+v}
  data[j+3]=255
 }
 ctx.putImageData(pixels,0,0);
 const span=opened?448:Math.max(218,2.35*radius()),cx=opened?-4:s.x,cz=opened?6:s.z,r=n/span;
 const X=x=>n/2+(x-cx)*r,Y=z=>n/2+(z-cz)*r;
 chart.fillStyle='#263632';chart.fillRect(0,0,n,n);
 chart.drawImage(cache,X(-257),Y(-257),514*r,514*r);
 chart.lineWidth=1;chart.strokeStyle='#abbd9f24';chart.beginPath();
 for(let i=-256;i<=256;i+=32){chart.moveTo(X(i),0);chart.lineTo(X(i),n);chart.moveTo(0,Y(i));chart.lineTo(n,Y(i))}chart.stroke();
 const px=X(s.x),py=Y(s.z);
 chart.lineWidth=1.8;chart.strokeStyle='#e5d4a898';chart.beginPath();chart.setLineDash([6,8]);chart.arc(px,py,radius()*r,0,6.284);chart.stroke();chart.setLineDash([]);
 chart.strokeStyle='#342719';chart.lineWidth=3;
 for(let g of marker){
  const x=X(g.x),y=Y(g.z),b=g.live?(g.identified?(g.kind?'#ae4433':'#dce9cd'):'#ece4c5'):'#d2c2a6';
  chart.save();chart.translate(x,y);chart.fillStyle=b;chart.strokeStyle=g.live?'#271f1a':b;
  chart.beginPath();chart.moveTo(0,-15);chart.lineTo(13,0);chart.lineTo(0,15);chart.lineTo(-13,0);chart.closePath();
  if(g.live)chart.fill();chart.stroke();chart.restore();
  if(opened&&Math.hypot(x-px,y-py)>35){
   let note=g.live?(g.identified?(g.kind?'守兵':'行商'):'有人'):'旧迹';
   chart.font='bold 20px SimSun';chart.textAlign=x>n-110?'right':'left';
   let cx=x+(x>n-110?-20:20);
   chart.lineWidth=5;chart.strokeStyle='#232c24';chart.fillStyle='#f5e2ad';
   chart.strokeText(note,cx,y+8);chart.fillText(note,cx,y+8);chart.strokeStyle='#342719';chart.lineWidth=3;
  }
 }
 chart.save();chart.translate(px,py);chart.rotate(Math.atan2(s.dx,-s.dz));chart.fillStyle='#ffd068';chart.beginPath();
 chart.moveTo(0,-20);chart.lineTo(13,14);chart.lineTo(0,8);chart.lineTo(-13,14);chart.closePath();chart.fill();chart.stroke();chart.restore();
 chart.fillStyle='#f2e1b6';chart.textAlign='center';chart.font='bold '+(opened?24:27)+'px SimSun';chart.fillText('北',n/2,33);
 chart.textAlign='left';chart.font='24px SimSun';chart.fillText('50 格',17,39);chart.fillRect(17,49,50*r,3);
 if(opened){chart.textAlign='right';chart.fillText('只读',n-20,38)}
}
function profile(){
 const w=graph.canvas.clientWidth,h=graph.canvas.clientHeight;
 if(!w||!h)return;
 if(graph.canvas.width!==2*w||graph.canvas.height!==2*h){graph.canvas.width=w*2;graph.canvas.height=h*2}
 graph.setTransform(2,0,0,2,0,0);graph.clearRect(0,0,w,h);
 const X=n=>13+(w-26)*n/3392.4,Y=y=>h-28-(h-67)*(y-72)/170;
 graph.fillStyle='#debf7f1f';graph.fillRect(X(START),4,X(END)-X(START),h-30);
 graph.lineWidth=1;
 for(let mark of [100,150,200]){graph.strokeStyle='#ded5a525';graph.beginPath();graph.moveTo(13,Y(mark));graph.lineTo(w-13,Y(mark));graph.stroke()}
 graph.beginPath();for(let p of path)graph.lineTo(X(p[0]),Y(p[3]));
 graph.strokeStyle='#c9ae71';graph.lineWidth=1.7;graph.stroke();graph.lineTo(w-13,h-27);graph.lineTo(13,h-27);graph.closePath();
 let g=graph.createLinearGradient(0,30,0,h-27);g.addColorStop(0,'#7f925a9a');g.addColorStop(1,'#637c6914');graph.fillStyle=g;graph.fill();
 graph.font='13px "Microsoft YaHei",sans-serif';graph.fillStyle='#ebe0c0';
 for(let [v,y,title,dist,anchor] of [[0,110,'青禾村','0','left'],[1930,233,'白桦驿','1,930','right'],[3392.4,141,'赤脊镇','3,392','right']]){
  graph.textAlign=anchor;graph.fillText(title,X(v),Y(y)-13);graph.fillText(dist,X(v),h-5);graph.beginPath();graph.arc(X(v),Y(y),3.6,0,6.29);graph.fill();
 }
 let [x,z]=onroad(d);const py=Y(height(x,z));
 graph.fillStyle='#ffcd70';graph.fillRect(X(d)-.75,7,1.5,h-32);graph.beginPath();graph.arc(X(d),py,5,0,6.29);graph.fill();
 el("loc").textContent='距城镇还有约 '+Math.round(3392.4-d).toLocaleString('en-US')+' 方块';
}
function fallback(s){
 fx.fillStyle='#142521';fx.fillRect(0,0,1072,603);fx.drawImage(cache,0,0,1072,603);fx.fillStyle='#142521a8';fx.fillRect(0,0,1072,603);
 fx.textAlign='center';fx.fillStyle='#fff1cd';fx.font='26px SimSun';fx.fillText('浏览器未启用 WebGL，可按 M 查看侦察范围',536,299);
}
function paintAir(s,t){
 fx.clearRect(0,0,1072,603);
 if(!scene)fallback(s);
 if(s.weather==='snow'||s.weather==='fog'){
  let snow=s.weather==='snow';fx.strokeStyle=snow?'#fffcf5aa':'#e3eeee5a';fx.lineWidth=snow?2:1;fx.beginPath();
  for(let i=0;i<235;i++){
    const x=((i*797.7-(snow?55:110)*t*(1+i%3))%1100+1100)%1100;
    const y=(i*173.1+t*(snow?87:550)*(1+(i%9)/14))%624;
    fx.moveTo(x,y);fx.lineTo(x-(snow?1:3),y+(snow?2:12));
  }
  fx.stroke()
 }
}
let lastObserve=-1,lastData=-1,refreshAir=-1;
function draw(force=false){
 const s=position(),refresh=force||now-lastObserve>.15;
 if(refresh){observe(s);paintMap(s);lastObserve=now}
 if(scene&&!opened)scene(s);
 if(!opened)paintAir(s,now);
 if(force||now-lastData>.15){
  el('climate').textContent=climates[weather][1];el('weatherNote').textContent=climates[weather][2];
  el('region').textContent=d<2190?'白桦驿东坡':d<2255?'林地尽头':d<2295?'上山的弯道':d<2350?'山脊东侧':'往赤脊镇的山路';
  el('detail').textContent=(opened?'查看地图':horse?'骑马':'徒步')+'　／　从青禾村出发 '+Math.round(d).toLocaleString('en-US')+' 方块';
  el('compass').textContent=['北','东北','东','东南','南','西南','西','西北'][(Math.round(Math.atan2(s.dx,-s.dz)*4/Math.PI)+8)%8];
  el('reach').textContent=radius()+' 方块';el('rank').textContent=skill+' / 6';
  el('height').textContent='海拔 '+Math.round(height(s.x,s.z));el('speed').textContent=horse?'骑马　9 格/秒':'徒步　4.3 格/秒';
  el('travel').textContent=Math.round(d-START)+' / '+(END-START)+' 格';
  profile();lastData=now
 }
}
const buttonState=(n,b,t)=>{el(n).setAttribute('aria-pressed',String(b));el(n).textContent=t};
function buttons(){
 buttonState('walk',automove,automove?'停下':d>=END?'走查结束':'沿路前进');buttonState('mount',horse,horse?'下马':'上马');
 buttonState('open',opened,opened?'收图 M':'看图 M');
 el('walk').disabled=opened||d>=END;el('mount').disabled=opened;el('reset').disabled=opened;
 el('mapHint').textContent=opened?'M　收图　 ·　 方位朝北':'M　查看地图';
}
function mapToggle(){
 opened=!opened;field.classList.toggle('full',opened);automove=false;pressed={};buttons();draw(true);if(playing)sound.update(now);
}
function restart(){
 d=START;weather='sun';skill=2;el('skill').value=2;
 horse=automove=false;look=0;pressed={};lastSeen=[];seen.fill(0);fog.fill(0);historyTrail();walkingTime=0;
 changeSky('sun');buttons();draw(true)
}
function changeSky(w){
 weather=w;document.querySelectorAll('[data-sky]').forEach(b=>b.setAttribute('aria-pressed',String(w===b.dataset.sky)));draw(true)
}
el("walk").onclick=()=>{automove=!automove;buttons();draw(true)};
el("mount").onclick=()=>{horse=!horse;buttons();draw(true)};
el("open").onclick=mapToggle;el("reset").onclick=restart;
el("skill").oninput=e=>{skill=+e.target.value;draw(true)};
document.querySelectorAll("[data-sky]").forEach(b=>b.onclick=()=>changeSky(b.dataset.sky));
window.addEventListener('keydown',e=>{
 if(e.ctrlKey||e.metaKey||e.altKey)return;
 if(e.code==='KeyM'||e.code==='Escape'&&opened){if(!e.repeat)mapToggle();e.preventDefault();return}
 if(!opened&&['KeyW','KeyA','KeyD','KeyS'].includes(e.code)){
  if(e.code==='KeyW'||e.code==='KeyS'){automove=false;buttons()}
  pressed[e.code]=true;e.preventDefault()
 }
});
window.addEventListener('keyup',e=>{if(pressed[e.code]){delete pressed[e.code];draw(true)}});
window.addEventListener('blur',()=>{automove=false;pressed={};buttons()});
window.addEventListener('resize',()=>{profile()});
let sound=null,playing=false,stepDue=0,cartDue=0,lastMix=-1;
function mixer(){
 const ac=new AudioContext(),out=ac.createGain();out.gain.value=.0001;out.connect(ac.destination);
 const buf=ac.createBuffer(1,ac.sampleRate*6,ac.sampleRate),wave=buf.getChannelData(0);
 for(let i=0;i<wave.length;i++)wave[i]=Math.random()*2-1;
 function bed(freq,q,type='lowpass'){
  let b=ac.createBufferSource(),f=ac.createBiquadFilter(),v=ac.createGain();b.buffer=buf;b.loop=true;
  f.type=type;f.frequency.value=freq;f.Q.value=q;v.gain.value=.001;
  b.connect(f);f.connect(v);v.connect(out);b.start(0,Math.random()*5);return {f,v}
 }
 const wind=bed(410,.7),rain=bed(4000,.55,'highpass'),air=bed(640,2.6,'bandpass');
 function update(t){
  let when=ac.currentTime,wet=weather==='fog',cold=weather==='snow',gust=Math.sin(t*.71)+Math.cos(t*.32);
  function set(p,n){p.setTargetAtTime(n,when,.34)}
  set(wind.v.gain,(cold?.40:wet?.23:.155)*(1+.21*gust));
  set(wind.f.frequency,(cold?560:320)+65*gust);
  set(air.v.gain,cold?.067:wet?.028:.011);set(air.f.frequency,(cold?510:780)+gust*93);
  set(rain.v.gain,wet?.028:.0012);set(out.gain,opened?.05:.47)
 }
 function hit(freq,length,level,pan,delay=0,q=1.55){
  let b=ac.createBufferSource(),f=ac.createBiquadFilter(),v=ac.createGain(),p=ac.createStereoPanner();
  b.buffer=buf;f.type='bandpass';f.frequency.value=freq;f.Q.value=q;p.pan.value=clamp(pan,-.88,.88);
  let k=ac.currentTime+delay;v.gain.setValueAtTime(.00001,k);v.gain.linearRampToValueAtTime(level,k+.008);v.gain.exponentialRampToValueAtTime(.0001,k+length);
  b.connect(f);f.connect(v);v.connect(p);p.connect(out);b.start(k,Math.random()*4);b.stop(k+length+.01);
  b.onended=()=>{for(let node of [b,f,v,p])node.disconnect()}
 }
 function tick(move,t){
  if(t-lastMix>.21){lastMix=t;update(t)}
  if(opened)return;
  if(move&&t>=stepDue){
   const side=Math.random()*.3-.15;
   hit(horse?154:120,.18,horse?.89:.58,side);
   hit(horse?690:1420,.13,horse?.31:.13,side,.015);
   hit(horse?284:620,.21,horse?.55:.17,-side,horse?.087:.044);
   stepDue=t+(horse?.32:.43)+Math.random()*.027
  }
  if(t>cartDue){
   const s=position(),u=groups[0].x-s.x,v=groups[0].z-s.z,m=Math.hypot(u,v),pan=(-s.dz*u+s.dx*v)/Math.max(1,m);
   const vol=Math.max(0,1-m/95);
   if(m<94){hit(321,.32,.45*vol,pan);hit(730,.37,.19*vol,pan,.06,4);hit(186,.22,.46*vol,pan,.41)}
   cartDue=t+1.6+Math.random()*1.4
  }
 }
 return {ac,tick,update}
}
el('sound').onclick=async()=>{
 try{
  if(!sound)sound=mixer();
  if(playing){await sound.ac.suspend();playing=false}
  else{await sound.ac.resume();playing=true;sound.update(now)}
  buttonState('sound',playing,playing?'关闭环境音':'开环境音');
 }catch(e){el('sound').textContent='浏览器不支持音效';el('sound').disabled=true}
};
document.addEventListener('visibilitychange',()=>{if(document.hidden&&playing)el('sound').click()});
let lastTick=0;
function frame(t){
 const dt=clamp((t-lastTick)*.001,0,.12);lastTick=t;
 if(!opened&&!document.hidden){
  now+=dt;
  let move=Number(automove||!!pressed.KeyW)-Number(!!pressed.KeyS),turn=Number(!!pressed.KeyD)-Number(!!pressed.KeyA);
  if(playing)sound.tick(move&&((move>0&&d<END)||(move<0&&d>START)),now);
  if(move||turn||abs(look)>.0001){
   let prev=d;
   d=clamp(d+move*(horse?9:4.3)*dt,START,END);
   if(move)walkingTime+=dt;
   look=turn?clamp(look+turn*dt*2.2,-2.8,2.8):look*Math.exp(-6*dt);
   if((prev>=END)!==(d>=END)){automove=false;buttons()}
   if(abs(look)<.0001)look=0;
   draw(prev!==d&&d===END)
  }else if((weather==='fog'||weather==='snow')&&now-refreshAir>.06){paintAir(position(),now);refreshAir=now}
  if(now-lastObserve>1&&marker.some(g=>!g.live)){observe(position());paintMap(position());lastObserve=now}
 }
 requestAnimationFrame(frame)
}
try{scene=createRoadScene(cv,env)}catch(e){console.warn('3D unavailable',String(e))}
buttons();draw(true);requestAnimationFrame(frame);
