package cn.blockcrown;

import cn.blockcrown.sim.*;
import cn.blockcrown.sim.ParleyStage.Scene;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.util.Arrays;
import java.util.stream.Collectors;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.ParleyStage.*;
import static cn.blockcrown.sim.ParleyStage.Scene.*;
import static org.lwjgl.glfw.GLFW.*;

/** Every offer is selected from measured, rendered type. Fixtures also advance
 * one expired pledge and transfer a holding while the old price is on screen. */
final class SurveyParley {
    private enum Restore { PREPARE,SAVE,DEADLINE,GRANT,OPENING }
    private static CompoundTag opening;
    private static volatile String fault;
    private static volatile int loads;
    private static int seals,locks,looks,intercepts,turns;
    private static int finds,wheels,vacancies;
    private static Campaign prior;
    private static Receipt ledger;

    private static void server(ServerPlayer p,Scene scene,Restore mode){
        try{
            var server=p.getServer();
            requireWorld(server!=null&&"parley".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP));
            var data=CampaignData.get(p);var old=data.state;
            requireWorld(old.paused&&old.seed==143748L&&old.battles==0&&old.encounter<0&&!old.mission.active());
            if(opening==null)opening=data.save(new CompoundTag());
            var input=mode==Restore.PREPARE||mode==Restore.OPENING?opening.copy():data.save(new CompoundTag());
            var staged=CampaignData.load(input);var c=staged.state;
            if(mode==Restore.PREPARE)arrange(c,scene);
            if(mode==Restore.DEADLINE)mature(c);
            if(mode==Restore.GRANT)grant(c);
            var restored=CampaignData.load(staged.save(new CompoundTag()));
            var copy=restored.state;
            requireWorld(copy.paused&&copy.seed==143748L&&copy.battles==0&&copy.encounter==c.encounter);
            if(mode!=Restore.OPENING){
                var expected=Council.page(c,scene.page());var actual=Council.page(copy,scene.page());
                check(before(copy,scene).equals(before(c,scene))&&expected!=null&&actual!=null&&
                    expected.speaker()==actual.speaker()&&expected.title().equals(actual.title())&&
                    Arrays.equals(expected.lines(),actual.lines())&&Arrays.equals(expected.options(),actual.options()),
                    "reload changed "+scene);
            }
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),restored);
            check(CampaignData.get(p)==restored,"failed to reopen scratch save");
            restored.setDirty();loads++;Net.sendView(p,copy,0);
        }catch(RuntimeException|AssertionError e){fault=e.toString();}
    }
    private static void requireWorld(boolean ok){check(ok,"unexpected parley world");}
    private static void load(Scene s,Restore mode){
        act("stage "+s+" "+mode,v->{
            prior=v.c;
            SurveyTowns.drive(v.mc,p->server(p,s,mode));
        });
        waitFor("installed "+s+" "+mode,v->{
            check(fault==null,fault);
            if(v.c==prior)return false;
            if(mode==Restore.DEADLINE){
                check(v.c.honour.value(v.c,Honour.WORD)==prior.honour.value(prior,Honour.WORD)-2&&
                    v.c.audience.bonds[0].trust==prior.audience.bonds[0].trust-4,"wrong overdue consequence");
            }
            if(mode==Restore.GRANT){
                check(ledger.fee()==220&&before(v.c,s).fee()==420&&v.c.gold==ledger.gold()&&
                    read(pane(v),"choice")==null&&v.find("确认")==null,"old price remained signable");
                trace("PARLEY_NEW_PRICE before=220 after=420 unchanged="+v.c.gold);
            }
            return true;
        });
    }
    private static void stage(Scene s,boolean tiny,boolean serif){size(tiny,serif);load(s,Restore.PREPARE);}
    private static Object pane(View v){return read(v.people,"parley");}
    private static void page(View v,Scene s){
        check((s.field()?(boolean)read(v.people,"field"):tab(v.map,"PEOPLE")&&(boolean)read(v.people,"negotiating"))&&
            number(pane(v),"address")==s.page(),"not in "+s);
    }
    private static String body(View v){
        int x=number(pane(v),"body")+2,top=number(pane(v),"top"),end=number(pane(v),"bottom");
        int right=number(pane(v),"right")-2;
        return v.ink.stream().filter(i->i.box().y()>=top&&i.box().y()<end&&
            (i.box().x()==x||i.box().x()+i.box().w()==right&&(i.text().endsWith(" 点")||i.text().endsWith(" 银"))))
            .map(Ink::text).collect(Collectors.joining());
    }
    private static void text(String seen,String expected){
        check(seen.replaceAll("\\s+","").contains(expected.replaceAll("\\s+","")),"missing "+expected+" in "+seen);
    }
    private static void readAll(Scene s,String image){
        var words=new StringBuilder();var spoken=new StringBuilder();
        waitFor("read "+s+" "+image,v->{
            page(v,s);
            var sheet=Council.page(v.c,s.page());
            check(sheet!=null&&!(boolean)read(pane(v),"listing")&&read(pane(v),"choice")==null,"not reading");
            if(image!=null&&words.length()==0)photo(image);
            words.append(body(v));
            if(sheet.speaker()>=0)spoken.append(read("ConversationPortrait","sentence"));
            if(v.find("下页")!=null){v.click("下页");turns++;return false;}
            for(String line:sheet.lines()){
                text(words.toString(),line);
                if(sheet.speaker()>=0){
                    String prefix=Stories.name(sheet.speaker())+"：“";
                    if(line.startsWith(prefix)){
                        int end=line.indexOf('”',prefix.length());
                        if(end>prefix.length())text(spoken.toString(),line.substring(prefix.length(),end));
                    }
                }
            }
            looks++;
            trace("PARLEY_READ "+s+" width="+v.map.width+" serif="+serif()+" speaker="+sheet.speaker()+
                " spoken="+spoken.length()+" n="+sheet.options().length);
            return true;
        });
    }

    private static void peer(Scene s,int entry){
        act("P "+s,v->{if(tab(v.map,"PEOPLE"))press(v.map,GLFW_KEY_P);press(v.map,GLFW_KEY_P);});
        act("lords "+s,v->v.click("领主"));
        waitFor("find lord "+s,v->{
            check((boolean)read(v.people,"nobles"),"not a lord");
            int id=number(v.people,"id");
            if(id==s.hero)return true;
            press(v.map,Math.floorMod(s.hero-id,16)<8?GLFW_KEY_RIGHT:GLFW_KEY_LEFT);return false;
        });
        open(s,entry);
    }
    private static void open(Scene s,int entry){
        act("audience "+s+" "+entry,v->{
            check(number(v.people,"id")==s.hero&&(boolean)read(v.people,"nobles"),"wrong peer");
            String spoken=s.distant()?"":v.c.audience.scene(v.c,s.hero).speech();
            check(spoken.equals(read("ConversationPortrait","sentence")),"wrong lord voice "+s);
            prior=v.c;ledger=before(v.c,s);
            if(entry==0)v.click("交涉");
            else{
                var reply=Arrays.stream(v.c.audience.scene(v.c,s.hero).options()).filter(q->q.code()==entry).findFirst().orElseThrow();
                v.option(reply.label()).hit(v.map);
            }
        });
        if(entry==Audience.SWEAR&&s==OATH)received(s,5);
        else waitFor("read-only audience "+s,v->{
            page(v,s);
            check(v.c==prior&&before(v.c,s).equals(ledger)&&((long)read(pane(v),"sent"))==0,"inquiry sent a packet");
            return true;
        });
    }
    private static void received(Scene s,int code){
        waitFor("receipt "+s+" "+code,v->{
            if(v.c==prior)return false;
            receipt(v.c,s,code,ledger);seals++;
            if(!s.field()&&!s.gates()){
                page(v,s);
                check(read(pane(v),"choice")==null&&v.find("确认")==null,"repeatable "+s);
            }
            trace("PARLEY_SIGN "+s+" action="+code+" silver="+v.c.gold+" word="+v.c.honour.value(v.c,Honour.WORD)+
                " trust="+(s.hero<0?"-":v.c.audience.bonds[s.hero].trust)+" result="+v.c.message);
            return true;
        });
    }
    private static void review(Scene s,int code,boolean ready,String photo){
        var words=new StringBuilder();
        act("options "+s+" "+code,v->{
            page(v,s);prior=v.c;ledger=before(v.c,s);
            v.click("选项 "+Council.page(v.c,s.page()).options().length);
        });
        waitFor("select "+s+" "+code,v->{
            page(v,s);
            check((boolean)read(pane(v),"listing"),"missing list");
            var offer=option(v.c,s,code);
            check(offer.available()==ready,"wrong lock "+s+" "+offer);
            String label=offer.label();
            if(v.find(label)==null&&v.ink.stream().noneMatch(i->i.text().endsWith("…")&&
                i.text().length()>2&&label.startsWith(i.text().substring(0,i.text().length()-1)))&&v.find("下页")!=null){
                v.click("下页");turns++;return false;
            }
            v.option(label).hit(v.map);return true;
        });
        waitFor("check "+s+" "+code,v->{
            page(v,s);
            var offer=option(v.c,s,code);
            check(v.c==prior&&before(v.c,s).equals(ledger)&&offer.equals(read(pane(v),"choice")),"wrong or early response");
            if(Council.page(v.c,s.page()).speaker()>=0)
                check("".equals(read("ConversationPortrait","sentence")),"player choice assigned to lord");
            words.append(body(v));
            if(v.find("下页")!=null){
                check(v.find("确认")==null,"seal before end of terms");v.click("下页");turns++;return false;
            }
            text(words.toString(),offer.label());text(words.toString(),offer.hint());text(words.toString(),offer.blocked());
            if(ready)v.button("确认");
            else{check(v.find("确认")==null&&!offer.blocked().isBlank(),"usable despite lock");locks++;}
            if(photo!=null)photo(photo);
            return true;
        });
    }
    private static void sign(Scene s,int code,String image){
        review(s,code,true,image);
        act("seal "+s+" "+code,v->{
            var target=v.button("确认");target.hit(v.map);target.hit(v.map);
        });
        received(s,code);
    }
    private static void cancel(Scene s){
        act("cancel "+s,v->v.click(s.field()?"取消":"返回"));
        act("close list "+s,v->{
            check(v.c==prior&&before(v.c,s).equals(ledger)&&read(pane(v),"choice")==null,"cancel changed terms");
            v.click(s.field()?"返回正文":"返回");
        });
    }
    private static void wheel(View v,int direction){
        check(v.map.mouseScrolled(v.panel.x()+v.panel.w()/2,v.panel.y()+43,direction),"wheel ignored");
        wheels++;
    }
    private static void card(View v,int hero){
        String name=Dominion.LORDS[hero],title=Stories.role(v.c,Stories.key(true,hero))+" "+name;
        v.click(v.find(title)==null?name:title);
    }
    private static void location(Scene s,boolean throughParley){
        act("locate "+s,v->{
            if(throughParley)page(v,s);
            prior=v.c;ledger=before(v.c,s);
            photo(throughParley?"locate-letter-small":"locate-peer-small");
            v.click("定位");
        });
        act("no pursuit "+s,v->{
            var lord=Dominion.lord(v.c,s.hero);
            check(tab(v.map,"MAP")&&number(v.map,"locatedParty")==v.c.parties.indexOf(lord)&&
                v.c==prior&&v.c.tracking==prior.tracking&&v.c.time==prior.time&&v.c.encounter<0&&
                before(v.c,s).equals(ledger),"inspection started a pursuit or sent a packet");
            finds++;
        });
    }
    private static void routes(){
        stage(LOANS,true,false);
        act("P directory",v->press(v.map,GLFW_KEY_P));
        act("directory",v->v.click("名录"));
        act("travellers",v->{
            for(int i=0;i<Roadfolk.ALL.length;i++)v.require(v.c.sites.get(v.c.tales.where(i)).name);
            photo("travellers-small");v.click("亲友");
        });
        act("family sheet stays in list",v->{
            check((boolean)read(v.people,"index")&&(boolean)read(v.people,"family"),"group exited directory");
            for(int i=0;i<8;i++)v.require(v.c.household.where(v.c,i));
            photo("relatives-small");v.click("领主");
        });
        act("credit badges",v->{
            check((boolean)read(v.people,"index")&&v.c.relations.contact(v.c,0).request()==120,"wrong credit");
            v.require("借");photo("lords-small");press(v.map,GLFW_KEY_RIGHT);
        });
        act("second column of lords",v->{check(number(v.people,"id")>=8,"skipped peer page");v.click("<");});
        act("choose lender",v->card(v,0));
        location(LOANS,false);
        peer(LOANS,0);
        act("loan list",v->v.click("选项 "+Council.page(v.c,LOANS.page()).options().length));
        act("wheel over terms",v->{page(v,LOANS);wheel(v,-1);});
        act("last page of terms",v->{
            page(v,LOANS);
            check((boolean)read(pane(v),"listing")&&number(pane(v),"optionPage")==Math.min(1,number(pane(v),"leaves")-1),
                "wheel skipped or changed speakers");
            v.option(option(v.c,LOANS,4).label()).hit(v.map);
        });
        act("credit conditions",v->{page(v,LOANS);v.button("确认");photo("credit-small");wheel(v,-1);});
        act("no signature on scroll",v->{
            page(v,LOANS);
            check(read(pane(v),"choice")!=null&&v.c==prior&&before(v.c,LOANS).equals(ledger),"scroll signed an offer");
            v.click("返回");
        });
        stage(REFUSED,true,true);peer(REFUSED,0);location(REFUSED,true);
        stage(LOANS,true,false);
        change("insufficient grant",ParleyStage::shortage);
        act("K",v->press(v.map,GLFW_KEY_K));
        act("land register",v->v.click("封地治理"));
        act("exact fee to request",v->{
            var p=v.c.roll.petition(v.c);
            v.require(p.requirement());v.button(p.place()==v.c.here?"查看驻地":"定位村庄");
            check(v.find("请求授封")==null&&!p.pending(),"premature grant");
            photo("land-locked-small");
        });
        change("fund seal",c->c.gold++);
        act("funded request",v->{
            var p=v.c.roll.petition(v.c);
            check(!p.pending()&&p.requirement().isEmpty(),"wrong fee");
            photo("land-ready-small");prior=v.c;v.click("请求授封");
        });
        waitFor("grant handed to U",v->{
            if(v.c==prior)return false;
            check(number(v.court,"landPage")==3&&number(v.council,"selected")==MusterRoll.GRANT&&
                v.c.gold==prior.gold&&v.c.roll.petition(v.c).pending(),"request skipped signature");
            v.click("军役");return true;
        });
        stage(LOANS,true,true);
        change("lack of rank",ParleyStage::junior);
        act("K insufficient rank",v->press(v.map,GLFW_KEY_K));
        act("go to camp",v->v.click("驻地与围城"));
        act("siege blocked",v->{
            v.require(v.c.domain.siegeRequirement(v.c,v.c.here));v.button("查看军籍");
            check(v.find("扎营包围"+v.c.sites.get(v.c.here).name)==null,"offer to lay siege without rank");
            photo("rank-locked-small");v.click("查看军籍");
        });
        act("J gate",v->{
            check(tab(v.map,"SERVICE")&&v.c.domain.siege<0,"wrong rank destination");
            trace("PARLEY_ROUTES finds="+finds+" wheel="+wheels+" grants=1");
            press(v.map,GLFW_KEY_J);
        });
    }

    private static void diplomacy(){
        stage(AMENDS,true,false);peer(AMENDS,Audience.APOLOGY);readAll(AMENDS,"apology-small");
        sign(AMENDS,18,"apology-cost-small");readAll(AMENDS,"apology-answer-small");
        review(AMENDS,18,false,null);cancel(AMENDS);

        stage(REFUSED,true,true);peer(REFUSED,0);readAll(REFUSED,"gate-small");
        review(REFUSED,1,false,"post-locked-small");cancel(REFUSED);

        stage(COURIER,false,false);peer(COURIER,Audience.DISCUSS);readAll(COURIER,"letter");
        sign(COURIER,1,null);readAll(COURIER,"letter-reasons");
        review(COURIER,6,true,null);cancel(COURIER);
        sign(COURIER,6,"letter-confirm");readAll(COURIER,"pass");
        stage(REBUFF,true,false);peer(REBUFF,0);
        sign(REBUFF,1,null);sign(REBUFF,7,null);readAll(REBUFF,"letter-refused-small");

        for(Scene s:new Scene[]{LOANS,BROKEN}){
            boolean good=s==LOANS;
            stage(s,!good,false);peer(s,Audience.DISCUSS);readAll(s,good?"lord":null);
            sign(s,4,null);sign(s,6,null);readAll(s,good?"counter":null);
            sign(s,24,good?"promise":"promise-small");
            load(s,Restore.SAVE);readAll(s,good?"loan":null);
            if(good){
                sign(s,20,"supplies");readAll(s,"kept");
            }else{
                act("lookup a live loan",v->v.click("名录"));
                act("check loan badge",v->{
                    v.require("欠");v.require("诺");
                    String due=v.c.relations.obligations(0);
                    check(due.startsWith("第 24 日前")&&due.contains("第 38 日到期"),"wrong deadlines "+due);
                    photo("debt-small");card(v,0);
                });
                act("back to loan",v->v.click("交涉"));
                load(s,Restore.DEADLINE);readAll(s,"broken-small");
            }
            sign(s,16,null);
            if(good)for(int elapsed:new int[]{7,21}){
                load(s,Restore.SAVE);
                change("same lender after "+elapsed,c->returnToLender(c,elapsed));
                sign(s,4,null);
                act("renewed request",v->checkRenewal(v.c,elapsed));
                readAll(s,elapsed==7?"loan-repeat":"loan-practice");
                sign(s,9,null);sign(s,16,null);
                act("same loan credit",v->trace("PARLEY_RENEW day="+v.c.day()+" points="+
                    v.c.professions.points(Professions.PARLEY)+" debt="+v.c.relations.debt(s.hero)));
            }
        }

        stage(FIFTH,true,false);peer(FIFTH,0);sign(FIFTH,2,null);
        act("return without mediation",v->v.click("交谈"));
        open(FIFTH,Audience.SWEAR);
        act("mediation not mistaken for recruitment",v->{
            check(option(v.c,FIFTH,5).available(),"fifth addressee vanished");
            photo("interrupted-small");
        });
        sign(FIFTH,30,null);

        stage(OATH,false,false);peer(OATH,Audience.SWEAR);
        readAll(OATH,"oath");sign(OATH,8,null);
        readAll(OATH,"oath-terms");
        review(OATH,25,true,"oath-review");
        load(OATH,Restore.GRANT);readAll(OATH,"oath-repriced");
        review(OATH,25,true,"oath-repriced-review");cancel(OATH);
        load(OATH,Restore.SAVE);
        size(true,true);readAll(OATH,"oath-terms-small");
        sign(OATH,25,"oath-review-small");
        size(false,false);readAll(OATH,"oath-sworn");
    }
    private static void field(Scene s,int action,boolean small,String name){
        stage(s,small,s==WATCH);
        act("encounter "+s,v->{
            check(v.c.encounter>=0&&v.c.relations.mayParley(v.c),"no meeting");
            v.button("撤离");v.click("先说句话");intercepts++;
        });
        if(s==DEFIANCE){
            act("leave the meeting",v->{page(v,s);press(v.map,GLFW_KEY_ESCAPE);});
            act("meeting remains available",v->v.click("先说句话"));
        }
        readAll(s,name);
        if(s==BAND){review(s,action,true,null);cancel(s);}
        if(s==PEER){review(s,4,false,"foreign-captives");cancel(s);}
        sign(s,action,name+"-terms");
        if(s==DEFIANCE){
            act("refusal",v->{
                check(v.find("先说句话")==null,"second try after refusal");
                photo("field-refusal-small");prior=v.c;v.click("撤离");
            });
            waitFor("withdrawal",v->{
                if(v.c==prior)return false;
                check(v.c.encounter<0&&v.c.gold==prior.gold-prior.escapeCost(),"wrong withdrawal cost");
                return true;
            });
        }
    }
    private static void gate(Scene s,int code,boolean small,String image){
        stage(s,small,false);
        act("K siege camp",v->press(v.map,GLFW_KEY_K));
        act("camp to gate",v->{
            if(tab(v.map,"REALM")&&number(v.court,"landPage")==3)v.click("领地");
        });
        act("offer surrender",v->{
            v.require("可劝降，劝降值与条件合计须达 50 点");v.click("劝降");
        });
        act("U gate",v->{
            check(number(v.council,"selected")==Relations.GATES,"not the besieged gate");
            var page=Council.page(v.c,Relations.GATES);
            var options=page.options();
            String body=String.join("",page.lines());
            check(Arrays.stream(page.lines()).map(cn.blockcrown.sim.BookRows::plain)
                    .anyMatch(row->row.matches("当前劝降值 [−-]?[0-9]+ 点"))&&!body.contains("开门值"),
                    "wrong capitulation terms "+body);
            check(body.contains("加上开出的条件，劝降值须达 50 点。谈崩后须等 24 小时。")&&
                    options.length==3&&Arrays.stream(options).allMatch(o->o.hint().startsWith("劝降值 ")&&
                    (o.hint().contains("还差 ")||o.hint().contains("已达 50 点"))),"no threshold or cooldown "+body);
            if(!v.c.sites.get(v.c.here).town)check(Arrays.stream(options).noneMatch(o->o.label().contains("开门"))&&
                options[2].label().contains("放下兵器"),"village challenged as a fort");
            long count=Arrays.stream(options).filter(Stories.Option::available).count();
            check(count>0,"surrender unavailable");
            photo(image);
            v.click("可选 "+count+" 项");
        });
        waitFor("gate conditions",v->{
            var offer=option(v.c,s,code);
            if(v.find(offer.label())==null&&v.find("下页")!=null){v.click("下页");return false;}
            v.option(offer.label()).hit(v.map);return true;
        });
        waitFor("sign at the gate",v->{
            check(option(v.c,s,code).equals(read(v.council,"review")),"wrong siege offer");
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            photo(image+"-seal");prior=v.c;ledger=before(v.c,s);v.click("确认执行");return true;
        });
        received(s,code);
        if(s==STRONG){
            act("once per day",v->{v.button("查看条件");photo("gate-denied-small");});
        }
        act("leave U",v->{if(tab(v.map,"REALM"))press(v.map,GLFW_KEY_K);});
    }

    private static void vacant(boolean town){
        int site=town?1:0;
        String enter=town?"直接进城":"直接进村",note=(town?"城头":"村口")+"没人应声，可"+enter;
        String name=town?"empty-town":"empty-village-small";
        stage(WEAK,!town,!town);
        change("no garrison "+site,c->{
            c.domain.siege=-1;travel(c,site);c.domain.siege=site;
            var place=c.sites.get(site);
            check(place.town==town&&c.domain.hostile(Dominion.CROWN,place.faction),"wrong settlement");
            Arrays.fill(place.watch,0);
        });
        act("inspect siege",v->press(v.map,GLFW_KEY_K));
        act("select camp",v->{if(number(v.court,"landPage")==3)v.click("领地");});
        act("no one answers",v->{
            v.require(note);v.button(enter);check(v.find("发起强攻")==null,"phantom garrison");
            photo(name);prior=v.c;v.click("劝降");
        });
        act("empty table",v->{
            var page=Council.page(v.c,Relations.GATES);
            check(v.c==prior&&number(v.council,"selected")==Relations.GATES&&page.options().length==3&&
                Arrays.stream(page.options()).allMatch(o->!o.available()&&o.blocked().equals(note)),"empty settlement accepted an offer");
            v.require(note);v.button("查看条件");photo(name+"-terms");v.click("领地");
        });
        act("enter unopposed",v->{check(v.c==prior,"inspection cost");v.click(enter);});
        waitFor("transfer without fighting",v->{
            if(v.c==prior)return false;
            var c=v.c;
            check(c.encounter<0&&c.domain.siege<0&&c.sites.get(site).faction==Dominion.CROWN&&
                c.career.merit==prior.career.merit&&c.battles==0&&c.relations.gates.requirement(c)==null,
                "credit for an empty settlement "+c.message);
            vacancies++;trace("PARLEY_VACANT site="+site+" merit="+c.career.merit);
            if(tab(v.map,"REALM"))press(v.map,GLFW_KEY_K);return true;
        });
    }
    private static void plan(){
        ledgersReset();
        routes();
        diplomacy();
        field(BAND,1,false,"bandits");
        field(WATCH,1,true,"patrol-small");
        field(PEER,6,false,"field-lord");
        field(EXCHANGE,4,true,"field-release-small");
        field(DEFIANCE,2,true,"field-shout-small");
        gate(STRONG,3,true,"siege-small");
        gate(WEAK,2,false,"surrender");
        vacant(false);vacant(true);
        load(null,Restore.OPENING);
        act("opening restored",v->{
            check(v.c.encounter<0&&v.c.domain.siege<0&&v.c.battles==0&&v.c.relations.debt(0)==0,"opening not restored");
            check(seals==32&&intercepts==5&&locks==3&&looks==27&&vacancies==2,"missing parley cases "+seals+" reads="+looks);
            opening=null;prior=null;ledger=null;
        });
    }
    private static void ledgersReset(){
        opening=null;prior=null;ledger=null;fault=null;loads=seals=looks=intercepts=turns=locks=finds=wheels=vacancies=0;
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"parley",SurveyParley::plan,()->"receipts="+seals+" locks="+locks+" reads="+looks+
            " encounters="+intercepts+" turns="+turns+" reloads="+loads+" vacant="+vacancies);
    }
}
