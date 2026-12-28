package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalGangway;
import cn.blockcrown.sim.NavalFleet;
import cn.blockcrown.sim.NavalWatch;
import cn.blockcrown.sim.NavalHooks;
import cn.blockcrown.sim.NavalSpeech;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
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

/** Only the starting harbour and two overboard positions are staged in a
 * throw-away test world. All rudder, boarding, swimming and withdrawal
 * inputs go through normal key bindings. No injected damage or AI edits. */
final class SurveyGrapple {
    private static int phase,age,ticks,serial,helm,warning,free,request,cash,board,wet,safe,wait,end,hull;
    private static boolean right,flight,swimming,dropped,tried,deckView,observer,sighted;
    private static volatile int penalties;
    private static volatile float drowning;
    private static final Consumer<LivingDamageEvent> HURT=e->{
        if(e.getEntity() instanceof ServerPlayer p&&p.level().dimension()==Battle.DIM&&
            e.getSource().is(DamageTypes.DROWN)){penalties++;drowning+=e.getAmount();}
    };
    private static void listen(boolean enable){
        if(observer==enable)return;
        if(enable)MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,LivingDamageEvent.class,HURT);
        else MinecraftForge.EVENT_BUS.unregister(HURT);
        observer=enable;
    }
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static boolean hidden;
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
                check("grapple".equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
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
            c.seed==143748&&c.count()==3&&c.gold==200&&c.encounter<0&&c.naval.boat()==0&&
            !p.getPersistentData().contains(Battle.BACKUP),"unsafe staging");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.here==30&&c.paused,"not at quay");
        data.setDirty();Net.sendView(p,c,0);
        trace("GRAPPLE_PORT seed="+c.seed+" home="+c.here+" gold="+c.gold);
    }
    private static void saved(ServerPlayer p){
        var state=CampaignData.get(p);var c=state.state;
        var b=CampaignData.load(state.save(new CompoundTag())).state;
        check(b.mission.valid(b)&&b.naval.valid(b)&&b.roster.valid(b)&&c.seed==b.seed&&c.time==b.time&&
            c.random==b.random&&c.naval.hp()==hull&&b.naval.hp()==hull&&c.gold==b.gold&&b.gold==cash&&
            c.naval.traffic.hull(3)==b.naval.traffic.hull(3)&&b.naval.defeats()==1&&
            c.naval.receipt().equals(b.naval.receipt()),"lost battle or duplicate award");
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.4&&
            items.equals(p.getInventory().save(new ListTag()))&&oldMode==p.gameMode.getGameModeForPlayer(),"inventory or pose");
        for(var e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"unremoved crew or props "+e);
        check(c.naval.defeats()==1&&c.naval.victories()==0&&c.naval.tow()==null&&c.gold==cash,"double award");
        saved(p);
        trace("GRAPPLE_RETURN crew="+c.count()+" hull="+c.naval.hp()+" removed=true");
    }
    private static void drop(ServerPlayer p,boolean late){
        var c=CampaignData.get(p).state;
        check(c.mission.serial==serial&&c.naval.afloat()&&c.mission.type==FieldMission.NAVAL&&p.level().dimension()==Battle.DIM&&
            !p.isPassenger()&&p.isAlive(),"not released");
        for(var e:p.serverLevel().getAllEntities())if(e instanceof NavalShip ship&&ship.kind()==OWN&&ship.locked()&&!ship.isRemoved()){
            double u=-ship.joined()*(late?4.24:3.98),v=late?0:1.03;
            var at=ship.station(u,v);var up=ship.station(-ship.joined()*3.35,NavalGangway.RUNG).subtract(at);
            check(ship.climb()<=0&&abs(v-NavalGangway.RUNG)>1.8,"ladder within reach at spawn");
            p.connection.teleport(at.x,NavalShip.WATER-.68,at.z,(float)toDegrees(atan2(-up.x,up.z)),-9);
            p.setDeltaMovement(Vec3.ZERO);
            trace("GRAPPLE_WATER late="+late+" rail="+ship.joined()+" along="+v+" hp="+p.getHealth());
            return;
        }
        throw new AssertionError("no flagship");
    }
    private static void onDeck(Minecraft mc,NavalShip a,NavalShip b){
        check(request>free&&free>warning&&warning>0&&flight,"premature lock");
        int climb=a.climb();
        if(++board==1){
            focus(mc,false);mc.getToasts().clear();
            check(a.joined()!=0&&a.castIn()==0&&!a.slipped()&&climb==0&&
                a.helmHeight()==NavalWatch.STOOL,"stale helm state");
            press(mc,"wall");
        }
        if(board<=10){
            var to=b.station(0,4.7).subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)toDegrees(atan2(-to.x,to.z)));mc.player.setXRot(12);
            if(board==7){capture("grapple-plan");deckView=true;}
            return;
        }
        if(!dropped){dropped=true;server(mc,p->drop(p,false));return;}
        if(safe==0){
            check(board<77&&climb!=-2&&penalties==0,"missed ladder while swimming "+climb);
            if(climb>0){
                if(wet==0)wet=board;
                swimming=true;mc.options.keyUp.setDown(true);mc.options.keyJump.setDown(true);
                if(board-wet==3)capture("grapple-water");
            }
            if(climb!=-1)return;
            focus(mc,false);safe=board;
            check(swimming&&wet>0&&board-wet>=3&&mc.player.getY()>NavalShip.WATER+.85,"no physical climb");
            trace("GRAPPLE_CLIMB after="+(safe-wet)+" hp="+mc.player.getHealth()+" cost="+drowning);
            return;
        }
        if(!tried){
            if(board-safe<5)return;
            tried=true;server(mc,p->drop(p,true));return;
        }
        if(end==0){
            if(climb>0){
                if(wait==0)wait=board;
                // Stay afloat but do not swim along the hull to a ladder.
                mc.options.keyJump.setDown(true);
                if(board-wait==8){
                    var eye=a.station(-a.joined()*8.18,6.63).add(0,-.46,0);
                    camera(mc,eye,a.station(-a.joined()*3.55,1.95).add(0,-.69,0));
                }
                if(board-wait==14)capture("grapple-ladder");
                if(board-wait==19)focus(mc,false);
            }
            check(board-safe<96,"rescue did not finish "+climb);
            if(climb!=-2)return;
            focus(mc,false);end=board;
            check(wait>0&&board-wait>=NavalGangway.CLIMB-6&&penalties==1&&abs(drowning-3)<.01,
                "late cost age="+(board-wait)+" hurt="+penalties+" dmg="+drowning);
            trace("GRAPPLE_RESCUE after="+(board-wait)+" hp="+mc.player.getHealth()+" cost="+drowning);
        }
        if(board-end==4||board-end==12)press(mc,"map");
    }
    private static void sight(Minecraft mc,NavalShip hull){
        Vec3 eye=mc.gameRenderer.getMainCamera().getPosition(),look=mc.player.getLookAngle();
        double deck=hull.getY()+NavalShip.DECK,flat=99,dot=0;
        Soldier mate=null;
        for(Entity p:hull.getPassengers())if(p instanceof Soldier s&&s.friendly()&&s.isAlive()){
            Vec3 d=s.getEyePosition().subtract(eye);
            double length=d.horizontalDistance(),cosine=(look.x*d.x+look.z*d.z)/max(.01,length*look.horizontalDistance());
            if(cosine>.4&&length<flat){mate=s;flat=length;dot=cosine;}
        }
        trace("GRAPPLE_SIGHT helm="+helm+" cameraY="+eye.y+" deck="+deck+" eyeY="+mc.player.getEyeY()+
            " height="+(eye.y-deck)+" flat="+flat+" cos="+dot+" camera="+mc.options.getCameraType()+
            (mate==null?" clear=true":" seat="+mate.getId()+" feet="+mate.getY()+" eyes="+mate.getEyeY()+" above="+(eye.y-mate.getY())));
        check(mc.getCameraEntity()==mc.player&&mc.options.getCameraType().isFirstPerson()&&
            abs(eye.y-deck-NavalWatch.EYE_HEIGHT)<.1,"first person gun height");
    }
    private static void sea(Minecraft mc){
        if(!live(mc))return;
        var a=ship(mc,OWN);var b=ship(mc,NavalDuel.RAIDER);
        if(a==null||b==null||a.enemyMax()==0)return;
        if(a.locked()&&!mc.player.isPassenger()){onDeck(mc,a,b);return;}
        if(a.hauling()){focus(mc,false);return;}
        if(mc.player.getVehicle()!=a||a.ended())return;
        if(++helm==1){mc.getToasts().clear();check(a.belt()&&!b.heavy(),"not the light patrol");}
        check(helm<940,"enemy never boarded "+a.range()+" hp="+a.health());
        var enemy=b.position().add(0,NavalShip.DECK+1.3,0).subtract(mc.player.getEyePosition());
        mc.player.setYRot((float)toDegrees(atan2(-enemy.x,enemy.z)));
        mc.player.setXRot(2);
        int left=a.castIn();
        if(left>0){
            check(abs(mc.player.getEyeY()-(a.getY()+NavalShip.DECK+NavalWatch.EYE_HEIGHT))<.08,
                "different helm and gun elevation");
            if(warning==0){
                warning=helm;right=a.peelRight();
                check(left>=NavalHooks.WINDOW-7&&b.castIn()>0&&a.board(),"no early warning "+left);
                trace("GRAPPLE_WARNING helm="+helm+" left="+left+" right="+right+" hull="+a.health()+" range="+a.range());
            }
            check(a.peelRight()==right,"changed telegraph");
            if(helm-warning==2){
                check(NavalSpeech.decode(a.voice())==NavalSpeech.Cue.WINDUP,"no windup call");
                capture("grapple-warning");
            }
            if(helm-warning>=4)(right?mc.options.keyRight:mc.options.keyLeft).setDown(true);
            if(left<=NavalHooks.FLIGHT&&left>=2&&b.castIn()>0){
                flight=true;
                // Same stationary aim point, serialized relative to each hull.
                double dx=(a.getX()+a.castX())-(b.getX()+b.castX());
                double dz=(a.getZ()+a.castZ())-(b.getZ()+b.castZ());
                check(hypot(dx,dz)<2.6,"rope drift");
                if(!sighted&&left<=8){sight(mc,a);capture("grapple-hook");sighted=true;}
            }
        }else if(a.slipped()&&free==0){
            free=helm;focus(mc,false);
            check(helm-warning>=NavalHooks.WINDOW-8&&flight&&a.board(),"no dodged cast");
            trace("GRAPPLE_SLIP helm="+helm+" after="+(helm-warning)+" hull="+a.health());
        }
        if(free>0){
            if(helm-free==4){
                boolean xiao=a.getPassengers().stream().anyMatch(p->p instanceof Soldier s&&s.friendly()&&s.isAlive()&&s.comrade()==2);
                var cue=NavalSpeech.decode(a.voice());
                check(cue==(xiao?NavalSpeech.Cue.MISS_XIAO:NavalSpeech.Cue.MISS_SAILOR),"slip speaker "+cue);
                trace("GRAPPLE_VOICE windup=true slip="+cue+" xiao="+xiao);
                capture("grapple-turn");
            }
            if(helm-free>=10&&a.board()&&request==0){request=helm;press(mc,"bash");}
        }
    }
    private static void test(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>2450||++age>1540)throw new AssertionError("stalled "+phase+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==5){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){sea(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);listen(false);hull=c.naval.hp();
            check(sighted&&flight&&swimming&&safe>wet&&end>wait&&deckView&&penalties==1&&c.paused&&
                c.naval.returning()&&hull>0&&hull<96,"incomplete grapple");
            server(mc,SurveyGrapple::returned);step(6);return;
        }
        if(c==null||age<7)return;
        var n=c.naval;
        switch(phase){
            case 0->{view=mc.options.getCameraType();hidden=mc.options.hideGui;focus(mc,false);
                server(mc,SurveyGrapple::stage);step(1);}
            case 1->{if(c.here!=30)return;Net.send("hire",3,0);step(2);}
            case 2->{if(c.count()!=6)return;buy(c,BUY);step(3);}
            case 3->{if(n.boat()!=1)return;buy(c,NavalFleet.BELT);step(4);}
            case 4->{
                if(!n.fleet.belt())return;
                Net.send("speed",4,0);buy(c,patrol(35,3));step(9);
            }
            case 9->{
                if(!c.mission.active())return;
                check(n.contact()==3&&n.opposition(c)==4,"patrol changed");
                cash=c.gold;serial=c.mission.serial;listen(true);
                Net.send("fight",serial,FieldMission.NAVAL);step(5);
            }
            case 6->{Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(7);}
            case 7->{
                if(n.sailing())return;
                check(c.here==30&&n.moored()==30&&n.defeats()==1&&n.victories()==0&&n.tow()==null,"wrong return");
                server(mc,SurveyGrapple::saved);step(8);
            }
            case 8->{
                focus(mc,true);items=null;
                trace("GRAPPLE_OK ticks="+ticks+" warning="+warning+" slip="+free+" counter="+request+
                    " swim="+(safe-wet)+" rescue="+(end-wait)+" drown="+drowning+" hull="+hull+" save=true clean=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{test(mc);}catch(Throwable ex){
            listen(false);focus(mc,true);
            trace("GRAPPLE_ERROR phase="+phase+" age="+age+" helm="+helm+" warning="+warning+" slip="+free+
                " board="+board+" swim="+wet+" saved="+safe+" wait="+wait+" penalties="+penalties+" "+ex);
            ex.printStackTrace();mc.stop();
        }
    }
}
