package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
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
import java.util.ArrayList;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** A live assault and a live relief on a scratch map. Hold non-participants
 * clear of each lane. Only the actual AI recruits, relieves, navigates and
 * targets. Gate damage goes through the R binding. Never write progress. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyBreach {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int scene,age,sent;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        final boolean defending;
        Trial(boolean guard){defending=guard;}
        volatile String photo,error;
        volatile boolean live,exit,prepared,back;
        volatile int taps;
        private final ArrayList<Soldier> runners=new ArrayList<>();
        private ListTag bag;
        private int slot,round,t,openAt=-1,formed=-1,changed=-1,west=-1,east=-1;
        private int alarm=-1,focused=-1;
        private Battle battle;
        private Siege wall;
        private SiegeTactics drill;
        private SiegeRedoubt works;
        private Soldier relieved,target,thrower,ordinary,bow;
        private float original;
        private Entrenchment.Line line;
        void fail(Throwable e){if(error==null)error=(defending?"hold ":"storm ")+"t="+t+" "+e;live=false;}
        void safe(ServerPlayer p){
            check("breach".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"outside survey");
        }
        void prepare(ServerPlayer p){
            safe(p);var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.battles==(defending?1:0)&&c.encounter<0,"expected fresh scratch world");
            round=c.battles;slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            c.renown=80;c.gold=1000;c.cargo[0]=50;c.morale=88;c.paused=true;
            c.gear.worn=new int[]{3,3,2,2,0};c.troops=defending?new int[]{3,3,6,0}:new int[]{3,9,0,0};
            var castle=Realm.PLACES[1];
            c.setFoot(castle.bx(),castle.bz(),true);
            var seat=c.sites.get(1);seat.wall=100;seat.work=0;
            seat.watch=defending?new int[]{5,4,0,0}:new int[]{4,10,0,0};
            if(defending){
                c.career.realm=0;c.career.rank=6;seat.lord=Dominion.HOLDER;
                var foe=Dominion.lord(c,4);
                // A nine-person party carries firepots, but no ladders or
                // artillery that could borrow our two test targets.
                foe.count=9;foe.camp=1;foe.x=c.x;foe.y=c.y;
                c.command("relieve",1,0);check(c.defence()==1,"relief");
            }else{
                c.command("invest",0,0);
                c.command("storm",0,0);
                check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"no attack "+c.message);
            }
            Net.sendView(p,c,0);prepared=true;
        }
        Vec3 at(int dx,int dz){return wall.ground.required(wall.x+dx,wall.z+dz);}
        void face(ServerPlayer p,Vec3 from,Vec3 to){
            var d=to.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                    (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        void shutter(ServerPlayer p){
            face(p,at(0,-3),new Vec3(wall.x+.5,wall.y+1.5,wall.z+.5));
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"missing battle");
            wall=(Siege)member(battle,"siege");
            check(wall!=null&&wall.defending==defending,"wrong seat");
            works=wall.redoubt;line=works.layout();drill=wall.tactics;
            check(line!=null,"no clear gate street");
            int away=0,inside=0;
            for(var s:wall.artillery.men){
                s.getNavigation().stop();s.setNoAi(true);
                if(wall.attacking(s)){
                    if(!defending)runners.add(s);
                    else if(!s.captain()&&s.role<2&&!wall.artillery.operator(s)&&!wall.ladders.carrier(s)){
                        if(thrower==null)thrower=s;
                        else if(ordinary==null)ordinary=s;
                    }
                    int i=away++;
                    battle.reposition(s,at(i%7-3,-37-i/7*2),0);
                }else if(!defending&&s.inside&&!s.parapet&&s.role<2){
                    int i=inside++;
                    battle.reposition(s,at((i%5-2)*2,17+i/5*2),180);
                    s.setNoAi(false);
                }else{
                    if(defending&&bow==null&&s.archery!=null&&!s.parapet)bow=s;
                    if(defending&&target==null&&s.role==0&&!s.captain())target=s;
                    battle.reposition(s,at(s.file%7-3,24+s.file/7*2),180);
                }
            }
            if(defending)range(p);
            else{
                check(runners.size()>=8&&inside>=6,"short files");
                shutter(p);
            }
            trace("BREACH_SETUP defence="+defending+" line="+line+" inside="+inside+" outside="+away+" gate="+wall.hits());
            live=true;
        }
        void stand(ServerPlayer p){
            Soldier a=drill.watch(1),b=drill.watch(2),reserve=drill.watch(0);
            if(t%60==0)trace("BREACH_POSTS t="+t+" gate="+wall.hits()+" rail="+works.bar.up()+
                    " A="+(a==null?"-":a.position()+"/"+a.isBlocking())+" B="+(b==null?"-":b.position()+"/"+b.isBlocking())+
                    " R="+(reserve==null?"-":reserve.position())+" swaps="+drill.reliefs+" stalls="+drill.stalled);
            if(formed<0){
                if(!works.bar.up()||a==null||b==null||reserve==null)return;
                int w=line.wing()+1,z=line.z()-wall.z+2;
                if(a.distanceToSqr(at(-w,z))>5||b.distanceToSqr(at(w,z))>5||reserve.distanceToSqr(at(0,14))>18)return;
                if(!a.isBlocking()&&!b.isBlocking())return;
                check(a.getX()<line.x()&&b.getX()>line.x()+1&&a!=reserve&&b!=reserve,"overlap");
                trace("BREACH_STAND t="+t+" west="+a.position()+" east="+b.position()+" centre="+reserve.position()+
                        " shields="+a.isBlocking()+"/"+b.isBlocking());
                formed=t;
                face(p,at(0,22),new Vec3(line.x()+.5,line.y()+.87,line.z()+2.5));
                return;
            }
            if(t-formed==8)photo="breach-stand";
            if(t-formed==15){
                check(a!=null,"empty gap before withdrawal");
                relieved=a;
                a.setNoAi(true);a.getNavigation().stop();
                battle.reposition(a,at(2,27),180);
                face(p,at(0,-10),at(0,-1).add(0,1,0));
            }
            if(relieved==null||a==null||a==relieved||drill.seat(relieved)>=0)return;
            if(a.distanceToSqr(at(-line.wing()-1,line.z()-wall.z+2))>5)return;
            check(drill.reliefs>0,"no replacement");
            trace("BREACH_REPLACE t="+t+" old="+relieved.getId()+" new="+a.getId()+" pos="+a.position());
            changed=t;
            // Eliminate melee distractions. Nobody in the attacking wave is
            // placed past the gate or moved manually after the signal.
            int i=0;
            for(var s:wall.artillery.men)if(!wall.attacking(s)){
                s.setNoAi(true);s.getNavigation().stop();
                battle.reposition(s,at(i%7-3,24+i/7*2),180);i++;
            }
            shutter(p);
        }
        void attack(ServerPlayer p){
            if(!wall.opened){
                if(changed<0&&wall.hits()*2<=wall.max){
                    if(raisedAt<0){raisedAt=t;face(p,at(0,-10),at(0,-1).add(0,1,0));}
                    stand(p);
                    check(t-raisedAt<295,"guards did not form and relieve");
                }else if(t%16==12)taps++;
                check(t<680,"gate remained shut");
                return;
            }
            if(openAt<0){
                check(works.bar.up()&&changed>=0,"no completed guard rotation");
                openAt=t;
                int i=0;
                for(var s:runners){
                    battle.reposition(s,at(i%5-2,-2-2*(i/5)),0);
                    s.setNoAi(false);i++;
                }
                face(p,at(0,line.z()-wall.z+5),new Vec3(line.x()+.5,line.y()+1,line.z()-.5));
                return;
            }
            int elapsed=t-openAt;
            for(var s:runners){
                if(drill.seat(s)<0||s.getZ()<=line.z()+.69||s.getZ()>line.z()+2.35)continue;
                double side=s.getX()-line.x()-.5;
                if(side>line.wing()+.15&&east<0)east=s.getId();
                if(side<-line.wing()-.15&&west<0)west=s.getId();
            }
            if(elapsed%32==0)trace("BREACH_WAVE t="+t+" west="+west+" east="+east+
                    " bar="+works.bar.health()+" left="+pos(drill.lead(0))+" right="+pos(drill.lead(1)));
            check(works.bar.up()&&elapsed<165,"no actual wing passage west="+west+" east="+east);
            if(west<0||east<0)return;
            if(shot<0){
                check(west!=east,"one file crossed twice");
                trace("BREACH_WINGS t="+t+" west="+west+" east="+east+" hp="+works.bar.health());
                photo="breach-wings";shot=t;
                return;
            }
            if(t-shot==5){
                battle.order(3);
                for(var s:runners)check(battle.fieldOrder(s)==3&&drill.seat(s)==-1,"hold did not release role");
            }
            if(t-shot>=20){
                for(var s:runners)check(drill.seat(s)==-1,"hold was overridden");
                live=false;exit=true;
            }
        }
        private int raisedAt=-1,shot=-1;
        private Vec3 pos(Soldier s){return s==null?null:s.position();}
        void range(ServerPlayer p){
            check(bow!=null&&target!=null&&thrower!=null&&ordinary!=null,"missing bow or opponent");
            Vec3 cast=at(6,-19);
            battle.reposition(thrower,cast,0);battle.reposition(target,at(6,-13),180);
            battle.reposition(bow,at(6,-29),0);battle.reposition(ordinary,at(10,-25),180);
            target.inside=false;bow.inside=false;
            thrower.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            thrower.setNoAi(false);original=thrower.getHealth();
            check(thrower.hasLineOfSight(target)&&bow.hasLineOfSight(ordinary)&&bow.hasLineOfSight(thrower),"obstructed test lane");
            check(bow.distanceToSqr(ordinary)>25&&bow.distanceToSqr(ordinary)<bow.distanceToSqr(thrower),"not a credible closer target");
            face(p,at(12,-34),cast.add(0,1,0));
            trace("BREACH_RANGE bow="+pos(bow)+" thrower="+cast+" lure="+pos(ordinary));
        }
        void hold(ServerPlayer p){
            if(alarm<0&&thrower.gesture()==Motion.HURL&&wall.age%6==0){
                alarm=t;
                check(drill.redirects==0,"premature target");
                bow.setNoAi(false);
                trace("BREACH_ALERT t="+t+" archer="+bow.getId()+" threat="+thrower.getId()+" nearer="+ordinary.getId());
            }
            // drawnAt is zero before the first decision on a fresh Soldier.
            // Require a live bow draw on a later tick, not that default.
            if(alarm>=0&&t>alarm&&focused<0&&bow.drawnAt>0&&bow.isUsingItem()&&bow.getUseItem().is(Items.BOW)){
                check(drill.redirects>0&&bow.opponent==thrower,"archer ignored active cast "+bow.opponent+
                        " sight="+drill.checks+" turns="+drill.redirects+" draw="+bow.drawnAt);
                focused=t;photo="breach-cover";
            }
            if(focused>=0&&t-focused>=22&&thrower.getHealth()<original){
                check(wall.artillery.enemyThrows==1&&ordinary.getHealth()==ordinary.getMaxHealth(),"wrong opponent");
                trace("BREACH_MARK t="+t+" aim="+focused+" hp="+original+"->"+thrower.getHealth()+
                        " redirects="+drill.redirects+" observations="+drill.observations+" sight="+drill.checks);
                live=false;exit=true;
            }
            check(t<235,"no return arrow alarm="+alarm+" draw="+focused+" sight="+drill.checks+
                    " opponent="+bow.opponent+" hp="+thrower.getHealth()+" cast="+thrower.gesture()+" here="+pos(thrower));
        }
        void tick(ServerPlayer p){
            check(field(p)==battle,"early exit");
            t++;
            if(defending)hold(p);else attack(p);
        }
        void finish(ServerPlayer p){
            safe(p);var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==round+1&&c.encounter<0,"settlement");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            for(int i=0;i<GateDrill.STAND;i++)check(drill.watch(i)==null,"orphaned guard");
            for(int i=0;i<GateDrill.WAVE;i++)check(drill.lead(i)==null,"orphaned attacker");
            for(var e:wall.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
                    e.getTags().contains(Battle.MOUNT)),"leftover "+e);
            back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var t=current;
        if(t==null||!t.live||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{t.tick(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial t,Consumer<ServerPlayer> fn){
        SurveyTowns.drive(mc,p->{try{fn.accept(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}});
    }
    private static void next(){scene++;age=0;}
    private static void restore(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(false);age=scene=sent=0;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(scene==3?1150:320))r.fail(new AssertionError("stage "+scene));
        if(r.error!=null){trace("BREACH_ERROR "+r.error);trace("BREACH_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(scene){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=20&&r.prepared){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%15==0)mc.getToasts().clear();
                    while(sent<r.taps){SurveyEngines.press(mc);sent++;}
                    if(r.photo!=null){String k=r.photo;r.photo=null;capture(k);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(!r.defending){current=new Trial(true);age=scene=sent=0;return;}
                    trace("BREACH_END guard=true relief=true wings=true counterfire=true recall=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
