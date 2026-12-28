package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalGangway;
import net.minecraft.world.phys.AABB;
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

/** Copy-free deck evidence in an isolated Survey save. Only the spawn
 * location is a fixture. Hire, buy, pursue, grapple, give the charge and
 * walk the aft plank via normal commands and controls. No test teleports,
 * staged actors, altered combat values or clock edits in the battle. */
final class SurveyGangway {
    private static final double TOP=NavalShip.WATER+NavalShip.DECK;
    private static int phase,age,ticks,serial,helm,board,hp,cash,stern;
    private static volatile int sampled,passages,lanes,water,touched,contacts;
    private static volatile double hero=-10;
    private static double beside;
    private static boolean hooked,first,above,detail;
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
        trace("GANGWAY_START seed="+c.seed+" fixture=port30 gold="+c.gold+" crew="+c.count());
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
        check(c.mission.serial==serial&&c.mission.type==FieldMission.NAVAL&&c.mission.allowed(c)==6&&c.naval.opposition(c)==7&&
            c.parties.get(c.mission.slot).count==7&&c.naval.traffic.crew(4)==7&&
            c.naval.contact()==4&&c.naval.heavyRaider(c)&&c.naval.fleet.manned(c)==0,"not heavy boat two: "+c.mission.allowed(c)+"/"+c.naval.opposition(c)+" contact="+c.naval.contact());
        var d=new NavalDuel(c);
        check(d.raiderHeavy()&&d.canFire()&&d.guard.rows()==0,"invalid opening");
        saved(p);
        trace("GANGWAY_LANE contact="+c.naval.contact()+" range="+Math.round(d.distance())+
            " wind="+d.windPoint()+" force="+d.force()+" bearing="+d.bearing()+" gold="+c.gold);
    }
    private static void muster(ServerPlayer p){
        int us=0,them=0;
        var roster=new java.util.HashSet<Integer>();
        for(Entity e:p.serverLevel().getAllEntities())if(e instanceof Soldier s&&s.isAlive()){
            check(s.getVehicle() instanceof NavalShip ship&&ship.kind()==(s.friendly()?NavalDuel.OWN:NavalDuel.RAIDER),"misplaced crew");
            if(s.friendly()){
                check(s.rosterId>0&&roster.add(s.rosterId),"missing or repeated sailor");us++;
            }else them++;
        }
        check(us==6&&them==7,"on deck "+us+"/"+them);
        trace("GANGWAY_MUSTER roster="+us+" standingCrew="+them);
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.3&&
            p.gameMode.getGameModeForPlayer()==oldMode&&items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,"failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
        check(c.naval.defeats()==1&&c.naval.victories()==0&&c.naval.returning()&&c.gold==cash&&c.naval.fleet.count()==0,"unearned payment");
        saved(p);
        trace("GANGWAY_AFLOAT hp="+c.naval.hp()+" retained=true actors=0 backup=false");
    }
    private static NavalGangway deck(NavalShip a,NavalShip b){
        return new NavalGangway(a.getX(),a.getZ(),b.getX(),b.getZ());
    }
    private static void sample(ServerPlayer p){
        NavalShip a=null,b=null;int plates=0,masts=0;
        for(Entity actor:p.serverLevel().getAllEntities())if(actor instanceof NavalShip n&&!n.isRemoved())
            switch(n.kind()){
                case NavalDuel.OWN->a=n;
                case NavalDuel.RAIDER->b=n;
                case NavalShip.FLOOR->{check(n.canBeCollidedWith()&&!n.isPickable(),"bad floor flags");plates++;}
                case NavalShip.POST->masts++;
            }
        check(a!=null&&b!=null&&a.locked()&&b.locked()&&plates==16&&masts==2&&!p.isPassenger(),"missing decks");
        var d=deck(a,b);
        if(sampled++==0){
            for(int i=-6;i<=6;i++)for(int j=-6;j<=6;j++){
                double x=d.x(i,j),z=d.z(i,j);
                AABB box=new AABB(x-.24,TOP-.08,z-.24,x+.24,TOP-.005,z+.24);
                boolean gap=p.level().getEntityCollisions(p,box).isEmpty();
                check(gap==(i==0&&abs(j)<4),"wrong deck support "+i+","+j);
                if(gap)water++;
            }
            check(water==7,"missing open channel");
            trace("GANGWAY_GRID solid=162 water="+water+" plates="+plates+" masts="+masts);
        }
        double u=d.u(p.getX(),p.getZ()),v=d.v(p.getX(),p.getZ());
        if(abs(p.getY()-TOP)<.23&&p.onGround()){
            hero=max(hero,u);
            if(abs(u)<.8&&abs(v)>=3.8)passages|=v<0?1:2;
        }
        for(Entity e:p.serverLevel().getAllEntities())if(e instanceof Soldier s&&s.isAlive()&&!s.isPassenger()){
            if(s.hurtTime>0)contacts++;
            if(abs(s.getY()-TOP)>.23||!s.onGround())continue;
            u=d.u(s.getX(),s.getZ());v=d.v(s.getX(),s.getZ());
            if(abs(v)>=3.8&&abs(v)<=7.2){
                if(abs(u)<1.94)lanes|=v<0?1:2;
                if(abs(u)<.8)passages|=v<0?1:2;
            }
            if(s.friendly()?u>1.05:u< -1.05)touched++;
        }
    }
    private static Vec3 spot(NavalGangway d,double u,double v,double up){
        return new Vec3(d.x(u,v),TOP+up,d.z(u,v));
    }
    private static void onFoot(Minecraft mc,NavalGangway d){
        var player=mc.player;
        double u=d.u(player.getX(),player.getZ());
        if(++board==1){
            focus(mc,false);mc.getToasts().clear();
            stern=d.v(player.getX(),player.getZ())<0?-1:1;
            beside=u;press(mc,"charge");
        }
        if(board<35){
            Vec3 to=spot(d,3.35,stern*5.35,0).subtract(player.position());
            player.setYRot((float)toDegrees(atan2(-to.x,to.z)));player.setXRot(12);
            mc.options.keyUp.setDown(u<1.15);
            if(board==7){capture("gangway-deck");first=true;}
        }
        if(board==35){
            focus(mc,false);
            camera(mc,spot(d,.28,-stern*5.2,15.4),spot(d,0,0,.35));
        }
        if(board==41){capture("gangway-above");above=true;}
        if(board==47)camera(mc,spot(d,.25,stern*12.8,3.35),spot(d,.1,stern*3.55,1.3));
        if(board==53){capture("gangway-skirmish");detail=true;}
        if(board==61)focus(mc,false);
        if(board==3||board>=9&&board<=66&&board%4==1)server(mc,SurveyGangway::sample);
        if(board==73||board==79)press(mc,"map");
    }
    private static void field(Minecraft mc){
        if(!live(mc))return;
        var a=ship(mc,NavalDuel.OWN);var b=ship(mc,NavalDuel.RAIDER);
        if(a==null||b==null||a.enemyMax()==0)return;
        if(a.locked()&&!mc.player.isPassenger()){onFoot(mc,deck(a,b));return;}
        if(a.hauling()){focus(mc,false);return;}
        if(mc.player.getVehicle()!=a||a.ended())return;
        helm++;
        if(helm==1){mc.getToasts().clear();server(mc,SurveyGangway::muster);}
        mc.options.keyUp.setDown(true);
        int aim=a.bearing();
        mc.options.keyLeft.setDown(aim< -5);mc.options.keyRight.setDown(aim>5);
        if(a.board()&&helm%3==0){
            if(!hooked)trace("GANGWAY_HOOK t="+helm+" distance="+a.range()+" hull="+a.health()+" target="+a.enemyHP());
            hooked=true;press(mc,"bash");
        }
        check(helm<570,"missed hook "+a.range()+" "+aim);
    }
    private static String crossings(){
        return "sampled="+sampled+" wet="+water+" aiApproaches="+lanes+" crossings="+passages+
            " across="+touched+" hero="+round(beside*10)+"->"+round(hero*10)+" hurtSamples="+contacts;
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
            trace("GANGWAY_OBSERVED "+crossings());
            check(hooked&&first&&above&&detail&&board>=73&&c.naval.returning(),"incomplete boarding");
            check(sampled>=10&&water==7&&beside< -1&&hero>0&&lanes==3&&passages!=0&&contacts>0,
                "missing physical crossing "+crossings());
            hp=c.naval.hp();server(mc,SurveyGangway::returned);step(7);return;
        }
        if(c==null||age<5)return;
        var n=c.naval;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyGangway::stage);step(1);}
            case 1->{if(c.here!=30)return;Net.send("speed",4,0);Net.send("hire",3,0);step(2);}
            case 2->{if(c.count()!=6)return;buy(c,BUY);step(3);}
            case 3->{if(n.boat()!=1)return;cash=c.gold;buy(c,patrol(35,4));step(4);}
            case 4->{
                if(!c.mission.active())return;
                serial=c.mission.serial;server(mc,SurveyGangway::inspect);step(5);
            }
            case 5->{check(c.mission.serial==serial,"changed ticket");Net.send("fight",serial,FieldMission.NAVAL);step(6);}
            case 7->{Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(8);}
            case 8->{
                if(n.sailing())return;
                check(c.here==30&&n.moored()==30&&n.hp()==hp&&n.defeats()==1&&n.victories()==0&&
                    n.deliveries()==0&&n.tow()==null&&c.gold==cash,"wrong return or duplicate prize");
                server(mc,SurveyGangway::saved);step(9);
            }
            case 9->{
                focus(mc,true);
                trace("GANGWAY_OK ticks="+ticks+" helm="+helm+" "+crossings()+
                    " deck="+board+" hull="+hp+" gold="+c.gold+" loaded=true removed=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable failure){
            focus(mc,true);trace("GANGWAY_ERROR phase="+phase+" age="+age+" helm="+helm+" board="+board+" "+crossings()+" "+failure);
            failure.printStackTrace();mc.stop();
        }
    }
}
