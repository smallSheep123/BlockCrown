package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.BowShot;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;

/** One regular bowman on a hold order. Only the opposing swordsman's position
 * and single incoming blow are scripted. The AI must draw, defend and rearm. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveySkirmish {
    private static final int X=Realm.PLACES[0].bx()-3,Z=Realm.PLACES[0].bz()-170;
    private static volatile Trial current;
    private static int stage,age;
    private static boolean hidden,guard,cut,redraw;
    private static CameraType camera;
    private enum Part { NOCK, CLOSE, DEFEND, SWITCH, HIT, NEAR, AWAY, RETURN, ARROW }

    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Battle battle(ServerPlayer p){
        try{
            var slot=CampaignServer.class.getDeclaredField("FIELDS");slot.setAccessible(true);
            return (Battle)((Map<?,?>)slot.get(null)).get(p.getUUID());
        }catch(ReflectiveOperationException ex){throw new AssertionError("session",ex);}
    }
    private static final class Trial {
        final String world=Survey.scratch;
        volatile String failure;
        volatile boolean ready,running,done,returned;
        volatile int actor=-1;
        private Part part=Part.NOCK;
        private Soldier archer,rival;
        private Vec3 origin;
        private ItemStack bow;
        private ListTag bag;
        private int slot,battles,begin,contact,raised,armed,cutAt,left,stowed,nock=-1,released,arrows;
        private float hp,life;
        private boolean sawCut;

        void fail(Throwable ex){if(failure==null)failure=part+" "+ex;running=false;}
        void deploy(ServerPlayer p){
            check("skirmish".equals(System.getProperty("blockcrown.survey"))&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"not the skirmish scratch world");
            var c=CampaignData.get(p).state;
            check(c.seed==143748L,"wrong road seed");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            battles=c.battles;life=p.getHealth();
            c.troops=new int[]{0,0,1,0};c.time=105;c.paused=true;c.setFoot(X,Z,false);
            var band=c.parties.get(4);
            band.count=1;band.x=c.x;band.y=c.y+25./Terrain.SCALE;band.camp=-1;c.encounter=4;
            check(c.here<0&&c.defence()<0&&band.kind==1,"wrong encounter");
            Net.sendView(p,c,0);ready=true;
        }
        private void place(Soldier s,double d){
            s.getNavigation().stop();
            float yaw=s==rival?180:0;
            s.moveTo(origin.x,origin.y,origin.z+d,yaw,0);
            s.setYHeadRot(yaw);s.setYBodyRot(yaw);s.setDeltaMovement(Vec3.ZERO);
        }
        void arrange(ServerPlayer p){
            var field=battle(p);
            check(field!=null&&!field.town&&p.level().dimension()==Battle.DIM,"missing field");
            var level=p.serverLevel();
            var ground=new FieldGround(level,143748L);
            origin=ground.required(X+3,Z+4);
            for(var s:level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(55))){
                if(s.friendly())archer=s;else rival=s;
                s.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                s.getAttribute(Attributes.ARMOR).setBaseValue(0);
            }
            check(archer!=null&&archer.archery!=null&&rival!=null&&rival.role==0,"missing actors");
            rival.setNoAi(true);rival.nextStrike=Integer.MAX_VALUE;
            rival.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
            rival.setHealth(60);hp=rival.getHealth();
            place(archer,0);place(rival,16);archer.lane=0;
            bow=archer.getMainHandItem();
            check(bow.is(Items.BOW)&&archer.hasLineOfSight(rival),"no starting shot");
            bow.setHoverName(Component.literal("北道旧弓"));bow.setDamageValue(19);
            p.teleportTo(level,origin.x,origin.y,origin.z+5,0,0);
            field.order(3);
            Vec3 at=null;
            for(int offset:new int[]{4,-4,3,-3,2,-2}){
                var candidate=ground.exact(X+3+offset,Z+5,true);
                if(candidate!=null&&Math.abs(candidate.y-origin.y)<1.1){at=candidate;break;}
            }
            if(at==null)at=origin.add(1.1,0,-2.45);
            double dx=at.x-origin.x,dz=at.z-origin.z-1;
            p.teleportTo(level,at.x,at.y,at.z,(float)Math.toDegrees(Math.atan2(dx,-dz)),
                    (float)Math.toDegrees(Math.atan2(at.y-origin.y+.53,Math.hypot(dx,dz))));
            actor=archer.getId();begin=p.tickCount;running=true;
            trace("SKIRMISH_START actor="+actor+" range=16 hold=true camera="+at);
        }
        void observe(ServerPlayer p){
            int now=p.tickCount;
            check(now-begin<245&&archer.isAlive()&&rival.isAlive(),"timeout or dead actor");
            check(archer.unitClass()==2&&archer.role==2&&archer.distanceToSqr(origin)<.16&&
                    archer.archery.step==null,"lost role or station");
            boolean sword=archer.archery.sidearm(),using=archer.isUsingItem();
            var item=archer.getMainHandItem();
            if(sword)check(!using&&item.is(archer.equipped()?Items.STONE_SWORD:Items.WOODEN_SWORD),"false blade pose");
            else check(item==bow&&item.getDamageValue()==19&&item.getHoverName().getString().equals("北道旧弓"),"lost bow");
            if(part!=Part.RETURN&&part!=Part.ARROW)check(arrows==0,"shot during contact");
            switch(part){
                case NOCK -> {
                    if(using&&archer.getTicksUsingItem()>=9){
                        trace("SKIRMISH_APPROACH held="+archer.getTicksUsingItem());
                        place(rival,2);contact=now;part=Part.CLOSE;
                    }
                }
                case CLOSE -> {
                    check(now-contact<=7&&!sword,"no immediate bow guard");
                    if(archer.gesture()==Motion.GUARD){
                        check(!using&&archer.drawnAt<0,"kept draw");
                        raised=now;part=Part.DEFEND;
                    }
                }
                case DEFEND -> {
                    check(!using&&!sword&&archer.gesture()==Motion.GUARD,"lost guard");
                    if(now-raised<4)return;
                    float before=archer.getHealth();
                    check(archer.hurt(rival.damageSources().mobAttack(rival),4f),"incoming hit rejected");
                    float damage=before-archer.getHealth();
                    trace("SKIRMISH_GUARD age="+(now-raised)+" raw=4 damage="+damage);
                    check(Math.abs(damage-2.48f)<.02f,"guard failed or absolute immunity");
                    part=Part.SWITCH;
                }
                case SWITCH -> {
                    check(!using&&now-raised<=20,"did not draw sword");
                    if(!sword)return;
                    check(now-raised>=10&&archer.marked==null,"instant swing");
                    armed=now;part=Part.HIT;
                    trace("SKIRMISH_BLADE delay="+(armed-raised)+" item="+item);
                }
                case HIT -> {
                    check(sword&&now-armed<45,"never struck");
                    if(archer.marked==rival){
                        check(archer.gesture()==Motion.CUT||archer.gesture()==Motion.REVERSE,"not a cut");
                        sawCut=true;
                    }
                    if(rival.getHealth()==hp)return;
                    float damage=hp-rival.getHealth();
                    check(sawCut&&damage>2.5f&&damage<=5.01f&&now-armed>=14,"bad sword hit "+damage);
                    trace("SKIRMISH_CUT damage="+damage+" elapsed="+(now-armed));
                    hp=rival.getHealth();cutAt=now;place(rival,3.1);part=Part.NEAR;
                }
                case NEAR -> {
                    check(sword&&hp==rival.getHealth(),"flicker or duplicate hit");
                    if(now-cutAt>=12){place(rival,16);left=now;part=Part.AWAY;}
                }
                case AWAY -> {
                    check(!using&&now-left<=32&&hp==rival.getHealth(),"bad separation");
                    if(sword)return;
                    check(now-left>=20,"early stow");
                    trace("SKIRMISH_STOW clear="+(now-left)+" original=true wear="+item.getDamageValue());
                    stowed=now;part=Part.RETURN;
                }
                case RETURN -> {
                    check(!sword&&now-stowed<=50,"no return to archery");
                    if(using&&nock<0)nock=now;
                    if(arrows==0)return;
                    check(arrows==1&&nock>stowed&&now-nock>=BowShot.DRAW&&archer.gesture()==Motion.LOOSE,"stale draw");
                    released=now;part=Part.ARROW;
                }
                case ARROW -> {
                    check(arrows==1&&now-released<=16,"missed after rearm");
                    if(hp==rival.getHealth())return;
                    check(hp>rival.getHealth()&&!sword&&p.serverLevel().getEntitiesOfClass(ItemEntity.class,
                            archer.getBoundingBox().inflate(3)).isEmpty(),"lost kit");
                    trace("SKIRMISH_HIT held="+(released-nock)+" flight="+(now-released)+" damage="+(hp-rival.getHealth()));
                    running=false;done=true;
                }
            }
        }
        void confirm(ServerPlayer p){
            var c=CampaignData.get(p).state;
            check(p.level()==p.getServer().overworld()&&battle(p)==null&&life==p.getHealth()&&
                    !p.getPersistentData().contains(Battle.BACKUP)&&c.battles==battles+1&&c.encounter<0&&
                    p.getInventory().selected==slot&&bag.equals(p.getInventory().save(new ListTag())),"return failed");
            returned=true;
        }
    }
    @SubscribeEvent public static void arrow(EntityJoinLevelEvent event){
        var t=current;
        if(t!=null&&t.running&&!event.getLevel().isClientSide&&event.getEntity() instanceof Arrow a&&a.getOwner()==t.archer)
            t.arrows++;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var t=current;
        if(t==null||!t.running||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{t.observe(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}
    }
    private static void server(Minecraft mc,Trial t,Consumer<ServerPlayer> fn){
        SurveyTowns.drive(mc,p->{try{fn.accept(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}});
    }
    private static void nextStage(){stage++;age=0;}
    private static void restore(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial();age=stage=0;guard=cut=redraw=false;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        var t=current;
        if(++age>(stage==3?330:150))t.failure="timeout stage="+stage+" test="+t.part;
        if(t.failure!=null){
            trace("SKIRMISH_ERROR "+t.failure);trace("SKIRMISH_END errors=1");
            restore(mc);mc.stop();return;
        }
        switch(stage){
            case 0 -> {if(age>=8&&mc.screen instanceof CampaignScreen){server(mc,t,t::deploy);nextStage();}}
            case 1 -> {if(t.ready&&age>=6){Net.send("fight",0,0);nextStage();}}
            case 2 -> {
                if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;mc.getToasts().clear();
                    server(mc,t,t::arrange);nextStage();
                }
            }
            case 3 -> {
                if(!live(mc))return;
                if(t.actor>=0&&mc.level.getEntity(t.actor) instanceof Soldier s){
                    int action=s.gesture();float frame=s.gestureTime(s.tickCount);
                    if(!guard&&action==Motion.GUARD&&frame>=4){capture("skirmish-guard");guard=true;}
                    if(!cut&&(action==Motion.CUT||action==Motion.REVERSE)&&frame>=8){capture("skirmish-cut");cut=true;}
                    if(cut&&!redraw&&s.isUsingItem()&&s.getTicksUsingItem()>=16){capture("skirmish-redraw");redraw=true;}
                }
                if(t.done){mc.options.hideGui=hidden;Net.send("open",0,0);nextStage();}
            }
            case 4 -> {
                if(age==5&&live(mc))Net.send("open",0,0);
                if(mc.screen instanceof CampaignScreen){server(mc,t,t::confirm);nextStage();}
            }
            case 5 -> {
                if(t.returned){
                    trace("SKIRMISH_END guard=true cut=true rearmed=true restored=true photos="+guard+"/"+cut+"/"+redraw+" errors=0");
                    restore(mc);Survey.complete(mc);
                }
            }
        }
    }
}
