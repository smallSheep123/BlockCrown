package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalWatch;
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
import static cn.blockcrown.sim.NavalDuel.OWN;
import static java.lang.Math.*;

/** Actual stock at the quay, one wool binding in the bow gun and smoke
 * drifting onto a raised sail. The campaign and all outcomes stay live. */
final class SurveyBrand {
    private static int phase,age,ticks,serial,helm,run,aim,shot,fire,alarm,caught,out,depart,enemy,cash;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static boolean hidden,seen;
    private static CameraType view;
    private static Vec3 home;
    private static ListTag items;
    private static GameType oldMode;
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
                check("brand".equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch),"outside Survey world");
                action.accept(p);
            }catch(Throwable ex){error=ex;}finally{pending=false;}
        });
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
        if(mc.options.keySprint.isDown())mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(false);mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
        if(mc.player!=null&&mc.getCameraEntity()!=mc.player)mc.setCameraEntity(mc.player);
        mc.options.setCameraType(restore&&view!=null?view:CameraType.FIRST_PERSON);
        mc.options.hideGui=restore&&hidden;
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(p.level().dimension()==Level.OVERWORLD&&p.getServer().isSingleplayerOwner(p.getGameProfile())&&
            c.seed==143752&&c.count()==3&&c.gold==200&&c.encounter<0&&c.naval.boat()==0&&
            !p.getPersistentData().contains(Battle.BACKUP),"unsafe staging");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.cargo[3]==0&&c.here==30&&c.paused,"not at quay");
        data.setDirty();Net.sendView(p,c,0);
        trace("BRAND_PORT seed="+c.seed+" home="+c.here+" wool="+c.sites.get(c.here).stock[3]);
    }
    private static void saved(ServerPlayer p){
        var state=CampaignData.get(p);var c=state.state;
        var b=CampaignData.load(state.save(new CompoundTag())).state;
        check(b.mission.valid(b)&&b.naval.valid(b)&&b.roster.valid(b)&&c.seed==b.seed&&c.time==b.time&&c.random==b.random&&
            b.cargo[3]==1&&c.cargo[3]==1&&b.naval.traffic.hull(4)==enemy&&c.naval.traffic.hull(4)==enemy&&
            c.naval.hp()==b.naval.hp()&&c.gold==b.gold&&c.naval.receipt().equals(b.naval.receipt()),"saved prize or stock");
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.4&&
            items.equals(p.getInventory().save(new ListTag()))&&oldMode==p.gameMode.getGameModeForPlayer(),"inventory or pose");
        for(var e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"unremoved crew or props "+e);
        check(c.naval.defeats()==1&&c.naval.victories()==0&&c.naval.tow()==null&&c.gold==cash,"double award");
        saved(p);
        trace("BRAND_RETURN crew="+c.count()+" wool="+c.cargo[3]+" hull="+c.naval.hp()+
            " enemy="+c.naval.traffic.hull(4)+" removed=true");
    }
    private static void atSea(Minecraft mc){
        if(!live(mc))return;
        var a=ship(mc,OWN);var b=ship(mc,NavalDuel.RAIDER);
        if(a==null||b==null||a.enemyMax()==0||mc.player.getVehicle()!=a)return;
        check(!a.locked()&&!a.ended()&&!a.hauling(),"unexpected boarding");
        if(++helm==1){
            mc.getToasts().clear();
            check(a.enemyMax()==105&&a.force()==3&&a.supplied()&&!a.spent(),"not the smoke crossing");
        }
        if(!a.ready())run++;
        if(!a.spent()){
            mc.options.keyUp.setDown(run<5);
            mc.options.keyJump.setDown(true);
            mc.options.keySprint.setDown(run>=6);
            Vec3 target=b.position().add(0,NavalShip.DECK+7.30,0).subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)toDegrees(atan2(-target.x,target.z)));
            mc.player.setXRot((float)toDegrees(atan2(-target.y,target.horizontalDistance())));
            if(a.ignition()&&a.aim()==NavalWatch.CANVAS&&a.fire()){
                if(++aim==4)capture("brand-aim");
                if(run>=19&&(shot==0||run-shot>=8)){
                    press(mc,"bash");shot=run;
                }
            }
            check(run<60,"not fired aim="+a.aim()+" burning="+a.ignition()+" armed="+a.supplied()+" shot="+shot);
            return;
        }
        check(!a.supplied()&&shot>0,"charge not tracked");
        mc.options.keySprint.setDown(false);mc.options.keyJump.setDown(false);
        if(!seen)for(Entity e:mc.level.entitiesForRendering())
            if(e instanceof NavalShip bolt&&!bolt.isRemoved()&&bolt.kind()==NavalShip.BOLT&&bolt.heat()>0){
                seen=true;break;
            }
        if(fire==0){
            if(a.enemyHeat()==0||b.heat()==0){
                check(run-shot<60,"flame missed age="+(run-shot)+" hp="+a.enemyHP());return;
            }
            fire=run;
            Vec3 f=b.position().subtract(a.position()).normalize();
            Vec3 eye=b.position().subtract(f.scale(17)).add(f.z*11,6.1,-f.x*11);
            camera(mc,eye,b.position().add(0,NavalShip.DECK+4.9,0));
            trace("BRAND_HIT t="+run+" launch="+shot+" heat="+a.enemyHeat()+" enemy="+a.enemyHP()+" bolt="+seen);
        }
        if(run-fire==13)capture("brand-yard");
        if(run-fire==25)focus(mc,false);
        if(a.exposed()&&alarm==0){alarm=run;trace("BRAND_LEE t="+run+" distance="+a.range());}
        if(caught==0){
            if(a.heat()==0){check(run-fire<130,"no downwind warning "+alarm+" foe="+a.enemyHP());return;}
            check(alarm>fire&&run-alarm>=12,"no reaction window");
            caught=run;capture("brand-lee");
        }
        if(run-caught>=5)mc.options.keyDown.setDown(true);
        if(out==0){
            check(run-caught<85,"fire not put out");
            if(a.heat()>0||a.enemyHeat()>0)return;
            out=run;enemy=a.enemyHP();
            check(a.canvas()<14&&enemy<101&&enemy>0&&a.health()>0,"no burn or no sail control");
            trace("BRAND_OUT t="+out+" caught="+caught+" enemy="+enemy+" hull="+a.health()+" sail="+a.canvas());
            capture("brand-reef");
        }
        if(run-out>=5){
            if(++depart==1||depart==10){focus(mc,false);press(mc,"map");}
        }
    }
    private static void test(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>1800||++age>1040)throw new AssertionError("stalled "+phase+" age="+age+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==5){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){atSea(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            check(shot>0&&seen&&out>caught&&aim>=4&&alarm>fire&&c.paused&&c.naval.returning(),"missing fire crossing");
            server(mc,SurveyBrand::returned);step(6);return;
        }
        if(c==null||age<7)return;
        var n=c.naval;
        switch(phase){
            case 0->{
                view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);
                check(!mc.options.toggleSprint().get(),"requires hold-to-sprint in disposable test world");
                server(mc,SurveyBrand::stage);step(1);
            }
            case 1->{if(c.here!=30)return;Net.send("buy",3,2);step(2);}
            case 2->{if(c.cargo[3]!=2||c.gold>=200)return;Net.send("speed",4,0);buy(c,BUY);step(3);}
            case 3->{if(n.boat()!=1)return;buy(c,patrol(35,4));step(4);}
            case 4->{
                if(!c.mission.active())return;
                check(n.contact()==4&&c.cargo[3]==2&&n.hold()==0,"sailing contract changed");
                cash=c.gold;serial=c.mission.serial;
                Net.send("fight",serial,FieldMission.NAVAL);step(5);
            }
            case 6->{Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(7);}
            case 7->{
                if(n.sailing())return;
                check(c.here==30&&n.moored()==30&&n.defeats()==1&&c.cargo[3]==1&&n.hp()>0,"wrong shore");
                server(mc,SurveyBrand::saved);step(8);
            }
            case 8->{
                focus(mc,true);items=null;
                trace("BRAND_OK ticks="+ticks+" arm="+shot+" enemyBurn="+fire+" warning="+alarm+
                    " caught="+caught+" reef="+out+" cost=1 loaded=true cleanup=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{test(mc);}catch(Throwable ex){
            focus(mc,true);trace("BRAND_ERROR phase="+phase+" run="+run+" shot="+shot+" alarm="+alarm+
                " fire="+fire+" caught="+caught+" "+ex);ex.printStackTrace();mc.stop();
        }
    }
}
