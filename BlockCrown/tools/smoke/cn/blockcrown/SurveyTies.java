package cn.blockcrown;

import cn.blockcrown.sim.*;
import cn.blockcrown.client.VisagePaint;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.util.Arrays;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.FamilyPages.*;
import static org.lwjgl.glfw.GLFW.*;

/** A disposable campaign. Take the two paths from one genuine save at the
 * fork; family decisions and their consequences only come from signed pages. */
final class SurveyTies {
    private enum Save { START, MOVE, FORK, RESUME, HOLD, RESTORE, FINISH }
    private static CompoundTag opening,fork,promise;
    private static volatile String failure;
    private static volatile int loads;
    private static Campaign prior;
    private static int signatures,locked,bridges,leaves,readings,portraits;
    private static String untouched;

    private static String ledger(Campaign c){
        return c.time+"/"+c.here+"/"+c.gold+"/"+c.renown+"/"+c.tracking+"/"+c.encounter+"/"+
            Net.JSON.toJson(c.household)+"/"+Net.JSON.toJson(c.honour)+"/"+Net.JSON.toJson(c.audience)+"/"+
            Net.JSON.toJson(Council.page(c,KIN))+"/"+Net.JSON.toJson(Council.entries(c,4))+"/"+Net.JSON.toJson(Council.entries(c,Council.HOMES));
    }
    private static void clean(View v){check(untouched.equals(ledger(v.c)),"navigation changed a relationship, purse or location");}
    private static void server(ServerPlayer player,Save kind,Consumer<Campaign> setup){
        try{
            var server=player.getServer();
            check(server!=null&&"ties".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(player.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                player.level()==server.overworld()&&!player.getPersistentData().contains(Battle.BACKUP),"wrong survey world");
            var current=CampaignData.get(player);var state=current.state;
            check(state.seed==143748L&&state.paused&&state.encounter<0&&state.battles==0&&!state.mission.active(),"not at rest");
            if(kind==Save.START){
                check(opening==null&&state.time==60&&state.household.partner()<0,"not the opening");
                opening=current.save(new CompoundTag()).copy();
            }
            if(kind==Save.FORK){
                check(state.household.fondness(0)==13&&state.household.progress(state,0).choice()==1&&
                    !state.household.friend(0)&&state.household.partner()<0,"wrong branch");
                fork=current.save(new CompoundTag()).copy();
            }
            if(kind==Save.HOLD){
                check(state.household.partner()==0&&state.household.venue()==1&&state.domain.held(state)==0,"wrong wedding");
                promise=current.save(new CompoundTag()).copy();
            }
            var input=kind==Save.RESUME?fork.copy():kind==Save.RESTORE?promise.copy():
                kind==Save.FINISH?opening.copy():current.save(new CompoundTag());
            var data=CampaignData.load(input);
            setup.accept(data.state);
            var stored=CampaignData.load(data.save(new CompoundTag()));
            check(ledger(data.state).equals(ledger(stored.state)),"wrong progress after reload");
            server.overworld().getDataStorage().set("blockcrown_"+player.getStringUUID(),stored);
            check(CampaignData.get(player)==stored,"storage did not install");
            loads++;stored.setDirty();Net.sendView(player,stored.state,0);
        }catch(AssertionError|RuntimeException ex){failure=ex.toString();}
    }
    private static void prepare(Save step,Consumer<Campaign> setup){
        act("prepare "+step,v->{prior=v.c;SurveyTowns.drive(v.mc,p->server(p,step,setup));});
        waitFor("reload "+step,v->{
            check(failure==null,failure);
            if(v.c==prior)return false;
            untouched=ledger(v.c);
            return true;
        });
    }
    private static void move(int site,int hours){prepare(Save.MOVE,c->TiesStage.move(c,site,hours));}
    private static Object pane(View v){return read(v.people,"parley");}
    private static void personal(View v){
        clean(v);
        check(tab(v.map,"PEOPLE")&&(boolean)read(v.people,"family")&&!(boolean)read(v.people,"index")&&
            number(pane(v),"address")==KIN&&number(v.people,"id")==0,"wrong person");
    }
    private static void visit(){
        act("press P",v->{clean(v);if(tab(v.map,"PEOPLE"))press(v.map,GLFW_KEY_P);press(v.map,GLFW_KEY_P);});
        act("choose kin",v->v.click("亲友"));
        waitFor("find relative",v->{
            if(number(v.people,"id")!=0){press(v.map,GLFW_KEY_LEFT);return false;}
            personal(v);v.button("来往");return true;
        });
    }
    private static Stories.Option option(Campaign c,int page,int code){
        return Arrays.stream(Council.page(c,page).options()).filter(o->(o.packet()&31)==code)
            .findFirst().orElseThrow(()->new AssertionError("missing "+page+"/"+code));
    }
    private static boolean select(View v,String label){
        if(v.find(label)==null&&v.ink.stream().noneMatch(i->i.text().endsWith("…")&&
            i.text().length()>=3&&label.startsWith(i.text().substring(0,i.text().length()-1))))return false;
        v.option(label).hit(v.map);return true;
    }
    private static void turn(View v){v.click(v.find("下页")!=null?"下页":">");leaves++;}
    private static void confirm(View v,int page,int code,String label){
        clean(v);prior=v.c;var seal=v.button(label);seal.hit(v.map);seal.hit(v.map);
    }
    private static void receipt(int page,int code,int silver){
        waitFor("signed "+page+"/"+code,v->{
            if(prior==v.c)return false;
            int versions=page==KIN&&code==5&&prior.here!=1?2:1;
            check(TiesStage.revision(v.c)==TiesStage.revision(prior)+versions&&v.c.gold-prior.gold==silver&&
                v.c.time==prior.time&&v.c.here==prior.here&&v.find("确认")==null,"failed or duplicate decision "+v.c.message);
            untouched=ledger(v.c);signatures++;
            var c=v.c;var h=c.household;
            trace("TIES_SIGN page="+page+" action="+code+" day="+c.day()+" site="+c.here+
                " stage="+h.stage(c,0)+" ties="+h.fondness(0)+" speaker="+Council.page(c,KIN).speaker()+
                " closeness="+h.closeness()+" silver="+c.gold);
            return true;
        });
    }
    private static void answer(int code){reply(code,true,null);}
    private static void reply(int code,boolean allowed,String image){
        act("options "+code,v->{
            personal(v);var page=Council.page(v.c,KIN);
            v.click("选项 "+page.options().length);
        });
        waitFor("find choice "+code,v->{
            personal(v);var o=option(v.c,KIN,code);
            check(o.available()==allowed&&(boolean)read(pane(v),"listing"),"unavailable "+o);
            if(select(v,o.label()))return true;
            check(v.find("下页")!=null,"option clipped "+o);turn(v);return false;
        });
        waitFor("read choice "+code,v->{
            personal(v);var o=option(v.c,KIN,code);
            check(o.equals(read(pane(v),"choice")),"wrong offer");
            if(v.find("下页")!=null){check(v.find("确认")==null,"early confirmation");turn(v);return false;}
            if(image!=null)photo(image);
            if(allowed)confirm(v,KIN,code,"确认");
            else{
                check(!o.blocked().isBlank()&&v.find("确认")==null,"locked action usable");v.button("返回");locked++;
                v.click("返回");
            }
            return true;
        });
        if(allowed)receipt(KIN,code,0);else act("back out",v->v.click("返回"));
    }
    private static void paper(View v,int page){
        clean(v);
        check(tab(v.map,"REALM")&&number(v.court,"landPage")==3&&number(v.council,"section")==Council.personalSection(page)&&
            Integer.valueOf(page).equals(read(v.council,"selected")),"wrong family sheet "+page);
    }
    private static void direct(String label,int page,String shot){
        waitFor("P to U "+label,v->{
            personal(v);
            if(v.find(label)!=null){v.click(label);return true;}
            // Multi-page conversations reserve the footer for paging. The
            // same relationship shortcut is still available under contacts.
            check(!(boolean)read(pane(v),"contacts")&&v.find("下页")!=null,"missing link "+label);
            v.click("来往");return false;
        });
        act("U "+page,v->{paper(v,page);bridges++;if(shot!=null)photo(shot);});
    }
    private static void sign(int page,int code,int amount,String shot){
        act("U options "+page,v->{
            paper(v,page);
            v.click(switch(page){case KIN->"说话与差事";case WEDDING->"筹办婚礼";case HOME_LIFE,CHILDREN->"商量";default->"回应";});
        });
        waitFor("find U "+page+"/"+code,v->{
            paper(v,page);var o=option(v.c,page,code);check(o.available(),o.blocked());
            if(page==WEDDING&&code==6){
                check(Arrays.stream(Council.page(v.c,page).options()).filter(x->x.label().equals(o.label())).count()==1,
                    "same village offered twice");
                if(v.find(o.label())!=null)photo("village-options");
            }
            if(select(v,o.label()))return true;
            check(number(v.council,"choicePage")+1<number(v.council,"choicePages"),"missing term");
            turn(v);return false;
        });
        waitFor("final U "+page+"/"+code,v->{
            paper(v,page);check(option(v.c,page,code).equals(read(v.council,"review")),"stale agreement");
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){turn(v);return false;}
            if(shot!=null)photo(shot);
            String seal=page==KIN?code==3?"把信寄出":"答复":page==WEDDING&&(code==12||code==20)?"签下婚书":"就这么办";
            confirm(v,page,code,seal);return true;
        });
        receipt(page,code,amount);
    }

