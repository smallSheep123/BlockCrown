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
import static cn.blockcrown.sim.KinStage.*;
import static org.lwjgl.glfw.GLFW.*;

/** Developer world only. Photograph the real actors through the field and P
 * rendering paths. Never install a Soldier, synthesize a reply or open a page
 * from the fixture. A use-key click on the tracked entity must do that. */
final class SurveyKin {
    private record Visit(String tag,int id,int dress,boolean thread,boolean tiny){}
    private static final boolean CORE=Boolean.getBoolean("blockcrown.kin.core");
    private static final Visit[] VISITS=CORE?new Visit[]{
        new Visit("0",0,EVERYDAY,false,true),new Visit("3",3,EVERYDAY,false,false),
        new Visit("wedding",0,WEDDING,true,true),new Visit("silver",3,WEDDING,false,false),
        new Visit("road",0,TRAVEL,false,false),new Visit("home",3,AT_HOME,false,false),
        new Visit("held",3,HELD,false,false)
    }:new Visit[]{
        new Visit("0",0,EVERYDAY,false,false),new Visit("1",1,EVERYDAY,false,false),
        new Visit("2",2,EVERYDAY,false,true),new Visit("3",3,EVERYDAY,false,false),
        new Visit("4",4,EVERYDAY,false,false),new Visit("5",5,EVERYDAY,false,false),
        new Visit("6",6,EVERYDAY,false,false),new Visit("7",7,EVERYDAY,false,false),
        new Visit("wedding",0,WEDDING,true,true),new Visit("silver",2,WEDDING,false,false),
        new Visit("road",7,TRAVEL,false,false),new Visit("home",4,AT_HOME,false,false),
        new Visit("ashes",0,EVERYDAY,false,false),
            new Visit("held",6,HELD,false,false)
    };
    private record Appearance(int face,int flag,int style,Item prop){
        static Appearance of(Soldier s){return new Appearance(s.face(),s.side(),s.houseStyle(),s.getMainHandItem().getItem());}
    }
    private enum Step { START,ENTER,TRACK,POSE,GREET,CLICK,PORTRAIT,TINY,SERIF,OPEN_BOOK,FAMILY,TURN,INDEX,RETURN,FINAL }
    private static String world;
    private static Step step;
    private static int index,age,total,stable,target,photos,heard,clicks,portraits,saves,errors;
    private static boolean capturedGui,oldGui,oldSerif;
    private static int width,height,guiScale,fov,turns;
    private static CameraType oldCamera;
    private static Appearance appearance;
    private static Campaign previous;
    private static CompoundTag opening;
    private static volatile boolean pending;
    private static volatile String fault;
    private static volatile String expected;
    private static volatile int stand;
    private static Visit visit(){return VISITS[index];}
    private static void next(Step s){step=s;age=stable=0;}
    private static void resize(Minecraft mc,int x,int y,int scale){
        var w=mc.getWindow();
        if(w.getWidth()==x&&w.getHeight()==y&&mc.options.guiScale().get()==scale)return;
        w.setWidth(x);w.setHeight(y);mc.options.guiScale().set(scale);mc.resizeDisplay();
    }
    private static void snap(String suffix){
        var buffer=Minecraft.getInstance().getMainRenderTarget();
        boolean tiny=suffix.startsWith("tiny");
        check(buffer.width==(tiny?640:1440)&&buffer.height==(tiny?480:900),"wrong capture size "+buffer.width+"x"+buffer.height);
        capture((CORE?"kin-core-":"kin-")+visit().tag()+"-"+suffix);photos++;
    }
    private static void reset(){
        world=scratch;index=total=stable=photos=heard=clicks=portraits=saves=errors=turns=0;target=stand=-1;
        pending=capturedGui=false;fault=expected=null;appearance=null;previous=null;opening=null;
        next(Step.START);
    }
    private static void start(Minecraft mc,CampaignScreen map){
        if(!capturedGui){
            oldCamera=mc.options.getCameraType();oldGui=mc.options.hideGui;oldSerif=serif();
            width=mc.getWindow().getWidth();height=mc.getWindow().getHeight();
            guiScale=mc.options.guiScale().get();fov=mc.options.fov().get();capturedGui=true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.fov().set(55);
        }
        if(serif())press(map,GLFW_KEY_F7);
        resize(mc,1440,900,2);
        previous=(Campaign)read(map,"c");appearance=null;stand=target=-1;
        Visit v=visit();server(mc,p->stage(p,v));next(Step.ENTER);
    }

