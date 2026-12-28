package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.NavalWatch;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraftforge.client.settings.KeyModifier;
import java.util.Locale;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.Realm;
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

/** A fresh ordinary purse, one refit too many, sale of two starting loaves
 * and a broad bow against a light raider. The only fixture is the town.
 * The player disengages after one hit each and has to careen for a day. */
final class SurveyHelm {
    private static int phase,age,ticks,serial,helm,food,market,cash,beginDay;
    private static int left,right,rear,shots,back;
    private static boolean righted,smoothed,loaded,scored,keysChecked;
    private static Naval.Offer receipt;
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
            c.gold==b.gold&&c.naval.defeats()==b.naval.defeats()&&c.naval.receipt().equals(b.naval.receipt()),"lost rig");
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.seed==143748L&&c.gold==200&&c.count()==3&&c.time==60&&c.naval.boat()==0&&c.encounter<0&&
            p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"not fresh");
        home=p.position();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.here==30&&c.paused,"not at market");
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("HELM_START seed="+c.seed+" fixture=port30 gold="+c.gold+" crew="+c.count());
    }
    private static void press(Minecraft mc,String action){
        for(KeyMapping key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+action)){
            check(!key.isUnbound(),"unbound "+action);KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("mapping missing "+action);
    }
    private static void camera(Minecraft mc,NavalShip a){
        // From off the port quarter, wide enough to include the small
        // second mast and the blade of the steering oar together.
        Vec3 center=a.position();
        Vec3 eye=a.station(-18,-14).add(0,7.5,0);
        var stand=new ArmorStand(mc.level,eye.x,eye.y,eye.z);
        Vec3 to=center.add(0,4.0,0).subtract(stand.getEyePosition());
        stand.setYRot(stand.yRotO=(float)toDegrees(atan2(-to.x,to.z)));
        stand.yHeadRot=stand.yHeadRotO=stand.getYRot();
        stand.setXRot(stand.xRotO=(float)toDegrees(atan2(-to.y,to.horizontalDistance())));
        stand.xo=eye.x;stand.yo=eye.y;stand.zo=eye.z;
        mc.options.hideGui=true;
        mc.setCameraEntity(stand);
    }
    private static void focus(Minecraft mc,boolean restore){
        mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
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
    private enum Button{BUY_SHIP,WORKSHOP,RIG,CARGO,PLUS,PACK,SELL_ALL,ROUTES,CONTRACT,CARE}
    private static void click(CampaignScreen s,Button which){
        var panel=SurveyMarketPanel.bounds(s);
        int x=panel.x(),y=panel.y(),width=panel.w(),h=panel.h();
        int a=x+7,b=y+25,w=width-14;
        int u=switch(which){
            case WORKSHOP->a+w-19;
            case CARGO->x+width-80;
            case PLUS->a+w-12;
            case PACK->a+w/6;
            case SELL_ALL,ROUTES,CARE->a+w*3/4;
            default->x+width/2;
        };
        int v=switch(which){
            case CARGO->y+10;
            case WORKSHOP->b+7;
            case RIG->b+84;
            case PLUS->b+48;
            case SELL_ALL->b+63;
            case CARE->b+42;
            default->y+h-14;
        };
        check(s.mouseClicked(u,v,0),"missing "+which+" "+u+","+v);
    }
    private static void press(CampaignScreen s,Button button){
        click(s,button);step(phase+1);
    }
    private static void inspected(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(c.gold==0&&c.naval.hasWideRig()&&c.naval.boat()==2&&c.naval.escort()&&c.mission.serial==serial&&
            c.mission.type==FieldMission.NAVAL&&!c.naval.heavyRaider(c),"unexpected convoy");
        saved(p);
    }
    private static void ships(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP)&&
            p.getVehicle() instanceof NavalShip a&&a.heavy()&&a.maxHealth()==132,"wrong flagship");
        int attackers=0;
        for(Entity e:p.serverLevel().getAllEntities())if(e instanceof NavalShip ship&&ship.kind()==NavalDuel.RAIDER&&!ship.isRemoved()){
            check(!ship.heavy()&&ship.maxHealth()==84,"enemy copied flagship");
            attackers++;
        }
        check(attackers==1&&c.mission.active(),"wrong combatants");
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.3&&
            items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,"failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
        check(c.naval.defeats()==1&&c.naval.victories()==0&&c.naval.returning()&&c.gold==0,"unearned payment");
        saved(p);
        trace("HELM_AFLOAT hp="+c.naval.hp()+" retained=true actors=0 backup=false");
    }
    private static String keyLabel(KeyMapping key){
        return key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
    }
    /** Replay one actual packet through a private HUD. No options are saved
     * and neither the active ribbon nor a subsequent network tick is touched. */
    private static void controls(Minecraft mc){
        try{
            var ribbon=ClientEvents.class.getDeclaredField("ribbon");ribbon.setAccessible(true);
            Object live=ribbon.get(null);
            if(live==null)return;
            var type=live.getClass();
            var state=type.getDeclaredField("state");state.setAccessible(true);
            var msg=type.getDeclaredField("mission");msg.setAccessible(true);
            var packet=(Net.Field)state.get(live);
            if(packet.gauge()!=NavalWatch.HELM_KEYS)return;
            var constructor=type.getDeclaredConstructor(Net.Field.class,type);constructor.setAccessible(true);
            var nav=Class.forName("cn.blockcrown.client.NavalHud").getDeclaredMethod("controls",int.class);
            nav.setAccessible(true);
            check(msg.get(live).equals(nav.invoke(null,232)),"helm keys not bound");
            KeyMapping fire=null;
            for(var candidate:mc.options.keyMappings)if(candidate.getName().equals("key.blockcrown.bash"))fire=candidate;
            check(fire!=null,"bash mapping");
            var keys=new KeyMapping[]{mc.options.keyUp,mc.options.keyDown,mc.options.keyLeft,mc.options.keyRight,fire};
            var previous=new InputConstants.Key[keys.length];
            var modifiers=new KeyModifier[keys.length];
            for(int i=0;i<keys.length;i++){previous[i]=keys[i].getKey();modifiers[i]=keys[i].getKeyModifier();}
            try{
                String alternate="YHGKJ";
                for(int i=0;i<keys.length;i++)
                    keys[i].setKeyModifierAndCode(i==4?KeyModifier.CONTROL:KeyModifier.NONE,
                        InputConstants.Type.KEYSYM.getOrCreate(alternate.charAt(i)));
                var replay=new Net.Field(packet.mode(),packet.place(),packet.colors(),packet.allies(),packet.enemies(),
                    packet.clock(),packet.unit(),packet.order(),"#17",packet.gauge(),packet.daylight());
                String full=(String)msg.get(constructor.newInstance(replay,null));
                String narrow=(String)nav.invoke(null,16);
                String sail=keyLabel(keys[0])+"/"+keyLabel(keys[1]),rudder=keyLabel(keys[2])+"/"+keyLabel(keys[3]);
                check(full.contains(sail)&&full.contains(rudder)&&full.contains(keyLabel(fire))&&
                    narrow.contains(sail)&&narrow.contains(rudder),"remapped helm "+full+" / "+narrow);
                var other=new Net.Field(packet.mode(),packet.place(),packet.colors(),packet.allies(),packet.enemies(),
                    packet.clock(),packet.unit(),packet.order(),"#17",-1,packet.daylight());
                check("#17".equals(msg.get(constructor.newInstance(other,null))),"replaced non-helm hint");
                trace("HELM_KEYS gauge="+packet.gauge()+" full="+full+" narrow="+narrow);
            }finally{
                for(int i=0;i<keys.length;i++)keys[i].setKeyModifierAndCode(modifiers[i],previous[i]);
            }
            check(ribbon.get(null)==live&&msg.get(live).equals(nav.invoke(null,232)),"persistent key change");
            keysChecked=true;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void field(Minecraft mc){
        if(!live(mc)||!(mc.player.getVehicle() instanceof NavalShip a)||a.enemyMax()==0)return;
        if(!keysChecked)controls(mc);
        if(++helm==1)server(mc,SurveyHelm::ships);
        if(helm==2||helm==35||helm==57)mc.getToasts().clear();
        check(!a.hauling()&&!a.locked()&&a.heavy()&&a.enemyMax()==84&&a.windDegrees()>=0&&a.windDegrees()<360,"wrong rig / heading");
        mc.options.keyRight.setDown(helm>=3&&helm<16);
        mc.options.keyLeft.setDown(helm>=30&&helm<43);
        mc.options.keyDown.setDown(helm<58);
        if(a.rudder()>.35)right++;
        if(a.rudder()<-.35)left++;
        if(abs(a.rudder())>.04&&abs(a.rudder())<.91)smoothed=true;
        if(helm>50&&a.rudder()==0)righted=true;
        if(helm>=10&&helm<18&&a.rudder()>.4&&!loaded){capture("helm-tiller");loaded=true;}
        if(helm>45&&a.fire()&&shots==0){press(mc,"bash");shots++;}
        if(shots>0&&a.reload()>=53)rear=max(rear,a.reload());
        if(helm==61)camera(mc,a);
        if(helm==73)capture("helm-mizzen");
        if(helm==77){focus(mc,false);mc.getToasts().clear();}
        if(a.enemyHP()==54)scored=true;
        if(helm>80&&scored&&a.health()<132){
            if(back++==0)capture("helm-impact");
            if(back==4||back==10)press(mc,"map");
        }
        if(helm>230)throw new AssertionError("range timeline "+a.range()+" hp="+a.health()+" enemy="+a.enemyHP()+" rear="+rear+" shots="+shots);
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>2700||++age>850)throw new AssertionError("stalled at "+phase+" age="+age+" helm="+helm+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==16){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){field(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            trace("HELM_SEA ticks="+helm+" left="+left+" right="+right+" smooth="+smoothed+" centred="+righted+
                " reload="+rear+" enemyHit="+scored+" backed="+back+" hp="+c.naval.hp());
            check(left>0&&right>0&&smoothed&&righted&&rear>55&&scored&&back>0&&c.naval.hp()<132&&c.naval.returning(),"manual trial failed");
            check(keysChecked,"no helm controls packet");
            server(mc,SurveyHelm::returned);step(17);return;
        }
        if(c==null||age<6||!painted((CampaignScreen)mc.screen))return;
        var page=(CampaignScreen)mc.screen;var n=c.naval;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyHelm::stage);step(1);}
            case 1,18->{
                if(c.here!=30||n.sailing())return;
                check(c.paused,"port clock");
                if(phase==18)check(c.gold==0&&n.hp()<132&&n.moored()==30&&n.deliveries()==0,"expected damaged return");
                page.keyPressed(70,0,0);page.showPage(2);step(phase+1);
            }
            case 2,19->{if(SurveyMarketPanel.harbour(page))step(phase+1);}
            case 3->{capture("helm-offer");press(page,Button.BUY_SHIP);}
            case 4,20->{
                if(phase==4&&n.boat()==0)return;
                check(phase==4?c.gold==136&&!n.hasWideRig():c.gold==0&&n.hasWideRig(),"shipyard funds");
                press(page,Button.WORKSHOP);
            }
            case 5->{check(n.offer(c,UPGRADE).cost()==118,"purchase price");press(page,Button.RIG);}
            case 6->{
                if(n.boat()!=2)return;
                check(c.gold==18&&n.hp()==132&&n.hasWideRig(),"broad acquisition");
                receipt=n.offer(c,REFIT);check(receipt.enabled()&&receipt.cost()==LABOUR,"refit fee");
                capture("helm-yard");press(page,Button.RIG);
            }
            case 7->{
                if(n.boat()!=1)return;
                check(n.hp()==96&&n.hasWideRig()&&c.gold==6&&!n.offer(c,REFIT).enabled(),"unfunded remount");
                food=c.cargo[0];market=c.sites.get(30).stock[0];cash=c.sites.get(30).cash;
                server(mc,SurveyHelm::saved);press(page,Button.CARGO);
            }
            case 8->press(page,Button.PLUS);
            case 9->press(page,Button.PACK);
            case 10->{
                if(n.hold()!=2)return;
                check(c.cargo[0]==food-2&&n.offer(c,SELL).income()==6,"bad provision quote");
                press(page,Button.CARGO);
            }
            case 11->press(page,Button.SELL_ALL);
            case 12->{
                if(n.hold()!=0)return;
                check(c.gold==12&&c.sites.get(30).cash==cash-6&&c.sites.get(30).stock[0]==market+2,"unfunded yard order");
                Net.send("naval",receipt.code(),receipt.stamp());step(13);
            }
            case 13->{
                check(n.boat()==1&&c.gold==12&&n.offer(c,REFIT).enabled(),"old receipt replay");
                press(page,Button.RIG);
            }
            case 14->{
                if(n.boat()!=2)return;
                check(c.gold==0&&n.hp()==132&&c.cargo[0]==food-2&&n.offer(c,sail(35,CONVOY)).enabled(),"stranded after refit");
                trace("HELM_ACCOUNT opening=200 keel=64 wide=118 refits=12+12 sale=6 gold="+c.gold+" replay=true");
                press(page,Button.ROUTES);
            }
            case 15->{check(n.boat()==2&&!n.sailing(),"charter departure");click(page,Button.CONTRACT);step(25);}
            case 25->{
                if(!c.mission.active())return;
                serial=c.mission.serial;
                server(mc,SurveyHelm::inspected);step(26);
            }
            case 26->{check(c.mission.serial==serial,"ticket");Net.send("fight",serial,FieldMission.NAVAL);step(16);}
            case 17->{Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(18);}
            case 21->{
                check(n.offer(c,REPAIR).cost()>0&&!n.offer(c,REPAIR).enabled()&&n.offer(c,CAREEN).enabled(),"no manual repairs");
                beginDay=c.time;capture("helm-dry");press(page,Button.CARE);
            }
            case 22->{
                if(c.time<=beginDay)return;
                check(c.time==beginDay+240&&n.hp()==132&&n.hasWideRig()&&n.boat()==2&&n.defeats()==1&&
                    c.gold==0&&c.cargo[0]<food-2&&n.offer(c,sail(35,CONVOY)).enabled(),"free day or stranded");
                server(mc,SurveyHelm::saved);step(23);
            }
            case 23->{
                focus(mc,true);trace("HELM_OK actions=paid+stowed+refitted+retreat+careen ticks="+ticks+
                    " hull="+n.hp()+" silver="+c.gold+" food="+c.cargo[0]+" day="+c.day()+" resumed=true reload=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable failure){
            focus(mc,true);trace("HELM_ERROR phase="+phase+" age="+age+" helm="+helm+" "+failure);
            failure.printStackTrace();mc.stop();
        }
    }
}
