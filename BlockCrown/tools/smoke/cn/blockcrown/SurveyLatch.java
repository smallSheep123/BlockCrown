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
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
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

/** One roster and both sides of the same gate. The attack isolates hand-offs
 * and interrupted turns. In the defence a real ladder bearer must climb and
 * reach the windlass unaided. No writes to the latch, gate or campaign result. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyLatch {
    private static volatile Trial current;
    private static int age,stage;
    private static boolean hidden;
    private static CameraType camera;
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
        SiegeWinch latch;
        Display.BlockDisplay beam;
        double rest;
        Soldier guard,runner;
        Vec3 hub,post;
        int slot,t,step,last,hp;
        boolean climbed,reached,turning,walked;
        Trial(boolean defend){this.defend=defend;}
        void fail(Throwable e){error="phase="+step+" "+e;active=false;}
        void scratch(ServerPlayer p){
            check("latch".equals(System.getProperty("blockcrown.survey"))&&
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
        private Vec3 deck(int x,int z){
            Vec3 pos=wall.route.deck(wall.x+x,wall.z+z);
            check(pos!=null,"missing deck "+x+"/"+z);
            return pos;
        }
        private void handles(ServerPlayer p){
            face(p,deck(0,-3),hub.add(0,1.3,0));
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"real battlefield");
            wall=(Siege)member(battle,"siege");
            check(wall!=null&&wall.defending==defend,"wrong approach");
            tools=wall.ladders;latch=tools.latch;hub=tools.control();hp=wall.hits();
            west=tools.flank(-1);east=tools.flank(1);
            check(west!=null&&east!=null&&west.carrier!=null,"no ladder");
            runner=west.carrier;
            for(var s:wall.artillery.men){
                if(defend&&s==runner)continue;
                pause(s);
                if(!s.parapet)continue;
                if(!defend&&guard==null&&!s.captain()&&!wall.artillery.operator(s)&&!wall.artillery.crewing(s))guard=s;
                // Keep the approach and both handles clear. A frozen upper
                // sentry is still a real body and can prevent a turn.
                if(defend&&s.getX()<wall.x)battle.reposition(s,deck(12+(s.file%6),0),180);
            }
            if(defend){
                battle.reposition(runner,wall.ground.required(west.p.x(),wall.z-10),0);
                face(p,deck(6,0),hub.add(0,1,0));
            }else{
                check(guard!=null,"no spare archer");
                post=deck(6,0);battle.reposition(guard,post,90);
                face(p,wall.ground.required(west.p.x(),wall.z-7),west.foot.add(0,.7,0));
            }
            trace("LATCH_DEPLOY defend="+defend+" hub="+hub+" carrier="+runner.getId()+" hp="+hp);
            active=true;
        }
        private void catalogue(ServerPlayer p){
            long[] saved=p.getPersistentData().getCompound(Battle.BACKUP).getLongArray(SiegeLadders.SAVED);
            check(saved.length==west.parts.size()+east.parts.size()&&saved.length<=84,"journal drift");
            for(long n:saved)journal.add(BlockPos.of(n));
        }
        private void advance(){step++;last=t;}
        private void key(){press=true;advance();}
        private void obstruction(ServerPlayer p){
            beam=(Display.BlockDisplay)member(latch,"bar");
            check(beam!=null&&beam.isAlive(),"missing crossbar");
            rest=defend?beam.getY()-.44:beam.getY();
            // Temporary collision fixture in the disposable world. In range
            // on both sides of a stone, neither hero may grab the handles.
            var screen=new BlockPos(wall.x,(int)hub.y+1,wall.z-2);
            var old=wall.level.getBlockState(screen);
            check(old.isAir()&&tools.atWinch(p),"clear line to handle");
            try{
                check(wall.level.setBlock(screen,Blocks.STONE_BRICKS.defaultBlockState(),2),"screen placement");
                check(!tools.atWinch(p)&&!latch.press()&&!wall.detail.press(),"reached through stone");
            }finally{wall.level.setBlock(screen,old,2);}
            check(tools.atWinch(p),"line restored");
            trace("LATCH_SIGHT defend="+defend+" blocked=true");
        }
        private void attack(ServerPlayer p){
            int wait=t-last;
            switch(step){
                case 0->{if(t>=20&&west.atBase(p))key();}
                case 1->{if(west.up){catalogue(p);handles(p);advance();}}
                case 2->{if(t>=76&&p.onGround()&&tools.atWinch(p)){obstruction(p);key();}}
                case 3->{
                    if(latch.progress()>=18){
                        check(beam.getY()>rest&&beam.getY()<rest+.44,"crossbar did not lift");
                        // A defender reaches the other handle after R.
                        battle.reposition(guard,deck(1,0),90);
                        advance();
                    }
                }
                case 4->{if(wait>=9){
                    check(!latch.handsFull()&&latch.notches()==0&&beam.getY()==rest,"contested handle turned");
                    key();
                }}
                case 5->{if(!press&&wait>=12){
                    check(!latch.handsFull()&&latch.notches()==0,"turned under guard");
                    battle.reposition(guard,post,90);
                    trace("LATCH_CHALLENGE stopped=true");
                    key();
                }}
                case 6->{if(latch.progress()>=18){
                    check(p.hurt(p.damageSources().generic(),2)&&p.hurtTime>0,"actual hit required");
                    advance();
                }}
                case 7->{if(wait>=19){
                    check(!latch.handsFull()&&latch.notches()==0,"kept partial turn after damage");key();
                }}
                case 8->{if(latch.progress()>=18){
                    face(p,deck(-6,0),hub.add(0,1,0));advance();
                }}
                case 9->{if(wait>=11){
                    check(!latch.handsFull()&&latch.notches()==0,"opened from a distance");
                    trace("LATCH_INTERRUPT hit=true moved=true");handles(p);advance();
                }}
                case 10->{if(wait>=8&&p.onGround())key();}
                case 11->{if(latch.notches()==1){
                    check(!wall.opened&&wall.hits()==hp&&Math.abs(beam.getY()-rest-.44)<.001,"first notch");advance();
                }}
                case 12->{if(wait==14)photo="latch-loose";
                    if(wait>=22){
                        // One real archer, six blocks away. No teleport to
                        // the crank, no artificial return of a pin.
                        face(p,deck(-6,0),hub.add(0,1,0));
                        guard.setNoAi(false);advance();
                    }
                }
                case 13->{
                    if(latch.operating(guard)&&guard.gesture()==Motion.WINDLASS&&tools.atWinch(guard)&&
                        guard.distanceToSqr(post)>9&&!walked&&latch.progress()>=42){
                        check(wall.status().contains("敌军复闩")&&wall.progress()==latch.progress(),"wrong guard HUD");
                        walked=true;photo="latch-sentry";
                    }
                    if(latch.notches()==0){
                        check(walked&&guard.isAlive()&&tools.atWinch(guard)&&wait>=32&&beam.getY()==rest&&
                            guard.gesture()!=Motion.WINDLASS,"phantom lock");
                        trace("LATCH_RELOCK ticks="+wait+" walked="+guard.distanceToSqr(post));
                        advance();
                    }
                }
                case 14->{if(guard.distanceToSqr(post)<2.2&&!latch.working(guard)){
                    pause(guard);handles(p);advance();
                }}
                case 15->{if(wait>=8&&p.onGround())key();}
                case 16->{if(latch.progress()>=20)key();}
                case 17->{if(!press&&wait>=23){
                    check(!latch.handsFull()&&latch.notches()==1&&!wall.opened,"duplicate R");
                    key();
                }}
                case 18->{if(wall.opened){
                    check(latch.notches()==2&&wall.hits()==hp&&wall.damageToWall()==0,"not a clean opening");
                    trace("LATCH_OPEN hp="+wall.hits()+" duplicate=false");advance();
                }}
                case 19->{if(wait>=15){active=false;exit=true;}}
            }
        }
        private void defence(ServerPlayer p){
            int wait=t-last;
            check(!wall.opened&&wall.hits()==hp,"north gate lost");
            switch(step){
                case 0->{
                    if(runner.onClimbable()&&runner.gesture()==Motion.CLIMB)climbed=true;
                    if(west.arrivals>0&&runner.parapet&&tools.atWinch(runner)&&runner.gesture()==Motion.WINDLASS&&
                        latch.operating(runner)&&!reached&&latch.progress()>=42){
                        check(wall.status().contains("敌军开闩")&&wall.progress()==latch.progress(),"wrong assault HUD");
                        reached=true;catalogue(p);photo="latch-raider";
                    }
                    if(latch.notches()==1){
                        check(climbed&&reached,"unmanned turn");
                        trace("LATCH_RAIDER t="+t+" pos="+runner.position());
                        pause(runner);battle.reposition(runner,deck(-7,0),0);
                        handles(p);advance();
                    }
                }
                case 1->{if(wait>=12&&p.onGround()&&tools.atWinch(p)){obstruction(p);key();}}
                case 2->{
                    if(latch.progress()>=40&&!turning){turning=true;photo="latch-secure";}
                    if(latch.notches()==0){
                        check(turning&&wait>=18&&Math.abs(beam.getY()-rest)<.001,"no counter-turn");
                        trace("LATCH_HELD t="+t+" hp="+wall.hits());advance();
                    }
                }
                case 3->{if(wait>=14){active=false;exit=true;}}
            }
        }
        void observe(ServerPlayer p){
            check(field(p)==battle,"early exit");
            t++;
            if(t%48==0)trace("LATCH_TICK defend="+defend+" t="+t+" step="+step+" notches="+latch.notches()+
                " place="+p.position()+" action="+wall.status()+" runner="+runner.position()+" west="+west.stage+
                " guard="+(guard==null?"-":guard.position())+" hands="+latch.progress());
            check(t<820,"stalled");
            if(defend)defence(p);else attack(p);
        }
        void finish(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.battles==(defend?2:1)&&c.encounter<0&&field(p)==null,"battle ledger");
            check(c.domain.siegeTrain.assault()==1&&c.domain.siege<0,"old ladders reissued");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            check(!journal.isEmpty()&&!latch.handsFull()&&beam.isRemoved(),"unrecorded ladder or stale hand");
            for(var at:journal)check(wall.level.getBlockState(at).isAir(),"ladder left behind "+at);
            for(var actor:wall.level.getAllEntities())check(actor.isRemoved()||
                !(actor instanceof Soldier||actor instanceof SiegeCart||actor.getTags().contains(Battle.MOUNT)),"actor left");
            trace("LATCH_RETURN defend="+defend+" removed="+journal.size());back=true;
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
    private static void restore(Minecraft mc){
        mc.options.hideGui=hidden;mc.options.setCameraType(camera);current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(false);age=stage=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(stage==3?930:250))r.fail(new AssertionError("stage "+stage));
        if(r.error!=null){
            trace("LATCH_ERROR defend="+r.defend+" t="+r.t+" "+r.error);trace("LATCH_END errors=1");
            restore(mc);mc.stop();return;
        }
        try{
            switch(stage){
                case 0->{if(age>=17&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=16&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%18==0)mc.getToasts().clear();

                    if(r.press){r.press=false;SurveyEngines.press(mc);}
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(!r.defend){current=new Trial(true);age=stage=0;return;}
                    trace("LATCH_END R=true guard=true hurt=true distance=true replacement=true climb=true relocked=true restore=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
