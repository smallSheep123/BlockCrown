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
import net.minecraft.world.phys.EntityHitResult;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.Survey.*;
import static java.lang.Math.*;


/** Walk out of a village, sign a shipment, fight its real naval action,
 * return by land and use the harbour merchant while the ship stays behind.
 * Only the starting village and a shortage in the AI kingdom are staged. */
final class SurveyPortwatch {
    private static int phase,age,ticks,serial,helm,shots,way,aimed,hits,reload,enemy,lastPress=-12;
    private static int arrival,store,tariff,reserve,treasury,charge,origin,shipHP,cargoHP,crew,balance;
    private static Naval.Offer contract;
    private static final int X=Realm.PLACES[30].bx(),Z=Realm.PLACES[30].bz();
    private SurveyPortwatch(){}
    private static GameType oldMode;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static Vec3 home;
    private static ListTag items;
    private static CameraType view;
    private static boolean hidden;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void step(int n){phase=n;age=0;}
    private static void server(Minecraft mc,Consumer<ServerPlayer> action){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                check("portwatch".equals(System.getProperty("blockcrown.survey"))&&p.getServer().isSingleplayerOwner(p.getGameProfile())&&
                    scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch),"outside Survey world");
                action.accept(p);
            }catch(Throwable ex){error=ex;}finally{pending=false;}
        });
    }

    private static Campaign saved(ServerPlayer p){
        var state=CampaignData.get(p);var c=state.state;
        var d=CampaignData.load(state.save(new CompoundTag())).state;
        check(d.naval.valid(d)&&d.mission.valid(d)&&d.roster.valid(d)&&c.time==d.time&&c.seed==d.seed&&c.random==d.random&&
            d.here==c.here&&c.gold==d.gold&&c.naval.hp()==d.naval.hp()&&c.naval.moored()==d.naval.moored()&&
            c.naval.traffic.landed()==d.naval.traffic.landed()&&c.naval.victories()==d.naval.victories()&&
            c.naval.receipt().equals(d.naval.receipt())&&c.naval.deliveries()==d.naval.deliveries()&&
            c.war.nations[5].food==d.war.nations[5].food&&c.war.nations[5].treasury==d.war.nations[5].treasury&&
            c.sites.get(35).cash==d.sites.get(35).cash&&c.sites.get(35).stock[0]==d.sites.get(35).stock[0]&&
            c.naval.escrow()==d.naval.escrow()&&c.naval.fleet.bow()==d.naval.fleet.bow(),"save mismatch at "+phase);
        return d;
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.seed==143748L&&c.gold==200&&c.count()==3&&c.time==60&&c.here==0&&c.naval.boat()==0&&c.encounter<0&&
            p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"not fresh");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
        var village=Realm.PLACES[34];c.setFoot(village.bx(),village.bz(),true);
        c.war.nations[5].food=52;
        check(c.here==34&&c.paused&&!port(34)&&c.war.fighting(c,5)>0,"initial village");
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("PORTWATCH_START fixture=village34 grain=52 seed="+c.seed+" ship=0 gold="+c.gold+" crew="+c.count());
    }
    private static void press(Minecraft mc,String action){
        for(KeyMapping key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+action)){
            check(!key.isUnbound(),"unbound "+action);KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("mapping missing "+action);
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

    private static void clean(ServerPlayer p){
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.position().distanceTo(home)<.3&&p.gameMode.getGameModeForPlayer()==oldMode&&
            items.equals(p.getInventory().save(new ListTag())),"inventory or world not restored");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
    }
    private static void afloat(ServerPlayer p){
        clean(p);
        var c=saved(p);
        check(c.paused&&c.naval.sailing()&&!c.naval.returning()&&!c.mission.active()&&c.naval.victories()==1&&
            c.naval.deliveries()==0&&c.naval.escrow()==contract.escrow()&&c.gold==balance+8&&
            c.naval.transport()>0&&c.naval.due()>0&&c.naval.traffic.landed()==0,"invalid battle account");
        shipHP=c.naval.hp();cargoHP=c.naval.transport();crew=c.count();
        // Independent projection from the just-saved state. Other merchants
        // buy, sell and hire escorts during the last leg. Account for the
        // debit and stock only on the step the player's shipment enters.
        int before=c.gold,pay=c.naval.due();c.command("pause",0,0);
        for(int i=0;i<480&&!c.paused&&c.naval.sailing();i++){
            var village=c.sites.get(35);var side=c.war.nations[5];
            store=village.stock[0];tariff=village.cash;treasury=side.treasury;reserve=side.food;origin=c.sites.get(30).cash;
            c.tick();
        }
        var a=c.sites.get(35);var n=c.war.nations[5];
        arrival=c.time;charge=treasury-n.treasury;
        check(c.here==35&&c.paused&&c.naval.deliveries()==1&&c.gold==before+pay&&charge>0&&
            a.cash==tariff+charge&&n.food==reserve+2&&a.stock[0]==store+contract.quantity()-2&&
            c.sites.get(30).cash==origin+contract.cargoValue()&&c.naval.traffic.landed()==2,
            "arrival projection "+c.time+" "+a.stock[0]+" "+n.food+" "+charge);
        balance=c.gold;
        trace("PORTWATCH_BATTLE health="+shipHP+" escort="+cargoHP+" held="+contract.escrow()+
            " projectedArrival="+arrival+" charge="+charge+" pay="+pay+" crew="+crew);
    }
    private static void delivered(Campaign c){
        var s=c.sites.get(35);var n=c.war.nations[5];
        check(c.paused&&c.here==35&&c.time==arrival&&c.gold==balance&&c.naval.moored()==35&&
            c.naval.hp()==shipHP&&c.naval.victories()==1&&c.naval.deliveries()==1&&c.naval.escrow()==0&&
            s.stock[0]==store+contract.quantity()-2&&s.cash==tariff+charge&&n.food==reserve+2&&n.treasury==treasury-charge&&
            c.sites.get(30).cash==origin+contract.cargoValue()&&c.naval.traffic.landed()==2&&
            c.naval.receipt().contains("军粮 2 份")&&c.count()==crew,"actual delivery "+c.naval.receipt());
    }
    private static void pilot(Minecraft mc){
        if(!live(mc))return;
        var captain=ship(mc,NavalDuel.OWN);
        if(captain==null||captain.enemyMax()==0||mc.player.getVehicle()!=captain)return;
        var raider=ship(mc,NavalDuel.RAIDER);
        if(raider==null)return;
        check(captain.winch()&&captain.merchantHP()>0&&!captain.locked(),"lost convoy");
        helm++;
        mc.options.keyDown.setDown(true);
        mc.options.keyLeft.setDown(captain.bearing()< -22);
        mc.options.keyRight.setDown(captain.bearing()>22);
        Vec3 target=raider.position().subtract(mc.player.position());
        look(mc,(float)toDegrees(atan2(-target.x,target.z)),2);
        if(helm==1){mc.getToasts().clear();enemy=captain.enemyMax();}
        // The server raises the winch timer only on a real discharge. A
        // repeated key event while its reply is in flight is not a second bolt.
        if(captain.reload()>reload)shots++;
        reload=captain.reload();
        if(captain.fire()&&helm%2==0&&helm-lastPress>=12){press(mc,"bash");lastPress=helm;}
        if(captain.enemyHP()<enemy){
            enemy=captain.enemyHP();hits++;
            trace("PORTWATCH_HIT t="+helm+" foe="+enemy+" shots="+shots);
        }
        if(helm==72)capture("portwatch-volley");
    }
    private static void quay(Minecraft mc){
        if(!live(mc))return;
        var hero=mc.player;
        if(way<2){
            double goalX=X+1.50,goalZ=Z+(way==0?72.5:99.5);
            double dx=goalX-hero.getX(),dz=goalZ-hero.getZ();
            look(mc,(float)-toDegrees(atan2(dx,dz)),way==0?0:-7);
            if(age<30)return;
            mc.options.keyUp.setDown(true);
            if(hypot(dx,dz)<.57){
                if(way++==1){mc.options.keyUp.setDown(false);capture("portwatch-pier");}
            }
            return;
        }
        Soldier merchant=null;
        for(Entity e:mc.level.entitiesForRendering())if(e instanceof Soldier man&&man.occupation()==2&&
            abs(man.getX()-X+6.5)<1.5&&abs(man.getZ()-Z-106.5)<1.5){merchant=man;break;}
        if(merchant==null)return;
        Vec3 to=merchant.position().add(0,1.21,0).subtract(hero.getEyePosition());
        look(mc,(float)-toDegrees(atan2(to.x,to.z)),(float)-toDegrees(atan2(to.y,to.horizontalDistance())));
        mc.options.keyUp.setDown(to.horizontalDistance()>2.75);
        if(!(mc.hitResult instanceof EntityHitResult h)||h.getEntity()!=merchant||!hero.hasLineOfSight(merchant)||
            to.horizontalDistance()>2.9){aimed=0;return;}
        if(++aimed<9)return;
        check(!mc.options.keyUse.isUnbound()&&!hero.isShiftKeyDown(),"interaction unavailable");
        capture("portwatch-trader");
        trace("PORTWATCH_USE id="+merchant.getId()+" distance="+to.length()+" player="+hero.blockPosition());
        KeyMapping.click(mc.options.keyUse.getKey());step(27);
    }
    private static Campaign read(CampaignScreen screen)throws ReflectiveOperationException{
        var f=CampaignScreen.class.getDeclaredField("c");
        f.setAccessible(true);
        return (Campaign)f.get(screen);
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
    private record Panel(int x,int y,int w,int h){
        void click(CampaignScreen s,int a,int b){
            check(s.mouseClicked(x+a,y+b,0),"control "+a+","+b+" at "+phase);
        }
        void bottom(CampaignScreen s){click(s,w/2,h-14);}
    }
    private static Panel panel(CampaignScreen s){
        var bounds=SurveyMarketPanel.bounds(s);
        return new Panel(bounds.x(),bounds.y(),bounds.w(),bounds.h());
    }

    private static void goWind(CampaignScreen s,Panel p){
        // Windward is the first port on the road list in both layouts.
        int room=p.h-30,head=room>=118?16:0;
        p.click(s,p.w-27,25+head+10);
    }
    private static void run(Minecraft mc)throws Exception {
        if(error!=null)throw new AssertionError(error);
        if(++ticks>4900||++age>1350)throw new AssertionError("stalled "+phase+" walking="+way+" helm="+helm+
            " screen="+mc.screen+" at="+(mc.player==null?"?":mc.player.position()));
        if(pending)return;
        if(phase==14||phase==26){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(phase==26){quay(mc);return;}
            if(!(mc.screen instanceof CampaignScreen chart)){pilot(mc);return;}
            var c=read(chart);
            if(c.mission.active())return;
            check(helm>70&&hits>0&&shots>=3&&c.naval.victories()==1,"no real combat");
            focus(mc,false);server(mc,SurveyPortwatch::afloat);step(15);return;
        }
        if(!(mc.screen instanceof CampaignScreen s)||age<7||!painted(s))return;
        var c=read(s);var n=c.naval;var panel=panel(s);
        switch(phase){
            case 0->{
                view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);
                server(mc,SurveyPortwatch::stage);step(1);
            }
            case 1->{if(c.here!=34)return;Net.send("speed",4,0);s.keyPressed(70,0,0);s.showPage(2);step(2);}
            case 2->{if(SurveyMarketPanel.harbour(s))step(3);}
            case 3->{capture("portwatch-land");goWind(s,panel);step(4);}
            case 4->{
                if(!c.paused||c.here!=30)return;
                check(c.time==156&&c.gold==200&&c.sites.get(30).faction==5,"arrival at Windward");
                s.keyPressed(70,0,0);s.showPage(2);step(5);
            }
            case 5->{if(SurveyMarketPanel.harbour(s))step(6);}
            case 6->{panel.bottom(s);step(7);}
            case 7->{
                if(n.boat()!=1)return;
                check(c.gold==136&&n.moored()==30,"not moored at windward");
                panel.click(s,panel.w-70,33);step(8);
            }
            case 8->{panel.click(s,panel.w/4,65);step(9);}
            case 9->{
                if(!n.fleet.bow())return;
                check(c.gold==90,"winch price");
                panel.click(s,panel.w*3/4,panel.h-14);step(10);
            }
            case 10->{
                contract=n.offer(c,sail(35,CONVOY));balance=c.gold;
                check(contract.enabled()&&contract.good()==0&&contract.quantity()==14&&contract.cargoValue()==42&&
                    contract.income()==29&&contract.escrow()==71,"missing invoice");
                capture("portwatch-order");panel.bottom(s);step(11);
            }
            case 11->{
                if(!n.sailing())return;
                check(n.destination()==35&&n.escort()&&n.escrow()==71&&c.gold==balance,"not a real convoy");
                step(12);
            }
            case 12->{
                if(!c.mission.active())return;
                check(c.mission.type==FieldMission.NAVAL&&n.afloat()&&n.contact()<0,"wrong battle");
                serial=c.mission.serial;server(mc,SurveyPortwatch::saved);step(13);
            }
            case 13->{Net.send("fight",serial,FieldMission.NAVAL);step(14);}
            case 15->{Net.send("pause",0,0);step(16);}
            case 16->{
                if(n.sailing())return;
                delivered(c);server(mc,p->delivered(saved(p)));
                trace("PORTWATCH_PAID "+c.naval.receipt()+" treasury="+treasury+"->"+(treasury-charge)+" purse="+c.gold);
                s.keyPressed(70,0,0);s.showPage(2);step(17);
            }
            case 17->{if(SurveyMarketPanel.harbour(s))step(18);}
            case 18->{capture("portwatch-paid");panel.click(s,20,10);step(19);}
            case 19->{capture("portwatch-mooring");goWind(s,panel);step(20);}
            case 20->{
                if(!c.paused||c.here!=30)return;
                check(c.time>arrival&&n.moored()==35&&n.hp()==shipHP&&n.deliveries()==1,"ship followed over land");
                s.keyPressed(70,0,0);s.showPage(2);step(21);
            }
            case 21->{if(SurveyMarketPanel.harbour(s))step(22);}
            case 22->{
                check(n.offer(c,FETCH).enabled(),"recall unavailable");capture("portwatch-remote");
                panel.click(s,panel.w-10,10);step(23);
            }
            case 23->{Net.send("enter",0,0);step(26);}
            case 27->{
                var tab=CampaignScreen.class.getDeclaredField("tab");tab.setAccessible(true);
                check(tab.getInt(s)==2&&c.here==30&&n.moored()==35&&n.deliveries()==1,"quay did not reopen local market");
                if(!SurveyMarketPanel.harbour(s))return;
                server(mc,p->{clean(p);saved(p);});step(28);
            }
            case 28->{
                check(n.moored()==35&&n.hp()==shipHP&&!n.sailing(),"harbour changed ship");
                panel.click(s,panel.w/2,25+55+8);step(29);
            }
            case 29->{
                if(!c.paused||c.here!=35)return;
                check(c.time>arrival&&n.moored()==35&&n.hp()==shipHP&&n.deliveries()==1&&n.victories()==1&&
                    n.traffic.landed()==2&&n.escrow()==0&&n.fleet.bow()&&n.trips()==1,"return by foot");
                server(mc,p->{clean(p);saved(p);});step(30);
            }
            case 30->{
                focus(mc,true);
                trace("PORTWATCH_OK path=34-30>35-30-35 shots="+shots+" hits="+hits+" hp="+shipHP+" escort="+cargoHP+
                    " supply=2 cost="+charge+" purse="+c.gold+" crew="+c.count()+" ticks="+ticks+" actors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}catch(Throwable t){
            focus(mc,true);trace("PORTWATCH_ERROR phase="+phase+" age="+age+" helm="+helm+" "+t);
            t.printStackTrace();mc.stop();
        }
    }
}
