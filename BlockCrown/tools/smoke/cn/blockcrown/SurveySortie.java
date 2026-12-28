package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeLayout;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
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
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.sim.SiegeTrain.*;

/** Stand clear of the ram: the actual soldiers must push, stop on an order
 * and resume escort. Then defend the same damaged approach with a real
 * repair contract, AI bombardment, sally and an emergency repair. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveySortie {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int age,stage,sent;
    private static void check(boolean test,String why){if(!test)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        volatile String error,photo;
        volatile boolean guard,ready,prepared,active,exit,returned;
        volatile int taps;
        private final Set<BlockPos> changed=new LinkedHashSet<>();
        private int slot,round,start,damage,gate,openedAt=-1,closedAt=-1,patchedAt=-1;
        private int oldHit=-1,priorWall=57,previous;
        private int hauling,railAt=-1,stopAt=-1;
        private double halted;
        private volatile boolean closeup;
        private double held;
        private ListTag bag;
        private Battle battle;
        private Siege wall;
        void fail(Throwable t){active=false;error=t.toString();}
        private Campaign checkWorld(ServerPlayer p){
            check("sortie".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"not a scratch ledger");
            Campaign c=CampaignData.get(p).state;check(c.seed==143748L,"seed");return c;
        }
        void prepare(ServerPlayer p){
            var c=checkWorld(p);
            if(!guard){
                p.getInventory().setItem(5,new ItemStack(Items.LEATHER,7));
                slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
                c.time=31;
            }
            round=c.battles;c.renown=86;c.gold=930;c.cargo[0]=30;c.morale=92;
            c.troops=new int[]{2,6,0,0};
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            var s=c.sites.get(1);var gear=c.domain.siegeTrain;
            if(!guard){
                s.wall=priorWall;
                c.command("invest",0,0);
                check(c.domain.siege==1,"real siege");
                c.command("ram",1,0);
                for(int i=0;i<700&&!c.paused;i++)c.tick();
                c.command("siegeTrain",PUSH,2);
                check(gear.assaultPlan()==PUSH&&c.domain.ram==2,"ram plan");
            }else{
                check(s.wall==priorWall&&priorWall<57,"lost wall history "+s.wall);
                c.career.realm=0;c.career.rank=6;s.lord=Dominion.HOLDER;s.work=3;
                c.command("siegeTrain",REPAIR,3);
                check(gear.workSite()==1&&gear.hoursToRepair(c)==4,"no repair "+c.message);
                c.command("wait",4,0);
                for(int i=0;i<700&&!c.paused;i++)c.tick();
                check(s.wall==priorWall+25&&gear.workSite()<0,"contract incomplete "+s.wall+" "+c.message);
                trace("SORTIE_REPAIR before="+priorWall+" after="+s.wall+" hours=4");
                priorWall=s.wall;
                c.command("siegeTrain",MAGAZINE,3);
                c.command("siegeTrain",SORTIE,2);
                check(gear.fortified(1)&&gear.defencePlan(1)==SORTIE,"reserve");
            }
            check(gear.valid(c),"invalid tactics");
            Net.sendView(p,c,7);ready=true;
        }
        void fight(ServerPlayer p){
            var c=checkWorld(p);var s=c.sites.get(1);
            if(guard){
                s.watch=new int[]{4,4,2,0};
                var foe=Dominion.lord(c,4);
                foe.count=22;foe.camp=1;foe.x=c.x;foe.y=c.y;foe.expedition=false;
                c.command("relieve",1,0);
                check(c.defence()==1,"no siege");
            }else{
                s.watch=new int[]{3,0,0,0};
                c.command("storm",0,0);
                check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"no assault");
            }
            SurveyEngines.orders(c,guard,!guard);
            Net.sendView(p,c,0);prepared=true;
        }
        private void look(ServerPlayer p,Vec3 pos,Vec3 target){
            Vec3 d=target.subtract(pos.add(0,p.getEyeHeight(),0));
            p.connection.teleport(pos.x,pos.y,pos.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                    (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void record(ServerPlayer p){
            var n=p.getPersistentData().getCompound(Battle.BACKUP);
            for(String key:new String[]{"shutter",SiegeLadders.SAVED})
                for(long id:n.getLongArray(key))changed.add(BlockPos.of(id));
        }
        private int gap(){
            int missing=0;
            for(int i=-2;i<0;i++)for(int y=0;y<3;y++)
                if(wall.level.getBlockState(new BlockPos(wall.x+i,wall.y+y,wall.z)).isAir())missing++;
            return missing;
        }
        void start(ServerPlayer p){
            battle=SurveyEngines.field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"real field");
            wall=(Siege)SurveyEngines.member(battle,"siege");
            check(wall!=null&&guard==wall.defending&&wall.cart!=null&&wall.initial==priorWall,"wrong approach");
            check(wall.detail.plan==(guard?SORTIE:PUSH)&&!wall.opened,"deployment");
            int gaps=0;
            for(int dx=-3;dx<=3;dx++)for(int dy=0;dy<(Math.abs(dx)==3?6:7);dy++){
                var pos=new BlockPos(wall.x+dx,wall.y+dy,wall.z);
                boolean air=wall.level.getBlockState(pos).isAir();
                check(air!=SiegeLayout.board(priorWall,dx,dy),"profile "+pos);
                if(air)gaps++;
            }
            check(gaps>0,"damage invisible");
            record(p);
            if(!guard){
                // Stationary defenders isolate the push and command authority.
                // Neither the player nor a scripted force can move the cart.
                int n=0;
                for(Soldier s:wall.artillery.men)if(!s.friendly()){
                    s.setNoAi(true);s.getNavigation().stop();
                    battle.reposition(s,wall.ground.required(wall.x+5+n++,wall.z+16),180);
                }
                look(p,wall.ground.required(wall.x+8,wall.z-23),
                        new Vec3(wall.x+.5,wall.y+1.5,wall.z-17.5));
                battle.order(3);
                held=wall.cartZ();
            }else check(wall.ladders.atWinch(p),"not at winch "+p.position());
            start=wall.age;previous=wall.hits();
            trace("SORTIE_FIELD guard="+guard+" wall="+wall.initial+" gap="+gaps+" order="+wall.detail.plan);
            active=true;
        }
        private void end(ServerPlayer p){
            record(p);damage=wall.damageToWall();gate=wall.hits();active=false;exit=true;
        }
        void observe(ServerPlayer p){
            if(p!=wall.hero)return;
            int t=wall.age-start;
            check(SurveyEngines.field(p)==battle&&t<820,"timeout "+t+" "+wall.status());
            if(!guard){
                check(p.getX()>wall.x+7,"player in push zone");
                if(t<=66)check(wall.cartZ()==held,"ignored hold order");
                if(t==67)battle.order(0);
                if(t==98)photo="sortie-escort";
                for(Soldier s:wall.artillery.men)if(s.gesture()==Motion.HAUL_EAST||s.gesture()==Motion.HAUL_WEST){
                    check(s.friendly()&&s.role!=2&&t>66,"improper escort");
                    hauling++;
                    if(railAt<0&&wall.cartZ()>held+4.8&&wall.cart!=null){
                        railAt=t;
                        int focus=Math.min(wall.z-10,wall.cart.getBlockZ()+4);
                        Vec3 view=wall.ground.required(wall.x+8,focus);
                        check(view.x>wall.x+7,"operator too close");
                        look(p,view,wall.cart.position().add(1.35,1.17,1.09));
                        closeup=true;
                        trace("SORTIE_RAIL t="+t+" pos="+s.position()+" hands="+hauling+" Z="+wall.cartZ());
                    }
                }
                if(railAt>=0&&t==railAt+8)photo="sortie-hands";
                if(railAt>=0&&t==railAt+16){
                    closeup=false;halted=wall.cartZ();stopAt=t;
                    battle.order(3);
                }
                if(stopAt>=0&&t>stopAt&&t<=stopAt+16){
                    check(wall.cartZ()==halted,"ram rolling without contact");
                    if(t==stopAt+16){
                        trace("SORTIE_HALT t="+t+" z="+halted);
                        battle.order(0);
                    }
                }
                if(t%80==0)trace("SORTIE_PUSH t="+t+" moved="+(wall.cartZ()-held)+" gate="+wall.hits());
                if(t>168)check(wall.cartZ()>held+1.5,"push jammed");
                if(wall.hits()<previous){
                    check(previous-wall.hits()<=46,"extra strikes");
                    previous=wall.hits();
                    if(!wall.opened&&oldHit<0){
                        oldHit=t;
                        look(p,wall.ground.required(wall.x+7,wall.z-13),
                            new Vec3(wall.x+.5,wall.y+3,wall.z-2));
                    }
                }
                if(oldHit>0&&t-oldHit==18)photo="sortie-impact";
                if(wall.opened){
                    check(hauling>=38&&stopAt>0&&t>stopAt+16,"no sustained push and recovery");
                    check(wall.hits()==0&&wall.cartZ()>=held+20.4&&wall.cart==null,"ram vanished prematurely");
                    trace("SORTIE_BREACH t="+t+" moved="+(wall.cartZ()-held)+" wallLost="+wall.damageToWall());
                    end(p);
                }
                return;
            }
            var d=wall.detail;
            check(!wall.opened,"gate lost before repair");
            if(t==33)photo="sortie-control";
            if(t==40)taps++;
            if(openedAt<0&&wall.port()){
                check(gap()==6&&d.dispatched>=2,"postern not actually open");
                openedAt=t;
                trace("SORTIE_OPEN troops="+d.dispatched+" aperture="+gap());
            }
            if(openedAt>=0){
                int elapsed=t-openedAt;
                if(elapsed==5)look(p,wall.ground.required(wall.x+1,wall.z+7),
                        new Vec3(wall.x-.9,wall.y+2.46,wall.z-.1));
                if(elapsed==28)photo="sortie-open";
                if(elapsed==61){
                    Vec3 control=wall.ladders.control();
                    look(p,control.add(1.85,0,1.11),control.add(0,1.47,0));
                }
            }
            if(openedAt>=0&&!wall.port()&&closedAt<0){
                check(gap()<2&&d.crossed>0,"no crossing before close "+d.crossed);
                closedAt=t;
                trace("SORTIE_CLOSE crossed="+d.crossed+" aperture="+gap()+" gate="+wall.hits());
            }
            if(closedAt>=0&&oldHit<0&&wall.hits()<wall.max){
                oldHit=wall.hits();taps++;
            }
            if(d.progress()==43)photo="sortie-shore";
            if(d.repaired&&patchedAt<0){
                check(wall.hits()>oldHit,"patch ineffective "+wall.hits()+" from "+oldHit);
                trace("SORTIE_SHORED before="+oldHit+" after="+wall.hits());
                patchedAt=t;previous=wall.hits();taps++;
            }
            if(patchedAt>=0&&t-patchedAt>43){
                check(wall.hits()<=previous&&d.progress()<0,"repair repeated");
                end(p);
            }
        }
        void settled(ServerPlayer p){
            Campaign c=checkWorld(p);
            check(c.battles==round+1&&SurveyEngines.field(p)==null&&c.encounter<0,"duplicate field");
            SurveyEngines.readBack();
            check(c.domain.siegeTrain.valid(c)&&c.domain.siegeTrain.defencePlan(1)==HOLD&&
                    c.domain.siegeTrain.assaultPlan()==BALANCED&&!c.domain.siegeTrain.fortified(1),"orders leaked");
            priorWall=Math.max(0,priorWall-damage);
            check(c.sites.get(1).wall==priorWall,"wall roll-forward");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"lost kit");
            for(BlockPos pos:changed)check(wall.level.getBlockState(pos).isAir(),"orphan "+pos);
            for(var actor:wall.level.getAllEntities())check(actor.isRemoved()||
                    !(actor instanceof Soldier||actor instanceof SiegeCart||actor.getTags().contains(Battle.MOUNT)),
                    "leftover actor");
            trace("SORTIE_RETURN guard="+guard+" wall="+priorWall+" hp="+gate+" restored="+changed.size());
            changed.clear();oldHit=-1;returned=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        Trial r=current;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial r,Consumer<ServerPlayer> task){
        SurveyTowns.drive(mc,p->{try{task.accept(p);}catch(RuntimeException|AssertionError e){r.fail(e);}});
    }
    private static void next(){age=0;stage++;}
    private static void restore(Minecraft mc){mc.options.hideGui=hidden;mc.options.setCameraType(camera);current=null;}
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial();age=sent=stage=0;hidden=mc.options.hideGui;camera=mc.options.getCameraType();
        }
        Trial r=current;
        if(++age>(stage==4?1250:280))r.fail(new AssertionError("stage "+stage));
        if(r.error!=null){trace("SORTIE_ERROR "+r.error);trace("SORTIE_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(stage){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{
                    if(!r.ready)return;
                    if(age==14)SurveyEngines.arsenal(mc,!r.guard,!r.guard);
                    if(age==29)capture(r.guard?"sortie-stores":"sortie-plan");
                    if(age==36){drive(mc,r,r::fight);next();}
                }
                case 2->{if(r.prepared&&age>=17){Net.send("fight",0,0);next();}}
                case 3->{
                    if(live(mc)){
                        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                        mc.getToasts().clear();drive(mc,r,r::start);next();
                    }
                }
                case 4->{
                    if(!live(mc))return;
                    mc.options.hideGui=r.closeup;
                    if(r.taps>sent){SurveyEngines.press(mc);sent++;}
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 5->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::settled);next();}
                }
                case 6->{
                    if(!r.returned)return;
                    if(!r.guard){
                        r.guard=true;r.ready=r.returned=r.prepared=r.exit=false;
                        stage=age=0;
                    }else{
                        trace("SORTIE_END escort=true ram=true postern=true repairs=true restored=true errors=0");
                        restore(mc);Survey.complete(mc);
                    }
                }
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}
