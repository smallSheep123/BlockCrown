package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.DoorstepStage;
import cn.blockcrown.sim.ResidentsStage;
import cn.blockcrown.sim.ResidentsStage.Visit;
import cn.blockcrown.sim.KinPortrait;
import cn.blockcrown.sim.Realm;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyChapters.check;
import static cn.blockcrown.SurveyChapters.number;
import static cn.blockcrown.SurveyChapters.tab;
import static cn.blockcrown.SurveyFaces.read;

/** No relative, hit result or return page is injected. The fixture deposits
 * the player on a public street, then W crosses the actual house threshold.
 * Both endpoints independently check every projected child before use. */
final class SurveyResidents {
    private enum Step { STAGE, ENTER, APPROACH, OBSERVE, WALK, FRAME, USE, RETURN, END }
    private static final Visit[] ROUTE=Visit.values();
    private static Step step;
    private static String world;
    private static int index,age,stable,total,uses,walks,photos,cleaned,errors;
    private static int width,height,scale,fov;
    private static CameraType camera;
    private static boolean hide;
    private static Campaign previous;
    private static CompoundTag original;
    private static Door door;
    private static volatile List<Integer> projected;
    private static volatile boolean pending;
    private static volatile String fault;
    private static volatile int[] actors;
    private static boolean crossed;
    private static Visit visit(){return ROUTE[index];}
    private static void to(Step s){step=s;age=stable=0;}

    private record Door(Vec3 center,int dx,int dz){
        static Door of(Campaign c,int site){
            Realm.Home h=DoorstepStage.lot(c,site);var town=Realm.PLACES[site];
            return new Door(new Vec3(town.bx()+h.doorX()+.5,h.floor(),town.bz()+h.doorZ()+.5),
                h.turned()?0:h.depth(),h.turned()?h.depth():0);
        }
        Vec3 at(double d,double h,double side){return center.add(d*dx-side*dz,h,d*dz+side*dx);}
        double along(Vec3 p){return (p.x-center.x)*dx+(p.z-center.z)*dz;}
        double side(Vec3 p){return (p.z-center.z)*dx-(p.x-center.x)*dz;}
        boolean inside(Soldier s){
            double d=along(s.position());
            return d>=1.85&&d<=5.2&&Math.abs(side(s.position()))<3.1&&Math.abs(s.getY()-center.y)<.1;
        }
    }

