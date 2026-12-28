package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeTrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayList;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** The attack deploys an eastern ladder with the real R binding and the
 * garrison has to answer from the courtyard. In the return match, select
 * only infantry and send them west with J. No position or order setters
 * are used for the sentry or for either of the player's reinforcements. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyStairs {
    private static volatile Trial current;
    private static int age,scene;
    private static boolean hidden;
    private static CameraType camera;
    private static ArmorStand tripod;
    private static int frames;
    private static String picture;
    private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        volatile boolean ready,active,exit,back;
        volatile String error,photo,key;
        int subject;
        Battle battle;
        Siege wall;
        ListTag bag;
        final boolean defending;
        int selected,t,stage,last,peak,roster;
        final ArrayList<Soldier> foot=new ArrayList<>(),activeMen=new ArrayList<>(),watch=new ArrayList<>();
        Soldier upper,responder;
        SiegeLadders.Run east;
        boolean seenSlope,seenLanding,seenLow;
        Trial(boolean defending){this.defending=defending;}
        void fail(Throwable e){active=false;error=e.toString();}
        void scratch(ServerPlayer p){
            check("stairs".equals(System.getProperty("blockcrown.survey"))&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"scratch only");
        }
        void prepare(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.battles==(defending?1:0)&&c.encounter<0,"not a fresh trial");
            bag=p.getInventory().save(new ListTag());selected=p.getInventory().selected;
            c.renown=80;c.gold=1200;c.cargo[0]=48;c.morale=85;c.career.wounds=0;c.paused=true;
            c.troops=defending?new int[]{0,6,1,0}:new int[]{6,10,0,0};
            var fort=Realm.PLACES[1];
            c.setFoot(fort.bx(),fort.bz(),true);
            var site=c.sites.get(1);
            site.wall=100;site.work=0;
            if(defending){
                site.watch=new int[]{0,1,1,0};
                c.career.realm=0;c.career.rank=5;
                var foe=Dominion.lord(c,4);
                foe.count=8;foe.camp=1;foe.x=c.x;foe.y=c.y;
                c.command("relieve",1,0);
                check(c.defence()==1,"relief "+c.message);
            }else{
                site.watch=new int[]{0,14,0,0};
                c.command("invest",0,0);
                c.command("siegeTrain",SiegeTrain.LADDERS,3);
                for(int i=0;i<800&&!c.paused;i++)c.tick();
                check(c.domain.siegeTrain.has(SiegeTrain.LADDERS),"ladders "+c.message);
                c.command("storm",0,0);
                check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"storm");
            }
            Net.sendView(p,c,0);ready=true;
        }
        void face(ServerPlayer p,Vec3 at,Vec3 point){
            var delta=point.subtract(at.add(0,p.getEyeHeight(),0));
            p.connection.teleport(at.x,at.y,at.z,(float)Math.toDegrees(Math.atan2(-delta.x,delta.z)),
                    (float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        Vec3 ground(int x,int z){return wall.ground.required(wall.x+x,wall.z+z);}
        Vec3 deck(int x,int z){
            Vec3 pos=wall.route.deck(wall.x+x,wall.z+z);
            check(pos!=null,"unknown gallery "+x+"/"+z);return pos;
        }
        void aimDeck(ServerPlayer p){
            for(int x=-22;x>=-25;x--)for(int d=4;d>=3;d--){
                Vec3 from=deck(x,0),to=deck(x-d,0);
                var hit=wall.level.clip(new ClipContext(from.add(0,p.getEyeHeight(),0),to.add(0,-.17,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
                if(hit.getType()!=HitResult.Type.BLOCK||hit.getDirection()!=net.minecraft.core.Direction.UP||
                        hit.getBlockPos().getX()!=wall.x+x-d||Math.abs(hit.getLocation().y-to.y)>.45)continue;
                face(p,from,to.add(0,-.17,0));return;
            }
            throw new AssertionError("no visible western walkway");
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"not a field battle");
            SurveyPostern.observe(battle);
            wall=(Siege)member(battle,"siege");
            check(wall!=null&&wall.defending==defending&&!wall.opened,"wrong gate");
            roster=wall.artillery.men.size();
            for(var s:wall.artillery.men){
                s.setInvulnerable(true);
                if(wall.attacking(s)){
                    s.setNoAi(true);s.getNavigation().stop();battle.disengage(s);
                }else if(!battle.commands(s)){
                    watch.add(s);
                    if(!defending&&!s.inside){s.setNoAi(true);s.getNavigation().stop();}
                }else if(s.parapet)upper=s;
                else foot.add(s);
            }
            var left=Realm.stair(wall.ground.atlas,wall.x,wall.z+Realm.WALL,-1,-1,true);
            var right=Realm.stair(wall.ground.atlas,wall.x,wall.z+Realm.WALL,1,-1,true);
            check(left.topY()-left.baseY()==7&&right.topY()-right.baseY()==22,"wrong hill");
            if(defending){
                check(foot.size()==6&&upper!=null&&watch.size()==2,"rank / watch separation");
                aimDeck(p);
            }else{
                check(watch.size()==14&&watch.stream().noneMatch(s->s.parapet),"unexpected upper guard");
                east=wall.ladders.flank(1);
                check(east!=null,"no eastern ladder");
                face(p,ground(east.p.x()-wall.x,-7),east.foot.add(0,.65,0));
            }
            trace("STAIRS_BEGIN defend="+defending+" west="+left+" east="+right+" roster="+roster);
            active=true;
        }
        String location(Soldier s){return (s.getBlockX()-wall.x)+","+(s.getBlockY()-wall.y)+","+(s.getBlockZ()-wall.z)+(s.parapet?"*":"");}
        private void stage(int n){stage=n;last=t;}
        private void issue(String name,int n){
            check(key==null,"duplicate input");key=name;stage(n);
        }
        void observe(ServerPlayer p){
            check(field(p)==battle,"early exit");
            t++;
            if(t==60)SurveyPostern.steady();
            int age=t-last;
            var flag=(FieldPennant)member(battle,"pennant");
            int arrived=flag==null?0:flag.arrived();
            check(t<1800&&age<950,"stalled "+stage);
            check(!wall.opened&&!wall.port(),"left gate unguarded");
            check(wall.artillery.men.size()==roster,"added a reserve slot");
            check(wall.stairs.repulsed==0,"unreachable waypoint");
            if(t%60==0)trace("STAIRS_TICK side="+(defending?"W":"E")+" t="+t+" step="+stage+
                " active="+wall.stairs.moving()+" calls="+wall.stairs.called+" climb="+wall.stairs.climbed+
                " post="+arrived+" ranks="+activeMen.stream().map(this::location).toList()+
                " guard="+(responder==null?"-":location(responder)));
            if(!defending){alarm(p,age);return;}
            check(upper.parapet&&upper.isAlive()&&!wall.stairs.moving(upper),"original archer abandoned his deck");
            for(var s:watch)check(!wall.stairs.moving(s)&&(flag==null||flag.post(s)==null),"ordered an independent guard");
            int stairs=0;
            for(var s:foot){
                check(s.isAlive()&&s.fallDistance<3.3,"fell from rampart "+location(s));
                if(s.parapet||wall.stairs.moving(s))stairs++;
                if(wall.stairs.moving(s)&&s.getBlockX()<=wall.x-23&&s.getBlockZ()>=wall.z+3){
                    if(stage==3)peak=Math.min(peak,s.getBlockX()-wall.x);
                    if(stage==6&&!seenLow&&s.getBlockX()<wall.x-30){seenLow=true;subject=s.getId();photo="stairs-west";}
                }
            }
            check(stairs<=2,"took the entire gate watch");
            switch(stage){
                case 0->{if(t>=16)issue("group",1);}
                case 1->{if(age>=8)issue("signal",2);}
                case 2,5->{
                    int calls=stage==2?1:2;
                    if(flag==null||flag.rallies<calls){check(age<42,"no order "+calls);return;}
                    activeMen.clear();
                    for(var s:foot)if(flag.post(s)!=null)activeMen.add(s);
                    check(activeMen.size()==2&&flag.posted()==2&&stairs==2,"wrong reserve size");
                    check(flag.post(upper)==null,"mixed groups");
                    for(var s:activeMen)check(flag.post(s).x<wall.x-20&&wall.route.upstairs(flag.post(s)),"wrong deck");
                    trace("STAIRS_ORDER n="+calls+" ids="+activeMen.stream().map(Soldier::getId).toList());
                    stage(stage==2?3:6);
                }
                case 3->{if(peak<=-25)issue("charge",4);}
                case 4->{
                    if(wall.stairs.moving()!=0||flag.posted()!=0)return;
                    check(wall.stairs.recalled==2&&wall.stairs.climbed==0,"did not recall on the stairs");
                    for(var s:activeMen)check(!s.parapet&&s.inside&&s.getBlockZ()>=wall.z+6,"unsafe return "+location(s));
                    trace("STAIRS_RECALL crest="+peak+" t="+t);
                    aimDeck(p);issue("signal",5);
                }
                case 6->{
                    if(arrived!=2||wall.stairs.moving()!=0)return;
                    for(var s:activeMen)check(s.parapet&&wall.route.upstairs(s.position())&&
                        s.getX()<wall.x-20&&flag.post(s)!=null,"projected arrival "+location(s));
                    check(seenLow&&wall.stairs.climbed==2,"missing west flight");
                    trace("STAIRS_WEST t="+t+" report="+flag.summary(1));
                    photo="stairs-wall";stage(7);
                }
                case 7->{if(age>=30){active=false;exit=true;}}
            }
        }
        private void alarm(ServerPlayer p,int age){
            for(var s:watch)if(wall.stairs.moving(s)){
                if(responder==null)responder=s;
                check(responder==s,"second reserve deployed");
            }
            if(responder!=null){
                var s=responder;
                check(s.isAlive()&&s.fallDistance<3.3,"east stair fall");
                int a=s.getBlockX()-wall.x,d=s.getBlockZ()-wall.z;
                if(a>=30&&d>=3&&d<=6&&!seenSlope){seenSlope=true;subject=s.getId();photo="stairs-east";}
                if(stage==2&&seenLanding&&a<=24&&t%8==0)
                    trace("STAIRS_LIP age="+wall.age+" responder="+s.position()+" target="+east.p+
                          " reach="+east.atLip(s)+" sight="+east.canPush(s)+" firepots="+wall.artillery.enemyThrows);
                if(a>=39&&wall.route.upstairs(s.position())&&s.parapet)seenLanding=true;
            }
            switch(stage){
                case 0->{if(t>=16&&east.atBase(p))issue("bash",1);}
                case 1->{if(east.up){
                    face(p,deck(1,-7),east.foot);stage(2);
                }}
                case 2->{
                    if(east.strength>=2)return;
                    check(responder!=null&&seenSlope&&seenLanding&&wall.stairs.called==1&&wall.stairs.climbed==1,
                        "no physical sentry at ladder");
                    check(responder.parapet&&east.atLip(responder)&&east.cutter==responder&&
                          wall.ladders.cutting(responder)&&east.strength==1,
                          "remote push at="+responder.position()+" ladder="+east.p+" strength="+east.strength+
                          " firepots="+wall.artillery.enemyThrows+" cutter="+(east.cutter==responder));
                    trace("STAIRS_EAST t="+t+" id="+responder.getId()+" at="+location(responder)+" cut="+east.strength);
                    stage(3);
                }
                case 3->{if(age>16){active=false;exit=true;}}
            }
        }
        void finish(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.battles==(defending?2:1)&&c.encounter<0&&field(p)==null&&wall.stairs.moving()==0,"battle roster");
            check(selected==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=current;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial t,Consumer<ServerPlayer> action){
        SurveyTowns.drive(mc,p->{try{action.accept(p);}catch(RuntimeException|AssertionError e){t.fail(e);}});
    }
    private static void send(Minecraft mc,String id){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+id)){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("no "+id);
    }
    private static void next(){age=0;scene++;}
    // The observatory has no world entity, collision or effect on the actors.
    private static void normal(Minecraft mc){
        if(tripod!=null&&mc.getCameraEntity()==tripod)mc.setCameraEntity(mc.player);
        tripod=null;
    }
    private static void shot(Minecraft mc,Trial r){
        if(r.photo!=null){
            picture=r.photo;r.photo=null;
            Vec3 root=new Vec3(r.wall.x,r.wall.y,r.wall.z);
            boolean wall=picture.equals("stairs-wall"),east=picture.equals("stairs-east");
            var actor=mc.level.getEntity(r.subject);
            check(wall||actor!=null,"stair runner not tracking "+r.subject);
            Vec3 at=wall?root.add(-25,13.8,.5):actor.position().add(east?1:-1,east?1.9:1.4,0);
            Vec3 eye=wall?root.add(-29,17,7.7):at.add(east?-3.4:3.4,3.2,7.4);
            tripod=new ArmorStand(mc.level,eye.x,eye.y-1.7775,eye.z);
            tripod.xo=tripod.getX();tripod.yo=tripod.getY();tripod.zo=tripod.getZ();
            Vec3 d=at.subtract(eye);
            float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
            tripod.setXRot(tripod.xRotO=(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            tripod.setYRot(tripod.yRotO=yaw);
            tripod.yHeadRot=tripod.yHeadRotO=tripod.yBodyRot=tripod.yBodyRotO=yaw;
            mc.setCameraEntity(tripod);frames=0;
        }
        if(tripod!=null){
            if(++frames==7)capture(picture);
            if(frames>=11||r.exit||r.key!=null)normal(mc);
        }
    }
    private static void restore(Minecraft mc){
        normal(mc);
        mc.options.hideGui=hidden;mc.options.setCameraType(camera);current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(false);age=scene=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(scene==3?2950:285))r.fail(new AssertionError("scene "+scene));
        if(r.error!=null){
            trace("STAIRS_ERROR stage="+r.stage+" t="+r.t+" "+r.error);SurveyPostern.endSample("STAIRS");trace("STAIRS_END errors=1");
            restore(mc);mc.stop();return;
        }
        try{
            switch(scene){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=18&&r.ready){SurveyPostern.beginSample();Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%20==0)mc.getToasts().clear();
                    shot(mc,r);
                    if(r.key!=null){String k=r.key;r.key=null;send(mc,k);}
                    if(r.exit){SurveyPostern.returning();Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    SurveyPostern.endSample(r.defending?"STAIRS_WEST":"STAIRS_EAST");
                    if(!r.defending){current=new Trial(true);age=scene=0;return;}
                    trace("STAIRS_END J=true X=true AI=true roster=true gate=true inventory=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
