package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static cn.blockcrown.Survey.*;
import static net.minecraft.client.CameraType.*;

/** Temporary, client-only silhouettes in the survey world. Observe the real
 * renderer's decision, including the second half of each mounted pair. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveySight {
    private static final int GUARD=-16251,MARE=-16252;
    private record Take(String key,CameraType camera,boolean friend,boolean horse,double x,double z,boolean cut){}
    private static final Take[] SHOTS={
        new Take("coat",THIRD_PERSON_BACK,true,false,0,3.14,true),
        new Take("clear",THIRD_PERSON_BACK,true,false,1.85,1.1,false),
        new Take("horse",THIRD_PERSON_BACK,true,true,0,3,true),
        new Take("pair",THIRD_PERSON_BACK,true,true,-2.14,.64,false),
        new Take("foe",THIRD_PERSON_BACK,false,true,0,3,false),
        new Take("first",FIRST_PERSON,true,false,0,-1.1,false),
        new Take("front",THIRD_PERSON_FRONT,true,false,0,-3,false),
        new Take("again",THIRD_PERSON_BACK,true,false,0,2.62,true)
    };
    private static int phase,delay,index,seen,dropped,checks,actors;
    private static boolean prior;
    private static CameraType old;
    private static Soldier soldier;
    private static Horse horse;
    private static void clear(Minecraft mc){
        if(soldier!=null&&mc.level!=null&&mc.level.getEntity(GUARD)==soldier)
            mc.level.removeEntity(GUARD,Entity.RemovalReason.DISCARDED);
        if(horse!=null&&mc.level!=null&&mc.level.getEntity(MARE)==horse)
            mc.level.removeEntity(MARE,Entity.RemovalReason.DISCARDED);
        soldier=null;horse=null;
    }
    private static void restore(Minecraft mc){
        clear(mc);
        if(old!=null){mc.options.setCameraType(old);mc.options.hideGui=prior;}
    }
    private static void fail(Minecraft mc,String reason){
        restore(mc);trace("SIGHT_END errors=1 step="+index+" "+reason);mc.stop();
    }
    private static void stage(Minecraft mc,Take t){
        clear(mc);
        if(mc.level.getEntity(GUARD)!=null||mc.level.getEntity(MARE)!=null)throw new AssertionError("occupied IDs");
        look(mc,180,0);
        mc.options.setCameraType(t.camera);mc.options.hideGui=true;
        var at=mc.player.position().add(t.x,0,t.z);
        soldier=BlockCrown.SOLDIER.get().create(mc.level);
        soldier.setId(GUARD);soldier.uniform(1,0,false);soldier.friendly(t.friend);soldier.identity(2);
        soldier.setNoAi(true);soldier.setNoGravity(true);
        soldier.moveTo(at.x,at.y,at.z,180,0);soldier.setYBodyRot(180);soldier.setYHeadRot(180);
        mc.level.putNonPlayerEntity(GUARD,soldier);
        if(t.horse){
            horse=EntityType.HORSE.create(mc.level);horse.setId(MARE);horse.setNoAi(true);horse.setNoGravity(true);
            horse.moveTo(at.x,at.y,at.z,180,0);horse.setYBodyRot(180);horse.setYHeadRot(180);
            mc.level.putNonPlayerEntity(MARE,horse);
            if(!soldier.startRiding(horse,true))throw new AssertionError("mount");
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true)
    public static void observe(RenderLivingEvent.Pre<?,?> e){
        if(phase!=2||delay<5)return;
        actors++;
        int flag=e.getEntity()==soldier?1:e.getEntity()==horse?2:0;
        if(e.isCanceled())dropped|=flag;else seen|=flag;
    }
    private static void advance(){phase++;delay=0;}
    static void tick(Minecraft mc){
        if(++delay>340){fail(mc,"timeout phase "+phase);return;}
        switch(phase){
            case 0->{
                if(!(mc.screen instanceof CampaignScreen)||delay<9)return;
                prior=mc.options.hideGui;old=mc.options.getCameraType();
                Net.send("practice",1,0);advance();
            }
            case 1->{
                if(!live(mc)||delay<32||!mc.player.onGround())return;
                mc.getToasts().clear();advance();
            }
            case 2->{
                if(!live(mc)){fail(mc,"unexpected departure");return;}
                Take t=SHOTS[index];
                look(mc,180,0);
                if(delay==1)stage(mc,t);
                if(mc.level.getEntity(GUARD)!=soldier||horse!=null&&mc.level.getEntity(MARE)!=horse){
                    fail(mc,"missing client silhouettes");return;
                }
                if(delay<11||delay<22&&(seen|dropped)==0)return;
                var cam=mc.gameRenderer.getMainCamera();
                trace("SIGHT_PASS key="+t.key+" seen="+seen+" dropped="+dropped+" dist="+
                    cam.getPosition().distanceTo(mc.player.getEyePosition())+" camera="+mc.options.getCameraType()+" actors="+actors+
                    " pos="+soldier.position()+" cam="+cam.getPosition()+" dir="+cam.getLookVector()+
                    " hero="+mc.player.position()+" added="+(mc.level.getEntity(GUARD)==soldier)+" removed="+soldier.isRemoved());
                actors=0;
                int expected=t.horse?3:1;
                if(seen!=(t.cut?0:expected)||dropped!=(t.cut?expected:0)){
                    trace("SIGHT_BAD renderer "+t.key);checks-=10;
                }
                capture("sight-"+t.key);checks++;
                delay=dropped=seen=0;
                if(++index==SHOTS.length){restore(mc);Net.send("open",0,0);advance();}
            }
            case 3->{
                if(!(mc.screen instanceof CampaignScreen)||delay<8)return;
                if(mc.options.getCameraType()!=old||mc.options.hideGui!=prior||mc.level.getEntity(MARE)!=null||
                    mc.level.getEntity(GUARD)!=null){fail(mc,"not restored");return;}
                if(checks!=SHOTS.length){fail(mc,"incomplete samples");return;}
                trace("SIGHT_END errors=0 views="+checks+" restored=true");Survey.complete(mc);
            }
        }
    }
}
