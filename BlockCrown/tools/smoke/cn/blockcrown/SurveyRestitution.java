package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalGangway;
import cn.blockcrown.sim.NavalTraffic;
import cn.blockcrown.sim.NavalSpeech;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.NavalSalvage;
import cn.blockcrown.sim.Honour;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import java.util.Objects;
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

/** A live loss in the NPC ledger. Only the captain's original harbour is
 * staged. Real ship and armour purchases, helm, grappling order, melee,
 * inventory cleanup and the same receipt buttons as the normal harbour. */
final class SurveyRestitution {
    private static int phase,age,ticks,serial,helm,frames,swings,hooks,port=-1,care,trust,gold,stock;
    private static boolean sighted,photographed;
    private static int heard;
    private static NavalSalvage.Lot lot;
    private static Naval.Offer delivery,fit,transfer;
    private static int frame,retained,crossing,lane,wet;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static Vec3 home;
    private static ListTag items;
    private static CameraType view;
    private static boolean hidden;
    private static final int PREY=NavalTraffic.TRADERS+1;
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
            b.naval.quarry()==c.naval.quarry()&&c.naval.contact()==b.naval.contact()&&c.naval.station()==b.naval.station()&&
            c.naval.waiting(c)==b.naval.waiting(b)&&c.naval.receipt().equals(b.naval.receipt())&&
            c.naval.traffic.cleared()==b.naval.traffic.cleared()&&c.naval.traffic.screened()==b.naval.traffic.screened()&&
            c.naval.traffic.sales()==b.naval.traffic.sales()&&c.naval.traffic.raids()==b.naval.traffic.raids()&&
            c.x==b.x&&c.y==b.y&&c.gold==b.gold&&c.naval.hp()==b.naval.hp()&&c.encounter==b.encounter,"lost maritime state");
        check(Objects.equals(c.naval.tow(),b.naval.tow())&&c.naval.fleet.hull(0)==b.naval.fleet.hull(0),"lost hull on reload");
        check(Objects.equals(c.naval.salvage.taken(PREY),b.naval.salvage.taken(PREY))&&
            Objects.equals(c.naval.salvage.prize(),b.naval.salvage.prize())&&
            c.naval.salvage.returned()==b.naval.salvage.returned()&&c.honour.value(c,Honour.CARE)==b.honour.value(b,Honour.CARE)&&
            c.audience.bonds[10].trust==b.audience.bonds[10].trust,"lost claim on reload");
        for(int i=0;i<NavalTraffic.SHIPS;i++)
            check(Objects.equals(c.naval.traffic.at(c,i),b.naval.traffic.at(b,i))&&
                Objects.equals(c.naval.traffic.guard(c,i),b.naval.traffic.guard(b,i)),"moved vessel "+i);
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.seed==143748L&&c.gold==200&&c.count()==3&&c.time==60&&c.naval.boat()==0&&c.encounter<0&&
            p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"not fresh");
        home=p.position();items=p.getInventory().save(new ListTag());
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.here==30&&c.paused,"not at market");
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("RESTITUTION_START seed="+c.seed+" fixture=port30 gold="+c.gold+" crew="+c.count());
    }
    private static final int SEND=2,HUNT=3,NEXT=4,PREV=5;
    private static void market(Minecraft mc,int target){
        var s=(CampaignScreen)mc.screen;
        var panel=SurveyMarketPanel.bounds(s);
        int x=panel.x(),y=panel.y(),w=panel.w(),h=panel.h();
        int a=x+7,b=y+25,width=w-14;
        int u=switch(target){case HUNT->a+width*7/8;case NEXT->a+width-17;case PREV->a+17;default->x+w/2;};
        int v=switch(target){case HUNT->b+48;case NEXT,PREV->b+68;default->y+h-14;};
        check(s.mouseClicked(u,v,0),"no port control "+target+" at "+u+","+v);
    }
    private static void encounter(ServerPlayer p){
        var c=CampaignData.get(p).state;var sea=c.naval;
        var q=sea.traffic.at(c,PREY);
        check(q!=null&&q.raider()&&sea.contact()==PREY&&sea.quarry()==PREY&&sea.afloat()&&
            c.encounter==c.parties.size()-1&&c.mission.type==FieldMission.NAVAL&&c.mission.action==Naval.PATROL&&
            c.mission.serial==serial&&sea.threatened()&&!sea.escort()&&sea.hold()==0&&
            Terrain.atlas(c.seed).kind((int)c.x,(int)c.y)==Terrain.WATER,"wrong target");
        double gap=hypot(q.x()-c.x,q.y()-c.y);
        check(gap<=3.8&&q.to()==port,"out of range or new sortie");
        check(lot.equals(sea.salvage.taken(PREY))&&sea.salvage.prize()==null,"premature recovery");
        saved(p);trace("RESTITUTION_ENCOUNTER serial="+serial+" distance="+gap+" x="+c.x+" y="+c.y+" ticket="+c.mission.action);
    }
    private static void crew(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.getVehicle() instanceof NavalShip&&p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"not at helm");
        int flag=0,enemy=0,merchant=0,own=0,foes=0;
        for(Entity e:p.serverLevel().getAllEntities())if(!e.isRemoved()){
            if(e instanceof NavalShip boat){
                if(boat.kind()==NavalDuel.OWN)flag++;
                if(boat.kind()==NavalDuel.RAIDER)enemy++;
                if(boat.kind()==NavalDuel.MERCHANT)merchant++;
            }
            if(e instanceof Soldier s&&s.isAlive()){
                check(s.getVehicle() instanceof NavalShip rig&&rig.kind()==(s.friendly()?NavalDuel.OWN:NavalDuel.RAIDER),"wrong rig");
                if(s.friendly()){own++;check(s.rosterId>0,"missing crew identity");}else foes++;
            }
        }
        check(flag==1&&enemy==1&&merchant==0&&own==c.mission.allowed(c)&&foes==c.mission.forecast(c),"not an independent patrol");
        trace("RESTITUTION_FIELD ships=2 cargo=0 own="+own+" foes="+foes);
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&p.position().distanceTo(home)<.3&&
            items.equals(p.getInventory().save(new ListTag()))&&!c.mission.active()&&c.naval.sailing()&&c.paused,"failed field cleanup");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"remaining actor "+e);
        check(c.naval.traffic.at(c,PREY)==null&&c.naval.traffic.hunted(c,port)&&c.naval.traffic.resting(c)==1,"pirate respawned");
        check(c.naval.tow()!=null&&c.naval.tow().raider()==PREY&&c.naval.tow().hp()==NavalDuel.enemyMax(true)&&
            c.naval.tow().voyage()==c.naval.trips()&&c.naval.fleet.count()==0,"unverified hull");
        saved(p);trace("RESTITUTION_RETURN hull="+c.naval.hp()+" result="+c.naval.receipt()+" actors=0 backup=false");
    }
    private static NavalShip ship(Minecraft mc,int kind){
        for(Entity e:mc.level.entitiesForRendering())if(e instanceof NavalShip s&&!s.isRemoved()&&s.kind()==kind)return s;
        return null;
    }
    private static void press(Minecraft mc,String action){
        for(KeyMapping key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+action)){
            check(!key.isUnbound(),"unbound "+action);KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("mapping missing "+action);
    }
    private static void camera(Minecraft mc,boolean close){
        NavalShip a=ship(mc,0),b=ship(mc,1);
        if(a==null||b==null)return;
        Vec3 center=a.position().lerp(b.position(),close?.48:.42);
        Vec3 axis=b.position().subtract(a.position()).normalize();
        Vec3 across=new Vec3(-axis.z,0,axis.x);
        var tender=ship(mc,NavalDuel.MERCHANT);
        if(!close&&tender!=null)center=center.lerp(tender.position(),.23);
        Vec3 eye=center.add(across.scale(close?14:42)).add(axis.scale(close?-6:-12)).add(0,close?7:12,0);
        var stand=new ArmorStand(mc.level,eye.x,eye.y,eye.z);
        Vec3 to=center.add(0,close?2.35:4.1,0).subtract(stand.getEyePosition());
        stand.setYRot(stand.yRotO=(float)toDegrees(atan2(-to.x,to.z)));
        stand.yHeadRot=stand.yHeadRotO=stand.getYRot();
        stand.setXRot(stand.xRotO=(float)toDegrees(atan2(-to.y,to.horizontalDistance())));
        stand.xo=eye.x;stand.yo=eye.y;stand.zo=eye.z;
        mc.options.hideGui=true;
        mc.setCameraEntity(stand);
    }
    private static void focus(Minecraft mc,boolean restore){
        mc.options.keyUp.setDown(false);mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(false);mc.options.keyUse.setDown(false);
        if(mc.player!=null&&mc.getCameraEntity()!=mc.player)mc.setCameraEntity(mc.player);
        mc.options.setCameraType(restore&&view!=null?view:CameraType.FIRST_PERSON);
        mc.options.hideGui=restore&&hidden;
    }
    private static void board(Minecraft mc){
        var hero=mc.player;
        if(++frames==1){focus(mc,false);press(mc,"wall");trace("RESTITUTION_BOARD helm="+helm+" hooks="+hooks);}
        if(frames==6)camera(mc,true);
        if(frames==13){capture("restitution-plank");photographed=true;}
        if(frames<17)return;
        if(frames==17){focus(mc,false);mc.getToasts().clear();}
        // The ships have a real opening between the two brows. Keep a
        // screen while the enemy approaches and walk to a reachable cut.
        NavalShip a=ship(mc,0),b=ship(mc,1);
        if(a==null||b==null)return;
        if(frames==48)press(mc,"charge");
        var deck=new NavalGangway(a.getX(),a.getZ(),b.getX(),b.getZ());
        double u=deck.u(hero.getX(),hero.getZ()),v=deck.v(hero.getX(),hero.getZ());
        if(a.climb()>0){
            var r=NavalGangway.ladder(u,v);wet++;crossing=0;
            hero.setYRot((float)toDegrees(atan2(hero.getX()-deck.x(r.u(),r.v()),deck.z(r.u(),r.v())-hero.getZ())));
            hero.setXRot(-12);mc.options.keyUse.setDown(false);mc.options.keyJump.setDown(true);mc.options.keyUp.setDown(true);
            mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);return;
        }
        mc.options.keyJump.setDown(false);
        Soldier target=null;
        int enemies=0,allies=0;
        double best=Double.POSITIVE_INFINITY;
        for(Entity e:mc.level.entitiesForRendering()){
            if(!(e instanceof Soldier enemy)||!enemy.isAlive()||enemy.isRemoved())continue;
            if(enemy.friendly()){allies++;continue;}
            enemies++;
            if(enemy.getY()<NavalShip.WATER+.8)continue;
            double x=deck.u(enemy.getX(),enemy.getZ()),z=deck.v(enemy.getX(),enemy.getZ());
            double d=enemy.distanceToSqr(hero)+(hero.hasLineOfSight(enemy)?0:30)+(NavalGangway.direct(u,v,x,z)?0:25);
            if(d<best){target=enemy;best=d;}
        }
        if(frames%80==0)trace("RESTITUTION_MELEE frame="+frames+" crew="+allies+" pirates="+enemies+
            " hp="+hero.getHealth()+" swings="+swings+" wet="+wet);
        if(target==null){focus(mc,false);return;}
        double x=deck.u(target.getX(),target.getZ()),z=deck.v(target.getX(),target.getZ());
        boolean direct=NavalGangway.direct(u,v,x,z);
        Vec3 goal=target.getEyePosition().add(0,-.38,0);
        if(!direct){
            if(crossing==0||crossing*u< -1.35){
                crossing=u>0?1:-1;
                lane=NavalGangway.choose(u,v,x,z,0,0,1);
            }
            var next=NavalGangway.next(u,v,crossing,lane,1);
            goal=new Vec3(deck.x(next.u(),next.v()),hero.getEyeY(),deck.z(next.u(),next.v()));
        }else crossing=0;
        Vec3 aim=goal.subtract(hero.getEyePosition());
        float yaw=(float)toDegrees(atan2(-aim.x,aim.z));
        float pitch=(float)toDegrees(atan2(-aim.y,aim.horizontalDistance()));
        hero.setYRot(yaw);hero.setYHeadRot(yaw);hero.setXRot(pitch);
        boolean visible=hero.hasLineOfSight(target);
        boolean move=!direct||hero.distanceTo(target)>2.18||!visible;
        mc.options.keyUp.setDown(move);
        // Walk round the mast, never move the captain, target, deck or hit points in server code.
        boolean around=direct&&move&&abs(u)>2.35&&(hero.horizontalCollision||!visible);
        mc.options.keyRight.setDown(around&&frames%60<30);
        mc.options.keyLeft.setDown(around&&frames%60>=30);
        boolean ready=hero.getAttackStrengthScale(0)>.92f;
        mc.options.keyUse.setDown(direct&&!ready&&hero.distanceTo(target)<4.2);
        if(direct&&visible&&hero.distanceTo(target)<2.82&&ready&&mc.gameMode!=null){
            if(hero.isUsingItem())mc.gameMode.releaseUsingItem(hero);
            mc.gameMode.attack(hero,target);hero.swing(InteractionHand.MAIN_HAND);swings++;
            if(swings==1)capture("restitution-axe");
        }
    }
    private static void helm(Minecraft mc){
        if(!live(mc))return;
        var boat=ship(mc,NavalDuel.OWN);if(boat==null)return;
        if(boat.locked()&&!mc.player.isPassenger()){board(mc);return;}
        if(mc.player.getVehicle()!=boat)return;
        if(++helm==1)server(mc,SurveyRestitution::crew);
        if(helm==2||helm==38||helm==91)mc.getToasts().clear();
        mc.options.keyUp.setDown(!boat.hauling()&&!boat.locked());
        if(boat.board()&&helm%3==0){press(mc,"bash");hooks++;}
        if(boat.hauling()&&!sighted){
            boolean shiman=boat.getPassengers().stream().anyMatch(p->p instanceof Soldier s&&s.friendly()&&s.isAlive()&&s.comrade()==1);
            var cue=NavalSpeech.decode(boat.voice());
            check(cue==(shiman?NavalSpeech.Cue.HAND_SHIMAN:NavalSpeech.Cue.HAND_SAILOR),"our grapple speaker "+cue);
            trace("RESTITUTION_VOICE hand="+cue+" shiman="+shiman);
            sighted=true;
        }
        if(boat.hauling()&&sighted&&boat.voice()!=0&&++heard==7)capture("restitution-grapple");
    }
    private static void inspect(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(c.naval.salvage.returned()==1&&c.naval.salvage.resold()==0&&c.naval.salvage.prize()==null&&
            c.sites.get(lot.source()).stock[lot.item()]==stock+lot.count()&&c.gold==gold&&
            c.honour.value(c,Honour.CARE)==care+1&&c.audience.bonds[lot.title().lord()].trust==trust+1,"settlement or repeated reward");
        saved(p);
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
    private static void clickCargo(CampaignScreen s,boolean receipt){
        var panel=SurveyMarketPanel.bounds(s);
        int x=panel.x(),y=panel.y(),w=panel.w(),h=panel.h();
        check(s.mouseClicked(receipt?x+w/4:x+w-80,receipt?y+h-14:y+10,0),"claim control");
    }
    private static boolean confirming(CampaignScreen s){
        try{
            var field=CampaignScreen.class.getDeclaredField("harbour");
            field.setAccessible(true);var page=field.get(s);
            var prompt=page.getClass().getDeclaredField("unseal");
            prompt.setAccessible(true);
            return transfer.equals(prompt.get(page));
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void review(CampaignScreen s){
        var panel=SurveyMarketPanel.bounds(s);
        int x=panel.x(),y=panel.y(),w=panel.w();
        check(s.mouseClicked(x+w-39,y+105,0)&&confirming(s),"missing personal hold confirmation");
    }
    private static void prize(CampaignScreen s,int step){
        var panel=SurveyMarketPanel.bounds(s);
        int x=panel.x(),y=panel.y(),w=panel.w(),h=panel.h();
        int u=step==0?x+w-122:step==1?x+w/4:x+w*3/4;
        int v=step==0?y+10:step==1?y+25+(h-30>=172?52:40)+5+15+8:y+h-14;
        check(s.mouseClicked(u,v,0),"missed prize order "+u+","+v+" step="+step);
    }
    private static void inspectShip(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(c.naval.tow()==null&&c.naval.fleet.count()==1&&c.naval.fleet.hull(0)==frame&&
            c.naval.hold()==0&&c.naval.traffic.cleared()==1&&c.gold==gold-fit.cost()&&c.count()==retained&&
            c.naval.salvage.returned()==1&&c.naval.salvage.resold()==0&&c.naval.salvage.prize()==null&&
            c.sites.get(lot.source()).stock[lot.item()]==stock+lot.count()&&c.honour.value(c,Honour.CARE)==care+1&&
            c.audience.bonds[lot.title().lord()].trust==trust+1,"conversion changed cargo, roster or reward");
        saved(p);
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>5000||++age>2850)throw new AssertionError("stalled at "+phase+" age="+age+" screen="+mc.screen);
        if(pending)return;
        var c=campaign(mc);
        if(c!=null&&phase!=10&&!painted((CampaignScreen)mc.screen))return;
        switch(phase){
            case 0->{
                if(c==null)return;
                hidden=mc.options.hideGui;view=mc.options.getCameraType();focus(mc,false);
                server(mc,SurveyRestitution::stage);step(1);
            }
            case 1->{
                if(c==null||c.here!=30||age<6)return;
                Net.send("speed",4,0);Net.send("wait",20,0);step(2);
            }
            case 2->{
                if(c==null||c.time<260||!c.paused)return;
                var traffic=c.naval.traffic;lot=c.naval.salvage.taken(PREY);
                check(c.time==260&&traffic.raids()>0&&lot!=null&&lot.source()==35&&lot.count()==4&&lot.title().lord()==10&&
                    c.naval.salvage.prize()==null&&c.naval.boat()==0,"no genuine NPC loss");
                var pirate=traffic.at(c,PREY);check(pirate!=null,"no active raider");port=pirate.to();
                trace("RESTITUTION_LOSS "+lot+" raids="+traffic.raids());
                // Spend only the ordinary opening purse. No campaign experience,
                // crew statistics, positions, enemy damage or result supplied here.
                // A padded cap instead of the iron helm frees exactly 30
                // silver to take the three actual volunteers on this patrol.
                Net.send("wear",4,1);Net.send("wear",0,1);Net.send("wear",3,1);Net.send("hire",3,0);
                var s=(CampaignScreen)mc.screen;s.keyPressed(70,0,0);s.showPage(2);step(3);
            }
            case 3->{if(c!=null&&age>=7&&c.gear.worn[4]==1&&c.gear.armor()==7&&c.count()==6&&
                SurveyMarketPanel.harbour((CampaignScreen)mc.screen))step(4);}
            case 4->{if(c!=null&&age>=7){market(mc,SEND);step(5);}}
            case 5->{
                if(c==null||c.naval.boat()==0||age<8)return;
                check(c.naval.moored()==30&&c.gold==22&&c.count()==6&&c.sites.get(30).recruits==0,"unpaid loadout");
                market(mc,HUNT);step(6);
            }
            case 6->{if(c!=null&&age>=6){market(mc,NEXT);step(7);}}
            case 7->{
                if(c==null||age<10)return;
                check(c.naval.offer(c,Naval.patrol(lot.source(),PREY)).enabled(),"departed");
                capture("restitution-orders");market(mc,SEND);step(8);
            }
            case 8->{
                if(c==null||!c.mission.active())return;
                serial=c.mission.serial;server(mc,SurveyRestitution::encounter);step(9);
            }
            case 9->{
                if(c==null||age<8)return;
                capture("restitution-contact");Net.send("fight",serial,FieldMission.NAVAL);step(10);
            }
            case 10->{
                if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
                if(c==null){helm(mc);return;}
                if(c.mission.active())return;
                focus(mc,false);
                check(sighted&&photographed&&frames>10&&hooks>0&&c.naval.victories()==1&&c.naval.defeats()==0&&
                    lot.equals(c.naval.salvage.prize())&&c.naval.salvage.taken(PREY)==null&&
                    c.naval.salvage.recovered()==1&&c.naval.salvage.returned()==0,"no real boarding victory "+c.message);
                trace("RESTITUTION_CAPTURED frames="+frames+" swings="+swings+" silver="+c.gold+" hp="+c.naval.hp());
                server(mc,SurveyRestitution::returned);step(11);
            }
            case 11->{
                if(c==null||age<10)return;
                capture("restitution-recovered");Net.send("withdraw",serial,FieldMission.NAVAL);Net.send("pause",0,0);step(12);
            }
            case 12->{
                if(c==null||c.naval.sailing())return;
                check(c.here==lot.source()&&c.naval.moored()==c.here&&c.naval.salvage.recipient(c)==lot.title().lord()&&
                    c.naval.salvage.credit(c),"wrong receiving port or owner");
                var s=(CampaignScreen)mc.screen;s.keyPressed(70,0,0);s.showPage(2);step(13);
            }
            case 13->{if(c!=null&&age>=7&&SurveyMarketPanel.harbour((CampaignScreen)mc.screen))step(14);}
            case 14->{if(c!=null&&age>=7){clickCargo((CampaignScreen)mc.screen,false);step(15);}}
            case 15->{
                if(c==null||age<12)return;
                delivery=c.naval.offer(c,Naval.RESTORE);
                check(delivery.enabled()&&c.naval.offer(c,Naval.AUCTION).enabled(),"missing choice");
                gold=c.gold;stock=c.sites.get(c.here).stock[lot.item()];
                trust=c.audience.bonds[lot.title().lord()].trust;care=c.honour.value(c,Honour.CARE);
                transfer=c.naval.offer(c,Naval.UNSEAL);
                check(transfer.enabled()&&transfer.income()==0&&transfer.quantity()==lot.count(),"wrong transfer quote");
                capture("restitution-ledger");review((CampaignScreen)mc.screen);step(24);
            }
            case 24->{
                if(c==null||age<8)return;
                var s=(CampaignScreen)mc.screen;
                check(confirming(s)&&lot.equals(c.naval.salvage.prize())&&c.naval.hold()==0&&
                    c.gold==gold&&c.sites.get(c.here).stock[lot.item()]==stock,"preview spent the seal");
                capture("restitution-unseal");clickCargo(s,true);step(25);
            }
            case 25->{
                if(c==null||age<6)return;
                var s=(CampaignScreen)mc.screen;
                check(!confirming(s)&&c.naval.offer(c,Naval.RESTORE).equals(delivery)&&
                    c.naval.hold()==0&&lot.equals(c.naval.salvage.prize()),"cancel did not preserve provenance");
                trace("RESTITUTION_SEAL owner="+lot.title().lord()+" count="+lot.count()+" cancel=true");
                clickCargo(s,true);step(16);
            }
            case 16->{
                if(c==null||c.naval.salvage.prize()!=null)return;
                Net.send("naval",delivery.code(),delivery.stamp());
                Net.send("naval",transfer.code(),transfer.stamp());step(17);
            }
            case 17->{
                if(c==null||age<9)return;
                check(c.naval.hold()==0&&!c.naval.offer(c,Naval.UNSEAL).enabled()&&
                    c.naval.salvage.returned()==1&&c.sites.get(c.here).stock[lot.item()]==stock+lot.count()&&
                    c.honour.value(c,Honour.CARE)==care+1&&c.audience.bonds[lot.title().lord()].trust==trust+1,"missing credit");
                capture("restitution-returned");server(mc,SurveyRestitution::inspect);step(18);
            }
            case 18->{
                if(c==null||age<7)return;
                check(c.naval.tow()!=null&&c.naval.tow().raider()==PREY,"lost prize after returning goods");
                prize((CampaignScreen)mc.screen,0);step(19);
            }
            case 19->{
                if(c==null||age<12)return;
                fit=c.naval.offer(c,Naval.CONVERT);frame=c.naval.tow().frame();retained=c.count();
                check(fit.enabled()&&fit.cost()==42&&fit.quantity()==frame&&c.naval.offer(c,Naval.DISMANTLE).enabled(),
                    "no conversion choice "+fit.block()+" cash="+c.gold);
                capture("restitution-tow");prize((CampaignScreen)mc.screen,1);step(20);
            }
            case 20->{
                if(c==null||age<10)return;
                check(c.gold==gold&&c.naval.fleet.count()==0&&c.naval.tow()!=null,"preview committed a debit");
                prize((CampaignScreen)mc.screen,2);step(21);
            }
            case 21->{
                if(c==null||c.naval.tow()!=null||age<8)return;
                Net.send("naval",fit.code(),fit.stamp());step(22);
            }
            case 22->{
                if(c==null||age<10)return;
                check(c.naval.fleet.hull(0)==frame&&c.naval.fleet.count()==1&&c.count()==retained&&
                    c.gold==gold-fit.cost()&&c.naval.tow()==null,"conversion replayed");
                capture("restitution-fitted");
                trace("RESTITUTION_REFIT frame="+frame+" before="+gold+" spend="+fit.cost()+" after="+c.gold+" roster="+retained);
                server(mc,SurveyRestitution::inspectShip);step(23);
            }
            case 23->{
                if(c==null||age<7)return;
                focus(mc,true);
                trace("RESTITUTION_OK fixture=port30 crew=6 originalLoss="+lot.lostAt()+" owner="+lot.title().lord()+
                    " returned="+lot.count()+" swings="+swings+" hooks="+hooks+" care="+(care+1)+" trust="+(trust+1)+
                    " cutter="+frame+" reloaded=true replay=true actors=0 errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable e){
            focus(mc,true);trace("RESTITUTION_ERROR phase="+phase+" age="+age+" helm="+helm+" board="+frames+" swings="+swings+" "+e);
            e.printStackTrace();mc.stop();
        }
    }
}
