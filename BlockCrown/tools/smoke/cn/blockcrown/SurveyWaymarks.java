package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.client.VisagePaint;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Stories;
import cn.blockcrown.sim.Tales;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.TradeRoutes;
import cn.blockcrown.sim.Visage;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.Survey.*;

/** Fresh, disposable campaign only. Arrange receipts on the map, then let
 * Journey find each of the actors and display entities in actual chunks. */
final class SurveyWaymarks {
    private static final int[] VISITS={24,24,27,32,2,4,4,-1,21,21,21,21,21,21};
    private static final int DAY=(int)get(Campaign.class,"PER_DAY");
    private static final String[] SHOTS={"watch","keys","refuge","tide","mill","dock","escort","boat",
        "stand","table","seat","brief","terms","quiet"};
    private static int stage,age,index,pause=-1;
    private static String world;
    private static ListTag inventory;
    private static volatile boolean ready;
    private static volatile String failure;
    private static volatile int speaker;
    private static volatile String line;
    private static volatile Vec3 focus;
    private static Display.BlockDisplay moving;
    private static double original;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Field field(Object src,String name) throws ReflectiveOperationException{
        Field f=(src instanceof Class<?> k?k:src.getClass()).getDeclaredField(name);
        f.setAccessible(true);return f;
    }
    private static Object get(Object src,String name){
        try{return field(src,name).get(src instanceof Class<?>?null:src);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void set(Object src,String name,Object value){
        try{field(src,name).set(src,value);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Battle session(ServerPlayer p){
        return (Battle)((Map<?,?>)get(CampaignServer.class,"FIELDS")).get(p.getUUID());
    }
    private static void next(){age=0;stage++;}
    private static void server(Minecraft mc,Consumer<ServerPlayer> fn){
        next();ready=false;
        SurveyTowns.drive(mc,p->{
            try{
                check("waymarks".equals(System.getProperty("blockcrown.survey"))&&Survey.scratch!=null&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName()
                        .toString().equals(Survey.scratch),"not the scratch world");
                fn.accept(p);ready=true;
            }catch(AssertionError|RuntimeException e){failure=e.toString();e.printStackTrace();}
        });
    }
    private static void home(ServerPlayer p){
        check(session(p)==null&&p.level()==p.getServer().overworld()&&
            !p.getPersistentData().contains(Battle.BACKUP)&&inventory.equals(p.getInventory().save(new ListTag())),
            "not returned safely");
        for(var e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier)&&!e.getTags().contains(Battle.MOUNT),"orphan "+e.getId());
    }
    private static void chapter(Campaign c,int k,int site,int... answers){
        try{
            Object[] ledger=(Object[])get(c.stories,"ledger");
            var ctor=ledger.getClass().getComponentType().getDeclaredConstructor();
            ctor.setAccessible(true);
            var p=ledger[k]=ctor.newInstance();
            set(p,"completed",answers.length);
            System.arraycopy(answers,0,(int[])get(p,"pick"),0,answers.length);
            var link=c.tales.links[k];
            link.site=site;link.phase=Tales.FRIEND;link.path=Tales.VILLAGE;link.outcome=Tales.PUBLIC;link.trust=16;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void ticket(Campaign c,int id){
        try{
            var tasks=c.stories.tasks;
            var bit=tasks.getClass().getDeclaredMethod("bit",int.class);bit.setAccessible(true);
            int mask=(int)bit.invoke(null,id);
            for(String field:new String[]{"started","finished","successful"})set(tasks,field,(int)get(tasks,field)|mask);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void hearing(Campaign c){
        if(index==8){
            // Replace the teacher ending with a new, uncommitted interpreter.
            // His country of service raises the opening heat without touching
            // the meeting's posture, question pointer or random rolls.
            c.stories=new Stories();c.routes=new TradeRoutes();
            chapter(c,5,32,2,1,1);c.tales.companion=5;c.career.realm=3;
        }
        if(index<=11){
            var page=c.stories.page(c,5);
            int n=index==8?2:0;
            check(page.options().length>n&&page.options()[n].available(),"no translation "+page.guide());
            c.command("story",5,page.options()[n].packet());
            if(index<=10)check(c.stories.tasks.talks()&&c.stories.tasks.topic()==index-8&&
                c.stories.tasks.posture()==10-index,"wrong posture "+c.message);
            else check(!c.stories.tasks.talks()&&c.post()!=null&&c.post().canAsk(),"no initial terms");
        }else if(index==12){
            c.command("letter",c.post().packet(),0);
            check(c.post()!=null&&!c.post().canAsk()&&c.questTo<0,"terms signed without consent");
        }else{
            chapter(c,3,21,1,1,1,2);c.tales.companion=3;
            check(c.stories.silent(3),"no silence");
        }
    }
    private static void seed(ServerPlayer p){
        var c=CampaignData.get(p).state;
        if(index==0){
            check(c.here==0&&c.battles==0&&c.count()==3,"not new campaign");
            inventory=p.getInventory().save(new ListTag());
            c.time=110;c.paused=true;
            chapter(c,2,24,1,1,1,3);
            chapter(c,4,24,1,3);ticket(c,423);
            set(c.stories.tasks,"guardUntil",c.time+3*DAY);
        }
        home(p);speaker=0;line="";moving=null;focus=null;
        int site=VISITS[index];
        if(index==1){
            c.time+=3*DAY;
            chapter(c,4,24,1,3,1,1);ticket(c,441);
        }
        if(index==2){
            c.sites.get(24).faction=5;
            try{
                var tick=c.stories.tasks.getClass().getDeclaredMethod("tick",Campaign.class);
                tick.setAccessible(true);tick.invoke(c.stories.tasks,c);
            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            check(c.tales.where(4)==27,"keys did not move");
        }
        if(index==3){chapter(c,5,32,1,1,1,4);ticket(c,544);}
        if(index==4)set(c.routes,"completed",1);
        if(index==5)set(c.routes,"launchedUntil",c.time+30*DAY);
        if(site>=0){
            var point=Realm.PLACES[site];int x=point.bx(),z=point.bz();
            switch(site){
                case 24->{x+=16;z-=26;}
                case 21->{if(index<=10){x+=3;z-=5;}else{x+=1;z+=4;}}
                case 27,32->{x+=3;z-=6;}
                case 2->z+=11;
                case 4->{
                    if(index==5){
                        var q=Realm.quarters(Terrain.atlas(c.seed),site);
                        x+=q.yardX()-8*Integer.signum(q.yardX());z+=q.yardZ()+2;
                    }
                }
            }
            c.setFoot(x,z,false);
            check(c.here==site,"wrong district "+c.here);
            if(index>=8)hearing(c);
            if(index==6){
                set(c.routes,"launchedUntil",0);
                check(c.routes.start(c,TradeRoutes.SHIP),"no ship");
            }
        }else{
            Object ship=get(c.routes,"ship");int bay=(int)get(ship,"bay");
            double x=bay%Terrain.W,z=bay/Terrain.W;
            set(ship,"x",x);set(ship,"y",z);
            c.setFoot(Terrain.blockX(x),Terrain.blockZ(z),false);
        }
        check(c.stories.valid(c)&&c.routes.valid(c),"invalid fixture");
        Net.sendView(p,c,0);
    }
    private static void inspect(ServerPlayer p){
        var battle=session(p);check(battle!=null&&battle.town,"not on foot");
        var walk=(Journey)get(battle,"walk");
        check(!walk.survey,"distant projection");
        var scene=(Waymarks)get(walk,"waymarks");
        var c=CampaignData.get(p).state;
        Vec3 anchor=(Vec3)get(scene,"anchor");
        if(index<=5)check(anchor!=null,"missing set "+index);
        if(index==0||index==1){
            int n=0;
            for(Soldier s:(Soldier[])get(scene,"guards"))if(s!=null){
                check(s.isAlive()&&s.side()==c.sites.get(24).faction&&s.face()<8,"invalid watch");
                n++;
            }
            check(n==(index==0?8:4),"guard count "+n);
            focus=anchor.add(0,1.6,0);
            trace("WAYMARKS_WATCH n="+n+" post="+anchor+" double="+c.stories.tasks.doubled(c));
        }
        Soldier mate=null;
        for(Object actor:(List<?>)get(walk,"locals"))if(actor instanceof Soldier s){
            check(s.face()!=26,"vanished traveller appeared");
            if(index>=1&&index<=3&&s.face()==(index==3?29:28)){
                check(mate==null,"duplicate named resident");mate=s;
            }
        }
        if(index>=1&&index<=3){
            check(mate!=null&&mate.distanceToSqr(p)<36,"absent or too far "+(mate==null?"":mate.position()));
            check(index==3?get(scene,"steam")==null:get(scene,"steam")!=null,"wrong location for pot");
            int id=index==3?5:4;
            speaker=mate.getId();line=c.stories.recent(c,id);
            check(!line.isBlank()&&c.stories.retained(id),"no recent news");
            String state=Net.SNAPSHOT.toJson(c.stories);
            p.setShiftKeyDown(true);
            try{battle.interact(mate);}finally{p.setShiftKeyDown(false);}
            check(!battle.retiring&&Net.SNAPSHOT.toJson(c.stories).equals(state),"reading changed the chapter");
            focus=mate.position().add(0,1.46,0);
            trace("WAYMARKS_VISIT id="+id+" site="+c.here+" feet="+mate.position()+" words="+line);
        }
        if(index==4||index==5){
            Object row=((List<?>)get(index==4?scene:get(scene,"launch"),index==4?"wheel":"pieces")).get(0);
            moving=(Display.BlockDisplay)get(row,index==4?"piece":"model");
            original=index==4?moving.getYRot():moving.getX();
            focus=anchor.add(0,1.14,0);
        }
        if(index==6||index==7){
            Soldier sailor=(Soldier)get(scene,"escort");
            check(sailor!=null&&sailor.isAlive(),"missing escort");
            var water=(Vec3)get(get(scene,"cutter"),"pos");
            check((water!=null)==(index==7),"dry or invisible ship "+water);
            focus=(water==null?sailor.position():water).add(0,1.05,0);
            trace("WAYMARKS_SHIP actual="+c.routes.shipX()+","+c.routes.shipY()+" water="+water+" crew="+sailor.position());
        }
        if(index>=8)conversation(p,c,battle,walk,scene,anchor);
    }
    private static void conversation(ServerPlayer p,Campaign c,Battle battle,Journey walk,Waymarks scene,Vec3 anchor){
        Soldier actor,target;
        if(index<=10){
            Soldier[] cast=(Soldier[])get(scene,"envoys");
            int heat=c.stories.tasks.posture();
            for(int n=0;n<2;n++){
                Soldier e=cast[n];
                check(e!=null&&e.isAlive()&&e.envoyPosture()==heat&&e.seated()==(heat<2)&&e.face()==(n==1?6:3)&&
                    e.visage()==Visage.preset(n==1?18:27)&&e.side()==c.compact.decrees.effective(n==1?3:1),"envoy kit "+n);
            }
            target=actor=cast[c.stories.tasks.topic()==1?1:0];
            line=c.stories.page(c,5).speech();
            focus=anchor.add(0,1.22,0);
        }else{
            actor=(Soldier)((Map<?,?>)get(walk,"travellers")).get(index==13?3:5);
            check(actor!=null&&actor.isAlive(),"missing interpreter or smith");
            if(index==13){
                target=actor;line=c.stories.recent(c,3);
                check("……".equals(line),"silent smith spoke");
            }else{
                target=null;
                for(Object o:(List<?>)get(walk,"locals"))if(o instanceof Soldier s&&s.occupation()==3){target=s;break;}
                check(target!=null,"missing clerk");line=c.post().speech();
            }
            focus=actor.position().add(0,1.43,0);
        }
        String before=Net.SNAPSHOT.toJson(c.stories)+Net.SNAPSHOT.toJson(c.postTerms);
        speaker=actor.getId();
        p.setShiftKeyDown(true);
        try{battle.interact(target);}finally{p.setShiftKeyDown(false);}
        check(!battle.retiring&&before.equals(Net.SNAPSHOT.toJson(c.stories)+Net.SNAPSHOT.toJson(c.postTerms)),
            "inspection committed a choice");
        if(index==9)check(actor.gesture()==Motion.CRAFT,"no fist on table");
        if(index==13)check(actor.gesture()==Motion.CALM,"animated speech during silence");
        trace("WAYMARKS_HEARD "+SHOTS[index]+" who="+speaker+" seated="+actor.seated()+" words="+line);
    }
    private static void openHearing(ServerPlayer p){
        var battle=session(p);
        var actor=p.serverLevel().getEntity(speaker);
        check(actor instanceof Soldier,"envoy missing before P page");
        battle.interact(actor);
        check(battle.retiring&&battle.returnPage==17,"envoy sent to wrong page");
    }
    private static void motion(ServerPlayer p){
        double current=index==4?moving.getYRot():moving.getX();
        check(moving.isAlive()&&Math.abs(current-original)>.006,"motion frozen "+index);
        trace("WAYMARKS_MOTION "+SHOTS[index]+" before="+original+" after="+current);
        moving=null;
    }
    // Probe the actual client reply after the greeting or table gesture
    // has finished. A still image early in the gesture cannot catch this.
    private static boolean lateVoice(Minecraft mc){
        if(index<8||index>10&&index!=13)return true;
        if(mc.level==null||mc.player==null||!(mc.level.getEntity(speaker) instanceof Soldier actor))return false;
        check(ClientEvents.heard(speaker,line),"subtitle expired before speech check");
        try{
            var type=Class.forName("cn.blockcrown.client.FieldReply");
            Object reply=get(type,"current");
            int elapsed=mc.player.tickCount-(int)get(reply,"start");
            if(index!=13){
                if(elapsed<Motion.duration(Motion.GREET)+5)return false;
                check(actor.envoyPosture()==10-index&&actor.seated()==(index!=8),"lost envoy posture");
                int syllable=elapsed/3;
                check(syllable<line.length(),"missed second half of envoy speech");
            }
            var method=type.getDeclaredMethod("lip",Soldier.class);
            method.setAccessible(true);
            int pose=(int)method.invoke(null,actor);
            if(index==8||index==9){
                if(elapsed%3==2){
                    check(pose==(index==8?VisagePaint.FIGHT:VisagePaint.CONCERN),"wrong envoy rest "+index+" "+pose);
                    pause=index;
                    return false;
                }
                if(pause!=index)return false;
            }
            if(index!=13&&(elapsed%3==2||!Character.isLetter(line.charAt(elapsed/3))))return false;
            check(index==13?pose==-1:index<10?pose==VisagePaint.SOFT_REPLY:
                    pose==VisagePaint.VOWEL||pose==VisagePaint.SPEAK||pose==VisagePaint.SOFT_REPLY,
                    "reply mouth mismatch at "+elapsed+" pose "+pose);
            trace("WAYMARKS_VOICE "+SHOTS[index]+" elapsed="+elapsed+" seated="+actor.seated()+" pose="+pose);
            return true;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    static void tick(Minecraft mc){
        if(!Survey.scratch.equals(world)){world=Survey.scratch;stage=index=age=0;pause=-1;failure=null;}
        if(++age>420||failure!=null){
            trace("WAYMARKS_END errors=1 place="+index+" phase="+stage+" reason="+failure);mc.stop();return;
        }
        try{
            switch(stage){
                case 0->{if(mc.screen instanceof CampaignScreen&&age>10)server(mc,SurveyWaymarks::seed);}
                case 1->{if(ready&&age>8){Net.send("enter",0,0);next();}}
                case 2->{
                    if(mc.screen!=null||mc.player==null||mc.player.level().dimension()!=Battle.DIM||age<28)return;
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;mc.getToasts().clear();
                    server(mc,SurveyWaymarks::inspect);
                }
                case 3->{
                    if(!ready||mc.player==null||mc.screen!=null)return;
                    Vec3 d=focus.subtract(mc.player.getEyePosition());
                    look(mc,TrailRoad.yaw(d),(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
                    if(age<18||speaker>0&&!ClientEvents.heard(speaker,line))return;
                    capture("waymarks-"+SHOTS[index]);
                    if(moving==null)next();else server(mc,SurveyWaymarks::motion);
                }
                case 4->{if(ready&&age>8&&lateVoice(mc)){
                    if(index>=8&&index<=10)server(mc,SurveyWaymarks::openHearing);
                    else{KeyMapping.click(((KeyMapping)get(ClientEvents.class,"MAP")).getKey());next();}
                }}
                case 5->{
                    if(mc.screen instanceof CampaignScreen&&age>10){
                        if(++index<VISITS.length){stage=0;age=0;}else server(mc,SurveyWaymarks::home);
                    }
                }
                case 6->{if(ready){
                    trace("WAYMARKS_END visits="+index+" inventory=true cleanup=true errors=0");
                    next();Survey.complete(mc);
                }}
            }
        }catch(AssertionError|RuntimeException e){failure=e.toString();e.printStackTrace();}
    }
}
