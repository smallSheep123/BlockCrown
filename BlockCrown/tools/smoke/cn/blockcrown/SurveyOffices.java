package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.client.VisagePaint;
import cn.blockcrown.sim.Audience;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Civic;
import cn.blockcrown.sim.Courtesy;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Stories;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyFaces.read;

/** The same use key has six different destinations. Set up a quiet road and
 * position the observer, then let normal targeting, packets and book buttons
 * do all the work, including buying provisions and accepting a dispatch. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyOffices {
    private enum Stop {
        TRADE(2,-1), QUEST(3,-1), SERVICE(5,-1), REPORT(0,1), GENERAL(5,1), RULER(5,0);
        final int job,hero;
        Stop(int job,int hero){this.job=job;this.hero=hero;}
        boolean leader(){return this==GENERAL||this==RULER;}
        String photo(){return "offices-"+name().toLowerCase(java.util.Locale.ROOT);}
    }
    private record Contact(int actor,String report,String greeting) {}
    private static final int X=Realm.PLACES[0].bx(),Z=Realm.PLACES[0].bz()-170;
    private static final int[][] VIEWS={{0,2},{1,2},{-1,2},{2,0},{-2,0},{0,-2},{-1,-2},{1,-2}};
    private static volatile String failure;
    private static volatile boolean busy,checked;
    private static volatile Contact contact;
    private static String stories,tales,bonds;
    private static ListTag inventory;
    private static int gold,bread,stock,cash,price;
    private static Stop stop=Stop.TRADE;
    private static int phase,age,attempt,framed,onTarget,salute,reply,uses,drawn,priorMotion;
    private static String awaiting;
    private static boolean reported,turned;
    private static int reports;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void go(int n){phase=n;age=drawn=0;}
    private static void server(Minecraft mc,Consumer<ServerPlayer> task){
        busy=true;
        SurveyTowns.drive(mc,p->{
            try{
                check("offices".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch),
                    "not the offices scratch world");
                task.accept(p);
            }catch(AssertionError|RuntimeException error){failure=error.toString();}
            finally{busy=false;}
        });
    }
    private static String json(Object data){return Net.SNAPSHOT.toJson(data);}
    private static void unchanged(Campaign c){
        check(stories.equals(json(c.stories))&&tales.equals(json(c.tales))&&bonds.equals(json(c.audience)),
            "personal history changed at "+stop);
        check(c.encounter<0&&c.battles==0&&c.career.attached<0,"unexpected encounter or enlistment");
    }
    private static String role(Campaign c,int id){
        return Stories.role(c,Stories.key(true,id));
    }
    private static void seed(ServerPlayer p){
        check(p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"already travelling");
        var c=CampaignData.get(p).state;
        check(c.seed==143748L&&c.here==0&&c.battles==0&&c.questTo<0&&c.stories!=null,"unexpected campaign");
        inventory=p.getInventory().save(new ListTag());
        c.paused=true;c.time=106;
        var village=c.sites.get(0);
        gold=c.gold;bread=c.cargo[0];stock=village.stock[0];cash=village.cash;price=village.buy(0);
        check(stock>0&&gold>=price&&c.load()<c.capacity(),"no bread for sale");
        stories=json(c.stories);tales=json(c.tales);bonds=json(c.audience);
        check(Dominion.LORDS.length==16,"unexpected roster");
        for(int id=0;id<16;id++){
            boolean ruler=switch(id){case 0,3,4,6,8,10,13,14->true;default->false;};
            check(role(c,id).equals(ruler?"国主":"主将"),"role of "+id+" is "+role(c,id));
        }
        unchanged(c);
        var r=new Journey.Report(8,2,false,"A");
        check(new Journey.Report(8,3,false,"A").echoes(r)&&!new Journey.Report(8,4,false,"A").echoes(r)&&
                !new Journey.Report(7,2,false,"A").echoes(r)&&!new Journey.Report(8,2,true,"A").echoes(r)&&
                !new Journey.Report(8,2,false,"B").echoes(r),"report suppressed another actor, time or choice");
        Net.sendView(p,c,0);
        trace("OFFICES_READY roles=16 bread="+stock+" price="+price);
        checked=true;
    }
    private static void road(ServerPlayer p,Campaign c){
        // Keep the two original companies. No extra captains or stand-ins.
        c.setFoot(X,Z+1,false);
        for(int id=0;id<2;id++){
            var party=Dominion.lord(c,id);
            check(party.count>=4&&!c.domain.enemy(c,party),"missing neutral army "+id);
            party.x=Terrain.gridX(X);party.y=Terrain.gridY(Z+(id==1?8:25));
            party.path.clear();party.camp=-1;party.destination=-1;
            party.readyAt=party.rethink=c.time+500;
        }
        check(c.here<0,"road location");
        Net.sendView(p,c,0);
    }
    private static Journey walk(ServerPlayer p){
        try{
            var field=CampaignServer.class.getDeclaredField("FIELDS");
            field.setAccessible(true);
            Battle session=(Battle)((Map<?,?>)field.get(null)).get(p.getUUID());
            check(p.level().dimension()==Battle.DIM&&session!=null&&session.town&&!session.retiring&&session.returnPage==0,
                "unexpected return from 3D");
            var journey=(Journey)read(session,"walk");
            check(!journey.survey,"remote inspection instead of walking");
            return journey;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Soldier actor(Journey walk,Campaign c,Stop at){
        if(at.hero<0){
            var trades=(Map<?,?>)read(walk,"trades");
            for(var member:(List<?>)read(walk,"locals"))
                if(member instanceof Soldier s&&Integer.valueOf(at.job).equals(trades.get(s.getUUID())))return s;
            return null;
        }
        var party=Dominion.lord(c,at.hero);
        var group=((Map<?,?>)read(walk,"bands")).get(c.parties.indexOf(party));
        if(group==null)return null;
        var men=(List<?>)read(group,"men");
        if(men.size()<2)return null;
        Soldier officer=(Soldier)men.get(0);
        check(officer.captain()&&officer.face()==8+at.hero&&officer.occupation()==5,"wrong officer");
        if(!(officer.getVehicle() instanceof Horse))return null;
        return at.leader()?officer:(Soldier)men.get(1);
    }
    private static void frame(ServerPlayer p,Stop at,int trial){
        var c=CampaignData.get(p).state;
        unchanged(c);
        var s=actor(walk(p),c,at);
        if(s==null||!s.isAlive())return;
        check(s.occupation()==at.job&&(at.leader()||s.face()<8)&&(at!=Stop.REPORT||!s.captain()),"wrong job or identity");
        var ground=new FieldGround(p.serverLevel(),c.seed);
        for(int i=0;i<VIEWS.length;i++){
            int[] v=VIEWS[(trial+i+(at.leader()?3:0))%VIEWS.length];
            var spot=ground.exact(s.getBlockX()+v[0],s.getBlockZ()+(at.hero<0?-v[1]:v[1]),true);
            if(spot==null||Math.abs(spot.y-s.getY())>(at.leader()?1.85:.6))continue;
            if(!p.serverLevel().noCollision(p,p.getBoundingBox().move(spot.subtract(p.position()))))continue;
            p.teleportTo(p.serverLevel(),spot.x,spot.y,spot.z,at.hero<0?0:180,0);
            p.setDeltaMovement(Vec3.ZERO);
            var party=at.hero<0?null:Dominion.lord(c,at.hero);
            String greeting=at.leader()?c.audience.fieldGreeting(c,at.hero):"";
            if(at.leader())check(!greeting.isBlank(),"missing roadside reply from "+at.hero);
            if(at==Stop.GENERAL)check(greeting.equals(Audience.recollection(at.hero))&&
                    Soldier.speechMotion(greeting)==Motion.COMFORT,"officer's account lost its tone");
            trace("OFFICES_FRAME stop="+at+" actor="+s.getId()+" face="+s.face()+" mounted="+s.isPassenger()+" at="+spot);
            contact=new Contact(s.getId(),at==Stop.REPORT?Civic.roadReport(c,party):"",greeting);
            return;
        }
        throw new AssertionError("no clear viewpoint at "+at);
    }
    private static int voice(Soldier actor){
        try{
            var lip=Class.forName("cn.blockcrown.client.FieldReply").getDeclaredMethod("lip",Soldier.class);
            lip.setAccessible(true);
            return (int)lip.invoke(null,actor);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    @SubscribeEvent public static void message(ClientChatReceivedEvent.System event){
        // Only the expected road report matters. Ignore player chat entirely.
        if(awaiting!=null&&event.getMessage().getString().equals(awaiting)){reported=true;reports++;}
    }
    private static void approach(Minecraft mc){
        if(!live(mc)||mc.getOverlay()!=null||busy||age<11)return;
        var target=contact;
        if(target==null){
            var at=stop;int trial=attempt;
            server(mc,p->frame(p,at,trial));return;
        }
        if(++framed>43&&salute==0){
            check(++attempt<VIEWS.length,"obstructed target "+target.actor+" hit="+mc.hitResult);
            contact=null;framed=onTarget=0;return;
        }
        if(!(mc.level.getEntity(target.actor) instanceof Soldier s))return;
        var p=mc.player;
        double dx=s.getX()-p.getX(),dz=s.getZ()-p.getZ(),dy=p.getEyeY()-s.getY(stop.leader()?.80:.69);
        look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz)),(float)Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
        boolean pointing=mc.hitResult instanceof EntityHitResult hit&&hit.getEntity()==s&&p.hasLineOfSight(s);
        if(!pointing){onTarget=0;return;}
        if(++onTarget<6||framed<18)return;
        check(s.occupation()==stop.job&&(!stop.leader()?s.face()<8:s.face()==8+stop.hero&&s.captain()&&s.isPassenger()),
            "client actor mismatch");
        if(stop.leader()){
            if(salute==0){
                priorMotion=s.motionStart;
                Net.send("greet",Courtesy.SALUTE,0);salute=age;return;
            }
            boolean spoken=target.greeting!=null&&!target.greeting.isBlank();
            if(reply==0){
                check(age-salute<75,"no greeting from officer "+target.actor);
                if(s.motionStart!=priorMotion&&s.gesture()==(spoken?Soldier.speechMotion(target.greeting):Motion.GREET)&&(!spoken||ClientEvents.heard(target.actor,target.greeting))){
                    reply=age;
                    trace("OFFICES_SALUTE actor="+target.actor+" spoken="+spoken+" elapsed="+(age-salute));
                }
                return;
            }
            if(age-reply<10)return;
            check(!spoken||ClientEvents.heard(target.actor,target.greeting),"officer reply expired");
            // The company is at rest. Allow entity interpolation, then
            // sample after at least two four-tick field refreshes.
            float yaw=(float)-Math.toDegrees(Math.atan2(-dx,-dz));
            float turn=Math.abs(net.minecraft.util.Mth.wrapDegrees(s.getYHeadRot()-yaw));
            if(turned&&age-reply<36)return;
            if(turn>12&&age-reply<20)return;
            check(turn<=12,"officer turned away during reply "+turn);
            check(s.getVehicle() instanceof net.minecraft.world.entity.animal.horse.Horse,"speaker dismounted");
            var mount=(net.minecraft.world.entity.animal.horse.Horse)s.getVehicle();
            int mouth=voice(s);
            check(mouth>=0&&!s.voicedGesture(),"lost direct reply channel");
            if(stop==Stop.GENERAL)check(mouth==VisagePaint.SOFT_REPLY||mouth==VisagePaint.CONCERN,
                    "mismatched expression for the bereaved families");
            trace("OFFICES_TURN stop="+stop+" yaw="+yaw+" error="+turn+" ticks="+(age-reply)+
                    " rider(yaw/body/head)="+s.getYRot()+"/"+s.yBodyRot+"/"+s.getYHeadRot()+
                    " horse(yaw/body/head)="+mount.getYRot()+"/"+mount.yBodyRot+"/"+mount.getYHeadRot()+
                    " gesture="+s.gesture()+" mouth="+mouth+" pitch="+s.getXRot()+" noAi="+mount.isNoAi()+" gravityOff="+mount.isNoGravity());
            {
                // A speaker is already audible at the first sample.
                float body=Math.abs(net.minecraft.util.Mth.wrapDegrees(mount.yBodyRot-yaw));
                float rider=Math.abs(net.minecraft.util.Mth.wrapDegrees(s.yBodyRot-yaw));
                check(body>=53&&body<=71&&Math.abs(body-rider)<=4,"rider obscured at t"+(age-reply)+": "+body+"/"+rider);
                check(s.getXRot()>=10&&s.getXRot()<=28,"no eye contact on horseback "+s.getXRot());
            }
            if(!turned){turned=true;capture(stop.photo()+"-street");return;}
        }
        var key=mc.options.keyUse;
        check(!key.isUnbound()&&!p.isShiftKeyDown(),"use unavailable or crouching");
        if(stop==Stop.REPORT){awaiting=target.report;reported=false;reports=0;}
        else capture(stop.photo()+(stop.leader()?"-reply":"-street"));
        trace("OFFICES_USE stop="+stop+" key="+key.saveString()+" actor="+target.actor+" reach="+p.distanceTo(s));
        KeyMapping.click(key.getKey());uses++;go(3);
    }
    private static Campaign page(CampaignScreen chart){
        String name=stop.leader()?"PEOPLE":stop.name();
        check(read(chart,"tab").equals(read("CampaignScreen",name)),"wrong page "+read(chart,"tab")+" for "+stop);
        var c=(Campaign)read(chart,"c");
        unchanged(c);
        if(stop.leader()){
            var book=read(chart,"people");
            check((boolean)read(book,"nobles")&&!(boolean)read(book,"index")&&(int)read(book,"id")==stop.hero,
                "wrong page of the roster");
            check(role(c,stop.hero).equals(stop==Stop.RULER?"国主":"主将"),"wrong office on client");
            trace("OFFICES_BOOK hero="+stop.hero+" role="+role(c,stop.hero));
        }
        return c;
    }
    private static void click(CampaignScreen chart){
        // Use the same measured panel as market() and quests(), including at
        // narrow GUI scales. Both operations must travel through real buttons.
        var box=read(chart,"panel");
        int x=(int)read(box,"x"),y=(int)read(box,"y"),w=(int)read(box,"w"),h=(int)read(box,"h");
        int px=stop==Stop.TRADE?x+w-77:x+w/2;
        int py=stop==Stop.TRADE?y+36+Math.min(33,(h-54)/Campaign.GOODS.length)/2:y+32+2*Math.min(20,(h-41)/8);
        check(chart.mouseClicked(px,py,0),"button not clickable at "+px+","+py);
        chart.mouseReleased(px,py,0);
    }
    private static boolean receipt(Campaign c){
        var v=c.sites.get(0);
        return c.cargo[0]==bread+1&&c.gold==gold-price&&v.stock[0]==stock-1&&v.cash==cash+price&&
            (stop==Stop.TRADE?c.questTo<0:c.questTo>0&&c.deadline>c.time&&c.questReward>0);
    }
    private static void verify(ServerPlayer p){
        var c=CampaignData.get(p).state;
        unchanged(c);
        check(receipt(c),"missing purchase or dispatch");
        if(stop==Stop.REPORT){
            check(actor(walk(p),c,stop).getId()==contact.actor,"changed company during report");
        }else{
            check(p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP)&&
                inventory.equals(p.getInventory().save(new ListTag())),"field kit not restored");
            if(stop==Stop.SERVICE)road(p,c);
        }
        trace("OFFICES_OK "+stop+" bread="+c.cargo[0]+" quest="+c.questTo+" unchanged=true");
        checked=true;
    }
    private static void enter(Minecraft mc,boolean sameWalk){
        contact=null;turned=false;framed=onTarget=attempt=salute=reply=0;
        mc.getToasts().clear();
        if(!sameWalk)Net.send("enter",0,0);
        go(2);
    }
    static void tick(Minecraft mc){
        if(++age>440||failure!=null){
            awaiting=null;
            trace("OFFICES_END errors=1 phase="+phase+" stop="+stop+" fail="+failure+" actor="+contact+
                " uses="+uses+" report="+reported+" aim="+onTarget+" salute="+salute+" reply="+reply);
            mc.stop();return;
        }
        try{
            switch(phase){
                case 0->{if(age>8&&mc.screen instanceof CampaignScreen){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    server(mc,SurveyOffices::seed);go(1);
                }}
                case 1->{if(checked&&!busy&&age>6)enter(mc,false);}
                case 2->approach(mc);
                case 3->{
                    if(stop==Stop.REPORT){
                        check(live(mc),"ordinary soldier opened a screen");
                        if(age<25||!reported)return;
                        check(reports==1,"one use produced "+reports+" reports");
                    trace("OFFICES_REPORT count="+reports);
                    awaiting=null;capture(stop.photo());go(5);return;
                    }
                    // Wait for the new panel to draw after the dimension swap.
                    if(!(mc.screen instanceof CampaignScreen chart)||mc.getOverlay()!=null||++drawn<12)return;
                    page(chart);
                    if(stop==Stop.TRADE||stop==Stop.QUEST){click(chart);go(4);}
                    else{capture(stop.photo()+"-page");go(5);}
                }
                case 4->{if(age>10&&mc.screen instanceof CampaignScreen chart&&receipt(page(chart))){
                    capture(stop.photo()+"-page");go(5);
                }}
                case 5->{checked=false;server(mc,SurveyOffices::verify);go(6);}
                case 6->{
                    if(!checked||busy||age<8)return;
                    if(stop==Stop.RULER){
                        check(uses==Stop.values().length,"missing physical use");
                        trace("OFFICES_END errors=0 uses="+uses+" roles=16 report=true stories=unchanged");
                        Survey.complete(mc);return;
                    }
                    boolean same=stop==Stop.REPORT;
                    stop=Stop.values()[stop.ordinal()+1];enter(mc,same);
                }
            }
        }catch(AssertionError|RuntimeException error){failure=error.toString();}
    }
}
