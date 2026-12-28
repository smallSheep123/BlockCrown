package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;

/** A real three-way exchange in the scratch world. The player stays off the road.
 * No injected attack, damage, rescue, or victory. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyEscort {
    private static final int X=Realm.PLACES[0].bx()-3,Z=Realm.PLACES[0].bz()-170;
    private static volatile String fail;
    private static volatile boolean ready,placed,stopped,returned;
    private static volatile int clock;
    // Server owns the combatants. Publish IDs and the camera anchor once through placed.
    private static Soldier bandit,bow,guard;
    private static int enemyId,bowId,guardId,aimAt,impact,merit,battles;
    private static float bowHp,enemyHp;
    private static boolean answering,protectedBlow;
    private static Vec3 road;
    private static ListTag gear;
    private static int phase,age,oldFov;
    private static boolean oldGui,raised,shot;
    private static CameraType oldCamera;
    private static ArmorStand eye;

    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void drive(Minecraft mc,Consumer<ServerPlayer> action){
        SurveyTowns.drive(mc,p->{
            try{action.accept(p);}
            catch(AssertionError|RuntimeException ex){fail=ex.toString();}
        });
    }
    private static void seed(ServerPlayer p){
        check("escort".equals(System.getProperty("blockcrown.survey"))&&
            p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch)&&
            p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a scratch world");
        var c=CampaignData.get(p).state;
        check(c.seed==143748L&&c.battles==0&&c.here==0&&c.career.covered==0,"fresh campaign");
        c.career.realm=0;c.career.rank=1;c.troops=new int[]{0,1,1,0};c.time=108;c.paused=true;
        c.setFoot(X,Z,false);
        var band=c.parties.get(4);
        band.count=1;band.x=c.x;band.y=c.y+25./Terrain.SCALE;band.camp=-1;c.encounter=4;
        check(c.here<0&&c.defence()<0&&band.kind==1&&!band.expedition,"road bandit");
        battles=c.battles;merit=c.career.merit;gear=p.getInventory().save(new ListTag());
        Net.sendView(p,c,0);ready=true;
    }
    private static void stand(Soldier man,Vec3 at,float yaw){
        man.getNavigation().stop();man.moveTo(at.x,at.y,at.z,yaw,0);
        man.setYHeadRot(yaw);man.setYBodyRot(yaw);man.setDeltaMovement(Vec3.ZERO);
    }
    private static void place(ServerPlayer p){
        var level=p.serverLevel();
        var ground=new FieldGround(level,143748L);
        road=ground.required(X+3,Z+7);
        var fighters=level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(70));
        for(var s:fighters){
            if(!s.friendly()&&s.role==0)bandit=s;
            if(s.friendly()&&s.role==1)guard=s;
            if(s.friendly()&&s.role==2)bow=s;
        }
        check(fighters.size()==3&&bandit!=null&&guard!=null&&bow!=null&&bow.archery!=null&&
            guard.hand.field==bandit.hand.field&&bandit.combo==0&&guard.combo==0,"expected three fresh combatants");
        enemyId=bandit.getId();guardId=guard.getId();bowId=bow.getId();
        bow.setNoAi(true);stand(bow,road,0);
        stand(bandit,road.add(0,0,1.5),180);
        stand(guard,road.add(2.1,0,1.5),90);
        guard.nextStrike=50;
        var edge=ground.required(X+7,Z+2);
        p.teleportTo(level,edge.x,edge.y,edge.z,37,6);
        enemyHp=bandit.getHealth();bowHp=bow.getHealth();
        check(bandit.distanceToSqr(p)>25&&bandit.hasLineOfSight(bow)&&guard.hasLineOfSight(bandit)
            &&guard.hasLineOfSight(bow)&&!guard.isNoAi()&&!bandit.isNoAi(),"blocked road");
        trace("ESCORT_START bandit="+enemyId+" guard="+guardId+" bow="+bowId+" road="+road+
              " gaps="+bandit.distanceTo(bow)+"/"+guard.distanceTo(bandit)+"/"+guard.distanceTo(bow));
        placed=true;
    }
    // CampaignServer.step runs at NORMAL. Inspect the damage and wind-ups after that exact step.
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        if(!ready||fail!=null||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p)||
                p.level().dimension()!=Battle.DIM)return;
        try{
            if(++clock==12)place(p);
            if(!placed)return;
            var blades=guard.hand.field;
            check(blades.covered==0,"AI rescue credited to player");
            if(protectedBlow)return;
            check(bow.getHealth()==bowHp,"archer hit during opening");
            if(aimAt==0){
                check(clock<52,"no opening chop");
                if(bandit.marked==null)return;
                check(bandit.marked==bow&&bandit.gesture()==Motion.CHOP&&bandit.combo==1&&guard.combo==0
                    &&guard.distanceToSqr(bandit)<=7.29&&bandit.getHealth()==enemyHp,"wrong opening target or distance");
                aimAt=clock;impact=bandit.impactAt;
                trace("ESCORT_CHOP at="+clock+" impact="+impact+" bowHp="+bowHp+" enemyHp="+enemyHp);
            }
            int t=clock-aimAt;
            if(!answering&&guard.marked!=null){
                check(t==4&&guard.marked==bandit&&guard.gesture()==Motion.RIPOSTE&&guard.impactAt==impact-1
                      &&bandit.marked==bow&&bandit.getHealth()==enemyHp,"wrong timing or ordinary attack at +"+t);
                trace("ESCORT_RIPOSTE at=+"+t+" impact="+guard.impactAt);
                answering=true;
            }
            if(!stopped&&blades.rescues>0){
                check(answering&&t==10&&bandit.getHealth()<enemyHp&&bandit.marked==null&&bandit.impactAt<0,
                    "damage or cancellation missing at +"+t);
                trace("ESCORT_STOP at=+"+t+" rescues="+blades.rescues+" covered="+blades.covered+
                    " bowHp="+bow.getHealth()+" enemyHp="+bandit.getHealth()+" impact="+bandit.impactAt);
                stopped=true;
            }
            if(t>=Motion.delay(Motion.CHOP)+2){
                check(stopped&&bandit.marked==null&&bandit.impactAt<0,"first chop was not interrupted");
                trace("ESCORT_SAFE originalImpactPassed=true bowHp="+bow.getHealth()+" rescues="+blades.rescues);
                protectedBlow=true;bow.setNoAi(false);
            }
        }catch(AssertionError|RuntimeException ex){fail=ex.toString();}
    }
    private static void frame(Minecraft mc){
        Vec3 target=road.add(.84,1.24,1.07);
        Vec3 from=target.add(4.08,.28,-3.12);
        check(mc.level.noCollision(new AABB(from,from).inflate(.15)),"camera obstructed");
        double d=from.subtract(target).horizontalDistance();
        double aspect=mc.getWindow().getWidth()/(double)mc.getWindow().getHeight();
        int fov=(int)Math.ceil(Math.toDegrees(2*Math.atan(Math.max(3.34,5.04/aspect)/(2*d))));
        float yaw=(float)Math.toDegrees(Math.atan2(from.x-target.x,target.z-from.z));
        float pitch=(float)Math.toDegrees(Math.atan2(from.y-target.y,d));
        oldGui=mc.options.hideGui;oldCamera=mc.options.getCameraType();oldFov=mc.options.fov().get();
        eye=new ArmorStand(mc.level,from.x,from.y,from.z);
        eye.setPos(from.x,from.y-eye.getEyeHeight(),from.z);
        eye.setYRot(eye.yRotO=yaw);eye.yHeadRot=eye.yHeadRotO=yaw;eye.setXRot(eye.xRotO=pitch);
        eye.xo=eye.getX();eye.yo=eye.getY();eye.zo=eye.getZ();
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
        mc.options.fov().set(fov);mc.setCameraEntity(eye);
    }
    private static void release(Minecraft mc){
        if(eye==null)return;
        if(mc.player!=null)mc.setCameraEntity(mc.player);
        mc.options.setCameraType(oldCamera);mc.options.hideGui=oldGui;mc.options.fov().set(oldFov);eye=null;
    }
    // Use actual client animation frames, not server time or a pose imposed by the test.
    @SubscribeEvent public static void render(TickEvent.RenderTickEvent e){
        if(eye==null||shot||fail!=null||e.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getInstance();
        if(!live(mc)||mc.getCameraEntity()!=eye||!(mc.level.getEntity(guardId) instanceof Soldier front)||
            !(mc.level.getEntity(enemyId) instanceof Soldier foe)||!(mc.level.getEntity(bowId) instanceof Soldier archer)||
            !archer.isAlive()||front.gesture()!=Motion.RIPOSTE)return;
        float t=front.gestureTime(front.tickCount+mc.getFrameTime());
        if(!raised&&foe.gesture()==Motion.CHOP&&t>=2.4&&t<6){
            capture("escort-guard");raised=true;
        }
        if(stopped&&t>=5.6&&t<Motion.duration(Motion.RIPOSTE)&&(foe.hurtTime>0||foe.getHealth()<enemyHp)){
            capture("escort-strike");shot=true;
            trace("ESCORT_PHOTO time="+t+" hurt="+foe.hurtTime+" guard="+raised);
        }
    }
    private static void verify(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(stopped&&protectedBlow&&guard.hand.field.rescues>0&&guard.hand.field.covered==0,"missing AI rescue");
        check(p.level()==p.getServer().overworld()&&c.battles==battles+1&&c.encounter<0&&c.victories==1,
            "no natural win "+c.message);
        check(c.career.covered==0&&c.career.merit-merit==2&&c.career.personalKills==0&&
            c.chronicle.pages.stream().noneMatch(a->a.detail.contains("护援军功")||a.detail.contains("替同袍截刀")),
            "false player credit "+c.career.recordOfArms()+" merit="+(c.career.merit-merit));
        check(!p.getPersistentData().contains(Battle.BACKUP)&&gear.equals(p.getInventory().save(new ListTag())),"kit leaked");
        trace("ESCORT_RETURN rescues="+guard.hand.field.rescues+" covered="+c.career.covered+
            " merit="+(c.career.merit-merit)+" kills="+c.career.personalKills+" inventory=true");
        ready=placed=false;guard=bow=bandit=null;returned=true;
    }
    private static void nextPhase(){age=0;phase++;}
    static void tick(Minecraft mc){
        if(++age>400||fail!=null){
            release(mc);trace("ESCORT_END errors=1 stage="+phase+" clock="+clock+" fail="+fail);
            mc.stop();return;
        }
        switch(phase){
            case 0->{if(mc.screen instanceof CampaignScreen&&age>8){drive(mc,SurveyEscort::seed);nextPhase();}}
            case 1->{if(ready&&age>5){Net.send("fight",0,0);nextPhase();}}
            case 2->{
                if(!placed||!live(mc))return;
                mc.getToasts().clear();
                try{frame(mc);}catch(AssertionError|RuntimeException ex){fail=ex.toString();}
                nextPhase();
            }
            case 3->{
                if(shot&&clock>69)release(mc);
                if(mc.screen instanceof CampaignScreen){release(mc);drive(mc,SurveyEscort::verify);nextPhase();}
            }
            case 4->{
                if(!returned||age<7)return;
                if(!shot){fail="no client contact frame";return;}
                trace("ESCORT_END errors=0 verified=true shot=true guard="+raised);Survey.complete(mc);
            }
        }
    }
}
