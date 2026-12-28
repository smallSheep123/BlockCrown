package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalSpeech;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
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
import net.minecraft.core.BlockPos;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.Survey.*;
import static java.lang.Math.*;

/** Same merchant attack twice. The only initial fixture is the starting port.
 * No cargo, privateers, positions, clock or battle outcomes are injected.
 * Reload a real campaign snapshot after the first voyage to try the other choice. */
final class SurveyBeacon {
    private static int phase,age,ticks,ticket,helm,shots,price,side;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static CompoundTag atSea;
    private static ListTag items;
    private static Vec3 home;
    private static GameType oldMode;
    private static boolean hidden,photo,hit,reloaded,called,struck;
    private static int calling,damage,wake;
    private static CameraType view;
    private static int remaining,cell;
    private static double crossingX,crossingY;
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
    private static CompoundTag saved(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        var tag=data.save(new CompoundTag());
        var b=CampaignData.load(tag.copy()).state;
        check(b.naval.valid(b)&&b.mission.valid(b)&&b.roster.valid(b)&&b.seed==c.seed&&b.time==c.time&&
            c.gold==b.gold&&c.encounter==b.encounter&&c.mission.serial==b.mission.serial&&c.random==b.random&&
            c.naval.responding()==b.naval.responding()&&c.naval.listening()==b.naval.listening()&&
            c.naval.call(c).equals(b.naval.call(b))&&c.naval.contact()==b.naval.contact()&&c.naval.hp()==b.naval.hp()&&
            c.naval.reliefCell(c)==b.naval.reliefCell(b)&&c.naval.reliefHours(c)==b.naval.reliefHours(b)&&
            c.naval.deliveries()==b.naval.deliveries()&&c.naval.traffic.raids()==b.naval.traffic.raids()&&
            c.naval.traffic.sales()==b.naval.traffic.sales()&&c.naval.receipt().equals(b.naval.receipt()),"save drift");
        return tag;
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
        trace("BEACON_START seed="+c.seed+" port="+c.here+" cash="+c.gold+" at="+c.time);
    }
    private static void inspect(Campaign c){
        var n=c.naval;
        var cargo=n.traffic.at(c,0);var raider=n.traffic.at(c,4);
        check(c.mission.serial==ticket&&c.mission.type==FieldMission.NAVAL&&c.mission.action==PASSAGE&&
            c.mission.allowed(c)==3&&c.mission.forecast(c)==7&&c.paused&&c.time==249&&
            n.responding()&&n.protecting()&&!n.escort()&&n.due()==0&&n.contact()==4&&n.trader()==0&&
            n.merchantOrigin()==35&&!n.calls.available(c)&&!n.call(c).isBlank()&&n.traffic.raids()==0,"wrong distress");
        check(raider!=null&&cargo!=null&&cargo.loaded()&&cargo.goods()==0&&cargo.from()==35&&cargo.to()==30&&
            hypot(c.x-cargo.x(),c.y-cargo.y())>4.5&&hypot(c.x-cargo.x(),c.y-cargo.y())<=24&&
            hypot(raider.x()-cargo.x(),raider.y()-cargo.y())<=1.85&&n.reliefHours(c)==2&&
            n.reliefCell(c)==cell&&cell>=0&&c.x==crossingX&&c.y==crossingY,
            "not a real merchant interception");
    }
    private static void skip(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(c.here==35&&c.time==297&&c.paused&&!c.mission.active()&&c.encounter<0&&c.gold==price&&c.naval.trips()==1&&
            c.naval.traffic.raids()==1&&c.naval.victories()==0&&c.naval.defeats()==0&&c.naval.hp()==96&&
            c.naval.deliveries()==0&&c.naval.salvage.taken(4)!=null,"bypass counted as a battle");
        var lost=c.naval.salvage.taken(4);
        check(lost.count()==4&&lost.item()==0&&lost.source()==35&&lost.destination()==30&&lost.lostAt()==249,
            "different cargo was robbed");
        saved(p);
        trace("BEACON_PASS t="+c.time+" cargo="+lost+" cash="+c.gold+" hp="+c.naval.hp());
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"unsafe reload");
        var data=CampaignData.load(atSea.copy());inspect(data.state);
        p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
        check(CampaignData.get(p)==data,"snapshot did not load");
        data.setDirty();Net.sendView(p,data.state,0);
    }
    private static void muster(ServerPlayer p){
        var c=CampaignData.get(p).state;inspect(c);
        int hulls=0,own=0,foe=0;
        for(Entity actor:p.serverLevel().getAllEntities()){
            if(actor instanceof NavalShip s&&!s.isRemoved()&&s.kind()<NavalShip.FLOOR){
                check(s.convoy(),"not a merchant encounter");
                if(s.kind()==NavalDuel.MERCHANT)check(s.health()>0&&s.side()==side,"merchant hull or colours");
                hulls++;
            }else if(actor instanceof Soldier s&&s.isAlive()){
                check(s.getVehicle() instanceof NavalShip b&&b.kind()==(s.friendly()?NavalDuel.OWN:NavalDuel.RAIDER),
                    "duplicate merchant crew");
                if(s.friendly()){check(s.rosterId>0,"unnumbered sailor");own++;}else foe++;
            }
        }
        check(hulls==3&&own==3&&foe==7,"ships and crews "+hulls+" "+own+" "+foe);
        double radius=hypot(p.getX()-Terrain.blockX(cell%Terrain.W),p.getZ()-Terrain.blockZ(cell/Terrain.W));
        check(radius<50&&hypot(p.getX()-Terrain.blockX(c.x),p.getZ()-Terrain.blockZ(c.y))>120,"did not divert "+radius);
        trace("BEACON_MUSTER hulls="+hulls+" roster="+own+" foes="+foe+" flag="+side+" relief="+cell+" range="+round(radius));
    }
    private static void cleared(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.3&&
            p.gameMode.getGameModeForPlayer()==oldMode&&items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,"failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
        var n=c.naval;
        var cargo=n.traffic.at(c,0);
        check(cargo!=null&&cargo.loaded()&&cargo.from()==35&&cargo.to()==30&&n.traffic.at(c,4)==null&&
            c.time==269&&c.x==crossingX&&c.y==crossingY&&n.traffic.sales()==0&&n.traffic.raids()==0&&n.salvage.taken(4)==null&&
            !n.returning()&&n.victories()==1&&n.defeats()==0&&n.deliveries()==0&&n.due()==0&&
            c.gold==price+8&&!n.responding()&&!n.listening()&&n.receipt().contains("商船脱险续航"),"rescue or payout");
        saved(p);
        trace("BEACON_SAVED hull="+n.hp()+" merchant="+remaining+" active="+cargo.loaded()+" cash="+c.gold+" removed=true");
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
    // Unaltered water before/after the Horizon overlay, from the same
    // frame. Record the sea sections still streaming under a high camera.
    private static final Consumer<RenderLevelStageEvent> RAW=e->soundings(e,false),FINISH=e->soundings(e,true);
    private static boolean listening;
    private static int waterPass;
    private static void sample(boolean on){
        if(listening==on)return;
        listening=on;
        var bus=MinecraftForge.EVENT_BUS;
        if(on){
            waterPass=0;
            bus.addListener(EventPriority.HIGHEST,false,RenderLevelStageEvent.class,RAW);
            bus.addListener(EventPriority.LOWEST,false,RenderLevelStageEvent.class,FINISH);
        }else{
            bus.unregister(RAW);bus.unregister(FINISH);
        }
    }
    private static void soundings(RenderLevelStageEvent event,boolean finalPass){
        if(!listening||waterPass>3||event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS||
            (waterPass%2==1)!=finalPass||helm<(waterPass<2?22:46))return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||!(mc.getCameraEntity() instanceof ArmorStand))return;
        var eye=event.getCamera().getPosition();
        boolean early=waterPass<2;
        String label=early?"initial":"steady";
        if(!finalPass){
            int n=0,loaded=0,ready=0;
            var at=new BlockPos.MutableBlockPos();
            for(int i=-3;i<=3;i++)for(int k=-3;k<=3;k++){
                int x=((int)floor(eye.x)>>4)+i,z=((int)floor(eye.z)>>4)+k;
                n++;
                if(mc.level.getChunkSource().getChunkNow(x,z)==null)continue;
                loaded++;
                if(mc.levelRenderer.isChunkCompiled(at.set(16*x,Terrain.SEA,16*z)))ready++;
            }
            trace("BEACON_WATER "+label+" helm="+helm+" eye="+eye+" distance="+round(mc.player.position().distanceTo(eye))+
                " view="+mc.options.getEffectiveRenderDistance()+" loaded="+loaded+"/"+n+" compiled="+ready+
                " time="+mc.level.getDayTime()+" sky="+mc.level.getSkyDarken(event.getPartialTick()));
        }
        capture("beacon-"+label+(finalPass?"-water":"-raw"));
        waterPass++;
    }
    private static void focus(Minecraft mc,boolean restore){
        sample(false);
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
        int w=min(290,s.width-18),x=(s.width-w)/2,y=(s.height-148)/2;
        check(s.mouseClicked(x+dx,y+dy,0),"no control at "+dx+","+dy+" step="+phase);
    }
    private static void port(CampaignScreen s,int op){
        var panel=SurveyMarketPanel.bounds(s);
        int x=panel.x(),y=panel.y(),w=panel.w(),h=panel.h();
        int dx=switch(op){case 1->25;case 2->w-35;default->w/2;};
        int dy=switch(op){case 1->73;case 2->93;default->h-15;};
        check(s.mouseClicked(x+dx,y+dy,0),"missing port action "+op+" at "+(x+dx)+","+(y+dy));
    }
    private static void helm(Minecraft mc){
        if(!live(mc))return;
        var a=ship(mc,NavalDuel.OWN);var b=ship(mc,NavalDuel.RAIDER);var m=ship(mc,NavalDuel.MERCHANT);
        if(a==null||b==null||m==null||mc.player.getVehicle()!=a||a.enemyMax()==0||a.ended())return;
        if(++helm==1){mc.getToasts().clear();server(mc,SurveyBeacon::muster);}
        check(!a.locked()&&!a.hauling()&&a.escorts()==0&&a.convoy(),"unexpected grapple or escort");
        if(a.fire()&&a.enemyHP()>0&&helm%3==1){shots++;press(mc,"bash");}
        if(a.enemyHP()>0&&a.enemyHP()<a.enemyMax())hit=true;
        remaining=a.merchantHP();
        var cue=NavalSpeech.decode(a.voice());
        if(cue==NavalSpeech.Cue.DISTRESS){
            called=true;
            if(++calling==6)capture("beacon-owner");
        }
        if(cue==NavalSpeech.Cue.STRUCK){
            check(remaining>0&&remaining<NavalDuel.FREIGHT,"false hit report");
            struck=true;
            if(++damage==6)capture("beacon-hit");
        }
        if(helm==15){
            Vec3 centre=a.position().add(b.position()).add(m.position()).scale(1.0/3.0).add(0,3.8,0);
            Vec3 line=b.position().subtract(a.position()).horizontalDistance()>.01?
                b.position().subtract(a.position()).normalize():new Vec3(1,0,0);
            camera(mc,centre.add(line.z*34,19,-line.x*34),centre);
            sample(true);
        }
        if(helm==30){capture("beacon-intercept");photo=true;}
        if(helm==55)focus(mc,false);
        if(helm==90)capture("beacon-protect");
        if(helm>=141&&wake==0){
            var lead=a.speed()>b.speed()?a:b;
            if(m.speed()>lead.speed())lead=m;
            if(lead.speed()>58){
                wake=helm;
                camera(mc,lead.station(-1,-23).add(0,13,0),lead.station(0,-8));
                trace("BEACON_WAKE ship="+lead.kind()+" speed="+lead.speed()+" sky="+mc.level.getSkyDarken(0));
            }
        }
        if(wake>0&&helm-wake==6)capture("beacon-wake");
        if(wake>0&&helm-wake==11)focus(mc,false);
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>2900||++age>1200)throw new AssertionError("stalled "+phase+" age="+age+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==11){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){helm(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            check(called&&struck&&hit&&photo&&shots>=4&&remaining>0,"incomplete exchange call="+called+" hit="+struck);
            server(mc,SurveyBeacon::cleared);step(12);return;
        }
        if(c==null||age<7)return;
        var s=(CampaignScreen)mc.screen;var n=c.naval;
        if(!painted(s))return;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyBeacon::stage);step(1);}
            case 1->{if(c.here!=30)return;Net.send("speed",4,0);buy(c,BUY);step(2);}
            case 2->{if(n.boat()!=1)return;Net.send("wait",18,0);step(3);}
            case 3->{
                if(!c.paused||c.time!=240)return;
                check(n.offer(c,listen(35)).enabled()&&n.offer(c,listen(35)).cost()==n.offer(c,sail(35,PASSAGE)).cost(),"watch price");
                s.showPage(2);step(4);
            }
            case 4->{if(SurveyMarketPanel.harbour(s))step(5);}
            case 5->{port(s,1);step(6);}
            case 6->{port(s,2);step(7);}
            case 7->{capture("beacon-passage");port(s,3);step(8);}
            case 8->{
                if(!c.mission.active())return;
                ticket=c.mission.serial;cell=n.reliefCell(c);crossingX=c.x;crossingY=c.y;
                inspect(c);side=c.sites.get(35).faction;price=c.gold;
                server(mc,p->{inspect(CampaignData.get(p).state);atSea=saved(p);});step(9);
            }
            case 9->{capture("beacon-call");click(s,90,91);step(10);}
            case 10->{
                if(reloaded){
                    if(!c.mission.active()||age<14)return;
                    inspect(c);click(s,90,70);step(11);
                }else if(!n.sailing()){
                    check(c.here==35,"missed bypass");reloaded=true;server(mc,SurveyBeacon::skip);age=0;
                }
            }
            case 12->{
                var words=SurveyFaces.read(SurveyFaces.read(s,"harbour"),"words");
                String speech=n.calls.speech(c);
                check(speech.startsWith("船主：")&&(speech+"\n"+n.receipt()).equals(words)&&n.receipt().contains("绕航 2 小时"),
                    "missing rescue or travel statement "+words);
                capture("beacon-saved");Net.send("withdraw",ticket,FieldMission.NAVAL);Net.send("pause",0,0);step(13);
            }
            case 13->{
                if(n.sailing())return;
                check(c.here==35&&c.time==315&&c.paused&&!c.mission.active()&&n.traffic.raids()==0&&c.gold==price+8&&
                    n.traffic.sales()==2&&
                    n.victories()==1&&n.defeats()==0&&n.deliveries()==0&&n.trips()==1,"duplicate payment");
                server(mc,SurveyBeacon::saved);step(14);
            }
            case 14->{
                focus(mc,true);lastPanel=null;atSea=null;
                trace("BEACON_OK ticks="+ticks+" helm="+helm+" keypresses="+shots+" trader="+remaining+
                    " hp="+n.hp()+" port="+c.here+" wake="+wake+" owner="+calling+" struck="+damage+" bypass=lost4 saved=4 wins=1 detour=2h sold=2 loaded=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}catch(Throwable failure){
            focus(mc,true);trace("BEACON_ERROR phase="+phase+" age="+age+" helm="+helm+" shots="+shots+" merchant="+remaining+" "+failure);
            failure.printStackTrace();mc.stop();
        }
    }
}
