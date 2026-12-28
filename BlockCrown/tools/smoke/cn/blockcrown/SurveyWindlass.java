package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeTrain;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Windlass;
import java.util.ArrayList;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Disposable campaign only. The player uses the same physical R binding
 * as the crews and must stay at the free handle after the shot. Observe
 * the next real release and the delayed hit rather than just the HUD. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyWindlass {
    private static volatile Run current;
    private static CameraType camera;
    private static boolean hidden;
    private static int stage,age,sent;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Run {
        final String world=Survey.scratch;
        final boolean defence;
        volatile boolean ready,active,exit,back;
        volatile int bash;
        volatile int portrait=-1;
        volatile boolean photographed;
        volatile String photo,error;
        Battle battle;
        Siege wall;
        SiegeArtillery guns;
        SiegeArtillery.Gun gun;
        final ArrayList<Soldier> reserve=new ArrayList<>();
        Soldier volunteer;
        Vec3 handle,door;
        int clock,battles,slot,issued,roster,volley,previous,helped,timber;
        boolean occupied,seen,interrupted,prompted;
        ListTag bag;
        Run(boolean defence){this.defence=defence;}
        void fail(Throwable ex){if(error==null)error=(defence?"guard ":"assault ")+clock+" "+ex;active=false;}
        Campaign state(ServerPlayer p){
            check("windlass".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"not the scratch world");
            var c=CampaignData.get(p).state;
            check(c.seed==143748L&&c.encounter<0,"wrong campaign");
            return c;
        }
        void prepare(ServerPlayer p){
            var c=state(p);
            if(!defence){
                check(c.battles==0&&c.time<120,"not new");
                p.getInventory().setItem(5,new ItemStack(Items.IRON_NUGGET,5));
                c.time=63;
            }
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;battles=c.battles;
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            c.troops=new int[]{8,0,0,0};c.renown=80;c.gold=2400;c.cargo[0]=48;
            c.morale=89;c.gear.worn=new int[]{3,3,2,2,0};
            var site=c.sites.get(1);site.wall=100;
            if(!defence){
                c.command("invest",0,0);
                check(c.domain.siege==1,"no siege "+c.message);
                c.command("siegeTrain",SiegeTrain.ENGINE,3);
                for(int i=0;i<550&&!c.paused;i++)c.tick();
                check(c.domain.siegeTrain.has(SiegeTrain.ENGINE),"gun not built");
                site.watch=new int[]{4,0,0,0};
                c.command("storm",0,0);
                check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"no storm");
            }else{
                c.career.realm=0;c.career.rank=6;
                site.lord=Dominion.HOLDER;site.work=0;site.watch=new int[]{6,6,4,0};
                var foe=Dominion.lord(c,4);
                foe.count=22;foe.camp=1;foe.x=c.x;foe.y=c.y;
                c.command("relieve",1,0);
                check(c.defence()==1,"relief");
            }
            Net.sendView(p,c,0);ready=true;
        }
        void face(ServerPlayer p,Vec3 eye,Vec3 aim){
            Vec3 d=aim.subtract(eye.add(0,p.getEyeHeight(),0));
            p.connection.teleport(eye.x,eye.y,eye.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                    (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        Vec3 ground(int dx,int dz){
            return wall.ground.required(gun.rig.getBlockX()+dx,gun.rig.getBlockZ()+dz);
        }
        void vantage(ServerPlayer p,boolean close){
            face(p,close?ground(-3,defence?-9:-6):ground(-5,-10),gun.rig.position().add(0,1.26,0));
        }
        void place(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"not in real battle");
            wall=(Siege)member(battle,"siege");guns=wall.artillery;
            for(var g:guns.guns)if(g.outside)gun=g;
            check(gun!=null&&gun.crew!=null&&gun.own()!=defence&&wall.defending==defence,"missing primary");
            issued=gun.ammo.left();roster=guns.men.size();timber=wall.hits();
            check(timber>141&&timber<=188,"four volleys to breach "+timber);
            for(Soldier s:guns.men)if(s!=gun.crew){
                s.setNoAi(true);s.getNavigation().stop();battle.disengage(s);
                if(!wall.attacking(s))continue;
                if(!s.auxiliary&&!s.captain()&&s.role<2&&!wall.ladders.detailed(s))reserve.add(s);
            }
            check(reserve.size()>=3,"reserve "+reserve.size());
            int i=0;
            for(Soldier s:guns.men)if(s!=gun.crew&&wall.attacking(s)){
                // In defence the ram is 4.5 blocks from the old staging
                // row. Those men correctly count as pushers, not as spares.
                Vec3 where=defence?ground(7+2*(i%6),-3-2*(i/6)):ground(-12+i%7,4+2*(i/7));
                if(defence&&reserve.contains(s))check(Math.abs(where.x-wall.x-.5)>8&&where.z<wall.cartZ()-7,
                    "reserve intrudes on ram "+where);
                battle.reposition(s,where,0);i++;
            }
            volunteer=reserve.get(0);
            handle=ground(-2,0);door=new Vec3(wall.x+.5,wall.y+1.4,wall.z+.35);
            if(defence)vantage(p,true);else face(p,handle,door);
            trace("WINDLASS_BEGIN defence="+defence+" crew="+gun.crew.getId()+" volunteer="+volunteer.getId()+
                " stock="+issued+" handle="+handle+" rig="+gun.rig.position()+" age="+wall.age);
            active=true;
        }
        private void reload(ServerPlayer p,int t,boolean disturb){
            if(t==2){
                // Keep a real first-person view at the free end, slightly
                // behind the pillar so the crossbar and the gunner are visible.
                Vec3 grip=handle;
                if(!disturb){
                    var rear=wall.ground.exact(gun.rig.getBlockX()-2,gun.rig.getBlockZ()-2,true);
                    if(rear!=null&&rear.y==handle.y&&guns.missiles.clear(rear.add(0,p.getEyeHeight(),0),
                        gun.rig.position().add(0,1.21,0)))grip=rear;
                }
                face(p,grip,gun.rig.position().add(0,1.16,0));
            }
            if(t==6){
                check(wall.status().contains("R 搭手"),"no assisted reload "+wall.status()+" angle="+gun.rig.getYRot());
                prompted=true;bash++;
            }
            if(t==12)bash++; // a second packet must not restart or grant the work
            if(t==17){
                check(gun.wind.occupied(p)&&gun.rig.assistant()==p.getId()&&gun.wind.percent()>0&&
                    gun.wind.percent()<100&&wall.status().contains("协力上弦")&&
                    gun.crew.gesture()==Motion.WINDLASS,"no second grip "+wall.status());
                if(disturb){
                    check(p.hurt(p.damageSources().generic(),2)&&p.hurtTime>0,"no hit");
                }else photo="windlass-grip";
            }
            if(!disturb&&t==22)portrait=gun.crew.getId();
            if(t==48){
                check(disturb||photographed,"missing operator portrait");
                check(gun.wind.interrupts==1&&gun.wind.assists==(disturb?0:1)&&gun.rig.assistant()==0&&
                    gun.ammo.remaining(wall.age)==(disturb?112:88)-t,"progress not respected "+gun.ammo.remaining(wall.age));
                if(disturb)interrupted=true;
                trace("WINDLASS_PLAYER interrupted="+disturb+" elapsed="+t+" remaining="+gun.ammo.remaining(wall.age));
                face(p,handle,door);
            }
            if(t==(disturb?112:88))bash++;
        }
        int reserves(){return defence?Math.min(5,reserve.size()):3;}
        private void assist(ServerPlayer p,int t){
            if(t==1){
                vantage(p,true);
                check(p.distanceToSqr(gun.rig)>36,"inside manual priority");
                // Leave three physics ticks for the soldier to regain
                // footing at the crank. In defence the attackers also
                // have two live ladder files and need a surplus for them.
                battle.reposition(volunteer,handle,-90);
                for(int n=0;n<reserves();n++)reserve.get(n).setNoAi(false);
            }
            if(t==4||t==18){
                int spare=0;
                for(int i=0;i<reserves();i++)if(gun.relief.free(reserve.get(i)))spare++;
                trace("WINDLASS_SOCKET t="+t+" guard="+defence+" active="+reserves()+" spare="+spare+
                    " recruit="+gun.wind.occupied(volunteer)+" free="+gun.relief.free(volunteer)+
                    " stable="+volunteer.onGround()+" side="+gun.relief.near(volunteer)+
                    " sight="+gun.relief.clearSight(volunteer)+" contested="+wall.contested(volunteer,guns.men,5.5)+
                    " position="+volunteer.position()+" gun="+gun.rig.getYRot()+" stationed="+wall.ladders.detailed(volunteer));
            }
            if(gun.wind.occupied(volunteer)&&gun.wind.percent()>12){
                occupied=true;
                check(gun.rig.assistant()==volunteer.getId()&&guns.crewing(volunteer)&&guns.operator(volunteer)&&
                    gun.crew!=volunteer&&gun.rig.tender()==gun.crew.getId()&&
                    gun.crew.gesture()==Motion.WINDLASS&&volunteer.gesture()==Motion.WINDLASS,"missing second cord");
                if(!seen&&gun.wind.percent()>=45){seen=true;photo=defence?"windlass-enemy":"windlass-support";}
            }
            if(t==16||t==29)trace("WINDLASS_CREW t="+t+" end="+defence+" assigned="+gun.wind.occupied(volunteer)+
                " available="+gun.relief.free(volunteer)+" pos="+volunteer.position()+" reads="+gun.wind.inquiries+
                " progress="+gun.wind.percent()+" assists="+gun.wind.assists+" interrupted="+gun.wind.interrupts);
            if(t==51){
                check(occupied&&seen&&gun.wind.assists==(defence?1:2)&&gun.rig.assistant()==0&&
                     !guns.crewing(volunteer)&&volunteer.gesture()!=Motion.WINDLASS,"missing AI handover");
                check(gun.ammo.remaining(wall.age)==88-t&&gun.seek==previous+124,"unchanged auto clock "+gun.seek+" vs "+previous);
                helped=wall.age;
                for(int n=0;n<reserves();n++){
                    var s=reserve.get(n);s.setNoAi(true);s.getNavigation().stop();battle.disengage(s);
                }
                vantage(p,false);
            }
            if(t==114)check(gun.pulling(),"missed pre-fire "+gun.seek);
        }
        void observe(ServerPlayer p){
            if(p!=wall.hero)return;
            clock++;
            check(field(p)==battle&&clock<560&&guns.men.size()==roster,
                "stalled "+wall.status()+" shots="+volley+" stock="+gun.ammo.left()+" automatic="+guns.volleys+" hits="+guns.gateHits);
            int remaining=Math.max(0,timber-47*guns.gateHits);
            check(wall.hits()==remaining&&wall.opened==(remaining==0),
                "gate damage "+wall.hits()+"/"+timber+" from "+guns.gateHits+" hits");
            if(clock==24&&!defence)bash++;
            int released=issued-gun.ammo.left();
            int pair=defence?1:3;
            if(released!=volley){
                int stamp=(int)member(gun,"lastShot");
                int gap=stamp-previous;
                check(released==volley+1&&gun.rig.stones()==gun.ammo.left(),"unpaid throw");
                if(volley==pair){
                    check(helped>0&&gap==124,"auto interval "+gap);
                }else if(volley>0){
                    int cooldown=volley==1?112:88;
                    check(gap>=cooldown&&gap<=cooldown+8,"manual interval "+gap);
                }
                previous=stamp;volley=released;
                trace("WINDLASS_SHOT n="+volley+" defend="+defence+" at="+previous+" interval="+gap+
                    " left="+gun.ammo.left()+" player="+guns.launched+" AI="+guns.volleys);
            }
            if(volley==0)return;
            int t=wall.age-previous;
            if(volley<pair)reload(p,t,volley==1);
            else if(volley==pair)assist(p,t);
            else if(t>=51){
                check(volley==pair+1&&guns.volleys==(defence?2:1)&&guns.launched==(defence?0:3),"extra release");
                check(guns.gateHits==volley&&guns.missiles.active()==0&&wall.opened!=defence,
                    "did not strike gate "+guns.gateHits);
                if(!defence)check(prompted&&interrupted,"untested player input");
                trace("WINDLASS_HITS bolts="+volley+" door="+wall.hits()+" helpers="+gun.wind.assists);
                active=false;exit=true;
            }
        }
        void verify(ServerPlayer p){
            var c=state(p);
            check(c.battles==battles+1&&field(p)==null&&guns.missiles.active()==0&&gun.rig.assistant()==0,"settlement");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            for(var e:wall.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
                    e.getTags().contains(Battle.MOUNT)),"leftover "+e);
            back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void observe(TickEvent.PlayerTickEvent event){
        Run r=current;
        if(r==null||!r.active||event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    // Client-only lens, never added to a level. Between render events the
    // actual player's hands and physical position stay on the second crank.
    private static ArmorStand lens;
    private static int warm;
    private static void detach(Minecraft mc){
        if(lens==null)return;
        if(mc.getCameraEntity()==lens)mc.setCameraEntity(mc.player);
        mc.options.hideGui=false;lens=null;
    }
    @SubscribeEvent public static void portrait(TickEvent.RenderTickEvent event){
        var r=current;
        if(r==null||r.portrait<0)return;
        var mc=Minecraft.getInstance();
        try{
            if(event.phase==TickEvent.Phase.START){
                if(!live(mc)||mc.getCameraEntity()!=mc.player||
                    !(mc.level.getEntity(r.portrait) instanceof Soldier operator)||operator.gesture()!=Motion.WINDLASS)return;
                var at=operator.getPosition(event.renderTickTime);
                lens=new ArmorStand(mc.level,at.x,at.y,at.z);
                lens.moveTo(at.x-1.19,at.y+1.51-lens.getEyeHeight(),at.z-.61,-61,1);
                lens.yRotO=lens.yBodyRot=lens.yBodyRotO=lens.yHeadRot=lens.yHeadRotO=-61;
                lens.xRotO=1;lens.xo=lens.getX();lens.yo=lens.getY();lens.zo=lens.getZ();
                mc.options.hideGui=true;mc.setCameraEntity(lens);
            }else if(lens!=null&&++warm>=4){
                capture("windlass-close");
                trace("WINDLASS_CLOSE client="+r.portrait+" reload=true");
                r.photographed=true;r.portrait=-1;warm=0;
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
        finally{if(event.phase==TickEvent.Phase.END||r.error!=null)detach(mc);}
    }
    private static void drive(Minecraft mc,Run r,Consumer<ServerPlayer> fn){
        SurveyTowns.drive(mc,p->{try{fn.accept(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}});
    }
    private static void next(){stage++;age=0;}
    private static void start(boolean defending){stage=age=sent=0;current=new Run(defending);}
    private static void restore(Minecraft mc){
        detach(mc);warm=0;
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            start(false);camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Run r=current;
        if(++age>(stage==3?900:360))r.fail(new AssertionError("timeout stage="+stage));
        if(r.error!=null){
            trace("WINDLASS_ERROR "+r.error);trace("WINDLASS_END errors=1");
            restore(mc);mc.stop();return;
        }
        try{
            switch(stage){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=18&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();drive(mc,r,r::place);next();
                }}
                case 3->{
                    if(age%20==0)mc.getToasts().clear();
                    if(sent<r.bash){SurveyEngines.press(mc);sent++;}
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==9&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::verify);next();}
                }
                case 5->{if(r.back){
                    if(!r.defence){
                        check(mc.getCameraEntity()==mc.player&&lens==null,"operator camera not released");
                        start(true);
                    }
                    else{
                        trace("WINDLASS_END R=true hurt=true pair=true AI=true hits=true restored=true errors=0");
                        restore(mc);Survey.complete(mc);
                    }
                }}
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}