    private static String tight(String text){return text.replaceAll("[\\s　]+","");}
    private static void details(String image,String... wanted){
        act("relationship "+image,v->{personal(v);v.click("来往");});
        var all=new StringBuilder();
        waitFor("check "+image,v->{
            personal(v);
            check((boolean)read(pane(v),"contacts")&&read(pane(v),"choice")==null,"wrong P margin");
            if(all.isEmpty())photo(image);
            for(var line:v.ink)all.append(line.text());
            if(v.find("下页")!=null){turn(v);return false;}
            for(String expected:wanted)check(tight(all.toString()).contains(tight(expected)),"missing "+expected+" in "+all);
            if(v.find("上页")!=null)photo(image+"-end");
            v.click("返回");readings++;return true;
        });
    }
    /** Read the detached actors after a real directory draw. The reference
     * comparison also catches an accidental rebuild every time the GUI scales. */
    private static void cards(View v,int group,int first,Soldier[] before){
        clean(v);
        check(tab(v.map,"PEOPLE")&&(boolean)read(v.people,"index")&&
            (boolean)read(v.people,"family")==(group==2)&&(boolean)read(v.people,"nobles")==(group==1)&&
            number(v.people,"id")/8*8==first&&read("ConversationActor","current")==null,"wrong page of portraits");
        var actors=(Soldier[])read("ConversationActor","portraits");
        check(actors.length==8&&Arrays.stream(actors).distinct().count()==8,"shared model in directory");
        for(int slot=0;slot<8;slot++){
            int id=first+slot,face=(group==2?Soldier.HOUSE_FACE:group==1?8:24)+id;
            int side=group==2?v.c.household.side(v.c,id):group==1?Dominion.lord(v.c,id).faction:id;
            Soldier actor=actors[slot];
            check(actor!=null&&actor.face()==face&&actor.side()==side&&actor.getId()<0&&
                actor.level()==v.mc.level&&v.mc.level.getEntity(actor.getId())==null&&actor.tickCount==0&&
                (group!=2||actor.houseStyle()==Soldier.houseStyle(v.c,id)),"wrong directory costume "+face);
            check(before[slot]==null||before[slot]==actor,"portrait rebuilt "+face);
            before[slot]=actor;
            String who=group==2?Household.name(id):group==1?Dominion.LORDS[id]:Roadfolk.ALL[id].name();
            check(v.ink.stream().anyMatch(i->i.text().endsWith(who)),"lost name "+who);
        }
        portraits+=8;
    }
    private static void closeView(){
        waitFor("2160x1350 portraits",v->{
            var win=v.mc.getWindow();
            if(win.getWidth()!=2160||win.getHeight()!=1350){
                win.setWidth(2160);win.setHeight(1350);v.mc.options.guiScale().set(3);v.mc.resizeDisplay();return false;
            }
            if(serif()){press(v.map,GLFW_KEY_F7);return false;}
            return true;
        });
    }
    private static void enterCard(View v,int slot){
        var group=v.buttons.stream().filter(b->b.y()>v.panel.y()+23&&b.h()>25).toList();
        check(group.size()==8,"not eight portrait targets");
        group.get(slot).hit(v.map);
    }
    private static void remark(View v,boolean book){
        clean(v);
        var p=Dominion.lord(v.c,3);
        String signed=Dominion.LORDS[3]+"对部下说：“"+Strategy.reason(v.c,p)+"”";
        String print=v.ink.stream().map(Ink::text).collect(java.util.stream.Collectors.joining());
        check(book==serif()&&Strategy.spokenReason(v.c,p)&&tight(print).contains(tight(signed)),"lost speaker "+signed);
        check(!Audience.present(v.c,3)&&"".equals(read("ConversationPortrait","sentence")),
            "a distant lord lip-synced an archived remark");
        trace("TIES_SPEAKER serif="+book+" words="+signed);
    }
    private static void closePortrait(int face,String label){
        act("close-up "+label,v->{
            clean(v);
            var actor=(Soldier)read("ConversationActor","current");
            check(!(boolean)read(v.people,"index")&&actor!=null&&actor.face()==face&&actor.getId()<0&&
                Arrays.stream((Soldier[])read("ConversationActor","portraits")).noneMatch(a->a==actor),
                "wrong close-up "+face);
            if(face==11){remark(v,false);photo(label);}
            else{photo(label);v.click("名录");}
        });
        if(face==11){
            // The map ignores a second F7 inside its 240 ms repeat guard.
            // Always inspect a new paint before capturing or clicking a label.
            waitFor("command on vellum",v->{
                if(!serif()){press(v.map,GLFW_KEY_F7);return false;}
                remark(v,true);photo(label+"-serif");return true;
            });
            closeView();
            act("portrait to roll",v->{check(!serif(),"font not restored");v.click("名录");});
        }
    }
    private static void directory(){
        var kin=new Soldier[8];var lords=new Soldier[8];var friends=new Soldier[8];
        act("open family directory",v->{personal(v);v.click("名录");});
        act("8 relations",v->{cards(v,2,0,kin);photo("relatives-small");});
        closeView();
        act("unchanged family portraits",v->{cards(v,2,0,kin);photo("relatives");enterCard(v,0);});
        closePortrait(Soldier.HOUSE_FACE,"lotti-close");
        act("same dress",v->{cards(v,2,0,kin);v.click("旅伴");});
        act("8 companions",v->{cards(v,0,0,friends);photo("roadfolk");enterCard(v,0);});
        closePortrait(24,"companion-close");
        size(true,true);
        act("8 companions on vellum",v->{cards(v,0,0,friends);photo("roadfolk-serif-small");v.click("领主");});
        act("lords at 320",v->{cards(v,1,0,lords);photo("peers-serif-small");});
        closeView();
        act("8 lords",v->{cards(v,1,0,lords);photo("peers");enterCard(v,3);});
        closePortrait(11,"herro-close");
        act("wheel",v->{
            cards(v,1,0,lords);
            check(v.map.mouseScrolled(v.map.width/2.,v.map.height/2.,-1),"directory wheel ignored");
        });
        act("other 8 lords",v->{cards(v,1,8,new Soldier[8]);photo("peers-2");press(v.map,GLFW_KEY_LEFT);});
        size(true,false);
        act("return from next page",v->{cards(v,1,0,new Soldier[8]);photo("peers-small");v.click("亲友");});
        act("back to the first household",v->{
            cards(v,2,0,new Soldier[8]);
            enterCard(v,0);
        });
        act("personal page restored",SurveyTies::personal);
        move(4,0);closeView();
        act("port",v->{clean(v);if(tab(v.map,"PEOPLE"))press(v.map,GLFW_KEY_P);press(v.map,GLFW_KEY_P);});
        act("relatives at port",v->v.click("亲友"));
        act("port directory",v->{check(v.c.household.present(v.c,1),"captain missing");v.click("名录");});
        act("choose captain",v->{cards(v,2,0,new Soldier[8]);enterCard(v,1);});
        closePortrait(Soldier.HOUSE_FACE+1,"xiling-close");
        move(1,0);size(true,false);visit();
    }
    private static void lords(){
        size(true,false);prepare(Save.START,TiesStage::prepare);
        act("press J",v->press(v.map,GLFW_KEY_J));
        act("roll of lords",v->v.click("领主名册"));
        act("learned traits",v->{
            clean(v);
            v.require(Relations.standing(16)+"（交情 16 点）");
            v.require(Relations.trait(0));
            v.button("亲友 "+Household.name(0));photo("lords-small");v.click("交涉");
        });
        act("negotiation",v->{
            clean(v);check(number(pane(v),"address")==800,"wrong lord");
            photo("traits-small");press(v.map,GLFW_KEY_J);
        });
        act("direct link from J",v->{clean(v);v.click("亲友 "+Household.name(0));});
        details("first-small","相识所需声望 20 点","声望 0 点","查看家长",Council.TABS[Council.HONOUR]);
        act("back to father",v->{personal(v);v.click("来往");});
        act("inspect father",v->v.click("查看家长"));
        act("parent",v->{
            clean(v);check(tab(v.map,"PEOPLE")&&(boolean)read(v.people,"nobles")&&
                number(v.people,"id")==Household.parent(0),"other family");bridges++;
        });
        visit();reply(1,false,"first-lock-small");
    }
    private static void errands(){
        prepare(Save.MOVE,c->c.renown=60);
        answer(1);answer(2);move(1,72);answer(2);
        move(0,0);visit();
        act("post from another town",v->{
            check(!v.c.household.present(v.c,0)&&v.find("步行相见")==null,"distant meeting");
            photo("remote-small");
        });
        direct("去写信",KIN,null);sign(KIN,3,0,"letter-small");
        size(false,false);move(1,0);visit();
        act("letter and live request",v->{
            personal(v);
            var page=Council.page(v.c,KIN);
            String mark=Household.name(0)+"：“";
            check(page.speaker()==24&&Arrays.stream(page.lines()).anyMatch(line->line.startsWith(Household.name(0)+"的信：“"))&&
                Arrays.stream(page.lines()).anyMatch(line->line.startsWith(mark))&&option(v.c,KIN,4).available(),
                "a letter suppressed the person at home");
            photo("letter-and-request");
        });
        answer(4);
        details("first-job",SideWords.FRIEND_LABEL+" 0 件","差事",Council.kinArchive());
        move(12,0);visit();direct("去办事",KIN,"first-stop");sign(KIN,5,0,null);
        move(13,0);visit();direct("去办事",KIN,"second-stop");sign(KIN,5,0,null);
        move(1,24);visit();answer(5);move(1,72);answer(4);
        move(11,8);move(1,24);answer(5);
        size(true,true);move(1,24);
        details("dispute-small-serif",SideWords.FRIEND_LABEL+" 2 件",SideWords.KNOW_EACH_OTHER,
            SurveyCopy.text("KinBook","情分满 9 点可谈分歧。"));
        reply(9,true,"dispute-answer-small-serif");
        move(1,24);prepare(Save.FORK,c->{});
    }
    private static void friend(){
        reply(13,true,"friend-small-serif");answer(2);
        move(1,26*24);
        act("not a proposal",v->{
            var h=v.c.household;
            check(h.friend(0)&&h.fondness(0)==14&&h.partner()<0&&Council.page(v.c,WISHES)==null&&
                Arrays.stream(Council.page(v.c,KIN).options()).noneMatch(o->(o.packet()&31)==14),"friend boundary");
        });
        details("before-wish-small-serif","情分 14 点，上限 16 点","第 38 日起","只做朋友");
        move(1,24);direct("心愿",WISHES,"wish-small-serif");sign(WISHES,1,-120,null);
        move(1,7*24);size(false,false);visit();
        act("wish complete",v->check(v.c.household.friend(0)&&v.c.household.progress(v.c,0).wish()==2&&
            v.c.household.closeness()==0&&v.c.gold==680,"unsettled wish"));
        details("friend-after","心愿",Council.kinArchive(),"事迹");
    }
    private static void weddingPause(){
        waitFor("wedding smile in a real pause",v->{
            personal(v);
            var actor=(Soldier)read("ConversationActor","current");
            check(v.c.household.ceremony(v.c,v.c.here)&&actor!=null&&actor.face()==Soldier.HOUSE_FACE&&
                actor.houseDress()==v.c.household.outfit(v.c,0),"wrong wedding sitter");
            var words=(String)read("ConversationPortrait","sentence");
            check(!words.isBlank()&&!(boolean)read("ConversationPortrait","serious"),"missing wedding line");
            long began=(long)read("ConversationPortrait","began"),now=(long)read("ConversationPortrait","seen");
            if(now-began<480)return false;
            // Wait for an actual punctuation hold or the end of the vow.
            int i=(int)((now-began)*.02f)-4,tone=(int)read("ConversationPortrait","tone");
            int[] samples=(int[])read("ConversationPortrait","accent");
            boolean end=now>=(long)read("ConversationPortrait","until");
            if(!end&&(i<1||i>=samples.length||samples[i]!=tone||samples[i-1]!=tone))return false;
            // Check the texture used by the renderer in that same frame, not just the intended pose.
            var skins=(java.util.Map<?,?>)read("VisageLook","CACHE");
            int code=-1-actor.face();
            long frame=(long)read("VisageLook","frame");
            var smile=skins.get(VisagePaint.cacheKey(code,VisagePaint.SMILE));
            if(smile==null||(long)read(smile,"frame")!=frame)return false;
            var grin=skins.get(VisagePaint.cacheKey(code,VisagePaint.GRIN));
            check(grin==null||(long)read(grin,"frame")!=frame,"open grin during wedding pause");
            trace("TIES_VOW frame="+frame+" pose="+VisagePaint.SMILE+" elapsed="+(now-began)+" end="+end);
            photo("wedding-smile");return true;
        });
    }
    private static void weddingLead(String guide,String shot){
        act("wedding link "+shot,v->{
            personal(v);
            check(v.button("婚礼").y()<number(pane(v),"foot")&&v.find("退婚")==null,
                "wedding buried under vows or quick annulment");
            String printed=tight(v.ink.stream().map(Ink::text).collect(java.util.stream.Collectors.joining()));
            check(printed.contains(tight(guide)),"wrong next wedding step "+printed);
            if(shot!=null)photo(shot);
        });
    }
    private static void cancelRelease(){
        act("annulment in full list",v->{
            personal(v);var choices=Council.page(v.c,KIN).options();
            check((choices[choices.length-1].packet()&31)==29,"annulment precedes ordinary correspondence");
            v.click("选项 "+choices.length);
        });
        waitFor("read consequences",v->{
            personal(v);
            if(v.find("退婚")==null){check(v.find("下页")!=null,"annulment missing");turn(v);return false;}
            v.button("写封信");v.click("退婚");return true;
        });
        act("explicit annulment only",v->{
            personal(v);check(option(v.c,KIN,29).equals(read(pane(v),"choice"))&&v.find("确认")==null,"wrong consent");
            v.button("确认退婚");photo("vow-cancel");v.click("返回");
        });
        act("leave intact",v->{personal(v);v.click("返回");});
    }
    private static void family(){
        prepare(Save.RESUME,c->{});visit();
        details("decision","说明心意","情分满 13 点",Council.TABS[Council.HONOUR]);
        reply(14,true,"decision-review");
        move(1,24);
        details("parent-terms","家长态度","（16 点）","交情（16 × 3）+48 点","军阶","财力","猜忌","满 50 点赞成");
        answer(17);
        act("father present",v->{personal(v);check(Council.page(v.c,KIN).speaker()==8,"missing father");photo("parent-reply");});
        move(1,24);reply(0,true,"unhurried");
        act("open date",v->{
            check(v.c.household.openDate()&&v.c.household.weddingDay()==0,"imposed date");
        });
        move(1,24*18);move(1,24*18);visit();
        weddingLead("婚期未定","still-pledged");direct("婚礼",WEDDING,"unbooked");
        sign(WEDDING,18,0,"choose-date");
        act("own appointment",v->check(v.c.household.weddingDay()==v.c.day()+28,"wrong appointment"));
        visit();direct("婚礼",WEDDING,null);sign(WEDDING,15,0,"clear-date");
        move(1,24);visit();direct("婚礼",WEDDING,null);
        sign(WEDDING,20,240,"bare-vows");
        act("private signature",v->{
            check(v.c.household.married(0)&&v.c.household.feast()==0&&
                !v.c.household.ceremony(v.c,1),"involuntary celebration");
        });
        move(1,24);visit();direct("家中近况",HOME_LIFE,null);
        sign(HOME_LIFE,15,0,"trial-apart");
        move(1,24*7);visit();direct("家中近况",HOME_LIFE,"trial-return");
        sign(HOME_LIFE,4,0,"trial-together");
        prepare(Save.RESUME,c->{});visit();
        answer(14);move(1,24);answer(17);
        move(1,24);answer(22);
        details("promise","婚期 还剩 14 天","婚礼");
        weddingLead("选席面","vow-first");cancelRelease();
        prepare(Save.HOLD,c->{
            c.career.realm=0;c.career.rank=6;c.gear.color=0;
            c.sites.get(0).lord=Dominion.HOLDER;
            TiesStage.move(c,0,0);
        });
        visit();direct("婚礼",WEDDING,null);
        sign(WEDDING,6,0,"village-review");
        act("one destination",v->{
            paper(v,WEDDING);check(v.c.household.venue()==0&&v.c.household.weddingDay()==v.c.day()+14,"wrong destination");
        });
        prepare(Save.RESTORE,c->{});visit();
        direct("婚礼",WEDDING,"arrangements");
        sign(WEDDING,2,0,null);visit();weddingLead("选席面",null);
        direct("婚礼",WEDDING,null);sign(WEDDING,9,0,"dinner");
        size(true,true);
        prepare(Save.MOVE,c->{TiesStage.move(c,0,0);c.gold=41;});
        visit();weddingLead("尚缺 19 银","vow-short-small");
        act("letter still reachable",v->{
            personal(v);check(!v.c.household.present(v.c,0)&&v.find("步行相见")==null,"remote ceremony");
            v.button(option(v.c,KIN,3).available()?"去写信":"亲友事务");
        });
        prepare(Save.MOVE,c->c.gold=800);
        closeView();move(1,14*24);visit();weddingPause();size(true,false);
        details("wedding-day-small","婚期 今天","查看家长");
        weddingLead("签婚书，付 60 银","vow-sign-small");
        direct("婚礼",WEDDING,null);sign(WEDDING,12,180,"vows-small");
        move(1,24);visit();
        details("household-small","婚后相处 16 点，上限 20 点","姻亲",Council.kinArchive());
        direct("家中近况",HOME_LIFE,"home-small");
        act("no default child plan",v->check(TiesStage.uncommitted(v.c,false,false),"unasked question"));
        sign(HOME_LIFE,12,0,"start-discussion");
        act("invited",v->{
            paper(v,CHILDREN);check(TiesStage.uncommitted(v.c,true,false),"unrequested commitment");
            for(int code:new int[]{1,2,16,17,3,18})check(option(v.c,CHILDREN,code).available(),"missing option "+code);
            photo("child-choices");
        });
        sign(CHILDREN,18,0,"no-children");
        prepare(Save.HOLD,c->check(TiesStage.uncommitted(c,false,true),"did not stay child-free"));
        visit();direct("家中近况",HOME_LIFE,null);sign(HOME_LIFE,12,0,null);
        act("same day reconsideration",v->{paper(v,CHILDREN);check(TiesStage.uncommitted(v.c,true,false),"forced delay");});
        visit();details("children-opt-in","孩子","姻亲",Council.kinArchive());
        act("P child link",v->{personal(v);v.click("来往");});
        waitFor("open child link",v->{
            personal(v);String name=Council.page(v.c,CHILDREN).title();
            if(v.find(name)==null){check(v.find("下页")!=null,"missing child link");turn(v);return false;}
            v.click(name);bridges++;return true;
        });
        sign(CHILDREN,16,0,"adopt-ten");
        prepare(Save.MOVE,TiesStage::adoption);
        act("fourteen days",v->check(v.c.household.children()==1,"arrival missing from client"));
        prepare(Save.RESTORE,c->check(TiesStage.uncommitted(c,false,true),"choice changed on reload"));
        visit();direct("家中近况",HOME_LIFE,null);
        sign(HOME_LIFE,1,0,null);
        move(0,0);size(false,false);visit();
        act("together",v->{
            personal(v);check(v.c.household.travelling(0)&&v.c.household.outfit(v.c,0)==2&&!option(v.c,KIN,3).available(),
                "wrong company");photo("on-road");
            v.click("来往");
        });
        direct(Council.kinArchive(),LETTERS,"history");
        act("marriage recorded",v->{
            check(v.c.household.history().stream().filter(m->m.title().equals("婚礼")).count()==1,"repeated vows");
            v.click("×");
        });
        prepare(Save.MOVE,TiesStage::held);size(true,false);visit();
        act("captive spouse has no speaking portrait",v->{
            personal(v);var home=Council.page(v.c,HOME_LIFE);
            check(!option(v.c,HOME_LIFE,10).available()&&!option(v.c,HOME_LIFE,11).available()&&
                read("ConversationActor","current")==null&&v.find("去写信")==null&&v.find("步行相见")==null,"captive meeting");
            String printed=tight(v.ink.stream().map(Ink::text).collect(java.util.stream.Collectors.joining()));
            check(printed.contains(tight(home.lines()[home.lines().length-1])),"release date clipped");
            photo("captive-small");
        });
        direct("家中近况",HOME_LIFE,"captive-terms-small");
        prepare(Save.FINISH,c->{});
        act("clean opening",v->{
            check(!v.c.household.progress(v.c,0).met()&&v.c.household.partner()<0&&v.c.time==60&&
                signatures==34&&locked==1&&bridges>=20&&readings>=10,"missing walk "+signatures+"/"+bridges+"/"+readings);
            prior=null;fork=null;opening=null;promise=null;
        });
        visit();act("unmet contact",v->{personal(v);v.click(Council.TABS[Council.KINSHIP]);});
        act("initial contact on U",v->{paper(v,KIN);photo("unmet");});
        visit();act("kin directory",v->{personal(v);v.click("名录");});
        act("open the social register",v->v.click(Council.TABS[Council.KINSHIP]));
        act("directory links to directory",v->{
            check(number(v.council,"section")==Council.KINSHIP&&read(v.council,"selected")==null&&
                Council.entries(v.c,Council.KINSHIP).size()==8,"blank name form");
            photo("all-eight");
        });
    }
    private static void plan(){
        opening=fork=promise=null;prior=null;failure=null;loads=signatures=locked=bridges=leaves=readings=portraits=0;
        lords();directory();errands();friend();family();
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"ties",SurveyTies::plan,()->"decisions="+signatures+" locks="+locked+" links="+bridges+
            " records="+readings+" turns="+leaves+" reloads="+loads+" portraits="+portraits);
    }
}
