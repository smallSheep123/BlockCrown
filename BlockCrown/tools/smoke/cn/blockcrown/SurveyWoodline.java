package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.SkirmishLine;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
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
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.member;

/** A real grove and a pair of opposing cavalry lanes. Control the starting
 * positions, never write opponents, formations, guard duty or hit results. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyWoodline {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int age,stage;
    private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        final boolean woodland;
        Trial(boolean woodland){this.woodland=woodland;}
        volatile boolean ready,live,exit,back;
        volatile String error,photo;
        private FieldGround ground;
        private Battle battle;
        private FieldTactics drill;
        private int x,z,t,round,slot,start=-1,mode,turns,stageAt=-1,end=-1,aimAt;
        private ListTag bag;
        private List<Soldier> men;
        private Soldier foot,bow,horse,hiddenMan,openMan,watch,east;
        private final ArrayList<Soldier> footmen=new ArrayList<>();
        private final ArrayList<Soldier> enemyFoot=new ArrayList<>();
        private float hp;
        private void fail(Throwable e){error=e.toString();live=false;}
        private void scratch(ServerPlayer p){
            check("woodline".equals(System.getProperty("blockcrown.survey"))&&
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
            trace((woodland?"WOODLINE_WOODLAND":"WOODLINE_MEADOW")+" x="+x+" z="+z+" heights="+low+".."+high);
        }
        void deploy(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.battles==(woodland?0:1)&&c.encounter<0,"fresh world");
            site(c.seed);round=c.battles;
            slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            c.troops=woodland?new int[]{1,11,5,1}:new int[]{0,6,2,1};
            c.morale=90;c.renown=72;c.gold=860;c.gear.color=2;c.paused=true;
            c.setFoot(x,z,false);
            var foe=Dominion.lord(c,0);
            foe.count=10;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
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
        private void face(ServerPlayer p,Vec3 eye,Vec3 target){
            var d=target.subtract(eye.add(0,p.getEyeHeight(),0));
            p.connection.teleport(eye.x,eye.y,eye.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                    (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        void pin(Soldier s){
            s.setNoAi(true);s.getNavigation().stop();s.stopUsingItem();
            if(s.getVehicle() instanceof Horse h){h.getNavigation().stop();h.setNoAi(true);}
            battle.disengage(s);battle.rally(s);
        }
        void send(Soldier s){
            s.setNoAi(false);
            if(s.getVehicle() instanceof Horse h)h.setNoAi(false);
        }
        void park(){
            int blue=0,red=0;
            for(var s:men){
                pin(s);
                int i=s.friendly()?blue++:red++;
                Vec3 away=pad(-27+(i%9)*5,(s.friendly()?-29:36)+3*(i/9),s.isPassenger());
                battle.reposition(s,away,s.friendly()?0:180);
            }
        }
        @SuppressWarnings("unchecked")
        boolean arrange(ServerPlayer p){
            battle=SurveyEngines.field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"no field");
            drill=(FieldTactics)member(battle,"tactics");
            check(drill!=null,"not ordinary field");
            men=(List<Soldier>)member(battle,"men");
            for(var s:men)if(s.role==3&&!s.isPassenger())return false;
            ground=new FieldGround(p.serverLevel(),143748L);
            for(var s:men){
                if(s.role<2){
                    if(s.friendly())footmen.add(s);else enemyFoot.add(s);
                }
                if(s.role==2&&s.friendly()&&bow==null)bow=s;
                if(s.role==2&&!s.friendly()&&watch==null)watch=s;
                if(s.role==3&&s.friendly())horse=s;
                if(s.role==3&&!s.friendly()&&!s.captain())east=s;
            }
            check(footmen.size()>=2&&enemyFoot.size()>=2&&horse!=null&&bow!=null&&east!=null&&watch!=null,"roles");
            park();
            if(woodland)trees(p);else meadow(p);
            live=true;return true;
        }

        void trees(ServerPlayer p){
            var q=ground.atlas.column(x-2,z+4);
            var trunk=new BlockPos(x-2,q.floor()+1,z+4);
            check(ground.level.getBlockState(trunk).is(BlockTags.LOGS)&&ground.exact(x-2,z+4,true)==null,"survey tree missing "+trunk);
            var eye=pad(-8,-4,false);
            p.connection.teleport(eye.x,eye.y,eye.z,225,7);p.setDeltaMovement(Vec3.ZERO);
            check(eye.x==x-7.5&&eye.z==z-3.5,"wrong order origin");
            for(var s:footmen){
                int i=s.file;
                battle.reposition(s,pad(-5+i%6*2,-7+2*(i/6),false),0);
                send(s);
                if(i==9)foot=s;
            }
            check(foot!=null,"no file nine");
            battle.order(4);
            trace("WOODLINE_ORDER yaw="+p.getYRot()+" files="+footmen.size()+" blocked="+trunk);
        }
        void scatter(ServerPlayer p){
            if(t%30==0)trace("WOODLINE_WALK t="+t+" post="+drill.post(foot)+" at="+foot.position());
            check(t<214,"could not reach the replacement tile");
            if(t<56)return;
            var cells=new HashSet<SkirmishLine.Post>();
            for(var s:footmen){
                var goal=drill.post(s);
                if(goal==null)return;
                check(cells.add(goal)&&ground.exact(goal.x(),goal.z(),true)!=null,"unsafe slot "+goal);
            }
            var goal=drill.post(foot);
            check(Math.abs(goal.x()-x+2)+Math.abs(goal.z()-z-4)<=2&&drill.posts.rerouted>0,"rank not adjusted around tree");
            if(foot.distanceToSqr(goal.x()+.5,goal.y(),goal.z()+.5)>4.1)return;
            if(stageAt<0){
                stageAt=t;photo="woodline-ranks";
                trace("WOODLINE_RANKS seats="+cells.size()+" post="+goal+" at="+foot.position()+" reused="+drill.posts.reused);
            }
            if(t-stageAt>=9){
                park();
                battle.order(0);
                hiddenMan=enemyFoot.get(0);openMan=enemyFoot.get(1);
                openMan.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
                hp=openMan.getHealth();
                face(p,pad(2,-4,false),pad(-1,4,false).add(0,1.12,0));
                start(p,1);
            }
        }
        Soldier actor(){return mode==1?foot:mode==2?horse:bow;}
        void start(ServerPlayer p,int next){
            mode=next;start=t;turns=drill.turned;
            var s=actor();
            var where=pad(-2,-1,s==horse);
            battle.reposition(s,where,0);
            battle.reposition(hiddenMan,pad(-2,7,false),180);
            boolean seen=false;
            for(int side:new int[]{4,-8,3,-7,5,-9}){
                battle.reposition(openMan,pad(side,7,false),180);
                double near=s.distanceToSqr(hiddenMan),far=s.distanceToSqr(openMan);
                if(far>near+6&&SkirmishLine.consider(near,far,s==bow,s==horse)&&s.hasLineOfSight(openMan)){seen=true;break;}
            }
            check(!s.hasLineOfSight(hiddenMan)&&seen,"lost the working trunk lane for "+mode+" from "+where);
            trace("WOODLINE_LANE stage="+mode+" from="+where+" hidden="+hiddenMan.position()+" open="+openMan.position());
            send(s);
        }
        void seek(ServerPlayer p){
            Soldier s=actor();
            if(t-start>48)throw new AssertionError("no redirect mode="+mode+" foe="+s.opponent+" turns="+drill.turned);
            if(drill.turned<=turns||s.opponent!=openMan)return;
            if(mode==3){
                if(s.drawnAt<=0||!s.isUsingItem())return;
                aimAt=t+9;mode=4;return;
            }
            pin(s);battle.reposition(s,pad(-25,-12,s==horse),0);
            start(p,mode+1);
        }
        void hit(){
            if(t==aimAt)photo="woodline-aim";
            if(openMan.getHealth()>=hp){check(t-start<85,"no bow contact");return;}
            check(drill.turned>=3&&drill.arrows>0&&drill.riders>0&&hiddenMan.getHealth()==hiddenMan.getMaxHealth(),"wrong target");
            trace("WOODLINE_HIT t="+t+" shifted="+drill.turned+" bow="+drill.arrows+" horse="+drill.riders+
                    " hp="+hp+"->"+openMan.getHealth());
            live=false;exit=true;
        }

        Soldier blue,red,guest;
        boolean seenAlly,seenEnemy;
        Vec3 initialBlue,initialRed;
        private void lane(Soldier archer,Soldier lead,Soldier spare,Soldier rider,int sign){
            int y=sign<0?3:18;
            battle.reposition(archer,pad(sign*12,y,false),sign<0?0:180);
            battle.reposition(lead,pad(sign*16,y+sign,false),sign<0?0:180);
            battle.reposition(spare,pad(sign*19,y+2*sign,false),sign<0?0:180);
            battle.reposition(rider,pad(sign*12,y-12*sign,true),sign<0?180:0);
            // Slow the two approaching horses only, giving the infantry a
            // long enough intercept window to measure before contact.
            var mount=(Horse)rider.getVehicle();
            mount.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.096);
            send(rider);send(archer);send(lead);send(spare);
            check(archer.hasLineOfSight(rider)&&lead.hasLineOfSight(rider),"blocked meadow");
        }
        void meadow(ServerPlayer p){
            blue=footmen.get(0);red=enemyFoot.get(0);
            guest=footmen.get(3);guest.auxiliary=true;
            check(!battle.commands(guest)&&battle.commands(blue),"wrong authority");
            lane(bow,blue,footmen.get(1),east,-1);
            lane(watch,red,enemyFoot.get(1),horse,1);
            initialBlue=blue.position();initialRed=red.position();
            face(p,pad(-5,1,false),pad(-13,7,false).add(0,1.25,0));
            trace("WOODLINE_LANCES bow="+bow.position()+" ward="+watch.position()+" east="+east.position()+" horse="+horse.position());
        }
        void screen(){
            if(t%25==0)trace("WOODLINE_POSTS t="+t+" blue="+blue.position()+"/"+blue.isBlocking()+" red="+
                    red.position()+"/"+red.isBlocking()+" contacts="+drill.escorts+"/"+drill.opposing+
                    " horses="+east.position()+"/"+horse.position());
            if(end<0){
                if(drill.guarding(blue)==bow&&blue.isBlocking()&&blue.distanceToSqr(initialBlue)>1)seenAlly=true;
                if(drill.guarding(red)==watch&&red.isBlocking()&&red.distanceToSqr(initialRed)>1)seenEnemy=true;
                check(t<160,"no measured interception "+seenAlly+"/"+seenEnemy);
                if(!seenAlly||!seenEnemy||drill.escorts<=0||drill.opposing<=0)return;
                trace("WOODLINE_GUARD t="+t+" blue="+blue.position()+" red="+red.position()+" commands="+drill.escorts+"/"+drill.opposing);
                photo="woodline-screen";end=t;
            }
            if(t-end==5){
                battle.groupOrder();battle.order(3);
                check(battle.fieldOrder(blue)==3&&battle.fieldOrder(bow)==0&&battle.fieldOrder(horse)==0&&
                      battle.fieldOrder(guest)==0&&battle.fieldOrder(red)==0,"group order crossed ranks");
                check(drill.guarding(blue)==null,"recall ignored");
            }
            if(t-end>=24){
                check(drill.guarding(blue)==null&&battle.fieldOrder(blue)==3,"intercept stole ordered guard");
                trace("WOODLINE_RECALL t="+t+" foot=hold archer=free horse=free allied=free enemy=free");
                live=false;exit=true;
            }
        }
        void tick(ServerPlayer p){
            check(SurveyEngines.field(p)==battle,"early finish");
            t++;
            if(!woodland)screen();
            else if(mode==0)scatter(p);
            else if(mode<4)seek(p);
            else hit();
            if(exit){
                check(drill.peak<=SkirmishLine.SIGHT&&drill.posts.peak<=SkirmishLine.TILES,"budget");
                trace("WOODLINE_COST ticks="+t+" men="+men.size()+" rays="+drill.checks+" peak="+drill.peak+
                        " floor="+drill.posts.probes+" peakFloor="+drill.posts.peak+" scans="+drill.scans+
                        " deferred="+drill.posts.delayed+" extra="+drill.posts.rerouted);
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
            current=new Trial(true);stage=age=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(stage==3?1000:245))r.fail(new AssertionError("stage "+stage));
        if(r.error!=null){trace("WOODLINE_ERROR "+r.error);trace("WOODLINE_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(stage){
                case 0->{if(age>=17&&mc.screen instanceof CampaignScreen){drive(mc,r,r::deploy);next();}}
                case 1->{if(age>=20&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{
                    if(!live(mc))return;
                    mc.options.hideGui=true;mc.options.setCameraType(CameraType.FIRST_PERSON);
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
                    if(r.woodland){current=new Trial(false);stage=age=0;return;}
                    trace("WOODLINE_END vis=true slots=true bows=true riders=true guard=true authority=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
