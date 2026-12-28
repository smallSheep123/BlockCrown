package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;

/** Real map transitions and greeting packets. Nobody is spawned or animated by the test. */
final class SurveyGreetings {
    private static final long SEED=143748L;
    private static final Realm.Place VILLAGE=Realm.PLACES[0];
    private static final int FACE=Visage.preset(13);
    private static final Map<Vec3,Badge> workers=new HashMap<>();
    private record Badge(String name,int face,int visage){}
    private record Home(Vec3 pos,ListTag bag,int slot,int time,boolean paused,int[] worn,int code,
                        int companion,int relation,int gold,long random,String message){}
    private static Home home;
    private static String world,expected;
    private static int phase,age,total,scene,target,prior,motion,signal,errors,photos,oldFov,matching;
    private static boolean oldGui,heard,spoken,smiled,negative,back;
    private static CameraType oldCamera;
    private static int oldWidth,oldHeight,oldScale;
    private static boolean small;
    private static void display(Minecraft mc,boolean compact){
        if(compact==small)return;
        small=compact;
        if(compact){
            oldWidth=mc.getWindow().getWidth();oldHeight=mc.getWindow().getHeight();oldScale=mc.options.guiScale().get();
        }
        mc.getWindow().setWidth(compact?640:oldWidth);
        mc.getWindow().setHeight(compact?480:oldHeight);
        mc.options.guiScale().set(compact?2:oldScale);
        mc.resizeDisplay();
    }
    private static ArmorStand camera;
    private static volatile boolean pending;
    private static volatile String failure;
    private static void require(boolean ok,String text){if(!ok)throw new IllegalStateException(text);}
    private static void phase(int n){phase=n;age=0;}
    private static void start(Minecraft mc){
        world=scratch;scene=total=errors=photos=matching=0;workers.clear();home=null;
        back=negative=pending=false;failure=expected=null;camera=null;phase(0);
        oldCamera=mc.options.getCameraType();oldFov=mc.options.fov().get();oldGui=mc.options.hideGui;
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> task){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var root=p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                require("greetings".equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
                    root.getFileName().toString().equals(world)&&p.getServer().overworld().getSeed()==SEED&&
                    p.getServer().isSingleplayerOwner(p.getGameProfile()),"outside disposable world");
                task.accept(p);
            }catch(RuntimeException|AssertionError ex){failure=ex.toString();}
            finally{pending=false;}
        });
    }
    private static void prepare(ServerPlayer p){
        var c=CampaignData.get(p).state;
        require(p.level().dimension()==Level.OVERWORLD&&c.here==0&&c.seed==SEED&&c.encounter<0,"fresh campaign");
        home=new Home(p.position(),p.getInventory().save(new ListTag()),p.getInventory().selected,c.time,c.paused,
            c.gear.worn.clone(),c.gear.visage,c.tales.companion,c.tales.links[0].phase,c.gold,c.random,c.message);
        c.paused=true;c.time=100;
        c.tales.links[0].phase=Tales.FRIEND;c.tales.companion=0;
    }
    private static void original(ServerPlayer p){
        var c=CampaignData.get(p).state;
        require(p.level().dimension()==Level.OVERWORLD&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
            !p.getPersistentData().contains(Battle.BACKUP)&&p.getInventory().selected==home.slot&&
            p.getInventory().save(new ListTag()).equals(home.bag)&&p.position().distanceToSqr(home.pos)<.25&&
            Armoury.visage(p)==0&&c.gear.visage==FACE,"overworld kit/skin");
        require(c.gold==home.gold&&c.random==home.random&&c.here==0&&c.tales.companion==0&&c.tales.active==-1,
                "unexpected campaign mutation");
        trace("GREETINGS_RETURN scene="+scene+" inventory=true skin=0 companion=0 rng=true");
    }
    private static void restore(ServerPlayer p){
        if(home==null)return;
        var data=CampaignData.get(p);var c=data.state;
        c.gear.visage=home.code;c.gear.worn=home.worn;c.time=home.time;c.paused=home.paused;
        c.tales.companion=home.companion;c.tales.links[0].phase=home.relation;c.message=home.message;
        data.setDirty();
    }
    private static boolean clear(Level level,LivingEntity observer,Vec3 eye,Vec3 to){
        return level.clip(new ClipContext(eye,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,observer))
                .getType()==HitResult.Type.MISS;
    }
    private static Vec3 approach(ServerPlayer p,Soldier s,FieldGround ground){
        // Stay on the street side of the workplace, without moving a worker or invoking its AI.
        int inward=s.getBlockX()<VILLAGE.bx()?1:-1;
        for(int step:new int[]{4,3,-4,-3,2,-2})for(int dz:new int[]{0,-1,1,2,-2}){
            var at=ground.exact(s.getBlockX()+inward*step,s.getBlockZ()+dz,true);
            if(at==null||Math.abs(at.y-s.getY())>1.1||!ground.clearance(at))continue;
            double gap=at.subtract(s.position()).horizontalDistance();
            if(gap<2.85||gap>5.4)continue;
            Vec3 eye=at.add(0,p.getEyeHeight(),0);
            if(!clear(p.level(),p,eye,s.getEyePosition()))continue;
            var box=new AABB(eye,s.getEyePosition()).inflate(.45);
            if(!p.level().getEntitiesOfClass(LivingEntity.class,box,a->a!=p&&a!=s).isEmpty())continue;
            return at;
        }
        return null;
    }
    private static void choose(ServerPlayer p){
        var c=CampaignData.get(p).state;
        require(p.level().dimension()==Battle.DIM&&c.here==0&&p.getPersistentData().contains(Battle.BACKUP),"field visit");
        require(Armoury.visage(p)==FACE&&p.getArmorValue()==0,"empty kit lost face");
        for(int i=0;i<4;i++)require(Armoury.get(p,i)==0,"unexpected armour "+i);
        var nearby=p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(48));
        if(scene==0){
            var officer=nearby.stream().filter(s->s.getName().getString().contains("募兵官")).findFirst().orElseThrow();
            signal=Courtesy.CALL;motion=Motion.SIGNAL;target=officer.getId();
            expected=Courtesy.answer(c,signal,LocalTrade.MUSTER,-1,false).words();
            return;
        }
        var companions=nearby.stream().filter(s->s.occupation()==6&&s.face()==24).toList();
        require(companions.size()==1&&companions.get(0).visage()==0&&
            companions.get(0).getName().getString().contains(Roadfolk.ALL[0].name()),"named traveller");
        Soldier choice=null;
        Vec3 spot=null;
        double best=Double.MAX_VALUE;
        var ground=new FieldGround(p.serverLevel(),SEED);
        for(var s:nearby){
            if(s.station==null||s.occupation()!=4||!s.hasCustomName()||s.isCustomNameVisible())continue;
            int worker=-1;
            for(int i=0;i<6;i++)if(s.getName().getString().contains(Civic.name(0,i,false)))worker=i;
            require(worker>=0&&s.visage()==Visage.local(SEED,0,0,worker,false)&&s.visage()!=0,"worker appearance");
            var badge=new Badge(s.getName().getString(),s.face(),s.visage());
            if(scene!=2){workers.put(s.station,badge);continue;}
            if(!workers.containsKey(s.station))continue;
            require(badge.equals(workers.get(s.station)),"worker changed at "+s.station);matching++;
            var at=approach(p,s,ground);
            if(at==null||s.isUsingItem())continue;
            double cost=Math.abs(s.getZ()-VILLAGE.bz()-10)+Math.abs(s.getX()-VILLAGE.bx()+7);
            if(cost>=best)continue;
            best=cost;choice=s;spot=at;
            expected=Courtesy.answer(c,Courtesy.WAVE,Civic.product(0,worker)==5?7:4,-1,false).words();
        }
        if(scene!=2){
            require(workers.size()>=3,"too few original stations "+workers.size());
            target=companions.get(0).getId();
            signal=scene==3?Courtesy.CRY:scene==4?Courtesy.PALM:Courtesy.SALUTE;
            motion=scene==3?Motion.COMFORT:scene==4?Motion.PONDER:Motion.GREET;
            expected=Courtesy.answer(c,signal,6,0,true).words();
            trace("GREETINGS_FRIEND id=24 "+Roadfolk.ALL[0].name()+" stations="+workers.size()+" armour=0 custom="+FACE);
        }else{
            require(choice!=null&&matching>=3,"missing repeating stations");
            target=choice.getId();signal=Courtesy.WAVE;motion=Motion.WAVE;
            p.teleportTo(spot.x,spot.y,spot.z);
            trace("GREETINGS_STATIONS matched="+matching+" speaker="+choice.getName().getString()+
                  " post="+choice.station+" code="+choice.visage());
        }
    }
    private static Soldier subject(Minecraft mc){
        return live(mc)&&mc.level.getEntity(target) instanceof Soldier s?s:null;
    }
    private static void lookAt(Minecraft mc,Soldier s,boolean away){
        var aim=s.getEyePosition().subtract(mc.player.getEyePosition());
        look(mc,(float)Math.toDegrees(Math.atan2(-aim.x,aim.z))+(away?180:0),
            away?-63:(float)Math.toDegrees(Math.atan2(-aim.y,aim.horizontalDistance())));
    }
    private static void heading(ServerPlayer p,boolean away){
        var s=(Soldier)p.serverLevel().getEntity(target);
        double dot=p.getLookAngle().dot(s.getEyePosition().subtract(p.getEyePosition()).normalize());
        require(p.distanceToSqr(s)<64&&p.hasLineOfSight(s)&&s.hasLineOfSight(p)&&(away?dot<0:dot>.90),"bearing "+dot);
    }
    private static void portrait(Minecraft mc,Soldier s){
        var toward=mc.player.position().subtract(s.position()).multiply(1,0,1);
        // The selected craftsperson may walk closer while the greeting is
        // in flight. A first person camera can sit at the player's eyes.
        double d=Math.min(3.6,toward.length()-(toward.length()>1.85?.55:0));
        require(d>1.12,"not enough room for camera "+d+" "+s.position());
        var from=s.position().add(toward.normalize().scale(d)).add(0,1.52,0);
        require(mc.level.noCollision(new AABB(from,from).inflate(.15))&&clear(mc.level,mc.player,from,s.getEyePosition()),"camera clearance");
        var aim=s.position().add(0,1.36,0).subtract(from);
        camera=new ArmorStand(mc.level,from.x,from.y,from.z);
        camera.setPos(from.x,from.y-camera.getEyeHeight(),from.z);
        camera.setYRot(camera.yRotO=(float)Math.toDegrees(Math.atan2(-aim.x,aim.z)));
        camera.yHeadRot=camera.yHeadRotO=camera.getYRot();
        camera.setXRot(camera.xRotO=(float)Math.toDegrees(Math.atan2(-aim.y,aim.horizontalDistance())));
        camera.xo=camera.getX();camera.yo=camera.getY();camera.zo=camera.getZ();
        mc.options.fov().set((int)Math.ceil(Math.toDegrees(2*Math.atan(1.18/d))));
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;mc.setCameraEntity(camera);
    }
    private static void release(Minecraft mc){
        if(small)display(mc,false);
        if(camera!=null&&mc.player!=null)mc.setCameraEntity(mc.player);
        camera=null;mc.options.setCameraType(oldCamera);mc.options.fov().set(oldFov);mc.options.hideGui=oldGui;
    }
    /** Replay the exact entity metadata in a detached client copy, as after tracking resumes.
     * Never add the copy to the world or send a packet to the server. */
    private static void reattach(Minecraft mc,Soldier live,boolean stale){
        var state=live.getEntityData().getNonDefaultValues();
        require(state!=null,"empty resident metadata");
        var copy=new Soldier(BlockCrown.SOLDIER.get(),mc.level);
        copy.getEntityData().assignValues(state);
        int move=copy.gesture(),passed=(int)copy.gestureTime(0),end=Motion.duration(move);
        require(move==motion&&copy.visage()==live.visage()&&copy.face()==live.face(),"resident identity on reattach");
        require(stale?passed==end:passed>0&&passed<end,"gesture rewind "+passed+"/"+end);
        trace("GREETINGS_ATTACH stale="+stale+" age="+passed+"/"+end+" move="+move);
    }
    private static boolean witness(Minecraft mc,Soldier s){
        heard=ClientEvents.heard(target,expected);
        if(s.gesture()!=motion||s.motionStart==prior||!heard)return false;
        if(camera==null){
            require(scene!=2?s.face()==24&&s.visage()==0:s.visage()!=0&&s.occupation()==4,"wrong client face");
            portrait(mc,s);
            require(!s.getName().getString().contains(expected),"duplicate overhead words");
            trace("GREETINGS_ANSWER scene="+scene+" id="+target+" gesture="+motion+" text="+expected+" overlay="+heard);
            return false;
        }
        String suffix=switch(scene){case 2->"worker";case 3->"comfort";case 4->"ponder";default->"companion";};
        int elapsed=s.tickCount-s.motionStart;
        if(!spoken&&elapsed>=(scene>=3?12:15)&&elapsed<25){
            if(scene==3){
                var caption=SurveyFaces.read("FieldReply","current");
                require(caption!=null&&(boolean)SurveyFaces.read(caption,"quiet"),"comfort lost its tone on screen");
            }
            reattach(mc,s,false);capture("greet-"+suffix);spoken=true;photos++;
        }
        if(elapsed>=24)mc.options.hideGui=true;
        int ending=Motion.duration(motion)-6;
        if(!smiled&&elapsed>=ending&&elapsed<ending+6){capture("greet-"+suffix+(scene>=3?"-listen":"-smile"));smiled=true;photos++;}
        return spoken&&smiled;
    }
    static void tick(Minecraft mc){
        if(!scratch.equals(world))start(mc);
        age++;total++;
        if(pending)return;
        if(failure!=null||age>250){
            trace("GREETINGS_ERROR scene="+scene+" phase="+phase+" "+(failure==null?"timeout":failure));
            failure=null;errors++;phase(phase<10?10:phase+1);
        }
        try{
            var s=subject(mc);
            switch(phase){
                case 0 -> {if(age>=12&&mc.screen instanceof CampaignScreen){server(mc,SurveyGreetings::prepare);phase(1);}}
                case 1 -> {
                    for(int i=0;i<4;i++)Net.send("wear",i,0);
                    Net.send("visage",FACE,0);phase(2);
                }
                case 2 -> {
                    if(age<8||!(mc.screen instanceof CampaignScreen))return;
                    if(scene==0)Net.send("foot",VILLAGE.bx()+6,VILLAGE.bz()-4);
                    else Net.send("enter",0,0);
                    phase(3);
                }
                case 3 -> {
                    if(!live(mc)||age<9||Armoury.visage(mc.player)!=FACE)return;
                    // Transfer and entity tracking are separate packets. Wait for the actual
                    // street and companion before inspecting the server's station assignments.
                    var active=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(48));
                    if(scene==0&&active.stream().noneMatch(v->v.getName().getString().contains("募兵官")))return;
                    if(scene>0&&(active.stream().filter(v->v.occupation()==4).count()<6||
                        active.stream().noneMatch(v->v.face()==24)))return;
                    trace("GREETINGS_TRACKED scene="+scene+" age="+age+" actors="+active.size());
                    spoken=smiled=heard=false;target=-1;
                    server(mc,SurveyGreetings::choose);phase(4);
                }
                case 4 -> {
                    if(s==null)return;
                    boolean away=scene==1&&!back;
                    lookAt(mc,s,away);
                    if(age<6)return;
                    server(mc,p->heading(p,away));phase(5);
                }
                case 5 -> {
                    if(s==null)return;
                    heard=false;prior=s.motionStart;
                    Net.send("greet",signal,0);
                    phase(scene==0||scene==1&&!back?6:7);
                }
                case 6 -> {
                    require(s!=null&&!ClientEvents.heard(target,expected)&&(s.motionStart==prior||s.gesture()!=motion),"unexpected reply");
                    if(age<18)return;
                    if(scene==0){negative=true;trace("GREETINGS_REJECT survey=true");phase(8);}
                    else{back=true;trace("GREETINGS_REJECT turned=true");phase(4);}
                }
                case 7 -> {if(s!=null&&witness(mc,s))phase(8);}
                case 8 -> {
                    if(scene==4){
                        if(age==1){mc.options.hideGui=false;display(mc,true);}
                        if(age==8){
                            require(ClientEvents.heard(target,expected),"reply vanished on resize");
                            require(mc.getWindow().getGuiScaledWidth()==320&&mc.getWindow().getGuiScaledHeight()==240,"wrong compact size");
                            capture("greet-tiny");photos++;
                        }
                        if(age==12)display(mc,false);
                        if(age<16||ClientEvents.heard(target,expected))return;
                        require(age<59,"caption stuck");
                        require(s!=null,"resident vanished before expiry");
                        reattach(mc,s,true);
                        trace("GREETINGS_EXPIRY after pose "+age+" ticks");
                    }
                    release(mc);
                    if(scene==2)server(mc,p->{
                        var at=new FieldGround(p.serverLevel(),SEED).required(VILLAGE.bx(),VILLAGE.bz());
                        p.teleportTo(at.x,at.y,at.z);
                    });
                    phase(9);
                }
                case 9 -> {if(age>=5){Net.send("open",0,0);phase(10);}}
                case 10 -> {
                    release(mc);
                    if(live(mc)){if(age%30==1)Net.send("open",0,0);return;}
                    if(!(mc.screen instanceof CampaignScreen))return;
                    server(mc,SurveyGreetings::original);phase(11);
                }
                case 11 -> {
                    if(errors==0&&++scene<5){phase(2);return;}
                    server(mc,SurveyGreetings::restore);phase(12);
                }
                default -> {
                    release(mc);
                    if(photos!=9||matching<3||!back||!negative)errors++;
                    trace("GREETINGS_END photos="+photos+" stations="+matching+" errors="+errors+" ticks="+total);
                    Survey.complete(mc);
                }
            }
        }catch(RuntimeException|AssertionError ex){failure=ex.toString();}
    }
}
