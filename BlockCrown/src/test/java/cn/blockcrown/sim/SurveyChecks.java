package cn.blockcrown.sim;

import java.util.*;
import static cn.blockcrown.sim.Terrain.*;

/** Projection and terrain tests. These use the same column evaluator as Minecraft. */
public final class SurveyChecks {
    static int steep,shallowest=100,steepest,plots,depth,turned;
    private static void housing(Atlas map,Realm.Place place){
        int id=Realm.near(place.bx(),place.bz());
        var district=Realm.quarters(map,id);
        var houses=new ArrayList<Realm.Home>();
        for(int side:new int[]{-1,1})houses.addAll(Realm.homes(map,place,district,side));
        must(houses.size()==(place.town()?30:6),"home count "+place.name());
        for(var h:houses){
            int width=h.cottage()?3:4;
            int approach=Math.abs(h.doorX()-h.x())+Math.abs(h.doorZ()-h.z());
            must(approach==width+1&&Math.abs(h.depth())==1,"bad door "+h);
            must(map.column(place.bx()+h.doorX(),place.bz()+h.doorZ()).floor()+1==h.floor(),"bad threshold "+h);
            if(h.turned())turned++;
            for(var other:houses)if(other!=h){
                int radius=width+(other.cottage()?3:4);
                must(Math.max(Math.abs(h.x()-other.x()),Math.abs(h.z()-other.z()))>radius,"overlap "+place.name());
                must(Math.max(Math.abs(h.doorX()-other.x()),Math.abs(h.doorZ()-other.z()))>(other.cottage()?3:4),
                    "door into adjacent lot "+place.name());
            }
            for(int x=h.x()-width;x<=h.x()+width;x++)for(int z=h.z()-width;z<=h.z()+width;z++){
                int y=map.column(place.bx()+x,place.bz()+z).floor()+1;
                depth=Math.max(depth,Math.abs(y-h.floor()));
                must(y>=SEA+3&&h.floor()+h.eave()+6<LOW+DEPTH,"building bounds "+place.name());
            }
            plots++;
        }
    }
    static int breaks,seams,shallow=255,shallowVillage=255;
    static int checks,cliffs,gaps,deepest=700,highest=-100,brokenCrossings,waterConflict,unreachable;
    static void must(boolean ok,String cause){checks++;if(!ok)throw new AssertionError(cause);}
    public static void main(String[] args){
        for(int x=MIN_X;x<=MAX_X;x++)must(blockX(gridX(x))==x&&cellX(x)==Math.round(gridX(x)),"longitude");
        for(int z=MIN_Z;z<=MAX_Z;z++)must(blockZ(gridY(z))==z&&cellY(z)==Math.round(gridY(z)),"latitude");
        for(long seed:new long[]{143748,0,1,3,818,101,-45190,20261227,Long.MIN_VALUE,Long.MAX_VALUE}){
            long t=System.nanoTime();
            Atlas map=atlas(seed);
            HarbourChecks.verify(map);
            int hmin=700,hmax=-100;
            for(int y=0;y<H;y++)for(int x=0;x<W;x++) {
                var col=map.column(blockX(x),blockZ(y));
                if(col.flooded()!=(map.kind(x,y)==WATER)){if(waterConflict++<6)System.out.println("water mismatch "+x+","+y+" seed="+seed+" col="+col+" type="+map.kind(x,y));}
                if(map.kind(x,y)!=WATER&&!map.connected(x,y))unreachable++;
                must(col.bed()>=LOW+1&&col.floor()<=LOW+DEPTH-20,"outside build height");
                hmin=Math.min(hmin,col.bed());hmax=Math.max(hmax,col.floor());
                int m=map.connections(x,y);
                for(int bit=5;bit<=8;bit++)if((m&1<<bit)!=0){
                    int dx=bit%3-1,dz=bit/3-1;
                    int prev=col.floor();
                    for(int j=1;j<=SCALE;j++){
                        int bx=blockX(x)+j*dx,bz=blockZ(y)+j*dz;
                        var ground=map.column(bx,bz);
                        for(var p:Realm.PLACES){
                            int a=Math.abs(bx-p.bx()),b=Math.abs(bz-p.bz());
                            if(p.town()&&Math.max(a,b)>=Realm.WALL-5&&Math.max(a,b)<=Realm.WALL+5)
                                must(Math.min(a,b)==0,"road through a wall "+p.name());
                            if(!p.town()&&a<=3)must(bz-p.bz()<12||bz-p.bz()>18,"road through mill");
                        }
                        if(ground.flooded()){
                            if(gaps++<5)System.out.println("wet road "+seed+" "+x+","+y+" dir "+dx+","+dz+" step "+j);
                        }
                        if(Math.abs(prev-ground.floor())>1){
                            if(cliffs++<6)System.out.println("road cliff "+seed+" "+x+","+y+" dir "+dx+","+dz+" step "+j+" height "+prev+">"+ground.floor());
                        }
                        prev=ground.floor();
                    }
                }
            }
            for(int j:Atlas.FORDS){
                int bx=blockX(map.crossingX(j)),bz=blockZ(j);
                for(int d=-64;d<=64;d++)for(int a=-3;a<=3;a++){
                    var road=map.column(bx+d,bz+a);
                    must(road.span()&&road.floor()==SEA+5,"deck");
                }
                if(!map.hasRoad(map.crossingX(j),j))brokenCrossings++;
            }
            for(var p:Realm.PLACES){
                housing(map,p);
                int low=800,high=-100;
                for(int i=-3;i<=3;i++)for(int k=-3;k<=3;k++){
                    if(i==0&&k==0)continue;
                    var route=Terrain.route(seed,p.x()+i,p.y()+k,p.x(),p.y());
                    must(!route.isEmpty(),"dead end "+p.name()+i+"/"+k);
                    int wx=i,wz=k;
                    for(int tile:route){
                        int u=tile%W-p.x(),v=tile/W-p.y();
                        if(p.town()&&Math.min(Math.max(Math.abs(wx),Math.abs(wz)),Math.max(Math.abs(u),Math.abs(v)))<=1&&
                           Math.max(Math.abs(u),Math.abs(v))!=Math.max(Math.abs(wx),Math.abs(wz))&&
                           Math.max(Math.max(Math.abs(wx),Math.abs(wz)),Math.max(Math.abs(u),Math.abs(v)))>=2)
                            must(u==0&&wx==0||v==0&&wz==0,"path through wall");
                        wx=u;wz=v;
                    }
                }
                int radius=p.town()?68:32;
                for(int iz=-radius;iz<=radius;iz++)for(int ix=-radius;ix<=radius;ix++){
                    int x=p.bx()+ix,z=p.bz()+iz;
                    var site=map.column(x,z);
                    must(!site.flooded(),"flooded "+p.name());
                    int h=site.floor();
                    if(Math.abs(ix)<3||Math.abs(iz)<3){
                        low=Math.min(low,h); high=Math.max(high,h);
                    }
                    if(Math.abs(h-map.column(x-1,z).floor())>1||Math.abs(h-map.column(x,z-1).floor())>1){
                        if(seams++<8)System.out.println("step "+seed+" "+p.name()+" "+ix+","+iz);
                    }
                    if(p.town()&&Math.abs(iz)==Realm.WALL&&(Math.abs(ix)<=16||Math.abs(ix)>=53&&Math.abs(ix)<=67)){
                        int target=Math.abs(ix)<=16?0:Integer.signum(ix)*Realm.WALL;
                        if(h!=map.column(p.bx()+target,z).floor())breaks++;
                    }
                }
                if(p.town()){
                    for(int axis=0;axis<2;axis++)for(int sx:new int[]{-1,1})for(int sz:new int[]{-1,1}){
                        var ramp=Realm.stair(map,p.bx(),p.bz(),sx,sz,axis==0);
                        int lo=ramp.baseY(),hi=ramp.topY(),prev=lo;
                        steepest=Math.max(steepest,hi-lo);shallowest=Math.min(shallowest,hi-lo);
                        for(int a=17;a<=ramp.top()+1;a++){
                            int yy=map.column(p.bx()+sx*(axis==0?a:56),p.bz()+sz*(axis==0?56:a)).bed();
                            int surface=ramp.level(a,yy);
                            if(Math.abs(surface-prev)>1)steep++;
                            must(surface>=yy,"buried stair");
                            if(a==ramp.top())must(surface==yy+Realm.WALK,"landing");
                            prev=surface;
                        }
                    }
                    shallow=Math.min(shallow,high-low);
                }
                else shallowVillage=Math.min(shallowVillage,high-low);
                must(map.connected(p.x(),p.y()),"isolated town "+p.name()+" "+seed);
                var plaza=map.column(p.bx(),p.bz());
                must(!plaza.flooded()&&plaza.floor()==map.grade(Realm.near(p.bx(),p.bz())),"ground "+p.name());
            }
            deepest=Math.min(deepest,hmin);highest=Math.max(highest,hmax);
            System.out.printf(Locale.ROOT,"seed=%d bed=%d top=%d survey=%.1fms%n",seed,hmin,hmax,(System.nanoTime()-t)*1e-6);
        }
        System.out.println("Lots="+plots+" rotated="+turned+" maxCutOrFill="+depth);
        System.out.printf("checks=%d range=%d..%d cliffs=%d gaps=%d river=%d water=%d isolated=%d%n",checks,deepest,highest,cliffs,gaps,brokenCrossings,waterConflict,unreachable);
        System.out.println("townMin="+shallow+" villageMin="+shallowVillage+" gradeErrors="+seams+" gateAlignment="+breaks);
        System.out.println("Stair range="+shallowest+".."+steepest+" double steps="+steep);
        must(steep==0,"rampart pitch");
        must(cliffs==0&&brokenCrossings==0&&unreachable==0,"broken road");
        must(shallow>=7&&shallowVillage>=3&&breaks==0&&seams==0,"site grading");
        must(waterConflict==0&&gaps==0,"map and ground disagree");
        must(highest>360&&deepest<20,"insufficient relief");
    }
}
