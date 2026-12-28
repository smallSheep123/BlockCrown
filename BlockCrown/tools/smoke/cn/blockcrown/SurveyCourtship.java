package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Arrays;

import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.FamilyPages.*;
import static org.lwjgl.glfw.GLFW.*;

/** Replay the same introduction twice in a scratch world. The only fixtures
 * are eligibility, travel and calendar time. All answers use P or U. */
final class SurveyCourtship {
    private enum Save { OPEN, MET, AGAIN, END }
    private static CompoundTag initial,met;
    private static Campaign prior;
    private static volatile String failure;
    private static volatile int reloads;
    private static int pSigned,uSigned,letters,visits,turns;
    private static String exact(String s){return s.replaceAll("[\\s　]+","");}
    private static String p(String s){return SurveyCopy.text("ParleyBook",s);}
    private static String u(String s){return SurveyCopy.text("CouncilBook",s);}
    private static String kin(String s){return SurveyCopy.text("KinBook",s);}
    private static Object pane(View v){return read(v.people,"parley");}
    private static Stories.Option option(Campaign c,int page,int code){
        return Arrays.stream(Council.page(c,page).options()).filter(o->(o.packet()&31)==code)
            .findFirst().orElseThrow(()->new AssertionError("no offer "+page+"/"+code));
    }
    private static void independent(Campaign c){
        var h=c.household;var m=h.progress(c,0);
        check(h.valid(c)&&m.jobs()==0&&m.choice()==0&&c.encounter<0&&!c.mission.active()&&c.battles==0,
            "unearned errand, decision or encounter "+m);
        check(Arrays.stream(Council.page(c,KIN).options()).noneMatch(x->{
            int code=x.packet()&31;
            return code==5||code==6||code==9||code==10||code==11;
        }),"a skipped assignment opened a report or disputed evidence");
    }
    private static void save(ServerPlayer player,Save action){
        try{
            var server=player.getServer();
            check(server!=null&&"courtship".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(player.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                player.level()==server.overworld()&&!player.getPersistentData().contains(Battle.BACKUP),"wrong world");
            var data=CampaignData.get(player);var c=data.state;
            check(c.paused&&c.seed==143748L,"invalid fixture");independent(c);
            var tag=data.save(new CompoundTag()).copy();
            if(action==Save.OPEN){
                check(initial==null&&c.time==60&&!c.household.progress(c,0).met(),"not fresh");
                initial=tag.copy();
            }else if(action==Save.MET){
                check(met==null&&c.household.progress(c,0).met()&&c.household.fondness(0)==0,"not a first meeting");
                met=tag.copy();
            }else if(action==Save.AGAIN){
                check(c.household.friend(0)&&c.household.progress(c,0).wish()==2&&c.gold==680,"friend ending");
                tag=met.copy();
            }else{
                check(c.household.married(0)&&c.gold==980,"wedding ending");tag=initial.copy();
            }
            var next=CampaignData.load(tag);
            if(action==Save.OPEN){TiesStage.prepare(next.state);next.state.renown=60;}
            var restored=CampaignData.load(next.save(new CompoundTag()));
            check(Net.JSON.toJson(next.state.household).equals(Net.JSON.toJson(restored.state.household)),"household NBT");
            server.overworld().getDataStorage().set("blockcrown_"+player.getStringUUID(),restored);
            check(CampaignData.get(player)==restored,"not installed");
            reloads++;restored.setDirty();Net.sendView(player,restored.state,0);
        }catch(AssertionError|RuntimeException ex){failure=ex.toString();}
    }
    private static void checkpoint(Save action){
        act("save "+action,v->{prior=v.c;SurveyTowns.drive(v.mc,player->save(player,action));});
        waitFor("load "+action,v->{
            check(failure==null,failure);if(prior==v.c)return false;
            independent(v.c);
            trace("COURTSHIP_LOAD branch="+action+" day="+v.c.day()+" met="+v.c.household.progress(v.c,0).met());
            return true;
        });
    }
    private static void travel(int site,int days){
        change("advance "+days+" days to "+site,c->{TiesStage.move(c,site,days*24);independent(c);});
    }
    private static void person(View v){
        check(tab(v.map,"PEOPLE")&&(boolean)read(v.people,"family")&&!(boolean)read(v.people,"index")&&
            number(v.people,"id")==0&&number(pane(v),"address")==KIN,"wrong relative");
        independent(v.c);
    }
    private static void open(){
        act("P",v->{if(tab(v.map,"PEOPLE"))press(v.map,GLFW_KEY_P);press(v.map,GLFW_KEY_P);});
        act("kin",v->v.click(peopleLabel("亲友")));
        waitFor("first relative",v->{
            if(number(v.people,"id")!=0){press(v.map,GLFW_KEY_LEFT);return false;}
            person(v);v.button(p("来往"));return true;
        });
    }
    private static void checkHint(){
        act("contact sheet",v->{person(v);v.click(p("来往"));});
        var body=new StringBuilder();
        waitFor("all ways to meet",v->{
            person(v);check((boolean)read(pane(v),"contacts"),"no margin");
            if(body.isEmpty())photo("paths");
            int left=number(pane(v),"body")+2;
            for(var ink:v.ink)if(ink.box().x()==left)body.append(ink.text());
            if(v.find(p("下页"))!=null){v.click(p("下页"));turns++;return false;}
            String visible=exact(body.toString());
            check(visible.contains(exact(SideWords.KNOW_EACH_OTHER))&&
                visible.contains(exact(SideWords.FRIEND_LABEL+" 0 件")),"missing choices in "+body);
            v.click(p("返回"));return true;
        });
    }
    private static boolean select(View v,String label){
        if(v.find(label)==null&&v.ink.stream().noneMatch(row->row.text().endsWith("…")&&row.text().length()>=3&&
            label.startsWith(row.text().substring(0,row.text().length()-1))))return false;
        v.option(label).hit(v.map);return true;
    }
    private static void send(View v,String button){
        prior=v.c;var stamp=v.button(button);
        stamp.hit(v.map);stamp.hit(v.map);
    }
    private static void receipt(boolean direct,int id,int code,int silver){
        waitFor("signed "+id+"/"+code,v->{
            if(v.c==prior)return false;
            var c=v.c;independent(c);
            check(TiesStage.revision(c)==TiesStage.revision(prior)+1&&prior.gold+silver==c.gold&&
                c.time==prior.time&&c.here==prior.here,"not exactly once "+id+"/"+code+" "+c.message);
            if(direct)pSigned++;else uSigned++;
            if(id==KIN&&(code==2||code==3)){
                check(c.household.fondness(0)==prior.household.fondness(0)+1,"unearned point");
                if(code==2)visits++;else letters++;
            }
            trace("COURTSHIP_SIGN via="+(direct?"P":"U")+" id="+id+" code="+code+" day="+c.day()+
                " at="+c.here+" affinity="+c.household.fondness(0)+" job=0 status="+c.household.stage(c,0));
            return true;
        });
    }
    private static void talk(int code,String shot){
        act("P choices "+code,v->{
            person(v);check(v.c.household.present(v.c,0),"cannot talk from afar");
            v.click(p("选项 ")+Council.page(v.c,KIN).options().length);
        });
        waitFor("P find "+code,v->{
            person(v);var row=option(v.c,KIN,code);
            check(row.available()&&(boolean)read(pane(v),"listing"),"blocked "+row);
            if(shot!=null&&v.find(row.label())!=null)photo(shot);
            if(select(v,row.label()))return true;
            v.click(p("下页"));turns++;return false;
        });
        waitFor("P confirm "+code,v->{
            person(v);check(option(v.c,KIN,code).equals(read(pane(v),"choice")),"wrong answer");
            if(v.find(p("下页"))!=null){check(v.find(p("确认"))==null,"early sign");v.click(p("下页"));return false;}
            send(v,p("确认"));return true;
        });
        receipt(true,KIN,code,0);
    }
    private static void paper(View v,int page){
        check(tab(v.map,"REALM")&&number(v.court,"landPage")==3&&number(v.council,"section")==Council.KINSHIP&&
            Integer.valueOf(page).equals(read(v.council,"selected")),"wrong register "+page);
        independent(v.c);
    }
    private static void sign(String link,int page,int code,int silver,String shot){
        act("P to U "+page,v->{person(v);v.click(kin(link));});
        act("U options "+page,v->{
            paper(v,page);v.click(u(page==KIN?"说话与差事":page==WEDDING?"筹办婚礼":"回应"));
        });
        waitFor("U find "+page+"/"+code,v->{
            paper(v,page);var row=option(v.c,page,code);check(row.available(),"unavailable "+row);
            if(select(v,row.label()))return true;
            check(number(v.council,"choicePage")+1<number(v.council,"choicePages"),"missing choice");
            v.click(v.find(u("下页"))!=null?u("下页"):">");turns++;return false;
        });
        waitFor("U review "+page+"/"+code,v->{
            paper(v,page);check(option(v.c,page,code).equals(read(v.council,"review")),"wrong review");
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                v.click(v.find(u("下页"))!=null?u("下页"):">");turns++;return false;
            }
            if(shot!=null)photo(shot);
            send(v,u(page==KIN?"把信寄出":page==WEDDING&&code==12?"签下婚书":"就这么办"));return true;
        });
        receipt(false,page,code,silver);
    }
    private static void friends(){
        size(true,false);checkHint();
        talk(13,"friends-small");
        for(int day=0;day<=39;day+=3){
            if(day!=0)travel(1,3);
            act("no courtship on the friendship path",v->{
                person(v);
                check(v.c.household.friend(0)&&v.c.household.partner()<0&&Council.page(v.c,WISHES)==null&&
                    Arrays.stream(Council.page(v.c,KIN).options()).noneMatch(o->(o.packet()&31)==14),"unwanted proposal");
            });
            talk(2,null);
        }
        act("friend project",v->{
            person(v);check(v.c.household.fondness(0)==14&&Council.page(v.c,WISHES)!=null,"missing project");
            v.click(p("来往"));
        });
        sign("心愿",WISHES,1,-120,"friend-project");
        travel(1,7);checkpoint(Save.AGAIN);
    }
    private static void agreement(){
        size(true,true);open();checkHint();
        act("same initial meeting",v->{
            var h=v.c.household;check(!h.friend(0)&&h.fondness(0)==0&&h.partner()<0&&v.c.gold==800,"branch leaked");
        });
        for(int i=0;i<9;i++){
            if(i!=0)travel(1,3);
            if(i==3||i==6)open();
            talk(2,null);
            if(i%3==2){
                travel(0,0);open();
                act("remote exchange",v->{
                    person(v);check(!v.c.household.present(v.c,0)&&!option(v.c,KIN,14).available()&&
                        read("ConversationActor","current")==null,"remote confession");
                });
                sign("去写信",KIN,3,0,i==2?"letter-small":null);
            }
        }
        // Nine conversations and three letters reach twelve points. Do not
        // send the last letter until the real seven-day interval has elapsed.
        act("one point short",v->{
            check(v.c.household.fondness(0)==12&&!option(v.c,KIN,3).available(),"missing letter interval");
        });
        travel(0,7);open();sign("去写信",KIN,3,0,null);
        act("present in person",v->{
            check(v.c.household.fondness(0)==13&&!option(v.c,KIN,14).available(),"accepted by mail");
        });
        travel(1,0);size(false,false);open();
        act("player chooses",v->{
            person(v);
            check(option(v.c,KIN,14).available()&&option(v.c,KIN,13).available()&&option(v.c,KIN,4).available()&&
                (Council.page(v.c,KIN).options()[0].packet()&31)==14,"no free choice");
        });
        talk(14,"declare");
        act("mutual consent",v->{
            person(v);check(v.c.household.partner()==0&&v.c.household.weddingDay()==0&&
                v.c.household.fondness(0)==16&&!option(v.c,KIN,17).available(),"approval bypassed");
            photo("answer");
        });
        travel(1,1);talk(17,null);travel(1,1);talk(22,null);
        act("promise",v->{
            person(v);var h=v.c.household;
            check(h.weddingDay()==v.c.day()+14&&h.venue()==1&&!h.married(0),"wedding date");
        });
        sign("婚礼",WEDDING,2,0,null);
        open();sign("婚礼",WEDDING,9,0,null);
        travel(1,14);open();sign("婚礼",WEDDING,12,180,"wedding");
        checkpoint(Save.END);
    }
    private static void plan(){
        prior=null;failure=null;initial=met=null;
        reloads=pSigned=uSigned=letters=visits=turns=0;
        size(false,false);checkpoint(Save.OPEN);open();talk(1,null);checkpoint(Save.MET);
        friends();agreement();
        act("opening restored",v->{
            check(!v.c.household.progress(v.c,0).met()&&v.c.time==60&&visits==23&&letters==4&&
                pSigned==28&&uSigned==8&&reloads==4,"incomplete or repeated actions");
            prior=null;initial=met=null;
        });
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"courtship",SurveyCourtship::plan,()->"P="+pSigned+" U="+uSigned+
            " visits="+visits+" letters="+letters+" reloads="+reloads+" turns="+turns);
    }
}
