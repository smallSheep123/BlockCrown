package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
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
import static java.lang.Math.*;

/** Isolated survey. Move a fresh company to the port and, after the
 * engagement, fill the receiving warehouse. Use the live helm, bolts,
 * repairs and escrow. Never edit ships, combatants, wages or rewards. */
final class SurveyQuay {
    private static int phase,age,ticks,serial,helm,shots,sighted,steered,first,wood,goods,count,balance,paid,capacity,time;
    private static Naval.Offer contract,repair;
    private static boolean wounded;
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
            c.naval.waitingForRoom()==b.naval.waitingForRoom()&&c.naval.shortfall(c)==b.naval.shortfall(b)&&
            c.naval.due()==b.naval.due()&&c.naval.transport()==b.naval.transport()&&c.cargo[2]==b.cargo[2]&&c.gold==b.gold&&c.naval.defeats()==b.naval.defeats()&&c.naval.receipt().equals(b.naval.receipt()),"lost formation");
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.seed==143748L&&c.gold==200&&c.count()==3&&c.time==60&&c.naval.boat()==0&&c.encounter<0&&
            p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"not fresh");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.here==30&&c.paused,"not at market");
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("QUAY_START seed="+c.seed+" fixture=port30 gold="+c.gold+" crew="+c.count());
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
        mc.options.keyJump.setDown(false);mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
        if(mc.player!=null&&mc.getCameraEntity()!=mc.player)mc.setCameraEntity(mc.player);
        mc.options.setCameraType(restore&&view!=null?view:CameraType.FIRST_PERSON);
        mc.options.hideGui=restore&&hidden;
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.3&&
            p.gameMode.getGameModeForPlayer()==oldMode&&items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,"failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
        check(c.naval.defeats()==0&&c.naval.victories()==1&&!c.naval.returning()&&c.naval.planks()>0&&
            c.naval.transport()>0&&c.naval.transport()<34&&c.naval.deliveries()==0&&c.gold==balance+8,"unexpected battle account");
        saved(p);
        trace("QUAY_AFLOAT t="+c.time+" crew="+c.count()+" hp="+c.naval.hp()+" merchant="+c.naval.transport()+
            " pay="+c.naval.due()+"/"+c.naval.promised()+" repair="+c.naval.planks()+" actors=0 backup=false");
    }
    private static void warehouse(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.paused&&c.naval.sailing()&&c.naval.due()==contract.income()&&c.gold==paid,"fee paid too early");
        var b=c.sites.get(35);int slots=b.space(goods);
        if(!c.naval.waitingForRoom()){
            check(slots>=count,"unexpectedly full warehouse at start");
            // A full receiving market is a deliberate fixture. Restoration
            // below releases only the number of slots needed for the order.
            capacity=b.stock[goods]+slots;
            b.stock[goods]=capacity;
        }else{
            check(c.naval.shortfall(c)==count&&b.stock[goods]==capacity&&c.naval.deliveries()==0,"partial turn-in");
            b.stock[goods]-=count;
        }
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("QUAY_FIXTURE port=35 ware="+goods+" qty="+count+" stock="+b.stock[goods]+" space="+b.space(goods));
    }
    private static void field(Minecraft mc){
        if(!live(mc))return;
        var a=ship(mc,NavalDuel.OWN);
        var b=ship(mc,NavalDuel.RAIDER);
        if(a==null||a.enemyMax()==0||mc.player.getVehicle()!=a||b==null)return;
        if(++helm==1){
            first=a.bearing();mc.getToasts().clear();
            check(a.force()==3&&a.escorts()==0&&a.enemyMax()==84,"wrong encounter "+first);
        }
        // Strike sail and give the tiller a short pull. Wait until the
        // enemy has committed to our merchant before returning fire.
        mc.options.keyDown.setDown(true);
        // The integrated server may have passed the warm-up while the
        // client was still receiving the seats. Follow the actual bearing
        // after the salvo instead of assuming one precise entry time.
        mc.options.keyLeft.setDown(helm<=6||sighted>0&&a.bearing()< -54);
        mc.options.keyRight.setDown(sighted>0&&a.bearing()>54);
        if(a.rudder()<-.25)steered++;
        Vec3 to=b.position().subtract(mc.player.position());
        mc.player.setYRot((float)toDegrees(atan2(-to.x,to.z)));
        mc.player.setXRot(2);
        if(a.health()<96&&sighted==0){
            sighted=helm;
            trace("QUAY_SALVO t="+helm+" hp="+a.health()+" bearing="+a.bearing()+" rudder="+steered);
        }
        if(sighted>0&&a.fire()&&helm%3==0){
            if(shots==0)trace("QUAY_FIRE t="+helm+" target="+a.bearing()+" rudder="+a.rudder()+" range="+a.range());
            press(mc,"bash");shots++;
        }
        if(!wounded&&a.merchantHP()>0&&a.merchantHP()<34){
            wounded=true;capture("quay-hit");
        }
        if(helm>520||a.locked())throw new AssertionError("lost line at "+helm+" bearing="+a.bearing()+
            " turn="+steered+" hp="+a.health()+" rival="+a.enemyHP()+" tender="+a.merchantHP()+" fired="+shots);
    }
    // World entry and a large map redraw can batch many client ticks
    // without painting once. showPage clears actions until layout runs again.
    private static Object lastPanel;
    private static boolean painted(CampaignScreen s){
        try{
            var layout=CampaignScreen.class.getDeclaredField("panel");
            var controls=CampaignScreen.class.getDeclaredField("actions");
            layout.setAccessible(true);controls.setAccessible(true);
            Object fresh=layout.get(s);
            if(fresh==null||fresh==lastPanel||((java.util.List<?>)controls.get(s)).isEmpty())return false;
            lastPanel=fresh;return true;
        }catch(ReflectiveOperationException missing){throw new AssertionError(missing);}
    }
    private static void click(CampaignScreen s,boolean fix){
        var panel=SurveyMarketPanel.bounds(s);
        int x=panel.x(),y=panel.y(),w=panel.w(),h=panel.h();
        int row=y+25+(h-30>=161?52:40)+5+43;
        check(s.mouseClicked(fix?x+w/2:x+w/4,fix?row+8:y+h-14,0),"missing harbour action");
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>3100||++age>1100)throw new AssertionError("stalled "+phase+" age="+age+" helm="+helm+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==8){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){field(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            check(steered>1&&sighted>0&&wounded&&shots>=4&&!c.naval.returning(),"no witnessed damage");
            paid=c.gold;wood=c.cargo[2];time=c.time;
            server(mc,SurveyQuay::returned);step(9);return;
        }
        if(c==null||age<6)return;
        var n=c.naval;
        var s=(CampaignScreen)mc.screen;
        if((phase==10||phase==15||phase==17)&&!painted(s))return;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyQuay::stage);step(1);}
            case 1->{
                if(c.here!=30)return;
                Net.send("speed",4,0);Net.send("wait",24,0);step(2);
            }
            case 2->{if(c.time!=300||!c.paused)return;Net.send("wait",2,0);step(3);}
            case 3->{if(c.time!=320||!c.paused)return;Net.send("buy",2,2);step(4);}
            case 4->{if(c.cargo[2]<2)return;buy(c,BUY);step(5);}
            case 5->{
                if(n.boat()!=1)return;
                balance=c.gold;contract=n.offer(c,sail(35,CONVOY));
                goods=contract.good();count=contract.quantity();
                buy(c,contract.code());step(6);
            }
            case 6->{
                if(!c.mission.active())return;
                check(c.mission.type==FieldMission.NAVAL&&n.promised()==contract.income()&&n.escort(),"missing escort");
                serial=c.mission.serial;server(mc,SurveyQuay::saved);step(7);
            }
            case 7->{check(c.mission.serial==serial,"changed ticket");Net.send("fight",serial,FieldMission.NAVAL);step(8);}
            case 9->{s.keyPressed(70,0,0);s.showPage(2);step(10);}
            case 10->{
                if(age<12)return;
                repair=n.offer(c,SHORE_UP);
                check(repair.enabled()&&repair.quantity()>0&&repair.income()==contract.income()-n.due(),"no repair quote");
                capture("quay-repair");click(s,true);step(11);
            }
            case 11->{
                if(n.planks()>0)return;
                check(c.time==time+2*repair.quantity()*Campaign.PER_HOUR&&c.cargo[2]==wood-repair.quantity()&&
                    n.transport()==34&&n.due()==contract.income()&&c.gold==paid,"bad field repair");
                Net.send("naval",repair.code(),repair.stamp());step(12);
            }
            case 12->{
                check(c.cargo[2]==wood-repair.quantity()&&n.transport()==34,"double repair");
                server(mc,SurveyQuay::warehouse);step(13);
            }
            case 13->{if(c.sites.get(35).stock[goods]!=capacity)return;Net.send("pause",0,0);step(14);}
            case 14->{
                if(!c.paused||!n.waitingForRoom())return;
                check(n.shortfall(c)==count&&n.deliveries()==0&&c.gold==paid,"incomplete delivery");
                s.showPage(2);step(15);
            }
            case 15->{
                if(age<12)return;
                capture("quay-berth");
                trace("QUAY_WAIT t="+c.time+" short="+n.shortfall(c)+" due="+n.due()+" cash="+c.gold);
                server(mc,SurveyQuay::warehouse);step(16);
            }
            case 16->{if(c.sites.get(35).space(goods)!=count)return;s.showPage(2);step(17);}
            case 17->{if(age<10)return;click(s,false);step(18);}
            case 18->{
                if(n.sailing())return;
                check(n.moored()==35&&c.here==35&&c.sites.get(35).stock[goods]==capacity&&n.deliveries()==1&&
                    c.gold==paid+contract.income()&&n.promised()==0&&n.due()==0&&c.sales==0,"wrong quantity or fee");
                server(mc,SurveyQuay::saved);step(19);
            }
            case 19->{
                focus(mc,true);
                trace("QUAY_OK ticks="+ticks+" bearing="+first+" shots="+shots+" loss="+repair.income()+" wood="+repair.quantity()+
                    " cargo="+count+" paid="+contract.income()+" gold="+c.gold+" actors=0 replay=true loaded=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable failure){
            focus(mc,true);trace("QUAY_ERROR phase="+phase+" age="+age+" helm="+helm+" "+failure);
            failure.printStackTrace();mc.stop();
        }
    }
}
