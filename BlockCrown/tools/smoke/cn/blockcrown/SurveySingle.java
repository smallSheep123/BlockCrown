package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.FamilyTalk;
import cn.blockcrown.sim.KinPortrait;
import cn.blockcrown.sim.SideWords;
import cn.blockcrown.sim.SingleStage;
import cn.blockcrown.sim.Stories;
import cn.blockcrown.sim.TiesStage;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.SingleStage.*;

/** Start at the live market tab and use the house key in the shop header.
 * A family is never injected. Only arrival dates and the party's location
 * are advanced by a test fixture between the signed decisions. */
final class SurveySingle {
    private static int loads,visits,signed,voices,arrival,job,features;
    private static String name;
    private static CompoundTag opening;
    private static Campaign previous;
    private static volatile String fault,expected;
    private static String state(Campaign c){
        return c.day()+"/"+c.time+"/"+c.here+"/"+c.gold+"/"+Net.JSON.toJson(c.household);
    }
    private static void install(ServerPlayer p,Consumer<Campaign> clock){
        try{
            var s=p.getServer();
            check(s!=null&&"single".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&s.isSingleplayerOwner(p.getGameProfile())&&
                s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==s.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a local survey");
            var live=CampaignData.get(p);
            check(live!=null&&live.state.paused&&live.state.seed==143748L&&live.state.battles==0&&
                live.state.encounter<0&&!live.state.residing()&&!live.state.mission.active(),"unexpected campaign");
            if(opening==null){
                check(clock!=null&&live.state.time==60&&live.state.household.partner()<0&&
                    live.state.household.houseSite()<0&&live.state.household.children()==0,"no fresh opening");
                opening=live.save(new CompoundTag()).copy();
            }
            var draft=CampaignData.load(clock==null?opening.copy():live.save(new CompoundTag()));
            if(clock!=null){
                check(state(draft.state).equals(state(live.state)),"changed on first reload");
                clock.accept(draft.state);
            }
            civilian(draft.state);
            var tag=draft.save(new CompoundTag());
            check(tag.getInt("version")==CampaignData.FORMAT,"old data format");
            var saved=CampaignData.load(tag);
            check(state(saved.state).equals(state(draft.state))&&saved.state.household.valid(saved.state)&&
                Council.entries(saved.state,Council.HOMES).equals(Council.entries(draft.state,Council.HOMES))&&
                java.util.Objects.equals(KinPortrait.of(saved.state,0),KinPortrait.of(draft.state,0)),"changed household on reload");
            s.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(saved==CampaignData.get(p),"wrong installed ledger");
            saved.setDirty();expected=state(saved.state);Net.sendView(p,saved.state,0);
        }catch(RuntimeException|AssertionError e){fault=e.toString();}
    }
    private static void load(String note,Consumer<Campaign> clock){
        act("prepare "+note,v->{previous=v.c;expected=null;SurveyTowns.drive(v.mc,p->install(p,clock));});
        waitFor("load "+note,v->{
            check(fault==null,fault);
            if(v.c==previous||expected==null)return false;
            String actual=state(v.c);
            if(!expected.equals(actual)){
                int i=0;while(i<Math.min(expected.length(),actual.length())&&expected.charAt(i)==actual.charAt(i))i++;
                throw new AssertionError("client diverged from NBT "+note+" at "+i+" expected "+
                    expected.substring(Math.max(0,i-20),Math.min(i+48,expected.length()))+" got "+
                    actual.substring(Math.max(0,i-20),Math.min(i+48,actual.length())));
            }
            // sendView synchronises an existing journal without switching tabs.
            check(tab(v.map,"MAP")||tab(v.map,"REALM"),"unexpected tab after reload "+read(v.map,"tab"));
            civilian(v.c);loads++;return true;
        });
    }
    private static String view(View v){return read(v.council,"view").toString();}
    private static void reading(View v,int id){
        check(tab(v.map,"REALM")&&number(v.court,"landPage")==3&&number(v.council,"section")==Council.HOMES&&
            Integer.valueOf(id).equals(read(v.council,"selected"))&&view(v).equals("LETTER"),
            "expected family sheet "+id+" got "+read(v.council,"selected")+"/"+view(v));
        checkPage(Council.page(v.c,id));
        for(var i:v.ink)clean(i.text());
    }
    private static void market(String shot){
        act("open town market",v->{
            var tabs=((List<?>)read(v.map,"actions")).stream().map(a->new Box(read(a,"box")))
                .filter(a->a.y()==21&&a.h()==18).sorted(Comparator.comparingInt(Box::x)).toList();
            check(tabs.size()==10,"no campaign tab bar");tabs.get(2).hit(v.map);
        });
        act("house in the market",v->{
            check(tab(v.map,"TRADE"),"not in the market");
            var control=v.button(SideWords.HOUSE_BUTTON);
            check(control.y()<=v.panel.y()+8&&control.w()>=v.require(SideWords.HOUSE_BUTTON).box().w(),"not the house shortcut");
            photo(shot);control.hit(v.map);
        });
        act("house open",v->{reading(v,HOUSE);visits++;});
    }
    private static void next(View v){
        int left=(boolean)read(v.council,"narrow")?number(v.council,"x"):number(v.council,"split")+8;
        for(var row:v.ink)if(row.box().x()>=left&&(row.text().equals("下页")||row.text().equals(">")))
            for(var b:v.buttons)if(b.contains(row.box())){b.hit(v.map);return;}
        throw new AssertionError("missing next page");
    }
    private static String flat(CharSequence text){return text.toString().replaceAll("[\\s　]+","");}
    private static Stories.Option option(Campaign c,int page,int act){
        return Arrays.stream(Council.page(c,page).options()).filter(o->(o.packet()&31)==act).findFirst()
            .orElseThrow(()->new AssertionError("absent option "+page+"/"+act));
    }
    private static void sign(int page,int action,String shot,Consumer<Campaign> after){
        StringBuilder terms=new StringBuilder();
        act("begin "+page+"/"+action,v->{
            reading(v,page);
            var offer=option(v.c,page,action);
            check(offer.available(),"unreachable "+offer);
            previous=v.c;
            String menu=page==HOUSE?"料理家宅":"商量";
            if(v.find(menu)!=null)v.click(menu);
            else v.option(offer.label()).hit(v.map);
        });
        waitFor("choose "+shot,v->{
            check(v.c==previous,"sent before reviewing");
            if(view(v).equals("CHECK"))return true;
            check(view(v).equals("ACTIONS"),"missing choices");
            var label=option(v.c,page,action).label();
            if(v.find(label)==null&&v.ink.stream().noneMatch(i->i.text().endsWith("…")&&i.text().length()>2&&
                label.startsWith(i.text().substring(0,i.text().length()-1)))){
                check(number(v.council,"choicePage")+1<number(v.council,"choicePages"),"missing label "+label);
                next(v);return false;
            }
            v.option(label).hit(v.map);return true;
        });
        waitFor("terms "+shot,v->{
            var o=option(v.c,page,action);
            check(v.c==previous&&view(v).equals("CHECK")&&o.equals(read(v.council,"review")),"wrong selection");
            for(var i:v.ink){clean(i.text());terms.append(i.text());}
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                check(v.find("就这么办")==null,"signed before seeing terms");next(v);return false;
            }
            var shown=flat(terms);
            check(shown.contains(flat(o.label()))&&shown.contains(flat(o.hint())),"incomplete terms "+shown);
            if(page==HOUSE&&action==19)check(shown.contains("180银"),"wrong purchase price");
            if(page==CHILDREN&&action==17){
                arrival=v.c.day()+14;
                check(shown.contains(name)&&shown.contains("14岁")&&shown.contains("第"+arrival+"日"),"wrong candidate "+shown);
                check(shown.contains(SideWords.PAPER_NOTE),"missing intake note "+shown);
            }
            if(page==762&&action==22){
                job=v.c.day()+56;
                check(shown.contains(SideWords.TRADE_ONE)&&shown.contains("第"+job+"日"),"wrong job or start date "+shown);
            }
            v.button("就这么办");photo(shot);return true;
        });
        act("sign "+shot,v->{
            check(v.c==previous&&view(v).equals("CHECK"),"pre-empted signature");
            var seal=v.button("就这么办");seal.hit(v.map);seal.hit(v.map);
        });
        waitFor("commit "+shot,v->{
            if(v.c==previous)return false;
            check(v.c.time==previous.time&&v.c.here==previous.here&&v.c.gold==previous.gold-(page==HOUSE&&action==19?180:0)&&
                TiesStage.revision(v.c)==TiesStage.revision(previous)+1,"clock, fee or duplicate debit "+shot);
            owner(v.c);clean(v.c.message);after.accept(v.c);
            if(page==HOUSE&&action==21){
                reading(v,CHILDREN); // automatic navigation only, no shortcut
                check(read(v.council,"reading")==null&&Council.page(v.c,CHILDREN).speaker()<0,"unexpected actor at enquiry");
                photo(visits==2?"consider":"choose");
            }
            if(childRoot(page)==GROWTH){
                var answer=(Council.Sheet)read(v.council,"receipt");
                checkPage(answer);
                check(view(v).equals("CLOSED")&&String.join("\n",answer.lines()).equals(v.c.message)&&
                    v.c.household.history().get(0).words().equals(v.c.message),"lost child reply "+v.c.message);
            }
            signed++;
            Survey.trace("SINGLE_SIGN "+page+"/"+action+" day="+v.c.day()+" site="+v.c.here+" children="+v.c.household.children());
            return true;
        });
    }

