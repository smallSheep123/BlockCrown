package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalFleet;
import cn.blockcrown.sim.NavalWatch;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Visage;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.decoration.ArmorStand;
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
import static java.lang.Math.*;

/** Development survey only. One dock relocation, then a paid escort
 * with three starting hands. The camera never moves the combatants. */
final class SurveyTack {
    private static int phase,age,ticks,serial,helm,board,shot,window,coats,wide,steered,first,hp,cash;
    private static boolean cut,grab,deckPhoto,wingPhoto;
    private static GameType oldMode;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static Vec3 home;
    private static ListTag items;
    private static CameraType view;
    private static boolean hidden;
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
                check(scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch),"outside Survey world");
                action.accept(p);
            }catch(Throwable ex){error=ex;}finally{pending=false;}
        });
    }
    private static void saved(ServerPlayer p){
        var state=CampaignData.get(p);var c=state.state;
        var b=CampaignData.load(state.save(new CompoundTag())).state;
        check(b.mission.valid(b)&&b.naval.valid(b)&&b.roster.valid(b)&&c.seed==b.seed&&c.time==b.time&&c.random==b.random&&
            c.naval.boat()==b.naval.boat()&&c.naval.hasWideRig()==b.naval.hasWideRig()&&c.naval.hp()==b.naval.hp()&&
            c.naval.moored()==b.naval.moored()&&c.naval.hold()==b.naval.hold()&&c.cargo[0]==b.cargo[0]&&
            c.naval.fleet.count()==b.naval.fleet.count()&&c.naval.fleet.hull(0)==b.naval.fleet.hull(0)&&
            c.gold==b.gold&&c.naval.defeats()==b.naval.defeats()&&c.naval.receipt().equals(b.naval.receipt()),"lost formation");
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.seed==143749L&&c.gold==200&&c.count()==3&&c.time==60&&c.naval.boat()==0&&c.encounter<0&&
            p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"not fresh");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.here==30&&c.paused,"not at market");
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("TACK_START seed="+c.seed+" fixture=port30 gold="+c.gold+" crew="+c.count());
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
    private static void focus(Minecraft mc,boolean restore){
        mc.options.keyJump.setDown(false);mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
        if(mc.player!=null&&mc.getCameraEntity()!=mc.player)mc.setCameraEntity(mc.player);
        mc.options.setCameraType(restore&&view!=null?view:CameraType.FIRST_PERSON);
        mc.options.hideGui=restore&&hidden;
    }
    private static void inspect(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(c.mission.serial==serial&&c.mission.type==FieldMission.NAVAL&&c.mission.forecast(c)==4&&
            c.mission.allowed(c)==3&&c.naval.fleet.manned(c)==1&&c.naval.escort(),"wrong crossing");
        var d=new NavalDuel(c);
        check(d.bearing()<-22&&d.escorts()==1&&d.raiderHeavy()&&d.canFire(),"missing interception lane "+d.bearing());
        saved(p);trace("TACK_LANE time="+c.time+" wind="+d.windPoint()+" force="+d.force()+
            " side="+d.bearing()+" escorts="+d.escorts()+" crew="+c.count()+" gold="+c.gold);
    }
    private static void manifest(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP)&&
            p.getVehicle() instanceof NavalShip n&&n.kind()==NavalDuel.OWN&&!n.heavy(),"missing flagship");
        var enemy=c.parties.get(c.encounter);
        int key=enemy.name.hashCode(),styles=0,bow=0,attackers=0,flagship=0,cutter=0,types=0;
        StringBuilder outfits=new StringBuilder();
        for(var e:p.serverLevel().getAllEntities())if(!e.isRemoved()){
            if(e instanceof NavalShip ship&&ship.kind()<NavalDuel.SHIPS){
                types|=1<<ship.kind();
                if(ship.kind()==NavalDuel.RAIDER)check(ship.heavy()&&ship.maxHealth()==105&&ship.side()==-1,"enemy hull");
            }
            if(!(e instanceof Soldier s)||!s.isAlive())continue;
            check(s.getVehicle() instanceof NavalShip,"unseated crew");
            var a=(NavalShip)s.getVehicle();
            if(s.friendly()){
                check(s.rosterId>0,"duplicate hired hands");
                if(a.kind()==NavalDuel.OWN)flagship++;
                if(a.cutter())cutter++;
                continue;
            }
            int i=s.file,role=i%4==2?2:i%3==0?1:0;
            int old=Terrain.hash(c.seed,key,i+1)%8;
            check(a.kind()==NavalDuel.RAIDER&&s.side()==-1&&s.unitClass()==role&&s.occupation()==0&&
                !s.captain()&&s.face()>=0&&s.face()<8,"raider identity "+i);
            check(s.visage()==Visage.soldier(c.seed,key,0,i+1),"lost identity "+i);
            if(i==0||role==2)check(s.face()==old,"leader or archer changed "+i);
            if(role==2)bow++;else styles|=1<<(s.face()%3);
            outfits.append(" ").append(i).append("/").append(role).append("/").append(old).append(">").append(s.face());
            attackers++;
        }
        check(types==15&&flagship==1&&cutter==2&&attackers==4&&styles==7&&bow==1,"missing hull, hand or coat "+outfits);
        trace("TACK_CREW flagship="+flagship+" cutter="+cutter+" raiders="+attackers+" mask="+styles+
            " archer="+bow+" file/role/face="+outfits);
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.3&&
            p.gameMode.getGameModeForPlayer()==oldMode&&items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,"failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
        check(c.naval.defeats()==1&&c.naval.victories()==0&&c.naval.returning()&&c.gold==cash&&c.naval.fleet.count()==1,"unearned payment");
        saved(p);
        trace("TACK_AFLOAT hp="+c.naval.hp()+" retained=true actors=0 backup=false");
    }
    private static boolean dressed(NavalShip ship){
        int mask=0,hands=0;
        for(Entity e:ship.getPassengers())if(e instanceof Soldier s){
            check(!s.friendly()&&s.side()==-1&&s.occupation()==0,"client clothing");
            if(s.unitClass()!=2)mask|=1<<(s.face()%3);
            hands++;
        }
        return hands==4&&mask==7;
    }
    private static void wing(Minecraft mc,NavalShip a,NavalShip b){
        var merchant=ship(mc,NavalDuel.MERCHANT);var guard=ship(mc,NavalDuel.CUTTER);
        if(merchant==null||guard==null)return;
        // Frame the real occupied four hulls. The detached eye never
        // enters the level and cannot push a hull or draw a shot.
        Vec3 axis=b.position().subtract(merchant.position()).normalize();
        Vec3 across=new Vec3(axis.z,0,-axis.x);
        Vec3 center=merchant.position().lerp(b.position(),.61).lerp(guard.position().lerp(a.position(),.5),.15);
        Vec3 eye=center.add(across.scale(47)).add(axis.scale(3)).add(0,25,0);
        camera(mc,eye,center.add(0,3.5,0));wide=1;
    }
    private static void field(Minecraft mc){
        if(!live(mc))return;
        var a=ship(mc,NavalDuel.OWN);var b=ship(mc,NavalDuel.RAIDER);
        if(a==null||a.enemyMax()==0)return;
        if(a.locked()&&!mc.player.isPassenger()){
            if(++board==1){focus(mc,false);mc.getToasts().clear();}
            if(board==8)capture("tack-locked");
            if(board==12||board==20)press(mc,"map");
            return;
        }
        if(a.hauling()){focus(mc,false);return;}
        if(mc.player.getVehicle()!=a||b==null)return;
        if(++helm==1){
            first=a.bearing();check(first< -20&&a.force()==3&&a.escorts()==1&&a.enemyMax()==105,"unseen flank "+first);
            server(mc,SurveyTack::manifest);
            mc.getToasts().clear();
        }
        if(!deckPhoto){
            if(!dressed(b)){
                if(helm>58)throw new AssertionError("missing crew aboard "+b.getPassengers().size());
                return;
            }
            if(++coats==1)camera(mc,b.station(4.28,9.05).add(0,1.1,0),b.station(0,3.86).add(0,1.02,0));
            if(coats==10)capture("tack-coats");
            if(coats<14)return;
            deckPhoto=true;focus(mc,false);mc.getToasts().clear();
            press(mc,"charge");
        }
        if(!cut&&a.torn()>0){
            check(a.enemyHP()<=97,"torn but no real strike");
            cut=true;capture("tack-canvas");
            trace("TACK_CANVAS at="+helm+" bearing="+a.bearing()+" torn="+a.torn()+" enemy="+a.enemyHP());
            mc.options.keyDown.setDown(false);mc.options.keyJump.setDown(false);
            mc.player.setXRot(3);
        }
        if(!cut){
            mc.options.keyDown.setDown(true);mc.options.keyJump.setDown(true);
            Vec3 d=b.position().add(0,NavalShip.DECK+7.4,0).subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)toDegrees(atan2(-d.x,d.z)));
            mc.player.setXRot((float)toDegrees(atan2(-d.y,d.horizontalDistance())));
            if(a.fire()&&a.aim()==NavalWatch.CANVAS&&helm>=20&&(shot==0||helm-shot>10)){
                shot=helm;press(mc,"bash");
            }
            if(helm>145)throw new AssertionError("no canvas contact "+a.aim()+" shot="+shot+" hp="+a.enemyHP());
            return;
        }
        if(a.rudder()<-.25)steered++;
        if(steered>5&&wide==0)wing(mc,a,b);
        if(wide>0&&wide<16){
            wide++;
            if(wide==12){capture("tack-flank");wingPhoto=true;}
            if(wide==16)focus(mc,false);
        }
        mc.options.keyUp.setDown(true);
        mc.options.keyLeft.setDown(a.bearing()< -5);mc.options.keyRight.setDown(a.bearing()>5);
        if(mc.getCameraEntity()==mc.player){
            Vec3 to=b.position().subtract(mc.player.position());
            mc.player.setYRot((float)toDegrees(atan2(-to.x,to.z)));
        }
        if(a.board()&&helm%3==0){
            if(!grab){
                trace("TACK_GRAPPLE helm="+helm+" range="+a.range()+" hp="+a.health()+" enemy="+a.enemyHP()+
                    " merchant="+a.merchantHP()+" cutter="+a.wingHP(0));
                grab=true;window=helm;
            }
            press(mc,"bash");
        }
        if(helm>465)throw new AssertionError("no open hook bearing="+a.bearing()+" range="+a.range()+" helm="+helm);
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>2800||++age>980)throw new AssertionError("stalled "+phase+" age="+age+" helm="+helm+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==8){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){field(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            check(steered>5&&cut&&grab&&deckPhoto&&wingPhoto&&board>0&&c.naval.returning(),"missing intercept");
            hp=c.naval.hp();server(mc,SurveyTack::returned);step(9);return;
        }
        if(c==null||age<5)return;
        var n=c.naval;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyTack::stage);step(1);}
            case 1->{
                if(c.here!=30)return;
                // Day two gives a strong crosswind in daylight. The
                // watch, weather and regular wages all run as usual.
                Net.send("speed",4,0);Net.send("wait",24,0);step(2);
            }
            case 2->{if(c.time!=300||!c.paused)return;Net.send("wait",2,0);step(3);}
            case 3->{if(c.time!=320||!c.paused)return;buy(c,BUY);step(4);}
            case 4->{if(n.boat()!=1)return;buy(c,NavalFleet.BUILD);step(5);}
            case 5->{
                if(n.fleet.manned(c)!=1)return;
                cash=c.gold;buy(c,sail(35,CONVOY));step(6);
            }
            case 6->{
                if(!c.mission.active())return;
                serial=c.mission.serial;server(mc,SurveyTack::inspect);step(7);
            }
            case 7->{check(c.mission.serial==serial,"changed ticket");Net.send("fight",serial,FieldMission.NAVAL);step(8);}
            case 9->{Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(10);}
            case 10->{
                if(n.sailing())return;
                check(c.here==30&&n.moored()==30&&n.hp()==hp&&n.fleet.count()==1&&n.defeats()==1&&n.victories()==0&&
                    n.deliveries()==0&&c.gold==cash,"wrong port or duplicated prize");
                server(mc,SurveyTack::saved);step(11);
            }
            case 11->{
                focus(mc,true);trace("TACK_OK ticks="+ticks+" side="+first+" aim="+shot+" left="+steered+" hook="+window+
                    " deck="+board+" hull="+hp+" gold="+c.gold+" coats=3 loaded=true removed=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable failure){
            focus(mc,true);trace("TACK_ERROR phase="+phase+" age="+age+" helm="+helm+" "+failure);
            failure.printStackTrace();mc.stop();
        }
    }
}
