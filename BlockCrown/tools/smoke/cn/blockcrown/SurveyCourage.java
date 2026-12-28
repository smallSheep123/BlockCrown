package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Live casualty shocks and regroup orders in one disposable open field. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyCourage {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int scene,age;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        volatile String photo,error,key;
        volatile boolean live,exit,prepared,back,shift;
        volatile Net.Field hud;
        private ListTag bag;
        private int slot,round,t,stage,atStage;
        private Battle battle;
        private FieldGround ground;
        private static final int X=7025,Z=5236;
        void fail(Throwable e){if(error==null)error="stage="+stage+" t="+t+" "+e;live=false;}
        void checkWorld(ServerPlayer p){
            check("courage".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"not a fresh drill world");
        }
        void prepare(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            round=c.battles;slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            check(c.seed==143748&&round==0&&c.encounter<0,"unexpected ledger");
            c.renown=85;c.morale=90;c.gold=1850;c.cargo[0]=50;c.gear.worn=new int[]{3,3,2,2,0};c.paused=true;
            c.troops=new int[]{4,5,0,0};c.company.issued=c.company.contracts=15;
            c.setFoot(X,Z,false);c.morale=28;
            var foe=Dominion.lord(c,0);
            foe.count=12;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
            c.war.nations[foe.faction].morale=28;
            c.encounter=c.parties.indexOf(foe);
            check(c.enemyWing()==null&&c.career.support(c)==0,"unexpected support");
            valour=c.honour.value(c,Honour.VALOUR);
            Net.sendView(p,c,0);prepared=true;
        }
        private Vec3 at(int dx,int dz){return ground.required(X+dx,Z+dz);}
        private void face(ServerPlayer p,Vec3 from,Vec3 to){
            var d=to.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        @SuppressWarnings("unchecked")
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"missing battle");
            ground=new FieldGround(p.serverLevel(),143748);
            var men=(List<Soldier>)member(battle,"men");
            nerve=(FieldNerve)member(battle,"courage");
            check(nerve!=null&&men.size()==21,"not an open field");
            int k=0;
            for(var s:men){
                s.getNavigation().stop();s.setNoAi(true);
                int dir=s.friendly()?-1:1;
                var side=s.friendly()?ours:foes;
                Vec3 place;
                if(!s.captain()&&s.role<2&&side.size()<4){
                    int rank=side.size();
                    place=at((rank%2==0?-1:1)*(rank<2?1:3),dir*(rank<2?1:5));side.add(s);
                    if(rank>=2){
                        s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(140);
                        s.setHealth(140);
                    }
                }else place=at(21+k++%5*2,dir*(14+k/5*3));
                battle.reposition(s,place,dir>0?180:0);
            }
            check(ours.size()==4&&foes.size()==4,"not enough line infantry");
            face(p,at(-13,0),at(0,0).add(0,1,0));
            shift=true;live=true;
        }
        private FieldNerve nerve;
        private int valour;
        private final ArrayList<Soldier> ours=new ArrayList<>(),foes=new ArrayList<>();
        private double away(ArrayList<Soldier> side){
            return Math.max(side.get(2).distanceToSqr(side.get(2).station),side.get(3).distanceToSqr(side.get(3).station));
        }
        private void strike(Soldier fallen,Soldier attacker){
            fallen.hurt(attacker.damageSources().mobAttack(attacker),500);
            check(!fallen.isAlive()&&fallen.getHealth()<=0,"hit absorbed by "+fallen);
        }
        private void checkLoss(){
            check(nerve.fallen(true)==2&&nerve.fallen(false)==2,"rout counted as a casualty");
            for(int i=2;i<4;i++)check(ours.get(i).isAlive()&&foes.get(i).isAlive(),"false casualty");
        }
        private void advance(){stage++;atStage=t;}
        private void tap(String name){check(key==null,"unsent command "+key);key=name;advance();}
        private int selected(){return (int)member(battle,"selected");}
        void tick(ServerPlayer p){
            int wait=++t-atStage;
            check(field(p)==battle&&p.level()==ground.level,"premature exit");
            check(wait<200,"movement="+nerve.moving(true)+"/"+nerve.moving(false)+" waves="+nerve.waves+
                " attempts="+nerve.attempts+" paths="+nerve.paths+" travel="+away(ours)+"/"+away(foes)+" hud="+hud);
            if(stage>=2)checkLoss();
            switch(stage){
                case 0->{
                    if(battle.time()<132||!p.isShiftKeyDown())return;
                    check(nerve.waves==0&&nerve.paths==0&&nerve.finished==0,"idle work");
                    for(int i=2;i<4;i++){
                        check(battle.fieldOrder(ours.get(i))==0,"not a free line");
                        ours.get(i).setNoAi(false);foes.get(i).setNoAi(false);
                    }
                    for(int i=0;i<2;i++){
                        strike(ours.get(i),foes.get(2));
                        strike(foes.get(i),ours.get(2));
                    }
                    advance();
                }
                case 1->{
                    if(nerve.moving(true)<1||nerve.moving(false)<1)return;
                    checkLoss();
                    check(nerve.moving(true)<=2&&nerve.moving(false)<=3,"entire line fled");
                    trace("COURAGE_BREAK t="+t+" home="+nerve.moving(true)+" away="+nerve.moving(false)+
                        " ledger="+nerve.fallen(true)+"/"+nerve.fallen(false));
                    advance();
                }
                case 2->{
                    if(wait<12||away(ours)<2.25||away(foes)<2.25||hud==null||!hud.task().contains("回撤"))return;
                    check(nerve.moving(true)>0&&nerve.moving(false)>0,"ended before steps");
                    trace("COURAGE_STEPS t="+t+" home="+Math.sqrt(away(ours))+" away="+Math.sqrt(away(foes))+
                        " task="+hud.task());
                    photo="courage-line";tap("order");
                }
                case 3->{
                    if(battle.fieldOrder(ours.get(2))!=FieldOrders.STOP)return;
                    check(nerve.calls>0&&nerve.moving(true)==0&&nerve.moving(false)>0,"G affected another army");
                    shift=false;advance();
                }
                case 4->{
                    if(nerve.moving(false)!=0||p.isShiftKeyDown()||photo!=null)return;
                    check(ours.get(2).hand.cease&&!foes.get(2).hand.cease,"stop leaked");
                    if(foes.get(2).opponent==null&&foes.get(3).opponent==null)return;
                    check(nerve.waves==2&&nerve.finished>nerve.calls&&nerve.longest>=2.25,"missing natural regroup");
                    trace("COURAGE_RETURN t="+t+" waves="+nerve.waves+" paths="+nerve.paths+" attempts="+nerve.attempts+
                        " recalls="+nerve.calls+" finished="+nerve.finished+" enemyActive=true");
                    tap("order");
                }
                case 5->{
                    if(battle.fieldOrder(ours.get(2))!=0)return;
                    var c=CampaignData.get(p).state;
                    check(c.honour.value(c,Honour.VALOUR)==valour,"fallback spent valour");
                    live=false;exit=true;
                }
            }
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==round+1&&c.encounter<0,"settled twice");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            int opponents=Dominion.lord(c,0).count;
            check(c.count()==7&&opponents==10,"extra casualties home="+c.count()+" away="+opponents);
            int finalValour=c.honour.value(c,Honour.VALOUR);
            check(finalValour==valour-2,"withdraw only once "+valour+" -> "+finalValour);
            trace("COURAGE_RECEIPT home="+c.count()+" away="+opponents+" valour="+valour+" -> "+finalValour);
            for(var e:ground.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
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
    private static void press(Minecraft mc,String binding){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+binding)){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("missing mapping "+binding);
    }
    private static void next(){scene++;age=0;}
    private static void restore(Minecraft mc){
        mc.options.keyShift.setDown(false);mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial();age=scene=0;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(scene==3?1200:360))r.fail(new AssertionError("client stage "+scene));
        if(r.error!=null){trace("COURAGE_ERROR "+r.error);trace("COURAGE_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(scene){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=20&&r.prepared){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%15==0)mc.getToasts().clear();
                    var hud=member(ClientEvents.class,"ribbon");
                    if(hud!=null)r.hud=(Net.Field)member(hud,"state");
                    mc.options.keyShift.setDown(r.shift);
                    if(r.key!=null){var k=r.key;r.key=null;press(mc,k);}
                    if(r.photo!=null){var k=r.photo;r.photo=null;capture(k);}
                    if(r.exit){mc.options.keyShift.setDown(false);Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    trace("COURAGE_END both=true physical=true orders=true loss=true honour=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
