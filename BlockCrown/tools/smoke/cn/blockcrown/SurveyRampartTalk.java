package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.util.Arrays;
import java.util.stream.Collectors;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Relations.RAMPART;
import static org.lwjgl.glfw.GLFW.*;

/** On a fresh Survey map walk the actual surrender dialogue, including
 * confirmation, backing out, signed replies and the garrison after handover. */
final class SurveyRampartTalk {
    private record Scene(int hero,int site,int code,int bond,int count,boolean small,String label){}
    private static CompoundTag initial;
    private static volatile String fault;
    private static volatile int loads;
    private static int choices,records,defences;
    private static Campaign prior;
    private static void server(ServerPlayer player,Scene a,boolean resume){
        try{
            var server=player.getServer();
            check(server!=null&&"ramparttalk".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(player.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                player.level()==server.overworld()&&!player.getPersistentData().contains(Battle.BACKUP),"not a disposable survey");
            CampaignData data=CampaignData.get(player);
            check(data.state.paused&&data.state.seed==143748L&&data.state.battles==0&&!data.state.mission.active(),"wrong campaign");
            if(initial==null)initial=data.save(new CompoundTag());
            var work=CampaignData.load(resume?data.save(new CompoundTag()):initial.copy());
            var c=work.state;
            if(!resume&&a!=null){
                c.career.realm=0;c.career.rank=6;
                var here=Realm.PLACES[a.site];c.setFoot(here.bx(),here.bz(),true);
                check(c.here==a.site,"site "+a.site);
                var s=c.sites.get(a.site);s.faction=0;s.lord=HOLDER;
                s.watch=new int[]{5,1,3,2};
                var p=lord(c,a.hero);c.domain.war(0,p.faction,true);
                p.camp=a.site;p.count=a.count;p.x=s.x;p.y=s.y;p.readyAt=c.time+20;p.path.clear();
                c.audience.bonds[a.hero].trust=a.bond;
                if(a.code==2){c.company.prisoners=3;check(c.company.parole.restore(c),"count-only import");}
                c.command("relieve",a.site,0);
                check(c.defence()==a.site&&c.relations.wall.available(c),"defence unavailable");
            }
            var restored=CampaignData.load(work.save(new CompoundTag()));
            var receipt=Council.page(c,RAMPART);var snapshot=Council.page(restored.state,RAMPART);
            check((snapshot==null)==(receipt==null)&&c.encounter==restored.state.encounter,"reload");
            if(receipt!=null)check(Arrays.equals(receipt.lines(),snapshot.lines())&&
                Arrays.equals(receipt.options(),snapshot.options()),"terms changed after reload");
            server.overworld().getDataStorage().set("blockcrown_"+player.getStringUUID(),restored);
            check(CampaignData.get(player)==restored,"world document");
            restored.setDirty();loads++;Net.sendView(player,restored.state,0);
        }catch(AssertionError|RuntimeException ex){fault=ex.toString();}
    }
    private static void load(Scene a,boolean resume){
        act("prepare "+a,v->{prior=v.c;SurveyTowns.drive(v.mc,p->server(p,a,resume));});
        waitFor("receipt "+a,v->{check(fault==null,fault);return prior!=v.c;});
    }
    private static Object pane(View v){return read(v.people,"parley");}
    private static String body(View v){
        int x=number(pane(v),"body")+2,top=number(pane(v),"top"),end=number(pane(v),"bottom");
        return v.ink.stream().filter(i->i.box().x()==x&&i.box().y()>=top&&i.box().y()<end)
            .map(Ink::text).collect(Collectors.joining());
    }
    private static void expect(String seen,String line){
        check(seen.replaceAll("\\s+","").contains(line.replaceAll("\\s+","")),"missing "+line+" in "+seen);
    }
    private static Stories.Option offer(Campaign c,int code){
        return Arrays.stream(Council.page(c,RAMPART).options()).filter(o->(o.packet()&31)==code).findFirst().orElseThrow();
    }
    private static void choose(Scene a){
        size(a.small,a.code==3);load(a,false);
        act("call "+a.label,v->{
            v.button("撤离");boolean town=v.c.sites.get(a.site).town;
            check(v.find(town?"村口喊话":"城下喊话")==null,"wrong challenge");
            v.click(town?"城下喊话":"村口喊话");defences++;
        });
        StringBuilder readBack=new StringBuilder();
        waitFor("read "+a.label,v->{
            var sheet=Council.page(v.c,RAMPART);
            var place=v.c.sites.get(a.site);
            check(sheet.title().equals(place.name+(place.town?"（城下喊话）":"（村口喊话）")),"wrong title "+sheet.title());
            check(number(pane(v),"address")==RAMPART&&sheet.speaker()==8+a.hero,"speaker");
            if(readBack.isEmpty())photo(a.label);
            readBack.append(body(v));if(v.find("下页")!=null){v.click("下页");return false;}
            for(String line:sheet.lines())expect(readBack.toString(),line);
            records++;
            if(a.code==0){check(sheet.options().length==0,"feud");v.click("返回");return true;}
            check(sheet.options().length==5,"available answers");
            prior=v.c;v.click("选项 5");return true;
        });
        if(a.code==0)return;
        waitFor("pick "+a.label,v->{
            var o=offer(v.c,a.code);check(o.available(),"refused "+o);
            String label=o.label();
            if(v.find(label)==null&&v.ink.stream().noneMatch(i->i.text().endsWith("…")&&
                i.text().length()>2&&label.startsWith(i.text().substring(0,i.text().length()-1)))&&v.find("下页")!=null){
                v.click("下页");return false;
            }
            v.option(label).hit(v.map);return true;
        });
        var terms=new StringBuilder();
        waitFor("seal "+a.label,v->{
            var o=offer(v.c,a.code);
            check(v.c==prior&&o.equals(read(pane(v),"choice")),"wrong answer");
            terms.append(body(v));if(v.find("下页")!=null){v.click("下页");return false;}
            expect(terms.toString(),"你：“"+o.label()+"”");expect(terms.toString(),o.hint());
            check("".equals(read("ConversationPortrait","sentence")),"attacker spoke the player's proposal");
            if(a.code==2){
                check(o.label().equals(SurveyVoices.escort()),"wrong offer for count-only import");
                    expect(terms.toString(),SurveyVoices.escort());
                int x=number(pane(v),"body")+2;
                var lines=v.ink.stream().filter(i->i.box().x()==x).map(Ink::text).collect(Collectors.joining(" / "));
                trace("RAMPARTTALK_LINES serif="+serif()+" "+lines);
                if(!serif()){
                    photo(a.label+"-offer");
                    terms.setLength(0);press(v.map,GLFW_KEY_F7);return false;
                }
                photo(a.label+"-offer-serif");
            }else photo(a.label+"-offer");
            v.click("确认");choices++;return true;
        });
        waitFor("outcome "+a.label,v->{
            var c=v.c;if(c==prior)return false;
            check(c.battles==0&&!c.relations.mayParley(c),"second attempt");
            if(a.code==4)check(c.encounter<0&&c.here!=a.site&&c.sites.get(a.site).lord==a.hero&&
                c.honour.value(c,Honour.CARE)==prior.honour.value(prior,Honour.CARE)+1,"concession");
            else if(a.code==5||a.code==3&&a.count>10){
                check(c.defence()==a.site&&v.find("城下喊话")==null&&v.find("村口喊话")==null,"still at the gate");
                if(a.code==3){check(!c.relations.wall.refusal().isEmpty(),"backlash");photo("refusal");}
            }else{
                check(c.encounter<0&&c.relations.wall.hours(c,a.site)==24,"lost delay");
                if(a.code==2)check(c.company.prisoners==0&&c.audience.bonds[a.hero].trust==a.bond+1,"release");
            }
            trace("RAMPARTTALK_SIGN hero="+a.hero+" site="+a.site+" action="+a.code+" after="+c.message);
            return true;
        });
        load(a,true);
        if(a.code==1){
            act("open garrison",v->press(v.map,GLFW_KEY_K));
            act("fief page",v->{if(tab(v.map,"REALM")&&number(v.court,"landPage")==3)v.click("领地");});
            act("break the agreement",v->{photo("cost");prior=v.c;v.click("撕毁约定出战（守信降低 2 点）");});
            waitFor("the other captain objects",v->{
                if(prior==v.c)return false;
                check(v.c.defence()==a.site&&v.c.honour.value(v.c,Honour.WORD)==prior.honour.value(prior,Honour.WORD)-2&&
                    !v.c.relations.wall.refusal().isEmpty()&&v.find("城下喊话")==null&&v.find("村口喊话")==null,"no betrayal recorded");
                photo("broken");return true;
            });
        }
    }
    private static void plan(){
        initial=null;fault=null;loads=choices=records=defences=0;
        choose(new Scene(2,1,1,9,14,false,"friends"));
        choose(new Scene(3,1,2,2,13,true,"prisoners-small"));
        choose(new Scene(4,0,3,4,28,true,"village-small"));
        choose(new Scene(7,1,3,3,8,false,"hold"));
        choose(new Scene(15,1,4,3,8,false,"surrender"));
        choose(new Scene(6,0,5,2,14,true,"leave-small"));
        choose(new Scene(5,1,0,-6,14,false,"feud"));
        load(null,false);
        act("reset",v->check(v.c.encounter<0&&v.c.battles==0&&choices==6&&records==7&&defences==7,"incomplete walk"));
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"ramparttalk",SurveyRampartTalk::plan,
            ()->"answers="+choices+" captains="+records+" encounters="+defences+" loads="+loads);
    }
}
