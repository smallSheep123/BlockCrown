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

/** Scratch only. Select real groups and mark real enemies through the client's H and J mappings. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyInterception {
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
            check("intercept".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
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
            c.troops=new int[]{1,4,0,3};c.company.issued=c.company.contracts=15;
            c.setFoot(X,Z,false);
            var foe=Dominion.lord(c,0);
            foe.count=6;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
            c.encounter=c.parties.indexOf(foe);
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
            int k=0;
            for(var s:men){
                s.getNavigation().stop();s.setNoAi(true);
                if(!s.friendly()){
                    if(s.role<2&&target==null)target=s;
                    else battle.reposition(s,at(24,23+k++),180);
                }else if(s.role==0){
                    guest=s;s.auxiliary=true;
                    battle.reposition(s,at(-14,-8),0);
                }else if(s.role==1){
                    battle.reposition(s,at(5+foot.size()*2,-6),0);foot.add(s);
                }else if(s.role==3){
                    battle.reposition(s,at(9+horse.size()*3,-9),0);horse.add(s);
                }
            }
            check(foot.size()==4&&horse.size()==3&&guest!=null&&target!=null,"missing ranks");
            check(!battle.commands(guest),"other command");
            target.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(160);
            target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            target.setHealth(160);
            aim(p,0,12);
            battle.order(FieldOrders.STOP);
            live=true;
        }
        private Soldier target,guest;
        private final ArrayList<Soldier> foot=new ArrayList<>(),horse=new ArrayList<>();
        private FieldIntercept pursuit;
        private boolean marked;
        private void aim(ServerPlayer p,int x,int z){
            battle.reposition(target,at(x,z),180);
            face(p,at(0,-8),target.getBoundingBox().getCenter());
            check(p.hasLineOfSight(target),"no sight to "+target.position());
        }
        private void advance(){stage++;atStage=t;}
        private void tap(String name){check(key==null,"unsent command "+key);key=name;advance();}
        private int selected(){return (int)member(battle,"selected");}
        private FieldIntercept dispatch(){
            var flag=(FieldPennant)member(battle,"pennant");
            return flag==null?null:(FieldIntercept)member(flag,"pursuit");
        }
        private int size(int g){return pursuit==null?0:pursuit.size(g);}
        private void shieldLine(ServerPlayer p){
            battle.order(FieldOrders.STOP);
            for(int i=0;i<foot.size();i++){
                var s=foot.get(i);
                s.lane=i<2?-6+2*i:4+2*(i-2);
                battle.reposition(s,at((int)s.lane,-5),0);
            }
            aim(p,0,2);
            battle.order(2);
        }
        void tick(ServerPlayer p){
            int wait=++t-atStage;
            check(field(p)==battle&&p.level()==ground.level,"premature exit");
            check(wait<210,"stalled group="+selected()+" detail="+size(1)+"/"+size(3)+" health="+target.getHealth()+
                " sight="+p.hasLineOfSight(target)+" hud="+hud);
            check(!battle.commands(guest)&&!battle.intercepting(guest)&&!battle.intercepting(target),"unauthorised");
            switch(stage){
                case 0->{
                    if(battle.time()<55)return;
                    for(var s:foot)s.setNoAi(false);
                    for(var s:horse)s.setNoAi(false);
                    tap("group");
                }
                case 1->{if(selected()==1&&wait>=5)tap("signal");}
                case 2->{
                    pursuit=dispatch();
                    if(wait<20||pursuit==null)return;
                    check(pursuit.dispatched==0&&size(1)==0,"broke ceasefire");
                    battle.order(0);
                    tap("signal");
                }
                case 3->{
                    if(size(1)!=2||wait<15||hud==null||!hud.order().contains("截击"))return;
                    check(size(3)==0&&pursuit.dispatched==1&&horse.stream().allMatch(s->s.hand.cease),"borrowed riders");
                    trace("INTERCEPT_CALL t="+t+" team="+size(1)+" order="+hud.order());
                    tap("signal");
                }
                case 4->{
                    if(pursuit.recalled!=1||wait<20)return;
                    check(size(1)==0&&foot.stream().allMatch(s->battle.fieldOrder(s)==0),"recall");
                    shieldLine(p);advance();
                }
                case 5->{if(wait>=10)tap("signal");}
                case 6->{
                    if(size(1)!=2)return;
                    check(foot.stream().allMatch(s->battle.standingOrder(s)==2)&&
                        foot.stream().filter(s->battle.fieldOrder(s)==2).count()==2,"lost shield wall");
                    if(!marked&&wait>=24){
                        photo="intercept-line";marked=true;
                        trace("INTERCEPT_RANK t="+t+" held=2 dispatched=2 original=wall");
                    }
                    if(!marked||pursuit.contacts==0||target.getHealth()>=160||photo!=null)return;
                    trace("INTERCEPT_BLOW t="+t+" contacts="+pursuit.contacts+" hp="+target.getHealth());
                    tap("order");
                }
                case 7->{
                    if(size(1)!=0||wait<8)return;
                    battle.order(FieldOrders.STOP);
                    aim(p,13,12);
                    tap("group");
                }
                case 8->{if(wait>4&&selected()==2)tap("group");}
                case 9->{
                    if(selected()!=3||wait<6)return;
                    check(horse.stream().allMatch(Soldier::isPassenger),"missing mounts");
                    battle.order(0);
                    tap("signal");
                }
                case 10->{
                    if(size(3)!=1||wait<5)return;
                    check(horse.stream().filter(battle::intercepting).count()==1&&foot.stream().allMatch(s->s.hand.cease),"mixed detachments");
                    trace("INTERCEPT_RIDER t="+t+" selected="+selected()+" total="+pursuit.dispatched);
                    battle.order(FieldOrders.STOP);
                    check(size(3)==0&&horse.stream().allMatch(s->s.hand.cease),"recall rider");
                    guest.auxiliary=false;live=false;exit=true;
                }
            }
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==round+1&&c.encounter<0,"settled twice");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");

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
        if(r.error!=null){trace("INTERCEPT_ERROR "+r.error);trace("INTERCEPT_END errors=1");restore(mc);mc.stop();return;}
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
                    trace("INTERCEPT_END input=true authority=true recall=true shield=true contact=true riding=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
