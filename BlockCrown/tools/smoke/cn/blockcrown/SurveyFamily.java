package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Courtesy;
import cn.blockcrown.sim.Household;
import cn.blockcrown.sim.Motion;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import cn.blockcrown.sim.MarriageStage;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.decoration.ArmorStand;
import java.util.Arrays;
import static org.lwjgl.glfw.GLFW.*;

/** Walk through a real wedding, from the notice to the returned campaign.
 * The only staged facts are those which predate the day itself. */
final class SurveyFamily {
    private static volatile String fault;
    private static volatile boolean pending;
    private static volatile int loads;
    private static CompoundTag opening;
    private static Campaign before;
    private static CameraType camera;
    private static int fov,age,phase,target,stable,guests,decorations,visits,verified;
    private static boolean hud,married;

    private static void verifyWorld(ServerPlayer p){
        var server=p.getServer();
        check(server!=null&&"family".equals(System.getProperty("blockcrown.survey"))&&
            scratch!=null&&scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
            server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch)&&
            server.overworld().getSeed()==143748L,"not a scratch world");
    }
    private static void job(Minecraft mc,Consumer<ServerPlayer> task){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{verifyWorld(p);task.accept(p);}
            catch(AssertionError|RuntimeException e){fault=e.toString();}
            finally{pending=false;}
        });
    }
    private static void server(ServerPlayer p,int mode){
        var server=p.getServer();
        check(p.level()==server.overworld()&&Armoury.ceremony(p)==0&&!p.getPersistentData().contains(Battle.BACKUP),"still in wedding");
        var data=CampaignData.get(p);
        check(data.state.seed==143748L&&data.state.paused&&data.state.battles==0,"not a wedding world");
        if(mode==0){
            opening=data.save(new CompoundTag());
            MarriageStage.prepare(data.state);
        }else if(mode==3)MarriageStage.returnHome(data.state);
        else if(mode<3)MarriageStage.verify(data.state,mode==2);
        var stored=CampaignData.load(mode==4?opening.copy():data.save(new CompoundTag()));
        if(mode<3)MarriageStage.verify(stored.state,mode==2);
        if(mode==4)check(stored.state.household.partner()==-1,"opening changed");
        server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),stored);
        check(CampaignData.get(p)==stored,"failed to load");
        if(mode>0){
            var field=server.getLevel(Battle.DIM);
            int left=0;
            for(var e:field.getAllEntities())if(e.isAlive()&&(e instanceof Soldier||e.getTags().contains(Battle.MOUNT)))left++;
            check(left==0,"unremoved visits "+left);
        }
        stored.setDirty();loads++;Net.sendView(p,stored.state,0);
        trace("FAMILY_SAVE stage="+mode+" gold="+stored.state.gold+" fame="+stored.state.renown+" ticks="+stored.state.time);
    }
    private static void save(int mode){
        act("server "+mode,v->{before=v.c;job(v.mc,p->server(p,mode));});
        waitFor("load "+mode,v->{check(fault==null,fault);return !pending&&v.c!=before;});
    }
    private static void turn(View v){
        var p=v.panel;
        check(v.map.mouseScrolled(p.x()+p.w()/2,p.y()+64,-1),"page turn");
    }
    private static void enter(boolean signed){
        int page=signed?732:720;
        act("book "+page,v->v.map.showPage(page));
        act("attend wedding "+page,v->{
            check(tab(v.map,"REALM")&&Integer.valueOf(page).equals(read(v.council,"selected")),"wedding sheet "+page);
            MarriageStage.verify(v.c,signed);
            photo(signed?"after":"invitation");
            camera=v.mc.options.getCameraType();hud=v.mc.options.hideGui;fov=v.mc.options.fov().get();
            before=v.c;v.click("赴宴");married=signed;next(1);
        });
        waitFor("field visit "+page,v->{
            check(fault==null,fault);
            if(!tab(v.map,"REALM"))return false;
            check(Integer.valueOf(page).equals(read(v.council,"selected")),"right-click went to a different book");
            v.button("赴宴");MarriageStage.verify(v.c,signed);photo(signed?"home":"vow");visits++;return true;
        });
    }
    private static void plan(){
        fault=null;guests=decorations=visits=loads=verified=phase=0;
        pending=married=false;
        size(false,false);
        save(0);
        enter(false);
        save(1);
        size(true,false);
        act("wedding arrangements",v->{photo("small");v.click("筹办婚礼");});
        waitFor("select vows",v->{
            var options=Council.page(v.c,720).options();
            var opt=Arrays.stream(options).filter(x->(x.packet()&31)==12).findFirst().orElseThrow();
            check(opt.available(),"wedding locked "+opt.blocked());
            if(v.find(opt.label())==null&&number(v.council,"choicePage")+1<number(v.council,"choicePages")){turn(v);return false;}
            photo("price");v.option(opt.label()).hit(v.map);return true;
        });
        waitFor("sign marriage",v->{
            if(v.find("签下婚书")==null){turn(v);return false;}
            photo("confirmation");before=v.c;v.click("签下婚书");return true;
        });
        waitFor("receipt",v->{
            if(v.c==before)return false;
            MarriageStage.verify(v.c,true);verified++;return true;
        });
        size(false,false);
        save(2);enter(true);
        save(3);
        act("ordinary life",v->{
            v.map.showPage(732);
            check(v.c.household.married(0)&&v.c.household.outfit(v.c,0)==0,"ceremony too long");
        });
        act("home",v->{check(v.find("赴宴")==null,"feast remained");photo("work");});
        save(4);
    }
    private static void next(int n){phase=n;age=stable=0;}
    private static boolean clear(ServerPlayer p,Vec3 from,Vec3 to){
        return p.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p))
            .getType()==HitResult.Type.MISS;
    }
    private static void outfit(LivingEntity actor,Campaign c){
        int mode=Armoury.ceremony(actor),points=0;
        check(mode==(c.household.redThread(c)?2:1),"missing ceremonial shirt "+mode);
        for(int slot=0;slot<4;slot++){
            int choice=Armoury.get(actor,slot);
            check(choice==c.gear.worn[slot],"gear replaced "+slot);
            points+=cn.blockcrown.sim.Wardrobe.DEFENCE[slot][choice];
        }
        int worn=0;
        for(var stack:actor.getArmorSlots())if(stack.getItem() instanceof Armoury.Piece piece)worn+=piece.getDefense();
        trace("FAMILY_OUTFIT mode="+mode+" armour="+points+" worn="+worn+" actual="+actor.getArmorValue()+
            " client="+actor.level().isClientSide);
        check(worn==points,"incorrect armour pieces");
        check(actor.getArmorValue()==points,"unsynced wedding armour "+actor.getArmorValue()+" vs "+points);
    }
    private static void approach(ServerPlayer p,int entity){
        check(p.level().dimension()==Battle.DIM,"not in the field");
        var c=CampaignData.get(p).state;
        outfit(p,c);
        var floor=new FieldGround(p.serverLevel(),c.seed);
        var s=(Soldier)p.level().getEntity(entity);
        check(s!=null&&s.isAlive()&&s.houseId()==0&&c.household.present(c,s.houseId()),"actor disappeared");
        // Keep the actor at its real station. Prefer the side facing the street,
        // a diagonal camera move and level ground. Leave room above the topknot.
        Vec3 best=null;double score=Double.POSITIVE_INFINITY;
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++){
            int d=x*x+z*z;
            if(d<5||d>9)continue;
            var at=floor.exact(s.getBlockX()+x,s.getBlockZ()+z,true);
            if(at==null||!floor.clearance(at)||Math.abs(at.y-s.getY())>1.01)continue;
            var eye=at.add(0,p.getEyeHeight(),0);
            if(!clear(p,eye,s.getEyePosition())||!clear(p,eye,s.position().add(0,1.08,0)))continue;
            var box=new AABB(eye,s.getEyePosition()).inflate(.37);
            if(!p.level().getEntitiesOfClass(LivingEntity.class,box,a->a!=p&&a!=s&&
                    a.getBoundingBox().inflate(.16).clip(eye,s.getEyePosition()).isPresent()).isEmpty())continue;
            double cost=Math.abs(Math.sqrt(d)-2.83)*12+Math.abs(at.y-s.getY())*5+at.distanceTo(p.position())+(z<1?8:0)+Math.abs(x)*1.2;
            if(cost<score){score=cost;best=at;}
        }
        if(best!=null)p.teleportTo(best.x,best.y,best.z);
        check(best!=null,"no sightline");
    }
    private static void stop(Minecraft mc){
        mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
    }
    private static Soldier aim(Minecraft mc){
        if(!live(mc)||!(mc.level.getEntity(target) instanceof Soldier s)||!s.isAlive())return null;
        var p=mc.player;stop(mc);
        double dx=s.getX()-p.getX(),dz=s.getZ()-p.getZ(),d=Math.hypot(dx,dz);
        double eye=p.getEyeY()-s.getY();
        double bottom=Math.toDegrees(Math.atan2(eye,d)),top=Math.toDegrees(Math.atan2(eye-2.25,d));
        look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz)),(float)((top+bottom)/2));
        if(d>3.04){stable=0;mc.options.keyUp.setDown(true);return null;}
        if(d<2.15){stable=0;mc.options.keyDown.setDown(true);return null;}
        int fov=Math.max(54,Math.min(68,(int)Math.ceil((bottom-top)*1.23)));
        if(mc.options.fov().get()!=fov)mc.options.fov().set(fov);
        if(!(mc.hitResult instanceof EntityHitResult hit&&hit.getEntity()==s&&p.hasLineOfSight(s))){
            stable=0;
            if(age>34&&age%20<5)(age%60<20?mc.options.keyRight:mc.options.keyLeft).setDown(true);
            return null;
        }
        stable++;return s;
    }
    private static void setCamera(Minecraft mc,Vec3 at,Vec3 focus){
        var eye=new ArmorStand(mc.level,at.x,at.y,at.z);
        var d=focus.subtract(eye.getEyePosition());
        eye.setYRot(eye.yRotO=(float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        eye.yHeadRot=eye.yHeadRotO=eye.getYRot();eye.xo=eye.getX();eye.yo=eye.getY();eye.zo=eye.getZ();
        eye.setXRot(eye.xRotO=(float)Math.toDegrees(Math.atan2(-d.y,d.horizontalDistance())));
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;mc.setCameraEntity(eye);
    }
    private static void reset(Minecraft mc){
        stop(mc);mc.setCameraEntity(mc.player);mc.options.setCameraType(camera);
        mc.options.fov().set(fov);mc.options.hideGui=hud;
    }
    private static void field(Minecraft mc){
        if(++age>430&&fault==null)fault="field timeout "+phase;
        if(fault!=null){
            if(mc.player!=null)reset(mc);
            if(mc.screen instanceof CampaignScreen){next(0);return;}
            if(age%12==0)Net.send("open",0,0);
            if(age>560){trace("FAMILY_END errors=1 "+fault);Survey.complete(mc);}
            return;
        }
        if(phase==6){if(mc.screen instanceof CampaignScreen)next(0);return;}
        if(!live(mc)||pending)return;
        if(phase==1){
            if(age<38)return;
            var box=mc.player.getBoundingBox().inflate(40);
            var near=mc.level.getEntitiesOfClass(Soldier.class,box,LivingEntity::isAlive);
            var brides=near.stream().filter(s->s.houseId()==0).toList();
            long friends=near.stream().filter(s->s.houseId()==3).count();
            var invited=near.stream().filter(s->s.face()>=8&&s.face()<24&&s.occupation()==5&&s.captain()).toList();
            int displays=mc.level.getEntitiesOfClass(Display.class,box,e->e.isAlive()).size();
            if(age%35==0)trace("FAMILY_SCENE actors="+near.size()+" bride="+brides.size()+" friend="+friends+" nobles="+invited.size()+" decor="+displays);
            if(brides.size()==0||friends==0||invited.size()<2||displays<35)return;
            check(brides.size()==1&&friends==1&&brides.get(0).houseDress()==1,"missing ceremonial clothes or duplicate guests");
            check(invited.stream().map(Soldier::face).distinct().count()==invited.size(),"duplicate nobility");
            outfit(mc.player,before);
            guests=invited.size();decorations=displays;
            var s=brides.get(0);target=s.getId();
            trace("FAMILY_FIELD married="+married+" centre="+s.position()+" guests="+guests+" props="+decorations);
            var at=s.position();
            setCamera(mc,at.add(married?-4.1:-.46,married?1.78:1.6,married?7.45:7.6),at.add(0,1.14,1.3));
            next(2);
        }else if(phase==2){
            if(age<116||age<212&&!mc.levelRenderer.hasRenderedAllChunks())return;
            photo(married?"supper":"square");
            reset(mc);job(mc,p->approach(p,target));next(3);
        }else if(phase==3){
            var s=aim(mc);
            if(s==null||stable<12)return;
            Net.send("greet",Courtesy.SALUTE,0);next(4);
        }else if(phase==4){
            var s=aim(mc);
            if(s==null||stable<13||!ClientEvents.heard(target,before.household.greeting(before,0)))return;
            check(s.houseId()==0,"wrong speaker");photo(married?"signed":"spoken");
            check(!mc.options.keyUse.isUnbound()&&!mc.player.isShiftKeyDown(),"input");
            KeyMapping.click(mc.options.keyUse.getKey());next(6);reset(mc);
        }
    }
    static void tick(Minecraft mc){
        if(phase!=0){
            try{field(mc);}catch(RuntimeException|AssertionError e){fault=e.toString();}
            return;
        }
        run(mc,"family",SurveyFamily::plan,()->"seals="+verified+" visits="+visits+" loads="+loads+
            " guests="+guests+" decor="+decorations);
    }
}
