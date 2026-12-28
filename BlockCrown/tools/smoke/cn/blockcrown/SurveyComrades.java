package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.ComradeLook;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Lineup;
import cn.blockcrown.sim.ServiceMarks;
import cn.blockcrown.sim.TroopKit;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.Survey.*;

/** One scratch roster, through the road, a real journal interaction and one field loss.
 * Never add a test soldier. Only the production march and battle may deploy units. */
final class SurveyComrades {
    private static final int X=Realm.PLACES[0].bx()-3,Z=Realm.PLACES[0].bz()-170;
    private static int phase,age,slot;
    private static volatile int[] actors;
    private static volatile boolean ready;
    private static volatile String failure;
    private static volatile int captain,captainActor;
    private static volatile String roadAnswer;
    private static boolean oldShift;
    private static int ask,clicked;
    private static String world;
    private static ListTag inventory;
    private static Battle previous;

    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Object get(Object owner,String name){
        try{
            Class<?> type=owner instanceof Class<?> k?k:owner.getClass();
            var f=type.getDeclaredField(name);f.setAccessible(true);
            return f.get(owner instanceof Class<?>?null:owner);
        }catch(ReflectiveOperationException e){throw new AssertionError(name,e);}
    }
    private static Battle session(ServerPlayer p){
        return (Battle)((Map<?,?>)get(CampaignServer.class,"FIELDS")).get(p.getUUID());
    }
    private static void next(){phase++;age=0;}
    private static void server(Minecraft mc,Consumer<ServerPlayer> task){
        next();ready=false;
        SurveyTowns.drive(mc,p->{
            try{
                check("comrades".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
                        .getFileName().toString().equals(Survey.scratch),"wrong world");
                task.accept(p);ready=true;
            }catch(AssertionError|RuntimeException e){failure=e.toString();}
        });
    }
    private static void home(ServerPlayer p){
        check(session(p)==null&&p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP)&&
            inventory.equals(p.getInventory().save(new ListTag()))&&p.getInventory().selected==slot,"inventory or dimension");
        for(var actor:p.getServer().getLevel(Battle.DIM).getAllEntities()){
            if(!actor.isRemoved())check(!(actor instanceof Soldier)&&!(actor instanceof SiegeCart)&&
                !actor.getTags().contains(Battle.MOUNT),"orphaned field actor "+actor.getId());
        }
    }
    private static void seed(ServerPlayer p){
        Campaign c=CampaignData.get(p).state;
        check(c.here==0&&c.seed==143748L&&c.battles==0&&c.count()==3,"not a fresh army");
        inventory=p.getInventory().save(new ListTag());slot=p.getInventory().selected;home(p);
        c.time=108;c.gold=2500;c.xp=1000;c.paused=true;
        for(int r=1;r<=3;r++){c.command("upgrade",r,1);c.command("issue",r,1);}
        for(int i=0;i<3;i++)check(ComradeLook.role(c,i)==i+1&&ComradeLook.equipped(c,i),"promotion "+i);
        c.troops[3]+=5; // Six riders would have hidden both footmen in the old road preview.
        c.career.realm=0;c.career.rank=5;c.gear.color=0;c.roll.enlisted(c,0);
        // The fifth ordinary rider was outside the old six-man preview.
        var last=c.roster.slot(c,3,5);
        last.fights=10;captain=last.id;
        c.lineup.command(c,last.id,c.lineup.ticket(Lineup.HORSE,Lineup.CHARGE));
        check(c.lineup.leading(c,Lineup.HORSE)==last,"captain was not appointed");
        c.setFoot(X,Z,false);
        check(c.here<0,"not on the field road");
        Net.sendView(p,c,0);
        trace("COMRADES_MUSTER issued="+c.company.issued+" ready="+c.count());
    }
    private static void person(Soldier s,int i){
        check(s.comrade()==i&&s.friendly()&&s.face()==ComradeLook.face(143748L,i)&&
            s.visage()==ComradeLook.visage(143748L,i)&&s.unitClass()==i+1&&s.equipped()&&s.side()==0&&
            s.isCustomNameVisible()&&s.getName().getString().contains(ComradeLook.name(i)),"identity "+i);
        check(s.getMainHandItem().is(i==0?Items.IRON_SWORD:i==1?Items.BOW:Armoury.LANCE.get()),"weapon "+i);
    }
    private static void inspect(ServerPlayer p,boolean road,boolean injured){
        var b=session(p);
        check(b!=null&&b.town==road&&p.getPersistentData().contains(Battle.BACKUP),"session");
        if(!road)previous=b;
        else if(injured){
            // A late teardown from the last fight must neither mark freshly
            // deployed men dead nor sweep the next scene's actors.
            var c=CampaignData.get(p).state;
            previous.settle();previous.cleanup();previous=null;
            check(c.battles==1&&(int)get(c.roll.cohort,"down")==-1&&session(p)==b,"late casualty mask");
            trace("COMRADES_REPLAY blocked=true");
        }
        var group=(List<?>) (road?get(get(b,"walk"),"retinue"):get(b,"men"));
        int[] found=new int[3];
        int own=0,officers=0;
        var campaign=CampaignData.get(p).state;
        for(Object o:group){
            var s=(Soldier)o;
            if(!road){s.setNoAi(true);s.getNavigation().stop();s.nextStrike=Integer.MAX_VALUE;}
            if(!s.friendly()||s.auxiliary||s.watchman){check(s.comrade()==-1,"borrowed comrade");continue;}
            own++;
            if(s.rosterId==captain){
                check(s.comrade()==-1&&s.unitClass()==3&&ServiceMarks.rank(s.serviceMarks())==ServiceMarks.APPOINTED&&
                    ServiceMarks.grade(s.serviceMarks())==2&&s.equipped(),"captain on road or in battle");
                captainActor=s.getId();officers++;
            }
            int id=s.comrade();
            if(id<0)continue;
            check(found[id]==0,"duplicate "+id);person(s,id);found[id]=s.getId();
        }
        check(own==(road?6:8)&&found[0]!=0&&found[2]!=0&&(found[1]==0)==injured,"deployment "+own);
        check(officers==1,"missing or duplicated mounted captain "+officers);
        actors=found;
        if(road&&!injured){
            roadAnswer=TroopKit.talk(campaign,campaign.roster.get(campaign,1));
            check(!roadAnswer.isEmpty(),"missing camp line");
            var g=new FieldGround(p.serverLevel(),143748L);
            Vec3 at=g.required(X,Z);
            p.teleportTo(p.serverLevel(),at.x,at.y,at.z,180,0);p.setDeltaMovement(Vec3.ZERO);
            // Keep an unobstructed point of view within the default interaction range.
            for(int i=0;i<3;i++){
                Soldier s=(Soldier)p.serverLevel().getEntity(found[i]);
                var actor=s.getVehicle() instanceof Horse h?h:s;
                actor.setNoAi(true);actor.getNavigation().stop();actor.setDeltaMovement(Vec3.ZERO);
                var spot=g.required(X+(i==0?0:i==1?-2:3),Z-(i==0?3:i==1?4:6));
                actor.moveTo(spot.x,spot.y,spot.z+(i==0?.28:0),0,0);
                actor.setYHeadRot(0);actor.setYBodyRot(0);
            }
        }
        trace("COMRADES_DEPLOY road="+road+" injured="+injured+" own="+own+" captain="+captain);
    }
    private static void field(ServerPlayer p){
        home(p);
        Campaign c=CampaignData.get(p).state;
        var chief=Dominion.lord(c,0);var general=Dominion.lord(c,1);var enemy=Dominion.lord(c,4);
        chief.count=2;chief.camp=-1;chief.x=c.x;chief.y=c.y;
        c.career.attached=c.parties.indexOf(chief);
        check(c.career.support(c)==2&&!Battle.mayLead(c,chief)&&Battle.mayLead(c,general),"general vs sovereign");
        var fort=new Campaign.Site();fort.faction=0;fort.lord=Dominion.HOLDER;
        check(!Battle.mayLead(c,fort),"general owns no garrison orders");
        c.career.rank=4;check(!Battle.mayLead(c,general),"officer overreach");
        c.career.rank=6;check(Battle.mayLead(c,fort),"vassal garrison");fort.lord=1;
        check(!Battle.mayLead(c,fort)&&!Battle.mayLead(c,chief),"vassal overreach");
        c.career.rank=7;check(Battle.mayLead(c,fort)&&Battle.mayLead(c,chief)&&!Battle.mayLead(c,enemy),"national authority");
        c.career.rank=5;enemy.count=2;enemy.camp=-1;enemy.x=c.x;enemy.y=c.y+25./Terrain.SCALE;
        c.encounter=c.parties.indexOf(enemy);c.paused=true;
        Net.sendView(p,c,0);
    }
    private static void resolve(ServerPlayer p){
        var b=session(p);
        int own=0,allies=0;
        try{
            var order=Battle.class.getDeclaredMethod("orderFor",Soldier.class);order.setAccessible(true);
            for(Object o:(List<?>)get(b,"men")){
                Soldier s=(Soldier)o;
                int actual=(int)order.invoke(b,s);
                if(!s.friendly()){s.discard();continue;}
                if(s.auxiliary){check(actual==0,"commanded a sovereign");allies++;}
                else{check(actual==2,"missed shield wall");own++;}
                if(s.comrade()==1){
                    s.hurt(p.damageSources().genericKill(),128);
                    check(!s.isAlive(),"failed to down Shi Man");
                }
            }
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        check(allies==2&&own==8,"command scope");
        trace("COMRADES_WALL own="+own+" sovereign="+allies);
    }
    private static void settled(ServerPlayer p){
        home(p);
        var c=CampaignData.get(p).state;
        check(c.battles==1&&c.encounter<0&&c.roll.status(0)==0&&c.roll.status(1)==1&&c.roll.status(2)==0&&
            c.count()==7&&c.troops[2]==0&&c.company.injured(c)==1&&c.company.injured()==0&&
            c.roll.cohort.until[1]==c.day()+7,"wrong loss");
        trace("COMRADES_LOSS id=1 returnDay="+c.roll.cohort.until[1]+" ready="+c.count());
    }
    private static boolean live(Minecraft mc){
        return mc.player!=null&&mc.screen==null&&mc.player.level().dimension()==Battle.DIM&&mc.getOverlay()==null;
    }
    private static boolean seen(Minecraft mc){
        if(!ready||!live(mc)||age<18)return false;
        for(int i=0;i<3;i++)if(actors[i]!=0){
            if(!(mc.level.getEntity(actors[i]) instanceof Soldier s)||s.comrade()!=i||s.getMainHandItem().isEmpty())return false;
            if(i==2&&phase==3&&!(s.getVehicle() instanceof Horse))return false;
            person(s,i);
        }
        if(!(mc.level.getEntity(captainActor) instanceof Soldier chief)||!(chief.getVehicle() instanceof Horse))return false;
        check(chief.comrade()==-1&&chief.unitClass()==3&&ServiceMarks.rank(chief.serviceMarks())==ServiceMarks.APPOINTED&&
            ServiceMarks.grade(chief.serviceMarks())==2,"captain's marks not visible on client");
        return true;
    }
    private static void press(String name){KeyMapping.click(((KeyMapping)get(ClientEvents.class,name)).getKey());}
    private static void shift(Minecraft mc,boolean down){
        var key=mc.options.keyShift;
        if(key.isDown()!=down)key.setDown(down||mc.options.toggleCrouch().get());
    }
    static void tick(Minecraft mc){
        if(!Survey.scratch.equals(world)){
            world=Survey.scratch;phase=age=ask=clicked=0;failure=null;oldShift=mc.options.keyShift.isDown();shift(mc,false);
        }
        if(++age>360||failure!=null){
            shift(mc,oldShift);trace("COMRADES_END errors=1 phase="+phase+" error="+failure);mc.stop();return;
        }
        try{
            switch(phase){
                case 0->{if(mc.screen instanceof CampaignScreen&&age>10)server(mc,SurveyComrades::seed);}
                case 1,10->{if(ready&&age>8){Net.send("enter",0,0);next();}}
                case 2,11->{if(live(mc)&&age>=15){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;mc.getToasts().clear();
                    boolean injured=phase==11;server(mc,p->inspect(p,true,injured));
                }}
                case 3->{
                    check(ask!=2||mc.screen==null,"asking a soldier opened the ledger");
                    if(!seen(mc))return;
                    var s=mc.level.getEntity(actors[0]);var p=mc.player;
                    double x=s.getX()-p.getX(),z=s.getZ()-p.getZ(),y=p.getEyeY()-s.getY(.74);
                    look(mc,(float)-Math.toDegrees(Math.atan2(x,z)),(float)Math.toDegrees(Math.atan2(y,Math.hypot(x,z))));
                    if(age<33||!(mc.hitResult instanceof EntityHitResult hit)||hit.getEntity()!=s||!p.hasLineOfSight(s))return;
                    if(ask==0){
                        capture("comrades-road");shift(mc,true);ask=1;clicked=age;return;
                    }
                    if(ask==1){
                        if(!p.isShiftKeyDown()||age<clicked+7)return;
                        KeyMapping.click(mc.options.keyUse.getKey());ask=2;clicked=age;return;
                    }
                    if(ask==2){
                        check(age<clicked+65,"no field answer to crouch-use");
                        if(!ClientEvents.heard(s.getId(),roadAnswer)||age<clicked+19)return;
                        Object line=SurveyFaces.read("FieldReply","current");
                        check(line!=null&&SurveyFaces.read(line,"speaker")==s&&
                            (ComradeLook.name(0)+"（"+Campaign.UNITS[1]+"）").equals(SurveyFaces.read(line,"title")),"wrong soldier speaking");
                        var words=new StringBuilder();
                        for(Object row:(List<?>)SurveyFaces.read(line,"rows"))words.append(row);
                        check(roadAnswer.contentEquals(words),"truncated reply");
                        trace("COMRADES_SPOKE id="+s.getId()+" name="+ComradeLook.name(0)+" length="+roadAnswer.length());
                        capture("comrades-answer");shift(mc,false);ask=3;clicked=age;return;
                    }
                    if(p.isShiftKeyDown()||age<clicked+8)return;
                    KeyMapping.click(mc.options.keyUse.getKey());next();
                }
                case 4->{if(mc.screen instanceof CampaignScreen chart&&age>=22){
                    var book=get(get(chart,"court"),"council");
                    check(Integer.valueOf(350).equals(get(book,"selected")),"journal redirect");
                    capture("comrades-roll");server(mc,SurveyComrades::field);
                }}
                case 5->{if(ready&&age>8){Net.send("fight",0,0);next();}}
                case 6->{if(live(mc))server(mc,p->inspect(p,false,false));}
                case 7->{if(seen(mc)){
                    mc.getToasts().clear();mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    look(mc,mc.player.getYRot(),13);
                    press("WALL");next();
                }}
                case 8->{
                    Object ribbon=get(ClientEvents.class,"ribbon");
                    if(ribbon==null||age<16||!live(mc))return;
                    var hud=(Net.Field)get(ribbon,"state");
                    if(!hud.order().equals("盾墙"))return;
                    check(hud.unit().contains("可指挥8人")&&hud.unit().contains("友军2人"),"HUD counts "+hud.unit());
                    capture("comrades-field");server(mc,SurveyComrades::resolve);
                }
                case 9->{if(ready&&mc.screen instanceof CampaignScreen&&age>=10)server(mc,SurveyComrades::settled);}
                case 12->{if(seen(mc)){press("MAP");next();}}
                case 13->{if(mc.screen instanceof CampaignScreen&&age>8)server(mc,SurveyComrades::home);}
                case 14->{if(ready){
                    shift(mc,oldShift);
                    trace("COMRADES_END names=3 mounted=true roll=350 wall=8/10 wounded=1 inventory=true errors=0");
                    next();Survey.complete(mc);
                }}
            }
        }catch(AssertionError|RuntimeException e){failure=e.toString();}
    }
}
