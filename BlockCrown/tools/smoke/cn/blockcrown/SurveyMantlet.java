package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalGuard;
import cn.blockcrown.sim.Realm;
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

/** Only in the isolated Survey world. The sole campaign fixture is the
 * first port. Fire into an actual pursuing bow, break out, and grapple.
 * No combat motion, damage, rig, orders, money or clock are staged. */
final class SurveyMantlet {
    private static int phase,age,ticks,serial,helm,board,hp,cash;
    private static int blocked,picture,shots,last,enemyAtShot,peak,range,fastest,rudder,run;
    private static boolean grip,closed,opened,impactPhoto;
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
        check(c.seed==143748L&&c.gold==200&&c.count()==3&&c.time==60&&c.naval.boat()==0&&c.encounter<0&&
            p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"not fresh");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.here==30&&c.paused,"not at market");
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("MANTLET_START seed="+c.seed+" fixture=port30 gold="+c.gold+" crew="+c.count());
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
        check(c.mission.serial==serial&&c.mission.type==FieldMission.NAVAL&&c.mission.allowed(c)==3&&
            c.naval.contact()==4&&c.naval.heavyRaider(c)&&c.naval.fleet.manned(c)==0,"not heavy boat two");
        var d=new NavalDuel(c);
        check(d.raiderHeavy()&&d.canFire()&&d.guard.rows()==0,"invalid opening");
        saved(p);
        trace("MANTLET_LANE contact="+c.naval.contact()+" range="+Math.round(d.distance())+
            " wind="+d.windPoint()+" force="+d.force()+" bearing="+d.bearing()+" gold="+c.gold);
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.3&&
            p.gameMode.getGameModeForPlayer()==oldMode&&items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,"failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
        check(c.naval.defeats()==1&&c.naval.victories()==0&&c.naval.returning()&&c.gold==cash&&c.naval.fleet.count()==0,"unearned payment");
        saved(p);
        trace("MANTLET_AFLOAT hp="+c.naval.hp()+" retained=true actors=0 backup=false");
    }
    private static void bow(Minecraft mc,NavalShip enemy){
        camera(mc,enemy.station(4.3,13.7).add(0,1.05,0),enemy.station(0,6.83).add(0,2.16,0));
    }
    private static void pace(Minecraft mc,NavalShip a,NavalShip b){
        if(mc.getCameraEntity()==mc.player){
            Vec3 to=b.station(0,5.3).add(0,2,0).subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)toDegrees(atan2(-to.x,to.z)));
            mc.player.setXRot((float)toDegrees(atan2(-to.y,to.horizontalDistance())));
        }
        if(helm<=12){
            if(helm==1){
                mc.getToasts().clear();
                check(a.enemyMax()==NavalDuel.enemyMax(true)&&b.heavy()&&a.guardRows()==0&&b.guardRows()==0,"wrong opening rig");
                bow(mc,b);
            }
            if(helm==9)capture("mantlet-open");
            if(helm==12)focus(mc,false);
            return;
        }
        peak=max(peak,min(a.guardRows(),b.guardRows()));
        if(blocked==0&&a.blocked()){
            check(a.enemyHP()==enemyAtShot&&enemyAtShot>0&&shots>0&&peak>0,"shield applied hull damage");
            blocked=helm;range=a.range();
            trace("MANTLET_BLOCK shots="+shots+" at="+helm+" range="+range+" rows="+a.guardRows()+
                " enemy="+enemyAtShot+" now="+a.enemyHP()+" hp="+a.health());
        }
        if(blocked==0){
            mc.options.keyDown.setDown(true);
            if(a.fire()&&helm-last>=8){
                last=helm;shots++;enemyAtShot=a.enemyHP();press(mc,"bash");
            }
            check(helm<345&&!a.board(),"no stopped bolt rows="+peak+" shots="+shots+" hp="+a.enemyHP());
            return;
        }
        int age=helm-blocked;
        if(!impactPhoto&&age>=4&&a.blocked()){
            capture("mantlet-impact");impactPhoto=true;
        }
        if(!closed&&impactPhoto){
            if(picture==0&&b.guardRows()>=7){bow(mc,b);picture=helm;}
            if(picture!=0&&helm-picture>=4){
                if(b.guardRows()>=6){
                    capture("mantlet-closed");closed=true;run=helm;
                }else picture=0;
                focus(mc,false);
            }
            if(!closed){
                mc.options.keyDown.setDown(true);
                check(age<105,"missed board camera");
                return;
            }
        }
        check(impactPhoto||age<22,"missed impact");
        if(!impactPhoto)return;
        if(!opened&&a.guardRows()==0&&b.guardRows()==0)opened=true;
        mc.options.keyDown.setDown(false);mc.options.keyUp.setDown(true);
        // Aim a little off the previous line, then come back onto the bow.
        int aim=a.bearing()+(helm-run<21?23:0);
        mc.options.keyLeft.setDown(aim< -5);mc.options.keyRight.setDown(aim>5);
        fastest=max(fastest,a.speed());
        if(abs(a.rudder())>.18)rudder++;
        if(a.board()&&helm%3==0){
            if(!grip){
                check(opened&&a.range()<range&&fastest>=65&&rudder>=4,"did not close by helm");
                grip=true;
                trace("MANTLET_GRAPPLE at="+helm+" range="+a.range()+" speed="+fastest+" steering="+rudder+
                    " hp="+a.health()+" rival="+a.enemyHP());
            }
            press(mc,"bash");
        }
        check(helm<570,"missed hook "+a.range()+" "+a.bearing());
    }
    private static void field(Minecraft mc){
        if(!live(mc))return;
        var a=ship(mc,NavalDuel.OWN);var b=ship(mc,NavalDuel.RAIDER);
        if(a==null||a.enemyMax()==0)return;
        if(a.locked()&&!mc.player.isPassenger()){
            if(++board==1){focus(mc,false);mc.getToasts().clear();}
            if(board==8)capture("mantlet-planks");
            if(board==12||board==20)press(mc,"map");
            return;
        }
        if(a.hauling()){focus(mc,false);return;}
        if(mc.player.getVehicle()==a&&b!=null&&!a.ended()){helm++;pace(mc,a,b);}
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>2600||++age>1060)throw new AssertionError("stalled "+phase+" age="+age+" helm="+helm+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==6){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){field(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            check(peak>=NavalGuard.ROWS-1&&blocked>0&&grip&&closed&&opened&&impactPhoto&&board>0&&c.naval.returning(),
                "missing real interception peak="+peak+" deck="+board);
            hp=c.naval.hp();server(mc,SurveyMantlet::returned);step(7);return;
        }
        if(c==null||age<5)return;
        var n=c.naval;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyMantlet::stage);step(1);}
            case 1->{if(c.here!=30)return;Net.send("speed",4,0);step(2);}
            case 2->{buy(c,BUY);step(3);}
            case 3->{if(n.boat()!=1)return;cash=c.gold;buy(c,patrol(35,4));step(4);}
            case 4->{
                if(!c.mission.active())return;
                serial=c.mission.serial;server(mc,SurveyMantlet::inspect);step(5);
            }
            case 5->{check(c.mission.serial==serial,"changed ticket");Net.send("fight",serial,FieldMission.NAVAL);step(6);}
            case 7->{Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(8);}
            case 8->{
                if(n.sailing())return;
                check(c.here==30&&n.moored()==30&&n.hp()==hp&&n.defeats()==1&&n.victories()==0&&
                    n.deliveries()==0&&n.tow()==null&&c.gold==cash,"wrong return or duplicate prize");
                server(mc,SurveyMantlet::saved);step(9);
            }
            case 9->{
                focus(mc,true);
                trace("MANTLET_OK ticks="+ticks+" rows="+peak+" blocked="+blocked+" steering="+rudder+
                    " deck="+board+" hull="+hp+" gold="+c.gold+" loaded=true removed=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable failure){
            focus(mc,true);trace("MANTLET_ERROR phase="+phase+" age="+age+" helm="+helm+" "+failure);
            failure.printStackTrace();mc.stop();
        }
    }
}
