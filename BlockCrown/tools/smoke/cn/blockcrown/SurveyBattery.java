package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeBallistics;
import cn.blockcrown.sim.SiegeTrain;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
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

/** Isolate a real battery from moving ranks. The gunner and thrower retain
 * their AI, the real team's stock, casting solution and damage callbacks.
 * The two arrows in this drill actually fly and can miss. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyBattery {
    private static volatile Drill current;
    private static CameraType camera;
    private static boolean hidden;
    private static int stage,age;

    private static void check(boolean ok,String info){if(!ok)throw new AssertionError(info);}
    private enum Step { PULL, DRUM, DISARM, CAST, RELEASE, LAND }
    private static final class Drill {
        final String world=Survey.scratch;
        volatile String error,photo;
        volatile boolean prepared,active,exit,returned,rendered;
        private int stable,frames;
        private Vec3 observer;
        private Step step=Step.PULL;
        private ListTag bag;
        private int slot,battles,initial,stock,t0=-1,spent=-1,arrow=-1;
        private Battle battle;
        private Siege wall;
        private SiegeArtillery battery;
        private SiegeArtillery.Gun gun;
        private Soldier hand,thrower,target;
        private ItemStack held,shield,pike,buckler;
        private float health,before;
        private void fail(Throwable e){
            if(error==null)error=step+" "+e;
            active=false;
        }
        private Campaign state(ServerPlayer p){
            check("battery".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"not the scratch world");
            var c=CampaignData.get(p).state;
            check(c.seed==143748L,"unexpected seed");
            return c;
        }
        void prepare(ServerPlayer p){
            var c=state(p);
            check(c.time<120&&c.battles==0&&c.encounter<0,"not a fresh campaign");
            p.getInventory().setItem(6,new ItemStack(Items.BRICK,7));
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            c.time=110;c.troops=new int[]{6,0,0,0};c.gold=1850;c.morale=90;
            c.renown=80;c.cargo[0]=42;c.gear.worn=new int[]{3,3,2,2,0};
            c.career.realm=0;c.career.rank=6;
            var seat=c.sites.get(1);seat.wall=100;seat.lord=Dominion.HOLDER;
            seat.work=3;seat.watch=new int[]{6,6,4,0};
            c.command("siegeTrain",SiegeTrain.MAGAZINE,3);
            check(c.domain.siegeTrain.fortified(1),"no stores");
            var foe=Dominion.lord(c,4);foe.count=22;foe.camp=1;foe.x=c.x;foe.y=c.y;
            c.command("relieve",1,0);
            check(c.defence()==1,"relief");
            battles=c.battles;
            Net.sendView(p,c,0);prepared=true;
        }
        private void face(ServerPlayer p,Vec3 from,Vec3 to){
            Vec3 r=to.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-r.x,r.z)),
                    (float)-Math.toDegrees(Math.atan2(r.y,r.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        void place(ServerPlayer p){
            battle=field(p);check(battle!=null&&!battle.town&&p.level().dimension()==Battle.DIM,"no field");
            wall=(Siege)member(battle,"siege");check(wall.defending,"wrong side");
            battery=wall.artillery;
            for(var g:battery.guns)if(!g.own())gun=g;
            check(gun!=null&&gun.crew!=null&&gun.intact(),"missing enemy crewmember");
            initial=gun.ammo.left();stock=battery.enemyPots.left();
            check(initial>=2&&stock>0,"no stock");
            hand=gun.crew;
            for(Soldier s:battery.men){
                if(s==hand)continue;
                if(s.friendly()&&target==null&&s.role==0&&!s.parapet&&!s.captain())target=s;
                if(!s.friendly()&&thrower==null&&s.role<2&&!s.captain()&&!s.inside&&!wall.ladders.carrier(s))thrower=s;
                s.setNoAi(true);s.getNavigation().stop();
            }
            check(thrower!=null&&target!=null,"no isolated ranks");
            held=hand.getMainHandItem().copy();shield=hand.getOffhandItem().copy();
            pike=thrower.getMainHandItem().copy();buckler=thrower.getOffhandItem().copy();
            Vec3 eye=wall.ground.required(gun.rig.getBlockX()+1,gun.rig.getBlockZ()-6);
            observer=eye;
            face(p,eye,gun.rig.position().add(.69,1.05,0));
            check(p.distanceToSqr(hand)>18.2,"observer contested operator");
            trace("BATTERY_DEPLOY t="+wall.age+" crew="+hand.position()+" rig="+gun.rig.position()+" stock="+initial+"/"+stock);
            active=true;
        }
        private void scene(Minecraft mc){
            if(!active||rendered||mc.level==null||mc.player==null)return;
            // Looking south from the east battery, the left side of the
            // frame is east (+X). Do not wait on culled western sections.
            boolean present=mc.player.distanceToSqr(observer)<4;
            int built=0;
            for(int x=8;x<=40;x+=16)for(int h=1;h<=13;h+=12){
                var pos=new BlockPos(wall.x+x,wall.y+h,wall.z);
                if(!mc.level.hasChunkAt(pos))present=false;
                if(mc.levelRenderer.isChunkCompiled(pos))built++;
            }
            boolean drained=mc.levelRenderer.hasRenderedAllChunks();
            // Adjacent sections may be entirely hidden by a tower or
            // roof. In that case require an empty render queue instead.
            boolean ready=present&&frames>=12&&(built==6||drained&&built>=2);
            stable=ready?stable+1:0;
            if(++frames%45==15)trace("BATTERY_MESH frames="+frames+" present="+present+" built="+built+
                    " drained="+drained+" eye="+mc.player.position()+" camera="+observer);
            if(stable==6){
                trace("BATTERY_RENDERED frames="+frames+" built="+built+" queueEmpty="+drained+
                        " chunks="+mc.levelRenderer.countRenderedChunks());
                rendered=true;
            }
        }
        private void bolt(ServerPlayer p,Soldier man){
            var arrow=new Arrow(wall.level,p);
            Vec3 hit=man.getY()>=p.getY()+2?man.getBoundingBox().getCenter():man.position().add(0,1.24,0);
            Vec3 direction=hit.subtract(p.getEyePosition()).normalize();
            // Only the final segment is needed. No calls to hurt(), to the
            // damage event or to any of the operator's state transitions.
            arrow.setPos(hit.subtract(direction.scale(1.38)));
            arrow.setDeltaMovement(direction.scale(1.53));
            arrow.setBaseDamage(1.16);
            arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
            check(wall.level.addFreshEntity(arrow),"arrow rejected");
            health=man.getHealth();this.arrow=wall.age;
        }
        private void castSite(ServerPlayer p){
            hand.setNoAi(true);
            Vec3 at=wall.ground.required(wall.x+6,wall.z-19);
            Vec3 mark=wall.ground.required(wall.x+6,wall.z-13);
            Vec3 eye=wall.ground.required(wall.x-1,wall.z-17);
            battle.reposition(thrower,at,0);battle.reposition(target,mark,180);
            face(p,eye,at.add(0,1.23,.67));
            thrower.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            thrower.setNoAi(false);before=target.getHealth();
            check(thrower.hasLineOfSight(target)&&p.distanceToSqr(thrower)>18,"bad throwing line");
            trace("BATTERY_LANE at="+at+" target="+mark+" eye="+eye);
            step=Step.CAST;t0=arrow=-1;
        }
        private void hands(){
            check(ItemStack.matches(held,hand.getMainHandItem())&&ItemStack.matches(shield,hand.getOffhandItem()),"operating changed weapon");
            check(ItemStack.matches(pike,thrower.getMainHandItem())&&ItemStack.matches(buckler,thrower.getOffhandItem()),"casting changed weapon");
        }
        void watch(ServerPlayer p){
            if(p!=wall.hero)return;
            int t=wall.age;
            check(t<795&&field(p)==battle&&!wall.opened,"stalled t="+t+" gun="+gun.crew+" trigger="+gun.rig.tender()+
                    " shots="+battery.volleys+"/"+battery.enemyThrows+" cast="+thrower.gesture()+" target="+target.getHealth());
            hands();
            switch(step){
                case PULL->{
                    if(!rendered){
                        check(t<360,"wall sections have not finished drawing");
                        // Delay only the opening beat in this isolated drill.
                        // Never skip the actual pull, reload or interruption.
                        gun.seek=Math.max(gun.seek,t+SiegeBallistics.PULL+3);
                        break;
                    }
                    if(t0<0&&hand.gesture()==Motion.LANYARD){
                        t0=t;trace("BATTERY_PULL t="+t);
                    }
                    if(t0<0)break;
                    if(t-t0==6)photo="battery-cord";
                    if(t-t0<SiegeBallistics.PULL){
                        check(gun.ammo.left()==initial&&gun.rig.tender()==hand.getId()&&battery.volleys==0,"early shot");
                    }else{
                        check(battery.volleys==1&&gun.ammo.left()==initial-1&&gun.rig.stones()==initial-1,"missing release");
                        check(hand.gesture()==Motion.WINDLASS&&gun.rig.tender()==hand.getId(),"no crank");
                        spent=t;step=Step.DRUM;
                        trace("BATTERY_FIRE t="+t+" winding="+hand.getId());
                    }
                }
                case DRUM->{
                    int n=t-spent;
                    if(n==22)photo="battery-drum";
                    if(n<SiegeBallistics.RESET)check(hand.gesture()==Motion.WINDLASS&&gun.rig.tender()==hand.getId(),"lost crank");
                    else{
                        check(gun.rig.tender()==0&&hand.gesture()!=Motion.WINDLASS&&battery.gateHits==1,"winch or first impact");
                        step=Step.DISARM;t0=-1;
                    }
                }
                case DISARM->{
                    if(t0<0&&hand.gesture()==Motion.LANYARD)t0=t;
                    if(t0>=0&&t-t0==4)bolt(p,hand);
                    if(arrow>=0&&t-arrow>=5){
                        check(hand.getHealth()<health&&hand.isAlive()&&gun.rig.tender()==0&&hand.gesture()!=Motion.LANYARD&&
                            gun.ammo.left()==initial-1&&battery.volleys==1,"gun shot survived interruption");
                        trace("BATTERY_DROPPED t="+t+" hp="+hand.getHealth()+" stones="+gun.ammo.left());
                        castSite(p);
                    }
                }
                case CAST->{
                    if(t0<0&&thrower.gesture()==Motion.HURL)t0=t;
                    if(t0>=0&&t-t0==4)bolt(p,thrower);
                    if(arrow>=0&&t-arrow>=5){
                        check(thrower.getHealth()<health&&thrower.isAlive()&&thrower.gesture()!=Motion.HURL&&
                            battery.enemyPots.left()==stock&&battery.enemyThrows==0,"pot consumed on interruption");
                        trace("BATTERY_LOWER t="+t+" hp="+thrower.getHealth()+" pots="+stock);
                        battle.reposition(thrower,wall.ground.required(wall.x+6,wall.z-19),0);
                        step=Step.RELEASE;t0=-1;
                    }
                }
                case RELEASE->{
                    if(t0<0&&thrower.gesture()==Motion.HURL)t0=t;
                    if(t0<0)break;
                    if(t-t0==7)photo="battery-pot";
                    if(t-t0<SiegeBallistics.THROW)check(battery.enemyPots.left()==stock&&battery.enemyThrows==0,"premature pot");
                    else{
                        check(battery.enemyThrows==1&&battery.enemyPots.left()==stock-1&&battery.missiles.active()>0,"pot was not thrown");
                        step=Step.LAND;spent=t;
                        trace("BATTERY_THROW t="+t+" actor="+thrower.getId());
                    }
                }
                case LAND->{
                    if(t-spent==5)photo="battery-flight";
                    if(target.getHealth()<before&&t-spent>20){
                        check(battery.enemyThrows==1&&battery.volleys==1,"duplicate shot");
                        trace("BATTERY_CONTACT t="+t+" target="+before+" -> "+target.getHealth());
                        active=false;exit=true;
                    }
                }
            }
        }
        void verify(ServerPlayer p){
            var c=state(p);
            check(c.battles==battles+1&&field(p)==null&&c.encounter<0,"settlement");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            hands();
            check(gun.rig.tender()==0&&hand.gesture()!=Motion.WINDLASS&&thrower.gesture()!=Motion.HURL&&
                    battery.missiles.active()==0,"motion or projectile survived exit");
            for(var e:wall.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
                    e.getTags().contains(Battle.MOUNT)),"leftover "+e);
            returned=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void observe(TickEvent.PlayerTickEvent event){
        Drill d=current;
        if(d==null||!d.active||event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p))return;
        try{d.watch(p);}catch(RuntimeException|AssertionError e){d.fail(e);}
    }
    private static void drive(Minecraft mc,Drill d,Consumer<ServerPlayer> fn){
        SurveyTowns.drive(mc,p->{try{fn.accept(p);}catch(RuntimeException|AssertionError ex){d.fail(ex);}});
    }
    private static void next(){stage++;age=0;}
    private static void restore(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Drill();stage=age=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        var d=current;
        if(++age>(stage==3?900:340))d.fail(new AssertionError("timeout stage="+stage));
        if(d.error!=null){
            trace("BATTERY_ERROR "+d.error);trace("BATTERY_END errors=1");
            restore(mc);mc.stop();return;
        }
        try{
            switch(stage){
                case 0->{if(age>=15&&mc.screen instanceof CampaignScreen){drive(mc,d,d::prepare);next();}}
                case 1->{if(age>=18&&d.prepared){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
                    mc.getToasts().clear();drive(mc,d,d::place);next();
                }}
                case 3->{
                    d.scene(mc);
                    if(d.photo!=null){String name=d.photo;d.photo=null;capture(name);}
                    if(d.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==9&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,d,d::verify);next();}
                }
                case 5->{if(d.returned){
                    trace("BATTERY_END crank=true throw=true arrows=2 contacts=2 inventory=true cleanup=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError ex){d.fail(ex);}
    }
}
