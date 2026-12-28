package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.client.VisagePaint;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Courtesy;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Roadfolk;
import cn.blockcrown.sim.Tales;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;

/** Isolated developer world. Reuse the complete trade / patrol / real gunnery
 * run, then visit the port on both sides of the optional memory upgrade.
 * The only staged person is the companion before departure. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyShore {
    private static final String[] PICTURES={"legacy","return","again"};
    private static String world,known;
    private static int phase,age,scene,ticks,actor,aimed,stepAside,previous,started,frames,poses,shots;
    private static int gold,trust,clock,visits;
    private static long rng;
    private static boolean spoke,paused;
    private static volatile boolean pending,verified;
    private static volatile Throwable fault;
    private static volatile Courtesy.Reply expected;
    private static CompoundTag fresh,old;
    private static JsonObject offshore;
    private static Vec3 home;
    private static ListTag bag;
    private static int slot,fov;
    private static CameraType view;
    private static boolean hidden;
    private static ArmorStand camera;
    private static Method lip,pose;

    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void step(int n){phase=n;age=0;}
    private static JsonObject root(CompoundTag tag){
        return JsonParser.parseString(new String(tag.getByteArray("state"),StandardCharsets.UTF_8)).getAsJsonObject();
    }
    private static JsonObject calls(JsonObject root){return root.getAsJsonObject("naval").getAsJsonObject("calls");}
    private static JsonObject calls(Campaign c){return Net.JSON.toJsonTree(c.naval.calls).getAsJsonObject();}
    private static int number(JsonObject data,String field){return data.get(field).getAsInt();}
    private static Campaign copy(CompoundTag tag){
        var c=CampaignData.load(tag.copy()).state;
        check(c.seed==143748&&c.naval.valid(c)&&c.tales.validSeats(c)&&c.tales.with(0)&&c.mission.valid(c),"bad copy");
        return c;
    }
    private static void isolated(ServerPlayer p){
        check("shore".equals(System.getProperty("blockcrown.survey"))&&world.equals(scratch)&&world.startsWith("Survey")&&
            p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
            p.getServer().overworld().getSeed()==143748&&p.getServer().isSingleplayerOwner(p.getGameProfile()),"not the isolated world");
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> work){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{isolated(p);work.accept(p);}
            catch(Throwable problem){fault=problem;}finally{pending=false;}
        });
    }
    static void embark(ServerPlayer p,Campaign c){
        isolated(p);
        check(c.tales.seats()==0&&!calls(c).has("memory")&&c.naval.trips()==0,"not a new campaign");
        home=p.position();bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
        c.tales.companion=0;c.tales.links[0].phase=Tales.FRIEND;c.tales.links[0].trust=3;
        check(c.tales.validSeats(c),"crew fixture");
        trace("SHORE_START seed="+c.seed+" site="+c.here+" staged="+Roadfolk.ALL[0].name()+" crew="+c.count());
    }
    static void offshore(ServerPlayer p,CompoundTag tag){
        isolated(p);
        var c=copy(tag);var a=calls(c);var m=a.getAsJsonObject("memory");
        check(c.naval.sailing()&&c.here<0&&c.naval.trips()==2&&c.naval.victories()==1&&c.naval.defeats()==0&&
            number(a,"landed")==-1&&(number(a,"attendees")&1)!=0&&number(m,"port")==-1&&number(m,"from")==35&&
            number(m,"to")==30&&number(m,"trip")==2&&number(m,"prior")==0&&number(m,"outcome")==FieldMission.SUCCESS&&
            (number(m,"aboard")&1)!=0&&m.getAsJsonArray("battles").get(0).getAsInt()==1&&m.get("verified").getAsBoolean()&&
            !m.get("joined").getAsBoolean()&&!m.get("sunk").getAsBoolean()&&number(m,"gained")==0&&number(m,"cargo")==-1,
            "missing field evidence "+m);
        check(c.naval.calls.greeting(c,0,-1)==null&&calls(c).equals(a),"consumed at sea");
        offshore=m.deepCopy();
        trace("SHORE_AT_SEA "+m);
    }
    static void arrived(ServerPlayer p,CompoundTag tag){
        isolated(p);
        var c=copy(tag);var actual=calls(c);var m=actual.getAsJsonObject("memory");
        offshore.addProperty("port",30);
        check(c.here==30&&c.naval.moored()==30&&c.paused&&!c.naval.sailing()&&m.equals(offshore)&&
            number(actual,"landed")==c.time&&(number(actual,"attendees")&1)!=0,"missing evidence at landfall "+m);
        gold=c.gold;trust=c.tales.links[0].trust;clock=c.time;rng=c.random;
        var answer=c.naval.calls.greeting(c,0,-1);
        check(answer!=null&&answer.motion()==Motion.GREET&&c.naval.calls.greeting(c,0,-1)==null,"no unique reply");
        known=answer.words();fresh=tag.copy();
        old=tag.copy();var data=root(old);
        check(calls(data).remove("memory")!=null,"no optional data to remove");
        old.putByteArray("state",data.toString().getBytes(StandardCharsets.UTF_8));
        var legacy=copy(old);
        unchanged(legacy);
        check(legacy.naval.calls.greeting(legacy,0,-1)==null&&
            !Courtesy.answer(legacy,Courtesy.SALUTE,6,0,true).words().equals(known),"legacy reused the battle");
        trace("SHORE_LAND port="+c.here+" tick="+clock+" gold="+gold+" trust="+trust+" legacy=memory-only-omission");
    }
    private static void unchanged(Campaign c){
        check(c.gold==gold&&c.tales.links[0].trust==trust&&c.random==rng&&c.time==clock&&c.naval.victories()==1&&
            c.naval.defeats()==0&&c.naval.trips()==2&&c.naval.moored()==30&&c.naval.calls.passed()==1&&
            !c.naval.sailing()&&!c.mission.active()&&c.tales.with(0)&&c.encounter<0,"altered result");
    }
    static void land(){
        check(old!=null&&fresh!=null,"no landfall snapshot");step(0);
    }
    private static void restore(ServerPlayer p){
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"unsafe swap");
        var data=CampaignData.load((scene==0?old:fresh).copy());
        unchanged(data.state);
        p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
        check(data==CampaignData.get(p),"reload lost");
        data.setDirty();Net.sendView(p,data.state,0);
    }
    private static void clean(ServerPlayer p){
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.position().distanceTo(home)<.3&&bag.equals(p.getInventory().save(new ListTag()))&&slot==p.getInventory().selected,
            "player not restored");
        var data=CampaignData.get(p);
        var tag=data.save(new CompoundTag());var recovered=copy(tag);
        unchanged(recovered);
        var a=calls(recovered);
        check(a.has("memory")==(scene!=0)&&((number(a,"attendees")&1)!=0)==(scene==0)&&
            recovered.naval.calls.greeting(recovered,0,-1)==null,"reply replayed after save");
        if(scene>0)check(a.getAsJsonObject("memory").equals(offshore),"memory changed on greeting");
        if(scene==1)fresh=tag;
        for(var e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"orphan field actor");
        visits++;
        trace("SHORE_RETURN scene="+PICTURES[scene]+" saved=true cleared=true pending="+number(a,"attendees"));
    }

    private static Soldier friend(Minecraft mc){
        var list=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(32),
            s->s.isAlive()&&s.face()==24&&s.occupation()==6);
        check(list.size()<=1,"duplicate traveller");return list.isEmpty()?null:list.get(0);
    }
    private static void stop(Minecraft mc){
        mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
    }
    private static void lineUp(Minecraft mc,Soldier s){
        var p=mc.player;var v=s.getEyePosition().add(0,-.17,0).subtract(p.getEyePosition());
        look(mc,(float)Math.toDegrees(Math.atan2(-v.x,v.z)),(float)-Math.toDegrees(Math.atan2(v.y,v.horizontalDistance())));
        stop(mc);
        if(age<20)return;
        if(stepAside>0){stepAside--;mc.options.keyLeft.setDown(true);return;}
        double gap=s.distanceTo(p);
        var hit=Journey.greetingHit(mc.level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(8)),
            p.getEyePosition(),p.getLookAngle());
        if(gap>3.2||gap<2||hit==null||hit.actor()!=s||!s.hasLineOfSight(p)){
            aimed=0;
            if(gap>3.2)mc.options.keyUp.setDown(true);
            else if(gap<2)mc.options.keyDown.setDown(true);
            else stepAside=5;
            return;
        }
        if(++aimed<8)return;
        actor=s.getId();previous=s.motionStart;verified=false;aimed=0;
        server(mc,q->{
            var got=Journey.greetingHit(q.serverLevel().getEntitiesOfClass(Soldier.class,q.getBoundingBox().inflate(8)),
                q.getEyePosition(),q.getLookAngle());
            if(got==null||got.actor().getId()!=actor||!got.actor().hasLineOfSight(q)||!q.hasLineOfSight(got.actor()))return;
            var c=CampaignData.get(q).state;
            var branch=Net.JSON.fromJson(Net.JSON.toJson(c),Campaign.class);
            var words=branch.naval.calls.greeting(branch,0,-1);
            check((words!=null)==(scene==1),"wrong branch before salute");
            expected=words==null?Courtesy.answer(branch,Courtesy.SALUTE,6,0,true):words;
            check(expected!=null&&expected.words().equals(known)==(scene==1),"mixed memories");
            verified=true;
        });
        step(3);
    }
    private static void portrait(Minecraft mc,Soldier s){
        Vec3 forward=mc.player.position().subtract(s.position()).multiply(1,0,1);
        double d=Math.min(2.45,forward.length()-.42);
        check(d>1,"camera too close "+d);
        var eye=s.position().add(forward.normalize().scale(d)).add(0,1.58,0);
        check(mc.level.noCollision(new AABB(eye,eye).inflate(.12))&&mc.level.clip(new ClipContext(eye,s.getEyePosition(),
            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player)).getType()==HitResult.Type.MISS,"camera blocked");
        var dir=s.position().add(0,1.36,0).subtract(eye);
        camera=new ArmorStand(mc.level,eye.x,eye.y,eye.z);
        camera.setPos(eye.x,eye.y-camera.getEyeHeight(),eye.z);
        camera.setYRot(camera.yRotO=(float)Math.toDegrees(Math.atan2(-dir.x,dir.z)));
        camera.yHeadRot=camera.yHeadRotO=camera.getYRot();
        camera.setXRot(camera.xRotO=(float)-Math.toDegrees(Math.atan2(dir.y,dir.horizontalDistance())));
        camera.xo=camera.getX();camera.yo=camera.getY();camera.zo=camera.getZ();
        mc.options.fov().set((int)Math.round(Math.toDegrees(2*Math.atan(.96/d))));
        mc.setCameraEntity(camera);
    }
    private static void release(Minecraft mc){
        stop(mc);
        if(camera!=null&&mc.player!=null)mc.setCameraEntity(mc.player);
        camera=null;
        mc.options.fov().set(fov);mc.options.setCameraType(view);mc.options.hideGui=hidden;
    }
    @SubscribeEvent public static void painted(TickEvent.RenderTickEvent e){
        if(e.phase!=TickEvent.Phase.END||phase!=4||camera==null||fault!=null)return;
        try{
            var mc=Minecraft.getInstance();
            if(!live(mc)||mc.getOverlay()!=null||mc.getCameraEntity()!=camera||
                !(mc.level.getEntity(actor) instanceof Soldier s)||!ClientEvents.heard(actor,expected.words()))return;
            var caption=SurveyFaces.read("FieldReply","current");
            check(SurveyFaces.read(caption,"speaker")==s&&((String)SurveyFaces.read(caption,"name")).contains(Roadfolk.ALL[0].name()),
                "wrong actor in caption");
            if(((java.util.List<?>)SurveyFaces.read(caption,"rows")).isEmpty())return;
            int face=(int)pose.invoke(null,s,-1-s.face(),true),mouth=(int)lip.invoke(null,s);
            if(mouth<0||face!=mouth)return;
            long key=VisagePaint.cacheKey(-1-s.face(),face);
            var slot=((Map<?,?>)SurveyFaces.read("VisageLook","CACHE")).get(key);
            if(slot==null||!SurveyFaces.read(slot,"frame").equals(SurveyFaces.read("VisageLook","frame")))return;
            frames++;poses|=1<<face;
            int elapsed=mc.player.tickCount-started;
            if(elapsed<7)return;
            if(!spoke&&(face==VisagePaint.SPEAK||face==VisagePaint.VOWEL||face==VisagePaint.SOFT_REPLY)){
                capture("shore-"+PICTURES[scene]);spoke=true;shots++;
            }else if(spoke&&!paused&&(face==VisagePaint.REST||face==VisagePaint.CONCERN)){
                paused=true;
                if(scene==1){capture("shore-pause");shots++;}
            }
        }catch(Throwable err){fault=err;}
    }
    private static void visit(Minecraft mc){
        if(fault!=null)throw new AssertionError(fault);
        check(++age<480&&++ticks<2600,"timeout "+phase+" actor="+actor+" frames="+frames+" mask="+poses);
        if(pending||mc.getOverlay()!=null)return;
        if(mc.screen instanceof ChatScreen||mc.screen instanceof PauseScreen){mc.setScreen(null);return;}
        switch(phase){
            case 0->{
                server(mc,SurveyShore::restore);step(1);
            }
            case 1->{
                if(age<8||!(mc.screen instanceof CampaignScreen map))return;
                var c=(Campaign)SurveyFaces.read(map,"c");
                if(c==null||c.here!=30||calls(c).has("memory")!=(scene!=0))return;
                unchanged(c);
                aimed=stepAside=frames=poses=0;spoke=paused=false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                Net.send("enter",0,0);step(2);
            }
            case 2->{
                if(!live(mc))return;
                var s=friend(mc);if(s!=null)lineUp(mc,s);
            }
            case 3->{
                if(!verified){step(2);return;}
                Net.send("greet",Courtesy.SALUTE,0);step(4);
            }
            case 4->{
                if(!live(mc))return;
                var s=friend(mc);
                if(s==null||s.getId()!=actor)return;
                if(camera==null){
                    if(!ClientEvents.heard(actor,expected.words())||s.gesture()!=expected.motion()||s.motionStart==previous)return;
                    check(!s.getName().getString().contains(expected.words())&&s.face()==24&&s.visage()==0,"identity drift");
                    portrait(mc,s);started=mc.player.tickCount;
                    trace("SHORE_VOICE scene="+PICTURES[scene]+" id="+actor+" motion="+s.gesture()+" caption="+expected.words());
                    return;
                }
                if(spoke&&paused&&frames>=4&&mc.player.tickCount-started>=19){
                    trace("SHORE_LIPS scene="+PICTURES[scene]+" poses="+poses+" frames="+frames);
                    release(mc);step(5);
                }else check(ClientEvents.heard(actor,expected.words()),"subtitle expired before mouth was rendered "+poses);
            }
            case 5->{if(age>=4){Net.send("open",0,0);step(6);}}
            case 6->{
                if(live(mc)){if(age%30==0)Net.send("open",0,0);return;}
                if(age<6||!(mc.screen instanceof CampaignScreen))return;
                server(mc,SurveyShore::clean);step(7);
            }
            case 7->{
                if(++scene<PICTURES.length){step(0);return;}
                check(visits==3&&shots==4,"incomplete visits");
                release(mc);old=fresh=null;offshore=null;expected=null;bag=null;
                trace("SHORE_OK visits="+visits+" photos="+shots+" legacy=true returned=true repeat=false gold="+gold+" errors=0");
                Survey.complete(mc);
            }
        }
    }
    static void tick(Minecraft mc){
        try{
            if(!scratch.equals(world)){
                world=scratch;pending=false;fault=null;scene=ticks=shots=visits=0;camera=null;step(-1);
                fov=mc.options.fov().get();view=mc.options.getCameraType();hidden=mc.options.hideGui;
                lip=Class.forName("cn.blockcrown.client.FieldReply").getDeclaredMethod("lip",Soldier.class);
                pose=Class.forName("cn.blockcrown.client.VisageLook").getDeclaredMethod("pose",LivingEntity.class,int.class,boolean.class);
                lip.setAccessible(true);pose.setAccessible(true);
            }
            if(phase<0){SurveyToll.tick(mc);return;}
            visit(mc);
        }catch(Throwable ex){
            release(mc);trace("SHORE_ERROR phase="+phase+" age="+age+" scene="+scene+" "+ex);ex.printStackTrace();mc.stop();
        }
    }
}
