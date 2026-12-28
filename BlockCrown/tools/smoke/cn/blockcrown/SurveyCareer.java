package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import java.util.Arrays;
import java.util.function.BiPredicate;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.MusterRoll.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_J;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;

/** One disposable campaign. The server stages battle outcomes and supply levels.
 * Every signature, promotion, grant and change of allegiance goes through J and U. */
final class SurveyCareer {
    private static final int FOUND=220;
    private static int reads,signatures,promotions,locks,legacy,portraits,absent;
    private static Campaign prior;

    private static boolean screen(View v,int id,String state){
        return tab(v.map,"REALM")&&number(v.court,"landPage")==3&&
            number(v.council,"section")==(id==FOUND?1:2)&&Integer.valueOf(id).equals(read(v.council,"selected"))&&
            state.equals(read(v.council,"view").toString());
    }
    private static Council.Sheet sheet(Campaign c,int id){
        var page=Council.page(c,id);
        check(page!=null,"missing military item "+id);
        return page;
    }
    private static Stories.Option option(Campaign c,int id,int action){
        for(var o:sheet(c,id).options())if((o.packet()&31)==action)return o;
        throw new AssertionError("missing action "+id+"/"+action);
    }
    private static String entry(Campaign c,int id){
        return Council.entries(c,2).stream().filter(e->e.id()==id).findFirst().orElseThrow().title();
    }
    private static String participant(View v,int id,Council.Sheet sheet){
        if(id>=350&&id<353)return switch(v.c.roll.status(id-350)){
            case 2->"营救";case 4->"遗物";default->"去留";
        };
        long n=Arrays.stream(sheet.options()).filter(Stories.Option::available).count();
        return n==0?"查看条件":id<300||id>=400?"可选 "+n+" 项":"答复 "+n+" 项";
    }
    private static void portrait(View v,int id,Council.Sheet page){
        var actor=(Soldier)read("ConversationActor","current");
        boolean profile=id>=350&&id<350+ComradeLook.COUNT;
        if(profile&&!ComradeLook.present(v.c,id-350)){
            check(actor==null||actor.comrade()<0,"absent soldier still on screen "+id);
            absent++;
            return;
        }
        if(!profile&&(id<=SERVICE||id>ERRAND||page.speaker()>=0))return;
        int key=profile?id-350:number(v.council,"comrade");
        if(!profile&&v.c.roll.archived(id)&&number(v.council,"liveAnswer")!=id){
            check(key==-1&&read(v.council,"reading")==null&&read(v.council,"quotes")==null,
                "record reanimated an earlier witness "+id);
            return;
        }
        if(!profile){
            boolean speaker=false;
            for(String line:page.lines())for(int i=0;i<ComradeLook.COUNT;i++)
                if(ComradeLook.present(v.c,i)&&line.contains(ComradeLook.name(i)+"：“"))speaker=true;
            if(!speaker){check(key==-1,"unexpected speaker "+id);return;}
            check(key>=0&&actor!=null,"missing comrade speaker "+id);
            key=actor.comrade();
        }
        check(ComradeLook.present(v.c,key)&&actor!=null&&actor.comrade()==key&&actor.getId()<0&&
            v.mc.level.getEntity(actor.getId())==null&&!actor.isAddedToWorld()&&
            actor.face()==ComradeLook.face(v.c.seed,key)&&actor.visage()==ComradeLook.visage(v.c.seed,key)&&
            actor.side()==v.c.gear.color&&actor.unitClass()==ComradeLook.role(v.c,key)&&
            actor.equipped()==ComradeLook.equipped(v.c,key)&&actor.getMainHandItem().isEmpty()&&
            actor.getOffhandItem().isEmpty(),"wrong comrade portrait "+id+"/"+key);
        String name=ComradeLook.name(key),words=(String)read("ConversationPortrait","sentence");
        v.require(name);
        if(profile)check(words.isEmpty(),"roster text spoken aloud");
        else if(id==ROLL||id==REAR||id==MAIL||id==ACCOUNT)check(words.isEmpty()&&actor.gesture()==Motion.CALM,"salute at a loss "+id);
        else if(!words.isEmpty())check(Arrays.stream(page.lines()).anyMatch(s->s.contains(name+"：“"+words+"”")),
            "another soldier's line "+name+" "+words);
        else if(number(v.council,"leaves")==1)throw new AssertionError("missing speech "+id);
        portraits++;
        trace("CAREER_PORTRAIT item="+id+" comrade="+key+" role="+actor.unitClass()+
            " issued="+actor.equipped()+" face="+actor.face()+" visage="+actor.visage());
    }
    private static void open(int id,String image){
        int[] next={0};
        var text=new StringBuilder();
        waitFor("military item "+id,v->{
            if(!screen(v,id,"LETTER"))return false;
            var page=sheet(v.c,id);
            int leaf=number(v.council,"leaf"),pages=number(v.council,"leaves");
            check(leaf==next[0]&&leaf<pages,"wrong page "+leaf+"/"+pages);
            v.require(page.title());
            portrait(v,id,page);
            if(page.speaker()>=0){
                var actor=(Soldier)read("ConversationActor","current");
                check(actor!=null&&actor.getId()<0&&actor.face()==page.speaker()&&
                      v.mc.level.getEntity(actor.getId())==null,"wrong portrait for "+id);
                v.require(Stories.name(page.speaker()));
            }
            if(leaf==0&&image!=null)photo(image);
            int start=(boolean)read(v.council,"narrow")?number(v.council,"x"):number(v.council,"split")+8;
            int top=number(v.council,"top")+(v.panel.h()<201?22:29);
            int end=number(v.council,"end")-(v.panel.h()<201?15:18);
            // Captions occupy the portrait column and must not break a sentence spanning two leaves.
            var sitter=(Soldier)read("ConversationActor","current");
            String caption=page.speaker()>=0?Stories.name(page.speaker()):
                sitter!=null&&sitter.comrade()>=0?ComradeLook.name(sitter.comrade()):"";
            for(var line:v.ink)if(line.box().x()>=start&&line.box().y()>=top&&line.box().y()<end){
                boolean inline=false;
                for(var button:v.buttons)if(line.box().overlaps(button)){
                    check(button.contains(line.box())&&Arrays.stream(page.options()).anyMatch(o->{
                        String t=line.text().replace("…","");
                        return o.label().startsWith(t)||o.hint().startsWith(t)||o.blocked().startsWith(t);
                    }),"stray text under an answer "+line);
                    inline=true;
                }
                if(inline)continue;
                if(line.text().equals(caption)&&line.box().x()<start+79)continue;
                // BookRows pads its four-space label/value gap to the
                // active font. Keep every other glyph and space intact.
                String row=line.text();
                text.append(row.contains("     ")&&!row.contains("“")&&!row.contains("「")?row.replaceAll(" {5,}","    "):row);
            }
            if(++next[0]<pages){v.click("下页");return false;}
            check(text.indexOf(page.subtitle())>=0,"missing subtitle "+page.subtitle());
            for(String line:page.lines())check(text.indexOf(line.replace("\n",""))>=0,"cut "+line+" in "+text);
            if(page.options().length>0){
                String choices=participant(v,id,page);
                if(v.find(choices)!=null)v.button(choices);
                else for(var offer:page.options())v.option(offer.label());
            }
            reads++;
            trace("CAREER_READ item="+id+" title="+page.title()+" rank="+v.c.career.position()+
                " pages="+pages+" size="+v.map.width+"x"+v.map.height+" serif="+serif());
            return true;
        });
    }
    private static void decision(int id,int action,String image,BiPredicate<Campaign,Campaign> result){
        act("choices "+id,v->{
            check(screen(v,id,"LETTER"),"wrong item before signing");
            String button=participant(v,id,sheet(v.c,id));
            if(v.find(button)!=null)v.click(button);
        });
        waitFor("review "+id+"/"+action,v->{
            check(screen(v,id,"ACTIONS")||screen(v,id,"LETTER"),"missing offer list");
            String label=option(v.c,id,action).label();
            if(v.find(label)==null&&number(v.council,"choicePage")+1<number(v.council,"choicePages")){
                v.click("下页");return false;
            }
            v.option(label).hit(v.map);return true;
        });
        waitFor("confirm "+id+"/"+action,v->{
            check(screen(v,id,"CHECK"),"missing confirmation");
            var proposed=option(v.c,id,action);
            check(proposed.equals(read(v.council,"review")),"selected wrong action "+id+"/"+action);
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                check(v.find("确认执行")==null,"premature confirmation");v.click("下页");return false;
            }
            if(image!=null)photo(image);
            if(result==null){
                check(!proposed.available()&&!proposed.blocked().isBlank()&&v.find("确认执行")==null,"blocked action executable");
                v.require(proposed.blocked());locks++;
                v.click("返回选项");return true;
            }
            check(proposed.available(),proposed.blocked());
            prior=v.c;
            var seal=v.button("确认执行");seal.hit(v.map);seal.hit(v.map);
            return true;
        });
        if(result==null){
            act("back out "+id,v->v.click("返回详情"));return;
        }
        waitFor("receipt "+id+"/"+action,v->{
            if(v.c==prior)return false;
            check(result.test(prior,v.c),"unexpected outcome "+id+"/"+action+" "+v.c.message);
            check(v.find("确认执行")==null,"duplicate signature");
            signatures++;
            trace("CAREER_SIGN item="+id+" action="+action+" rank="+v.c.career.rank+" battles="+v.c.roll.battles+
                  " merit="+v.c.career.merit+" fame="+v.c.renown+" silver="+v.c.gold);
            return true;
        });
    }
    private static void back(){
        act("return from U",v->v.click("军役"));
        act("service page",v->{
            check(tab(v.map,"SERVICE")&&number(v.court,"rolePage")==0,"lost J");
            v.button("军旅故事");
            if(v.c.career.rank>=1&&v.c.career.rank<5)compareRank(v);
        });
    }
    private static void readTail(boolean older){
        StringBuilder words=new StringBuilder();
        int[] page={0};
        act("read comrade receipt",v->v.click("军旅年表"));
        waitFor("turn comrade receipt",v->{
            var e=v.c.chronicle.pages.get(0);
            check(e.answerRole==(older?Chronicle.ORIGINAL:Chronicle.WITNESS)&&!e.answer.isBlank(),"wrong witness role");
            check(number(v.court,"folio")==0&&number(v.court,"journalLeaf")==page[0],"wrong receipt leaf");
            int x=number(v.court,"x")+number(v.court,"w")*37/100+8;
            int top=number(v.court,"base")+25,bottom=number(v.court,"end")-22;
            for(var line:v.ink)if(line.box().x()==x&&line.box().y()>top&&line.box().y()<bottom){
                for(var button:v.buttons)check(!button.overlaps(line.box()),"journal text under control "+line);
                words.append(line.text());
            }
            if(!older&&page[0]==0)photo("journal-witness-small");
            if(v.find(">")!=null&&words.length()<(e.detail+e.answer).replace("\n","").length()){
                check(++page[0]<12,"journal cycle");v.click(">");return false;
            }
            check(words.toString().equals((e.detail+e.answer).replace("\n","")),"cut or mislabelled witness "+words);
            check(!older||page[0]>0,"legacy fixture did not overflow");
            trace("CAREER_JOURNAL kind="+e.answerRole+" leaves="+(page[0]+1)+" glyphs="+words.length());
            if(older)v.click("<");else v.click("军籍");
            return true;
        });
        if(older)act("turn journal back",v->{
            check(number(v.court,"journalLeaf")==page[0]-1&&number(v.court,"folio")==0,"page changed record");
            v.click("军籍");
        });
    }
    private static void witness(){
        readTail(false);
        // In the isolated survey copy only, join existing records into a single
        // untyped entry. Exercise real packet/save round trips and both fonts.
        change("legacy witness",c->{
            var pages=c.chronicle.pages;
            var latest=pages.get(0);
            check(latest.answerRole==Chronicle.WITNESS&&pages.get(1).answerRole==Chronicle.WITNESS&&
                pages.size()<Chronicle.LIMIT,"missing consecutive comrade receipts");
            var raw=Net.SNAPSHOT.toJsonTree(latest).getAsJsonObject();
            raw.remove("answerRole");
            var e=Net.SNAPSHOT.fromJson(raw,Chronicle.Entry.class);
            e.key=0;
            e.detail=pages.get(1).title+"\n"+pages.get(1).detail+"\n"+pages.get(1).answer+"\n"+e.title+"\n"+e.detail;
            pages.add(0,e);
        });
        size(true,true);readTail(true);
        change("restore comrade records",c->{
            check(c.chronicle.pages.remove(0).answerRole==Chronicle.ORIGINAL&&
                c.chronicle.pages.get(0).answerRole==Chronicle.WITNESS,"witness changed");
        });
        size(true,false);
    }
    private static void rosterWitness(int id,boolean leaving){
        waitFor("signed roster "+id+"/"+leaving,v->{
            var receipt=(Council.Sheet)read(v.council,"receipt");
            check(screen(v,id,"CLOSED")&&receipt!=null&&receipt.lines().length==1,"missing personal reply");
            var before=(Campaign)read(v.council,"farewell");
            int mate=id-350;
            check((leaving?before==prior:before==null)&&ComradeLook.present(leaving?before:v.c,mate)&&
                ComradeLook.present(v.c,mate)!=leaving,"wrong pre/post roster");
            var actor=(Soldier)read("ConversationActor","current");
            check(number(v.council,"comrade")==mate&&actor!=null&&actor.comrade()==mate&&
                actor.visage()==ComradeLook.visage(v.c.seed,mate),"wrong signed portrait");
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            String speech=(String)read("ConversationPortrait","sentence");
            String source=receipt.lines()[0];
            check(!speech.isBlank()&&source.contains(speech)&&source.equals(v.c.chronicle.pages.get(0).answer),
                "wrong spoken sentence");
            // Exercise presentation changes without touching the real page, camera or save.
            try{
                var quote=v.council.getClass().getDeclaredMethod("signedMate",int.class,String.class);
                quote.setAccessible(true);
                for(String line:new String[]{source,speech}){
                    Object result=quote.invoke(null,mate,line);
                    check(result!=null&&number(result,"id")==mate&&speech.equals(read(result,"words")),"signature depended on punctuation");
                }
                check(quote.invoke(null,(mate+1)%3,source)==null&&quote.invoke(null,-1,speech)==null,"switched witness");
            }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
            trace("CAREER_WITNESS id="+id+" leaving="+leaving+" letters="+speech.length());
            if(leaving)photo("farewell-small");
            return true;
        });
    }
    private static void enrol(){
        size(true,false);
        act("open J",v->press(v.map,GLFW_KEY_J));
        act("free citizen",v->{
            check(v.c.career.realm==FREE&&v.c.here==0&&v.c.roll.urgent()==INTRO,"not a new campaign");
            v.require(v.c.roll.requirement(v.c));photo("free-small");
            v.click("待答："+entry(v.c,INTRO));
        });
        open(INTRO,"intro-small");back();
        act("military record",v->v.click("军旅名册"));
        open(SERVICE,"muster-small");
        act("read from register",v->v.click("阿粟 在队"));
        open(350,null);
        act("next comrade",v->v.click("下一位"));
        open(351,"second-small");
        act("return to register",v->v.click("返回名册"));
        open(SERVICE,null);back();
        for(int key=350;key<=352;key++){
            int id=key;
            act("comrade "+id,v->{
                String name=entry(v.c,id);
                var label=v.ink.stream().filter(i->i.text().startsWith(name+" 在队")).findFirst().orElseThrow();
                v.click(label.text());
            });
            open(id,id==350?"comrade-small":null);
            if(id==350){
                decision(id,1,null,(p,c)->c.count()==p.count()-1&&c.roll.status(0)==3);
                rosterWitness(id,true);
                back();
                act("home status",v->v.click(v.ink.stream().filter(i->i.text().startsWith(entry(v.c,350)+" 返乡"))
                    .findFirst().orElseThrow().text()));
                open(350,"home-small");
                decision(350,4,null,(p,c)->c.count()==p.count()+1&&c.roll.status(0)==0);
                rosterWitness(id,false);
            }
            back();
        }
        witness();
        act("direct oath",v->v.click("向"+Campaign.FACTIONS[0]+"报名"));
        open(OATH,"oath-small");
        size(false,false);act("oath portrait",v->photo("oath"));
        decision(OATH,1,null,(p,c)->c.career.rank==1&&c.career.realm==0&&!c.roll.falseName()&&
            c.renown==p.renown+1&&c.gold==p.gold&&c.career.story==0);
        open(OATH,"signed");back();
        act("new recruit",v->photo("recruit"));
        // Halt the first patrol immediately, then check the map-only route never resumes time.
        change("take first order",c->{
            c.command("patrol",0,0);c.command("stop",0,0);
            check(c.career.duty>=0&&c.tracking<0,"no halted patrol");
        });
        act("locate military order",v->{
            prior=v.c;v.button("继续军令");photo("patrol");v.click("定位");
        });
        act("static patrol marker",v->{
            check(tab(v.map,"MAP")&&number(v.map,"locatedParty")==prior.career.duty&&
                v.c.paused&&v.c.time==prior.time&&v.c.tracking<0&&v.c.path.isEmpty(),"locate began pursuit");
            photo("patrol-map");press(v.map,GLFW_KEY_J);
        });
    }
    private static void battles(int target){
        change("patrol victories "+target,c->{
            while(c.roll.battles<target){
                if(c.career.duty<0&&c.career.lastDuty==c.day())c.time+=240;
                int before=c.roll.battles;
                if(c.career.duty<0)c.command("patrol",0,0);
                int index=c.career.duty;check(index>=0,"no patrol "+c.message);
                var enemy=c.parties.get(index);
                // The fixtures bring the actual dispatched enemy to the village. Larger forces
                // after the sixth engagement earn the renown required to serve as an officer.
                enemy.x=c.x;enemy.y=c.y;
                if(before>=6)enemy.count=Math.max(15,enemy.count);
                c.meet(index);check(c.encounter==index,"lost patrol");
                // Ordinary patrols pay less as rank rises. From the seventh battle the
                // staged officer defends a comrade, as in the service-path regression.
                int merit=c.career.merit,covered=c.career.covered,base=RoadDuty.localCredit(c,enemy.expedition);
                check(before<3?c.career.roads.phase()==0:c.career.roads.phase()==RoadDuty.LOCAL&&
                    c.career.roads.reward()==base,"patrol credit "+before+" "+base);
                int rescue=before>=6?1:0;
                c.finishBattle(true,new int[4],3,0,null,rescue==0?null:new FieldDeeds(1,1,0,1,-1,-1));
                check(c.career.covered==covered+rescue&&c.career.merit==merit+base+1+rescue,
                    "patrol award "+before+" "+merit+" + "+base+" + 1 + "+rescue+" -> "+c.career.merit);
                check(c.roll.battles==before+1&&c.career.duty<0&&c.here==0,"unsettled patrol");
            }
        });
    }
    private static void compareRank(View v){
        Campaign c=v.c;
        if(c.career.realm<0||c.career.realm>=CROWN){v.require(c.roll.requirement(c));return;}
        int target=c.career.rank+1;
        var title=v.require("升"+Career.RANK[target]+"需").box();
        var actual=v.require("已有").box();
        check(actual.x()==title.x()&&actual.y()>=title.y()+title.h(),"rank row order");
        int prior=title.x()+title.w();
        for(var meter:ServicePath.read(c,target).marks()){
            String unit=meter.unit().strip();
            String min=meter.need()+unit;
            var goal=v.ink.stream().filter(row->row.box().y()==title.y()).filter(row->{
                String value=row.text().replace(" ","");
                return value.equals(meter.label()+min)||meter.stat()==ServicePath.Stat.SIEGES&&value.equals("攻守或远征"+min);
            }).findFirst().orElseThrow(()->new AssertionError("missing target "+meter+" "+v.ink)).box();
            check(goal.x()>=prior,"rank column order "+meter);
            prior=goal.x()+goal.w();
            check(v.ink.stream().anyMatch(row->row.box().y()==actual.y()&&
                row.text().replace(" ","").equals(meter.have()+unit)&&
                Math.abs(2*(row.box().x()-goal.x())+row.box().w()-goal.w())<=2),
                "wrong actual or misaligned column "+meter+" "+v.ink);
        }
    }
    private static void promotion(int rank,int id,int action,String image){
        battles(Career.BATTLES[rank]-1);
        act("below "+rank,v->{
            check(v.c.career.rank==rank-1&&v.c.roll.urgent()!=id,"early promotion "+rank);
            compareRank(v);
        });
        battles(Career.BATTLES[rank]);
        act("pending "+rank,v->{
            check(v.c.career.rank==rank-1&&v.c.roll.urgent()==id,"no promotion "+rank+" "+v.c.roll.requirement(v.c)+" pending="+v.c.roll.urgent());
            compareRank(v);
            if(rank==5)photo("qualified");
            v.click("待答："+entry(v.c,id));
        });
        open(id,image);
        decision(id,action,null,(p,c)->c.career.rank==rank&&c.career.merit>=Career.NEED[rank]&&
            c.renown>=Career.STANDING[rank]&&c.career.influence==p.career.influence+3&&
            c.gold==p.gold+rank*12-(rank==2?12:0));
        back();act("promoted "+rank,v->promotions++);
    }
    private static void advance(){
        battles(1);
        act("first roll call",v->{
            check(v.c.roll.urgent()==ROLL&&v.c.career.rank==1,"no roll call");
            v.click("军旅故事");
        });
        open(ROLL,"first-roll");
        decision(ROLL,2,"report",(p,c)->!c.roll.ghost()&&c.renown==p.renown+1&&c.career.merit==p.career.merit+2);
        open(ROLL,"first-reply");
        act("read the same roll as history",v->{
            check(number(v.council,"liveAnswer")==ROLL,"live answer missed");
            v.click(entry(v.c,ROLL));
        });
        open(ROLL,"written-reply");
        act("old answer",v->check(number(v.council,"liveAnswer")==-1&&number(v.council,"comrade")==-1,
            "old page is still speaking"));
        back();
        act("military journal",v->v.click("军旅年表"));
        act("check chosen answer",v->{
            var latest=v.c.chronicle.pages.get(0);
            check(latest.answerRole==Chronicle.CHOICE&&!latest.answer.isBlank(),"journal answer missing");
            v.require("选择："+latest.answer);photo("journal");v.click("军籍");
        });
        size(true,true);
        promotion(2,REAR,3,"rear-small");
        promotion(3,SHARE,1,"grain-small");
        size(false,false);
        promotion(4,ORDERS,1,"orders");
        promotion(5,CHEERS,1,"cheers");
        act("general",v->{check(v.c.roll.sieges>=3,"no expeditions");photo("general");});
    }
    private static void land(){
        change("one silver short",c->{
            c.gold=6*WarCouncil.S-1;
            check(c.audience.bonds[c.war.nations[0].ruler].trust<12,"free grant");
        });
        size(true,false);
        act("request grant",v->v.click("请求授封"));
        open(GRANT,"grant-small");
        decision(GRANT,1,"fee-small",null);
        change("fund grant and retain four weeks of stores",c->c.gold=16*WarCouncil.S);
        size(false,false);open(GRANT,"grant");
        decision(GRANT,1,"waiver",(p,c)->c.career.rank==6&&c.career.grant>=0&&
            c.sites.get(c.career.grant).lord==HOLDER&&c.compact.decrees.taxFree(c,c.career.grant)&&
            c.gold==p.gold-6*WarCouncil.S);
        open(GRANT,"fief");back();
        act("raise a banner",v->v.click("举义"));
        open(BANNER,"banner");
        decision(BANNER,2,null,(p,c)->c.career.realm==CROWN&&c.career.rank==6&&
            c.sites.get(c.career.grant).faction==CROWN&&c.domain.hostile(CROWN,0));
        back();
        act("founding before conquest",v->v.click("建国"));
        open(FOUND,"missing-town");decision(FOUND,1,null,null);back();
        change("take a walled seat",c->{
            // An independent captain now needs five fit soldiers even after receiving a fief.
            if(c.count()<5){
                travel(c,c.career.grant);
                c.command("hire",5-c.count(),0);
            }
            check(c.count()>=5&&c.renown>=10,"mustering rebels "+c.count()+" / "+c.renown+" "+c.message);
            travel(c,1);
            c.command("invest",0,0);c.command("storm",0,0);
            check(c.encounter>=0&&c.parties.get(c.encounter).kind==GATE,"gate assault unavailable "+c.message);
            c.finishBattle(true,new int[4],3,0);
            var seat=c.sites.get(1);
            seat.stock[0]=Math.max(seat.stock[0],28*c.dailyFood());
            check(seat.lord==HOLDER&&seat.faction==CROWN&&c.compact.decrees.canFound(c),"missing seat or provisions");
        });
        act("vassal with town",v->{photo("rebels");v.click("建国");});
        open(FOUND,"founding");
        decision(FOUND,1,"founding-seal",(p,c)->c.career.rank==7&&c.career.realm==CROWN&&
            c.roll.urgent()==CROWNED&&c.compact.decrees.seat(c)==1);
        back();
        act("coronation",v->v.click("军旅故事"));
        open(CROWNED,"crown");
        decision(CROWNED,3,null,(p,c)->c.war.nations[CROWN].authority==p.war.nations[CROWN].authority-5&&
            c.compact.care==p.compact.care+1);
        open(CROWNED,"crown-reply");back();
        change("kingdom save",c->check(c.career.rank==7&&c.domain.held(c)>=2&&c.roll.valid(c),"lost crown"));
        act("royal status",v->{v.button("接见使团");photo("ruler");});
    }
    private static void oldRecord(){
        // Reconstruct the old format of this same king's service file, including one undelivered
        // canonical coronation letter. No pending new-game event is fabricated.
        change("old register",c->{
            c.roll=new MusterRoll();c.storyVersion=0;c.career.story=9;c.roll.migrate(c);
            check(c.roll.urgent()==RECORD,"no route to migration");
        });
        size(true,true);
        act("old letter and migration",v->{v.button("继续：补册");v.click("旧信待答");});
        act("answer previous courier",v->{
            prior=v.c;String[] mail=v.c.career.letter(v.c);
            v.require("《"+mail[0]+"》");photo("legacy-small");v.click(mail[2]);
        });
        waitFor("after old letter",v->{
            if(prior==v.c)return false;
            check(v.c.career.story==0&&v.c.career.annals==prior.career.annals+1&&v.c.roll.urgent()==RECORD,"legacy reply lost");
            v.button("军旅名册");v.click("继续：补册");return true;
        });
        open(RECORD,"record-small");
        for(int i=0;i<4;i++){
            int step=i;
            decision(RECORD,i==2?2:1,null,(p,c)->c.gold==p.gold&&c.renown==p.renown&&c.count()==p.count()&&
                c.career.rank==7&&(c.roll.urgent()==RECORD)==(step<3));
            act("migration "+step,v->legacy++);
            if(i==1){
                back();change("unfinished register",c->check(c.roll.urgent()==RECORD,"unfinished supplement lost"));
                act("resume migration",v->v.click("军旅故事"));
                open(RECORD,"resume-small");
            }
        }
        back();
        act("record complete",v->{
            check(v.find("继续：补册")==null&&v.find("旧信待答")==null&&legacy==4&&promotions==4&&locks==2,"incomplete route");
            press(v.map,GLFW_KEY_J);
        });
        act("back on map",v->check(tab(v.map,"MAP"),"stuck in J"));
    }
    private static void comrades(){
        // The migrated roll still has the three original levies. Keep the same page open
        // through a promotion, an equipment contract and a casualty resolution.
        act("enter P",v->press(v.map,GLFW_KEY_P));
        act("directory",v->v.click("名录"));
        act("register from P",v->{
            v.require(v.find("旅伴  1/1")!=null?"旅伴  1/1":"旅伴 1/1");v.require("同车 "+v.c.tales.seats()+"/4");
            for(int id=0;id<Roadfolk.ALL.length;id++){
                var label=v.require(Stories.name(id)).box();
                var place=v.c.tales.travelling(id)?"在队中":v.c.sites.get(v.c.tales.where(id)).name;
                check(v.buttons.stream().filter(b->b.contains(label)).anyMatch(b->v.ink.stream().anyMatch(i->
                    i.text().equals(place)&&b.contains(i.box())&&i.box().y()>label.y())),"traveller or address off card "+id);
            }
            photo("people-small");v.click("同袍");
        });
        open(SERVICE,"register-small");
        act("select first levy",v->v.click("阿粟 在队"));
        size(false,false);
        open(350,"comrade-before");
        change("promote named levy",c->{
            int soldier=c.roster.people(c).stream().filter(m->m.member==0).findFirst().orElseThrow().id;
            c.command("promote",soldier,1);
            check(ComradeLook.role(c,0)==1&&!ComradeLook.equipped(c,0),"promotion failed");
        });
        open(350,"comrade-after");
        change("issue infantry armour",c->{
            c.command("issue",1,1);
            check(ComradeLook.equipped(c,0),"armour contract failed");
        });
        open(350,"comrade-armour");
        change("named casualties",c->{
            // The first operation of this seed's migrated roll captures the infantryman,
            // kills one levy and sends the other to the infirmary. No status bits are set here.
            c.roll.operationLoss(c,false,new int[]{2,1,0,0},7);
            check(c.roll.status(0)==2&&c.roll.status(1)==4&&c.roll.status(2)==1&&c.roll.valid(c),
                "unexpected losses "+Arrays.toString(c.roll.cohort.status));
        });
        open(350,"captured");
        size(true,false);
        act("register with losses",v->v.click("返回名册"));
        open(SERVICE,"casualties-small");
        act("read injury",v->{v.button("阿粟 被俘");v.button("石满 阵亡");v.click("小杵 重伤");});
        open(352,"wounded-small");
        act("return to captive",v->v.click("下一位"));
        open(350,"captive-small");
        decision(350,3,null,(p,c)->p.gold-c.gold==60&&ComradeLook.present(c,0)&&ComradeLook.equipped(c,0));
        // A named rescue is a spoken, signed receipt, followed by
        // the regular army card. Check both instead of skipping one.
        StringBuilder spoken=new StringBuilder();
        waitFor("read return receipt",v->{
            check(screen(v,350,"CLOSED"),"missing spoken rescue receipt");
            var signed=(Council.Sheet)read(v.council,"receipt");
            var answer=MusterRoll.answer(prior,v.c,350,3);
            check(answer!=null&&signed!=null&&answer.title().equals(signed.title())&&
                answer.subtitle().equals(signed.subtitle())&&Arrays.equals(answer.lines(),signed.lines()),"receipt does not match the rescue");
            v.require(answer.title());
            var actor=(Soldier)read("ConversationActor","current");
            check(actor!=null&&actor.comrade()==0&&actor.unitClass()==1&&actor.equipped()&&
                actor.visage()==ComradeLook.visage(v.c.seed,0)&&actor.getId()<0,"missing rescued infantryman");
            for(var ink:v.ink)spoken.append(ink.text());
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            String line=answer.lines()[0];
            String voice=(String)read("ConversationPortrait","sentence");
            check(!voice.isBlank()&&line.equals(ComradeLook.name(0)+"：“"+voice+"”")&&spoken.indexOf(line)>=0,
                "wrong or cut return line "+line+" / "+voice);
            check(spoken.indexOf(answer.subtitle())>=0&&answer.subtitle().contains("赎金 60 银"),"missing ransom receipt");
            photo("rescue-reply-small");v.click("返回目录");return true;
        });
        waitFor("find rescued soldier",v->{
            check("LIST".equals(read(v.council,"view").toString()),"not back in the military register");
            String name=entry(v.c,350);
            if(v.find(name)!=null){v.click(name);return true;}
            check(number(v.council,"indexPage")+1<number(v.council,"indexPages"),"no rescued soldier");
            v.click(">");return false;
        });
        open(350,"rescued-small");
        act("read memorial",v->v.click("下一位"));
        open(351,"fallen-small");
        size(false,false);open(351,"fallen");
        decision(351,6,null,(p,c)->c.roll.cohort.keepsake[1]==2&&c.roll.status(1)==4);
        open(351,null);
        act("check survivor",v->v.click("上一位"));
        open(350,"rescued");
        back();
        act("finish on map",v->{
            check(absent>=6&&portraits>=12,"incomplete portrait route");
            press(v.map,GLFW_KEY_J);
        });
        act("campaign paused",v->check(tab(v.map,"MAP")&&v.c.paused,"did not restore map"));
    }
    private static void plan(){
        reads=signatures=promotions=locks=legacy=portraits=absent=0;prior=null;
        enrol();advance();land();oldRecord();comrades();
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"career",SurveyCareer::plan,()->"items="+reads+" signatures="+signatures+
            " promotions="+promotions+" locked="+locks+" supplements="+legacy+" portraits="+portraits+" absent="+absent);
    }
}
