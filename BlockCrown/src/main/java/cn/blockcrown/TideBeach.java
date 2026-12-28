package cn.blockcrown;

import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Terrain;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.FieldMission.*;
import static net.minecraft.world.level.block.Blocks.*;

/** The dry beach is the real surveyed sand. The rising edge is an optical
 * cue only: no water ticks, fake floors, block edits or persistent effects. */
final class TideBeach {
    private final TideOperation f;
    private final TideShore coast;
    private final Display.BlockDisplay[] wash=new Display.BlockDisplay[16];
    private final SiegeCart[] birds=new SiegeCart[5];
    final Vec3[] clues=new Vec3[3];
    private final String[] names={"空舱","新车辙","麻袋上的分批记号"};
    Vec3 post;
    private int begin,duration;
    private boolean landed;
    TideBeach(TideOperation field){f=field;coast=f.shore;}
    private Vec3 at(int u,int inland){
        int x=coast.x()+u,z=coast.bank(u)-inland;
        return f.ground.required(x,z);
    }
    private void guide(){
        if(f.stage==0){f.target(post,"R 比对水痕");return;}
        int best=-1;
        double score=Double.MAX_VALUE;
        for(int i=0;i<3;i++)if((f.flags&1<<i)==0){
            double d=f.hero.distanceToSqr(clues[i]);
            if(d<score){best=i;score=d;}
        }
        if(best<0||f.progress>=2&&score>23*23)f.target(post,"R 上岸");
        else f.target(clues[best],"R "+names[best]);
    }
    void start(Vec3 entry){
        post=at(-59,3);
        f.flags=f.ch.flags&7;f.progress=Integer.bitCount(f.flags);
        f.marks.block(post,STRIPPED_DARK_OAK_LOG,.54,2.29,.54);
        f.marks.block(post,MOSSY_COBBLESTONE,.66,.47,.66);
        f.marks.block(post.add(0,.47,0),STRIPPED_SPRUCE_LOG,.6,.59,.6);
        for(int i=0;i<5;i++)f.marks.block(post.add(0,.87+i*.25,0),i==1?ORANGE_WOOL:WHITE_WOOL,.63,.052,.63);
        f.marks.block(post.add(0,2.29,0),LANTERN,.8,.8,.8);
        clues[0]=at(58,2);clues[1]=at(49,6);clues[2]=at(61,6);
        // The landward gunwale rests on the final sand shelf. Put the
        // opposite rail and the keel out over the water, even on a steep lip.
        f.model(SiegeCart.WRECK,new Vec3(coast.x()+57.5,Terrain.SEA+2,coast.bank(57)+1.42),0);
        // Split ruts and a bare loading cradle in the empty hold.
        for(int lane:new int[]{5,7})for(int n=0;n<8;n++){
            Vec3 p=at(51-n,lane);
            f.marks.block(p,COARSE_DIRT,1,.047,.32);
        }
        for(int i=0;i<3;i++){
            Vec3 p=at(60+i,6);
            f.marks.block(p,i==2?LIGHT_GRAY_WOOL:WHITE_WOOL,.87,.8,.91);
            f.marks.block(p.add(0,.8,0),BROWN_WOOL,.47,.18,.5);
            for(int j=0;j<=i;j++)f.marks.block(p.add(-.2+j*.18,.2,0),RED_TERRACOTTA,.073,.35,.937);
        }
        for(int i=0;i<wash.length;i++){
            int u=i*8-60;
            Vec3 here=at(u,0);
            wash[i]=f.marks.strip(here.add(0,-.042,2.7),CYAN_STAINED_GLASS,8.12,.074,5.04);
        }
        for(int i=0;i<birds.length;i++)birds[i]=f.model(SiegeCart.TERN,post.add(i*2,7+i*.35,9),-90);
        guide();
    }
    void keep(){
        f.tickets.keep(clues[0]);
        for(int i=0;i<wash.length;i+=2)f.tickets.keep(wash[i].position());
    }
    boolean press(){
        if(f.near(post,3.25)){
            if(f.stage==0){
                f.stage=1;begin=f.now;
                duration=20*f.c.stories.tasks.waterSeconds(f.mission.site,240);
                f.limit=begin+duration;
                f.sound(post,SoundEvents.BELL_BLOCK,1,.88f);
                if(f.companion!=null)f.companion.motion(Motion.PONDER);
            }else if(f.progress>0||f.now-begin>=100)landed=true;
            guide();return true;
        }
        if(f.stage==0)return false;
        for(int i=0;i<3;i++)if((f.flags&1<<i)==0&&f.near(clues[i],3.35)){
            f.flags|=1<<i;f.progress=Integer.bitCount(f.flags);
            f.sound(clues[i],SoundEvents.EXPERIENCE_ORB_PICKUP,.7f,1+i*.22f);
            guide();return true;
        }
        return false;
    }
    int play(){
        if(f.alarm)return ChapterScene.RUNNING;
        if(landed)return f.progress>=2?SUCCESS:FAILURE;
        int elapsed=f.stage==0?0:f.now-begin;
        int left=f.stage==0?Integer.MAX_VALUE:duration-elapsed;
        double flood=Math.max(0,1-left/1750.);
        int offset=f.hero.getBlockX()-coast.x();
        int inland=coast.bank(offset)-f.hero.getBlockZ();
        boolean wet=f.stage>0&&Math.abs(offset)<=65&&inland>=0&&inland<=3+flood*2;
        if(f.now%5==0)f.muddy(wet);
        if(f.now%8==0){
            for(int i=0;i<wash.length;i++){
                int u=i*8-60;
                double sweep=Math.sin(f.now*.043+i*.44)*.37;
                double z=coast.bank(u)+.73+sweep-flood*4.8;
                wash[i].setPos(wash[i].getX(),wash[i].getY(),z);
                if(Math.abs(u-offset)<9)f.level.sendParticles(ParticleTypes.SPLASH,wash[i].getX()+4,
                    wash[i].getY()+.1,z,4,2.7,.07,.26,.025);
            }
            guide();
        }
        if(f.now%2==0)for(int i=0;i<birds.length;i++){
            double angle=f.now*.012+i*.22,u=Math.sin(angle)*43+Math.max(-14,Math.min(14,offset*.29));
            SiegeCart bird=birds[i];
            Vec3 p=new Vec3(coast.x()+u,Terrain.SEA+8+i*.6+Math.cos(angle*2)+flood*5,
                coast.bank((int)u)+12+Math.cos(angle)*5-flood*12);
            bird.setYRot(TrailRoad.yaw(p.subtract(bird.position())));bird.setPos(p);
        }
        if(left==1200){
            f.say("涨潮了！快回岸上来，再晚退路就被淹了！");
            if(f.companion!=null)f.companion.motion(Motion.SIGNAL);
        }
        if(left==1200||left==600||left<280&&left%60==0)
            f.hero.playNotifySound(SoundEvents.BELL_BLOCK,net.minecraft.sounds.SoundSource.BLOCKS,.82f,.85f);
        return ChapterScene.RUNNING;
    }
    int flood(){
        if(f.stage==0||f.alarm)return FAILURE;
        f.alarm=true;f.limit=f.now+35;f.muddy(false);
        Vec3 p=at(-60,5);
        f.hero.teleportTo(f.level,p.x,p.y,p.z,f.plan.yaw(),8);
        f.hero.setDeltaMovement(Vec3.ZERO);f.hero.fallDistance=0;
        f.hero.setHealth(Math.max(1,f.hero.getHealth()-.4f*f.hero.getMaxHealth()));
        if(f.companion!=null){f.companion.motion(Motion.COMFORT);f.target(f.companion.position(),"弥罗");}
        return ChapterScene.RUNNING;
    }
    String hint(){
        if(f.stage==0)return "靠近木桩比对水痕";
        return "已查 "+f.progress+"/3 条线索，"+(f.progress>=2?"继续查船或原路上岸":"继续查船");
    }
}
