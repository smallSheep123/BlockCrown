package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalSpeech;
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

/** Pay raider #1, return with the patrol after three hours, decline once and
 * restore the actual confirmation. Only the initial port is staged. */
final class SurveyToll {
    private static String world;
    private static boolean shore;
    private static int phase,age,ticks,ticket,helm,shots,price,silver,fee,voices,loads;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static CompoundTag atSea;
    private static ListTag items;
    private static Vec3 home;
    private static GameType oldMode;
    private static boolean hidden,hit,openingDone;
    private static CameraType view;
    private static String first;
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
                check((shore?"shore":"toll").equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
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
        if(shore)SurveyShore.embark(p,c);
        data.setDirty();Net.sendView(p,c,0);
        trace("TOLL_START seed="+c.seed+" port="+c.here+" cash="+c.gold+" at="+c.time);
    }
    private static void checkPatrol(Campaign c){
        check(c.time==196&&c.mission.type==FieldMission.NAVAL&&c.mission.action==PATROL&&
            c.naval.contact()==3&&!c.naval.calls.available(c)&&c.naval.traffic.remembers(3)&&
            !c.naval.traffic.remembers(4)&&c.naval.traffic.purse(3)==20&&c.mission.serial==ticket&&
            !first.equals(c.naval.calls.opening(c))&&c.gold==silver,"does not recognize the paid ship");
    }
    private static void skip(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(!c.mission.active()&&c.naval.returning()&&c.naval.defeats()==0&&c.naval.victories()==0&&
            c.naval.traffic.remembers(3)&&c.naval.traffic.purse(3)==20&&c.gold==silver,"decline consumed recognition");
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"unsafe reload");
        saved(p);
        var data=CampaignData.load(atSea.copy());checkPatrol(data.state);
        p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
        check(CampaignData.get(p)==data,"snapshot did not load");
        data.setDirty();Net.sendView(p,data.state,0);
        trace("TOLL_RELOAD ticket="+ticket+" time="+c.time+" purse="+c.naval.traffic.purse(3));
    }
    private static void cleared(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.position().distanceTo(home)<.3&&p.gameMode.getGameModeForPlayer()==oldMode&&
            items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,
            "failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor");
        check(c.gold==silver+28&&c.naval.victories()==1&&c.naval.defeats()==0&&c.naval.traffic.cleared()==1&&
            !c.naval.traffic.remembers(3)&&c.naval.traffic.purse(3)==0&&c.naval.tow()==null&&
            c.naval.receipt().contains("含追回过路费 20 银"),"cash or receipt mismatch");
        var tag=saved(p);
        if(shore)SurveyShore.offshore(p,tag);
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
    private static void click(CampaignScreen s,int dx,int dy){
        int w=Math.min(290,s.width-18),x=(s.width-w)/2,y=(s.height-148)/2;
        check(s.mouseClicked(x+dx,y+dy,0),"no control at "+dx+","+dy+" step="+phase);
    }
    private static void helm(Minecraft mc){
        if(!live(mc))return;
        var a=ship(mc,NavalDuel.OWN);var b=ship(mc,NavalDuel.RAIDER);
        if(a==null||b==null||mc.player.getVehicle()!=a||a.enemyMax()==0||a.ended())return;
        if(++helm==1)mc.getToasts().clear();
        check(!a.locked()&&!a.hauling()&&!b.heavy()&&!a.convoy(),"wrong encounter");
        // A fourth auto bolt can fall inside grappling range during
        // reload. Use the same sight a player uses, and hold the waterline.
        mc.options.keyDown.setDown(true);mc.options.keyJump.setDown(true);
        Vec3 dir=b.position().add(0,NavalShip.DECK+.52,0).subtract(mc.player.getEyePosition());
        mc.player.setYRot((float)Math.toDegrees(Math.atan2(-dir.x,dir.z)));
        mc.player.setXRot((float)Math.toDegrees(Math.atan2(-dir.y,dir.horizontalDistance())));
        if(a.aim()==NavalWatch.HULL&&a.fire()&&a.enemyHP()>0&&helm>=7&&helm%3==1){
            trace("TOLL_AIM tick="+helm+" enemy="+a.enemyHP()+" bearing="+a.bearing()+" range="+a.range());
            shots++;press(mc,"bash");
        }
        if(a.strike()==NavalWatch.HULL&&a.enemyHP()==a.enemyMax()-29)hit=true;
        var call=NavalSpeech.decode(a.voice());
        if(call==NavalSpeech.Cue.PATROL){
            check(!openingDone,"paid patrol repeated");
            if(++voices==19)capture(shore?"shore-pursuit":"toll-pursuit");
        }else if(voices>0){
            openingDone=true;
            if(a.voice()!=0)check(call==NavalSpeech.Cue.WINDUP&&helm>400,"unrelated shout "+call);
        }else check(a.voice()==0,"wrong opening "+call);
    }
    private static void test(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>2650||++age>1100)throw new AssertionError("stalled "+phase+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==11){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){helm(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            check(hit&&openingDone&&voices>=30&&voices<=87&&shots>=3,"incomplete aimed exchange or absent call");
            server(mc,SurveyToll::cleared);step(12);return;
        }
        if(c==null||age<7)return;
        var s=(CampaignScreen)mc.screen;var n=c.naval;
        if(!painted(s))return;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyToll::stage);step(1);}
            case 1->{if(c.here!=30)return;Net.send("speed",4,0);buy(c,BUY);step(2);}
            case 2->{if(n.boat()!=1)return;buy(c,sail(35,TRADE+2));step(3);}
            case 3->{
                if(!c.mission.active())return;
                check(n.contact()==3&&n.calls.available(c)&&!n.traffic.remembers(3),"no visible raider");
                ticket=c.mission.serial;price=n.calls.price(c);fee=c.gold;first=n.calls.opening(c);
                check(price>20&&price<=fee,"unexpected passage price");
                click(s,236,69);step(4);
            }
            case 4->{capture(shore?"shore-price":"toll-price");click(s,65,63);step(5);}
            case 5->{
                if(c.mission.active()||n.sailing())return;
                check(c.here==35&&c.time==111&&n.hold()==0&&n.calls.passed()==1&&n.traffic.purse(3)==20&&
                    n.traffic.remembers(3)&&!n.traffic.remembers(4),"lost payment on arrival");
                Net.send("hail",ticket,1);Net.send("wait",3,0);step(6);
            }
            case 6->{
                if(!c.paused||c.time!=141)return;
                silver=c.gold;buy(c,patrol(30,3));step(7);
            }
            case 7->{
                if(!c.mission.active())return;
                ticket=c.mission.serial;checkPatrol(c);
                server(mc,p->{checkPatrol(CampaignData.get(p).state);atSea=saved(p);});step(8);
            }
            case 8->{capture(shore?"shore-patrol":"toll-patrol");click(s,90,91);step(9);}
            case 9->{if(c.mission.active())return;server(mc,SurveyToll::skip);step(10);}
            case 10->{if(!c.mission.active())return;checkPatrol(c);click(s,90,70);step(11);}
            case 12->{
                var line=SurveyFaces.read(SurveyFaces.read(s,"harbour"),"words");
                check(n.receipt().equals(line)&&n.receipt().contains("含追回过路费 20 银"),"invisible receipt "+line);
                capture(shore?"shore-recovered":"toll-recovered");
                Net.send("withdraw",ticket,FieldMission.NAVAL);Net.send("hail",ticket,1);Net.send("pause",0,0);step(13);
            }
            case 13->{
                if(n.sailing())return;
                check(c.here==30&&c.paused&&n.victories()==1&&n.calls.passed()==1&&n.traffic.cleared()==1&&
                    n.traffic.purse(3)==0&&!n.traffic.remembers(3)&&c.gold==silver+28,"duplicate charge");
                server(mc,p->{var tag=saved(p);if(shore)SurveyShore.arrived(p,tag);});step(14);
            }
            case 14->{
                focus(mc,true);lastPanel=null;atSea=null;items=null;
                trace("TOLL_OK ticks="+ticks+" helm="+helm+" keypresses="+shots+" voice="+voices+" paid="+price+
                    " prize=28 recovered=20 gold="+c.gold+" saves="+loads+" skipped=true cleared=true errors=0");
                if(shore)SurveyShore.land();else Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        if(!scratch.equals(world)){
            world=scratch;shore="shore".equals(System.getProperty("blockcrown.survey"));
            phase=age=ticks=ticket=helm=shots=price=silver=fee=voices=loads=0;
            pending=hit=openingDone=false;error=null;atSea=null;items=null;lastPanel=null;
        }
        try{test(mc);}catch(Throwable ex){
            focus(mc,true);trace("TOLL_ERROR phase="+phase+" age="+age+" helm="+helm+" voices="+voices+" shots="+shots+" "+ex);
            ex.printStackTrace();mc.stop();
        }
    }
}
