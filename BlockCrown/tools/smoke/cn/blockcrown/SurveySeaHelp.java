package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalFleet;
import cn.blockcrown.sim.NavalWatch;
import cn.blockcrown.sim.NavalTraffic;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Roster;
import java.util.HashSet;
import java.util.Set;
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

/** Replays one Survey-only initial save. The last two passages start with
 * the same damaged escort. Damage to it, sinking, manning and recovery occur
 * through the live operation, never by setting a result or editing a roster. */
final class SurveySeaHelp {
    private static int ticks,age,phase,round,helm,step,board,quit,shots;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static CompoundTag start;
    private static ListTag pack;
    private static Vec3 home;
    private static boolean hidden;
    private static CameraType camera;
    private static boolean cast,cloth,struck,patched,photo,deck;
    private static final Set<Integer> aboard=new HashSet<>(),tender=new HashSet<>();
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void phase(int n){phase=n;age=0;}
    private static Campaign state(Minecraft mc){
        if(!(mc.screen instanceof CampaignScreen s))return null;
        try{
            var field=CampaignScreen.class.getDeclaredField("c");field.setAccessible(true);
            return (Campaign)field.get(s);
        }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> job){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                check("seahelp".equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch),
                    "outside isolated Survey world");
                job.accept(p);
            }catch(Throwable ex){error=ex;}finally{pending=false;}
        });
    }
    private static void prepare(ServerPlayer p){
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"unsafe staging");
        var data=CampaignData.get(p);var c=data.state;
        check(c.seed==143748&&c.encounter<0&&c.paused&&!c.mission.active(),"unfinished field");
        if(start==null){
            check(c.time==60&&c.count()==3&&c.naval.boat()==0&&c.gold==200,"new ledger");
            pack=p.getInventory().save(new ListTag());home=p.position();
            var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
            start=data.save(new CompoundTag());
        }else{
            check(c.here>=0&&!c.naval.sailing()&&c.naval.victories()+c.naval.defeats()==1,"unfinished voyage");
            data=CampaignData.load(start.copy());c=data.state;
            check(c.time==60&&c.count()==3&&c.here==30&&c.naval.boat()==0&&c.gold==200,"wrong checkpoint");
            p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
            check(CampaignData.get(p)==data,"failed to reload Survey checkpoint");
        }
        data.setDirty();Net.sendView(p,c,0);
        trace("SEAHELP_START branch="+round+" purse="+c.gold+" crew="+c.count()+" seed="+c.seed);
    }
    private static void damageFixture(ServerPlayer p){
        check(round>0&&p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"fixture inside battle");
        var data=CampaignData.get(p);var c=data.state;
        check(c.paused&&c.time==60&&c.here==30&&c.encounter<0&&c.naval.fleet.hull(0)==NavalFleet.FRAME&&
            c.naval.fleet.manned(c)==1&&c.gold==52,"wing purchase");
        try{
            var damage=NavalFleet.class.getDeclaredMethod("damage",int.class,int.class);damage.setAccessible(true);
            damage.invoke(c.naval.fleet,0,NavalFleet.MINIMUM);
        }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
        check(c.naval.valid(c)&&c.naval.fleet.manned(c)==1,"unseaworthy fixture");
        data.setDirty();Net.sendView(p,c,0);
        trace("SEAHELP_OLD_DAMAGE fixture=escort22/68 freeShip=false");
    }
    private static void send(Campaign c,int action){
        var q=c.naval.offer(c,action);check(q.enabled(),q.block());
        Net.send("naval",q.code(),q.stamp());
    }
    private static void press(Minecraft mc,String name){
        for(KeyMapping key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+name)){
            check(!key.isUnbound(),name+" unbound");KeyMapping.click(key.getKey());
            if(name.equals("bash"))shots++;
            return;
        }
        throw new AssertionError(name+" missing");
    }
    private static void steer(Minecraft mc,int rudder,int trim,boolean aim){
        mc.options.keyUp.setDown(trim>0);mc.options.keyDown.setDown(trim<0);
        mc.options.keyLeft.setDown(rudder<0);mc.options.keyRight.setDown(rudder>0);
        mc.options.keyJump.setDown(aim);
    }
    private static void reset(Minecraft mc,boolean restore){
        steer(mc,0,0,false);
        mc.options.setCameraType(restore&&camera!=null?camera:CameraType.FIRST_PERSON);
        mc.options.hideGui=restore&&hidden;
    }
    private static void census(ServerPlayer p){
        aboard.clear();tender.clear();
        for(Entity e:p.serverLevel().getAllEntities())if(e instanceof Soldier s&&s.friendly()&&s.isAlive()){
            check(s.getVehicle() instanceof NavalShip&&s.rosterId>0&&aboard.add(s.rosterId),"double booked");
            if(((NavalShip)s.getVehicle()).cutter())tender.add(s.rosterId);
        }
        check(aboard.size()==3&&tender.size()==(round>0?2:0),"wrong detachment "+aboard+" / "+tender);
        trace("SEAHELP_MUSTER roster="+aboard+" cutter="+tender);
    }
    private static void lineup(ServerPlayer p,boolean onDeck){
        var found=new HashSet<Integer>();
        for(Entity e:p.serverLevel().getAllEntities())if(e instanceof Soldier s&&s.friendly()&&s.isAlive()){
            check(found.add(s.rosterId),"cloned sailor");
            check(onDeck?!s.isPassenger()&&s.getY()>=NavalShip.WATER+NavalShip.DECK-.2:
                s.getVehicle() instanceof NavalShip n&&n.kind()==NavalDuel.OWN,"unseated survivor "+s.rosterId);
        }
        check(found.equals(aboard),"lost a sailor "+found);
        trace("SEAHELP_RESCUED onDeck="+onDeck+" sameIds="+found);
    }
    private static void returned(ServerPlayer p){
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.position().distanceTo(home)<.35&&pack.equals(p.getInventory().save(new ListTag())),"return failed");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof NavalShip||e instanceof Soldier||e.getTags().contains(Battle.MOUNT)),"actor remains "+e);
        var data=CampaignData.get(p);var c=data.state;
        var loaded=CampaignData.load(data.save(new CompoundTag())).state;
        check(c.paused&&!c.mission.active()&&c.naval.sailing()&&c.naval.valid(c)&&loaded.naval.valid(loaded)&&
            c.naval.hp()==loaded.naval.hp()&&c.naval.fleet.hull(0)==loaded.naval.fleet.hull(0)&&
            c.naval.victories()+c.naval.defeats()==1&&c.count()==loaded.count(),"invalid receipt");
        int lost=0;
        for(int id:aboard){
            var a=c.roster.get(c,id);var b=loaded.roster.get(loaded,id);
            int expected=round==0?1:0; // all rescue branches deliberately withdraw
            check(a!=null&&b!=null&&a.fights==expected&&b.fights==expected&&a.together==expected&&
                a.kills==b.kills&&a.status==b.status&&a.wounds==b.wounds,"missing/double roster "+id);
            if(round>=2&&tender.contains(id)){
                check(a.status==Roster.WOUNDED&&a.wounds==1,"wrong protected comrade loss "+id+" "+a.status+" "+a.wounds);
                lost++;
            }else check(a.status==Roster.READY&&a.wounds==0,"unexpected loss "+id);
        }
        if(round==3)check(c.naval.receipt().contains("落水收治 2 人")&&c.company.occupied(c)==3&&
            loaded.company.occupied(loaded)==3&&loaded.company.injured(loaded)==2,
            "live withdrawal not charged once: "+c.naval.receipt());
        check(lost==(round>=2?2:0)&&c.count()==3-lost&&
            (round==0?c.naval.victories()==1:c.naval.defeats()==1&&c.naval.fleet.hull(0)==0),"receipts "+c.naval.receipt());
        trace("SEAHELP_RETURN branch="+round+" hull="+c.naval.hp()+" crew="+c.count()+" losses="+lost+" reload=true actors=0");
    }
    private static NavalShip enemy(Minecraft mc){
        for(Entity e:mc.level.entitiesForRendering())if(e instanceof NavalShip n&&n.kind()==NavalDuel.RAIDER&&!n.isRemoved())return n;
        return null;
    }
    private static void aim(Minecraft mc,NavalShip target,double height){
        var eye=mc.player.getEyePosition();
        Vec3 d=target.position().add(0,NavalShip.DECK+height,0).subtract(eye);
        mc.player.setYRot((float)toDegrees(atan2(-d.x,d.z)));mc.player.setXRot((float)toDegrees(atan2(-d.y,d.horizontalDistance())));
    }
    private static void gunnery(Minecraft mc,NavalShip ship){
        var foil=enemy(mc);
        if(foil==null)return;
        if(!cloth&&ship.torn()>0){
            cloth=true;capture("seahelp-rig");trace("SEAHELP_CANVAS torn="+ship.torn()+" hp="+ship.enemyHP());
        }
        if(cloth&&!struck&&ship.strike()==NavalWatch.HULL){
            struck=true;trace("SEAHELP_HULL hp="+ship.enemyHP()+" shots="+shots);
        }
        if(!struck){
            steer(mc,0,-1,true);aim(mc,foil,cloth?.60:7.50);
            // Let the distant ship's chunks render before taking the sight photo.
            if(helm>=30&&ship.aim()==(cloth?NavalWatch.HULL:NavalWatch.CANVAS)&&ship.fire()&&helm%5==0){
                if(!cloth&&shots==0)capture("seahelp-sight");
                press(mc,"bash");
            }
        }else{
            steer(mc,0,-1,false);
            if(ship.repair()>=42&&!photo){photo=true;capture("seahelp-patch");}
            if(!patched&&ship.mended()){patched=true;trace("SEAHELP_PATCH hp="+ship.health()+" aim="+ship.aim());}
            if(patched&&ship.fire()&&ship.enemyHP()>0&&helm%5==0)press(mc,"bash");
        }
    }
    private static void leave(Minecraft mc){
        if(++quit==1||quit==7)press(mc,"map");
    }
    private static void lifesaving(Minecraft mc,NavalShip ship){
        if(!cast&&ship.swimmers()==2){
            cast=true;trace("SEAHELP_OVERBOARD vesselHP="+ship.wingHP(0)+" distance="+ship.swimmerRange()+
                " bearing="+ship.swimmerBearing()+" time="+ship.rescueWindow());
            check(ship.wingHP(0)==0&&ship.rescued()==0,"unreal wreck");
            if(round==1)capture("seahelp-wreck");
        }
        if(!cast){steer(mc,0,-1,false);return;}
        if(round==3){
            steer(mc,0,-1,false);
            check(ship.swimmers()==2&&ship.rescued()==0&&ship.rescueWindow()>0,"left after drowning instead of before");
            if(quit==0)trace("SEAHELP_EARLY visible="+ship.swimmers()+" time="+ship.rescueWindow());
            leave(mc);return;
        }
        if(round==2){
            steer(mc,0,-1,false);
            check(ship.rescued()==0,"idle ship rescued distant survivors");
            if(ship.swimmers()==0)leave(mc);
            return;
        }
        if(ship.rescued()<2){
            int bearing=ship.swimmerBearing();
            int rudder=abs(bearing)<6?0:bearing>0?1:-1;
            int trim=ship.swimmerRange()<=7||abs(bearing)>52?-1:1;
            steer(mc,rudder,trim,false);
            if(!photo&&ship.swimmerRange()<=11){photo=true;capture("seahelp-approach");}
            if(helm%50==0)trace("SEAHELP_HELM range="+ship.swimmerRange()+" angle="+bearing+" remaining="+
                ship.swimmers()+" rescued="+ship.rescued()+" speed="+ship.speed());
            return;
        }
        if(step++==0){
            steer(mc,0,-1,false);server(mc,p->lineup(p,false));
            capture("seahelp-lifeline");
        }else{
            int b=ship.bearing();
            steer(mc,abs(b)<7?0:b>0?1:-1,ship.hauling()?0:1,false);
            if(ship.board()&&helm%3==0)press(mc,"bash");
        }
    }
    private static void field(Minecraft mc){
        if(!live(mc))return;
        if(mc.player.getVehicle() instanceof NavalShip n&&n.kind()==NavalDuel.OWN){
            if(++helm==1)server(mc,SurveySeaHelp::census);
            if(helm==2||helm==57||helm==130)mc.getToasts().clear();
            if(round==0)gunnery(mc,n);else lifesaving(mc,n);
            if(helm%180==0)trace("SEAHELP_PROGRESS round="+round+" hp="+n.health()+" foe="+n.enemyHP()+" aim="+n.aim()+
                " wing="+n.wingHP(0)+" rig="+n.torn()+" patch="+n.repair()+" rescued="+n.rescued()+" swimmers="+n.swimmers());
        }else if(helm>0&&round==1&&step>0){
            steer(mc,0,0,false);
            if(++board==4){
                server(mc,p->lineup(p,true));deck=true;
                var target=enemy(mc);if(target!=null)aim(mc,target,.77);
            }
            if(board==10)capture("seahelp-deck");
            if(board>=12)leave(mc);
        }
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>6100||++age>1520)throw new AssertionError("stalled "+phase+" age="+age+" screen="+mc.screen);
        if(pending)return;
        var c=state(mc);
        switch(phase){
            case 0->{
                if(c==null)return;
                if(round==0){camera=mc.options.getCameraType();hidden=mc.options.hideGui;}
                reset(mc,false);
                helm=step=quit=board=shots=0;cast=photo=deck=false;
                server(mc,SurveySeaHelp::prepare);phase(1);
            }
            case 1->{
                if(c==null||age<6||c.time!=60||c.here!=30||c.naval.boat()!=0)return;
                send(c,Naval.BUY);phase(2);
            }
            case 2->{
                if(c==null||age<6||c.naval.boat()!=1)return;
                check(c.gold==136,"boat fee");
                if(round>0){send(c,NavalFleet.BUILD);phase(3);}else phase(4);
            }
            case 3->{
                if(c==null||c.naval.fleet.count()!=1||age<6)return;
                server(mc,SurveySeaHelp::damageFixture);phase(4);
            }
            case 4->{
                if(c==null||age<8||round>0&&c.naval.fleet.hull(0)!=NavalFleet.MINIMUM)return;
                Net.send("speed",4,0);send(c,Naval.patrol(35,NavalTraffic.TRADERS));phase(5);
            }
            case 5->{
                if(c==null||age<10||!c.mission.active())return;
                check(c.mission.type==FieldMission.NAVAL&&c.mission.action==Naval.PATROL&&c.naval.contact()==NavalTraffic.TRADERS,
                    "wrong patrol");
                Net.send("fight",c.mission.serial,FieldMission.NAVAL);phase(6);
            }
            case 6->{
                if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){
                    trace("SEAHELP_RESUME "+mc.screen.getClass().getSimpleName());mc.setScreen(null);return;
                }
                if(c==null){field(mc);return;}
                if(c.mission.active())return;
                check(helm>0&&c.naval.sailing()&&c.paused,"no deployed result "+c.message);
                if(round==0)check(cloth&&struck&&patched&&shots>=3&&c.naval.victories()==1,"manual shot, repair or win");
                else check(cast&&quit>=7&&(round!=1||deck),"wreck did not play out");
                reset(mc,false);server(mc,SurveySeaHelp::returned);phase(7);
            }
            case 7->{
                if(c==null||age<7)return;
                Net.send("pause",0,0);phase(8);
            }
            case 8->{
                if(c==null||age<9||c.naval.sailing())return;
                check(c.paused&&c.here==(round==0?35:30)&&c.naval.moored()==c.here,"unresolved landing");
                if(++round<4){phase(0);return;}
                reset(mc,true);start=null;pack=null;
                trace("SEAHELP_OK manual=rig+hull patch=1 rescued=2 reboarded=2 unrescued=2 early=2 protected=true reload=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable failure){
            reset(mc,true);
            trace("SEAHELP_ERROR round="+round+" phase="+phase+" helm="+helm+" board="+board+" shots="+shots+" "+failure);
            failure.printStackTrace();mc.stop();
        }
    }
}
