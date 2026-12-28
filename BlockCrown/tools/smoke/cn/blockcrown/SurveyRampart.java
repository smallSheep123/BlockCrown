package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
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

/** One authentic relief battle. Delay the attack until the player's
 * transfer orders have been checked, then let the attackers push their
 * own ram. No direct door, movement, command or tactical state setters. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyRampart {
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
        Battle battle;
        Siege wall;
        ListTag bag;
        int selected,t,stage,last,breach=-1;
        final ArrayList<Soldier> foot=new ArrayList<>(),bows=new ArrayList<>(),foes=new ArrayList<>();
        Soldier watch;
        boolean westTop,eastTop,westStair,eastStair;
        boolean westPhoto,eastPhoto;
        void fail(Throwable e){active=false;error=e.toString();}
        void scratch(ServerPlayer p){
            check("rampart".equals(System.getProperty("blockcrown.survey"))&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"scratch only");
        }
        void prepare(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.battles==0&&c.encounter<0,"not a new campaign");
            bag=p.getInventory().save(new ListTag());selected=p.getInventory().selected;
            c.career.realm=0;c.career.rank=5;c.morale=80;c.troops=new int[]{0,5,3,0};c.paused=true;
            var town=Realm.PLACES[1];
            c.setFoot(town.bx(),town.bz(),true);
            var site=c.sites.get(1);
            site.wall=22;site.work=0;site.watch=new int[]{0,1,1,0};
            var foe=Dominion.lord(c,4);
            foe.count=8;foe.camp=1;foe.x=c.x;foe.y=c.y;
            c.command("relieve",1,0);
            check(c.defence()==1,"not defending "+c.message);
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
            wall=(Siege)member(battle,"siege");
            check(wall!=null&&wall.defending&&wall.engine&&!wall.opened,"not a real defence");
            for(var s:wall.artillery.men){
                s.setInvulnerable(true);
                if(!s.friendly()){
                    foes.add(s);s.setNoAi(true);s.getNavigation().stop();battle.disengage(s);
                }else if(s.parapet){
                    if(battle.commands(s))bows.add(s);else watch=s;
                }else if(battle.commands(s))foot.add(s);
            }
            check(bows.size()==3&&foot.size()==5&&watch!=null&&watch.watchman&&watch.getX()>wall.x&&
                  !battle.commands(watch)&&foes.size()==8,"wrong units");
            var map=wall.ground.atlas;
            var left=Realm.stair(map,wall.x,wall.z+Realm.WALL,-1,-1,true);
            var right=Realm.stair(map,wall.x,wall.z+Realm.WALL,1,-1,true);
            check(left.topY()-left.baseY()==7&&right.topY()-right.baseY()==22,"wrong hill");
            trace("RAMPART_READY west="+left+" east="+right+" watch="+watch.getId()+" gate="+wall.hits());
            aimDeck(p);active=true;
        }
        String location(Soldier s){return (s.getBlockX()-wall.x)+","+(s.getBlockY()-wall.y)+","+(s.getBlockZ()-wall.z)+(s.parapet?"*":"");}
        private void stage(int n){stage=n;last=t;}
        private void issue(String name,int n){
            check(key==null,"duplicate input");key=name;stage(n);
        }
        void observe(ServerPlayer p){
            check(field(p)==battle,"early exit");
            t++;
            int age=t-last;
            var flag=(FieldPennant)member(battle,"pennant");
            int arrived=flag==null?0:flag.arrived();
            if(t%80==0)trace("RAMPART_TICK t="+t+" step="+stage+" gate="+wall.hits()+" ram="+
                    (int)(wall.cartZ()-wall.z)+" foot="+location(foot.get(0))+" sentry="+location(watch)+
                    " bows="+bows.stream().map(this::location).toList()+" posted="+arrived);
            check(t<2300&&age<950,"stalled stage "+stage+" east "+location(watch));
            check(!wall.port(),"postern should stay shut");
            if(!wall.opened){
                for(var s:foes)check(s.getZ()<wall.z+.9,"army leaked inside "+location(s));
                for(var s:foot)check(s.getZ()>wall.z+.9,"following through a shut gate "+location(s));
                check(watch.parapet,"guard abandoned east");
            }
            if(flag!=null)check(flag.post(watch)==null,"unauthorised garrison moved");
            for(var s:bows){
                check(s.isAlive()&&s.fallDistance<3.2,"fell from wall");
                if(s.getX()<wall.x-38&&s.parapet)westTop=true;
                if(s.getX()<wall.x-24&&s.getZ()>wall.z+3&&s.parapet)westStair=true;
            }
            if(watch.parapet&&watch.getX()>wall.x+38)eastTop=true;
            if(watch.parapet&&watch.getX()>wall.x+24&&watch.getZ()>wall.z+3)eastStair=true;
            check(watch.isAlive()&&watch.fallDistance<3.2,"watch dropped");
            switch(stage){
                case 0->{if(t>=12)issue("signal",1);}
                case 1->{
                    if(flag==null||flag.rallies==0){check(age<34,"no wall order");return;}
                    check(flag.posted()==3,"only commanded archers "+flag.posted());
                    for(var s:bows)check(flag.post(s)!=null&&wall.route.upstairs(flag.post(s))&&
                            flag.post(s).x<wall.x-20,"wrong deck");
                    trace("RAMPART_SIGNAL top="+flag.post(bows.get(0))+" ordered="+flag.posted());
                    face(p,deck(-33,1),deck(-25,0).add(0,1.25,0));stage(2);
                }
                case 2->{
                    if(arrived==3){
                        check((int)member(flag,"flagUntil")>t,"standard removed before arrival on wall");
                        trace("RAMPART_REACHED t="+t+" order="+flag.summary(0));photo="rampart-wall";stage(3);
                    }
                }
                case 3->{if(age>15){face(p,deck(0,-8),ground(0,-15));issue("group",4);}}
                case 4->{if(age>7)issue("order",5);}
                case 5->{
                    if(age<46)return;
                    int near=0;
                    for(var s:foot){
                        check(battle.fieldOrder(s)==1,"H/G order");
                        if(s.getZ()<wall.z+7.5)near++;
                    }
                    if(near<3)return;
                    trace("RAMPART_FOLLOW t="+t+" near="+near+" sealed="+!wall.opened);
                    issue("signal",6);
                }
                case 6->{
                    if(age<18)return;
                    check(flag.rallies==1&&flag.posted()==3,"post through closed gate");
                    issue("group",7);
                }
                case 7->{
                    if(age<8)return;
                    face(p,ground(-4,16),ground(1,16).add(0,-.13,0));stage(8);
                }
                case 8->{if(age>=4)issue("signal",9);}
                case 9->{
                    if(flag.rallies!=2){check(age<44,"no courtyard order");return;}
                    for(var s:bows)check(flag.post(s)!=null&&!wall.route.upstairs(flag.post(s))&&
                        flag.post(s).z>wall.z+5,"not in courtyard");
                    if(age==38)face(p,ground(-29,10),deck(-40,0));
                    if(!westPhoto&&westTop&&bows.stream().anyMatch(s->s.parapet&&
                        s.getX()>=wall.x-33&&s.getZ()>wall.z+3)){
                        westPhoto=true;photo="rampart-stair";
                    }
                    if(arrived<3)return;
                    check((int)member(flag,"flagUntil")>t,"standard removed before arrival in yard");
                    check(westTop&&westStair&&wall.route.landings>=3,"missed western stair");
                    for(var s:bows)check(!s.parapet&&s.getZ()>wall.z+7,"still on wall");
                    trace("RAMPART_YARD t="+t+" assigned="+flag.posted()+" arrived="+arrived);
                    face(p,ground(5,14),ground(0,2).add(0,1,0));
                    for(var enemy:foes)enemy.setNoAi(false);
                    stage(10);
                }
                case 10->{
                    if(age>130)check((int)member(flag,"flagUntil")==0,"stale standard");
                    if(!wall.opened)return;
                    breach=t;trace("RAMPART_BREACH t="+t+" hits="+wall.hits());stage(11);
                }
                case 11->{
                    if(age==70)photo="rampart-breach";
                    if(!eastPhoto&&eastTop&&watch.parapet&&watch.getX()<wall.x+36&&watch.getZ()>wall.z+3){
                        eastPhoto=true;photo="rampart-high";
                    }
                    long crossed=foes.stream().filter(s->s.getZ()>wall.z+1.6).count();
                    if(crossed<2||watch.parapet)return;
                    check(eastTop&&eastStair&&wall.route.landings>=4,"missed eastern stair");
                    trace("RAMPART_LANDING t="+t+" delta="+(t-breach)+" invaders="+crossed+
                        " landings="+wall.route.landings+" guard="+location(watch));
                    active=false;exit=true;
                }
            }
        }
        void finish(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.battles==1&&c.encounter<0&&field(p)==null,"battle ledger");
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
            if(picture.equals("rampart-breach")){capture(picture);return;}
            Vec3 root=new Vec3(r.wall.x,r.wall.y,r.wall.z);
            boolean wall=picture.equals("rampart-wall"),east=picture.equals("rampart-high");
            Vec3 eye=wall?root.add(-29,17,7.7):east?root.add(29,20,12):root.add(-29,11,12);
            Vec3 at=wall?root.add(-25,13.8,.5):east?root.add(34,16.5,4.7):root.add(-34,5.8,4.7);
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
            current=new Trial();age=scene=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(scene==3?2950:285))r.fail(new AssertionError("scene "+scene));
        if(r.error!=null){
            trace("RAMPART_ERROR stage="+r.stage+" t="+r.t+" "+r.error);trace("RAMPART_END errors=1");
            restore(mc);mc.stop();return;
        }
        try{
            switch(scene){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=18&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%20==0)mc.getToasts().clear();
                    shot(mc,r);
                    if(r.key!=null){String k=r.key;r.key=null;send(mc,k);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    trace("RAMPART_END deck=true posts=true guard=true sealed=true stairs=2 gate=true inventory=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
