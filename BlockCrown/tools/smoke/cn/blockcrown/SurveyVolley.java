package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalWatch;
import cn.blockcrown.sim.Realm;
import net.minecraft.world.level.GameType;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;
import java.util.Map;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;

/** The same 30 -> 35 merchant, once hove to and once turning under full
 * sail across the line. Replay an unopened, saved encounter. The observer
 * reads the actual fight on the server thread, never moves or hits a ship. */
final class SurveyVolley {
    private static int phase,age,ticks,serial,round,helm,shots,loads,exits,lastShot;
    private static int camera,look,offTarget,corrected;
    private static int firstPass,firstMerchant,firstMiss,firstHit;
    private static volatile int now,pass,shielded,damaged,miss,hit;
    private static volatile boolean listening;
    private static int lastHP,lastCargo,lastEnemy;
    private static ServerPlayer observer;
    private static NavalDuel battle;
    private static final Consumer<TickEvent.ServerTickEvent> MONITOR=SurveyVolley::track;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static CompoundTag atSea;
    private static ListTag items;
    private static Vec3 home;
    private static GameType oldMode;
    private static boolean hidden;
    private static CameraType view;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void step(int n){phase=n;age=0;}
    private static Campaign campaign(Minecraft mc){
        if(!(mc.screen instanceof CampaignScreen page))return null;
        try{
            var field=CampaignScreen.class.getDeclaredField("c");field.setAccessible(true);
            return (Campaign)field.get(page);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> action){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                check("volley".equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch),"outside Survey world");
                action.accept(p);
            }catch(Throwable ex){error=ex;}finally{pending=false;}
        });
    }
    private static CompoundTag saved(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        var tag=data.save(new CompoundTag());var b=CampaignData.load(tag.copy()).state;
        check(b.mission.valid(b)&&b.naval.valid(b)&&b.roster.valid(b)&&b.seed==c.seed&&c.time==b.time&&
            c.gold==b.gold&&c.encounter==b.encounter&&c.mission.serial==b.mission.serial&&c.random==b.random&&
            c.naval.receipt().equals(b.naval.receipt())&&c.naval.hp()==b.naval.hp(),"save drift");
        for(int id=3;id<=4;id++)check(c.naval.traffic.remembers(id)==b.naval.traffic.remembers(id)&&
            c.naval.traffic.purse(id)==b.naval.traffic.purse(id),"wrong ledger "+id);
        loads++;return tag;
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.seed==143748&&c.time==60&&c.gold==200&&c.count()==3&&c.naval.boat()==0&&c.encounter<0&&
            p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.getServer().isSingleplayerOwner(p.getGameProfile()),"not a new isolated campaign");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.here==30&&c.paused,"no port");
        data.setDirty();Net.sendView(p,c,0);
        trace("VOLLEY_START seed="+c.seed+" port="+c.here+" cash="+c.gold+" at="+c.time);
    }
    private static Object read(Class<?> owner,String name,Object instance)throws ReflectiveOperationException{
        var key=owner.getDeclaredField(name);
        key.setAccessible(true);
        return key.get(instance);
    }
    private static void reset(){
        if(listening)MinecraftForge.EVENT_BUS.unregister(MONITOR);
        listening=false;observer=null;battle=null;
    }
    private static void watch(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(!listening&&c.mission.type==FieldMission.NAVAL&&c.mission.serial==serial&&
            c.naval.escort()&&c.naval.contact()==-1&&c.naval.fleet.manned(c)==0&&
            c.naval.hp()==96&&c.count()==3&&c.time==74,"wrong convoy: "+c.message);
        if(round==0)atSea=saved(p);
        observer=p;pass=shielded=damaged=miss=hit=now=0;
        lastHP=96;lastCargo=FREIGHT;lastEnemy=84;
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,TickEvent.ServerTickEvent.class,MONITOR);
        listening=true;
    }
    private static void track(TickEvent.ServerTickEvent event){
        if(event.phase!=TickEvent.Phase.END||observer==null||error!=null||observer.level().dimension()!=Battle.DIM)return;
        try{
            if(battle==null){
                if(!(observer.getVehicle() instanceof NavalShip))return;
                Object b=((Map<?,?>)read(CampaignServer.class,"FIELDS",null)).get(observer.getUUID());
                if(b==null)return;
                Object operation=read(Battle.class,"operation",b);
                Object shipfight=read(FieldOperation.class,"naval",operation);
                battle=(NavalDuel)read(NavalOperation.class,"duel",shipfight);
                check(!battle.raiderHeavy()&&battle.escorts()==0&&battle.merchant.hp()==FREIGHT,"naval mismatch");
            }
            var d=battle;
            int t=d.now();
            if(t<=now)return;
            for(var v:d.bolts())if(v.source()==RAIDER&&v.target()==MERCHANT&&pass==0){
                double f=(t-v.launched())/(double)v.flight();
                if(round==0&&f>.30&&d.own.contains(v.x(f),v.z(f),.35)){
                    double y=v.height(f);
                    check(y>2&&y<8.96&&d.own.trim()<.14&&d.own.hp()==lastHP,"wrong overhead");
                    pass=t;
                    trace("VOLLEY_CLEAR t="+t+" y="+y+" own="+lastHP+" trim="+d.own.trim());
                }
            }
            for(Signal e:d.events()){
                var v=e.shot();
                if(v==null||e.kind()!=Event.HIT&&e.kind()!=Event.MISS)continue;
                trace("VOLLEY_EVENT round="+round+" t="+t+" shot="+v.source()+"->"+v.target()+
                    " result="+e.kind()+" vessel="+e.ship()+" y="+(e.kind()==Event.HIT?v.height(e.fraction()):0)+
                    " hp="+d.own.hp()+"/"+d.merchant.hp()+"/"+d.foe.hp()+" rig="+e.rigging());
                if(v.source()==RAIDER&&v.target()==MERCHANT&&e.kind()==Event.HIT){
                    if(round==0){
                        check(pass>0&&t>pass&&e.ship()==MERCHANT&&d.own.hp()==lastHP&&
                            lastCargo-d.merchant.hp()==19,"bolt did not reach the merchant");
                        damaged=t;
                    }else{
                        check(e.ship()==OWN&&e.rigging()&&v.height(e.fraction())>3.25&&
                            d.own.trim()>.95&&lastHP-d.own.hp()==16&&lastCargo==d.merchant.hp()&&
                            lastCargo==FREIGHT,"no true interception");
                        shielded=t;
                    }
                }
                if(v.source()==OWN){
                    check(v.aim()==NavalWatch.HULL&&v.target()==RAIDER,"not a physical aimed shot");
                    if(e.kind()==Event.MISS){
                        check(lastEnemy==d.foe.hp(),"miss hurt ship");
                        if(miss==0)miss=t;
                    }else{
                        check(miss>0&&t>miss&&d.foe.hp()<lastEnemy,"wrong target or first shot not wide");
                        hit=t;
                    }
                }
            }
            lastHP=d.own.hp();lastCargo=d.merchant.hp();lastEnemy=d.foe.hp();now=t;
        }catch(Throwable ex){error=ex;}
    }
    private static void cleared(ServerPlayer p){
        reset();
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.position().distanceTo(home)<.3&&p.gameMode.getGameModeForPlayer()==oldMode&&
            items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,
            "failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor");
        check(c.naval.victories()==0&&c.naval.defeats()==1&&c.naval.returning()&&
            c.naval.hp()==lastHP&&c.naval.transport()==lastCargo,"withdrawal did not conserve hull "+lastHP+" / "+c.naval.hp()+" "+c.naval.receipt());
        saved(p);
        if(round==0){
            var copy=CampaignData.load(atSea.copy());
            check(copy.state.mission.serial==serial&&copy.state.naval.hp()==96&&copy.state.time==74,"wrong checkpoint");
            p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),copy);
            check(CampaignData.get(p)==copy,"could not restore checkpoint");
            copy.setDirty();Net.sendView(p,copy.state,0);
        }
    }
    private static void press(Minecraft mc,String action){
        for(KeyMapping key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+action)){
            check(!key.isUnbound(),"unbound "+action);KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("mapping missing "+action);
    }
    private static void buy(Campaign c,int op){
        Naval.Offer quote=c.naval.offer(c,op);
        check(quote.enabled(),"quote "+op+" "+quote.block());
        Net.send("naval",op,quote.stamp());
    }
    private static NavalShip ship(Minecraft mc,int kind){
        for(Entity e:mc.level.entitiesForRendering())if(e instanceof NavalShip s&&!s.isRemoved()&&s.kind()==kind)return s;
        return null;
    }
    private static void focus(Minecraft mc,boolean restore){
        if(mc.options.keySprint.isDown())mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(false);mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
        if(mc.player!=null&&mc.getCameraEntity()!=mc.player)mc.setCameraEntity(mc.player);
        mc.options.setCameraType(restore&&view!=null?view:CameraType.FIRST_PERSON);
        mc.options.hideGui=restore&&hidden;
    }
    private static void camera(Minecraft mc,Vec3 eye,Vec3 center){
        var stand=new ArmorStand(mc.level,eye.x,eye.y,eye.z);
        Vec3 to=center.subtract(stand.getEyePosition());
        stand.setYRot(stand.yRotO=(float)toDegrees(atan2(-to.x,to.z)));
        stand.yHeadRot=stand.yHeadRotO=stand.getYRot();
        stand.setXRot(stand.xRotO=(float)toDegrees(atan2(-to.y,to.horizontalDistance())));
        stand.xo=eye.x;stand.yo=eye.y;stand.zo=eye.z;
        mc.options.hideGui=true;
        mc.setCameraEntity(stand);
    }
    private static void line(Minecraft mc,NavalShip flagship,NavalShip raider,NavalShip trader,int t){
        // With the sail set or lowered, the two ship axes and the
        // gun's line are left intact. Only a local spectator looks on.
        if(camera==0){
            Vec3 path=trader.position().subtract(raider.position()).normalize();
            Vec3 center=flagship.position().add(0,NavalShip.DECK+4,0);
            Vec3 side=new Vec3(path.z,0,-path.x);
            camera(mc,center.add(side.scale(18.5)).add(path.scale(4)).add(0,3,0),center);
            camera=1;
        }else if(camera==1&&t>=(round==0?176:178)){
            var bolt=ship(mc,NavalShip.BOLT);
            if(bolt!=null){
                capture(round==0?"volley-over":"volley-oncoming");
                trace("VOLLEY_TRACK round="+round+" t="+t+" above="+(bolt.getY()-flagship.getY()-NavalShip.DECK));
                camera=2;
            }
        }else if(camera==2&&round==1&&shielded>0&&t>=shielded+4){
            capture("volley-rig");camera=3;
        }else if(camera==2&&round==0&&damaged>0&&t>=damaged+4){
            capture("volley-passed");camera=3;
        }
    }
    private static void field(Minecraft mc){
        if(!live(mc))return;
        var own=ship(mc,OWN);var enemy=ship(mc,RAIDER);var tender=ship(mc,MERCHANT);
        if(own==null||enemy==null||tender==null||mc.player.getVehicle()!=own||own.enemyMax()==0)return;
        if(++helm==1)mc.getToasts().clear();
        int t=now;
        // Actual remappable passenger controls, measured in server ticks.
        mc.options.keyDown.setDown(round==0&&t<135);
        mc.options.keyRight.setDown(round==1&&t<102);
        mc.options.keyUp.setDown(round==1&&t<130);
        if(t>=149&&t<=204){line(mc,own,enemy,tender,t);return;}
        if(t<205)return;
        if(camera<4){
            check(camera==3,"did not observe a real projectile camera="+camera+" t="+t);
            focus(mc,false);camera=4;
        }
        if(round==0&&hit==0){
            // One manually aimed miss. Re-lay the gun on the real hull.
            mc.options.keyJump.setDown(true);
            Vec3 target=enemy.position().add(0,NavalShip.DECK+.52,0).subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)(toDegrees(atan2(-target.x,target.z))+(miss==0?16:0)));
            mc.player.setXRot((float)toDegrees(atan2(-target.y,target.horizontalDistance())));
            if(own.aim()==NavalWatch.HULL&&t>=214){
                if(++look>=6&&offTarget==0){capture("volley-wide");offTarget=t;}
                if(miss>0&&corrected==0&&t>=miss+15){capture("volley-aim");corrected=t;}
                if(own.fire()&&t>=lastShot+12&&offTarget>0&&t>=offTarget+3&&(miss==0||corrected>0)){
                    press(mc,"bash");lastShot=t;shots++;
                }
            }
        }else{
            mc.options.keyJump.setDown(false);
            if(round==0&&t<hit+10)return;
            if(++exits==1){
                if(round==0)capture("volley-hit");
                focus(mc,false);press(mc,"map");
            }else if(exits==15)press(mc,"map");
        }
        if(t>438)throw new AssertionError("no finish t="+t+" aim="+own.aim()+" shots="+shots);
    }
    private static void test(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>3700||++age>1230)throw new AssertionError("stalled "+phase+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==5){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){field(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            check(exits>0&&camera==4,"ended before helm actions");
            if(round==0){
                check(pass>0&&damaged>pass&&miss>damaged&&hit>miss&&shots>=2&&offTarget>0&&corrected>0,"incomplete gun drill");
                firstPass=pass;firstMerchant=damaged;firstMiss=miss;firstHit=hit;
            }else check(shielded>0&&pass==0&&damaged==0,"sail did not cover trader");
            server(mc,SurveyVolley::cleared);step(6);return;
        }
        if(c==null||age<7)return;
        var n=c.naval;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyVolley::stage);step(1);}
            case 1->{if(c.here!=30)return;Net.send("speed",4,0);buy(c,BUY);step(2);}
            case 2->{if(n.boat()!=1)return;buy(c,sail(35,CONVOY));step(3);}
            case 3->{
                if(!c.mission.active())return;
                serial=c.mission.serial;helm=exits=camera=0;
                server(mc,SurveyVolley::watch);step(4);
            }
            case 4->{check(serial==c.mission.serial,"ticket changed");Net.send("fight",serial,FieldMission.NAVAL);step(5);}
            case 6->{
                if(round==0){if(!c.mission.active())return;round++;step(3);return;}
                focus(mc,true);items=null;atSea=null;
                trace("VOLLEY_OK ticks="+ticks+" pass="+firstPass+" tender="+firstMerchant+" rig="+shielded+
                    " manualMiss="+firstMiss+" manualHit="+firstHit+" shots="+shots+
                    " cargo="+n.transport()+" hp="+n.hp()+" saves="+loads+" actors=0 errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{test(mc);}catch(Throwable ex){
            focus(mc,true);if(listening)server(mc,p->reset());
            trace("VOLLEY_ERROR round="+round+" phase="+phase+" age="+age+" clock="+now+
                " helm="+helm+" shots="+shots+" camera="+camera+" "+ex);
            ex.printStackTrace();mc.stop();
        }
    }
}
