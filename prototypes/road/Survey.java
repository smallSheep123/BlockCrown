import cn.blockcrown.sim.*;
import java.util.*;
import java.io.*;
class Survey {
 static long seed=143748;
 static Terrain.Atlas a=Terrain.atlas(seed);
 static int x(int k){return Terrain.blockX(k%576);}
 static int z(int k){return Terrain.blockZ(k/576);}
 static void out(int start,int end)throws Exception{
 var p=Realm.PLACES[start];var q=Realm.PLACES[end]; 
 var path=new ArrayList<>(Terrain.route(seed,p.x(),p.y(),q.x(),q.y()));
 path.add(0,p.x()+p.y()*576);
 double dist=0,max=0,min=1000; int along=0;
 try(var o=new PrintWriter("walk"+start+"-"+end+".csv")){
 for(int i=0;i<path.size();i++){
 int k=path.get(i);int j=i==0?k:path.get(i-1);
 dist+=Math.hypot(x(k)-x(j),z(k)-z(j));
 var col=a.column(x(k),z(k));
 int y=col.floor(); if(col.road()<5)along++;
 max=Math.max(max,y);min=Math.min(min,y);
 o.printf(Locale.ROOT,"%.1f,%d,%d,%d,%d,%.1f,%d%n",dist,x(k),z(k),y,col.kind(),col.road(),col.site());
 }
 }
 System.out.printf(Locale.ROOT,"%s -> %s   %d nodes    %.1f blocks     %.0f~%.0f    %d nodes on roads%n",p.name(),q.name(),path.size(),dist,min,max,along);
 }
 public static void main(String[] args)throws Exception{
 if(args.length==0){for(int q:new int[]{1,7,8,9,10,12})out(0,q);out(9,8);out(8,1);out(1,7);return;}
 for(int i=0;i<args.length;i+=2){int X=Integer.parseInt(args[i]),Z=Integer.parseInt(args[i+1]);
  try(var f=new DataOutputStream(new BufferedOutputStream(new FileOutputStream("view"+(i/2)+".dat")))){
  for(int z=Z-256;z<=Z+256;z+=2)for(int x=X-256;x<=X+256;x+=2){
   var c=a.column(x,z);f.writeShort(c.floor());f.writeByte(c.span()?4:c.flooded()?3:c.road()<=3.1?6:c.kind());f.writeByte(c.site()+1);
  }}
 }
 }
}