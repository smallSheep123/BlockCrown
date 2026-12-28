package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** Real book controls in one disposable development world. The fixture moves the party,
 * provisions it and advances the clock. Every story transition is signed on screen. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyChapters {
    static String peopleLabel(String original){return SurveyCopy.text("PeopleBook",original);}
    private static String storyLabel(String original){return SurveyCopy.text("StoryBook",original);}
    private record Route(String photo,boolean peer,int id,int site){
        int key(){return Stories.key(peer,id);}
        String chapter(){return SurveyVoices.firstChapter(key());}
        String name(){return Stories.name(key());}
        Stories.Page sheet(Campaign c){return c.stories.page(c,key());}
        int trust(Campaign c){return peer?c.audience.bonds[id].trust:c.tales.links[id].trust;}
    }
    private static final Route[] ROUTES={
        new Route("sanghe",false,0,9),new Route("ruina",true,1,12),
        new Route("yisha",true,13,37)
    };
    private static String scenario="",world;
    private record Step(String title,Predicate<View> run){}
    private static final ArrayDeque<Step> steps=new ArrayDeque<>();
    private static boolean started,recording,originalFont,finished;
    private static int width,height,scale,ticks,age,clicks,answers,photos,blocked,turns,entries,portraits,errors,reviews,firstReply;
    private static volatile String fault;
    private static volatile int saves;
    private static Campaign previous;
    private static CompoundTag opening;
    private static int portraitsChecked,postures;
    private static Paint paint;
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static int number(Object target,String name){return (int)read(target,name);}
    static boolean serif(){return (boolean)read("CampaignType","book");}
    private static boolean open(CampaignScreen map){return read(map,"tab").equals(read("CampaignScreen","PEOPLE"));}
    static void press(CampaignScreen map,int key){
        check(map.keyPressed(key,0,0),"key ignored "+key);
        map.keyReleased(key,0,0);
    }
    private static void resize(Minecraft mc,int w,int h,int factor){
        mc.getWindow().setWidth(w);mc.getWindow().setHeight(h);
        mc.options.guiScale().set(factor);mc.resizeDisplay();
    }
    static void photo(String name){capture(scenario+"-"+name);photos++;}
    private static void shot(Route route,String name){photo(route.photo()+"-"+name);}
    static boolean tab(CampaignScreen map,String name){return read(map,"tab").equals(read("CampaignScreen",name));}
    private static boolean watching(CampaignScreen map){
        return scenario.equals("legibility")||open(map)||tab(map,"REALM")||tab(map,"SERVICE")||tab(map,"ARMY")||(scenario.equals("dispatch")||scenario.equals("matters"))&&tab(map,"QUEST")||
            scenario.equals("smith")&&(tab(map,"GEAR")||tab(map,"FORGE"))||
            scenario.equals("tourdesk")&&(tab(map,"SCHOOL")||tab(map,"TOURNEY"))||
            (scenario.equals("talents")||scenario.equals("professions"))&&(tab(map,"GEAR")||tab(map,"TALENTS"))||
            scenario.equals("commissions")&&tab(map,"FIELD_RECORD")||
            scenario.equals("wages")&&(tab(map,"LOG")||tab(map,"FIELD_RECORD"))||
            scenario.equals("marketaccess")&&(tab(map,"TRADE")||tab(map,"QUEST")||tab(map,"GEAR")||tab(map,"FORGE"))||
            scenario.equals("fair")&&(tab(map,"ATLAS")||tab(map,"TRADE"))||
            (scenario.equals("single")||scenario.equals("oar")||scenario.equals("cargo"))&&tab(map,"TRADE")||
            scenario.equals("receipts")&&(tab(map,"LOG")||tab(map,"GEAR")||tab(map,"FIELD_RECORD")||tab(map,"FORGE"))||
            (scenario.equals("oaths")||scenario.equals("parley")||scenario.equals("brief")||scenario.equals("ramparttalk")||scenario.equals("diplomacy"))&&((Campaign)read(map,"c")).encounter>=0;
    }

    // Observe actual glyph advances with both Minecraft's unstyled font and the F7 component.
    record Box(int x,int y,int w,int h){
        Box(Object o){this(number(o,"x"),number(o,"y"),number(o,"w"),number(o,"h"));}
        boolean contains(Box b){return b.x>=x&&b.y>=y&&b.x+b.w<=x+w&&b.y+b.h<=y+h;}
        boolean overlaps(Box b){return b.x<x+w&&x<b.x+b.w&&b.y<y+h&&y<b.y+b.h;}
        void hit(CampaignScreen map){
            check(map.mouseClicked(x+w/2,y+h/2,0),"unreachable "+this);
            map.mouseReleased(x+w/2,y+h/2,0);clicks++;
        }
    }
    record Ink(String text,Box box){}
    static List<Ink> pageInk(){return paint.ink;}
    private record Paint(CampaignScreen map,Campaign state,List<Ink> ink){}
    private static final class Reader extends GuiGraphics{
        final List<Ink> ink=new ArrayList<>();
        Reader(GuiGraphics source){
            super(Minecraft.getInstance(),source.bufferSource());
            pose().last().pose().set(source.pose().last().pose());
            pose().last().normal().set(source.pose().last().normal());
        }
        @Override public int drawString(Font f,String s,int x,int y,int color,boolean shadow){
            if(s!=null&&!s.isBlank())ink.add(new Ink(s,new Box(x,y,f.width(s),f.lineHeight)));
            return super.drawString(f,s,x,y,color,shadow);
        }
        @Override public int drawString(Font f,Component s,int x,int y,int color,boolean shadow){
            if(!s.getString().isBlank())ink.add(new Ink(s.getString(),new Box(x,y,f.width(s),f.lineHeight)));
            return super.drawString(f,s,x,y,color,shadow);
        }
    }
    // Read one actual encounter instead of assuming a full-width attack button or a fixed Y.
    private static CampaignScreen battleRequest;
    private static Paint battleFrame;
    static Box battleButton(CampaignScreen map,Campaign state,String label){
        if(battleFrame==null||battleFrame.map!=map||battleFrame.state!=state){
            battleRequest=map;return null;
        }
        var frame=battleFrame;
        battleRequest=null;battleFrame=null;
        var hits=((List<?>)read(map,"actions")).stream().map(a->new Box(read(a,"box")))
            .filter(b->frame.ink.stream().anyMatch(i->label.equals(i.text)&&b.contains(i.box))).toList();
        check(hits.size()==1,"missing or duplicate encounter button "+label+" in "+frame.ink);
        return hits.get(0);
    }
    @SubscribeEvent public static void frame(ScreenEvent.Render.Pre event){
        if(!(event.getScreen() instanceof CampaignScreen map)||map!=battleRequest&&(!recording||!watching(map)))return;
        var g=new Reader(event.getGuiGraphics());
        event.setCanceled(true);
        boolean pointer=scenario.equals("legibility");
        map.render(g,pointer?SurveyLegibility.mx:-1,pointer?SurveyLegibility.my:-1,event.getPartialTick());
        g.flush();
        var frame=new Paint(map,(Campaign)read(map,"c"),g.ink);
        if(map==battleRequest){battleFrame=frame;battleRequest=null;}
        else paint=frame;
    }

    static final class View {
        final Minecraft mc;
        final CampaignScreen map;
        final Campaign c;
        final Object people,chronicle,court,council;
        final Box panel;
        final List<Box> buttons=new ArrayList<>();
        final List<Ink> ink=new ArrayList<>();
        View(Minecraft minecraft,CampaignScreen screen,Campaign state){
            mc=minecraft;map=screen;c=state;
            people=read(map,"people");chronicle=read(people,"chronicle");
            court=read(map,"court");
            Object local=scenario.equals("matters")?read(map,"petition"):null;
            council=local!=null?local:read(court,"council");
            if(!watching(map)){panel=null;return;}
            boolean encounter=(scenario.equals("oaths")||scenario.equals("parley")||scenario.equals("brief")||scenario.equals("ramparttalk")||scenario.equals("diplomacy"))&&c.encounter>=0;
            boolean brief=encounter&&scenario.equals("brief")&&read(read(map,"brief"),"view")!=null;
            boolean field=encounter&&(boolean)read(people,"field");
            // The ordinary encounter is modal and clears every map action.
            // Its compact popup does not replace the previously open book box.
            panel=encounter&&!field&&!brief?new Box(0,0,map.width,map.height):new Box(read(map,"panel"));
            if(scenario.equals("legibility")){
                ink.addAll(paint.ink);
                for(Object action:(List<?>)read(map,"actions"))buttons.add(new Box(read(action,"box")));
                return;
            }
            check(new Box(0,0,map.width,map.height).contains(panel),"panel off screen");
            for(Object action:(List<?>)read(map,"actions")){
                Box button=new Box(read(action,"box"));
                if(!button.overlaps(panel))continue;
                check(panel.contains(button)&&button.w>=12&&button.h>=12,"invalid control "+button);
                for(var other:buttons)check(!other.overlaps(button),"controls collide "+button+" "+other);
                buttons.add(button);
            }
            int start=-1;
            boolean chamber=tab(map,"REALM")&&number(court,"landPage")==3;
            boolean market=(scenario.equals("single")||scenario.equals("oar")||scenario.equals("marketaccess")||scenario.equals("cargo")||scenario.equals("fair"))&&tab(map,"TRADE");
            for(int i=0;i<paint.ink.size();i++){
                var row=paint.ink.get(i);
                if(brief?row.box.y==panel.y+6&&row.text.equals(SurveyCopy.text("BattleBrief","临阵布置")):
                   encounter?(field?row.box.y==panel.y+7&&row.text.startsWith(c.defence()>=0?
                        cn.blockcrown.sim.DefenceParley.title(c,c.defence()):peopleLabel("阵前交涉")):
                        row.box.y<map.height/2&&row.text.contains(c.parties.get(c.encounter).name)):
                   tab(map,"SCHOOL")?row.box.y==panel.y+6&&row.text.equals(SurveyCopy.text("CampaignScreen","演武场")):
                   tab(map,"TOURNEY")?row.box.y==panel.y+7&&(row.text.endsWith(SurveyCopy.text("TourneyBook","大会"))||row.text.equals(SurveyCopy.text("TourneyBook","各城赛程"))):
                   tab(map,"FORGE")?row.box.y==panel.y+6&&row.text.equals(((String[])read("ForgeBook","TABS"))[0]):
                   tab(map,"TALENTS")?row.box.y==panel.y+7&&row.text.equals(SurveyCopy.text("TalentsBook","主角成长")):
                   tab(map,"FIELD_RECORD")?row.box.y==panel.y+7&&row.text.equals(SurveyCopy.text("FieldRecordBook","本战清册")):
                   tab(map,"LOG")?row.box.y==panel.y+6&&row.box.x==panel.x+19:
                   tab(map,"GEAR")?row.box.y==panel.y+6&&row.box.x==panel.x+21:
                   tab(map,"ARMY")?row.box.y>=panel.y+4&&row.box.y<=panel.y+10&&
                    row.text.equals(((String[])read("ArmyBook",panel.w<456?"BRIEF":"TABS"))[0]):
                   market?row.box.y==panel.y+6&&(row.box.x==panel.x+19||row.box.x==panel.x+25||
                       row.box.x==panel.x+44&&(row.text.startsWith(SurveyCopy.text("HarbourBook","海务"))||row.text.startsWith(SurveyCopy.text("HarbourBook","封港"))||row.text.equals(SurveyCopy.text("HarbourBook","各港近况")))||
                       (scenario.equals("marketaccess")||scenario.equals("cargo"))&&row.box.x==panel.x+24):
                   tab(map,"QUEST")?row.box.y==panel.y+6&&row.box.x==panel.x+19:
                   open(map)?row.box.y==panel.y+7&&row.text.equals(number(people,"night")>=-1?
                    SurveyCopy.text("WagonBook","旅伴"):peopleLabel("旅伴")):
                   chamber?row.box.y==panel.y+7&&(row.text.equals(SurveyCopy.text("CouncilBook","领地"))||row.text.equals(SurveyCopy.text("CouncilBook","军役"))):
                   row.box.y==panel.y+6&&row.box.x==panel.x+27)start=i;
            }
            check(start>=0,"missing page heading");
            for(var row:paint.ink.subList(start,paint.ink.size())){
                // A shipwright may speak on the chart to the left of the
                // dock. Keep every glyph inside or touching the ledger.
                if(market&&row.box.x+row.box.w<=panel.x)continue;
                check(panel.contains(row.box),"glyph outside panel "+row);
                for(var other:ink)check(!other.box.overlaps(row.box),"overprint "+row+" "+other);
                ink.add(row);
            }
            check(!ink.isEmpty(),"no book ink");
            if(field||!encounter&&open(map)&&!(boolean)read(people,"index")&&
                ((boolean)read(people,"family")||(boolean)read(people,"negotiating"))){
                int id=number(people,"id");
                int address=field?(c.defence()>=0?Relations.RAMPART:Relations.FIELD):((boolean)read(people,"family")?710:800)+id;
                check(number(read(people,"parley"),"address")==address,"wrong meeting "+address);
                var sheet=Council.page(c,address);
                var actor=(Soldier)read("ConversationActor","current");
                int key=sheet==null?-1:sheet.speaker();
                if(key<0)check(actor==null,"in-person actor for a written record "+address);
                else{
                    boolean family=key>=24;
                    int kin=key-24,face=family?Soldier.HOUSE_FACE+kin:key;
                    check(actor!=null&&actor.face()==face&&actor.getId()<0&&!actor.seated()&&
                        mc.level.getEntity(actor.getId())==null&&actor.level()==mc.level,"wrong meeting actor "+address);
                    if(family)check(c.household.present(c,kin)&&actor.side()==c.household.side(c,kin)&&
                        actor.houseStyle()==Soldier.houseStyle(c,kin),"wrong family costume "+address);
                    else check(key>=8&&actor.side()==Dominion.lord(c,key-8).faction,"wrong banner "+address);
                }
            }else if(!encounter&&open(map)&&!(boolean)read(people,"index")){
                int id=number(people,"id");
                boolean peer=(boolean)read(people,"nobles");
                var actor=(Soldier)read("ConversationActor","current");
                if(!peer&&c.stories.vanished(id)){
                    check(actor==null,"missing companion was rendered");
                    for(String label:new String[]{peopleLabel("步行相见"),peopleLabel("舆图定位"),peopleLabel("当地市场"),storyLabel("追踪"),storyLabel("定位"),storyLabel("前往"),storyLabel("确认答复")})
                        check(find(label)==null,"missing companion still reachable: "+label);
                }else if(envoy()){
                    var tasks=c.stories.tasks;
                    boolean second=tasks.topic()==1;
                    check(actor!=null&&actor.face()==(second?6:3)&&actor.getId()==(second?-16501:-16500)&&
                        actor.side()==c.compact.decrees.effective(second?3:1)&&actor.visage()==Visage.preset(second?18:27)&&
                        actor.seated()==(tasks.posture()<2)&&actor.getMainHandItem().isEmpty()&&actor.getOffhandItem().isEmpty()&&
                        mc.level.getEntity(actor.getId())==null,"wrong envoy "+tasks.topic());
                }else check(actor!=null&&actor.face()==(peer?8:24)+id&&actor.getId()<0&&!actor.seated()&&
                    actor.side()==(peer?Dominion.lord(c,id).faction:id)&&mc.level.getEntity(actor.getId())==null,
                    "wrong detached portrait "+id+" peer="+peer);
            }
        }
        boolean envoy(){
            return !(boolean)read(people,"nobles")&&number(people,"id")==5&&(boolean)read(people,"story")&&
                position("memory")<0&&c.stories.tasks.talks();
        }
        Ink find(String label){return ink.stream().filter(i->i.text.equals(label)).findFirst().orElse(null);}
        Ink require(String label){
            var row=find(label);
            check(row!=null,"missing or clipped text "+label+" in "+ink);return row;
        }
        Box button(String label){
            var hits=buttons.stream().filter(b->ink.stream().anyMatch(i->i.text.equals(label)&&b.contains(i.box))).toList();
            check(hits.size()==1,"control "+label+" has "+hits.size()+" targets in "+ink);
            return hits.get(0);
        }
        Box option(String label){
            if(find(label)!=null)return button(label);
            var clipped=ink.stream().filter(i->i.text.endsWith("…")&&i.text.length()>=3&&
                    label.startsWith(i.text.substring(0,i.text.length()-1))).toList();
            check(clipped.size()==1,"missing choice "+label);
            return button(clipped.get(0).text);
        }
        void click(String label){button(label).hit(map);}
        int position(String field){return number(chronicle,field);}
        void who(Route actor,boolean story){
            check(open(map)&&!(boolean)read(people,"index")&&number(people,"id")==actor.id()&&
                  (boolean)read(people,"nobles")==actor.peer()&&(boolean)read(people,"story")==story,
                  "wrong page for "+actor.name());
            require(envoy()?ChapterTasks.envoy(c,c.stories.tasks.topic()==1):actor.name());
            String tab=actor.peer()?peopleLabel("交谈"):c.stories.vanished(actor.id())?peopleLabel("手记"):c.stories.retired(actor.id())?peopleLabel("近况"):peopleLabel("交谈");
            button(story?tab:peopleLabel("人物线"));
        }
    }

    static void waitFor(String task,Predicate<View> test){steps.add(new Step(task,test));}
    static void act(String task,Consumer<View> action){
        waitFor(task,v->{action.accept(v);return true;});
    }
    static void size(boolean small,boolean bookFont){
        size(small?320:720,small?240:450,bookFont);
    }
    static void size(int w,int h,boolean bookFont){
        waitFor("resize "+w+"x"+h+" serif="+bookFont,v->{
            if(v.map.width!=w||v.map.height!=h||v.mc.getWindow().getWidth()!=w*2||v.mc.getWindow().getHeight()!=h*2){
                resize(v.mc,w*2,h*2,2);return false;
            }
            if(serif()!=bookFont){press(v.map,GLFW_KEY_F7);return false;}
            return true;
        });
    }
    static void change(String title,Consumer<Campaign> fixture){
        act(title,v->{
            previous=v.c;
            SurveyTowns.drive(v.mc,p->stage(p,fixture));
        });
        waitFor(title+" snapshot",v->v.c!=previous);
    }
    private static void stage(ServerPlayer p,Consumer<Campaign> fixture){
        stage(p,fixture,0);
    }
    private static void stage(ServerPlayer p,Consumer<Campaign> fixture,int role){
        try{
            var server=p.getServer();
            check(scenario.equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&
                  server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch)&&
                  p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a survey world");
            var data=CampaignData.get(p);
            var c=data.state;
            check(c.seed==143748L&&c.paused&&c.encounter<0,"unexpected campaign");
            if(role!=0){
                check(scenario.equals("reunions")||scenario.equals("dispatch")||scenario.equals("growth")||scenario.equals("repost"),"unsafe staging");
                if(opening==null)opening=data.save(new CompoundTag());
                var source=role<0?opening.copy():new CampaignData(CheckManuscript.openChoice(role,role!=543))
                    .save(new CompoundTag());
                data=CampaignData.load(source);c=data.state;
                check(c.seed==143748L&&c.paused&&c.encounter<0&&!c.mission.active(),"unsettled fixture");
                server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
                check(CampaignData.get(p)==data,"scratch world did not restore");
                if(role<0)opening=null;
            }
            fixture.accept(c);
            check(c.paused&&c.encounter<0,"fixture started time");
            // The same NBT loader used on world entry, on a detached copy. Check
            // unfinished promises and the reading records of all three speakers.
            Campaign restored=CampaignData.load(data.save(new CompoundTag())).state;
            if(scenario.equals("tourdesk"))check(restored.tourney.valid(restored)&&restored.gold==c.gold&&
                Net.JSON.toJson(restored.tourney).equals(Net.JSON.toJson(c.tourney)),"lost tournament receipt");
            if(scenario.equals("commissions")){
                check(restored.fieldRecord.valid()&&restored.fieldRecord.summary().equals(c.fieldRecord.summary()),"lost rank credit");
                for(int rank=1;rank<=7;rank++)check(ServicePath.read(c,rank).equals(ServicePath.read(restored,rank)),
                    "changed commission "+rank);
            }
            for(var actor:ROUTES){
                int phase=c.stories.stage(actor.key());
                check(restored.stories.stage(actor.key())==phase&&actor.trust(restored)==actor.trust(c)&&
                      restored.stories.busy(actor.key())==c.stories.busy(actor.key())&&
                      java.util.Arrays.equals(actor.sheet(restored).history(),actor.sheet(c).history()),
                      "NBT lost "+actor.name()+" at stage "+phase);
                if(c.stories.busy(actor.key())){
                    var before=actor.sheet(c);
                    var after=actor.sheet(restored);
                    check(after.place()==before.place()&&after.guide().equals(before.guide())&&
                          java.util.Arrays.equals(after.options(),before.options()),"lost assignment "+actor.name());
                }
            }
            if(scenario.equals("council"))for(int i=0;i<Council.TABS.length;i++)
                check(Council.entries(restored,i).equals(Council.entries(c,i)),"lost dispatches "+i);
            saves++;
            data.setDirty();Net.sendView(p,c,0);
        }catch(RuntimeException|AssertionError e){fault=e.toString();}
    }
    static void travel(Campaign c,int site){
        var place=Realm.PLACES[site];
        c.setFoot(place.bx(),place.bz(),true);
        check(c.here==site,"failed to reach "+site);
    }
    private static void arrange(Campaign c,Route actor){
        if(!actor.peer()){
            var person=Roadfolk.ALL[0];
            var link=c.tales.links[0];
            c.cargo[person.good()]+=person.amount();
            c.cargo[3]++; // One additional wool for the earlier, distinct post-battle promise.
            travel(c,person.home());
            c.command("talk",0,Tales.token(link,Tales.VILLAGE));
            travel(c,person.refuge());
            for(int action:new int[]{Tales.PROOF,Tales.PUBLIC,Tales.INVITE})
                c.command("talk",0,Tales.token(link,action));
            check(c.tales.with(0)&&link.phase==Tales.FRIEND&&link.outcome==Tales.PUBLIC,"recruitment failed");
            travel(c,0);
            var foe=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
            foe.x=c.x;foe.y=c.y;foe.inactiveUntil=0;foe.count=4;foe.camp=-1;
            c.meet(c.parties.indexOf(foe));
            check(c.encounter>=0,"no encounter");
            c.finishBattle(true,new int[]{1,0,0,0},1,0,null,new FieldDeeds(0,0,0,1,-1,-1));
            check(c.tales.waiting()==0&&link.aftermath.injured==1,"no injured companion story");
            c.command("talk",0,Tales.token(link,Tales.AID));
            check(c.tales.waiting()<0&&link.aftermath.choice==Tales.AID,"previous conversation unresolved");
            link.trust=8;
        }else c.audience.bonds[actor.id()].trust=15;
        c.renown=60;c.gold=200;
        travel(c,actor.site());
        check(c.stories.stage(actor.key())==0,"story started before P");
        trace("CHAPTERS_VISIT "+actor.name()+" role="+Stories.role(c,actor.key())+" site="+actor.site()+
              " trust="+actor.trust(c)+" gold="+c.gold+" renown="+c.renown);
    }

    private static void ordinary(View v,Route actor){
        v.who(actor,false);
        var scene=actor.peer()?v.c.audience.scene(v.c,actor.id()):v.c.tales.scene(v.c,actor.id());
        v.require(scene.title());
        for(var option:scene.options())v.button(option.label());
        if(actor.peer()){v.button(peopleLabel("追踪军团"));v.button(peopleLabel("实地察看"));}
    }
    private static void roster(boolean peer){
        act("open portrait list",v->{if(peer)v.click(peopleLabel("领主"));else press(v.map,GLFW_KEY_P);});
        int count=peer?Dominion.LORDS.length:Roadfolk.ALL.length;
        for(int i=0;i<count;i++){
            int id=i;
            act("portrait "+peer+" "+id,v->{
                check(number(v.people,"id")==id&&(boolean)read(v.people,"nobles")==peer,"skipped portrait");
                v.require(Stories.name(Stories.key(peer,id)));
                v.button(peopleLabel("人物线"));
                portraits++;
                press(v.map,GLFW_KEY_RIGHT);
            });
        }
    }
    private static void enter(Route actor){
        act("P "+actor.name(),v->press(v.map,GLFW_KEY_P));
        if(actor.peer()){
            act("peers",v->v.click(peopleLabel("领主")));
            act("directory",v->v.click(peopleLabel("名录")));
            if(actor.id()>=8)act("next eight",v->press(v.map,GLFW_KEY_RIGHT));
            act("portrait "+actor.name(),v->{
                check((boolean)read(v.people,"index"),"no directory");
                if(actor.id()==13)shot(actor,"index");
                String label=Stories.role(v.c,actor.key())+" "+actor.name();
                v.click(v.find(label)!=null?label:actor.name());
            });
        }
        act("check active topic "+actor.name(),v->{
            if((boolean)read(v.people,"story")){
                v.who(actor,true);
                if(!actor.peer())check(v.c.stories.urgent(v.c)==actor.key(),"unexpected topic");
                v.click(peopleLabel("交谈"));
            }
        });
        act("ordinary "+actor.name(),v->{
            ordinary(v,actor);
            shot(actor,"talk");v.click(peopleLabel("人物线"));
        });
    }

    // Reassemble the actual painted strings using their positions in the reading column,
    // including titles continued in the text and every leaf of a condition or a memory.
    private static final int REPORT=-2,HAND_IN=10; // Stable action in the low five bits of Stories.token.
    private static int resolve(Stories.Page page,int index){
        if(index!=REPORT)return index;
        for(int i=0;i<page.options().length;i++)if((page.options()[i].packet()&31)==HAND_IN)return i;
        throw new AssertionError("no hand-in action "+page.chapter()+" "+page.guide());
    }
    private static void words(Route actor,int target,boolean history,String photo){
        StringBuilder spoken=new StringBuilder();
        int[] next={0};
        waitFor("read "+actor.name()+" "+target+" "+history,v->{
            v.who(actor,true);
            var page=actor.sheet(v.c);
            int selection=resolve(page,target);
            if(selection>=page.options().length||history&&page.history().length==0)return true;
            int leaf=v.position("leaf"),count=v.position("leaves"),memory=v.position("memory");
            check(v.position("review")==selection&&(memory>=0)==history,"unexpected reading mode");
            if(next[0]==0&&leaf>0){v.click(storyLabel("上页"));return false;}
            check(leaf==next[0]&&leaf<count,"wrong text leaf");
            v.require(storyLabel(v.envoy()?"弥罗的信任 ":actor.peer()?"交情 ":"信任 ")+actor.trust(v.c)+storyLabel(" 点"));
            if(leaf==0)spoken.append(v.find(page.title())!=null?page.title():"")
                                .append(v.find(page.chapter())!=null?page.chapter():"");
            String expected;
            if(history){
                expected=page.history()[memory];
                v.button(storyLabel("返回本章"));
            }else if(selection>=0){
                var o=page.options()[selection];
                expected=o.label()+o.hint()+o.blocked();
                v.button(storyLabel("返回本章"));
                if(o.available()&&leaf==count-1)v.button(storyLabel("确认答复"));
                else check(v.find(storyLabel("确认答复"))==null,"could sign incomplete reply");
            }else{
                var words=page.reading();
                expected=(!actor.peer()&&v.c.stories.vanished(actor.id())?v.c.stories.recent(actor.id()):
                    words.spoken().isBlank()?page.speech():words.before()+"“"+words.spoken()+"”"+words.after())+page.guide();
                if(v.find(storyLabel("查看答复 ")+page.options().length)!=null)v.button(storyLabel("查看答复 ")+page.options().length);
                else for(var o:page.options())v.option(o.label());
                if(page.place()>=0){
                    v.button(storyLabel("定位"));
                    if(page.place()!=v.c.here)v.button(storyLabel("前往"));
                }
            }
            if(photo!=null&&leaf==0&&(!history||memory==0))shot(actor,photo);
            var p=v.panel;
            int column=p.x+25+Math.min(p.w*3/10,p.h-70);
            int start=p.y+((p.h<195||p.w<380)?59:72);
            for(var line:v.ink){
                if(line.box.x!=column||line.box.y<start)continue;
                for(var b:v.buttons)check(!line.box.overlaps(b),"text obscured by button "+line);
                spoken.append(line.text);
            }
            if(++next[0]<count){turns++;v.click(storyLabel("下页"));return false;}
            String visible=spoken.toString().replaceAll(" {4,}","    ");
            check(visible.contains(page.title()),"title cut "+page.title());
            if(!history&&selection<0)check(visible.contains(page.chapter()),"chapter cut "+page.chapter());
            check(visible.contains(expected.replace("\n","")),"incomplete text "+visible+" expected "+expected);
            if(!history&&selection>=0){
                check(visible.contains(page.guide().replace("\n","")),"confirmation omitted guide");
                reviews++;if(!page.options()[selection].available())blocked++;
            }
            trace("CHAPTERS_READ name="+actor.name()+" stage="+v.c.stories.stage(actor.key())+
                  " size="+v.map.width+"x"+v.map.height+" serif="+serif()+" pages="+count+
                  " review="+selection+" memory="+memory+" trust="+actor.trust(v.c)+" gold="+v.c.gold+" words="+visible);
            if(history){
                entries++;
                if(memory>0){spoken.setLength(0);next[0]=0;v.click(storyLabel("上一则"));return false;}
            }
            return true;
        });
    }
    private static void chapter(Route actor,String photo){words(actor,-1,false,photo);}
    private static void consider(Route actor,int target,String photo){
        waitFor("inspect "+actor.name()+" choice "+target,v->{
            var page=actor.sheet(v.c);
            var choices=page.options();
            int option=resolve(page,target);
            if(option>=choices.length)return true;
            String group=storyLabel("查看答复 ")+choices.length;
            if(v.find(group)!=null){v.click(group);return false;}
            if((boolean)read(v.chronicle,"expanded")){
                v.button(storyLabel("返回原话"));
                for(var o:choices)v.option(o.label());
                if(option==0&&"confirm-small".equals(photo))shot(actor,"choices-small");
            }
            v.option(choices[option].label()).hit(v.map);return true;
        });
        words(actor,target,false,photo);
    }
    private static void inspect(Route actor){
        for(int i=0;i<5;i++){
            int option=i;
            consider(actor,i,i==0?"confirm-small":null);
            act("cancel choice "+i,v->{
                if(option<actor.sheet(v.c).options().length)v.click(storyLabel("返回本章"));
            });
        }
        consider(actor,0,null);
        act("turn with old controls",v->{
            previous=v.c;
            boolean review=v.position("review")>=0;
            var old=v.button(!review?peopleLabel("交谈"):v.find(storyLabel("确认答复"))!=null?storyLabel("确认答复"):storyLabel("返回本章"));
            press(v.map,GLFW_KEY_RIGHT);
            old.hit(v.map);
        });
        act("next person",v->{
            check(number(v.people,"id")==actor.id()+1&&(boolean)read(v.people,"story")&&v.position("review")==-1,
                  "turn kept pending reply");
            press(v.map,GLFW_KEY_LEFT);
        });
        act("back to speaker",v->{
            v.who(actor,true);
            check(v.c==previous&&v.position("review")==-1,"stale seal accepted");
        });
    }
    private static void reread(Route actor,String photo){
        act("read history",v->{
            int count=actor.sheet(v.c).history().length;
            if(count>0)v.click(storyLabel("往事 ")+count);
        });
        words(actor,-1,true,photo);
        act("older entry",v->{
            int count=actor.sheet(v.c).history().length;
            if(count==0)return;
            check(v.position("memory")==0,"missed oldest entry");
            if(count>1)v.click(storyLabel("下一则"));
        });
        act("return to chapter",v->{
            int count=actor.sheet(v.c).history().length;
            if(count==0)return;
            check(v.position("memory")==Math.min(count-1,1),"cannot read next entry");
            v.click(storyLabel("返回本章"));
        });
    }
    private static void sign(Route actor,int choice,int silver,int completed){
        consider(actor,choice,scenario.equals("reunions")?null:choice==REPORT?"report-small":"decision-small");
        int[] packet={-1};
        act("sign "+actor.name()+" "+choice,v->{
            var page=actor.sheet(v.c);
            int index=resolve(page,choice);
            check(v.position("review")==index&&page.options()[index].available(),"reply unavailable");
            if(choice==REPORT)check(page.options()[index].label().equals(SurveyCopy.text("Stories","向")+
                actor.name()+SurveyCopy.text("Stories","复命")),"wrong addressee or failed hand-in");
            packet[0]=page.options()[index].packet();
            previous=v.c;
            var seal=v.button(storyLabel("确认答复"));
            seal.hit(v.map);seal.hit(v.map);
        });
        waitFor("acknowledge "+actor.name()+" "+choice,v->{
            if(v.c==previous)return false;
            v.who(actor,true);
            var page=actor.sheet(v.c);
            check(v.position("review")==-1&&v.c.stories.stage(actor.key())==completed&&
                  java.util.Arrays.stream(page.options()).noneMatch(o->o.packet()==packet[0]),
                  "old seal still live "+page.chapter()+" "+page.guide());
            if(silver>=0)check(v.c.gold==previous.gold-silver,"unexpected silver transfer "+previous.gold+" -> "+v.c.gold);
            check(page.history().length==completed,"missing history");
            if(!v.c.stories.busy(actor.key())){
                check(!page.speech().isBlank(),"missing response");
                if(actor.id()==0&&completed==1)firstReply=v.c.time;
            }
            answers++;
            trace("CHAPTERS_SEAL name="+actor.name()+" choice="+choice+" packet="+packet[0]+" stage="+completed+
                  " silver="+previous.gold+"->"+v.c.gold+" trust="+actor.trust(previous)+"->"+actor.trust(v.c)+
                  " memories="+page.history().length+" speech="+page.speech());
            return true;
        });
    }
    private static void duty(Route actor){
        if(actor.id()==0){
            sign(actor,1,0,1);
        }else if(actor.id()==1){
            change("short by one silver",c->c.gold=11);
            consider(actor,0,"blocked-small");
            act("insufficient funds",v->{
                var offer=actor.sheet(v.c).options()[0];
                check(!offer.available()&&!offer.blocked().isBlank()&&v.find(storyLabel("确认答复"))==null,
                      "missing silver condition");
            });
            change("exactly twelve",c->c.gold=12);
            act("old lock dismissed",v->check(v.position("review")==-1,"old terms still shown"));
            sign(actor,0,12,0);
            chapter(actor,"duty-small");
            change("one tick short of eight hours",c->{
                for(int i=0;i<79;i++){c.time++;c.stories.tick(c);}
            });
            act("cannot report early",v->{
                var page=actor.sheet(v.c);
                check(v.c.stories.stage(actor.key())==0&&java.util.Arrays.stream(page.options())
                    .noneMatch(o->(o.packet()&31)==HAND_IN&&o.available()),"early report");
            });
            change("eighth hour",c->{c.time++;c.stories.tick(c);});
            sign(actor,REPORT,0,1);
        }else{
            sign(actor,1,0,0);
            chapter(actor,"duty-small");
            act("check destination",v->{
                check(actor.sheet(v.c).place()==38&&v.c.here==37,"wrong destination");
                v.button(storyLabel("前往"));v.button(storyLabel("定位"));
            });
            change("deliver the order",c->travel(c,38));
            sign(actor,REPORT,0,1);
        }
        change("reload completed chapter",c->check(c.stories.stage(actor.key())==1,"missing chapter"));
        chapter(actor,"reply-small");
        reread(actor,"record-small");
        size(false,false);
        chapter(actor,"reply");
    }
    private static void route(Route actor){
        size(false,false);
        change("advance to "+actor.site(),c->arrange(c,actor));
        enter(actor);
        act("verify first chapter",v->{
            var page=actor.sheet(v.c);
            check(page.chapter().contains(actor.chapter())&&page.options().length>=2&&page.options().length<=5,
                  "wrong first chapter "+page.chapter()+" "+page.guide());
        });
        chapter(actor,"open");
        size(384,288,false);chapter(actor,"compact");
        size(392,278,true);chapter(actor,null);
        size(true,false);chapter(actor,"open-small");
        size(true,true);chapter(actor,"serif-small");
        inspect(actor);
        size(true,false);duty(actor);
        act("ordinary again",v->v.click(peopleLabel("交谈")));
        act("still able to talk",v->{ordinary(v,actor);press(v.map,GLFW_KEY_P);});
    }
    private static void continuation(){
        Route actor=ROUTES[0];
        size(true,false);
        change("last tick before reunion",c->{
            check(firstReply>0&&c.time<firstReply+719&&c.tales.with(0),"missing first answer");
            c.time=firstReply+719;c.tales.links[0].trust=8;travel(c,0);
        });
        act("return to P",v->press(v.map,GLFW_KEY_P));
        act("resume story",v->{
            if((boolean)read(v.people,"story"))v.who(actor,true);
            else{v.who(actor,false);v.click(peopleLabel("人物线"));}
        });
        act("too early",v->check(!v.c.stories.ready(v.c,0)&&actor.sheet(v.c).options().length==0,
                                 "three-day interval not enforced"));
        change("exactly three days",c->{c.time++;c.stories.tick(c);});
        chapter(actor,"second-small");
        sign(actor,0,0,1);
        act("follow the previous promise",v->check(actor.sheet(v.c).place()==12&&v.c.stories.busy(0),
                                                 "wrong follow-up to the earlier conversation"));
        change("second destination",c->travel(c,12));
        sign(actor,REPORT,0,2);
        change("third chapter",c->{c.time+=720;c.tales.links[0].trust=12;travel(c,9);});
        size(true,true);chapter(actor,"third-small");
        sign(actor,1,0,2);
        change("stay one day",c->{
            for(int i=0;i<240;i++){c.time++;c.stories.tick(c);}
        });
        sign(actor,REPORT,0,3);
        change("fourth chapter",c->{c.time+=720;c.tales.links[0].trust=16;travel(c,12);});
        size(true,false);chapter(actor,"fourth-small");
        sign(actor,1,0,4);
        change("reload final record",c->check(c.stories.stage(0)==4&&!c.stories.busy(0),"unfinished story"));
        chapter(actor,"final-small");
        reread(actor,"four-records-small");
        size(false,false);chapter(actor,"final");
        act("open last record",v->v.click(storyLabel("往事 ")+4));
        act("last record appears first",v->{
            check(v.position("memory")==3,"wrong memory");shot(actor,"records");v.click(storyLabel("返回本章"));
        });
        act("return to regular dialogue",v->v.click(peopleLabel("交谈")));
        act("talk after the ending",v->{ordinary(v,actor);press(v.map,GLFW_KEY_P);});
    }
    private static void plan(){
        firstReply=0;
        size(true,true);
        roster(false);roster(true);
        act("close portrait list",v->press(v.map,GLFW_KEY_P));
        for(var actor:ROUTES)route(actor);
        continuation();
        act("returned to the map",v->check(!open(v.map)&&portraits==Dominion.LORDS.length+Roadfolk.ALL.length&&
                                         answers==10&&blocked>0&&entries==7,
                                         "incomplete readings"));
    }
    static void tick(Minecraft mc){
        run(mc,"chapters",SurveyChapters::plan,()->"portraits="+portraits+" reviews="+reviews+
            " replies="+answers+" blocked="+blocked+" entries="+entries+" leavesTurned="+turns);
    }

    // Each return starts with a campaign played forward by the manuscript replay.
    // The P key, list entry, page turns, signatures and actual envoy replies stay live.
    static void loadReturn(int code){
        act("load chapter "+code,v->{
            previous=v.c;
            SurveyTowns.drive(v.mc,p->stage(p,c->{
                if(code==543&&!c.routes.recent(c)){
                    c.career.realm=c.compact.decrees.effective(1);c.career.rank=1;
                }
            },code));
        });
        waitFor("read restored chapter "+code,v->v.c!=previous&&
            (code<0||v.c.stories.stage(code/100)==(code==543?3:code/10%10)));
    }
    private static Route reunion(int code,String label){
        int k=code/100;
        var actor=new Route(label,false,k,-1);
        loadReturn(code);
        act("P "+label,v->press(v.map,GLFW_KEY_P));
        act("choose companion list",v->v.click(peopleLabel("旅伴")));
        act("directory",v->v.click(peopleLabel("名录")));
        act("listed "+label,v->{
            check((boolean)read(v.people,"index"),"missing directory");
            if(code==243)photo("tracks-index");
            String name=Stories.role(v.c,k)+" "+actor.name();
            v.click(v.find(name)!=null?name:actor.name());
        });
        act("show dialogue "+label,v->{
            // P may resume a pending chapter. The index honours the current
            // mode when another entry is picked. Also inspect the normal page.
            if((boolean)read(v.people,"story")){
                v.who(actor,true);
                v.click(v.c.stories.vanished(k)?peopleLabel("手记"):v.c.stories.retired(k)?peopleLabel("近况"):peopleLabel("交谈"));
            }
        });
        act("current status "+label,v->{
            v.who(actor,false);
            if(code==543){v.click(peopleLabel("人物线"));return;}
            String recent=v.c.stories.recent(v.c,k);
            StringBuilder visible=new StringBuilder();
            for(Ink line:v.ink)visible.append(line.text);
            check(!recent.isBlank()&&visible.toString().contains(recent),"lost status "+recent);
            var greeting=Courtesy.answer(v.c,Courtesy.WAVE,6,k,false);
            if(code==243){
                check(v.c.stories.vanished(k)&&greeting==null&&!visible.toString().contains("“"+recent),
                      "narration presented as conversation");
            }else{
                check(greeting!=null&&greeting.words().equals(recent),"wrong greeting "+label);
                if(code==342){
                    var actor3d=(Soldier)read("ConversationActor","current");
                    check(actor3d.gesture()==Motion.CALM&&recent.equals("……")&&!visible.toString().contains("“……”")&&visible.toString().contains(SurveyCopy.text("Tales","锤声没停。")),"spoken greeting");
                    for(int i=Courtesy.SALUTE;i<=Courtesy.PALM;i++)
                        check(Courtesy.answer(v.c,i,6,k,true).words().equals(recent),"speech after silence");
                }else{
                    check(v.c.stories.retained(k)&&v.c.tales.where(k)==v.c.here,"wrong post");
                    v.option(peopleLabel("步行相见"));
                }
            }
            portraitsChecked++;
            photo(label);
        });
        return actor;
    }
    private static void reunionsPlan(){
        opening=null;portraitsChecked=postures=0;
        size(true,false);
        var lost=reunion(243,"tracks");
        act("read the record",v->v.click(peopleLabel("人物线")));
        chapter(lost,"story");
        act("open old choices",v->v.click(storyLabel("往事 ")+4));
        words(lost,-1,true,"history");
        act("return from memory",v->v.click(storyLabel("返回本章")));
        act("leave tracks",v->press(v.map,GLFW_KEY_P));
        size(true,true);
        reunion(342,"anvil");
        act("leave forge",v->press(v.map,GLFW_KEY_P));
        size(false,false);
        var ferry=reunion(141,"ferry");
        change("leave the ferry",c->travel(c,0));
        act("directions to actual post",v->{
            v.who(ferry,false);
            int site=v.c.tales.where(1);
            check(site==21&&v.find(peopleLabel("步行相见"))==null,"still at ferry");
            v.option(peopleLabel("去")+v.c.sites.get(site).name);v.option(peopleLabel("舆图定位"));
            photo("ferry-routes");press(v.map,GLFW_KEY_P);
        });
        size(true,false);
        var interpreter=reunion(543,"milo");
        sign(interpreter,2,0,3);
        for(int i=0;i<3;i++){
            int topic=i;
            waitFor("envoy "+i,v->{
                v.who(interpreter,true);
                var task=v.c.stories.tasks;
                check(v.envoy()&&task.topic()==topic&&task.posture()==2-topic,"wrong mood or speaker");
                Soldier actor=(Soldier)read("ConversationActor","current");
                if(topic==1&&actor.gesture()!=Motion.CRAFT)return false;
                if(age<(topic==0?11:topic==1?6:3))return false;
                photo("envoy-"+(topic+1));
                postures|=1<<task.posture();return true;
            });
            chapter(interpreter,null);
            if(i==0){
                act("open interpreter memory",v->v.click(storyLabel("往事 ")+3));
                act("the record belongs to Milo",v->{
                    v.who(interpreter,true);check(!v.envoy(),"witness spoke in historical record");v.click(storyLabel("返回本章"));
                });
                size(false,false);
            }
            if(i==2)size(true,true);
            // The four-hour meeting can cross payday.
            sign(interpreter,0,i==2?-1:0,i==2?4:3);
        }
        act("translation concluded",v->{
            check(!v.envoy()&&(boolean)read(v.c.stories.tasks,"accord")&&postures==7&&answers==4&&portraitsChecked==3,
                  "incomplete negotiation");
            photo("agreement");press(v.map,GLFW_KEY_P);
        });
        loadReturn(-1);
    }
    static void reunions(Minecraft mc){
        run(mc,"reunions",SurveyChapters::reunionsPlan,()->"companions="+portraitsChecked+" postures="+postures+
            " replies="+answers+" memories="+entries);
    }

    // Shared with the council survey. A combined run gets a fresh world, input recorder
    // and command queue for each mode. No public Minecraft profile is accepted.
    private static void begin(Minecraft mc,Runnable plan){
        check(mc.hasSingleplayerServer()&&scratch!=null&&scratch.startsWith("Survey")&&
              scenario.equals(System.getProperty("blockcrown.survey")),"no survey context");
        width=mc.getWindow().getWidth();height=mc.getWindow().getHeight();
        scale=mc.options.guiScale().get();originalFont=serif();
        recording=true;started=true;mc.getToasts().clear();
        plan.run();
        waitFor("restore font",v->{
            if(serif()==originalFont)return true;
            press(v.map,GLFW_KEY_F7);return false;
        });
    }
    private static String tag(){return scenario.toUpperCase(java.util.Locale.ROOT);}
    private static void finish(Minecraft mc,Supplier<String> summary){
        recording=false;finished=true;
        if(started){
            if(mc.screen instanceof CampaignScreen map&&serif()!=originalFont)press(map,GLFW_KEY_F7);
            resize(mc,width,height,scale);
        }
        trace(tag()+"_END errors="+errors+" "+summary.get()+" saves="+saves+
              " clicks="+clicks+" photos="+photos+" ticks="+ticks);
        Survey.complete(mc);
    }
    static void run(Minecraft mc,String mode,Runnable plan,Supplier<String> summary){
        if(!mode.equals(scenario)||!java.util.Objects.equals(world,scratch)){
            scenario=mode;world=scratch;steps.clear();started=recording=finished=false;
            ticks=age=clicks=answers=reviews=photos=blocked=turns=entries=portraits=errors=saves=0;
            previous=null;paint=null;fault=null;
        }
        if(finished)return;
        try{
            check(fault==null,fault);
            check(++ticks<4500&&++age<240,"timeout "+mc.screen);
            if(!(mc.screen instanceof CampaignScreen map)||mc.getOverlay()!=null)return;
            if(!started){begin(mc,plan);age=0;return;}
            if(steps.isEmpty()){finish(mc,summary);return;}
            Campaign c=(Campaign)read(map,"c");
            if(age<3||watching(map)&&(paint==null||paint.map!=map||paint.state!=c))return;
            check((c.paused||(scenario.equals("home")||scenario.equals("homestead"))&&c.residing()||scenario.equals("cargo")&&c.naval.sailing()||
                scenario.equals("fair")&&tab(map,"MAP")&&c.encounter<0&&!c.naval.sailing())&&c.seed==143748L,"unexpected client state");
            var current=steps.getFirst();
            if(current.run.test(new View(mc,map,c))){
                steps.removeFirst();age=0;
            }
            paint=null;
        }catch(RuntimeException|AssertionError ex){
            errors++;
            trace(tag()+"_ERROR at="+(steps.isEmpty()?"start/end":steps.getFirst().title())+" age="+age+" "+ex);
            if(recording&&mc.screen instanceof CampaignScreen)photo("stall");
            finish(mc,summary);
        }
    }
}
