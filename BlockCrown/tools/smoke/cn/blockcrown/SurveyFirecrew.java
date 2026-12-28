package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;
/** Two actual pot impacts at different elevations. The only injured units
 * at setup are the two original operators. No replacement, ignition, death,
 * ammunition result, fire progress or field result is assigned here. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyFirecrew {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static volatile Trial trial;
    private static CameraType camera;
    private static boolean hidden;
    private static int page,age;
    private static final class Trial {
        final String world=Survey.scratch;
        private volatile boolean prepared,active,exit,done;
        private volatile String photo,error;
        private volatile int range;
        private String warning;
        private ListTag bag;
        private volatile boolean shift,press;
        private int slot,stage,start,launched,cast,action,armed,landed;
        private Battle battle;
        private Siege wall;
        private SiegeArtillery.Gun gun,home;
        private Soldier original,defender,thrower,wing,spare,close;
        private Vec3 post;
        private SiegeProjectiles.Aim returnShot;
        private final List<Soldier> men=new ArrayList<>(),guard=new ArrayList<>();
        private Check lower,upper;
        private void checkWorld(ServerPlayer p){
            check("firecrew".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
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
        Vec3 at(int dx,int dz){
            return wall.ground.required(gun.rig.getBlockX()+dx,gun.rig.getBlockZ()+dz);
        }
        final class Check {
            final SiegeArtillery.Gun g;
            final Soldier lost;
            final int stock;
            int hot=-1,picked=-1,reached=-1,craft=-1,extinct=-1;
            Soldier rescuer;
            Vec3 begin,last;
            Check(SiegeArtillery.Gun g){
                this.g=g;lost=g.crew;stock=g.ammo.left();
                lost.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
                lost.setHealth(1);
            }
            String side(){return g.outside?"road":"wall";}
            String summary(){
                var r=g.relief;
                return side()+" hot="+hot+" sent="+picked+" at="+reached+" work="+craft+" out="+extinct+
                    " body="+g.hp+" stock="+g.ammo.left()+" calls="+r.inquiries+"/"+r.sent+"/"+r.arrivals+
                    " blocked="+r.fireStops+" abort="+r.aborted+" old="+lost.getHealth()+
                    " runner="+(rescuer==null?"none":rescuer.getId()+"/"+rescuer.position());
            }
            void observe(){
                int now=wall.age;
                var oil=wall.artillery.missiles.oil;
                var r=g.relief;
                boolean fire=wall.fires.stalled(g.rig);
                if(hot<0){
                    if(!fire)return;
                    hot=now;
                    check(!lost.isAlive()&&g.hp==50&&g.crew==null&&g.rig.tender()==0,"gunner survived "+summary());
                    trace("FIRECREW_HIT "+summary());
                }
                if(!fire){
                    if(extinct<0){
                        check(craft>=0&&now-craft==Entrenchment.DOUSE&&g.crew==rescuer&&g.attended()&&
                            g.hp>30&&g.hp<50&&r.arrivals==1&&stock==g.ammo.left(),"natural burnout "+summary());
                        extinct=now;trace("FIRECREW_SAVED "+summary());
                    }
                    return;
                }
                check(g.ammo.left()==stock&&!g.pulling()&&g.rig.tender()==0,"shot under fire "+summary());
                if(r.runner!=null&&rescuer==null){
                    rescuer=r.runner;begin=last=rescuer.position();picked=now;
                    check((g.outside?men.contains(rescuer):rescuer==wing)&&rescuer.isAlive()&&
                        rescuer.distanceToSqr(g.rig)>9&&rescuer.parapet!=g.outside&&r.clearSight(rescuer),"wrong runner "+summary());
                    trace("FIRECREW_RUN "+summary()+" start="+begin);
                }
                if(rescuer!=null){
                    var foot=rescuer.position();
                    check(rescuer.isAlive()&&foot.distanceToSqr(last)<2.2&&
                        !oil.across(g.outside,last,foot),"walked through fire "+summary());
                    last=foot;
                    if(g.crew==rescuer&&reached<0){
                        reached=now;
                        check(now>picked+3&&begin.distanceToSqr(foot)>2.15&&g.attended()&&r.clearSight(rescuer),
                            "remote handoff "+summary());
                    }
                    if(wall.fires.working(rescuer)){
                        check(reached>=0&&rescuer.gesture()==Motion.CRAFT&&g.attended(),"working off post "+summary());
                        if(craft<0){craft=now;trace("FIRECREW_DOUSE "+summary());}
                    }
                }
            }
        }
        boolean target(SiegeProjectiles.Aim shot,SiegeArtillery.Gun g){
            if(shot==null||shot.blocked())return false;
            var hit=shot.contact();
            return (hit.rig()==g.rig||hit.actor()==g.crew&&SiegeProjectiles.near(g.rig,hit.outside(),1.05))&&
                hit.outside().distanceToSqr(g.crew.getBoundingBox().getCenter())<8;
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"battle");
            SurveyPostern.observe(battle);
            wall=(Siege)member(battle,"siege");
            for(var g:wall.artillery.guns)if(g.own())home=g;else gun=g;
            check(wall.defending&&gun!=null&&home!=null&&gun.crew!=null&&home.crew!=null,"battery");
            original=gun.crew;defender=home.crew;
            for(var s:wall.artillery.men){
                if(s==original||s==defender)continue;
                s.setNoAi(true);s.getNavigation().stop();battle.disengage(s);
                if(s.friendly()){
                    if(s.parapet&&s.role==2){
                        guard.add(s);
                        if(home.relief.near(s))wing=s;
                    }
                }else if(!s.captain()&&!s.auxiliary&&s.role<2&&!wall.ladders.detailed(s))men.add(s);
            }
            check(guard.size()>=4&&wing!=null&&battle.commands(wing)&&men.size()>=5,"reserves");
            // Keep the real positions of the wall archers, the gate guards and both guns.
            close=men.get(0);spare=men.get(1);thrower=men.get(4);
            battle.reposition(close,at(5,0),0);battle.reposition(spare,at(-6,0),0);
            battle.reposition(men.get(2),at(18,2),0);battle.reposition(men.get(3),at(21,5),0);
            post=thrower.position();
            int x=home.rig.getBlockX(),z=home.rig.getBlockZ();
            for(int d=7;d<=11&&returnShot==null;d++){
                var point=wall.route.deck(x+d,z);
                if(point==null)continue;
                battle.reposition(thrower,point,90);
                var line=wall.artillery.missiles.aim(thrower,null,home.rig.position().add(.5,1.1,0));
                if(target(line,home))returnShot=line;
            }
            check(returnShot!=null&&wall.artillery.enemyPots.left()>0,"no protected high walk");
            lower=new Check(gun);upper=new Check(home);
            face(p,at(10,-4),gun.rig.position().add(.5,1.37,0));
            cast=wall.artillery.pots.left();action=wall.artillery.enemyPots.left();
            armed=wall.artillery.men.size();start=wall.age;
            trace("FIRECREW_SETUP upper="+home.rig.position()+" bow="+wing.position()+" throw="+thrower.position()+
                " lower="+gun.rig.position()+" eye="+p.position()+" men="+armed);
            shift=active=true;
        }
        void walk(ServerPlayer p){
            var a=wall.artillery;
            int t=wall.age-start;
            check(battle==field(p)&&!wall.opened&&armed==a.men.size()&&t<340,"stalled "+lower.summary()+" "+upper.summary());
            if(t%25==0)trace("FIRECREW_TICK t="+t+" "+lower.summary()+" "+upper.summary());
            if(stage==0){
                if(t<16)return;
                check(t<32,"crouch");
                if(!p.isShiftKeyDown())return;
                var aim=a.missiles.aimed(null);
                check(target(aim,gun),"pot line "+aim);
                press=true;stage=1;return;
            }
            if(stage==1){
                check(t<45,"player throw");
                if(a.thrown==0)return;
                shift=false;SurveyPostern.steady();
                check(cast-a.pots.left()==1&&a.enemyPots.use(wall.age),"stocks");
                var shot=a.missiles.sweep(thrower,null,returnShot.arc());
                check(target(shot,home)&&a.missiles.launch(shot,thrower,null),"enemy flight");
                launched=wall.age;stage=2;
            }
            lower.observe();upper.observe();
            if(stage==2){
                check(wall.age-launched<27,"impact "+lower.summary()+" "+upper.summary());
                if(lower.hot<0||upper.hot<0)return;
                range=(int)Math.ceil(p.distanceTo(home.rig));
                check(range>10,"not a distant warning");
                // The thrower is a fixture. Neither reserve is moved from now on.
                battle.reposition(thrower,post,0);
                face(p,at(1,-10),gun.rig.position().add(0,1.07,0));
                guard.forEach(s->s.setNoAi(false));
                for(int i=0;i<4;i++)men.get(i).setNoAi(false);
                landed=wall.age;stage=3;
            }
            if(stage==3){
                int dt=wall.age-landed;
                if(dt==6)photo="firecrew-hit";
                if(dt==27)photo="firecrew-run";
                if(dt==42)photo="firecrew-sand";
                if(dt==63){
                    var look=wall.route.deck(home.rig.getBlockX()-8,home.rig.getBlockZ());
                    if(look!=null)face(p,look,home.rig.position().add(0,1.05,0));
                }
                if(dt==78)photo="firecrew-wall";
                if(lower.extinct<0||upper.extinct<0)return;
                check(wall.fires.extinguished==2&&wall.fires.ignited==2&&wall.fires.ruined==0&&
                    gun.relief.fireStops>0&&gun.relief.arrivals==1&&home.relief.arrivals==1,"not both "+lower.summary()+" "+upper.summary());
                stage=4;
            }
            if(stage==4){
                if(gun.ammo.left()==lower.stock)return;
                check(gun.ammo.left()==lower.stock-1&&a.volleys>=1&&gun.crew==lower.rescuer&&gun.attended()&&
                    a.thrown==1&&a.pots.left()==cast-1&&a.enemyPots.left()==action-1,"reused stores "+lower.summary());
                trace("FIRECREW_READY t="+t+" "+lower.summary()+" "+upper.summary());
                SurveyPostern.returning();active=false;exit=true;
            }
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
    @SubscribeEvent public static void receipt(ClientChatReceivedEvent.System e){
        var r=trial;
        if(r==null||!r.active||!e.isOverlay())return;
        String text=e.getMessage().getString().replace("§c","");
        if(text.startsWith("己方投石车起火")){
            if(r.warning!=null)r.fail(new AssertionError("duplicate warning "+text));
            r.warning=text;trace("FIRECREW_ALERT "+text);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=trial;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.walk(p);}catch(AssertionError|RuntimeException ex){r.fail(ex);}
    }
    private static void next(){page++;age=0;}
    private static void restore(Minecraft mc){mc.options.setCameraType(camera);mc.options.hideGui=hidden;mc.options.keyShift.setDown(false);trial=null;}
    static void tick(Minecraft mc){
        if(trial==null||!trial.world.equals(Survey.scratch)){
            trial=new Trial();camera=mc.options.getCameraType();hidden=mc.options.hideGui;page=age=0;
        }
        var r=trial;
        if(++age>(page==3?1580:420))r.fail(new AssertionError("page "+page));
        if(r.error!=null){trace("FIRECREW_ERROR "+r.error);SurveyPostern.endSample("FIRECREW");trace("FIRECREW_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(page){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){r.drive(mc,r::prepare);next();}}
                case 1->{if(age>=16&&r.prepared){SurveyPostern.beginSample();Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();r.drive(mc,r::arrange);next();
                }}
                case 3->{
                    mc.options.keyShift.setDown(r.shift);
                    if(r.press){r.press=false;SurveyEngines.press(mc);}
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==7&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){r.drive(mc,r::finish);next();}
                }
                case 5->{if(r.done){
                    check(("己方投石车起火，距你 "+r.range+" 格，近车 R 扑救").equals(r.warning),
                        "wrong fire alert "+r.warning+" expected "+r.range);
                    SurveyPostern.endSample("FIRECREW");
                    trace("FIRECREW_END casualties=2 relief=2 sand=2 dryPath=true refired=true inventory=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}
