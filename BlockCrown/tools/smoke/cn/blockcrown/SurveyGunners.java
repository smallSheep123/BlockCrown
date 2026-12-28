package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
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
/** Only disposable worlds can stage this drill. Once sent, a relief has to
 * walk the remaining distance under normal orders, injury and line checks. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyGunners {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static volatile Trial trial;
    private static CameraType camera;
    private static boolean hidden;
    private static int page,age;
    private static final class Trial {
        final String world=Survey.scratch;
        private volatile boolean prepared,active,exit,done;
        private volatile String photo,error;
        private ListTag bag;
        private int slot,stage,start,initial,cast,homeId,crewId,release,mainCount;
        private Battle battle;
        private Siege wall;
        private SiegeArtillery.Gun gun,home;
        private Soldier original,gate,wing,reserve,paused,runner;
        private Vec3 first,eye,near;
        private final List<Soldier> men=new ArrayList<>();
        private void checkWorld(ServerPlayer p){
            check("gunners".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"outside disposable world");
        }
        void prepare(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.encounter<0&&c.battles==0,"new campaign only");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            c.time=110;c.paused=true;c.troops=new int[]{6,0,0,0};c.gold=1850;c.morale=90;
            c.renown=80;c.cargo[0]=42;c.gear.worn=new int[]{3,3,2,2,0};
            c.career.realm=0;c.career.rank=6;
            var seat=c.sites.get(1);seat.wall=100;seat.lord=Dominion.HOLDER;
            seat.work=3;seat.watch=new int[]{6,6,4,0};
            c.command("siegeTrain",SiegeTrain.MAGAZINE,3);
            check(c.domain.siegeTrain.fortified(1),"no stores");
            var foe=Dominion.lord(c,4);foe.count=22;foe.camp=1;foe.x=c.x;foe.y=c.y;
            c.command("relieve",1,0);
            check(c.defence()==1,"relief");
            Net.sendView(p,c,0);prepared=true;
        }
        private void face(ServerPlayer p,Vec3 from,Vec3 to){
            Vec3 r=to.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-r.x,r.z)),
                    (float)-Math.toDegrees(Math.atan2(r.y,r.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void bolt(LivingEntity shooter,Soldier man){
            var arrow=new Arrow(wall.level,shooter);
            var hit=man.position().add(0,1.19,0);var dir=hit.subtract(shooter.getEyePosition()).normalize();
            arrow.setPos(hit.subtract(dir.scale(1.18)));
            arrow.setDeltaMovement(dir.scale(1.54));arrow.setBaseDamage(80);
            arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
            check(wall.level.addFreshEntity(arrow),"arrow removed");
        }
        private void park(Soldier s,Vec3 point){
            check(s!=runner&&s!=paused,"moved a selected replacement");
            battle.disengage(s);s.hand.stop();s.stopUsingItem();s.setNoAi(true);
            battle.reposition(s,point,0);
        }
        private Vec3 place(int dx,int dz){
            var c=gun.rig;
            return wall.ground.required(c.getBlockX()+dx,c.getBlockZ()+dz);
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"missing battle");
            SurveyPostern.observe(battle);
            wall=(Siege)member(battle,"siege");
            for(var g:wall.artillery.guns)if(g.own())home=g;else gun=g;
            check(wall.defending&&gun!=null&&home!=null&&gun.crew!=null&&home.crew!=null,"incomplete battery");
            original=gun.crew;initial=gun.ammo.left();cast=home.ammo.left();
            mainCount=wall.artillery.men.size();
            int gates=0,opposite=0;
            for(var s:wall.artillery.men){
                if(s==original||s==home.crew)continue;
                s.setNoAi(true);s.getNavigation().stop();
                if(s.friendly()){
                    if(s.parapet&&s.role==2){
                        if(Math.abs(s.getX()-wall.x-.5)<4){gate=s;gates++;}
                        else if((s.getX()-wall.x-.5)*(home.rig.getX()-wall.x-.5)<0)opposite++;
                        else wing=s;
                    }
                }else if(!s.captain()&&!s.auxiliary&&s.role<2&&!wall.ladders.detailed(s))men.add(s);
            }
            check(gate!=null&&wing!=null&&gate!=wing&&men.size()>=6,
                "missing ranks gate="+gate+" wing="+wing+" attackers="+men.size());
            // Inspect live deployment before moving any garrison member.
            check(gates==2&&opposite==1&&wing.station!=null&&wing.distanceToSqr(wing.station)<1&&
                BatteryOrder.candidate(false,true,wing.role,false,wing.distanceToSqr(home.rig),
                    wing.getY()-home.rig.getY()),"lost lookout "+gates+"/"+opposite+" post="+wing.station+
                    " station="+home.rig.position());
            trace("GUNNERS_WALL gates="+gates+" opposite="+opposite+" station="+home.rig.position()+
                " wing="+wing.position());
            reserve=men.get(0);
            int side=gun.rig.getX()>wall.x?1:-1;
            near=place(7*side,0);
            park(reserve,near);
            for(int i=1;i<=5;i++)park(men.get(i),place((11+2*(i%3))*side,4+(i/3)*2));
            eye=place(5*side,-8);
            face(p,eye,gun.rig.position().add(2*side,1,0));
            check(p.distanceToSqr(gun.rig)>30,"too close");
            trace("GUNNERS_FIELD n="+mainCount+" t="+wall.age+" crew="+original.getId()+
                " reserve="+near+" station="+gun.rig.position()+" wing="+wing.position());
            start=wall.age;active=true;
        }
        private void pass(){stage++;start=wall.age;}
        private void walk(ServerPlayer p){
            var relief=gun.relief;
            int t=wall.age-start;
            check(field(p)==battle&&wall.age<(stage==10?750:580)&&!wall.opened,"stalled "+relief.inquiries+"/"+relief.sent+
                "/"+relief.aborted+"/"+relief.arrivals+" crew="+gun.crew+" runner="+relief.runner+" hp="+p.getHealth());
            check(mainCount==wall.artillery.men.size(),"added a combatant");
            if(stage>=2&&stage<10){
                check(home.crew==null&&home.relief.runner==null&&home.relief.sent==0&&home.ammo.left()==cast,
                    "stripped the gate or ignored an order");
                if(stage<6)check(gun.crew==null&&gun.rig.tender()==0&&gun.ammo.left()==initial,"remote operation");
            }
            switch(stage){
                case 0->{
                    if(!gun.pulling())return;
                    check(gun.rig.tender()==original.getId()&&home.crew.isAlive(),"no active crew");
                    homeId=home.crew.getId();crewId=original.getId();
                    bolt(original,home.crew);bolt(p,original);
                    pass();
                }
                case 1->{
                    if(t<5)return;
                    check(!original.isAlive()&&gun.crew==null&&home.crew==null&&gun.rig.tender()==0&&
                        home.rig.tender()==0&&gun.ammo.left()==initial&&home.ammo.left()==cast,"bolts missed");
                    SurveyPostern.steady();
                    gate.setNoAi(false);wing.setNoAi(false);
                    battle.order(FieldOrders.STOP);
                    check(battle.fieldOrder(wing)==FieldOrders.STOP,"watch ignored commander");
                    reserve.setNoAi(false);
                    pass();
                }
                case 2->{
                    if(relief.inquiries==0||home.relief.inquiries==0)return;
                    check(relief.sent==0&&relief.runner==null&&gate.parapet&&wing.parapet,"last fighter was pulled");
                    wing.setNoAi(true);
                    battle.order(0);
                    trace("GUNNERS_WAIT t="+wall.age+" casualties="+crewId+"/"+homeId+
                        " remaining=1 hold=true guard="+gate.getId()+" wing="+wing.getId());
                    // Give the first survivor other men to leave in the line.
                    // None have been selected by the AI at this point.
                    park(reserve,near);reserve.setNoAi(false);
                    for(int i=1;i<=2;i++)men.get(i).setNoAi(false);
                    pass();
                }
                case 3->{
                    var s=relief.runner;
                    if(s==null)return;
                    check(s.isAlive()&&s.distanceToSqr(gun.rig)>10&&men.contains(s),"unexpected first file "+s);
                    paused=s;
                    check(s.hurt(s.damageSources().generic(),1.5f)&&s.isAlive(),"failed to wound");
                    pass();
                }
                case 4->{
                    if(t<2)return;
                    check(relief.runner==null&&relief.aborted==1&&relief.arrivals==0&&paused.hurtTime>0,
                        "interruption not respected");
                    paused.setNoAi(true);paused.getNavigation().stop();
                    for(int i=3;i<=5;i++)men.get(i).setNoAi(false);
                    trace("GUNNERS_BREAK t="+wall.age+" wounded="+paused.getId()+" at="+paused.position()+
                        " left="+gun.ammo.left());
                    pass();
                }
                case 5->{
                    if(relief.runner==null)return;
                    runner=relief.runner;first=runner.position();
                    trace("GUNNERS_RUN t="+wall.age+" id="+runner.getId()+" at="+first+" to="+member(relief,"point"));
                    check(runner.isAlive()&&men.contains(runner)&&!runner.captain()&&!wall.ladders.detailed(runner)&&
                        !wall.detail.reserved(runner)&&!wall.battle.signalled(runner),"stole assigned fighter");
                    face(p,eye,gun.rig.position().lerp(first,.43).add(0,1,0));
                    pass();
                }
                case 6->{
                    if(t%20==0)trace("GUNNERS_STEP t="+t+" at="+runner.position()+" done="+
                        runner.getNavigation().isDone()+" gap="+runner.distanceTo(gun.rig)+" alive="+awake()+
                        " direct="+relief.nudges+" ground="+runner.onGround()+" blocked="+runner.horizontalCollision);
                    if(!walkingPhoto&&runner.distanceToSqr(gun.rig)<55){
                        walkingPhoto=true;photo="gunners-walk";
                    }
                    if(gun.crew==null){
                        check(relief.runner==runner&&gun.rig.tender()==0&&gun.ammo.left()==initial,
                            "lost runner "+t+"/"+runner.position()+" deadline="+member(relief,"deadline")+
                            " progress="+member(relief,"progress")+" wall="+wall.age+" hp="+runner.getHealth()+
                            " direct="+relief.nudges+" ground="+runner.onGround()+" blocked="+runner.horizontalCollision);
                        return;
                    }
                    check(gun.crew==runner&&gun.attended()&&runner.distanceToSqr(first)>3.8&&relief.arrivals==1,
                        "missing physical relief "+first+" -> "+runner.position());
                    trace("GUNNERS_ARRIVED t="+wall.age+" id="+runner.getId()+" start="+first+" end="+runner.position()+
                        " walked="+first.distanceTo(runner.position())+" ticks="+t+" calls="+relief.inquiries+
                        " direct="+relief.nudges);
                    face(p,eye,gun.rig.position().add(.8,1,0));
                    pass();
                }
                case 7->{
                    if(runner.gesture()!=Motion.LANYARD)return;
                    check(gun.rig.tender()==runner.getId()&&gun.ammo.left()==initial,"missing cord");
                    pass();
                }
                case 8->{
                    if(t==5)photo="gunners-relief";
                    if(wall.artillery.volleys==0)return;
                    check(gun.rig.stones()==initial-1&&gun.ammo.left()==initial-1&&runner.gesture()==Motion.WINDLASS,
                        "no live fire");
                    release=wall.age;pass();
                }
                case 9->{
                    if(t<40||wall.artillery.gateHits<1)return;
                    check(wall.hits()<wall.max&&wall.artillery.volleys==1&&gun.ammo.left()==initial-1&&
                        relief.arrivals==1&&home.relief.inquiries>=3,"not a real shot");
                    trace("GUNNERS_VOLLEY fired="+release+" gate="+wall.hits()+" stones="+gun.ammo.left()+
                        " emptyWall="+home.relief.inquiries+" active="+mainCount);
                    // Separate the controlled casualty drill from a real
                    // deployment. All survivors receive their normal AI.
                    for(var s:wall.artillery.men)if(s.isAlive())s.setNoAi(false);
                    var deck=new Vec3(wall.x+.5,wall.y+Citadel.WALK,wall.z-4.68);
                    face(p,deck,wall.cart!=null?wall.cart.position().add(0,1,0):gun.rig.position());
                    trace("GUNNERS_RANKS t="+wall.age+" active="+awake()+" roster="+mainCount);
                    check(awake()>=32&&awake()==wall.artillery.men.stream().filter(Soldier::isAlive).count(),
                        "not a full deployment");
                    SurveyPostern.allActive();pass();
                }
                case 10->{
                    if(t==67||t==97){
                        // The sightline to the ram clears the front beam from
                        // the outer course. Both stations are normal player footing.
                        var here=new Vec3(wall.x+.5,wall.y+Citadel.WALK,wall.z-(t==67?7.38:4.68));
                        face(p,here,wall.cart!=null?wall.cart.position().add(0,1,0):gun.rig.position());
                    }
                    if(t==84)photo="gunners-lines";
                    if(t<160)return;
                    trace("GUNNERS_RANKS elapsed="+t+" remaining="+awake()+" gate="+wall.hits()+
                        " shots="+wall.artillery.volleys+" relief="+home.relief.arrivals+"/"+relief.arrivals);
                    SurveyPostern.returning();active=false;exit=true;
                }
            }
        }
        private boolean walkingPhoto;
        private long awake(){
            return wall.artillery.men.stream().filter(s->s.isAlive()&&!s.isNoAi()).count();
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==1&&c.encounter<0&&p.getInventory().selected==slot&&
                p.getInventory().save(new ListTag()).equals(bag),"settlement or inventory");
            check(gun.relief.runner==null&&home.relief.runner==null&&gun.rig.tender()==0&&home.rig.tender()==0&&
                wall.artillery.missiles.active()==0,"unfinished order");
            for(var e:wall.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
                e.getTags().contains(Battle.MOUNT)),"remaining entity "+e);
            done=true;
        }
        void fail(Throwable ex){if(error==null)error="stage="+stage+" t="+(wall==null?-1:wall.age)+" "+ex;active=false;}
        void drive(Minecraft mc,Consumer<ServerPlayer> run){
            SurveyTowns.drive(mc,p->{try{run.accept(p);}catch(RuntimeException|AssertionError ex){fail(ex);}});
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=trial;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.walk(p);}catch(AssertionError|RuntimeException ex){r.fail(ex);}
    }
    private static void next(){page++;age=0;}
    private static void restore(Minecraft mc){mc.options.setCameraType(camera);mc.options.hideGui=hidden;trial=null;}
    static void tick(Minecraft mc){
        if(trial==null||!trial.world.equals(Survey.scratch)){
            trial=new Trial();camera=mc.options.getCameraType();hidden=mc.options.hideGui;page=age=0;
        }
        var r=trial;
        if(++age>(page==3?1580:420))r.fail(new AssertionError("page "+page));
        if(r.error!=null){trace("GUNNERS_ERROR "+r.error);SurveyPostern.endSample("GUNNERS");trace("GUNNERS_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(page){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){r.drive(mc,r::prepare);next();}}
                case 1->{if(age>=16&&r.prepared){SurveyPostern.beginSample();Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();r.drive(mc,r::arrange);next();
                }}
                case 3->{
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==7&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){r.drive(mc,r::finish);next();}
                }
                case 5->{if(r.done){
                    SurveyPostern.endSample("GUNNERS");
                    trace("GUNNERS_END casualties=true reserve=true interrupted=true crew=true hit=true inventory=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}
