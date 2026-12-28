package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Arrays;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.FamilyPages.*;
import static org.lwjgl.glfw.GLFW.*;

/** One real client, two answers from the same pre-siege save. The house guest
 * has to be in the street, use the actual interaction, and remain off the roll. */
final class SurveyTable {
    enum Save { OPEN, NEXT, STORE, RESUME, FINISH }
    private static CompoundTag opening,priorSiege;
    private static Campaign previous;
    static int signatures,turns,loads;
    private static int field,elapsed,who,walked,ready,fov;
    static void reset(){
        opening=priorSiege=null;previous=null;failure=null;signatures=turns=loads=field=walked=0;
    }
    private static boolean hide;
    private static volatile boolean moving;
    private static volatile String failure;
    static void stage(Save save,Consumer<Campaign> fixture){
        act("new "+save,v->{
            previous=v.c;
            SurveyTowns.drive(v.mc,p->{
                try{
                    var world=p.getServer();
                    check(world!=null&&java.util.Set.of("table","generations").contains(System.getProperty("blockcrown.survey",""))&&
                        world.isSingleplayerOwner(p.getGameProfile())&&p.level()==world.overworld()&&Survey.scratch.startsWith("Survey")&&
                        world.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                        !p.getPersistentData().contains(Battle.BACKUP),"not scratch");
                    var data=CampaignData.get(p);var c=data.state;
                    check(c.paused&&c.seed==143748L&&c.encounter<0&&!c.mission.active()&&c.battles==0,"invalid table setup");
                    if(save==Save.OPEN)opening=data.save(new CompoundTag()).copy();
                    if(save==Save.STORE)priorSiege=data.save(new CompoundTag()).copy();
                    var copy=CampaignData.load(save==Save.FINISH?opening.copy():save==Save.RESUME?priorSiege.copy():data.save(new CompoundTag()));
                    fixture.accept(copy.state);
                    var stored=CampaignData.load(copy.save(new CompoundTag()));
                    check(Net.JSON.toJson(copy.state.household).equals(Net.JSON.toJson(stored.state.household))&&
                        Council.entries(copy.state,4).equals(Council.entries(stored.state,4))&&
                        Council.entries(copy.state,Council.HOMES).equals(Council.entries(stored.state,Council.HOMES)),"lost state");
                    world.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),stored);
                    check(stored==CampaignData.get(p),"install");loads++;stored.setDirty();Net.sendView(p,stored.state,0);
                }catch(RuntimeException|AssertionError e){failure=e.toString();}
            });
        });
        waitFor("restored "+save,v->{check(failure==null,failure);return previous!=v.c;});
    }
    private static boolean reading(View v,int id){
        return tab(v.map,"REALM")&&number(v.court,"landPage")==3&&number(v.council,"section")==Council.personalSection(id)&&
            Integer.valueOf(id).equals(read(v.council,"selected"));
    }
    static void show(int id,String shot){
        act("open U "+id,v->press(v.map,GLFW_KEY_U));
        act("household",v->v.click(Council.TABS[Council.personalSection(id)]));
        waitFor("find "+id,v->{
            if(reading(v,id))return true;
            int root=childRoot(id);
            if(id!=root&&reading(v,root)){
                check(v.find(childTab(id))!=null,"missing topic "+id);v.click(childTab(id));return true;
            }
            if(v.find("目录")!=null){v.click("目录");return false;}
            var e=Council.entries(v.c,Council.personalSection(id)).stream().filter(x->x.id()==root).findFirst().orElseThrow(()->new AssertionError("no entry "+id));
            // A spouse has both a relationship card and a home entry. Only
            // the latter pairs the name with the current household status.
            if(root==HOME_LIFE){
                var home=v.buttons.stream().filter(b->v.ink.stream().anyMatch(i->b.contains(i.box())&&e.title().equals(i.text()))&&
                    v.ink.stream().anyMatch(i->b.contains(i.box())&&e.status().equals(i.text()))).toList();
                if(home.isEmpty()&&number(v.council,"indexPage")>0){v.click("<");turns++;return false;}
                check(home.size()==1,"missing home entry "+e);home.get(0).hit(v.map);return true;
            }
            if(v.find(e.title())==null){
                int page=number(v.council,"indexPage"),pages=number(v.council,"indexPages");
                if(page+1<pages&&v.find(">")!=null){v.click(">");turns++;return false;}
                if(page>0&&v.find("<")!=null){v.click("<");turns++;return false;}
            }
            v.click(e.title());return id==root;
        });
        inspect(id,shot);
    }
    private static void checkRelative(View v,int id,Council.Sheet doc){
        int speaker=Arrays.stream(doc.lines()).mapToInt(line->KinPortrait.speaking(v.c,id,line)).filter(n->n>=0).findFirst().orElseThrow();
        checkRelative(v,id,speaker);
    }
    static void checkRelative(View v,int id,int speaker){
        var expected=KinPortrait.of(v.c,speaker-KinPortrait.FIRST);
        var actor=(Soldier)read("ConversationActor","current");
        check(actor!=null&&actor.kinPreview()&&actor.getId()==Soldier.KIN_PREVIEW-expected.index()&&
              actor.visage()==expected.features()&&actor.kinYouth()==expected.youth()&&
              (expected.age()>=16||actor.getMainHandItem().isEmpty()&&actor.getOffhandItem().isEmpty())&&actor.face()==expected.face()&&actor.side()==expected.side()&&
              v.mc.level.getEntity(actor.getId())==null&&actor.houseId()<0&&actor.comrade()<0&&
              (actor.occupation()==5)==(id==SEAL),"wrong, inserted or absent relative "+expected);
        trace("TABLE_PORTRAIT page="+id+" person="+expected.index()+" age="+expected.age()+" features="+expected.features()+" job="+actor.occupation());
    }
    private static void inspect(int id,String shot){
        act("read "+id,v->{
            check(reading(v,id),"wrong page "+id+" "+read(v.council,"selected"));
            var doc=Council.page(v.c,id);int speaker=doc.speaker();
            if(id==SEAL&&Arrays.stream(doc.lines()).anyMatch(line->KinPortrait.speaking(v.c,id,line)>=0))
                checkRelative(v,id,doc);
            check(!String.join("",doc.lines()).contains("{"),"unexpanded place");
            if(speaker>=0){
                var actor=(Soldier)read("ConversationActor","current");
                int face=speaker>=24?48+speaker-24:speaker;
                check(actor!=null&&actor.getId()<0&&actor.face()==face,"wrong face "+speaker);
            }
            if(shot!=null)photo(shot);
        });
    }
    static void reply(int id,int act,String shot){
        waitFor("choose "+id+"/"+act,v->{
            check(reading(v,id),"left page");
            String menu=id==HOME_LIFE||id==CHILDREN||childRoot(id)==GROWTH||childRoot(id)==YOUNGER?"商量":id==SEAL?Council.sealMenu():"回应";
            if(v.find(menu)!=null){v.click(menu);return false;}
            var opt=Arrays.stream(Council.page(v.c,id).options()).filter(x->(x.packet()&31)==act).findFirst().orElseThrow();
            check(opt.available(),"locked "+opt.blocked());
            if(v.find(opt.label())==null&&v.find("下页")!=null){turns++;v.click("下页");return false;}
            v.option(opt.label()).hit(v.map);return true;
        });
        waitFor("sign "+id,v->{
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                turns++;v.click(v.find("下页")==null?">":"下页");return false;
            }
            previous=v.c;
            var seal=v.button("就这么办");seal.hit(v.map);seal.hit(v.map);return true;
        });
        waitFor("reply "+id,v->{
            if(v.c==previous)return false;
            if(childRoot(id)==GROWTH||childRoot(id)==YOUNGER||id==SEAL){
                check(GenerationStage.signed(previous,v.c,id,act),"bad family reply "+id+" / "+act+" "+v.c.message);
                var sheet=(Council.Sheet)read(v.council,"receipt");
                check(sheet!=null&&String.join("\n",sheet.lines()).equals(v.c.message)&&!v.c.message.contains("{"),"missing reply "+id);
                if(Arrays.stream(sheet.lines()).anyMatch(line->KinPortrait.speaking(v.c,id,line)>=0))checkRelative(v,id,sheet);
            }else check(TableStage.signed(v.c,id,act),"bad reply "+v.c.message);
            if(id!=ELDER&&id!=HOME_LIFE&&childRoot(id)!=GROWTH&&childRoot(id)!=YOUNGER&&id!=SEAL){
                var sheet=(Council.Sheet)read(v.council,"receipt");
                check(sheet!=null&&sheet.speaker()==(id==SHELTER?-1:27)&&!String.join("",sheet.lines()).contains("{"),
                    "wrong portrait or letter "+id+" "+v.c.message);
                if(id!=SHELTER){
                    var face=(Soldier)read("ConversationActor","current");
                    check(face!=null&&face.face()==51,"not the speaker after signing "+id);
                }
            }
            signatures++;
            trace("TABLE_RECEIPT id="+id+" answer="+act+" silver="+v.c.gold+" relation="+v.c.household.closeness()+
                " morale="+v.c.morale+" revision="+TiesStage.revision(v.c)+" text="+v.c.message);
            if(shot!=null)photo(shot);
            return true;
        });
    }
    private static void visit(){
        act("real visit",v->{
            who=-1;elapsed=walked=ready=0;field=1;hide=v.mc.options.hideGui;fov=v.mc.options.fov().get();
            Net.send("enter",0,0);
        });
        inspect(ELDER,"meeting");
    }
    private static void street(Minecraft mc){
        check(failure==null,failure);
        check(++elapsed<500,"town timeout "+field+"/"+who+" "+mc.screen);
        if(mc.player==null||mc.getOverlay()!=null||mc.level==null||moving)return;
        if(field==4){
            if(mc.level.dimension()==Battle.DIM||!(mc.screen instanceof CampaignScreen))return;
            field=0;return;
        }
        if(mc.level.dimension()!=Battle.DIM||mc.screen!=null||elapsed<18)return;
        var guests=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(52),
            s->s.isAlive()&&s.face()==15&&s.occupation()==5);
        if(guests.isEmpty())return;
        check(guests.size()==1,"a second parent appeared");
        var elder=guests.get(0);
        check(!elder.captain()&&elder.friendly()&&elder.getMainHandItem().isEmpty()&&elder.getOffhandItem().isEmpty()&&
            elder.comrade()<0&&elder.getVehicle()==null,"visitor treated as soldier");
        if(field==1){
            who=elder.getId();
            mc.options.hideGui=true;mc.options.fov().set(60);moving=true;
            SurveyTowns.drive(mc,p->{
                try{
                    var c=CampaignData.get(p).state;
                    check(c.household.resident(c,c.here)==7&&c.compact.absent(c,7),"not retired");
                    var resident=(Soldier)p.level().getEntity(who);
                    check(resident!=null,"visitor no longer present");
                    trace("TABLE_STREET pos="+resident.position()+" anchor="+p.position()+" open="+SurveyKin.approachActor(p,resident));
                }catch(RuntimeException|AssertionError e){failure=e.toString();}
                finally{moving=false;}
            });
            field=2;return;
        }
        var delta=elder.position().add(0,1.04,0).subtract(mc.player.getEyePosition());
        Survey.look(mc,(float)-Math.toDegrees(Math.atan2(delta.x,delta.z)),
            (float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z))));
        if(!(mc.hitResult instanceof EntityHitResult hit&&hit.getEntity()==elder&&mc.player.hasLineOfSight(elder))){
            ready=0;
            if(elapsed%24==0)trace("TABLE_LOOK range="+mc.player.distanceTo(elder)+" pos="+mc.player.position()+" clear="+mc.player.hasLineOfSight(elder));
            if(delta.horizontalDistance()>3.17)mc.options.keyUp.setDown(true);
            else{mc.options.keyUp.setDown(false);mc.options.keyLeft.setDown(elapsed%30<4);}
            return;
        }
        mc.options.keyUp.setDown(false);mc.options.keyLeft.setDown(false);
        if(++ready<13)return;
        if(field==2){
            trace("TABLE_TOWN guest="+who+" at="+elder.position()+" range="+elder.distanceTo(mc.player));
            photo("resident");field=3;walked++;return;
        }
        if(ready<19)return;
        mc.options.hideGui=hide;mc.options.fov().set(fov);
        KeyMapping.click(mc.options.keyUse.getKey());field=4;
    }
    private static void plan(){
        reset();
        size(false,false);stage(Save.OPEN,TableStage::marry);
        show(VISIT,"welcome");reply(VISIT,1,"welcome-reply");
        stage(Save.NEXT,c->{});visit();reply(ELDER,1,"elder");
        stage(Save.NEXT,TableStage::chair);stage(Save.STORE,c->{});
        show(CORONATION,"coronation");reply(CORONATION,1,"coronation-reply");
        stage(Save.RESUME,c->{});show(CORONATION,null);reply(CORONATION,2,"profession");
        stage(Save.NEXT,c->TiesStage.move(c,1,24));
        show(HOME_LIFE,"invitation");reply(HOME_LIFE,6,"invited");
        show(COUNSEL,"counsel");reply(COUNSEL,1,"counsel-aid");
        stage(Save.NEXT,TableStage::child);show(QUESTION,"child");reply(QUESTION,1,"child-answer");
        stage(Save.NEXT,TableStage::siege);
        stage(Save.STORE,c->{});show(SHELTER,"letter");reply(SHELTER,1,"escape");
        size(true,true);stage(Save.RESUME,c->{});show(SHELTER,"small");reply(SHELTER,2,"stand");
        size(false,false);stage(Save.NEXT,TableStage::fall);show(HOME_LIFE,"held");reply(HOME_LIFE,10,"freedom");
        stage(Save.FINISH,c->{});
        act("opening restored",v->{
            check(v.c.household.partner()<0&&v.c.time==60&&v.c.here==0&&walked==1&&signatures==10&&loads>=11,
                "missing chapter "+walked+" "+signatures+" "+loads);
            previous=null;opening=priorSiege=null;
        });
    }
    static void tick(Minecraft mc){
        if(field>0){
            try{street(mc);}catch(AssertionError|RuntimeException e){
                trace("TABLE_ERROR visit "+e);mc.options.keyUp.setDown(false);mc.options.keyLeft.setDown(false);mc.options.hideGui=hide;mc.options.fov().set(fov);field=0;Survey.complete(mc);
            }
            return;
        }
        SurveyChapters.run(mc,"table",SurveyTable::plan,()->"decisions="+signatures+" reloads="+loads+" uses="+walked+" turns="+turns);
    }
}
