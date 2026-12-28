package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;

/** One actual road and four short encounters with the same pair of roster slots.
 * Fix the opener's beat and the interval to the next swing. The soldiers choose
 * the reaction, path and counter. No scripted contact, invincibility or damage. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyFootwork {
    private static final int X=Realm.PLACES[0].bx()-3,Z=Realm.PLACES[0].bz()-170;
    private static final String[] CASES={"novice","step","wall","counter"};
    private static volatile Trial current;
    private static final boolean REEL=Boolean.getBoolean("blockcrown.reel");
    private static final int TICKS=24;
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void stand(Soldier s,Vec3 at,float yaw){
        s.getNavigation().stop();s.moveTo(at.x,at.y,at.z,yaw,0);
        s.setYHeadRot(yaw);s.setYBodyRot(yaw);s.setDeltaMovement(Vec3.ZERO);
    }
    private static final class Trial {
        // Client state
        int phase,age,round,fov;
        boolean framed,hidden,up,after;
        int startFrame,recorded;
        CameraType camera;
        // Server state
        final String world=scratch;
        int beat,caseId,raised,reacted,counter;
        volatile int contact;
        Soldier guard,foe;
        Vec3 post;
        ListTag bag;
        float hp,enemy;
        int slot;
        volatile String failure;
        volatile boolean ready,placed,done,back;
        volatile int elapsed,guardId,foeId;
        String name(){return CASES[caseId];}
        void drive(Minecraft mc,Consumer<ServerPlayer> action){
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                try{action.accept(server.getPlayerList().getPlayers().get(0));}
                catch(AssertionError|RuntimeException e){failure=e.toString();}
            });
        }
        void setup(ServerPlayer p,int which){
            check("footwork".equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)
                &&p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"scratch world");
            var c=CampaignData.get(p).state;
            check(c.seed==143748L&&c.battles==which&&c.encounter<0,"campaign");
            caseId=which;beat=raised=contact=reacted=counter=elapsed=0;guard=foe=null;
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            c.troops=new int[]{1,0,0,0};c.company=new Company();
            if(which!=0)c.company.issued=c.company.contracts=1;
            c.career.wounds=0;c.time=108;c.paused=true;c.setFoot(X,Z,false);
            var patrol=c.parties.get(4);
            patrol.kind=2;patrol.count=1;patrol.camp=-1;patrol.inactiveUntil=0;
            patrol.x=c.x;patrol.y=c.y+25./Terrain.SCALE;patrol.faction=1;c.encounter=4;
            check(c.here<0&&c.defence()<0&&patrol.hero<0&&!patrol.expedition,"field");
            placed=done=back=false;
            Net.sendView(p,c,0);ready=true;
        }
        void stage(ServerPlayer p){
            var level=p.serverLevel();
            var ground=new FieldGround(level,143748L);
            var road=ground.required(X+3,Z+7);
            var men=level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(70));
            for(var s:men){
                if(s.friendly()&&s.role==0)guard=s;
                if(!s.friendly()&&s.role==1)foe=s;
            }
            check(men.size()==2&&foe!=null&&guard!=null&&guard.hand.field==foe.hand.field&&
                !foe.isNoAi()&&!guard.isNoAi()&&foe.combo==0&&guard.combo==0,"two real fighters");
            check(guard.hand.skill==(caseId==0?0:1)&&foe.hand.skill==1,"training");
            guardId=guard.getId();foeId=foe.getId();
            // One iron sword from the east. The third guard receives the normal wall order.
            stand(guard,road.add(-1,0,0),-90);stand(foe,road.add(1,0,0),90);
            post=guard.position();
            foe.combo=Math.floorMod((caseId==3?0:3)-foe.face(),12);
            guard.hand.mix=0;
            foe.nextStrike=85;guard.nextStrike=128;
            hp=guard.getHealth();enemy=foe.getHealth();
            var observer=ground.required(X+3,Z+2).add(-.46,0,0);
            p.teleportTo(level,observer.x,observer.y,observer.z,0,4);
            if(caseId==2)CampaignServer.command(p,"command",2,0);
            check(guard.hasLineOfSight(foe)&&foe.hasLineOfSight(guard)&&foe.distanceToSqr(guard)<5.55,
                "bad setup");
            trace("FOOT_START "+name()+" guard="+guardId+" skill="+guard.hand.skill+" wall="+(caseId==2)+
                " enemy="+foeId+" post="+post+" eye="+observer+" hp="+hp);
            placed=true;
        }
        void observe(ServerPlayer p){
            if(++beat==12)stage(p);
            if(!placed||done)return;
            var blades=guard.hand.field;
            if(raised==0){
                check(beat<=96,"missed opening");
                if(foe.marked==null)return;
                check(foe.marked==guard&&foe.gesture()==(caseId==3?Motion.CUT:Motion.BREAK)&&
                    guard.combo==0&&guard.getHealth()==hp&&guard.onGround(),"opener "+foe.gesture());
                check(guard.position().distanceToSqr(post)<.02,"moved before attack");
                raised=beat;contact=Motion.delay(foe.gesture());
                trace("FOOT_OPEN "+name()+" at="+beat+" action="+foe.gesture()+" gap="+guard.distanceTo(foe)+
                    " ready="+guard.isBlocking()+" read="+(guard.hand.read!=null));
            }
            int t=beat-raised;
            elapsed=t;
            if(reacted==0&&(guard.gesture()==Motion.STEP||guard.gesture()==Motion.GUARD)){
                reacted=t;trace("FOOT_REACT "+name()+" at=+"+t+" action="+guard.gesture());
            }
            if(t<contact){
                check(foe.marked==guard&&guard.getHealth()==hp&&foe.getHealth()==enemy,"early strike");
            }
            if(t==contact){
                double cosine=foe.strikeLine.dot(Battle.line(foe,guard));
                double shift=Math.abs(guard.getZ()-post.z);
                float loss=hp-guard.getHealth();
                trace("FOOT_CONTACT "+name()+" at=+"+t+" lateral="+shift+" cosine="+cosine+
                    " hurt="+loss+" steps="+blades.steps+" missed="+blades.slipped+" open="+blades.openings+
                    " blocks="+blades.shields+" hitTick="+guard.hurtTime);
                switch(caseId){
                    case 0->check(blades.steps==0&&loss>0&&shift<.05&&blades.shields==0,"novice");
                    case 1->check(blades.steps==1&&reacted==3&&blades.slipped==1&&loss==0&&shift>.9&&
                        cosine<.90&&guard.hurtTime==0&&guard.getAbsorptionAmount()==0,"sidestep");
                    case 2->check(blades.steps==0&&blades.openings==1&&blades.shields==1&&shift<.1&&
                        guard.hand.recover>beat,"wall not held");
                    case 3->check(blades.steps==0&&blades.shields==1&&loss==0&&reacted==3,"block");
                }
            }
            if(caseId==3&&guard.marked!=null&&counter==0){
                check(guard.marked==foe&&guard.gesture()==Motion.RIPOSTE&&t==contact+5,"late reply "+t);
                counter=t;trace("FOOT_ANSWER at=+"+t+" guard="+guardId+" target="+foeId);
            }
            if(t==contact+11&&caseId==3){
                boolean blocked=blades.shields==2&&foe.hand.blockedId==guardId;
                check(counter>0&&blades.counters==1&&guard.getHealth()==hp&&
                    (foe.getHealth()<enemy||blocked),"reply missed "+counter+" gap="+guard.distanceTo(foe));
                trace("FOOT_REPLIED at=+"+t+" damage="+(enemy-foe.getHealth())+" enemyShield="+blocked+
                    " guardHP="+guard.getHealth());
            }
            if(t>=contact+16){
                check(blades.checks+blades.answers+blades.covered==0,"false player credit");
                done=true;
            }
        }
        void inspect(ServerPlayer p){
            var c=CampaignData.get(p).state;
            check(p.level()==p.getServer().overworld()&&c.battles==caseId+1&&c.encounter<0,"settlement");
            check(c.career.parries+c.career.replies+c.career.covered+c.career.personalKills==0&&
                !p.getPersistentData().contains(Battle.BACKUP)&&bag.equals(p.getInventory().save(new ListTag()))
                &&p.getInventory().selected==slot,"restore");
            trace("FOOT_RETURN "+name()+" restored=true credited=0");
            ready=false;back=true;
        }
        void frame(Minecraft mc){
            hidden=mc.options.hideGui;camera=mc.options.getCameraType();fov=mc.options.fov().get();
            mc.getToasts().clear();mc.options.hideGui=true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.fov().set(58);
            look(mc,0,4);up=after=false;framed=true;
            startFrame=-1;recorded=0;
        }
        void restore(Minecraft mc){
            if(!framed)return;
            framed=false;mc.options.hideGui=hidden;mc.options.setCameraType(camera);mc.options.fov().set(fov);
        }
        // Anchor all four lanes at the first displayed frame of the same tell.
        // Never capture menus or another world. Reject gaps instead of inventing frames.
        void take(Minecraft mc,Soldier attacker){
            if(startFrame<0){
                if(attacker.gesture()!=(round==3?Motion.CUT:Motion.BREAK))return;
                startFrame=attacker.tickCount;
                trace("FOOT_FILM "+CASES[round]+" start="+startFrame+" motionAge="+
                    attacker.gestureTime(startFrame+mc.getFrameTime())+" serverOffset="+elapsed);
            }
            int frame=attacker.tickCount-startFrame;
            if(frame<recorded||recorded==TICKS)return;
            check(frame==recorded,"frame dropped "+recorded+" to "+frame);
            String file=String.format(java.util.Locale.ROOT,"v3-feet-%s-%02d.png",CASES[round],frame);
            net.minecraft.client.Screenshot.grab(mc.gameDirectory,file,mc.getMainRenderTarget(),ignored->{});
            if(++recorded==TICKS)trace("FOOT_FILM_DONE "+CASES[round]+" frames="+recorded);
        }
        void photo(Minecraft mc){
            if(!live(mc)||!framed||!placed||mc.getOverlay()!=null||mc.getCameraEntity()!=mc.player||
                !(mc.level.getEntity(guardId) instanceof Soldier a)||!(mc.level.getEntity(foeId) instanceof Soldier b))return;
            if(REEL)take(mc,b);
            if(after)return;
            int t=elapsed;
            if(!up&&t>=5&&t<contact&&b.gesture()==(round==3?Motion.CUT:Motion.BREAK)){
                capture("foot-"+CASES[round]+"-up");up=true;
            }
            if(up&&t>=contact+(round==3?12:2)&&((round==0&&a.hurtTime>0)||(round==1&&a.gesture()==Motion.STEP)||
                (round==2&&a.gesture()==Motion.STAGGER)||(round==3&&a.gesture()==Motion.RIPOSTE&&(b.hurtTime>0||b.shieldImpactAge()<5)))){
                capture("foot-"+CASES[round]);after=true;
            }
        }
        void next(){phase++;age=0;}
        void play(Minecraft mc){
            if(++age>325||failure!=null){
                restore(mc);trace("FOOT_END errors=1 round="+round+" phase="+phase+" t="+elapsed+" reason="+failure);
                mc.stop();return;
            }
            switch(phase){
                case 0->{if(mc.screen instanceof CampaignScreen&&age>8){int r=round;drive(mc,p->setup(p,r));next();}}
                case 1->{if(ready&&age>5){Net.send("fight",0,0);next();}}
                case 2->{if(placed&&live(mc)){frame(mc);next();}}
                case 3->{if(done){
                    if(REEL&&recorded<TICKS&&age<160)return;
                    if(REEL&&recorded<TICKS||!up||!after){
                        failure="missing pictures "+up+"/"+after+" clip "+recorded;return;
                    }
                    Net.send("open",0,0);next();
                }}
                case 4->{if(age>3){Net.send("open",0,0);next();}}
                case 5->{if(mc.screen instanceof CampaignScreen){restore(mc);drive(mc,this::inspect);next();}}
                case 6->{if(back&&!ready&&age>5){
                    if(++round<CASES.length){phase=age=0;return;}
                    trace("FOOT_END errors=0 rounds="+round+" photos="+(round*2));
                    current=null;Survey.complete(mc);
                }}
            }
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent event){
        Trial t=current;
        if(t==null||!t.ready||t.failure!=null||event.phase!=TickEvent.Phase.END||
            !(event.player instanceof ServerPlayer p)||p.level().dimension()!=Battle.DIM)return;
        try{t.observe(p);}catch(AssertionError|RuntimeException ex){t.failure=ex.toString();}
    }
    @SubscribeEvent public static void render(TickEvent.RenderTickEvent event){
        Trial t=current;
        if(t==null||!t.framed||t.failure!=null||event.phase!=TickEvent.Phase.END)return;
        try{t.photo(Minecraft.getInstance());}catch(AssertionError|RuntimeException ex){t.failure=ex.toString();}
    }
    static void tick(Minecraft mc){
        if(current==null)current=new Trial();
        current.play(mc);
    }
}
