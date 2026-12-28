package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;

/** Real mounted AI and two stationary foot targets in an isolated battle.
 * No horse position, momentum, attack, health or lance charge is set after
 * the start signal. A later formation order has to recall a turning rider. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyCavalry {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int age,stage;
    private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        final boolean woodland,recalling,disarm;
        Trial(boolean woodland){this(woodland,false,false);}
        Trial(boolean woodland,boolean recalling,boolean disarm){
            this.woodland=woodland;this.recalling=recalling;this.disarm=disarm;
        }
        private int ordered=-1;
        private float beforeRecall;
        volatile boolean ready,live,exit,back;
        volatile String error,photo;
        private FieldGround ground;
        private Battle battle;
        private MountedRanks troop;
        private Soldier left,right,red,blue;
        private final List<Soldier> riders=new ArrayList<>();
        private int x,z,t,round,slot,allied,enemy,recall=-1;
        private boolean released,observed,lowering;
        private Vec3 followFrom,offTrunk;
        private ListTag bag;
        private void fail(Throwable e){error=e.toString();live=false;}
        private void scratch(ServerPlayer p){
            check("cavalry".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"not a drill world");
        }
        private void site(long seed){
            var map=Terrain.atlas(seed);
            // Surveyed using MarchGenerator's actual trunk grid. A biome
            // marked as meadow can still grow a tree across the outside turn.
            x=woodland?-3451:7025;z=woodland?201:5236;
            check(Realm.near(x,z)<0&&!FieldPlan.choose(map,x,z,x,z+26).choke(),"no open field");
            int low=500,high=-500;
            for(int u=-33;u<=33;u++)for(int v=-12;v<=33;v++){
                var p=map.column(x+u,z+v);
                check(!p.flooded()&&!p.span()&&p.site()<0,"bad course");
                low=Math.min(low,p.floor());high=Math.max(high,p.floor());
            }
            check(high-low<=5,"course changed");
            trace((woodland?"CAVALRY_WOODLAND":"CAVALRY_MEADOW")+" x="+x+" z="+z+" heights="+low+".."+high);
        }
        void deploy(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748,"seed");
            site(c.seed);round=c.battles;
            slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            c.troops=new int[]{2,0,0,4};
            c.morale=90;c.renown=72;c.gold=860;c.gear.color=2;c.paused=true;
            c.setFoot(x,z,false);
            var foe=Dominion.lord(c,0);
            foe.count=6;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
            c.encounter=c.parties.indexOf(foe);
            check(c.here<0&&c.defence()<0,"not open country");
            Net.sendView(p,c,0);ready=true;
        }
        private Vec3 pad(int side,int ahead,boolean horse){
            var q=ground.required(x+side,z+ahead);
            if(horse)q=ground.mountSpace(q,2,false);
            check(q!=null,"obstructed station "+side+"/"+ahead);
            return q;
        }
        private void face(ServerPlayer p){
            for(int side:new int[]{-7,-6,-8,-5})for(int depth:new int[]{8,9,7,10}){
                Vec3 v=pad(side,depth,false),eye=v.add(0,1.62,0);
                boolean clear=true;
                for(int i=5;i<=12;i+=2){
                    Vec3 end=pad(-13,i,false).add(0,1.8,0);
                    if(ground.level.clip(new net.minecraft.world.level.ClipContext(eye,end,
                            net.minecraft.world.level.ClipContext.Block.COLLIDER,
                            net.minecraft.world.level.ClipContext.Fluid.NONE,p)).getType()!=net.minecraft.world.phys.HitResult.Type.MISS){
                        clear=false;break;
                    }
                }
                if(!clear)continue;
                Vec3 focus=pad(-13,9,false).add(0,1.6,0).subtract(eye);
                p.connection.teleport(v.x,v.y,v.z,(float)Math.toDegrees(Math.atan2(-focus.x,focus.z)),
                        (float)-Math.toDegrees(Math.atan2(focus.y,focus.horizontalDistance())));
                p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;return;
            }
            throw new AssertionError("no open sightline");
        }
        private void target(Soldier s){
            s.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(120);
            s.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            s.setHealth(120);
        }
        @SuppressWarnings("unchecked")
        boolean arrange(ServerPlayer p){
            battle=SurveyEngines.field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"no real battle");
            troop=(MountedRanks)SurveyEngines.member(battle,"cavalry");
            check(troop!=null,"no open field cavalry");
            var men=(List<Soldier>)SurveyEngines.member(battle,"men");
            for(var s:men)if(s.role==3&&!(s.getVehicle() instanceof Horse))return false;
            ground=new FieldGround(p.serverLevel(),143748L);
            int parked=0;
            for(var s:men){
                s.setNoAi(true);s.getNavigation().stop();
                if(s.friendly()&&s.role==3){
                    riders.add(s);
                    if(left==null){left=s;continue;}
                }
                if(!s.friendly()&&s.role==3){right=s;continue;}
                if(s.role!=2){
                    if(s.friendly()&&blue==null){blue=s;continue;}
                    if(!s.friendly()&&red==null){red=s;continue;}
                }
                if(s.getVehicle() instanceof Horse h){h.getNavigation().stop();h.setNoAi(true);}
                battle.reposition(s,pad(s.friendly()?-24:24,(s.friendly()?-27:36)+2*(parked++%3),s.isPassenger()),0);
            }
            check(riders.size()==4&&right!=null&&blue!=null&&red!=null&&right.face()==8,"missing field actors");
            for(var s:riders)check(s.getVehicle() instanceof Horse h&&h.isSaddled()&&h.isTamed(),"no saddle");
            battle.reposition(left,pad(-13,-8,true),0);
            battle.reposition(right,pad(13,25,true),180);
            battle.reposition(blue,pad(13,5,false),0);
            battle.reposition(red,pad(-13,12,false),180);
            target(blue);target(red);
            face(p);
            battle.groupOrder();battle.groupOrder();battle.groupOrder();battle.order(2);
            checkFormation();
            trace("CAVALRY_DEPLOY seats="+riders.size()+" leader="+right.face()+" eyes="+p.position()+" foot="+red.position()+"/"+blue.position());
            live=true;return true;
        }
        void checkFormation(){
            for(int i=0;i<riders.size();i++){
                var p=battle.commandPoint(riders.get(i));check(p!=null,"order ignored");
                for(int j=0;j<i;j++)check(p.distanceToSqr(battle.commandPoint(riders.get(j)))>3.6,"overlapping posts");
            }
        }
        String pose(Soldier s){
            return s.position()+" ai="+!s.isNoAi()+" horse="+s.isPassenger()+" charge="+(s.lance==null?0:s.lance.gauge())+
                    " action="+s.gesture()+" combo="+s.combo+" arc="+troop.circling(s);
        }
        private void forestRecall(ServerPlayer p){
            // Plant nothing. The first file's normal follow slot coincides
            // with an actual trunk on the original woodland course.
            // The former recall can finish near either edge. Use the
            // farther trunk if the first would already be within reach.
            boolean near=Math.hypot(left.getX()-x+7,left.getZ()-z-9)<8;
            int bx=x+(near?9:-7),bz=z+(near?28:9),h=ground.atlas.column(bx,bz).floor()+1;
            check(ground.level.getBlockState(new net.minecraft.core.BlockPos(bx,h,bz))
                    .is(net.minecraft.tags.BlockTags.LOGS),"missing surveyed tree");
            for(int k=0;k<5;k++){
                var q=ground.exact(bx+(k==1?-1:k==2?1:0),bz+(k==3?-1:k==4?1:0),true);
                check(q==null||!ground.clearance(q),"old station is unexpectedly open");
            }
            battle.reposition(red,pad(-24,-9,false),180);
            right.setNoAi(true);right.getNavigation().stop();
            ((Horse)right.getVehicle()).getNavigation().stop();
            var pivot=ground.exact(bx+3,bz+5,true);
            check(pivot!=null,"recall point");
            p.connection.teleport(pivot.x,pivot.y,pivot.z,0,0);p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
            int before=troop.shifted;
            battle.order(1);
            followFrom=left.getVehicle().position();offTrunk=battle.commandPoint(left);
            check(troop.shifted==before+1&&offTrunk!=null&&ground.clearance(offTrunk)&&
                offTrunk.distanceToSqr(bx+.5,h,bz+.5)<=17&&followFrom.distanceToSqr(offTrunk)>=9,
                "no clear station "+followFrom+" to "+offTrunk);
            trace("CAVALRY_BYPASS from="+followFrom+" tree="+bx+","+bz+" point="+offTrunk);
        }
        /** Probe actual deployed bodies before release. An unoccupied horse can
         * screen a target even when its former rider is nowhere near the lane. */
        @SuppressWarnings("unchecked")
        private void lane(){
            var horses=(List<Horse>)SurveyEngines.member(battle,"mounts");
            Horse spare=horses.stream().filter(h->h.isAlive()&&!h.isVehicle()).findFirst().orElseThrow();
            Horse h=Battle.lanceHorse(left);
            check(h!=null&&Battle.carried(left,left.lance)&&Battle.lanceHorse(right)!=null,"rider not carrying lance");
            Vec3 r=red.position(),b=blue.position(),m=spare.position();
            try{
                red.setPos(h.getX(),h.getY(),h.getZ()+3);
                check(battle.lanceLane(left,red),"own mount obstructed clear lane");
                Vec3 middle=new Vec3(h.getX(),(left.getY()+.56+h.getY()+red.getBbHeight()*.78)*.5,h.getZ()+1.5);
                blue.setPos(middle.add(0,-.7,0));
                check(!battle.lanceLane(left,red),"point passed through friendly footman");
                blue.setPos(b);
                spare.setPos(middle.add(0,-.7,0));
                check(!battle.lanceLane(left,red),"point passed through loose horse");
                spare.setPos(middle.add(2,-.7,0));
                check(battle.lanceLane(left,red),"horse beside the lane stopped impact");
                trace("CAVALRY_LANE rider=true infantry=true loose=true bypass=true");
            }finally{red.setPos(r);blue.setPos(b);spare.setPos(m);}
        }
        void tick(ServerPlayer p){
            if(SurveyEngines.field(p)!=battle)return;
            if(++t>670)throw new AssertionError("stalled "+pose(left)+" / "+pose(right));
            if(!released){
                if(t==10&&disarm)lane();
                if(t==12){
                    left.setNoAi(false);right.setNoAi(false);
                    battle.order(0);released=true;
                }
                return;
            }
            check(left.isPassenger()&&right.isPassenger(),"lost horse");
            if(recalling){
                // Send the hold order while the rider is already committed,
                // not while he's still finding the approach to the target.
                if(ordered<0){
                    if(left.gesture()!=Motion.COUCH||left.marked!=red)return;
                    check(left.lance!=null&&left.lance.gauge()==100&&troop.friendlyPasses==0,"late recall");
                    beforeRecall=red.getHealth();ordered=t;
                    if(disarm){
                        left.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                        check(Battle.lanceHorse(left)==null&&!Battle.carried(left,left.lance),"sword mistaken for lance");
                    }else battle.order(3);
                    check(battle.fieldOrder(left)==(disarm?0:3)&&battle.fieldOrder(right)==0,"recall issued to wrong side");
                }else if(t>=ordered+Motion.delay(Motion.COUCH)+1){
                    check(red.getHealth()==beforeRecall&&left.marked==null&&left.impactAt<0&&
                        !troop.circling(left)&&troop.friendlyPasses==0&&left.lance.recovering(),
                         "charge continued after "+(disarm?"weapon change ":"hold order ")+pose(left)+" hp="+red.getHealth()+" was="+beforeRecall);
                    trace("CAVALRY_ABORT disarm="+disarm+" t="+ordered+" order="+battle.fieldOrder(left)+" hp="+red.getHealth()+
                        " passes="+troop.friendlyPasses+" recovery="+left.lance.recovering());
                    live=false;exit=true;
                }
                return;
            }
            if(followFrom!=null){
                var horse=left.getVehicle();
                check(t-recall<195&&battle.fieldOrder(left)==1,"failed to follow "+horse.position()+" to "+offTrunk);
                check(troop.peak<=cn.blockcrown.sim.RallyTrail.BUDGET,"unbounded recovery");
                if(horse.distanceToSqr(offTrunk)<=6.25&&horse.distanceToSqr(followFrom)>4){
                    trace("CAVALRY_FOLLOW t="+t+" reached="+horse.position()+" peak="+troop.peak+" turns="+troop.diverted);
                    live=false;exit=true;
                }
                return;
            }
            allied=Math.max(allied,left.lance==null?0:left.lance.gauge());
            enemy=Math.max(enemy,right.lance==null?0:right.lance.gauge());
            if(!lowering&&(left.gesture()==Motion.LEVEL||right.gesture()==Motion.LEVEL)){
                lowering=true;
                trace("CAVALRY_LOWER t="+t+" gesture="+left.gesture()+"/"+right.gesture());
            }
            if(left.gesture()==Motion.COUCH&&!observed){photo=woodland?"cavalry-tree":"cavalry-contact";observed=true;}
            if(t%55==0||t>55&&t<=100&&(t%5==0||t>=73&&t<=96)||t>155&&t<245&&t%10==0)trace("CAVALRY_TICK t="+t+" left="+pose(left)+" right="+pose(right)+
                    " passes="+troop.friendlyPasses+"/"+troop.enemyPasses+" next="+troop.secondPasses+" turns="+troop.turns+
                    " mark="+(left.marked==red?"red":left.marked==null?"none":"other")+" reach="+String.format(java.util.Locale.ROOT,"%.2f",left.distanceTo(red))+
                " stopped="+troop.checked+" noTurn="+troop.aborted+" hp="+red.getHealth()+"/"+blue.getHealth());
            if(!woodland&&t==86)photo="cavalry-running";
            if(woodland&&recall<0&&t>=285&&left.combo>=2&&right.combo>=2){
                // A blocked exit is allowed to become a normal melee. Neither
                // rider may keep probing the same jam indefinitely.
                check(t<=385&&allied==100&&enemy==100&&observed&&troop.friendlyPasses>=1&&
                        troop.enemyPasses>=1&&red.getHealth()<110&&blue.getHealth()<110,
                        "jammed in woodland t="+t+" "+pose(left)+" / "+pose(right));
                trace("CAVALRY_FOREST_FOLLOWUP t="+t+" thrusts="+left.combo+"/"+right.combo+
                        " turns="+troop.turns+" aborted="+troop.aborted+" hp="+red.getHealth()+"/"+blue.getHealth());
                battle.order(1);recall=t;
            }
            if(!woodland&&recall<0&&troop.friendlyPasses>=2&&troop.enemyPasses>=1&&troop.circling(left)){
                check(allied==100&&enemy==100&&observed&&troop.secondPasses>0&&red.isAlive()&&blue.isAlive()&&
                        red.getHealth()<106&&blue.getHealth()<120,"missing second charge at the same line");
                battle.order(1);
                check(!troop.circling(left),"recall did not interrupt");
                checkFormation();recall=t;
                trace("CAVALRY_HITS friendly="+troop.friendlyPasses+" enemy="+troop.enemyPasses+
                        " repeat="+troop.secondPasses+" hp="+red.getHealth()+"/"+blue.getHealth()+" recalled="+t);
            }
            if(recall>=0&&t-recall>=27){
                check(battle.fieldOrder(left)==1&&battle.fieldOrder(right)==0,"command affected opponent");
                check(left.gesture()!=Motion.LEVEL&&(woodland||lowering),"rider did not level or recover");
                if(woodland){forestRecall(p);return;}
                live=false;exit=true;
            }
        }
        void finish(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(SurveyEngines.field(p)==null&&c.battles==round+1&&c.encounter<0,"wrong settlement");
            for(int i=0;i<3;i++)check(c.talents.lastGain(i)==0,"NPC charge credited to player");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"bag");
            for(var actor:ground.level.getAllEntities())check(actor.isRemoved()||
                    !(actor instanceof Soldier||actor.getTags().contains(Battle.MOUNT)),"lingering horse");
            back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=current;
        if(r==null||!r.live||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.tick(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial r,Consumer<ServerPlayer> step){
        SurveyTowns.drive(mc,p->{try{step.accept(p);}catch(RuntimeException|AssertionError e){r.fail(e);}});
    }
    private static void next(){age=0;stage++;}
    private static void restore(Minecraft mc){
        mc.options.hideGui=hidden;mc.options.setCameraType(camera);current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(false);stage=age=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(stage==3?1000:245))r.fail(new AssertionError("stage "+stage));
        if(r.error!=null){trace("CAVALRY_ERROR "+r.error);trace("CAVALRY_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(stage){
                case 0->{if(age>=17&&mc.screen instanceof CampaignScreen){drive(mc,r,r::deploy);next();}}
                case 1->{if(age>=20&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{
                    if(!live(mc))return;
                    mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);
                    if(r.live){next();return;}
                    if(age%5==0)drive(mc,r,p->{if(!r.live)r.arrange(p);});
                }
                case 3->{
                    if(age%16==0)mc.getToasts().clear();
                    if(r.photo!=null){String k=r.photo;r.photo=null;capture(k);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(!r.recalling){current=r.woodland?new Trial(false,true,false):new Trial(true);stage=age=0;return;}
                    if(!r.disarm){current=new Trial(false,true,true);stage=age=0;return;}
                    trace("CAVALRY_END saddle=true AI=true return=true recall=true woodland=true lane=true disarm=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
