package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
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

/** Disposable world only. Both R and attack come from their bindings.
 * The script never writes shutter durability, timers or the capture gauge. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyGatehouse {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static volatile Trial trial;
    private static CameraType camera;
    private static boolean hidden,restoreFocus,previousFocus;
    private static int page,age;
    private static final class Trial {
        final String world=Survey.scratch;
        private volatile boolean prepared,active,press,done;
        private volatile int left;
        private boolean repeated;
        private volatile String photo,error;
        private ListTag bag;
        private int slot,stage,start,hp,crest,near,interrupt;
        private Battle battle;
        private Siege wall;
        private SiegeAxes axes;
        private int defender,beforeWatch,beforeLoss,beforeCaptives;
        private int watch(Campaign c){
            int n=0;
            for(var site:c.sites)if(site.faction==defender)n+=site.guards();
            return n;
        }
        private Soldier man,guard,mate,archer;
        private int rallyAt;
        private boolean formed;
        private Vec3 bowPost;
        private BlockPos plank;
        private Vec3 target;
        private void checkWorld(ServerPlayer p){
            check("gatehouse".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"outside disposable world");
        }
        void prepare(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.encounter<0&&c.battles==0,"new campaign only");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            // The final bowman is the last file of the fourth row. No
            // front-rank substitution can conceal a short navigation stop.
            c.troops=new int[]{1,5,2,0};
            c.renown=86;c.gold=1050;c.morale=95;c.time=98;c.paused=true;c.cargo[0]=30;
            c.gear.worn=new int[]{3,3,2,2,0};
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            var seat=c.sites.get(1);seat.watch=new int[]{10,0,0,0};seat.wall=100;seat.work=0;
            defender=seat.faction;
            beforeWatch=watch(c);beforeCaptives=c.company.prisoners;
            beforeLoss=(int)SurveyEngines.member(c.war.nations[defender],"loss");
            c.command("invest",0,0);c.command("storm",0,0);
            check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"storm "+c.message);
            Net.sendView(p,c,0);prepared=true;
        }
        private Vec3 at(int x,int z){return wall.ground.required(wall.x+x,wall.z+z);}
        private void face(ServerPlayer p,int x,int z,Vec3 focus){
            var here=at(x,z);var d=focus.subtract(here.add(0,p.getEyeHeight(),0));
            p.connection.teleport(here.x,here.y,here.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void hold(Soldier s,int x,int z){
            battle.disengage(s);s.hand.stop();s.stopUsingItem();s.setNoAi(true);
            battle.reposition(s,at(x,z),s.friendly()?0:180);
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"no field");
            SurveyPostern.observe(battle);
            wall=(Siege)member(battle,"siege");axes=wall.axes;
            check(!wall.defending&&wall.cart==null&&!wall.opened,"not assault");
            int army=0,garrison=0;
            for(var s:wall.artillery.men){
                if(s.friendly()){
                    hold(s,army++-5,-28);
                    if(s.role==1&&battle.commands(s))man=s;
                    if(s.role==2&&battle.commands(s))archer=s;
                }else{
                    hold(s,(garrison%5-2)*2+(garrison/5),27+3*(garrison/5));
                    garrison++;
                    if(!s.parapet&&s.inside){if(guard==null)guard=s;else if(mate==null)mate=s;}
                }
            }
            check(man!=null&&archer!=null&&archer.file%8==7&&guard!=null&&mate!=null,"cast");
            plank=new BlockPos(wall.x,wall.y+1,wall.z);target=Vec3.atCenterOf(plank);
            check(wall.atDoor(plank),"missing wood");
            hp=wall.hits();
            face(p,4,-3,target.add(4.35,0,0));
            start=wall.age;active=true;
        }
        private boolean nearPost(Soldier s,int seat){
            var line=wall.redoubt.layout();
            boolean rail=line!=null&&wall.redoubt.bar.available();
            var post=GateDrill.stand(seat,rail?line.z()-wall.z:0,rail?line.wing():0,rail,false,0);
            return Math.hypot(s.getX()-wall.x-.5-post.across(),s.getZ()-wall.z-.5-post.depth())<2.2;
        }
        private void deployPair(){
            // Pause our swings between the rally point (75%) and the
            // barricade trigger (60%). Use two surviving ground guards.
            if(rallyAt==0){
                rallyAt=wall.age;
                guard.setNoAi(false);mate.setNoAi(false);
            }
            int t=wall.age-rallyAt;
            var centre=wall.tactics.watch(0);var flank=wall.tactics.watch(1);
            check(t<195&&!wall.opened&&guard.isAlive()&&mate.isAlive()&&
                guard.getZ()>wall.z&&mate.getZ()>wall.z,"lost watch "+guard.position()+" / "+mate.position()+
                " seats "+wall.tactics.seat(guard)+"/"+wall.tactics.seat(mate));
            if(centre==null||flank==null||!nearPost(centre,0)||!nearPost(flank,1))return;
            check(centre!=flank&&wall.tactics.watch(2)==null&&
                (centre==guard&&flank==mate||centre==mate&&flank==guard)&&
                centre.distanceToSqr(flank)>2&&centre.distanceToSqr(centre.station)>36&&
                flank.distanceToSqr(flank.station)>36,"stacked or substituted watch");
            trace("GATEHOUSE_PAIR t="+t+" centre="+centre.position()+" flank="+flank.position()+
                " stalls="+wall.tactics.stalled+" gate="+wall.hits());
            formed=true;
            hold(guard,-4,27);hold(mate,-2,27);
        }
        private void pass(){stage++;start=wall.age;}
        private void walk(ServerPlayer p){
            int t=wall.age-start;
            check(t<560,"stall "+wall.status()+" attempts="+axes.attempts+" taps="+axes.hits+" crew="+
                axes.blows+" stopped="+axes.interrupts+" pos="+man.position()+" motion="+man.gesture());
            switch(stage){
                case 0->{
                    if(t==28)SurveyPostern.steady();
                    if(t==34){battle.strikeBlock(plank);battle.chopGate();left=1;press=true;}
                    if(t<50)return;
                    check(axes.attempts==0&&wall.hits()==hp,"shutter through jamb or proximity");
                    face(p,0,-3,target);pass();
                }
                case 1,2,3->{
                    if(t==5)press=true;
                    if(axes.winding()&&interrupt<stage){
                        check(wall.status().contains("劈门中"),"swing HUD "+wall.status());
                        switch(stage){
                            case 1->face(p,0,-3,target.add(3,0,-7));
                            case 2->check(p.hurt(p.damageSources().generic(),1f),"hit filtered");
                            case 3->p.getInventory().selected=1;
                        }
                        interrupt++;
                    }
                    if(t==13&&stage==2)photo="gatehouse-interrupt";
                    if(t<28)return;
                    check(axes.attempts==stage&&axes.stops==stage&&axes.hits==0&&wall.hits()==hp,
                        "committed swing "+axes.attempts+"/"+axes.stops+" hp="+wall.hits());
                    p.getInventory().selected=0;face(p,0,-3,target);pass();
                }
                case 4->{
                    if(t==4)press=true;
                    if(t<25)return;
                    check(axes.hits==1&&wall.hits()==hp-7,"R "+wall.status());
                    var touched=p.pick(3.82,1,false);
                    check(touched instanceof net.minecraft.world.phys.BlockHitResult hit&&hit.getBlockPos().equals(plank),
                        "off timber "+touched);
                    left=-1;stage=41;start=wall.age;
                }
                case 41->{
                    if(t<20)return;
                    check(!axes.winding()&&axes.clicks==0&&axes.attempts==4&&axes.hits==1&&wall.hits()==hp-7,
                        "unfocused attack");
                    left=1;stage=5;start=wall.age;
                }
                case 5->{
                    if(axes.winding()&&!repeated){
                        check(axes.clicks==1,"attack was not observed");
                        battle.chopGate();battle.strikeBlock(plank);repeated=true;
                    }
                    if(t<45)return;
                    check(repeated&&axes.hits==2&&axes.clicks==1&&axes.attempts==5&&wall.hits()==hp-14,
                        "left-button repeat "+axes.hits+"/"+axes.clicks+"/"+axes.attempts);
                    trace("GATEHOUSE_PLANK t="+wall.age+" left=bound R=true obstructed=true interruptions="+
                        axes.stops+" hp="+wall.hits());
                    face(p,-4,-5,target.add(-1,-.3,-1.2));
                    battle.reposition(man,at(-1,-2),0);man.setNoAi(false);
                    pass();
                }
                case 6->{
                    if(!axes.working(man))return;
                    check(man.gesture()==Motion.CHOP,"no observable chop");
                    pass();
                }
                case 7->{
                    if(t==3)photo="gatehouse-swing";
                    if(t<7)return;
                    check(axes.working(man),"man stopped early");
                    battle.order(FieldOrders.STOP);pass();
                }
                case 8->{
                    if(t<33)return;
                    check(!axes.working(man)&&axes.interrupts==1&&axes.blows==0&&wall.hits()==hp-14&&
                        battle.fieldOrder(man)==FieldOrders.STOP,"stale cleave after stop");
                    battle.order(0);pass();
                }
                case 9->{
                    if(axes.blows==0)return;
                    check(axes.blows==1&&wall.hits()<=hp-17&&wall.hits()>=hp-19,"AI overrun");
                    trace("GATEHOUSE_TOOLS t="+wall.age+" man="+man.file+" resumed="+axes.blows+" hp="+wall.hits());
                    battle.reposition(man,at(-4,-8),0);
                    battle.groupOrder();
                    check(battle.receivesOrder(man)&&!battle.receivesOrder(archer),"foot selection");
                    battle.order(FieldOrders.STOP);
                    battle.groupOrder();
                    check(!battle.receivesOrder(man)&&battle.receivesOrder(archer),"bow selection");
                    bowPost=at(2,-13);
                    battle.reposition(archer,bowPost,0);archer.setNoAi(false);
                    battle.order(FieldOrders.STOP);
                    face(p,-3,-5,target.add(1,-.3,-1.2));stage=91;start=wall.age;
                }
                case 91->{
                    if(t<30)return;
                    check(battle.fieldOrder(man)==FieldOrders.STOP&&battle.fieldOrder(archer)==FieldOrders.STOP&&
                        archer.distanceToSqr(bowPost)<1&&archer.getMainHandItem().is(Items.BOW)&&
                        !axes.working(archer)&&axes.blows==1&&!axes.screened(),"archer ignored cease");
                    battle.order(0);pass();
                }
                case 92->{
                    if(t%40==0)trace("GATEHOUSE_ADVANCE t="+t+" file="+archer.file+" pos="+archer.position()+
                        " aimed="+wall.attackPoint(axes.file(archer))+" done="+archer.getNavigation().isDone());
                    check(t<190,"bow stranded "+archer.position()+" order="+battle.fieldOrder(archer)+
                        " screen="+axes.screened()+" sidearm="+archer.archery.sidearm());
                    if(!axes.working(archer))return;
                    check(battle.fieldOrder(man)==FieldOrders.STOP&&battle.fieldOrder(archer)==0&&
                        archer.distanceToSqr(bowPost)>64&&archer.archery.sidearm()&&
                        archer.gesture()==Motion.CHOP,"no bow advance");
                    trace("GATEHOUSE_BLADE t="+wall.age+" bow="+archer.file+" distance="+archer.position().distanceTo(bowPost)+
                        " main="+archer.getMainHandItem()+" footStop=true");
                    pass();
                }
                case 93->{
                    if(t==3)photo="gatehouse-blade";
                    if(axes.blows==1)return;
                    check(axes.blows==2&&battle.fieldOrder(man)==FieldOrders.STOP,"another soldier hit");
                    hold(archer,4,-28);hold(man,-4,-28);face(p,0,-3,target);
                    stage=10;start=wall.age;
                }
                case 10->{
                    if(!formed&&wall.hits()*4<=wall.max*3){deployPair();return;}
                    if(wall.opened){
                        check(formed&&axes.hits>10&&wall.hits()==0&&axes.blows==2,"gate without strikes");
                        pass();
                    }else if(t%17==5)press=true;
                }
                case 11->{
                    if(t<13)return;
                    check(wall.crest.marks>=4&&wall.status().contains("地徽")&&wall.status().contains("我方占领"),
                        "crest "+wall.status()+" marks="+wall.crest.marks);
                    photo="gatehouse-breach";pass();
                }
                case 12->{
                    if(t<10)return;
                    face(p,-2,11,at(1,20).add(0,-.9,0));pass();
                }
                case 13->{
                    if(t<62)return;
                    crest=wall.objective.percent();
                    check(crest>=23&&wall.status().contains("推进"),"no advance "+wall.status());
                    battle.reposition(guard,at(1,15),143);pass();
                }
                case 14->{
                    if(t==14)photo="gatehouse-crest";
                    if(t<29)return;
                    near=wall.objective.percent();
                    check(near<crest&&near>0&&wall.status().contains("争夺"),"not contested "+wall.status());
                    trace("GATEHOUSE_CREST t="+wall.age+" marks="+wall.crest.marks+" pressure="+crest+"->"+near+
                        " "+wall.status()+" hero="+axes.hits+" timber="+axes.checks);
                    hold(guard,1,28);pass();
                }
                case 15->{
                    if(wall.objective.percent()<96)return;
                    SurveyPostern.returning();active=false;
                }
            }
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==1&&c.encounter<0&&p.getInventory().selected==slot&&
                p.getInventory().save(new ListTag()).equals(bag),"settlement or inventory");
            check(stage==15&&wall.objective.taken()&&wall.level.getBlockState(plank).isAir()&&
                wall.crest.marks==0&&!axes.winding()&&!axes.working(man),"shutter or claim not restored");
            int losses=(int)SurveyEngines.member(c.war.nations[defender],"loss")-beforeLoss;
            check(c.sites.get(1).faction!=defender&&watch(c)==beforeWatch&&losses==0&&
                c.company.prisoners==beforeCaptives,"evacuated watch miscount "+watch(c)+"/"+beforeWatch+
                " casualties="+losses+" prisoners="+c.company.prisoners);
            trace("GATEHOUSE_MOVED evacuated=10 lost="+losses+" watch="+beforeWatch+"->"+watch(c));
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
    private static void restoreInput(Minecraft mc){
        if(restoreFocus){mc.setWindowActive(previousFocus);restoreFocus=false;}
    }
    private static void restore(Minecraft mc){restoreInput(mc);mc.options.setCameraType(camera);mc.options.hideGui=hidden;trial=null;}
    static void tick(Minecraft mc){
        restoreInput(mc);
        if(trial==null||!trial.world.equals(Survey.scratch)){
            trial=new Trial();camera=mc.options.getCameraType();hidden=mc.options.hideGui;page=age=0;
        }
        var r=trial;
        if(++age>(page==3?1580:420))r.fail(new AssertionError("page "+page));
        if(r.error!=null){trace("GATEHOUSE_ERROR "+r.error);SurveyPostern.endSample("GATEHOUSE");trace("GATEHOUSE_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(page){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){r.drive(mc,r::prepare);next();}}
                case 1->{if(age>=16&&r.prepared){SurveyPostern.beginSample();Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();r.drive(mc,r::arrange);next();
                }}
                case 3->{
                    if(r.press){r.press=false;SurveyEngines.press(mc);}
                    if(r.left!=0){
                        // Isolated clients run in the background. Emulate the focus
                        // flag for one queued attack only, without touching the OS.
                        previousFocus=mc.isWindowActive();restoreFocus=true;
                        mc.setWindowActive(r.left>0);r.left=0;
                        trace("GATEHOUSE_ATTACK focus="+mc.isWindowActive()+" native="+previousFocus+" key="+mc.options.keyAttack.getKey()+
                            " block="+(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h?h.getBlockPos():"-"));
                        net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
                    }
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(mc.screen instanceof CampaignScreen){r.drive(mc,r::finish);next();}
                }
                case 4->{if(r.done){
                    SurveyPostern.endSample("GATEHOUSE");
                    trace("GATEHOUSE_END R=true left=true interrupt=true resumed=true bow=true crest=true return=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}