    private static void inspect(Campaign c){
        child(c,arrival,name);
        var face=KinPortrait.of(c,0);
        if(features==0)features=face.features();
        check(face.features()==features,"different face on reload or birthday");
    }
    private static void ask(int q,String shot){
        act("ask "+q,v->{
            reading(v,764);previous=v.c;
            v.click(FamilyTalk.label(q));
        });
        act("talk "+q,v->{
            check(v.c==previous&&number(v.council,"question")==q&&view(v).equals("LETTER"),"question committed an order");
            var doc=(Council.Sheet)read(v.council,"document");
            var ref=FamilyTalk.ask(v.c,764,q);
            check(doc!=null&&ref!=null&&doc.subtitle().equals(ref.subtitle())&&Arrays.equals(doc.lines(),ref.lines())&&
                (q==FamilyTalk.PRIVATE?doc.options().length==3:doc.options().length==0),"different conversation");
            if(q<FamilyTalk.PRIVATE){
                SurveyTable.checkRelative(v,764,KinPortrait.FIRST);
                Object voice=read(v.council,"reading");
                check(voice!=null&&doc.lines()[0].contains(read(voice,"words").toString()),"wrong speaker");
            }
            for(var i:v.ink)clean(i.text());
            if(shot!=null)photo(shot);
        });
    }
    private static void turn(int id){
        act("choose topic "+id,v->v.click(childTab(id)));
        act("topic "+id,v->{reading(v,id);inspect(v.c);});
    }
    /** The age-14 local conversation and adult replies must animate the
     * adopted person. The written answer from another town must stay silent. */
    private static void spoken(int id,boolean answer,String shot){
        waitFor("speaker "+shot,v->{
            inspect(v.c);
            var page=answer?(Council.Sheet)read(v.council,"receipt"):Council.page(v.c,id);
            checkPage(page);
            String line=Arrays.stream(page.lines()).filter(s->KinPortrait.speaking(v.c,id,s)==KinPortrait.FIRST)
                .findFirst().orElseThrow(()->new AssertionError("no local voice "+id+" "+Arrays.toString(page.lines())));
            String words=line.substring(line.indexOf('“')+1,line.lastIndexOf('”'));
            Object current=read(v.council,"reading");
            if(current==null||!words.equals(read(current,"words"))){
                check(number(v.council,"leaf")+1<number(v.council,"leaves"),"speaker missing from last leaf");
                next(v);return false;
            }
            SurveyTable.checkRelative(v,id,KinPortrait.FIRST);
            check(number(current,"id")==KinPortrait.FIRST&&line.startsWith(name+"：“")&&
                words.equals(read(v.council,"voice"))&&words.equals(read("ConversationPortrait","sentence")),
                "unrelated or silent portrait "+id);
            Survey.trace("SINGLE_VOICE id="+id+" person="+name+" age="+KinPortrait.of(v.c,0).age()+
                " features="+features+" words="+words);
            photo(shot);voices++;return true;
        });
    }
    private static void plan(){
        previous=null;opening=null;fault=expected=name=null;features=signed=visits=loads=voices=0;
        size(true,false);load("landless",SingleStage::start);
        market("market-small");
        sign(HOUSE,19,"deed",c->enquiry(c,false));
        load("deed",c->enquiry(c,false));
        size(true,true);market("market-serif");
        sign(HOUSE,21,"enquire",c->{enquiry(c,true);name=candidate(c,14);});
        sign(CHILDREN,3,"later",c->enquiry(c,false));
        load("no contract",c->enquiry(c,false));
        size(false,false);market("market");
        sign(HOUSE,21,"again",c->{enquiry(c,true);check(name.equals(candidate(c,14)),"candidate rerolled");});
        sign(CHILDREN,17,"teen",c->waiting(c,arrival));
        load("signed adoption",c->waiting(c,arrival));
        load("day thirteen",c->{days(c,13);waiting(c,arrival);});
        SurveyTable.show(CHILDREN,"one-day");
        load("day fourteen",c->{days(c,1);child(c,arrival,name);});
        SurveyTable.show(GROWTH,"at-home");
        act("teen arrived",v->{reading(v,GROWTH);inspect(v.c);check(KinPortrait.of(v.c,0).age()==14,"wrong age");});
        turn(764);ask(2,"new-room");ask(3,"hope");ask(1,"busy");
        turn(758);spoken(758,false,"school");
        turn(760);
        act("no assigned trip",v->{check(Council.page(v.c,760).options().length==0,"journey before any trade");photo("journey");});
        load("settled in",c->{days(c,28);child(c,arrival,name);});
        SurveyTable.show(GROWTH,"quiet");
        act("no imposed troubles",v->{
            check(read(v.council,"reading")==null&&v.find(FamilyTalk.label(4))==null,"started the story unasked");
            SurveyTable.checkRelative(v,GROWTH,KinPortrait.FIRST);
        });
        turn(764);ask(4,null);ask(2,"settled");ask(4,null);spoken(764,false,"question");
        sign(764,12,"listen",c->child(c,arrival,name));spoken(764,true,"answer");
        load("adult without training",c->{adult(c,arrival);child(c,arrival,name);});
        SurveyTable.show(762,null);spoken(762,false,"adult");
        sign(762,22,"accounts",c->work(c,job,false));spoken(762,true,"apprentice");
        load("still learning",c->{days(c,55);work(c,job,false);});
        SurveyTable.show(762,"working-tomorrow");
        act("not working early",v->{
            inspect(v.c);
            check(Arrays.stream(Council.page(v.c,762).options()).noneMatch(o->(o.packet()&31)==27),"moved before starting");
        });
        load("open for business",c->{days(c,1);work(c,job,true);elsewhere(c);});
        SurveyTable.show(762,"other-town");
        sign(762,27,"settle",c->settled(c,job));
        act("letter, not an in-person meeting",v->{
            inspect(v.c);
            var sheet=(Council.Sheet)read(v.council,"receipt");
            check(sheet.speaker()==-1&&Arrays.stream(sheet.lines()).noneMatch(s->KinPortrait.speaking(v.c,762,s)>=0)&&
                read(v.council,"reading")==null&&v.c.message.contains(v.c.sites.get(v.c.here).name),
                "letter displayed a speaker or lost the address");
            photo("letter");
        });
        load("independent address",c->{days(c,1);settled(c,job);});
        SurveyTable.show(762,"new-address");
        sign(762,21,"visit",c->settled(c,job));spoken(762,true,"visit-reply");
        load("original",null);
        act("restore",v->{
            check(v.c.time==60&&v.c.here==0&&v.c.household.houseSite()<0&&v.c.household.children()==0&&
                visits==3&&loads==12&&signed==9&&voices==6,"incomplete route "+visits+"/"+loads+"/"+signed+"/"+voices);
            previous=null;opening=null;expected=null;
        });
    }
    static void tick(Minecraft mc){
        run(mc,"single",SurveySingle::plan,()->"markets="+visits+" signed="+signed+" nbt="+loads+" voices="+voices);
    }
}
