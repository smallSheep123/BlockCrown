package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeTrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Both wings go up with actual troops. Then defend the same town. Fixture
 * changes isolate wall duty, knockback and an early casualty. No calls to
 * raise, cut, guide or any assignment/score setters are used in this test. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyLadders {
    private static volatile Trial current;
    private static int age,stage;
    private static boolean hidden;
    private static CameraType camera;
    private static ArmorStand tripod;
    private static int frames;
    private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        final boolean defend;
        final Set<BlockPos> journal=new HashSet<>();
        volatile boolean ready,active,press,exit,back;
        volatile String photo,error;
        Battle battle;
        Siege wall;
        SiegeLadders tools;
        SiegeLadders.Run west,east;
        ListTag bag;
        ItemStack weapon,shield;
        int slot,t,first=-1,grip=-1,cut=-1,shot=-1,bothAt=-1;
        boolean pair,gripped,cleared,footing;
        Soldier displaced;
        Trial(boolean defend){this.defend=defend;}
        void fail(Throwable e){error=e.toString();active=false;}
        void scratch(ServerPlayer p){
            check("ladders".equals(System.getProperty("blockcrown.survey"))&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"scratch only");
        }
        void prepare(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.battles==(defend?1:0)&&c.encounter<0,"not a new campaign");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            c.renown=80;c.gold=1200;c.cargo[0]=48;c.morale=85;c.career.wounds=0;c.paused=true;
            c.troops=defend?new int[]{3,2,0,0}:new int[]{6,10,0,0};
            var fort=Realm.PLACES[1];
            c.setFoot(fort.bx(),fort.bz(),true);
            var site=c.sites.get(1);
            site.wall=100;site.work=3;site.watch=new int[]{0,0,4,0};
            if(!defend){
                c.command("invest",0,0);
                c.command("siegeTrain",SiegeTrain.LADDERS,3);
                for(int n=0;n<800&&!c.paused;n++)c.tick();
                check(c.domain.siegeTrain.has(SiegeTrain.LADDERS),"ladder contract "+c.message);
                c.command("storm",0,0);
                check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"assault");
            }else{
                c.career.realm=0;c.career.rank=6;site.lord=Dominion.HOLDER;
                var foe=Dominion.lord(c,4);
                foe.count=14;foe.camp=1;foe.x=c.x;foe.y=c.y;
                c.command("relieve",1,0);
                check(c.defence()==1,"relief "+c.message);
            }
            Net.sendView(p,c,0);ready=true;
        }
        private void face(ServerPlayer p,Vec3 from,Vec3 target){
            var d=target.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void pause(Soldier s){
            battle.disengage(s);s.setNoAi(true);s.getNavigation().stop();s.stopUsingItem();
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"wrong dimension");
            wall=(Siege)member(battle,"siege");
            check(wall!=null&&wall.defending==defend,"missing fort");
            tools=wall.ladders;west=tools.flank(-1);east=tools.flank(1);
            check(west!=null&&east!=null&&west.p.x()<wall.x&&east.p.x()>wall.x&&
                  west.carrier!=null&&east.carrier!=null&&west.carrier!=east.carrier,"two distinct bearers");
            if(!defend){
                // Silence the sentries on this pass only. A replacement has
                // to take an intact ladder all the way from the approach.
                for(var s:wall.artillery.men)if(!s.friendly())pause(s);
                var lost=west.carrier;
                check(lost.hurt(lost.damageSources().fall(),120)&&!lost.isAlive(),"bearer survived");
                face(p,wall.ground.required(wall.x,wall.z-35),new Vec3(wall.x+.5,wall.y+8,wall.z));
            }else{
                // A live archer on the east must answer its own ladder.
                // Restrict the opposing forces to the original two crews.
                Soldier guard=null;
                for(var s:wall.artillery.men){
                    if(s==west.carrier||s==east.carrier)continue;
                    if(s.parapet&&s.friendly()&&s.getX()>wall.x&&s.getZ()>wall.z-4&&guard==null)guard=s;
                    else pause(s);
                }
                check(guard!=null,"no eastern sentry");
                // Only the close combat response is under test. Prevent an
                // early bow kill before either carrier reaches the wall.
                west.carrier.setInvulnerable(true);east.carrier.setInvulnerable(true);
                for(var r:new SiegeLadders.Run[]{west,east})
                    battle.reposition(r.carrier,wall.ground.required(r.p.x(),wall.z-10),0);
                face(p,new Vec3(west.p.x()+.5,west.p.deck()+1,wall.z-1.5),
                        new Vec3(west.p.x()+.5,west.p.deck()+.95,wall.z-2.52));
            }
            trace("LADDERS_READY defend="+defend+" west="+west.p+" east="+east.p);
            active=true;
        }
        private void catalogue(ServerPlayer p){
            long[] saved=p.getPersistentData().getCompound(Battle.BACKUP).getLongArray(SiegeLadders.SAVED);
            check(saved.length==west.parts.size()+east.parts.size()&&saved.length<=84,"journal drift");
            for(long n:saved)journal.add(BlockPos.of(n));
        }
        private boolean real(SiegeLadders.Run r){
            return r.carrier!=null&&r.carrier.gesture()==Motion.CLIMB&&r.carrier.onClimbable()&&
                r.carrier.getBlockX()==r.p.x()&&r.carrier.getBlockZ()==r.p.z()-5&&
                wall.level.getBlockState(r.carrier.blockPosition()).is(Blocks.LADDER);
        }
        private void assault(){
            if(real(west)&&west.carrier.getY()>=west.p.foot()+2&&real(east))gripped=true;
            if(shot<0&&pair&&t-bothAt>=26){shot=t;photo="ladders-wings";}
            check(!wall.opened,"gate taken before the second ascent");
            if(west.arrivals>0&&east.arrivals>0&&tools.relays>0&&shot>=0&&t>shot+15){
                check(pair&&tools.recruits>0&&tools.raised==2&&tools.broken==0,"resupply on west");
                trace("LADDERS_ASCENT t="+t+" east="+east.arrivals+" west="+west.arrivals+" replacement="+tools.recruits+
                    " relays="+tools.relays+" simultaneous="+gripped);
                active=false;exit=true;
            }
        }
        private void defence(ServerPlayer p){
            if(grip<0&&real(east)&&east.carrier.getY()>east.p.foot()+3.4){
                displaced=east.carrier;
                weapon=displaced.getMainHandItem().copy();shield=displaced.getOffhandItem().copy();
                displaced.move(MoverType.SELF,new Vec3(1.3,0,0));
                check(displaced.getBlockX()!=east.p.x(),"no lateral displacement");
                grip=t;
            }else if(grip>=0&&t>grip){
                check(displaced.gesture()!=Motion.CLIMB&&east.carrier!=displaced,"still climbing without the ladder");
                if(!footing&&t>=grip+4&&displaced.onGround()){
                    check(ItemStack.isSameItemSameTags(weapon,displaced.getMainHandItem())&&
                        ItemStack.isSameItemSameTags(shield,displaced.getOffhandItem()),"lost carried gear");
                    trace("LADDERS_FALL t="+t+" ticks="+(t-grip)+" pos="+displaced.position());
                    footing=true;
                }
            }
            if(pair&&first<0&&real(west)&&west.carrier.getY()>west.p.foot()+1.3){
                check(west.canPush(p)&&west.strength==2,"player cannot reach the ladder");
                check(p.pick(4.5,1,false) instanceof BlockHitResult,"no player ray");
                var hit=(BlockHitResult)p.pick(4.5,1,false);
                check(west.parts.contains(hit.getBlockPos()),"looked at masonry "+hit);
                battle.strikeBlock(hit.getBlockPos());
                check(west.strength==1&&west.up,"first chop");
                battle.strikeBlock(hit.getBlockPos());
                check(west.strength==1,"same-tick chop bypassed cooldown");
                first=t;
                trace("LADDERS_CUT t="+t+" on="+hit.getBlockPos()+" hint="+wall.status());
            }
            if(first>=0){
                if(t==first+13)photo="ladders-push";
                if(t==first+22)press=true;
                if(!west.up&&cut<0){
                    cut=t;
                    check(east.up&&west.spent&&west.parts.isEmpty()&&tools.broken==1,"other wing also removed");
                    trace("LADDERS_WEST t="+t+" east="+east.strength+" broken="+tools.broken);
                }
                check(cut>=0||t-first<55,"no real R");
            }
            if(!east.up&&east.spent&&!cleared){
                check(cut>0&&east.cutter!=null&&east.cutter.friendly()&&east.cutter.parapet&&tools.broken==2,
                    "east not cut by sentry");
                cleared=true;
                trace("LADDERS_EAST t="+t+" guard="+east.cutter.getId()+" dislodged="+tools.dislodged);
            }
            if(cleared&&footing&&t-cut>32){
                check(tools.raised==2&&tools.dislodged>=2&&!wall.opened&&tools.responders>0,"incomplete defence");
                active=false;exit=true;
            }
        }
        void observe(ServerPlayer p){
            check(field(p)==battle,"early exit");
            t++;
            if(t%55==0)trace("LADDERS_TICK t="+t+" up="+tools.raised+" lost="+tools.dislodged+
                " w="+west.stage+"/"+west.arrivals+" e="+east.stage+"/"+east.arrivals+
                " eastGuard="+(east.sentry==null?"-":east.sentry.position())+" cut="+tools.broken);
            check(t<550,"did not resolve");
            if(tools.raised>0&&t%6==0)catalogue(p);
            if(!pair&&west.up&&east.up){
                catalogue(p);
                pair=true;bothAt=t;trace("LADDERS_PAIR t="+t+" blocks="+journal.size());
            }
            if(defend)defence(p);else assault();
        }
        void finish(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.battles==(defend?2:1)&&c.encounter<0&&field(p)==null,"battle ledger");
            check(c.domain.siegeTrain.assault()==1&&c.domain.siege<0,"old ladders reissued");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            check(journal.size()>=40,"missing double journal");
            for(var at:journal)check(wall.level.getBlockState(at).isAir(),"ladder left behind "+at);
            for(var actor:wall.level.getAllEntities())check(actor.isRemoved()||
                !(actor instanceof Soldier||actor instanceof SiegeCart||actor.getTags().contains(Battle.MOUNT)),"actor left");
            trace("LADDERS_RETURN defend="+defend+" removed="+journal.size());back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=current;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial t,Consumer<ServerPlayer> action){
        SurveyTowns.drive(mc,p->{try{action.accept(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}});
    }
    private static void next(){age=0;stage++;}
    // The two gatehouses on this road mask the ladder feet from street
    // height. Move only the client camera, without changing the battlefield.
    private static void surveyView(Minecraft mc,Trial r){
        if(r.photo!=null){
            String name=r.photo;r.photo=null;
            if(r.defend)capture(name);
            else{
                var wall=r.wall;
                tripod=new ArmorStand(mc.level,wall.x+.5,wall.y+21.5,wall.z-26);
                tripod.xo=tripod.getX();tripod.yo=tripod.getY();tripod.zo=tripod.getZ();
                tripod.setXRot(tripod.xRotO=31.5f);
                tripod.setYRot(tripod.yRotO=0);
                tripod.yHeadRot=tripod.yHeadRotO=tripod.yBodyRot=tripod.yBodyRotO=0;
                mc.setCameraEntity(tripod);frames=0;
            }
        }
        if(tripod!=null){
            if(++frames==9)capture("ladders-wings");
            if(frames>=14||r.exit)streetView(mc);
        }
    }
    private static void streetView(Minecraft mc){
        if(tripod!=null&&mc.getCameraEntity()==tripod)mc.setCameraEntity(mc.player);
        tripod=null;
    }
    private static void restore(Minecraft mc){
        streetView(mc);
        mc.options.hideGui=hidden;mc.options.setCameraType(camera);current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(false);age=stage=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(stage==3?930:250))r.fail(new AssertionError("stage "+stage));
        if(r.error!=null){
            trace("LADDERS_ERROR defend="+r.defend+" t="+r.t+" "+r.error);trace("LADDERS_END errors=1");
            restore(mc);mc.stop();return;
        }
        try{
            switch(stage){
                case 0->{if(age>=17&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=16&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.hideGui=!r.defend;mc.options.setCameraType(CameraType.FIRST_PERSON);
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%18==0)mc.getToasts().clear();
                    surveyView(mc,r);
                    if(r.press){r.press=false;SurveyEngines.press(mc);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(!r.defend){current=new Trial(true);age=stage=0;return;}
                    trace("LADDERS_END two=true replacement=true climbed=true cut=true R=true fell=true AI=true restore=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
