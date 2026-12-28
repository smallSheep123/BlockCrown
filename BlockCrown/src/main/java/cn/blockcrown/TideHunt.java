package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Visage;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.common.ForgeMod;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.FieldMission.*;
import static net.minecraft.world.level.block.Blocks.*;

/** The silver forest trial. A missed step closes only that part of the
 * trial; it never deletes the shepherd or prevents the next test. */
final class TideHunt {
    private final TideOperation f;
    private final TrailRoad road;
    private final Vec3[] spoor=new Vec3[5],way=new Vec3[8];
    private final SiegeCart[] deer=new SiegeCart[6];
    private final Vec3[] away=new Vec3[6];
    private int tracks,stable=100,carried,started,bolt,rest;
    private float fall;
    private Vec3 trailhead,clearing,prior;
    Soldier wolf,herder;
    TideHunt(TideOperation field){
        f=field;road=new TrailRoad(f.ground.atlas,f.mission.site,134,false);
    }
    FieldPlan layout(){return road.plan(f.ground,0,0,10);}
    private Vec3 at(double d,double side){return road.at(f.ground,d,side);}
    private void spruce(Vec3 p,int h){
        f.marks.block(p,SPRUCE_LOG,.62,h,.62);
        for(int j=0;j<3;j++){
            double w=3.84-j*1.24;
            f.marks.block(p.add(0,h-3+j*1.3,0),SPRUCE_LEAVES,w,1.54,w);
        }
    }
    void start(){
        f.limit=3600;
        for(int i=0;i<5;i++){
            double d=15+i*20.5;
            Vec3 p=spoor[i]=at(d,i%2==0?1:-1);
            for(int j=0;j<3;j++){
                double dx=j%2==0?-.22:.22;
                f.marks.block(p.add(dx,.016,j*.35-.4),BROWN_TERRACOTTA,.19,.038,.33);
                f.marks.block(p.add(dx,.022,j*.35-.17),COARSE_DIRT,.17,.046,.088);
            }
            f.marks.block(p.add(.42,.02,.3),GREEN_WOOL,.29,.13,.28);
            spruce(at(d+3,i%2==0?6:-6),6+i%4);
        }
        for(int i=0;i<way.length;i++)way[i]=at(80-20*i,0);
        trailhead=at(100,0);clearing=at(-21,0);
        herder=f.actor(1,f.c.compact.decrees.effective(2),trailhead,"牧户");
        herder.occupation(1);herder.visage(Visage.local(f.c.seed,f.mission.site,1,2,true));
        herder.setNoAi(true);herder.setShiftKeyDown(true);herder.motion(Motion.SHELTER);
        wolf=f.actor(8+5,f.c.compact.decrees.effective(2),at(2,-3),"乌尔夫");
        wolf.setNoAi(true);wolf.motion(Motion.SIGNAL);
        f.target(spoor[0],"R 痕迹");
    }
    void keep(){
        f.tickets.keep(trailhead);f.tickets.keep(clearing);
        for(Vec3 p:spoor)f.tickets.keep(p);
    }
    private void cut(int index,boolean passed,Vec3 p){
        if(passed){f.flags|=1<<index;f.progress=Integer.bitCount(f.flags);}
        int x=(int)Math.floor(p.x),z=(int)Math.floor(p.z);
        Vec3 root=f.ground.required(x+3,z+2);
        spruce(root,6);
        Vec3 at=f.ground.required(x+2,z+1);
        float angle=TrailRoad.yaw(root.subtract(at));
        wolf.moveTo(at.x,at.y,at.z,angle,0);wolf.setYBodyRot(angle);wolf.setYHeadRot(angle);
        wolf.motion(passed?Motion.CHOP:Motion.PONDER);
        if(passed){
            f.marks.block(root.add(0,1.36,0),STRIPPED_BIRCH_LOG,.69,.12,.69);
            f.sound(root,SoundEvents.WOOD_HIT,.78f,.95f);
        }
    }
    private void next(boolean tracked){
        cut(0,tracked,tracked?trailhead:f.hero.position());
        f.stage=1;f.limit=f.now+20*60*12;
        f.target(trailhead,"R 背人");
    }
    private void carry(){
        f.stage=2;f.target(way[0],"背人");
        herder.setNoGravity(true);herder.noPhysics=true;
        herder.motion(Motion.SHELTER);
        carried=0;
    }
    private void layDown(boolean passed){
        Vec3 at=passed?way[7]:f.hero.position();
        cut(1,passed,at);
        Vec3 rest=at(-60,-2);
        herder.noPhysics=false;herder.setNoGravity(false);
        herder.moveTo(rest.x,rest.y,rest.z,f.plan.yaw(),0);
        herder.motion(Motion.COMFORT);
        f.stage=3;f.target(way[7],"林间空地");
        prior=null;
        for(int i=0;i<6;i++){
            int d=-53+i/2*11,sign=i%2==0?-1:1;
            Vec3 pos=at(d,sign*(4+i%3));
            deer[i]=f.model(SiegeCart.HIND,pos,TrailRoad.yaw(road.heading(d))+sign*66);
            away[i]=at(d+6,sign*(11+i%3));
            spruce(at(d-4,sign*8),6+i%4);
        }
    }
    boolean press(){
        if(f.stage==0&&tracks<5&&f.near(spoor[tracks],3.25)){
            f.sound(spoor[tracks],SoundEvents.GRASS_STEP,.85f,1.12f);
            if(++tracks<5)f.target(spoor[tracks],"R 痕迹");
            else f.target(trailhead,"R 牧户");
            return true;
        }
        if(f.stage==0&&tracks==5&&f.near(trailhead,3.4)){next(true);return true;}
        if(f.stage==1&&f.near(trailhead,3.5)){carry();return true;}
        return false;
    }
    private void back(){
        Vec3 direction=f.hero.getLookAngle().multiply(1,0,1).normalize();
        Vec3 seat=f.hero.position().subtract(direction.scale(.52)).add(0,.39,0);
        herder.setPos(seat);herder.setDeltaMovement(Vec3.ZERO);
        herder.setYRot(f.hero.getYRot());herder.setYBodyRot(f.hero.getYRot());herder.setYHeadRot(f.hero.getYRot());
        if(f.hero.onGround()){
            if(fall>1.2)stable-=Math.round(Math.min(30,fall*5));
            fall=0;
        }else fall=Math.max(fall,f.hero.fallDistance);
        if(f.now%10==0){
            if(f.hero.isSprinting())stable-=5;
            if(f.hero.getFluidTypeHeight(ForgeMod.WATER_TYPE.get())>1.12)stable-=9;
        }
        if(stable<=0){layDown(false);return;}
        if(f.near(way[carried],3.8)){
            if(++carried==8)layDown(true);
            else f.target(way[carried],"背人");
        }
    }
    private void stealth(){
        if(!f.near(way[7],5)&&started==0)return;
        if(started==0){started=f.now;f.target(clearing,"静步");}
        double movement=prior==null?0:f.hero.position().subtract(prior).horizontalDistanceSqr();
        prior=f.hero.position();
        double range=f.hero.isSprinting()?10:f.hero.isShiftKeyDown()?2.35:6.4;
        if(bolt==0){
            for(SiegeCart hind:deer){
                double d=f.hero.distanceToSqr(hind);
                if(d<2.5||movement>.0002&&d<range*range&&f.hero.hasLineOfSight(hind)){
                    bolt=f.now;f.sound(hind.position(),SoundEvents.GRASS_BREAK,.82f,.81f);break;
                }
            }
        }
        if(bolt>0){
            for(int i=0;i<deer.length;i++){
                SiegeCart animal=deer[i];
                Vec3 heading=away[i].subtract(animal.position()).multiply(1,0,1).normalize();
                if(away[i].distanceToSqr(animal.position())<.65)continue;
                Vec3 p=animal.position().add(heading.scale(.294));
                var floor=f.ground.exact((int)Math.floor(p.x),(int)Math.floor(p.z),true);
                if(floor!=null){
                    animal.setPos(p.x,floor.y,p.z);animal.setYRot(TrailRoad.yaw(heading));
                }
            }
        }
        if(bolt>0?f.now-bolt>=30:f.near(clearing,3.8)){
            cut(2,bolt==0,f.hero.position());f.stage=4;rest=f.now+35;
            f.target(wolf.position(),"乌尔夫");
        }
    }
    int play(){
        switch(f.stage){
            case 2->back();
            case 3->stealth();
            case 4->{if(f.now>=rest)return f.progress==3?SUCCESS:FAILURE;}
        }
        return ChapterScene.RUNNING;
    }
    int timeout(){
        if(f.stage==0){next(false);return ChapterScene.RUNNING;}
        if(f.stage<=2){layDown(false);f.limit=f.now+3600;return ChapterScene.RUNNING;}
        return FAILURE;
    }
    String hint(){
        return switch(f.stage){
            case 0->"已查 "+tracks+"/5 处足迹，"+(tracks<5?"继续找痕迹":"找到牧户");
            case 1->"靠近牧户背人";
            case 2->"背人已走 "+(carried*20)+"/160 格，稳度 "+Math.max(0,stable)+"%";
            case 3->"静步到林间空地"+(f.c.tales.with(2)?"，风向 ↑":"");
            default->"试炼 "+f.progress+"/3";
        };
    }
    int gauge(){return f.stage==2?Math.max(0,stable):f.progress*100/3;}
}
