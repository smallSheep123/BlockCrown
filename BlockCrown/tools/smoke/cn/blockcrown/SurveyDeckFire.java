package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalFleet;
import cn.blockcrown.sim.NavalCrew;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.TroopKit;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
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

/** A patrol with four bowmen, all on the two escorts. Observe actual
 * server spawn packets and arrows. Neither side is moved, frozen or buffed. */
final class SurveyDeckFire {
    private static int phase,age,ticks,serial,helm,board,leave;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static boolean hidden,hooked,captured,colours;
    private static CameraType view;
    private static Vec3 home;
    private static ListTag items;
    private static GameType oldMode;
    private static Field aiming;
    private static final Map<Soldier,LivingEntity> targets=new IdentityHashMap<>();
    private static final Map<Soldier,Vec3> births=new IdentityHashMap<>();
    private static NavalShip flag;
    private static NavalCrew crew;
    private static NavalDuel initial;
    private static int ox,oz,foes,shots,impacts,left,right,shotsBack,cutterHits,enemyHits;
    private static volatile int raised,crossfire,hostile,volleys,shifted;
    private static volatile boolean listening;
    private static final Consumer<EntityJoinLevelEvent> JOIN=SurveyDeckFire::birth;
    private static final Consumer<TickEvent.ServerTickEvent> TRACK=SurveyDeckFire::track;
    private static final Consumer<ProjectileImpactEvent> IMPACT=SurveyDeckFire::impact;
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
                check("deckfire".equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch),"outside Survey world");
                action.accept(p);
            }catch(Throwable ex){error=ex;}finally{pending=false;}
        });
    }
    private static int wake;
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(p.level().dimension()==Level.OVERWORLD&&p.getServer().isSingleplayerOwner(p.getGameProfile())&&
            c.seed==143748&&c.count()==3&&c.gold==200&&c.encounter<0&&c.naval.boat()==0&&
            !p.getPersistentData().contains(Battle.BACKUP),"unsafe staging");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        c.gold=1000;
        try{
            var hire=Roster.class.getDeclaredMethod("recruit",Campaign.class,int.class,int.class,int.class,String.class);
            hire.setAccessible(true);
            hire.invoke(c.roster,c,1,4,30,"市镇募兵");
            hire.invoke(c.roster,c,2,4,30,"市镇募兵");
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        check(c.count()==11&&c.company.injured(c)==0,"wrong fixture");
        data.setDirty();Net.sendView(p,c,0);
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
    private static void reset(){
        if(listening){
            var bus=MinecraftForge.EVENT_BUS;
            bus.unregister(JOIN);bus.unregister(TRACK);bus.unregister(IMPACT);listening=false;
        }
        targets.clear();births.clear();crew=null;initial=null;flag=null;
    }
    private static void watch(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(c.mission.type==FieldMission.NAVAL&&c.naval.contact()==4&&c.mission.action==PATROL&&
            c.naval.fleet.manned(c)==2&&c.mission.allowed(c)==11&&c.mission.forecast(c)==7&&
            c.naval.reliefCell(c)<0,"wrong patrol");
        crew=new NavalCrew(c);initial=new NavalDuel(c);
        check(crew.flagship(2)==0&&crew.size()==11&&crew.aboard()==7,"wrong watch");
        ox=Terrain.blockX(c.x);oz=Terrain.blockZ(c.y);foes=c.mission.forecast(c);
        try{aiming=Archery.class.getDeclaredField("aiming");aiming.setAccessible(true);}
        catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
        var bus=MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST,false,EntityJoinLevelEvent.class,JOIN);
        bus.addListener(EventPriority.LOWEST,false,TickEvent.ServerTickEvent.class,TRACK);
        bus.addListener(EventPriority.LOWEST,true,ProjectileImpactEvent.class,IMPACT);
        listening=true;
        trace("DECK_FIRE_WATCH x="+ox+" z="+oz+" formations=7+2+2 opposing="+foes);
    }
    // The owning shooter clears Archery.aiming immediately before adding
    // the arrow. Capture the actual nocked target on the preceding tick.
    private static void track(TickEvent.ServerTickEvent event){
        if(event.phase!=TickEvent.Phase.END||flag==null||flag.isRemoved())return;
        try{
            int drawn=0;
            for(var s:births.keySet())if(s.archery!=null&&s.isAlive()){
                if(aiming.get(s.archery) instanceof LivingEntity target){
                    targets.put(s,target);
                    if(flag.locked()&&!s.isPassenger()&&target.getVehicle() instanceof NavalShip n&&n.cutter())drawn++;
                }else targets.remove(s);
            }
            raised=drawn;
            if(flag.locked()&&(flag.tickCount%20)==0&&crossfire==0){
                StringBuilder archers=new StringBuilder();
                for(var s:births.keySet())if(!s.friendly()&&s.archery!=null)
                    archers.append(s.file).append('=').append(s.isAlive()?s.getHealth():0)
                        .append(s.archery.sidearm()?"/blade":s.isUsingItem()?"/nock":"/idle")
                        .append('/').append(s.archery.releases).append(' ');
                trace("DECK_FIRE_BOW "+archers+" drawn="+drawn);
            }
        }catch(Throwable ex){error=ex;}
    }
    private static void birth(EntityJoinLevelEvent event){
        if(event.getLevel().isClientSide||event.getLevel().dimension()!=Battle.DIM)return;
        try{
            Entity e=event.getEntity();
            if(e instanceof NavalShip n&&n.kind()==OWN)flag=n;
            if(e instanceof Soldier s){
                check(births.put(s,s.position())==null,"duplicate entrant");
            }else if(e instanceof Arrow a&&a.getOwner() instanceof Soldier shooter){
                shots++;
                if(shooter.friendly()){
                    check(shooter.getVehicle() instanceof NavalShip vessel&&vessel.cutter(),"unexpected friendly archer");
                    int cutter=((NavalShip)shooter.getVehicle()).kind();
                    if(cutter==CUTTER)left++;else right++;
                    if(flag.locked())volleys++;
                }else{
                    shotsBack++;
                    if(flag.locked()&&!shooter.isPassenger()){
                        hostile++;
                        double offset=shooter.position().subtract(shooter.station).horizontalDistance();
                        if(offset>.6)shifted++;
                        var t=targets.get(shooter);
                        if(hostile<=4)trace("DECK_FIRE_AIM bow="+shooter.file+" target="+
                            (t instanceof Soldier other?other.file+"/"+(t.getVehicle() instanceof NavalShip n?n.kind():"deck"):String.valueOf(t)));
                        if(t instanceof Soldier ally&&ally.friendly()&&ally.getVehicle() instanceof NavalShip wing&&wing.cutter()){
                            Vec3 v=a.getDeltaMovement().multiply(1,0,1).normalize();
                            Vec3 to=t.position().subtract(a.position()).multiply(1,0,1).normalize();
                            double dot=v.dot(to);
                            check(dot>.96&&shooter.distanceTo(t)<TroopKit.bowRange(false)+1,"stale aim "+dot);
                            if(++crossfire<=3)trace("DECK_FIRE_COUNTER bow="+shooter.file+" cutter="+wing.kind()+
                                " target="+ally.rosterId+" distance="+shooter.distanceTo(t)+" dot="+dot+" fromPost="+offset);
                        }
                    }
                }
            }
        }catch(Throwable ex){error=ex;}
    }
    private static void impact(ProjectileImpactEvent event){
        if(!(event.getProjectile() instanceof Arrow arrow)||arrow.level().isClientSide||
            arrow.level().dimension()!=Battle.DIM||!(arrow.getOwner() instanceof Soldier shooter)||
            !(event.getRayTraceResult() instanceof EntityHitResult hit)||!(hit.getEntity() instanceof LivingEntity target))return;
        try{
            if(target instanceof Soldier s&&s.friendly()==shooter.friendly()){
                check(event.isCanceled()||event.getImpactResult()==ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE,
                    "friendly hit");
                return;
            }
            if(event.isCanceled()||!(target instanceof Soldier))return;
            impacts++;
            if(target.getVehicle() instanceof NavalShip n&&n.cutter())cutterHits++;
            if(shooter.friendly())enemyHits++;
        }catch(Throwable ex){error=ex;}
    }
    private static void inspect(ServerPlayer p){
        check(p.level().dimension()==Battle.DIM&&births.size()==crew.size()+foes,"incomplete initial deployment "+births.size());
        double error=0;
        for(var pair:births.entrySet()){
            Soldier s=pair.getKey();
            var b=crew.station(initial,s.friendly(),s.file);
            Vec3 expected=new Vec3(ox+.5+b.x(),NavalShip.WATER+NavalShip.DECK,oz+.5+b.z());
            check(s.isAlive()&&s.getVehicle() instanceof NavalShip n&&n.kind()==b.ship(),"not in same ship");
            error=max(error,expected.distanceTo(pair.getValue()));
            check(expected.distanceTo(s.station)<.0001,"moved first post");
        }
        check(error<.0001,"spawned on another deck "+error);
        trace("DECK_FIRE_SPAWN actors="+births.size()+" maxError="+error+" posts=true");
    }
    private static String count(){
        return " shots="+shots+" byWing="+left+","+right+" pirates="+shotsBack+" aboard="+volleys+
            " return="+hostile+" across="+crossfire+" contacts="+impacts+" hits="+enemyHits+
            " onWing="+cutterHits+" fromNewPost="+shifted;
    }
    private static void returned(ServerPlayer p){
        var state=CampaignData.get(p);var c=state.state;
        reset();
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.4&&
            items.equals(p.getInventory().save(new ListTag()))&&oldMode==p.gameMode.getGameModeForPlayer(),"inventory or pose");
        for(var e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)||
                e instanceof Arrow a&&a.getOwner() instanceof Soldier),"unremoved field object "+e);
        var b=CampaignData.load(state.save(new CompoundTag())).state;
        check(!c.mission.active()&&c.paused&&c.naval.victories()+c.naval.defeats()==1&&
            b.naval.receipt().equals(c.naval.receipt())&&b.naval.valid(b)&&b.roster.valid(b),"unsettled return");
        trace("DECK_FIRE_RETURN"+count());
        check(volleys>0&&crossfire>0&&impacts>0&&left>0&&right>0,"no live two-way fire "+count());
    }
    private static void atSea(Minecraft mc){
        if(!live(mc))return;
        var own=ship(mc,OWN);var foe=ship(mc,NavalDuel.RAIDER);
        if(own==null||foe==null||own.enemyMax()==0||own.ended())return;
        if(!own.locked()||mc.player.isPassenger()){
            if(mc.player.getVehicle()!=own||own.hauling())return;
            if(++helm==1){mc.getToasts().clear();press(mc,"wall");server(mc,SurveyDeckFire::inspect);}
            if(helm==20)press(mc,"wall");
            // Give the helmsman eight ticks of sail, then coast. The two
            // escorts cover both rails under the ordinary guard order.
            mc.options.keyUp.setDown(helm<=8);
            if(!colours&&helm>=30){
                NavalShip first=ship(mc,CUTTER),second=ship(mc,CUTTER+1);
                if(first!=null&&second!=null&&first.pennant()==NavalDuel.SCREEN&&second.pennant()==NavalDuel.SCREEN){
                    check(own.cutterNumber(0)==1&&own.cutterNumber(1)==2&&first.cutterNumber(0)==1&&
                        second.cutterNumber(1)==2&&own.cutterNumber(2)==0,"wrong escort livery");
                    trace("DECK_FIRE_COLOURS orders=screen,screen berths=1,2");
                    colours=true;
                }
            }
            if(helm==42){
                NavalShip second=ship(mc,CUTTER+1);
                if(second!=null){
                    Vec3 mid=second.position().lerp(own.position(),.32);
                    Vec3 line=own.position().subtract(second.position()).normalize();
                    Vec3 side=new Vec3(-line.z,0,line.x);
                    if(side.dot(foe.position().subtract(mid))>0)side=side.scale(-1);
                    camera(mc,mid.add(side.scale(22)).add(0,6.3,0),mid.add(0,4.1,0));
                }
            }
            if(helm==49)capture("deckfire-berth");
            if(helm==53)focus(mc,false);
            if(wake==0&&helm>=59){
                NavalShip fast=own;
                for(int role:new int[]{NavalDuel.RAIDER,CUTTER,CUTTER+1}){
                    NavalShip hull=ship(mc,role);
                    if(hull!=null&&hull.speed()>fast.speed())fast=hull;
                }
                if(fast.speed()>58){
                    wake=helm;
                    camera(mc,fast.station(1,-22).add(0,13,0),fast.station(0,-8));
                    trace("DECK_FIRE_WAKE ship="+fast.kind()+" speed="+fast.speed()+" sky="+mc.level.getSkyDarken(0));
                }
            }
            if(wake>0&&helm-wake==6)capture("deckfire-wake");
            if(wake>0&&helm-wake==11)focus(mc,false);
            if(own.board()&&helm%2==0){
                if(!hooked)trace("DECK_FIRE_GRAPPLE helm="+helm+" gap="+own.range());
                hooked=true;press(mc,"bash");
            }
            return;
        }
        board++;
        var near=ship(mc,CUTTER);var far=ship(mc,CUTTER+1);
        if(near==null||far==null)return;
        if(near.distanceTo(foe)>far.distanceTo(foe))near=far;
        Vec3 d=foe.position().subtract(near.position()).normalize();
        if(board==2){
            Vec3 eye=near.position().subtract(d.scale(5)).add(-d.z*4,3.4,d.x*4);
            camera(mc,eye,near.position().lerp(foe.position(),.68).add(0,3,0));
        }
        if(board==14)capture("deckfire-cutter");
        if(board==17){
            Vec3 mid=foe.position().lerp(near.position(),.5);
            Vec3 eye=mid.add(-d.z*20,9,d.x*20);
            if(eye.distanceTo(own.position())<16)eye=mid.add(d.z*20,9,-d.x*20);
            camera(mc,eye,mid.add(0,2.6,0));
        }
        if(board>=21&&!captured&&(raised>0||crossfire>0||board==60)){
            capture("deckfire-return");captured=true;
        }
        if(board==70)focus(mc,false);
        if(board%55==0)trace("DECK_FIRE_SAMPLE board="+board+count());
        if(leave>0||crossfire>0&&volleys>0&&board>=110||board>=315){
            if(++leave==1||leave==10){focus(mc,false);press(mc,"map");}
        }
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>2200||++age>1320)throw new AssertionError("stalled "+phase+" age="+age+" board="+board+count());
        if(pending)return;
        var c=campaign(mc);
        if(phase==7){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){atSea(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            check(hooked&&board>20&&captured,"never boarded "+count());
            check(colours,"missing live pennants");
            server(mc,SurveyDeckFire::returned);step(8);return;
        }
        if(c==null||age<7)return;
        var n=c.naval;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);server(mc,SurveyDeckFire::stage);step(1);}
            case 1->{if(c.here!=30||c.count()!=11)return;Net.send("speed",4,0);buy(c,BUY);step(2);}
            case 2->{if(n.boat()!=1)return;buy(c,NavalFleet.BUILD);step(3);}
            case 3->{if(n.fleet.count()!=1)return;buy(c,NavalFleet.BUILD);step(4);}
            case 4->{if(n.fleet.count()!=2)return;buy(c,patrol(35,4));step(5);}
            case 5->{if(!c.mission.active())return;serial=c.mission.serial;server(mc,SurveyDeckFire::watch);step(6);}
            case 6->{check(c.mission.serial==serial,"changed ticket");Net.send("fight",serial,FieldMission.NAVAL);step(7);}
            case 8->{
                focus(mc,true);items=null;
                trace("DECK_FIRE_OK ticks="+ticks+" helm="+helm+" board="+board+count()+" loaded=true cleared=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}catch(Throwable ex){
            focus(mc,true);if(listening)server(mc,p->reset());
            trace("DECK_FIRE_ERROR phase="+phase+" helm="+helm+" board="+board+count()+" "+ex);
            ex.printStackTrace();mc.stop();
        }
    }
}