    private static void server(Minecraft mc,Consumer<ServerPlayer> work){
        check(mc.hasSingleplayerServer(),"not a local survey");
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var server=p.getServer();
                check(server!=null&&"kin".equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
                    server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    server.overworld().getSeed()==143748L&&server.isSingleplayerOwner(p.getGameProfile()),"not a scratch world");
                work.accept(p);
            }catch(RuntimeException|AssertionError e){fault=e.toString();}
            finally{pending=false;}
        });
    }
    private static void stage(ServerPlayer p,Visit v){
        check(p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"still in a visit");
        var storage=p.getServer().overworld().getDataStorage();
        var key="blockcrown_"+p.getStringUUID();
        var data=CampaignData.get(p);
        check(storage.get(CampaignData::load,key)==data&&data.state.seed==143748L&&data.state.battles==0&&
            data.state.paused&&data.state.encounter<0,"unexpected campaign");
        if(opening==null)opening=data.save(new CompoundTag());
        var restored=CampaignData.load(opening.copy());
        if(v!=null){
            int id=v.id();var c=restored.state;
            arrange(c,id,v.dress(),v.thread());
            if(v.tag().equals("ashes"))ashes(c,id);
            var h=c.household;
            int flag=h.side(c,id),style=Soldier.houseStyle(c,id);
            expected=h.greeting(c,id);
            if(v.dress()!=HELD)check(!expected.isBlank()&&expected.length()<=120,"empty or oversized greeting "+v);
            if(v.tag().equals("ashes"))check(Household.serious(id,expected),"ashes voice not registered");
            restored=CampaignData.load(restored.save(new CompoundTag()));
            var copy=restored.state;
            check(copy.here==c.here&&copy.household.place(copy,id)==h.place(c,id)&&
                copy.household.present(copy,id)==(v.dress()!=HELD)&&copy.household.side(copy,id)==flag&&
                copy.household.greeting(copy,id).equals(expected)&&Soldier.houseStyle(copy,id)==style,"save lost the actor "+v);
            saves++;
            trace("KIN_STAGE "+v.tag()+" face="+(48+id)+" site="+copy.here+" style="+style+" flag="+flag);
        }else check(restored.state.household.partner()<0,"opening not restored");
        storage.set(key,restored);restored.setDirty();Net.sendView(p,restored.state,0);
    }
    private static boolean clear(ServerPlayer p,Vec3 from,Vec3 to){
        return p.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p))
            .getType()==HitResult.Type.MISS;
    }
    private static void approach(ServerPlayer p,int entity){
        check(p.level().dimension()==Battle.DIM,"not in the field");
        var c=CampaignData.get(p).state;
        var s=(Soldier)p.level().getEntity(entity);
        check(s!=null&&s.isAlive()&&s.houseId()==visit().id()&&c.household.present(c,s.houseId()),"actor disappeared");
        stand=approachActor(p,s)?1:0;
    }
    static boolean approachActor(ServerPlayer p,Soldier s){
        var floor=new FieldGround(p.serverLevel(),CampaignData.get(p).state.seed);
        // Keep the actor at its real station. Prefer the side facing the street,
        // a diagonal camera move and level ground. Leave room above the topknot.
        Vec3 best=null;double score=Double.POSITIVE_INFINITY;
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++){
            int d=x*x+z*z;
            if(d<4||d>10)continue;
            var at=floor.exact(s.getBlockX()+x,s.getBlockZ()+z,true);
            // Check the player's own volume. There is no mount to fit under a shop awning.
            if(at==null||Math.abs(at.y-s.getY())>1.01||
                !p.level().noCollision(p,p.getBoundingBox().move(at.subtract(p.position()))))continue;
            var eye=at.add(0,p.getEyeHeight(),0);
            if(!clear(p,eye,s.getEyePosition())||!clear(p,eye,s.position().add(0,.24,0)))continue;
            Vec3 aim=s.position().add(0,1.04,0);
            var box=new AABB(eye,aim).inflate(.35);
            if(!p.level().getEntitiesOfClass(LivingEntity.class,box,a->a!=p&&a!=s&&
                a.getBoundingBox().inflate(.1).clip(eye,aim).isPresent()).isEmpty())continue;
            double cost=Math.abs(Math.sqrt(d)-2.83)*12+Math.abs(at.y-s.getY())*5+at.distanceTo(p.position());
            if(cost<score){score=cost;best=at;}
        }
        if(best!=null)p.teleportTo(best.x,best.y,best.z);
        return best!=null;
    }
    private static Item prop(int i){
        return switch(i){
            case 0->Items.FEATHER;case 1->Items.AIR;case 2->Items.LANTERN;case 3->Items.IRON_SWORD;
            case 4->Items.BOWL;case 5->Items.PAPER;case 6->Items.WOODEN_SHOVEL;case 7->Items.GOAT_HORN;
            default->throw new AssertionError(i);
        };
    }
    private static void verify(Soldier s,boolean detached){
        int id=visit().id(),dress=visit().dress();
        int flags=dress|(dress==TRAVEL||dress==AT_HOME?4:0)|(visit().thread()?8:0);
        Item item=dress==EVERYDAY||dress==TRAVEL?prop(id):Items.AIR;
        check(s.face()==48+id&&s.houseId()==id&&s.houseStyle()==flags&&s.occupation()==6&&
            s.comrade()==-1&&s.visage()==0&&s.friendly()&&!s.captain()&&!s.isLeftHanded()&&
            s.getMainHandItem().getItem()==item&&s.getOffhandItem().isEmpty(),"bad attire "+Appearance.of(s));
        if(detached)check(s.getId()==-16600-id&&Appearance.of(s).equals(appearance)&&!s.isAddedToWorld(),"detached mismatch");
        else{
            String label=s.getName().getString();
            check(s.getId()>0&&label.contains(Household.name(id))&&
                label.contains(Household.trade(id))==(dress==EVERYDAY),"wrong name or job "+label);
        }
    }
    private static void reattach(Minecraft mc,Soldier s){
        var values=s.getEntityData().getNonDefaultValues();
        check(values!=null,"no actor metadata");
        // Reproduce a tracker resync without adding this copy to a level.
        // Items are delivered separately and checked on the live actor.
        Soldier copy=new Soldier(BlockCrown.SOLDIER.get(),mc.level);
        copy.getEntityData().assignValues(values);
        check(copy.face()==s.face()&&copy.houseStyle()==s.houseStyle()&&copy.side()==s.side()&&
            copy.occupation()==6&&copy.comrade()<0&&copy.friendly()&&!copy.equipped()&&!copy.captain(),
            "metadata changed identity");
    }
    private static void track(Minecraft mc){
        if(!live(mc)||age<14)return;
        int id=visit().id();
        var near=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(48),LivingEntity::isAlive);
        check(near.stream().noneMatch(s->s.houseId()>=0&&s.houseId()!=id),"residual actor");
        var list=near.stream().filter(s->s.houseId()==id).toList();
        if(visit().dress()==HELD){
            check(list.isEmpty(),"prisoner present in street");
            if(age<52||near.stream().noneMatch(s->s.occupation()==4))return;
            trace("KIN_ABSENT id="+id+" residents="+near.size());
            Net.send("open",0,0);next(Step.OPEN_BOOK);return;
        }
        if(list.isEmpty())return;
        check(list.size()==1,"duplicate actor");
        var s=list.get(0);target=s.getId();
        // Equipment and tracked metadata can arrive one packet apart.
        if(age<45&&(visit().dress()==EVERYDAY||visit().dress()==TRAVEL)&&s.getMainHandItem().getItem()!=prop(id))return;
        verify(s,false);reattach(mc,s);appearance=Appearance.of(s);
        mc.options.hideGui=true;
        server(mc,p->approach(p,s.getId()));next(Step.POSE);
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
    private static void pose(Minecraft mc){
        Soldier s=aim(mc);
        if(s==null||stable<16)return;
        verify(s,false);
        double distance=Math.sqrt(s.distanceToSqr(mc.player));
        trace("KIN_STREET actor="+target+" gap="+distance+" station="+stand+" appearance="+appearance);
        snap("field");
        mc.options.hideGui=false;
        Net.send("greet",Courtesy.SALUTE,0);next(Step.GREET);
    }
    private static void greet(Minecraft mc){
        Soldier s=aim(mc);
        if(s==null||!ClientEvents.heard(target,expected))return;
        // Reply travels immediately, action metadata at the next tracker tick.
        boolean tense=Household.serious(visit().id(),expected);
        if(s.gesture()!=(tense?Motion.COMFORT:Soldier.speechMotion(expected))){
            check(age<45,"no gesture on reply");return;
        }
        if(stable<12||s.tickCount-s.motionStart<8)return;
        check(!expected.contains("伤")||s.gesture()==Motion.COMFORT,"wrong tone for injury");
        if(tense)check((boolean)SurveyFaces.read(SurveyFaces.read("FieldReply","current"),"quiet"),"family concern lost in caption");
        trace("KIN_HEARD id="+visit().id()+" age="+age+" gesture="+s.gesture()+" words="+expected);
        snap("greet");heard++;next(Step.CLICK);
    }
    private static void click(Minecraft mc){
        Soldier s=aim(mc);
        if(s==null||stable<4)return;
        check(!mc.options.keyUse.isUnbound()&&!mc.player.isShiftKeyDown(),"use unavailable");
        verify(s,false);
        KeyMapping.click(mc.options.keyUse.getKey());clicks++;next(Step.PORTRAIT);
    }
    private static void portrait(Minecraft mc,CampaignScreen map){
        // The world transition can take longer than ten ticks. Count frames
        // only once the returned page has had a chance to draw its actor.
        if(++stable<10)return;
        if(step==Step.PORTRAIT&&visit().dress()==WEDDING&&tab(map,"REALM")){
            // Right-clicking at an actual reception opens the vows first.
            check(number(read(read(map,"court"),"council"),"selected")==720,"wrong ceremony page");
            trace("KIN_RECEPTION id="+visit().id()+" page=720");
            map.showPage(710+visit().id());stable=0;return;
        }
        check(tab(map,"PEOPLE"),"not on P");
        var actor=(Soldier)read("ConversationActor","current");
        check(actor!=null&&actor.level()==mc.level,"no portrait");
        verify(actor,true);
        check(number("ConversationPortrait","lastFace")==actor.face()&&read("VisageLook","preview")==null,"stale face animation");
        var c=(Campaign)read(map,"c");
        int id=visit().id();
        checkPage(map,id);controls(map);
        var document=Council.page(c,710+id);
        check(document!=null&&document.speaker()==24+id&&
            ((String)read("ConversationPortrait","sentence")).startsWith(expected),"wrong live speech for "+id);
        if(visit().tag().equals("ashes"))check((boolean)read("ConversationPortrait","serious"),"lost ashes tone on P");
        check(c.household.present(c,id)&&c.household.side(c,id)==actor.side()&&Soldier.houseStyle(c,id)==actor.houseStyle(),
            "page snapshot mismatch");
        boolean tiny=step!=Step.PORTRAIT;
        check(map.width==(tiny?320:720)&&map.height==(tiny?240:450)&&serif()==(step==Step.SERIF),"unexpected viewport");
        trace("KIN_PORTRAIT id="+id+" width="+map.width+" serif="+serif()+" face="+actor.face()+" style="+actor.houseStyle());
        snap(tiny?serif()?"tiny-serif":"tiny":"portrait");portraits++;
        if(!tiny&&visit().tiny()){
            resize(mc,640,480,2);next(Step.TINY);return;
        }
        if(step==Step.TINY){press(map,GLFW_KEY_F7);next(Step.SERIF);return;}
        if(serif())press(map,GLFW_KEY_F7);
        resize(mc,1440,900,2);next(Step.RETURN);
    }
    private static void checkPage(CampaignScreen map,int id){
        var people=read(map,"people");
        check(tab(map,"PEOPLE")&&(boolean)read(people,"family")&&!(boolean)read(people,"index")&&
            !(boolean)read(people,"nobles")&&number(people,"id")==id&&
            number(read(people,"parley"),"address")==710+id,"wrong family page "+id);
    }
    private static List<Box> controls(CampaignScreen map){
        Box panel=new Box(read(map,"panel"));
        var buttons=((List<?>)read(map,"actions")).stream().map(action->new Box(read(action,"box")))
            .filter(box->box.overlaps(panel)).toList();
        for(var a:buttons){
            check(panel.contains(a)&&a.w()>=12&&a.h()>=12,"family button escaped "+a);
            for(var b:buttons)if(a!=b)check(!a.overlaps(b),"family controls overlap "+a+" "+b);
        }
        return buttons;
    }
    private static void header(CampaignScreen map,int order){
        Box panel=new Box(read(map,"panel"));
        var row=controls(map).stream().filter(box->box.y()==panel.y()+4)
            .sorted(java.util.Comparator.comparingInt(Box::x)).toList();
        check(row.size()>=8,"family header incomplete");row.get(order).hit(map);
    }
    private static void pages(CampaignScreen map){
        if(age<6)return;
        var c=(Campaign)read(map,"c");int id=visit().id();
        switch(step){
            case OPEN_BOOK->{
                if(!tab(map,"PEOPLE"))press(map,GLFW_KEY_P);
                next(Step.FAMILY);
            }
            case FAMILY->{
                check(tab(map,"PEOPLE"),"P did not open");header(map,2);next(Step.TURN);
            }
            case TURN->{
                int who=Math.floorMod(id+(turns<=8?turns:10-turns),8);
                checkPage(map,who);controls(map);
                if(!c.household.present(c,who)){
                    check(read("ConversationActor","current")==null&&Council.page(c,710+who).speaker()<0,
                        "remote actor posed in person "+who);
                }
                if(turns==0){check(!c.household.present(c,id),"captive returned");snap("record");}
                if(turns==10){header(map,3);next(Step.INDEX);return;}
                press(map,turns<9?GLFW_KEY_RIGHT:GLFW_KEY_LEFT);turns++;next(Step.TURN);
            }
            case INDEX->{
                check((boolean)read(read(map,"people"),"index"),"family directory missing");
                Box panel=new Box(read(map,"panel"));
                check(controls(map).stream().filter(b->b.y()>panel.y()+23).count()==8,"missing directory cards");
                snap("index");next(Step.RETURN);
            }
            default->throw new AssertionError("bad directory phase");
        }
    }
    private static void finish(Minecraft mc){
        stop(mc);
        if(capturedGui){
            if(mc.screen instanceof CampaignScreen map&&oldSerif!=serif())press(map,GLFW_KEY_F7);
            mc.options.hideGui=oldGui;mc.options.setCameraType(oldCamera);mc.options.fov().set(fov);
            resize(mc,width,height,guiScale);
        }
        trace("KIN_END errors="+errors+" visits="+index+" heard="+heard+" uses="+clicks+" portraits="+portraits+
              " saves="+saves+" photos="+photos+" turns="+turns+" ticks="+total);
        previous=null;appearance=null;opening=null;Survey.complete(mc);
    }
    static void tick(Minecraft mc){
        if(!scratch.equals(world))reset();
        age++;total++;
        try{
            if(fault!=null)throw new AssertionError(fault);
            check(total<6400&&age<420,"timeout");
            if(pending||mc.getOverlay()!=null||mc.player==null)return;
            var map=mc.screen instanceof CampaignScreen m?m:null;
            switch(step){
                case START->{if(age>=9&&map!=null)start(mc,map);}
                case ENTER->{
                    if(age<5||map==null||read(map,"c")==previous)return;
                    var c=(Campaign)read(map,"c");int i=visit().id();
                    check(c.household.present(c,i)==(visit().dress()!=HELD),"stale snapshot");
                    noInvitation(c);
                    Net.send("enter",0,0);next(Step.TRACK);
                }
                case TRACK->track(mc);
                case POSE->pose(mc);
                case GREET->greet(mc);
                case CLICK->click(mc);
                case PORTRAIT,TINY,SERIF->{if(map!=null)portrait(mc,map);}
                case OPEN_BOOK,FAMILY,TURN,INDEX->{if(map!=null)pages(map);}
                case RETURN->{
                    if(age<6||map==null||mc.player.level().dimension()==Battle.DIM)return;
                    if(++index<VISITS.length){next(Step.START);return;}
                    previous=(Campaign)read(map,"c");
                    server(mc,p->stage(p,null));next(Step.FINAL);
                }
                case FINAL->{
                    if(age<8||map==null||read(map,"c")==previous)return;
                    int visits=VISITS.length-1;
                    check(heard==visits&&clicks==visits&&portraits==visits+4&&photos==3*visits+6&&turns==10&&saves==VISITS.length,
                        "missing observations");
                    finish(mc);
                }
            }
        }catch(RuntimeException|AssertionError e){
            errors++;trace("KIN_ERROR index="+index+" phase="+step+" age="+age+" target="+target+" "+e);
            e.printStackTrace();finish(mc);
        }
    }
}
