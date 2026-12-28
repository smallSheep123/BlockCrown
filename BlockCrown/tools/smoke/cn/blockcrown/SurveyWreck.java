package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalFleet;
import cn.blockcrown.sim.NavalCrew;
import cn.blockcrown.sim.Roster;
import java.util.Arrays;
import java.util.HashSet;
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
import static cn.blockcrown.sim.NavalDuel.CUTTER;
import static cn.blockcrown.sim.NavalDuel.OWN;
import static java.lang.Math.*;

/** Survey only. The same damaged flagship and eight people, first retiring
 * early, then fighting in the ordinary formation, finally guarding with Z.
 * Reload the actual result saved during the final lifeline animation. */
final class SurveyWreck {
    private static int phase,age,ticks,serial,helm,round,wash;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static boolean hidden,shot;
    private static CameraType view;
    private static Vec3 home;
    private static ListTag items;
    private static GameType oldMode;
    private static CompoundTag start,locked;
    private static final int[] party=new int[9];
    private static final HashSet<Integer> picked=new HashSet<>();
    private static volatile int winched;
    private static String result;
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
                check("wreck".equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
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
            c.naval.fleet.watch()==b.naval.fleet.watch()&&c.naval.fleet.count()==b.naval.fleet.count()&&
            c.naval.fleet.hull(1)==b.naval.fleet.hull(1)&&c.naval.fleet.hull(0)==b.naval.fleet.hull(0)&&
            c.gold==b.gold&&c.naval.defeats()==b.naval.defeats()&&c.naval.receipt().equals(b.naval.receipt()),"lost formation");
        for(int i=1;i<=8;i++){
            var first=c.roster.get(c,i);var next=b.roster.get(b,i);
            check(first!=null&&next!=null&&first.role==next.role&&first.fights==next.fights&&first.kills==next.kills&&
                first.status==next.status&&first.wounds==next.wounds&&first.name.equals(next.name)&&first.issued(c)==next.issued(b),"reloaded entry "+i);
        }
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(p.level().dimension()==Level.OVERWORLD&&p.getServer().isSingleplayerOwner(p.getGameProfile())&&
            c.seed==143748&&c.count()==3&&c.gold==200&&c.encounter<0&&c.naval.boat()==0&&
            !p.getPersistentData().contains(Battle.BACKUP),"unsafe staging");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        try{
            var hire=Roster.class.getDeclaredMethod("recruit",Campaign.class,int.class,int.class,int.class,String.class);
            hire.setAccessible(true);hire.invoke(c.roster,c,0,5,30,"市镇募兵");
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        check(c.count()==8&&c.company.injured(c)==0,"wrong fixture");
        data.setDirty();Net.sendView(p,c,0);
    }
    private static void damage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.here==30&&c.paused&&c.time==60&&c.naval.hp()==96&&c.naval.fleet.manned(c)==1&&c.gold==52,"shipyard bill");
        try{
            var hull=Naval.class.getDeclaredField("hull");
            hull.setAccessible(true);hull.setInt(c.naval,32);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        saved(p);data.setDirty();Net.sendView(p,c,0);
        trace("WRECK_START seed="+c.seed+" fixture=port30 recruits=5 keel=32/96 paid=148");
    }
    private static void reload(ServerPlayer p,CompoundTag snap){
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"reloaded inside a scene");
        var data=CampaignData.load(snap.copy());
        p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
        check(CampaignData.get(p)==data,"load failed");
        data.setDirty();Net.sendView(p,data.state,0);
    }
    private static void remember(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.naval.contact()==3&&c.mission.type==FieldMission.NAVAL&&c.mission.action==PATROL&&c.mission.allowed(c)==8&&
            c.gold==52&&c.naval.hp()==32&&c.naval.fleet.hull(0)==68&&c.naval.defeats()==0,"wrong encounter");
        start=data.save(new CompoundTag());saved(p);
        serial=c.mission.serial;
        var list=new NavalCrew(c);Arrays.fill(party,-1);
        check(list.aboard()==6&&list.size()==8,"wrong assignment");
        for(int i=0;i<list.size();i++)party[c.roster.slot(c,list.role(i),list.seat(i)).id]=list.vessel(i);
        trace("WRECK_PLAN ticket="+serial+" vessels="+Arrays.toString(party));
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
    private static void deployed(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP)&&c.mission.active(),"no battle");
        var seen=new HashSet<Integer>();
        for(var e:p.serverLevel().getAllEntities())if(e instanceof Soldier s&&s.friendly()&&s.isAlive()){
            check(seen.add(s.rosterId)&&s.rosterId>0&&s.getVehicle() instanceof NavalShip n&&n.kind()==party[s.rosterId],
                "wrong deck or double berth "+s.rosterId);
            var man=c.roster.get(c,s.rosterId);
            check(man!=null&&s.role==man.role&&s.equipped()==man.issued(c)&&s.getMainHandItem()!=null&&
                !s.getMainHandItem().isEmpty(),"kit mismatch "+s.rosterId);
        }
        check(seen.size()==8,"missing crew");
    }
    private static void outcome(Campaign c){
        boolean foundered=round>0;
        check(!c.mission.active()&&c.encounter<0&&c.paused&&c.naval.sailing()&&c.naval.returning()&&c.naval.defeats()==1&&
            c.naval.victories()==0&&c.gold==52&&c.naval.fleet.hull(0)>0&&c.naval.hp()==(foundered?0:32),"wrong return "+c.message);
        int admitted=0;
        for(int id=1;id<=8;id++){
            var man=c.roster.get(c,id);
            boolean wet=foundered&&party[id]==OWN&&!picked.contains(id);
            check(man!=null&&man.status==(wet?Roster.WOUNDED:Roster.READY)&&man.wounds==(wet?1:0)&&
                man.fights==(foundered?1:0)&&man.together==man.fights,"wrong field credit "+id+" "+c.naval.receipt());
            if(wet)admitted++;
        }
        check(c.company.injured(c)==admitted&&c.company.occupied(c)==8&&c.count()+admitted==8,"lost or extra persons");
        if(foundered)check(c.naval.receipt().contains("落水收治 "+admitted+" 人")&&
            c.naval.receipt().contains("海战失利")&&!c.naval.receipt().contains("脱离海战"),"late retreat changed the result");
        if(round==2)check(!picked.isEmpty()&&picked.size()<=2&&
            c.naval.receipt().contains("僚舰接救 "+picked.size()+" 人"),"lifelines missing");
    }
    private static void verdict(ServerPlayer p){
        check(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"left before verdict");
        var c=CampaignData.get(p).state;
        for(var e:p.serverLevel().getAllEntities())if(e instanceof NavalShip n&&n.cutter()&&!n.isRemoved()){
            for(int i=0;i<2;i++)if(n.rescueLine(i)!=0){
                Entity actor=p.serverLevel().getEntity(n.rescueLine(i));
                check(actor instanceof Soldier s&&s.friendly()&&s.isAlive()&&party[s.rosterId]==OWN&&
                    !s.isPassenger()&&s.distanceTo(n)<24&&picked.add(s.rosterId),"not a line to a live flag sailor");
            }
        }
        check(round==2?!picked.isEmpty():picked.isEmpty(),"silent escort collected survivors");
        outcome(c);saved(p);
        result=c.naval.receipt();locked=CampaignData.get(p).save(new CompoundTag());
        trace("WRECK_LOCK trial="+round+" sameFrameSave=true picked="+picked+" patients="+c.company.injured(c)+" receipt="+result);
    }
    private static void people(ServerPlayer p){
        if(p.level().dimension()!=Battle.DIM)return;
        for(var e:p.serverLevel().getAllEntities())if(e instanceof NavalShip n&&n.cutter()&&!n.isRemoved()){
            int now=0;
            for(var s:n.getPassengers())if(s instanceof Soldier hand&&picked.contains(hand.rosterId))now++;
            if(now==picked.size()){
                check(n.getPassengers().size()==2+now,"overloaded boat");winched=now;
            }
        }
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.4&&
            items.equals(p.getInventory().save(new ListTag()))&&oldMode==p.gameMode.getGameModeForPlayer(),"inventory or pose");
        for(var e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"unremoved crew or props "+e);
        outcome(c);saved(p);
        if(round>0)check(result.equals(c.naval.receipt())&&locked!=null,"changed after verdict");
        trace("WRECK_RETURN trial="+round+" crew="+c.count()+" patients="+c.company.injured(c)+" removed=true");
        if(round==2){
            check(winched==picked.size(),"passenger never reached rail");
            reload(p,locked);
            c=CampaignData.get(p).state;outcome(c);
            check(c.naval.receipt().equals(result),"loaded stale outcome");
        }else reload(p,start);
    }
    private static void atSea(Minecraft mc){
        if(!live(mc))return;
        var flag=ship(mc,OWN);var wing=ship(mc,CUTTER);
        if(flag==null||wing==null||flag.enemyMax()==0)return;
        if(!flag.ended()){
            if(mc.player.getVehicle()!=flag)return;
            if(++helm==1){
                mc.getToasts().clear();server(mc,SurveyWreck::deployed);
                if(round==2)press(mc,"wall");
            }
            if(round==0){
                if(helm==12||helm==20)press(mc,"map");
                return;
            }
            mc.options.keyDown.setDown(flag.health()==32); // stop, do not repair the old damage
            if(round==2&&helm==16)press(mc,"wall");
            return;
        }
        check(round>0&&flag.health()==0,"unexpected sea outcome");
        if(++wash==1){
            focus(mc,false);
            server(mc,SurveyWreck::verdict);
            if(round==2)press(mc,"map");
        }
        if(round==2){
            if(wash==5)press(mc,"map");
            if(wash==7){
                Vec3 d=wing.position().subtract(flag.position()).normalize();
                Vec3 at=flag.position().lerp(wing.position(),.50);
                at=new Vec3(at.x,NavalShip.WATER+1.45,at.z);
                camera(mc,at.add(-d.z*19,8.5,d.x*19),at);
            }
            if(wash==16){capture("wreck-line");shot=true;}
            if(wash>=33&&winched==0)server(mc,SurveyWreck::people);
            if(wash>=45&&winched>0&&wing.getPassengers().size()==2+winched&&mc.options.hideGui){
                capture("wreck-aboard");focus(mc,false);
            }
        }
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>3200||++age>960)throw new AssertionError("stalled "+phase+" age="+age+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==6){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){atSea(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            check(helm>0&&(round==0?wash==0:locked!=null)&&(round!=2||shot),"missing live encounter");
            server(mc,SurveyWreck::returned);step(7);return;
        }
        if(c==null||age<7)return;
        var n=c.naval;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyWreck::stage);step(1);}
            case 1->{if(c.here!=30||c.count()!=8)return;Net.send("speed",4,0);buy(c,BUY);step(2);}
            case 2->{if(n.boat()!=1)return;buy(c,NavalFleet.BUILD);step(3);}
            case 3->{if(n.fleet.count()!=1)return;server(mc,SurveyWreck::damage);step(4);}
            case 4->{if(n.hp()!=32)return;buy(c,patrol(35,3));step(5);}
            case 5->{if(!c.mission.active())return;server(mc,SurveyWreck::remember);step(9);}
            case 9->{
                if(c.mission.serial!=serial||!c.mission.active())return;
                helm=wash=winched=0;locked=null;picked.clear();result=null;
                Net.send("fight",serial,FieldMission.NAVAL);step(6);
            }
            case 7->{
                if(round<2){round++;step(9);return;}
                check(!c.mission.active()&&n.hp()==0&&result.equals(n.receipt()),"changed after restoring locked save");
                Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(8);
            }
            case 8->{
                if(n.sailing())return;
                check(c.here==30&&n.moored()==30&&n.hp()==0&&n.defeats()==1&&n.victories()==0&&c.gold==52&&
                    !n.offer(c,sail(35,PASSAGE)).enabled(),"tow or stale message");
                capture("wreck-yard");buy(c,CAREEN);step(10);
            }
            case 10->{
                if(n.hp()!=96)return;
                check(n.fleet.hull(0)==68&&n.offer(c,sail(35,PASSAGE)).enabled()&&c.company.occupied(c)==8,"post-wreck repair");
                server(mc,SurveyWreck::saved);step(11);
            }
            case 11->{
                focus(mc,true);start=locked=null;items=null;
                trace("WRECK_OK ticks="+ticks+" early=true sank=true doubleM=true secured="+winched+
                    " loadedDuringAnimation=true cleaned=true careened=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}catch(Throwable ex){
            focus(mc,true);trace("WRECK_ERROR trial="+round+" phase="+phase+" helm="+helm+" wash="+wash+" "+ex);
            ex.printStackTrace();mc.stop();
        }
    }
}
