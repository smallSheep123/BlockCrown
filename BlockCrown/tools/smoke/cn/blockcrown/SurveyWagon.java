package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** In a disposable world, give six friends prior chapter records at the
 * same stop. Board, part, read, answer and re-read through actual B/P controls.
 * This fixture never invents dialogue or writes completed wagon choices. */
final class SurveyWagon {
    private static final int DAY=Campaign.PER_DAY,HOUR=Campaign.PER_HOUR;
    private enum Stage { CAMP, EARLY, NIGHT, BREAD, TOMORROW, ROAD, AWAY, VISIT, LATE, RELOAD, RESTORE }
    private static CompoundTag opening;
    private static volatile String failure;
    private static volatile int loads;
    private static Campaign previous;
    private static int receipts,turns,portraits,readings,xp,bread,trust,gate,reply;
    private static String name(int id){return Roadfolk.ALL[id].name();}
    private static Wagon.Page scene(Campaign c,int id){
        return c.wagon.pages(c).stream().filter(p->p.id()==id).findFirst().orElseThrow(()->new AssertionError("lost scene "+id));
    }
    private static String state(Campaign c){
        return Net.JSON.toJson(c.wagon.pages(c))+" "+c.tales.names()+" "+c.cargo[0]+" "+c.xp;
    }
    private static void prior(Campaign c,int id,int chapters,int days){
        try{
            var ledger=(Object[])read(c.stories,"ledger");
            var type=ledger.getClass().getComponentType();
            var ctor=type.getDeclaredConstructor();ctor.setAccessible(true);
            var p=ctor.newInstance();ledger[id]=p;
            var completed=type.getDeclaredField("completed");completed.setAccessible(true);completed.setInt(p,chapters);
            int[] pick=(int[])read(p,"pick"),dates=(int[])read(p,"date");
            for(int i=0;i<chapters;i++){
                pick[i]=1;dates[i]=c.time-DAY*(days+3*(chapters-i-1));
            }
            check(c.stories.stage(id)==chapters&&c.stories.valid(c),"invalid previous chapters for "+id);
        }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
    }
    private static void prepare(Campaign c,Stage step){
        switch(step){
            case CAMP->{
                c.time=12*DAY+20*HOUR;
                c.cargo[0]=2;travel(c,0);
                for(int i:new int[]{1,3,4,5,6,7}){
                    var l=c.tales.links[i];
                    l.phase=Tales.FRIEND;l.outcome=Tales.PUBLIC;l.trust=12;l.site=c.here;
                    prior(c,i,i==4||i==6?1:i==7?3:2,i<4?4:3);
                }
                check(c.tales.seats()==0&&c.wagon.pages(c).isEmpty(),"non-travelling friends spoke");
            }
            case EARLY->{
                String before=state(c);
                c.command("wagon",3,reply);
                check(state(c).equals(before),"old answer counted twice");
                c.time+=DAY-1;
                check(c.wagon.preferred(c)<0&&!scene(c,5).blocked().isBlank(),"one day lock");
            }
            case NIGHT->{
                c.time++;
                check(c.wagon.preferred(c)==5&&!scene(c,5).options()[2].available(),"no bread condition");
            }
            case BREAD->c.cargo[0]=8;
            case TOMORROW->{
                c.time+=DAY;
                check(c.wagon.preferred(c)==7,"wrong next conversation");
            }
            case ROAD->c.time+=DAY;
            case AWAY->{c.time+=DAY;travel(c,1);}
            case VISIT->{c.time+=2*DAY;travel(c,0);}
            case LATE->c.time+=15*DAY;
            default->{}
        }
    }
    private static void server(ServerPlayer player,Stage step){
        try{
            var server=player.getServer();
            check(server!=null&&"wagon".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(player.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                player.level()==server.overworld()&&!player.getPersistentData().contains(Battle.BACKUP),"not a survey world");
            CampaignData data=CampaignData.get(player);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unsafe fixture");
            if(step==Stage.CAMP){
                check(data.state.battles==0&&data.state.tales.seats()==0,"expected new save");
                opening=data.save(new CompoundTag());
            }
            Campaign c=CampaignData.load(step==Stage.RESTORE?opening.copy():data.save(new CompoundTag())).state;
            prepare(c,step);
            CampaignData copy=CampaignData.load(new CampaignData(c).save(new CompoundTag()));
            check(copy.state.tales.validSeats(copy.state)&&copy.state.wagon.valid(copy.state)&&
                state(c).equals(state(copy.state)),"night changed on load");
            server.overworld().getDataStorage().set("blockcrown_"+player.getStringUUID(),copy);
            check(CampaignData.get(player)==copy,"save not installed");
            copy.setDirty();loads++;Net.sendView(player,copy.state,0);
        }catch(AssertionError|RuntimeException e){failure=e.toString();}
    }
    private static void stage(Stage step){
        act(step.name(),v->{previous=v.c;SurveyTowns.drive(v.mc,p->server(p,step));});
        waitFor("snapshot "+step,v->{check(failure==null,failure);return previous!=v.c;});
    }
    private static void click(View v,String label){
        var b=v.option(label);
        b.hit(v.map);b.hit(v.map);
    }
    private static void expect(String what,Consumer<View> verify){
        waitFor(what,v->{
            if(v.c==previous)return false;
            check(v.c.tales.validSeats(v.c)&&v.c.wagon.valid(v.c),"invalid seats or history");
            verify.accept(v);receipts++;return true;
        });
    }
    private static Tales.Reply find(Campaign c,int id,int code){
        return Arrays.stream(c.tales.scene(c,id).options()).filter(o->o.code()==code)
            .findFirst().orElseThrow(()->new AssertionError("no action "+id+"/"+code));
    }
    private static void pick(int id){
        act("P directory "+id,v->{
            check(tab(v.map,"PEOPLE"),"missing P");
            if((boolean)read(v.people,"index"))check(v.find(peopleLabel("返回"))!=null,"missing index header");
            else v.click(peopleLabel("名录"));
        });
        act("open person "+id,v->{
            String label=Stories.role(v.c,id)+" "+name(id);
            v.click(v.find(label)!=null?label:name(id));
        });
    }
    private static void invite(int id,int seats){
        pick(id);
        act("invite "+id,v->{
            var r=find(v.c,id,Tales.INVITE);
            check(r.available()&&number(v.people,"id")==id&&v.c.tales.seats()==seats-1,"cannot invite "+id+" "+r.blocked());
            previous=v.c;click(v,r.label());
        });
        expect("admit "+id,v->{
            check(number(v.people,"confirm")==-1&&v.c.tales.with(id)&&v.c.tales.seats()==seats&&
                v.c.count()==previous.count()&&v.c.wages()==previous.wages(),"replaced a passenger");
            for(int k:previous.tales.riders())check(v.c.tales.with(k),"lost passenger "+k);
        });
    }
    private static void leave(int id,int first){
        pick(id);
        act("part "+id,v->{
            previous=v.c;v.option(find(v.c,id,Tales.PART).label()).hit(v.map);
        });
        act("verify departure "+id,v->{
            var r=find(v.c,id,Tales.PART);
            check(v.c==previous&&number(v.people,"confirm")==Tales.token(v.c.tales.links[id],Tales.PART),"left early");
            click(v,peopleLabel("再点确认，")+r.label());
        });
        expect("leave "+id,v->{
            check(v.c.tales.seats()==3&&v.c.tales.companion==first&&!v.c.tales.with(id)&&
                v.c.tales.where(id)==v.c.here,"did not leave at current site");
        });
    }
    private static void army(int id,String filename){
        act("open B "+id,v->press(v.map,GLFW_KEY_B));
        act("inspect cards "+id,v->{
            var cards=Roadfolk.cards(v.c);
            check(tab(v.map,"ARMY")&&cards.size()==4&&cards.equals(read(read(v.map,"army"),"companionCards")),"stale B row");
            String target=null;
            for(var row:cards){
                String label=v.find(row.label())!=null?row.label():name(row.id());
                v.button(label);
                if(row.id()==id)target=label;
            }
            check(target!=null,"missing seat "+id);if(filename!=null)photo(filename);
            v.click(target);
        });
        act("linked portrait "+id,v->{
            check(tab(v.map,"PEOPLE")&&number(v.people,"id")==id&&!(boolean)read(v.people,"index"),"wrong card "+id);
            v.require(name(id));v.button(peopleLabel("人物线"));
        });
    }
    private static Object book(View v,int id){
        var b=read(v.people,"wagon");
        check(tab(v.map,"PEOPLE")&&number(v.people,"night")>=-1&&number(b,"episode")==id,"wrong night "+id);
        return b;
    }
    private static void model(View v,int id,boolean talking){
        var p=scene(v.c,id);
        int who=number(book(v,id),"actor");
        var actor=(Soldier)read("ConversationActor","current");
        check((who==p.first()||who==p.second())&&actor!=null&&actor.face()==24+who&&actor.side()==who&&
            actor.getId()<0&&v.mc.level.getEntity(actor.getId())==null,"wrong 3D face "+who);
        var sentence=(String)read("ConversationPortrait","sentence");
        if(talking){
            var w=book(v,id);
            var sheet=(List<?>)((List<?>)read(w,"paper")).get(number(w,"leaf"));
            Object current=sheet.get(number(w,"paragraph"));
            check(number(current,"who")==who&&sentence.equals(read(current,"voice"))&&
                !sentence.isBlank()&&!sentence.contains("“")&&!sentence.contains("”"),"did not separate speech");
        }
        else check(sentence.isBlank(),"a narrator spoke through the actor");
        portraits++;
    }
    private static void play(int id,int who,String frame){
        act("focus speaker "+who,v->{
            var w=book(v,id);
            var sheet=(List<?>)((List<?>)read(w,"paper")).get(number(w,"leaf"));
            Object spoken=sheet.stream().filter(p->number(p,"who")==who&&!((String)read(p,"voice")).isBlank())
                .findFirst().orElseThrow(()->new AssertionError("missing line for "+who+" "+v.ink));
            String line=(String)((List<?>)read(spoken,"text")).get(0);
            v.button(line).hit(v.map);
        });
        waitFor("portrait "+who,v->{
            // A click starts the same line again with one silent frame.
            if(((String)read("ConversationPortrait","sentence")).isBlank())return false;
            model(v,id,true);check(number(book(v,id),"actor")==who,"focus unchanged");
            if(frame!=null)photo(frame);return true;
        });
    }
    private static String visible(View v,int id){
        var w=book(v,id);
        var paper=(List<?>)read(w,"paper");
        var rows=(List<?>)paper.get(number(w,"leaf"));
        StringBuilder text=new StringBuilder();
        int pos=0;
        for(var part:rows)for(Object word:(List<?>)read(part,"text")){
            while(pos<v.ink.size()&&!v.ink.get(pos).text().equals(word))pos++;
            check(pos<v.ink.size(),"missing rendered line "+word);text.append(word);pos++;
        }
        return text.toString();
    }
    private static void readAll(int id,boolean after){
        var transcript=new StringBuilder();
        int[] next={0};
        waitFor("complete words "+id+" after="+after,v->{
            var w=book(v,id);
            check((boolean)read(w,"outcome")==after&&number(w,"leaf")==next[0]++,"lost reading position");
            transcript.append(visible(v,id));
            if(number(w,"leaf")+1<number(w,"leaves")){
                v.click(SurveyCopy.text("WagonBook","下页"));turns++;return false;
            }
            var p=scene(v.c,id);String original=after?p.selected()+String.join("",p.after()):String.join("",p.lines());
            check(transcript.toString().equals(original),"missing words for "+id+" in "+transcript);
            readings++;return true;
        });
    }
    private static void offer(int id){
        act("request options "+id,v->{
            var p=scene(v.c,id);check(p.day()==0&&p.blocked().isBlank(),"not yet");
            v.click(SurveyCopy.text("WagonBook","答复 ")+p.options().length);
        });
    }
    private static void review(int id,int index,String filename){
        act("read option "+id+"/"+index,v->{
            var p=scene(v.c,id);
            model(v,id,false);previous=v.c;
            check((boolean)read(book(v,id),"replies"),"no reply list");
            Box target=null;
            for(int i=0;i<p.options().length;i++){
                String label=p.options()[i].label();
                var hits=v.buttons.stream().filter(b->{
                    StringBuilder text=new StringBuilder();
                    for(var row:v.ink)if(b.contains(row.box()))text.append(row.text());
                    return text.toString().startsWith(label);
                }).toList();
                check(hits.size()==1,"clipped or missing answer "+label);
                if(i==index)target=hits.get(0);
            }
            if(filename!=null)photo(filename);
            check(target!=null,"missing answer");target.hit(v.map);target.hit(v.map);
        });
        act("check review "+id+"/"+index,v->{
            var p=scene(v.c,id);var o=p.options()[index];
            check(v.c==previous&&p.day()==0,"signed on first click");
            check(visible(v,id).equals(o.label()+o.hint()+o.blocked()),"missing choice or cost");
            model(v,id,false);v.button(SurveyCopy.text("WagonBook","返回选项"));
            check((v.find(SurveyCopy.text("WagonBook","确认答复"))!=null)==o.available(),"wrong signature gate");
        });
    }
    private static void answer(int id,int index){
        act("commit "+id,v->{
            var p=scene(v.c,id);previous=v.c;
            xp=v.c.xp;bread=v.c.cargo[0];trust=v.c.tales.links[p.first()].trust;
            gate=v.c.compact.popularity(44);reply=p.options()[index].packet();
            click(v,SurveyCopy.text("WagonBook","确认答复"));
        });
        expect("record answer "+id,v->{
            var now=scene(v.c,id);
            check(now.day()==v.c.day()&&now.options().length==0&&
                now.selected().equals(scene(previous,id).options()[index].label()),"wrong choice recorded");
            if(id==3)check(v.c.xp==xp+3,"bonus repeated or missing");
            if(id==5)check(v.c.cargo[0]==bread-3&&v.c.tales.links[now.first()].trust==trust+1&&
                v.c.tales.links[now.second()].trust==previous.tales.links[now.second()].trust+1,"soup settlement");
            if(id==14)check(v.c.cargo[0]==bread-1&&v.c.tales.links[7].trust==previous.tales.links[7].trust+1,"oats settlement");
            if(id>=9)check(v.c.chronicle.pages.size()==previous.chronicle.pages.size(),"routine chat in annals");
            if(id==7)check(v.c.compact.popularity(44)==Math.min(100,gate+3)&&
                v.c.tales.links[now.first()].trust==trust+1,"well settlement");
            check(v.c.wagon.preferred(v.c)<0,"second night already available");
        });
        readAll(id,true);
    }
    private static void plan(){
        opening=null;failure=null;loads=receipts=turns=portraits=readings=0;
        size(false,false);stage(Stage.CAMP);
        act("open P",v->{openingXP=v.c.xp;press(v.map,GLFW_KEY_P);});
        for(int i=0;i<4;i++)invite(new int[]{1,3,4,5}[i],i+1);
        army(1,"army");
        army(3,null);
        size(true,false);
        army(4,"army-small");army(5,null);
        pick(6);
        act("fifth seat",v->{
            check(v.c.tales.seats()==Tales.SEATS,"not full");
            var r=find(v.c,6,Tales.INVITE);previous=v.c;
            check(!r.available()&&r.label().equals(SurveyCopy.text("Tales","车上坐满了，你等我腾个位子"))&&r.blocked().equals(SurveyCopy.text("Tales","先请一位旅伴留在当地")),
                "wrong refusal");
            photo("full-small");click(v,r.label());
        });
        act("no replacement",v->{
            check(v.c==previous&&number(v.people,"confirm")==-1&&!v.c.tales.with(6)&&
                Arrays.equals(v.c.tales.riders(),new int[]{1,3,4,5}),"fifth evicted a friend");
            v.click(peopleLabel("名录"));
        });
        act("directory narrow",v->{
            v.require(SurveyCopy.text("WagonBook","同车 ")+"4/4");v.button(scene(v.c,3).title());v.button(scene(v.c,5).title());
            photo("directory-small");
        });
        size(false,false);
        act("directory wide",v->{
            v.require(SurveyCopy.text("WagonBook","同车 ")+"4/4");check(v.c.wagon.preferred(v.c)==3,"oldest pair not first");
            photo("directory");v.click(scene(v.c,3).title());
        });
        act("narration",v->model(v,3,false));
        play(3,1,"ferry");play(3,3,"bell");
        size(true,true);
        act("long page",v->{
            book(v,3);var button=v.button(SurveyCopy.text("WagonBook","下页"));photo("night-small-serif");
            check(v.map.mouseScrolled(button.x()+4,button.y()+4,-1),"wheel ignored");
        });
        act("wheel returns",v->{
            check(number(book(v,3),"leaf")==1,"scroll changed speaker or title instead of page");
            var button=v.button(SurveyCopy.text("WagonBook","上页"));
            check(v.map.mouseScrolled(button.x()+4,button.y()+4,1),"wheel back ignored");
        });
        readAll(3,false);
        offer(3);review(3,1,"options-small-serif");
        act("back without signing",v->v.click(SurveyCopy.text("WagonBook","返回选项")));
        review(3,1,null);answer(3,1);
        act("save small reply",v->{photo("reply-small-serif");press(v.map,GLFW_KEY_LEFT);});
        stage(Stage.EARLY);
        act("blocked next night",v->{
            var p=scene(v.c,5);
            check(!p.blocked().isBlank()&&visible(v,5).contains(p.blocked())&&
                v.find(SurveyCopy.text("WagonBook","答复 ")+p.options().length)==null,"ignored one-day wait");
            model(v,5,false);photo("tomorrow-small-serif");
        });
        stage(Stage.NIGHT);
        readAll(5,false);offer(5);review(5,2,null);
        act("locked cost",v->{check(v.c.cargo[0]==2,"spent bread early");photo("short-small-serif");});
        stage(Stage.BREAD);
        act("invalidate stale quote",v->{
            check(v.find(SurveyCopy.text("WagonBook","确认答复"))==null&&v.find(SurveyCopy.text("WagonBook","返回选项"))==null,"accepted obsolete terms");
        });
        size(false,false);readAll(5,false);
        offer(5);review(5,2,"soup");
        act("cost picture",v->photo("price"));
        answer(5,2);
        act("read the reply",v->{photo("after");v.click(SurveyCopy.text("WagonBook","旅伴"));});
        leave(1,3);invite(6,4);
        leave(3,4);invite(7,4);
        stage(Stage.TOMORROW);
        act("new pair",v->{
            check(Arrays.equals(v.c.tales.riders(),new int[]{4,5,6,7}),"seats reordered");
            v.click(peopleLabel("夜话"));
        });
        play(7,7,"horse");readAll(7,false);offer(7);review(7,1,null);answer(7,1);
        stage(Stage.RELOAD);
        act("return to index",v->{book(v,7);v.click(SurveyCopy.text("WagonBook","名录"));});
        act("open history",v->{
            check(v.c.wagon.pages(v.c).size()==7&&v.c.wagon.pages(v.c).stream().filter(p->p.day()>0).count()==3,"incomplete ledger");v.click(SurveyCopy.text("WagonBook","回看"));
        });
        act("dated response",v->{book(v,7);photo("history");press(v.map,GLFW_KEY_RIGHT);});
        act("second memory",v->{book(v,5);v.click(SurveyCopy.text("WagonBook","下一场"));});
        act("older replies after parting",v->{
            book(v,3);check(!v.c.tales.with(1)&&!v.c.tales.with(3),"unexpected passengers");
            v.click(SurveyCopy.text("WagonBook","重读前文"));
        });
        readAll(3,false);
        act("signed words",v->v.click(SurveyCopy.text("WagonBook","查看回应")));
        readAll(3,true);
        act("no second reward",v->{
            check(v.find(SurveyCopy.text("WagonBook","确认答复"))==null&&v.find(SurveyCopy.text("WagonBook","答复 ")+3)==null&&v.c.xp==openingXP+3,"history allowed another signature");
            v.click(SurveyCopy.text("WagonBook","名录"));
        });
        for(int i=13;i<=16;i++)road(i);
        leave(4,5);
        words("farewell","暂别",true,0);
        stage(Stage.AWAY);words("memory","临别时",false,1);
        stage(Stage.VISIT);words("return","重逢",true,3);
        stage(Stage.LATE);words("return-late","重逢",true,18);
        invite(4,4);
        act("close",v->v.click("×"));
        stage(Stage.RESTORE);
        act("original save",v->{
            check(v.c.tales.seats()==0&&v.c.wagon.pages(v.c).isEmpty()&&v.c.xp==openingXP&&
                receipts==17&&readings>=16&&turns>0&&portraits>0,"not all steps reached");
            previous=null;opening=null;
        });
    }
    private static void road(int id){
        stage(Stage.ROAD);
        size(id==15,id==15);
        act("next chat "+id,v->{
            check(v.c.wagon.preferred(v.c)==id,"wrong chat order "+id);
            String title=scene(v.c,id).title();
            if(id==13)photo("road-index");
            v.click(v.find(title)==null?SurveyCopy.text("WagonBook","夜话 ")+(17-id):title);
        });
        if(id==13)play(id,6,"water");
        if(id==14)play(id,4,"oats");
        if(id==16)play(id,7,"language");
        readAll(id,false);offer(id);review(id,0,id==14?"oats-choices":null);answer(id,0);
        act("save "+id,v->{
            if(id==15){
                var signed=scene(v.c,id);
                check(signed.choice()==1&&signed.speaker(true,0)<0,"written note marked as speech");
                model(v,id,false);
                for(Object sheet:(List<?>)read(book(v,id),"paper"))for(Object row:(List<?>)sheet)
                    check(number(row,"who")==-1&&((String)read(row,"voice")).isEmpty(),"actor read silent note");
            }
            photo("signed-"+id);v.click(SurveyCopy.text("WagonBook","名录"));
        });
    }
    private static void words(String key,String title,boolean present,int days){
        waitFor("parting "+key,v->{
            var s=v.c.tales.scene(v.c,4);
            check(number(v.people,"id")==4&&s.title().equals(SurveyCopy.text("Tales",title))
                &&!s.speech().contains("{")&&s.speech().equals(SurveyVoices.farewell(v.c,days)),"wrong reunion "+key);
            v.require(s.title());
            var text=new StringBuilder();
            for(var ink:v.ink)text.append(ink.text());
            check(text.toString().contains(s.speech()),"words not visible "+s.speech());
            if(!present)check(v.c.here!=v.c.tales.where(4)&&s.options().length==0,"could invite absent member");
            if(((String)read("ConversationPortrait","sentence")).isBlank()==present)return false;
            photo(key);return true;
        });
    }
    private static int openingXP;
    static void tick(Minecraft mc){
        run(mc,"wagon",SurveyWagon::plan,()->"loads="+loads+" receipts="+receipts+" readings="+readings+
            " turns="+turns+" portraits="+portraits);
    }
}