    private static void server(Minecraft mc,Consumer<ServerPlayer> job){
        check(mc.hasSingleplayerServer()&&!pending,"no private server");
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var s=p.getServer();
                check(s!=null&&s.isSingleplayerOwner(p.getGameProfile())&&s.overworld().getSeed()==143748L&&
                    "residents".equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
                    s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world),
                    "outside disposable survey");
                job.accept(p);
            }catch(RuntimeException|AssertionError e){fault=e.toString();}
            finally{pending=false;}
        });
    }
    private static Battle battle(ServerPlayer p){
        try{
            var f=CampaignServer.class.getDeclaredField("FIELDS");f.setAccessible(true);
            return (Battle)((Map<?,?>)f.get(null)).get(p.getUUID());
        }catch(ReflectiveOperationException e){throw new AssertionError("field registry",e);}
    }
    private static void install(ServerPlayer p,Visit v){
        var s=p.getServer();
        check(p.level()==s.overworld()&&battle(p)==null&&!p.getPersistentData().contains(Battle.BACKUP),"still in field");
        if(index>0){
            var field=s.getLevel(Battle.DIM);
            check(field!=null,"lost dimension");
            for(int id:projected)check(field.getEntity(id)==null,"previous projection "+id);
            for(Entity e:field.getAllEntities())check(!(e instanceof Soldier a&&a.youngId()>=0)&&
                !e.getTags().contains("bc_residence"),"household residue "+e);
            cleaned++;
        }
        var old=CampaignData.get(p);
        check(old!=null&&old.state.seed==143748L&&old.state.paused&&old.state.battles==0&&
            old.state.encounter<0&&!old.state.mission.active()&&!old.state.residing(),"unexpected ledger");
        if(original==null){
            check(old.state.time==60&&old.state.household.houseSite()<0,"not a fresh campaign");
            original=old.save(new CompoundTag()).copy();
        }
        var data=CampaignData.load(v==null||v.fresh()?original.copy():old.save(new CompoundTag()));
        if(v!=null){
            ResidentsStage.next(data.state,v);
            data=CampaignData.load(data.save(new CompoundTag()));
            ResidentsStage.verify(data.state,v);
        }
        s.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
        check(CampaignData.get(p)==data,"wrong ledger");
        data.setDirty();Net.sendView(p,data.state,0);
    }
    private static Vec3 street(ServerPlayer p,FieldGround g,Soldier person){
        for(int[] d:new int[][]{{0,2},{-2,0},{2,0},{0,-2},{1,2},{-1,2},{2,1},{-2,1},{2,-1},{-2,-1},{1,-2},{-1,-2}}){
            Vec3 feet=g.exact(person.getBlockX()+d[0],person.getBlockZ()+d[1],true);
            if(feet==null||Math.abs(feet.y-person.getY())>1)continue;
            var box=p.getBoundingBox().move(feet.subtract(p.position()));
            if(!g.level.noCollision(p,box)||!g.level.getEntitiesOfClass(LivingEntity.class,box.inflate(.2),a->a!=p&&a.isAlive()).isEmpty())continue;
            Vec3 eye=feet.add(0,p.getEyeHeight(),0),end=person.getBoundingBox().getCenter();
            if(eye.distanceToSqr(end)>8.9)continue;
            if(g.level.clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS)
                return feet;
        }
        throw new AssertionError("no street approach "+person.position());
    }
    private static void approach(ServerPlayer p){
        check(p.level().dimension()==Battle.DIM,"not walking");
        var c=CampaignData.get(p).state;ResidentsStage.verify(c,visit());
        if(!visit().room())return;
        Vec3 out=door.at(-3,0,0);
        var g=new FieldGround(p.serverLevel(),c.seed);
        Vec3 feet=g.exact((int)Math.floor(out.x),(int)Math.floor(out.z),true);
        check(feet!=null&&Math.abs(feet.y-out.y)<=1&&p.level().noCollision(p,p.getBoundingBox().move(feet.subtract(p.position()))),
            "missing street "+out);
        p.teleportTo(feet.x,feet.y,feet.z);
    }
    private static void identity(Campaign c,Soldier person,int n){
        var face=KinPortrait.of(c,n);
        check(face!=null&&person.youngId()==n&&person.getName().getString().contains(face.name())&&
            person.face()==face.face()&&person.visage()==face.features()&&Math.abs(person.kinYouth()-face.youth())<.01&&
            person.isAlive()&&person.friendly()&&person.houseId()<0&&person.comrade()<0&&!person.isPassenger()&&
            (face.age()>=16||person.getMainHandItem().isEmpty()&&person.getOffhandItem().isEmpty()),
            "wrong young actor "+n+" "+person.getName().getString()+" "+person.visage()+" "+person.kinYouth()+" expected "+face);
    }
    private static void census(ServerPlayer p){
        var c=CampaignData.get(p).state;Visit v=visit();ResidentsStage.verify(c,v);
        check(Arrays.equals(c.troops,previous.troops)&&c.tales.seats()==previous.tales.seats(),"relative counted as combatant");
        var b=battle(p);var travel=read(b,"walk");
        var locals=(List<?>)read(travel,"locals");var road=(List<?>)read(travel,"retinue");var men=(List<?>)read(b,"men");
        List<Integer> ids=new ArrayList<>();
        int mask=0;boolean spouse=false;
        for(Entity e:p.serverLevel().getAllEntities()){
            if(e.getTags().contains("bc_residence"))ids.add(e.getId());
            if(!(e instanceof Soldier a))continue;
            int n=a.youngId();
            if(n<0&&a.houseId()!=0)continue;
            if(n<0){
                check(v.married()&&!spouse,"duplicate or absent spouse");spouse=true;
            }else{
                check(n<2&&(mask&(1<<n))==0&&(v.inside|v.outside)!=0&&a.getId()==actors[n],
                    "unknown, duplicate or stale child "+a);
                identity(c,a,n);mask|=1<<n;
                check(a.isInvulnerable()&&!men.contains(a)&&!a.level().getBlockCollisions(a,a.getBoundingBox()).iterator().hasNext(),
                    "combatant or blocked "+n);
            }
            boolean column=v==Visit.COLUMN;
            check(locals.contains(a)==!column&&road.contains(a)==column,"wrong unit list "+a);
            boolean room=n<0?v==Visit.FAMILY:(v.inside&(1<<n))!=0;
            check(door.inside(a)==room,"wrong address "+a.position());
            if(column)check(a.distanceToSqr(p)<14*14,"did not join company "+a.position());
            ids.add(a.getId());
        }
        check(mask==(v.inside|v.outside)&&spouse==v.married(),"server presence "+mask+" "+spouse);
        if(v==Visit.STREET){
            var g=new FieldGround(p.serverLevel(),c.seed);
            Vec3 at=street(p,g,(Soldier)p.serverLevel().getEntity(actors[0]));
            p.teleportTo(at.x,at.y,at.z);
        }
        projected=List.copyOf(ids);
        trace("RESIDENTS_CENSUS "+v+" town="+c.here+" children="+Arrays.toString(actors)+" spouse="+spouse+
            " indoor="+v.inside+" road="+(v==Visit.COLUMN)+" men="+c.count());
    }
    private static void stop(Minecraft mc){
        mc.options.keyUp.setDown(false);mc.options.keyJump.setDown(false);
        mc.options.keyRight.setDown(false);mc.options.keyLeft.setDown(false);
        mc.options.keyDown.setDown(false);mc.options.keySprint.setDown(false);
    }
    private static void aim(Minecraft mc,Vec3 point){
        Vec3 d=point.subtract(mc.player.getEyePosition());
        look(mc,(float)-Math.toDegrees(Math.atan2(d.x,d.z)),(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
    }
    private static void snap(String name){capture("residents-"+name);photos++;}
    private static Soldier child(Minecraft mc,int n){
        check(n>=0&&mc.level.getEntity(actors[n]) instanceof Soldier,"missing actor "+n);
        return (Soldier)mc.level.getEntity(actors[n]);
    }
    private static void observe(Minecraft mc){
        if(!live(mc)||age<24||!mc.player.onGround())return;
        Visit v=visit();
        if(v.room()){
            var at=mc.player.position();
            if(door.along(at)>-2.6||door.along(at)<-3.4||Math.abs(door.side(at))>.15)return;
            aim(mc,door.at(2,1.65,0));
        }
        int[] ids={-1,-1};
        int mask=0;Soldier parent=null;
        for(Entity e:mc.level.entitiesForRendering()){
            if(!(e instanceof Soldier s)||!s.isAlive())continue;
            int n=s.youngId();
            if(n<0){
                if(s.houseId()==0){check(parent==null&&v.married(),"stray parent");parent=s;}
                continue;
            }
            check(n<2&&ids[n]<0&&((v.inside|v.outside)&(1<<n))!=0,"extra child "+s);
            identity(previous,s,n);
            check(door.inside(s)==((v.inside&(1<<n))!=0),"unexpected room "+s.position());
            ids[n]=s.getId();mask|=1<<n;
        }
        if(age==60||age==240){
            trace("RESIDENTS_PENDING "+v+" seen="+mask+" parent="+(parent!=null)+" ground="+mc.player.onGround());
            server(mc,p->{
                var walk=read(battle(p),"walk");
                var c=CampaignData.get(p).state;
                trace("RESIDENTS_COLUMN status="+KinPortrait.where(c,0,number(walk,"settlement"))+
                    " site="+c.here+" ready="+c.household.travelling(0)+" retinue="+
                    ((List<?>)read(walk,"retinue")).stream().map(x->{
                        Soldier man=(Soldier)x;
                        return man.getId()+"/"+man.houseId()+"/"+man.youngId()+"/"+man.position();
                    }).toList());
            });
        }
        if(mask!=(v.inside|v.outside)||(parent!=null)!=v.married()){stable=0;return;}
        if(mask==3)check(!mc.level.getEntity(ids[0]).getBoundingBox().intersects(mc.level.getEntity(ids[1]).getBoundingBox()),
            "siblings overlap "+mc.level.getEntity(ids[0]).getBoundingBox()+" vs "+mc.level.getEntity(ids[1]).getBoundingBox());
        if(v==Visit.FAMILY)check(door.inside(parent)&&!parent.getBoundingBox().intersects(mc.level.getEntity(ids[0]).getBoundingBox()),
            "parent and child overlap "+parent.getBoundingBox()+" vs "+mc.level.getEntity(ids[0]).getBoundingBox());
        if(stable==0)for(int id:ids)if(id>=0)trace("RESIDENTS_SPACE "+v+" client="+mc.level.getEntity(id).getBoundingBox());
        if(++stable<10)return;
        actors=ids;crossed=false;
        server(mc,SurveyResidents::census);to(v.room()?Step.WALK:Step.FRAME);
    }

    private static void walk(Minecraft mc){
        if(!live(mc))return;
        var p=mc.player;
        double d=door.along(p.position());
        check(Math.abs(door.side(p.position()))<.23,"deflected at door "+p.position());
        aim(mc,door.at(5,1.60,0));
        if(d<1.6){
            mc.options.keyUp.setDown(true);
            // Silverpine is one block above its threshold. The second town's
            // street is one block below. Use the jump key at the actual rise.
            mc.options.keyJump.setDown(p.getY()<door.center.y-.55&&d>=-2.35);
            if(d>.55&&d<1.45)crossed=true;
            return;
        }
        stop(mc);
        if(!p.onGround()||p.getDeltaMovement().horizontalDistance()>.018)return;
        check(crossed&&d>=1.8&&d<3&&Math.abs(p.getY()-door.center.y)<.02,"did not walk inside "+p.position());
        walks++;
        trace("RESIDENTS_WALK "+visit()+" ticks="+age+" feet="+p.position()+" depth="+d);
        server(mc,hero->{
            check(hero.level().dimension()==Battle.DIM&&door.along(hero.position())>=1.6&&
                Math.abs(hero.getY()-door.center.y)<.02&&hero.onGround(),"server did not see the crossing");
            var feet=BlockPos.containing(hero.position());
            check(hero.level().getBlockState(feet.below()).is(Blocks.SPRUCE_PLANKS),"not on the household floor");
        });
        to(Step.FRAME);
    }
    private static Vec3 focus(Soldier s){
        return s.position().add(0,s.getBbHeight()*.61,0);
    }
    private static void frame(Minecraft mc){
        if(!live(mc)||age<4)return;
        Visit v=visit();
        boolean group=v.inside==3||v==Visit.FAMILY;
        int f=group?102:73;
        if(mc.options.fov().get()!=f)mc.options.fov().set(f);
        int mask=v.inside|v.outside;
        if(group||mask==0)aim(mc,door.at(3.38,1.16,0));
        else aim(mc,focus(child(mc,(mask&1)!=0?0:1)));
        if(age<18)return;
        snap(v.name().toLowerCase(java.util.Locale.ROOT));
        mc.options.hideGui=false;
        if(v.click>=0)to(Step.USE);
        else{Net.send("open",0,0);to(Step.RETURN);}
    }
    private static void use(Minecraft mc){
        if(!live(mc))return;
        if(mc.options.fov().get()!=73)mc.options.fov().set(73);
        var subject=child(mc,visit().click);
        aim(mc,focus(subject));
        if(!(mc.hitResult instanceof EntityHitResult h&&h.getEntity()==subject)){stable=0;return;}
        if(++stable<9)return;
        check(!mc.options.keyUse.isUnbound()&&!mc.player.isShiftKeyDown()&&mc.player.hasLineOfSight(subject)&&
            h.getLocation().distanceToSqr(mc.player.getEyePosition())<=9,"not a normal use");
        if(visit()==Visit.SIBLINGS)snap("younger");
        KeyMapping.click(mc.options.keyUse.getKey());uses++;
        trace("RESIDENTS_USE "+visit()+" entity="+subject.getId()+" page="+visit().page()+
            " index="+subject.youngId()+" youth="+subject.kinYouth());
        to(Step.RETURN);
    }
    private static void returned(Minecraft mc,CampaignScreen map){
        if(map==null||mc.player.level().dimension()!=Level.OVERWORLD||++stable<10)return;
        var c=(Campaign)read(map,"c");
        ResidentsStage.verify(c,visit());
        check(c.paused&&c.gold==previous.gold&&c.time>=previous.time&&c.day()==previous.day(),"unexpected charge or clock");
        int page=visit().page();
        if(page!=0){
            Object court=read(map,"court"),council=read(court,"council");
            check(tab(map,"REALM")&&number(court,"landPage")==3&&number(council,"section")==Council.HOMES&&
                Integer.valueOf(page).equals(read(council,"selected"))&&"LETTER".equals(read(council,"view").toString()),
                "wrong right-click destination "+read(map,"tab")+"/"+read(council,"selected"));
            var sheet=Council.page(c,page);
            check(sheet!=null&&sheet.place()==visit().site,"wrong town on page");
            var expected=KinPortrait.of(c,visit().click);
            check(expected.equals(KinPortrait.of(previous,visit().click))&&sheet.title().equals(expected.name()),
                "identity changed at return");
            if(visit()==Visit.HOME){
                var actor=(Soldier)read("ConversationActor","current");
                check(actor!=null&&actor.kinPreview()&&actor.getId()==Soldier.KIN_PREVIEW&&
                    actor.visage()==expected.features()&&actor.face()==expected.face()&&
                    Math.abs(actor.kinYouth()-expected.youth())<.01,"wrong portrait after entering from house");
            }
            if(visit()==Visit.HOME||visit()==Visit.SIBLINGS)snap("page-"+page);
        }
        index++;to(Step.STAGE);
    }
    private static void resize(Minecraft mc,int x,int y,int scale){
        var w=mc.getWindow();
        if(w.getWidth()==x&&w.getHeight()==y&&mc.options.guiScale().get()==scale)return;
        w.setWidth(x);w.setHeight(y);mc.options.guiScale().set(scale);mc.resizeDisplay();
    }
    private static void reset(Minecraft mc){
        world=scratch;original=null;previous=null;projected=List.of();
        total=index=photos=uses=walks=errors=cleaned=0;pending=false;fault=null;
        camera=mc.options.getCameraType();hide=mc.options.hideGui;fov=mc.options.fov().get();
        width=mc.getWindow().getWidth();height=mc.getWindow().getHeight();scale=mc.options.guiScale().get();
        mc.options.setCameraType(CameraType.FIRST_PERSON);resize(mc,1440,900,2);stop(mc);
        to(Step.STAGE);
    }
    private static void finish(Minecraft mc){
        stop(mc);mc.options.hideGui=hide;mc.options.setCameraType(camera);mc.options.fov().set(fov);
        resize(mc,width,height,scale);
        trace("RESIDENTS_END errors="+errors+" visits="+index+" walks="+walks+" uses="+uses+" cleanups="+cleaned+
            " photos="+photos+" ticks="+total);
        previous=null;original=null;projected=List.of();Survey.complete(mc);
    }
    static void tick(Minecraft mc){
        if(!scratch.equals(world))reset(mc);
        total++;age++;
        try{
            check(fault==null,fault);
            check(age<350&&total<2600,"timeout");
            if(mc.getOverlay()!=null||mc.player==null||pending)return;
            var map=mc.screen instanceof CampaignScreen m?m:null;
            switch(step){
                case STAGE->{
                    if(map==null||age<6)return;
                    previous=(Campaign)read(map,"c");
                    Visit v=index<ROUTE.length?visit():null;
                    server(mc,p->install(p,v));to(v==null?Step.END:Step.ENTER);
                }
                case ENTER->{
                    if(age<6||map==null||read(map,"c")==previous)return;
                    previous=(Campaign)read(map,"c");
                    ResidentsStage.verify(previous,visit());
                    door=Door.of(previous,visit().site);
                    mc.options.fov().set(73);
                    Net.send("enter",0,0);to(Step.APPROACH);
                }
                case APPROACH->{
                    if(!live(mc)||age<22)return;
                    stop(mc);mc.options.hideGui=true;
                    server(mc,SurveyResidents::approach);to(Step.OBSERVE);
                }
                case OBSERVE->observe(mc);
                case WALK->walk(mc);
                case FRAME->frame(mc);
                case USE->use(mc);
                case RETURN->returned(mc,map);
                case END->{
                    if(age<6||map==null||read(map,"c")==previous)return;
                    Campaign c=(Campaign)read(map,"c");
                    check(c.here==0&&c.time==60&&c.household.houseSite()<0&&c.household.partner()<0&&
                        walks==6&&uses==4&&cleaned==ROUTE.length&&photos==11,"incomplete route");
                    finish(mc);
                }
            }
        }catch(AssertionError|RuntimeException e){
            errors++;trace("RESIDENTS_ERROR phase="+step+" index="+index+" age="+age+" pos="+
                (mc.player==null?"-":mc.player.position())+" hit="+mc.hitResult+" "+e);
            e.printStackTrace();finish(mc);
        }
    }
}
