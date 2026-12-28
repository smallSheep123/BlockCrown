package cn.blockcrown.sim;

import static cn.blockcrown.sim.FerryPlan.*;
import java.util.HashSet;

/** Assert the same wet edge for the campaign, travel and field, including
 * every boundary at which an old, entirely dry chunk could still exist. */
public final class FerryChecks {
    private static int checks;
    private static void must(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        checks++;
    }
    private static boolean visible(Terrain.Atlas map,FerryPlan plan,int x,int z,int level){
        var p=plan.field();
        int forward=p.z()-z,side=x-p.x();
        if(forward<3||Math.abs(side)>forward*1.1)return false;
        double eye=map.column(p.x(),p.z()).floor()+2.62;
        int samples=4*Math.max(forward,Math.abs(side));
        for(int k=1;k<samples;k++){
            double t=k/(double)samples;
            int i=p.x()+(int)Math.round(side*t),j=p.z()-(int)Math.round(forward*t);
            var cell=map.column(i,j);
            int post=plan.material(i,j)==LIGHT?4:plan.material(i,j)==PILE?1:0;
            if(cell.floor()+(cell.flooded()?.88:1)+post>eye+t*(level+.89-eye))return false;
        }
        return true;
    }
    private static void verify(Terrain.Atlas atlas,int id,boolean trace){
        var plan=atlas.ferry(id);
        var site=Realm.PLACES[id];
        var field=plan.field();
        must(plan.site==id&&plan.x==site.bx()&&plan.z==site.bz()-54,"wrong site");
        must(Math.abs(field.x()-plan.x)<=3&&field.z()==plan.z+APPROACH&&field.dz()==-1,"wrong entry");
        int water=0,left=0,right=0,daylight=0,deck=0,grade=Integer.MIN_VALUE;
        for(int x=plan.x-HALF;x<=plan.x+HALF;x++)for(int z=plan.z-DEPTH;z<=plan.z+DEPTH;z++){
            var cell=atlas.column(x,z);
            var old=atlas.original(x,z);
            boolean raised=plan.raised(x,z);
            must(cell.floor()==old.floor()+(raised?1:0)&&!old.flooded(),"old terrain height moved");
            int style=plan.material(x,z);
            if(Math.abs(x-plan.x)<=HALF_DECK){
                must(style==RAMP||style==TIE||style==DECK,"gap on approach");
                if(style!=RAMP){
                    if(deck++==0)grade=cell.floor();
                    must(grade==cell.floor(),"steps through deck");
                }
            }
            if(raised){
                must(Math.abs(x-plan.x)<=HALF_DECK&&!cell.flooded(),"raised bank");
                for(int k=0;k<4;k++){
                    int i=x+(k==0?-1:k==1?1:0),j=z+(k==2?-1:k==3?1:0);
                    must(cell.floor()-atlas.original(i,j).floor()<=1,"old chunk seam");
                }
            }
            must(cell.site()==id&&Terrain.blockX(Terrain.gridX(x))==x&&Terrain.blockZ(Terrain.gridY(z))==z,"projection");
            must(atlas.crop(x,z,cell)==0,"crops in water");
            must(cell.flooded()==(plan.material(x,z)==POOL),"shore mismatch");
            if(plan.material(x,z)==LIGHT)daylight++;
            if(!cell.flooded())continue;
            water++;
            must(cell.bed()+1==cell.floor()&&cell.road()>1&&cell.floor()>Terrain.SEA,"depth or road");
            for(int k=0;k<4;k++){
                int i=x+(k==0?-1:k==1?1:0),j=z+(k==2?-1:k==3?1:0);
                var near=atlas.column(i,j);
                must(near.floor()>=cell.floor()&&atlas.original(i,j).floor()>=cell.floor(),"spill");
                if(near.flooded())must(near.floor()==cell.floor(),"wet vertical face");
            }
            if(visible(atlas,plan,x,z,cell.floor())){
                if(x<plan.x)left++;else right++;
            }
        }
        int maxStep=0;
        for(int lane=-HALF_DECK;lane<=HALF_DECK;lane++){
            int last=-1;
            for(int j=-17;j<=17;j++){
                var col=atlas.column(plan.x+lane,plan.z+j);
                must(!col.flooded()&&col.floor()==col.bed(),"flooded deck");
                if(last>=0)maxStep=Math.max(maxStep,Math.abs(col.floor()-last));
                last=col.floor();
            }
        }
        if(trace)System.out.printf("seed=%d site=%d water=%d visible=%d+%d lanterns=%d step=%d deck=%d camera=%d%n",
            atlas.seed,id,water,left,right,daylight,maxStep,deck,field.x()-plan.x);
        if(atlas.seed==143748&&id==CLIFF){
            must(deck==9*15,"main deck not level");
            must(Math.abs(field.x()-plan.x)<=2,"oblique approach");
            for(int dz=0;dz<APPROACH;dz++)
                must(atlas.column(field.x(),field.z()-dz).floor()==grade,"obstructed view");
        }
        must(water>=400,"empty shallows");
        must(maxStep<=1,"impassable quay");
        must(left+right>=8,"hidden water");
        for(int count=1;count<=66;count++){
            var set=new HashSet<Integer>();
            for(int side=0;side<2;side++)for(int i=0;i<(side==0?count:Math.min(26,count));i++){
                boolean ally=side==0;
                var slot=plan.slot(ally,i,ally?count:Math.min(26,count));
                int x=field.bx(slot.lane(),slot.along()),z=field.bz(slot.lane(),slot.along());
                var col=atlas.column(x,z);
                must(!col.flooded()&&plan.apron(x,z)&&atlas.crop(x,z,col)==0,"wet deployment");
                must(set.add((x-plan.x)*128+(z-plan.z)),"overlap");
                if(ally)must(z>field.z()&&Math.abs(x-field.x())>=2&&z<=site.bz()-35,"front obstructed");
                else must(z<plan.z-DEPTH,"defenders on wrong bank");
            }
        }
    }
    public static void main(String[] args){
        boolean trace=args.length!=0;
        for(long seed:new long[]{143748,3981,82441922,0,1,3,818,101,-45190,20261227,Long.MIN_VALUE,Long.MAX_VALUE}){
            var map=Terrain.atlas(seed);
            verify(map,CLIFF,trace);verify(map,SAIL,trace);
        }
        System.out.println("Ferry checks passed "+checks);
    }
}
