package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalGangway;
import cn.blockcrown.sim.NavalFleet;
import cn.blockcrown.sim.NavalCrew;
import cn.blockcrown.sim.Roster;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import net.minecraft.world.item.Items;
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

/** Two real sorties from a disposable checkpoint. The only fixtures are a
 * trained local company, its initial purse and port, and one war-worn cutter
 * for the rescue trial. Orders, hooks, missiles, losses and recovery all run
 * through the actual integrated server. Do not invoke in a player's save. */
final class SurveyShieldDeck {
    private static final double TOP=NavalShip.WATER+NavalShip.DECK;
    private static int phase,age,ticks,serial,helm,board,round,cash,wallAt,charged,leave,seen;
    private static boolean hooked,defence,assault,help;
    private static volatile int ships,wall,lanes,shots,raised,crossed,chargedOrders,picked,confirm,hits,credit;
    private static final int[] byId=new int[13],wins=new int[13];
    private static final HashSet<Integer> lostBoat=new HashSet<>();
    private static CompoundTag checkpoint;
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
            c.naval.fleet.watch()==b.naval.fleet.watch()&&c.naval.fleet.count()==b.naval.fleet.count()&&
            c.naval.fleet.hull(1)==b.naval.fleet.hull(1)&&c.naval.fleet.hull(0)==b.naval.fleet.hull(0)&&
            c.gold==b.gold&&c.naval.defeats()==b.naval.defeats()&&c.naval.receipt().equals(b.naval.receipt()),"lost formation");
        for(int i=1;i<=12;i++){
            var first=c.roster.get(c,i);var next=b.roster.get(b,i);
            check(first!=null&&next!=null&&first.role==next.role&&first.fights==next.fights&&first.kills==next.kills&&
                first.status==next.status&&first.wounds==next.wounds,"reloaded entry "+i);
        }
    }
    private static void stage(ServerPlayer p){
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.getServer().isSingleplayerOwner(p.getGameProfile()),"not the owner");
        var data=CampaignData.get(p);var c=data.state;
        if(round==0){
            check(c.seed==143748L&&c.gold==200&&c.count()==3&&c.time==60&&c.naval.boat()==0&&c.encounter<0,"not fresh");
            home=p.position();oldMode=p.gameMode.getGameModeForPlayer();items=p.getInventory().save(new ListTag());
            var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
            c.gold=1000;
            try{
                var hire=Roster.class.getDeclaredMethod("recruit",Campaign.class,int.class,int.class,int.class,String.class);
                hire.setAccessible(true);
                hire.invoke(c.roster,c,1,4,30,"市镇募兵");
                hire.invoke(c.roster,c,2,5,30,"市镇募兵");
            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            checkpoint=data.save(new CompoundTag());
        }else{
            check(c.paused&&c.naval.returning()&&c.naval.defeats()==1&&c.naval.victories()==0,"unfinished battle");
            data=CampaignData.load(checkpoint.copy());c=data.state;
            p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
            check(CampaignData.get(p)==data,"checkpoint restore");
        }
        check(c.here==30&&c.time==60&&c.count()==12&&c.paused&&c.naval.fleet.watch()==0,"wrong fixture");
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("SHIELD_DECK_START trial="+round+" seed="+c.seed+" fixture=port30 gold="+c.gold+" crew="+c.count());
    }
    private static void damaged(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(round==1&&c.naval.fleet.count()==2&&c.naval.fleet.hull(1)==68&&!c.mission.active()&&c.here==30&&c.paused,"unsafe repair fixture");
        try{
            var damage=NavalFleet.class.getDeclaredMethod("damage",int.class,int.class);
            damage.setAccessible(true);damage.invoke(c.naval.fleet,1,NavalFleet.MINIMUM);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("SHIELD_DECK_FIXTURE wing=1 hp="+c.naval.fleet.hull(1));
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
    private static void click(Minecraft mc,int op){
        var page=(CampaignScreen)mc.screen;
        var panel=SurveyMarketPanel.bounds(page);
        int x=panel.x(),y=panel.y(),w=panel.w();
        int hitX=switch(op){case -2->x+w-70;case -3->x+w-45;default->x+7+((w-14)*(op*2+1))/6;};
        int hitY=switch(op){case -2->y+32;case -3->y+45;default->y+48;};
        check(page.mouseClicked(hitX,hitY,0),"missing control "+op+" at "+hitX+","+hitY);
    }
    private static void manifest(ServerPlayer p){
        var c=CampaignData.get(p).state;var f=c.naval.fleet;
        check(c.mission.serial==serial&&c.mission.type==FieldMission.NAVAL&&f.watch()==1&&
            c.naval.contact()==4&&f.manned(c)==2&&c.mission.allowed(c)==11&&!c.naval.offer(c,NavalFleet.AUTO).enabled(),"wrong mission");
        var list=new NavalCrew(c);int[] count=new int[NavalDuel.SHIPS];
        Arrays.fill(byId,-1);Arrays.fill(wins,0);lostBoat.clear();
        for(int i=0;i<list.size();i++){
            int id=c.roster.slot(c,list.role(i),list.seat(i)).id;
            int vessel=list.vessel(i);
            check(byId[id]==-1,"double assignment");byId[id]=vessel;count[vessel]++;
            if(vessel==CUTTER+1)lostBoat.add(id);
        }
        check(count[OWN]==7&&list.flagship(2)==2&&count[CUTTER]==2&&count[CUTTER+1]==2&&
            lostBoat.size()==2&&c.gold==cash,"changed watch");
        saved(p);trace("SHIELD_DECK_PLAN trial="+round+" vesselsById="+Arrays.toString(byId)+" damaged="+lostBoat);
    }
    private static Object read(Object src,Class<?> type,String key)throws ReflectiveOperationException{
        var field=type.getDeclaredField(key);field.setAccessible(true);
        return field.get(src);
    }
    private static Battle battle(ServerPlayer p)throws ReflectiveOperationException{
        return (Battle)((Map<?,?>)read(null,CampaignServer.class,"FIELDS")).get(p.getUUID());
    }
    private static void missiles(Battle b)throws ReflectiveOperationException{
        var field=read(b,Battle.class,"operation");
        var sea=read(field,FieldOperation.class,"naval");
        var flying=(Map<?,?>)read(sea,NavalOperation.class,"shots");
        for(var shot:flying.entrySet())if(shot.getKey() instanceof NavalDuel.Volley v&&v.source()>=CUTTER){
            Object bolt=shot.getValue(),gunner=read(bolt,bolt.getClass(),"shooter");
            check(gunner instanceof Soldier s&&s.friendly()&&s.rosterId>0&&byId[s.rosterId]==v.source(),
                "bolt attributed to a different ship");
            shots++;
        }
    }
    private static void sample(ServerPlayer p){
        try{inspect(p,battle(p));}catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void inspect(ServerPlayer p,Battle b)throws ReflectiveOperationException{
        check(b!=null&&p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"no live field");
        NavalShip a=null,r=null;
        for(Entity e:p.serverLevel().getAllEntities())if(e instanceof NavalShip n&&!n.isRemoved()){
            if(n.kind()==OWN)a=n;
            if(n.kind()==NavalDuel.RAIDER)r=n;
        }
        check(a!=null&&r!=null,"missing hulls");
        boolean deck=a.locked()&&!p.isPassenger();
        var map=deck?new NavalGangway(a.getX(),a.getZ(),r.getX(),r.getZ()):null;
        int present=0,flags=0,orders=0,guard=0,travel=0,boarded=0,pulled=0;
        var unique=new HashSet<Integer>();
        StringBuilder positions=deck&&(board==1||board%24==0)?new StringBuilder():null;
        for(Entity e:p.serverLevel().getAllEntities())if(e instanceof Soldier s&&s.friendly()){
            int id=s.rosterId;
            check(id>0&&id<byId.length&&byId[id]>=0&&unique.add(id),"ghost crew "+id);
            wins[id]=max(wins[id],s.victories);
            if(!s.isAlive())continue;
            int ship=byId[id];
            present++;
            if(s.hurtTime>0)hits++;
            if(ship==OWN){
                flags++;
                if(b.fieldOrder(s)==2)orders++;
                if(b.fieldOrder(s)==0)chargedOrders++;
                if(!deck)check(s.getVehicle()==a,"flagship seat "+id);
                else{
                    check(!s.isPassenger(),"did not release "+id);
                    double u=map.u(s.getX(),s.getZ()),v=map.v(s.getX(),s.getZ());
                    if(positions!=null)positions.append(" #").append(id).append(':').append(round(u*10))
                        .append(',').append(round(v*10)).append(s.isBlocking()?'B':s.isUsingItem()?'U':'-');
                    if(s.getOffhandItem().is(Items.SHIELD)&&s.isBlocking()&&b.fieldOrder(s)==2){
                        guard++;
                        int lane=NavalGangway.screened(u,v);
                        if(lane!=0)lanes|=lane<0?1:2;
                    }
                    if(u>1.04&&b.fieldOrder(s)==0&&s.onGround()&&abs(s.getY()-TOP)<.29)travel++;
                }
            }else{
                var n=s.getVehicle() instanceof NavalShip hull?hull:null;
                if(round==1&&lostBoat.contains(id)&&a.wingHP(1)==0){
                    if(n!=null&&n.kind()==CUTTER){pulled++;check(s.getHealth()<s.getMaxHealth(),"fresh replacement "+id);}
                }else{
                    check(n!=null&&n.kind()==ship,"wing changed "+id);
                    boarded++;
                }
            }
        }
        if(positions!=null)trace("SHIELD_DECK_POST ticks="+board+" positions*10="+positions);
        if(ships==0){
            check(present==11&&flags==7&&boarded==4&&unique.size()==11,"incomplete deployment "+present);
            ships=present;
        }
        if(orders>0)wall=max(wall,orders);
        if(guard>0)raised=max(raised,guard);
        crossed=max(crossed,travel);
        picked=max(picked,pulled);
        if(round==1){
            missiles(b);
            if(a.rescueBoat())confirm++;
        }
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.3&&
            p.gameMode.getGameModeForPlayer()==oldMode&&items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,"failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
        check(c.naval.defeats()==1&&c.naval.victories()==0&&c.naval.returning()&&c.gold==cash&&
            c.naval.fleet.count()==2&&c.naval.fleet.watch()==1,"unearned payment");
        int healthy=0;
        for(int i=1;i<=12;i++){
            var m=c.roster.get(c,i);
            check(m!=null&&m.kills>=wins[i]&&m.fights==(m.status==Roster.DEAD?1:0)&&m.together==m.fights,"training/score "+i);
            if(byId[i]<0)check(m.status==Roster.READY&&m.kills==0,"reserve loss");
            if(round==1&&lostBoat.contains(i))check(m.status==Roster.READY&&m.wounds==0,"wreck counted twice");
            if(m.status==Roster.READY)healthy++;
            credit+=m.kills;
        }
        check(c.count()==healthy,"roll drift "+healthy+"/"+c.count());
        saved(p);
        trace("SHIELD_DECK_RETURN trial="+round+" hp="+c.naval.hp()+" wing="+c.naval.fleet.hull(1)+
            " healthy="+healthy+" score="+credit+" actors=0 backup=false");
    }
    private static void emerge(Minecraft mc){
        if(++leave==1||leave==8){focus(mc,false);press(mc,"map");}
    }
    private static String tally(){
        return "trial="+round+" helm="+helm+" deck="+board+" orders="+wall+" shields="+raised+" lanes="+lanes+
            " charge="+chargedOrders+" across="+crossed+" hitTicks="+hits+" launchSamples="+shots+
            " rescueSamples="+confirm+" aboard="+picked;
    }
    private static Vec3 spot(NavalGangway d,double u,double v,double up){
        return new Vec3(d.x(u,v),TOP+up,d.z(u,v));
    }
    private static void deck(Minecraft mc,NavalGangway d){
        if(++board==1){
            focus(mc,false);
            check(round==0&&hooked,"unintended boarding");
        }
        if(leave!=0){emerge(mc);return;}
        if(!defence&&wallAt==0&&raised>=2&&lanes==3){
            wallAt=board;
            camera(mc,spot(d,1.25,-3.8,11.6),spot(d,-.7,0,.2));
        }
        if(wallAt>0&&!defence&&board>=wallAt+4){
            capture("shielddeck-wall");defence=true;
            trace("SHIELD_DECK_WALL "+tally());
        }
        if(defence&&charged==0&&board>=wallAt+9){
            focus(mc,false);charged=board;chargedOrders=0;press(mc,"charge");
        }
        if(charged>0&&board==charged+9&&chargedOrders==0)press(mc,"charge");
        if(charged>0&&board==charged+16)
            camera(mc,spot(d,-1.8,11.7,4.12),spot(d,1.1,3.2,1.2));
        if(charged>0&&board>=charged+21&&crossed>0&&!assault){
            capture("shielddeck-charge");assault=true;
            trace("SHIELD_DECK_CHARGE "+tally());
        }
        if(assault&&board>=charged+25){emerge(mc);return;}
        if(board==1||board%3==0)server(mc,SurveyShieldDeck::sample);
        check(board<170,"no physical advance "+tally());
    }
    private static void helm(Minecraft mc){
        if(!live(mc))return;
        var a=ship(mc,OWN);var b=ship(mc,NavalDuel.RAIDER);
        if(a==null||b==null||a.enemyMax()==0)return;
        if(a.locked()&&!mc.player.isPassenger()){
            deck(mc,new NavalGangway(a.getX(),a.getZ(),b.getX(),b.getZ()));return;
        }
        if(a.hauling()){focus(mc,false);return;}
        if(mc.player.getVehicle()!=a||a.ended())return;
        if(leave!=0){emerge(mc);return;}
        helm++;
        if(helm==1){mc.getToasts().clear();press(mc,"wall");}
        if(helm==14&&wall==0)press(mc,"wall");
        if(helm==3||helm==17||round==1&&helm%5==0)server(mc,SurveyShieldDeck::sample);
        if(round==0){
            mc.options.keyUp.setDown(true);
            int aim=a.bearing();
            mc.options.keyLeft.setDown(aim< -5);mc.options.keyRight.setDown(aim>5);
            if(a.board()&&helm%3==0){
                if(!hooked)trace("SHIELD_DECK_HOOK t="+helm+" gap="+a.range()+" hp="+a.health());
                hooked=true;press(mc,"bash");
            }
        }else{
            mc.options.keyDown.setDown(true);
            if(a.rescueBoat()&&seen==0){
                check(a.wingHP(1)==0&&a.swimmers()==2&&a.rescued()==0,"no physical wreck");
                seen=helm;
                trace("SHIELD_DECK_SEARCH t="+helm+" range="+a.swimmerRange()+" deadline="+a.rescueWindow());
            }
            if(seen>0&&!help){
                var launch=ship(mc,CUTTER);
                if(launch!=null){
                    var at=launch.position();
                    if(helm==seen+10){
                        Vec3 turn=at.subtract(mc.player.getEyePosition());
                        mc.player.setYRot((float)toDegrees(atan2(-turn.x,turn.z)));
                        mc.player.setXRot(4);
                    }
                    if(helm==seen+15)capture("shielddeck-lines");
                    if(picked==2&&a.rescued()==2&&a.swimmers()==0){
                        if(wallAt==0){
                            wallAt=helm;
                            var eye=at.add(-launch.getLookAngle().z*9,3.8,launch.getLookAngle().x*9);
                            camera(mc,eye,at.add(0,2.3,0));
                        }
                        if(helm>=wallAt+5){
                            capture("shielddeck-survivors");help=true;
                            trace("SHIELD_DECK_RESCUE "+tally());
                        }
                    }
                }
            }
            if(help&&helm>=wallAt+9){emerge(mc);return;}
        }
        check(helm<625,"missed encounter "+tally());
    }
    private static void reset(){
        ships=wall=raised=lanes=shots=crossed=chargedOrders=hits=picked=confirm=credit=0;
        helm=board=seen=wallAt=charged=leave=0;
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>3400||++age>1200)throw new AssertionError("stalled "+phase+" age="+age+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(phase==15){
            if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
            if(c==null){helm(mc);return;}
            if(c.mission.active())return;
            focus(mc,false);
            trace("SHIELD_DECK_OBSERVED "+tally());
            check(ships==11&&wall==7&&c.naval.returning(),"did not register watch");
            if(round==0)check(hooked&&defence&&assault&&lanes==3&&raised>=2&&chargedOrders>0&&crossed>0,"did not guard and charge");
            else check(seen>0&&picked==2&&help&&confirm>0&&shots>0&&c.naval.fleet.hull(1)==0,"incomplete rescue");
            server(mc,SurveyShieldDeck::returned);step(16);return;
        }
        if(c==null||age<6)return;
        var n=c.naval;var f=n.fleet;
        switch(phase){
            case 0->{
                if(round==0){view=mc.options.getCameraType();hidden=mc.options.hideGui;}
                reset();focus(mc,false);server(mc,SurveyShieldDeck::stage);step(1);
            }
            case 1->{if(c.here!=30||c.count()!=12||n.boat()!=0)return;Net.send("speed",4,0);buy(c,BUY);step(2);}
            case 2->{if(n.boat()!=1)return;buy(c,NavalFleet.BUILD);step(3);}
            case 3->{if(f.count()!=1)return;buy(c,NavalFleet.BUILD);step(4);}
            case 4->{
                if(f.count()!=2)return;
                cash=c.gold;check(cash==742&&f.watch()==0,"price/initial watch");
                if(round==0){((CampaignScreen)mc.screen).showPage(2);step(5);}
                else{buy(c,NavalFleet.SHIELDS);step(11);}
            }
            case 5->{if(SurveyMarketPanel.harbour((CampaignScreen)mc.screen))step(6);}
            case 6->{click(mc,-2);step(7);}
            case 7->{click(mc,-3);step(8);}
            case 8->{click(mc,2);step(9);}
            case 9->{
                if(f.watch()!=2)return;
                check(new NavalCrew(c).flagship(2)==5&&c.gold==cash,"not the bow watch");
                capture("shielddeck-volley");click(mc,0);step(10);
            }
            case 10->{
                if(f.watch()!=0)return;
                check(new NavalCrew(c).flagship(2)==0&&c.gold==cash,"did not restore default allocation");
                click(mc,1);step(11);
            }
            case 11->{
                if(f.watch()!=1)return;
                check(new NavalCrew(c).flagship(2)==2&&c.gold==cash,"not the wall watch");
                if(round==0)capture("shielddeck-watch");else server(mc,SurveyShieldDeck::damaged);
                step(12);
            }
            case 12->{if(round==1&&f.hull(1)!=NavalFleet.MINIMUM)return;buy(c,patrol(35,4));step(13);}
            case 13->{if(!c.mission.active())return;serial=c.mission.serial;cash=c.gold;server(mc,SurveyShieldDeck::manifest);step(14);}
            case 14->{check(serial==c.mission.serial,"changed ticket");Net.send("fight",serial,FieldMission.NAVAL);step(15);}
            case 16->{
                if(round==0){round=1;step(0);return;}
                Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(17);
            }
            case 17->{
                if(n.sailing())return;
                check(c.here==30&&n.moored()==30&&f.hull(1)==0&&f.manned(c)==1&&n.defeats()==1&&n.victories()==0&&
                    n.deliveries()==0&&n.tow()==null&&c.gold==cash,"wrong return or duplicate prize");
                server(mc,SurveyShieldDeck::saved);step(18);
            }
            case 18->{
                focus(mc,true);
                trace("SHIELD_DECK_OK ticks="+ticks+" wall=true charge=true rescue=2 shots="+shots+
                    " rolls=true loaded=true removed=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}catch(Throwable failure){
            focus(mc,true);trace("SHIELD_DECK_ERROR phase="+phase+" age="+age+" "+tally()+" "+failure);
            failure.printStackTrace();mc.stop();
        }
    }
}
