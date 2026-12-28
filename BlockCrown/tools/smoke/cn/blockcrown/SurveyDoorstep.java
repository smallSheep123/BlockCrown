package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.DoorstepStage;
import cn.blockcrown.sim.DoorstepStage.Visit;
import cn.blockcrown.sim.FamilyPages;
import cn.blockcrown.sim.Realm;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyChapters.check;
import static cn.blockcrown.SurveyChapters.number;
import static cn.blockcrown.SurveyChapters.tab;
import static cn.blockcrown.SurveyFaces.read;

/** The title and the invitation are signed via the ordinary campaign command
 * (SurveyHomestead covers clicking their forms). No fake visitor, sign,
 * hit-result or return-page call. The only relocation in the field puts
 * the test player on the street, outside the real threshold. */
final class SurveyDoorstep {
    private enum Step { STAGE, ENTER, STREET, TRACK, FRONT, WALK, ROOM, USE, RETURN, END }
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
    private static int plate,target,partner;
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
        AABB frontage(){return new AABB(at(0,3,0),at(0,4,0)).inflate(1.03);}
        void inspect(Level level){
            // The home is already there before purchase and must still be
            // there after exchange. A floating sign alone is not a home.
            for(int i=1;i<=4;i++){
                var p=BlockPos.containing(at(i,0,0));
                check(level.getBlockState(p.below()).is(Blocks.SPRUCE_PLANKS),"missing floor "+p);
                for(int y=0;y<2;y++)check(level.getBlockState(p.above(y)).getCollisionShape(level,p.above(y)).isEmpty(),
                    "door blocked "+p.above(y));
            }
            for(int side:new int[]{-1,1}){
                var jamb=BlockPos.containing(at(1,0,side));
                check(!level.getBlockState(jamb).getCollisionShape(level,jamb).isEmpty(),"missing wall "+jamb);
            }
            check(!level.getBlockState(BlockPos.containing(at(1,3,0))).isAir()&&
                level.getBlockState(BlockPos.containing(at(5,0,0))).is(Blocks.CRAFTING_TABLE),"wrong room "+center);
        }
    }

    private static void server(Minecraft mc,Consumer<ServerPlayer> job){
        check(mc.hasSingleplayerServer()&&!pending,"no private server");
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var s=p.getServer();
                check(s!=null&&s.isSingleplayerOwner(p.getGameProfile())&&s.overworld().getSeed()==143748L&&
                    "doorstep".equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
                    s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world),
                    "outside disposable survey");
                job.accept(p);
            }catch(RuntimeException|AssertionError e){fault=e.toString();}
            finally{pending=false;}
        });
    }
    private static void install(ServerPlayer p,Visit v){
        var s=p.getServer();
        check(p.level()==s.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"visit not closed");
        if(index>0){
            var field=s.getLevel(Battle.DIM);
            check(field!=null,"lost dimension");
            for(int id:projected)check(field.getEntity(id)==null,"left behind "+id);
            for(var e:field.getAllEntities())check(!e.getTags().contains("bc_residence"),"residual sign "+e);
            cleaned++;
        }
        var old=CampaignData.get(p);
        check(old!=null&&old.state.seed==143748L&&old.state.paused&&old.state.battles==0&&
            old.state.encounter<0&&!old.state.mission.active()&&!old.state.residing(),"unexpected ledger");
        if(original==null){
            check(old.state.time==60&&old.state.household.houseSite()<0,"not a fresh campaign");
            original=old.save(new CompoundTag()).copy();
        }
        var data=CampaignData.load(v==null?original.copy():old.save(new CompoundTag()));
        if(v!=null){
            DoorstepStage.next(data.state,v);
            data=CampaignData.load(data.save(new CompoundTag()));
            DoorstepStage.verify(data.state,v);
        }
        s.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
        check(CampaignData.get(p)==data,"could not mount ledger");
        data.setDirty();Net.sendView(p,data.state,0);
    }
    private static void position(ServerPlayer p){
        check(p.level().dimension()==Battle.DIM,"not in the field");
        var c=CampaignData.get(p).state;DoorstepStage.verify(c,visit());
        door.inspect(p.level());
        Vec3 stop=door.at(visit()==Visit.OWNER?-2:-3,0,0);
        Vec3 street=new FieldGround(p.serverLevel(),c.seed).exact((int)Math.floor(stop.x),(int)Math.floor(stop.z),true);
        check(street!=null&&Math.abs(street.y-stop.y)<=1&&p.level().noCollision(p,p.getBoundingBox().move(street.subtract(p.position()))),
            "no clear approach "+stop);
        p.teleportTo(street.x,street.y,street.z);
    }
    private static void confirm(ServerPlayer p){
        var level=p.serverLevel();var v=visit();
        List<Integer> ids=new ArrayList<>();
        for(Entity e:level.getAllEntities())if(e.getTags().contains("bc_residence")){
            check(e.isAlive()&&door.frontage().contains(e.position()),"stray house decoration "+e);
            ids.add(e.getId());
        }
        check(ids.size()==(v.marked()?5:0)&&(!v.marked()||ids.contains(plate)&&ids.contains(target)),
            "decoration count "+ids);
        if(v.resident)ids.add(partner);
        projected=List.copyOf(ids);
        trace("DOORSTEP_LOT "+v+" anchor="+door.center+" sign="+plate+" use="+target+" partner="+partner);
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
    private static void snap(String name){capture("doorstep-"+name);photos++;}
    private static void track(Minecraft mc){
        if(!live(mc)||age<5)return;
        var at=mc.player.position();
        if(door.along(at)>-1.7||door.along(at)<-3.6||Math.abs(door.side(at))>.12||!mc.player.onGround())return;
        aim(mc,door.at(1,2.2,0));
        if(age<30)return;
        door.inspect(mc.level);
        var signs=mc.level.getEntitiesOfClass(Display.TextDisplay.class,door.frontage());
        var clicks=mc.level.getEntitiesOfClass(Interaction.class,door.frontage());
        var s=mc.level.getEntitiesOfClass(Soldier.class,door.frontage().inflate(45),a->a.isAlive()&&a.houseId()==0);
        check(signs.size()<2&&clicks.size()<2&&s.size()<2,"duplicate projections");
        check(signs.size()<=(visit().marked()?1:0)&&clicks.size()<=(visit().marked()?1:0)&&
            s.size()<=(visit().resident?1:0),"premature or stale household "+visit());
        plate=target=partner=-1;
        if(visit().marked()){
            if(signs.isEmpty()||clicks.isEmpty()||signs.get(0).textRenderState()==null)return;
            var sign=signs.get(0);var use=clicks.get(0);
            String shown=sign.textRenderState().text().getString();
            check(!shown.isBlank()&&shown.equals(previous.household.plaque())&&use.isPickable()&&
                use.getBoundingBox().contains(sign.position())&&use.getBoundingBox().minY>door.center.y+2,
                "invalid sign or obstructed door "+shown+" "+use.getBoundingBox());
            plate=sign.getId();target=use.getId();
        }
        if(visit().resident){
            if(s.isEmpty())return;
            Soldier actor=s.get(0);
            double d=door.along(actor.position()),side=Math.abs(door.side(actor.position()));
            check(actor.face()==48&&actor.occupation()==6&&actor.friendly()&&!actor.isPassenger()&&
                d>=1.9&&d<=5.1&&side>=1&&side<=2.65&&Math.abs(actor.getY()-door.center.y)<.03&&
                !mc.level.getBlockCollisions(actor,actor.getBoundingBox()).iterator().hasNext(),"not inside "+actor.position());
            partner=actor.getId();
        }
        if(++stable<6)return;
        server(mc,SurveyDoorstep::confirm);to(Step.FRONT);
    }
    private static void front(Minecraft mc){
        if(!live(mc))return;
        var v=visit();
        aim(mc,door.at(.5,v==Visit.OWNER?3.36:2.2,0));
        if(age<14)return;
        if(v==Visit.OWNER){
            snap("deed");mc.options.hideGui=false;to(Step.USE);return;
        }
        if(v==Visit.VACANT||v==Visit.APART||v==Visit.FORMER)snap(v.name().toLowerCase(java.util.Locale.ROOT));
        crossed=false;to(Step.WALK);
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
        trace("DOORSTEP_WALK "+visit()+" ticks="+age+" feet="+p.position()+" depth="+d);
        server(mc,hero->{
            check(hero.level().dimension()==Battle.DIM&&door.along(hero.position())>=1.6&&
                Math.abs(hero.getY()-door.center.y)<.02&&hero.onGround(),"server did not see the crossing");
            door.inspect(hero.level());
        });
        to(Step.ROOM);
    }
    private static void room(Minecraft mc){
        if(!live(mc))return;
        if(partner>=0){
            if(!(mc.level.getEntity(partner) instanceof Soldier actor))throw new AssertionError("lost partner");
            var p=mc.player;
            double dist=p.position().subtract(actor.position()).horizontalDistance();
            check(dist<3&&dist>1&&p.hasLineOfSight(actor),"resident inaccessible "+dist);
            int f=Math.min(85,Math.max(58,(int)Math.ceil(130*Math.atan(1.14/dist))));
            if(mc.options.fov().get()!=f)mc.options.fov().set(f);
            aim(mc,actor.position().add(0,1.13,0));
            if(age<18)return;
            snap(visit()==Visit.TOGETHER?"together":"new-house");
            mc.options.hideGui=false;to(Step.USE);
        }else{
            aim(mc,door.at(5,1.24,0));
            if(age<12)return;
            if(visit()==Visit.APART)snap("empty-room");
            mc.options.hideGui=false;Net.send("open",0,0);to(Step.RETURN);
        }
    }
    private static void use(Minecraft mc){
        if(!live(mc))return;
        boolean person=partner>=0;
        Entity subject=mc.level.getEntity(person?partner:target);
        check(subject!=null&&subject.isAlive(),"missing click target");
        aim(mc,person?subject.position().add(0,1.14,0):subject.getBoundingBox().getCenter());
        if(!(mc.hitResult instanceof EntityHitResult h&&h.getEntity()==subject)){stable=0;return;}
        if(++stable<6)return;
        check(!mc.options.keyUse.isUnbound()&&!mc.player.isShiftKeyDown()&&
            h.getLocation().distanceToSqr(mc.player.getEyePosition())<=9,"not a normal use");
        KeyMapping.click(mc.options.keyUse.getKey());uses++;
        trace("DOORSTEP_USE "+visit()+" entity="+subject.getId()+" page="+visit().page());
        to(Step.RETURN);
    }

    private static void returned(Minecraft mc,CampaignScreen map){
        if(map==null||mc.player.level().dimension()!=Level.OVERWORLD||++stable<10)return;
        var c=(Campaign)read(map,"c");
        DoorstepStage.verify(c,visit());
        check(c.paused&&c.gold==previous.gold&&c.time>=previous.time&&c.day()==previous.day(),"unexpected charge or clock");
        int page=visit().page();
        if(page!=0){
            Object court=read(map,"court"),council=read(court,"council");
            check(tab(map,"REALM")&&number(court,"landPage")==3&&number(council,"section")==Council.personalSection(page)&&
                Integer.valueOf(page).equals(read(council,"selected"))&&"LETTER".equals(read(council,"view").toString()),
                "wrong right-click destination "+read(map,"tab")+"/"+read(council,"selected"));
            var sheet=Council.page(c,page);
            check(sheet!=null&&sheet.place()==visit().site,"wrong town on page");
            if(page==FamilyPages.HOME_LIFE){
                var actor=(Soldier)read("ConversationActor","current");
                check(sheet.speaker()==24&&actor!=null&&actor.getId()<0&&actor.houseId()==0&&actor.face()==48,
                    "spouse replaced by another portrait");
            }
            if(visit()!=Visit.MOVED)snap("page-"+page);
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
        trace("DOORSTEP_END errors="+errors+" visits="+index+" walks="+walks+" uses="+uses+" cleanups="+cleaned+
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
                    DoorstepStage.verify(previous,visit());
                    door=Door.of(previous,visit().site);
                    mc.options.fov().set(visit()==Visit.OWNER?63:73);
                    Net.send("enter",0,0);to(Step.STREET);
                }
                case STREET->{
                    if(!live(mc)||age<22)return;
                    stop(mc);mc.options.hideGui=true;
                    server(mc,SurveyDoorstep::position);to(Step.TRACK);
                }
                case TRACK->track(mc);
                case FRONT->front(mc);
                case WALK->walk(mc);
                case ROOM->room(mc);
                case USE->use(mc);
                case RETURN->returned(mc,map);
                case END->{
                    if(age<6||map==null||read(map,"c")==previous)return;
                    Campaign c=(Campaign)read(map,"c");
                    check(c.here==0&&c.time==60&&c.household.houseSite()<0&&c.household.partner()<0&&
                        walks==5&&uses==3&&cleaned==ROUTE.length&&photos>=8,"incomplete route");
                    finish(mc);
                }
            }
        }catch(AssertionError|RuntimeException e){
            errors++;trace("DOORSTEP_ERROR phase="+step+" index="+index+" age="+age+" pos="+
                (mc.player==null?"-":mc.player.position())+" hit="+mc.hitResult+" "+e);
            e.printStackTrace();finish(mc);
        }
    }
}
