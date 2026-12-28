package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalTraffic;
import cn.blockcrown.sim.NavalWatch;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import java.util.Objects;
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
import static cn.blockcrown.Survey.*;
import static java.lang.Math.*;

/** One isolated player arrival. Actual wait, market, ship purchase, heading,
 * contact, helm, deck guns and settlement. No fabricated target or result. */
final class SurveyPatrol {
    private static int phase,age,ticks,serial,helm,shots,clock,prize,wage,port=-1;
    private static boolean hit,waited,paused;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static Vec3 home;
    private static ListTag items;
    private static CameraType view;
    private static boolean hidden;
    private static final int PREY=NavalTraffic.TRADERS;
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
            b.naval.quarry()==c.naval.quarry()&&c.naval.contact()==b.naval.contact()&&c.naval.station()==b.naval.station()&&
            c.naval.waiting(c)==b.naval.waiting(b)&&c.naval.receipt().equals(b.naval.receipt())&&
            c.naval.traffic.cleared()==b.naval.traffic.cleared()&&c.naval.traffic.screened()==b.naval.traffic.screened()&&
            c.naval.traffic.sales()==b.naval.traffic.sales()&&c.naval.traffic.raids()==b.naval.traffic.raids()&&
            c.x==b.x&&c.y==b.y&&c.gold==b.gold&&c.naval.hp()==b.naval.hp()&&c.encounter==b.encounter,"lost maritime state");
        for(int i=0;i<NavalTraffic.SHIPS;i++)
            check(Objects.equals(c.naval.traffic.at(c,i),b.naval.traffic.at(b,i))&&
                Objects.equals(c.naval.traffic.guard(c,i),b.naval.traffic.guard(b,i)),"moved vessel "+i);
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.seed==143748L&&c.gold==200&&c.count()==3&&c.time==60&&c.naval.boat()==0&&c.encounter<0&&
            p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"not fresh");
        home=p.position();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.here==30&&c.paused,"not at market");
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("PATROL_START seed="+c.seed+" fixture=port30 gold="+c.gold+" crew="+c.count());
    }
    private static final int SEND=2,HUNT=3,NEXT=4,PREV=5;
    private static void market(Minecraft mc,int target){
        var s=(CampaignScreen)mc.screen;
        var panel=SurveyMarketPanel.bounds(s);
        int x=panel.x(),y=panel.y(),w=panel.w(),h=panel.h();
        int a=x+7,b=y+25,width=w-14;
        int u=switch(target){case HUNT->a+width*7/8;case NEXT->a+width-17;case PREV->a+17;default->x+w/2;};
        int v=switch(target){case HUNT->b+48;case NEXT,PREV->b+68;default->y+h-14;};
        check(s.mouseClicked(u,v,0),"no port control "+target+" at "+u+","+v);
    }
    private static void encounter(ServerPlayer p){
        var c=CampaignData.get(p).state;var sea=c.naval;
        var q=sea.traffic.at(c,PREY);
        check(q!=null&&q.raider()&&sea.contact()==PREY&&sea.quarry()==PREY&&sea.afloat()&&
            c.encounter==c.parties.size()-1&&c.mission.type==FieldMission.NAVAL&&c.mission.action==Naval.PATROL&&
            c.mission.serial==serial&&sea.threatened()&&!sea.escort()&&sea.hold()==0&&
            Terrain.atlas(c.seed).kind((int)c.x,(int)c.y)==Terrain.WATER,"wrong target");
        double gap=hypot(q.x()-c.x,q.y()-c.y);
        check(gap<=3.8&&q.to()==port,"out of range or new sortie");
        saved(p);trace("PATROL_ENCOUNTER serial="+serial+" distance="+gap+" x="+c.x+" y="+c.y+" ticket="+c.mission.action);
    }
    private static void crew(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.getVehicle() instanceof NavalShip&&p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"not at helm");
        int flag=0,enemy=0,merchant=0,own=0,foes=0;
        for(Entity e:p.serverLevel().getAllEntities())if(!e.isRemoved()){
            if(e instanceof NavalShip boat){
                if(boat.kind()==NavalDuel.OWN)flag++;
                if(boat.kind()==NavalDuel.RAIDER)enemy++;
                if(boat.kind()==NavalDuel.MERCHANT)merchant++;
            }
            if(e instanceof Soldier s&&s.isAlive()){
                check(s.getVehicle() instanceof NavalShip rig&&rig.kind()==(s.friendly()?NavalDuel.OWN:NavalDuel.RAIDER),"wrong rig");
                if(s.friendly()){own++;check(s.rosterId>0,"missing crew identity");}else foes++;
            }
        }
        check(flag==1&&enemy==1&&merchant==0&&own==c.mission.allowed(c)&&foes==c.mission.forecast(c),"not an independent patrol");
        trace("PATROL_FIELD ships=2 cargo=0 own="+own+" foes="+foes);
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.3&&
            items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,"failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
        check(c.naval.traffic.at(c,PREY)==null&&c.naval.traffic.hunted(c,port)&&c.naval.traffic.resting(c)==1,"pirate respawned");
        saved(p);trace("PATROL_RETURN hull="+c.naval.hp()+" result="+c.naval.receipt()+" actors=0 backup=false");
    }
    private static void fire(Minecraft mc){
        for(KeyMapping key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown.bash")){
            check(!key.isUnbound(),"unbound bow");KeyMapping.click(key.getKey());shots++;return;
        }
        throw new AssertionError("missing bow key");
    }
    private static void releaseHelm(Minecraft mc){
        mc.options.keyDown.setDown(false);
        mc.options.keyJump.setDown(false);
    }
    private static void focus(Minecraft mc,boolean restore){
        releaseHelm(mc);
        mc.options.setCameraType(restore&&view!=null?view:CameraType.FIRST_PERSON);
        mc.options.hideGui=restore&&hidden;
    }
    private static void sailing(Minecraft mc){
        if(!live(mc)||!(mc.player.getVehicle() instanceof NavalShip n)||n.kind()!=NavalDuel.OWN||n.ended()){
            releaseHelm(mc);return;
        }
        if(++helm==1)server(mc,SurveyPatrol::crew);
        if(helm==2||helm==44||helm==110)mc.getToasts().clear();
        // Strike sail and train the bow on the visible hull. Four unaimed shots
        // need one more reload than this approach normally leaves before contact.
        mc.options.keyDown.setDown(true);
        NavalShip raider=null;
        for(Entity entity:mc.level.entitiesForRendering())
            if(entity instanceof NavalShip ship&&!ship.isRemoved()&&ship.kind()==NavalDuel.RAIDER){raider=ship;break;}
        boolean aiming=raider!=null&&!n.locked()&&!n.hauling()&&n.enemyHP()>0;
        mc.options.keyJump.setDown(aiming);
        if(aiming){
            Vec3 aim=raider.position().add(0,NavalShip.DECK+.52,0).subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)toDegrees(atan2(-aim.x,aim.z)));
            mc.player.setXRot((float)toDegrees(atan2(-aim.y,aim.horizontalDistance())));
            if(n.fire()&&n.aim()==NavalWatch.HULL&&helm>=7&&helm%3==1){
                trace("PATROL_AIM helm="+helm+" range="+n.range()+" target="+n.enemyHP()+"/"+n.enemyMax());
                fire(mc);
            }
        }
        if(n.strike()==NavalWatch.HULL&&n.enemyHP()>0&&n.enemyHP()<n.enemyMax())hit=true;
        if(helm==64)capture("patrol-bows");
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>2650||++age>1040)throw new AssertionError("timeout at "+phase+" age="+age+" screen="+mc.screen+" pending="+pending);
        if(pending)return;
        var c=campaign(mc);
        switch(phase){
            case 0->{
                if(c==null)return;
                hidden=mc.options.hideGui;view=mc.options.getCameraType();focus(mc,false);
                server(mc,SurveyPatrol::stage);step(1);
            }
            case 1->{
                if(c==null||c.here!=30||age<6)return;
                Net.send("speed",4,0);Net.send("wait",10,0);step(2);
            }
            case 2->{
                if(c==null||c.time<160||!c.paused)return;
                check(c.time==160&&c.gold==200&&c.here==30&&c.naval.boat()==0,"wait changed port or purse");
                var q=c.naval.traffic.at(c,PREY);
                check(q!=null&&q.raider()&&c.naval.traffic.redirected()>0,"no independent departure");
                port=q.to();
                trace("PATROL_WORLD playerShips=0 hours=10 reroutes="+c.naval.traffic.redirected()+" prey="+q);
                var s=(CampaignScreen)mc.screen;s.keyPressed(70,0,0);s.showPage(2);step(3);
            }
            case 3->{if(c!=null&&age>=6&&SurveyMarketPanel.harbour((CampaignScreen)mc.screen))step(4);}
            case 4->{if(c!=null&&age>=6){market(mc,SEND);step(5);}}
            case 5->{
                if(c==null||age<8||c.naval.boat()!=1)return;
                check(c.gold==136&&c.naval.moored()==30,"purchase");
                market(mc,HUNT);step(6);
            }
            case 6->{if(c!=null&&age>=6){market(mc,NEXT);step(7);}}
            case 7->{if(c!=null&&age>=6){market(mc,PREV);step(8);}}
            case 8->{
                if(c==null||age<9)return;
                check(c.naval.offer(c,Naval.patrol(35,PREY)).enabled(),"no sighting");
                capture("patrol-orders");
                Net.send("speed",1,0);market(mc,SEND);step(9);
            }
            case 9->{
                if(c==null||!c.naval.sailing())return;
                check(c.naval.quarry()==PREY&&!c.naval.escort()&&c.naval.destination()==35&&c.naval.hold()==0,"wrong contract");
                if(c.naval.waiting(c)&&!paused){
                    waited=paused=true;Net.send("pause",0,0);step(10);
                }
                if(c.mission.active())throw new AssertionError("no stationary intercept observed");
            }
            case 10->{
                if(c==null||!c.paused||age<6)return;
                check(c.naval.waiting(c)&&c.naval.valid(c)&&!c.mission.active(),"not waiting");
                ((CampaignScreen)mc.screen).keyPressed(70,0,0);
                trace("PATROL_WATCH point="+c.naval.station()+" time="+c.time+" enemy="+c.naval.traffic.at(c,PREY));
                server(mc,SurveyPatrol::saved);step(11);
            }
            case 11->{
                if(c==null||age<16)return;
                capture("patrol-course");Net.send("speed",4,0);Net.send("pause",0,0);step(12);
            }
            case 12->{
                if(c==null||!c.mission.active())return;
                serial=c.mission.serial;server(mc,SurveyPatrol::encounter);step(13);
            }
            case 13->{
                if(c==null||age<9)return;
                capture("patrol-intercept");Net.send("fight",serial,FieldMission.NAVAL);step(14);
            }
            case 14->{
                if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){
                    trace("PATROL_RESUME "+mc.screen.getClass().getSimpleName());mc.setScreen(null);return;
                }
                if(c==null){sailing(mc);return;}
                if(c.mission.active())return;
                check(helm>0&&shots>0&&hit&&c.naval.victories()==1&&c.naval.traffic.cleared()==1&&c.naval.deliveries()==0&&
                    c.gold>136&&c.paused,"real patrol volley or award missing "+c.message);
                focus(mc,false);prize=c.gold;wage=c.wages();server(mc,SurveyPatrol::returned);step(15);
            }
            case 15->{
                if(c==null||age<10)return;
                capture("patrol-cleared");
                Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(16);
            }
            case 16->{
                if(c==null||c.naval.sailing())return;
                check(c.here==35&&c.naval.moored()==35&&c.gold==prize-wage&&c.naval.traffic.cleared()==1&&
                    !c.naval.offer(c,Naval.patrol(30,PREY)).enabled(),"repeated reward or refit bypass");
                clock=c.time;
                Net.send("wait",24,0);step(17);
            }
            case 17->{
                if(c==null||!c.paused||c.time<clock+240)return;
                check(c.naval.traffic.sales()>0&&c.naval.traffic.screened()>0&&c.naval.traffic.resting(c)==1&&c.here==35,"autonomous merchants stopped");
                server(mc,SurveyPatrol::saved);step(18);
            }
            case 18->{
                if(c==null||age<5)return;
                ((CampaignScreen)mc.screen).showPage(2);step(19);
            }
            case 19->{if(c!=null&&age>=6&&SurveyMarketPanel.harbour((CampaignScreen)mc.screen))step(20);}
            case 20->{
                if(c==null||age<10)return;
                capture("patrol-ledger");focus(mc,true);
                trace("PATROL_OK playerShips=1 waited="+waited+" shots="+shots+" hit="+hit+" port="+c.here+
                    " cleared="+c.naval.traffic.cleared()+" made="+(prize-136)+" sales="+c.naval.traffic.sales()+
                    " screens="+c.naval.traffic.screened()+" restore=true reload=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable failure){
            focus(mc,true);trace("PATROL_ERROR phase="+phase+" age="+age+" helm="+helm+" "+failure);
            failure.printStackTrace();mc.stop();
        }
    }
}
