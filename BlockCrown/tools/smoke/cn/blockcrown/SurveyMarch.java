package cn.blockcrown;

import cn.blockcrown.sim.*;
import cn.blockcrown.sim.MarchStage.Scene;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Arrays;
import java.util.function.Consumer;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.MarchStage.Scene.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_J;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_K;

/** Exercise the J, K and U links on a disposable local save. Every vote,
 * gate offer and signature is selected and confirmed in the real book. */
final class SurveyMarch {
    private static final int TENT=211,AFTER=212,GATES=Relations.GATES;
    private static int ranks,orders,reads,signatures,locks,links,leaves,portraits;
    private static int fonts,aligned,gateHeads;
    private static final java.util.Set<String> outcomes=new java.util.HashSet<>();
    private static volatile int restores;
    private static volatile String failure;
    private static CompoundTag initial;
    private static Campaign previous;
    private static String ledger;

    private static String stamp(Campaign c){
        int side=c.career.realm;
        return c.time+"/"+c.here+"/"+c.gold+"/"+c.morale+"/"+c.renown+"/"+c.count()+"/"+c.company.prisoners+
            "/"+c.battles+"/"+c.domain.siege+"/"+c.cargo[0]+"/"+c.sites.get(1).guards()+"/"+c.sites.get(1).recruits+
            "/"+Net.JSON.toJson(c.career)+"/"+Net.JSON.toJson(c.roll)+"/"+Net.JSON.toJson(c.audience)+
            "/"+(side<0?"":Net.JSON.toJson(c.war.nations[side]))+"/"+Net.JSON.toJson(c.compact.decrees.orders)+
            "/"+Net.JSON.toJson(Council.page(c,TENT))+"/"+Net.JSON.toJson(Council.page(c,AFTER))+
            "/"+Net.JSON.toJson(Council.page(c,GATES));
    }
    private static void server(ServerPlayer p,boolean restart,Consumer<Campaign> setup){
        try{
            var server=p.getServer();
            check(server!=null&&"march".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not the survey world");
            var prior=CampaignData.get(p);
            check(prior!=null&&prior.state.seed==143748L&&prior.state.paused&&prior.state.encounter<0&&
                !prior.state.mission.active(),"unsafe operation");
            if(initial==null){
                check(restart&&prior.state.time==60&&prior.state.career.realm<0,"not a new campaign");
                initial=prior.save(new CompoundTag()).copy();
            }
            var data=CampaignData.load(restart?initial.copy():prior.save(new CompoundTag()));
            Campaign c=data.state;
            setup.accept(c);
            check(c.paused&&c.encounter<0&&!c.mission.active(),"unsettled battle");
            var copy=CampaignData.load(data.save(new CompoundTag()));
            check(stamp(c).equals(stamp(copy.state)),"NBT lost a vote or dispatch");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),copy);
            check(CampaignData.get(p)==copy,"could not load council");
            restores++;copy.setDirty();Net.sendView(p,copy.state,0);
        }catch(AssertionError|RuntimeException ex){failure=ex.toString();}
    }
    private static void stage(String label,boolean restart,Consumer<Campaign> prepare){
        act(label,v->{previous=v.c;SurveyTowns.drive(v.mc,p->server(p,restart,prepare));});
        waitFor("snapshot "+label,v->{
            check(failure==null,failure);
            if(v.c==previous)return false;
            ledger=stamp(v.c);return true;
        });
    }
    private static void unchanged(View v){check(ledger.equals(stamp(v.c)),"reading debited a resource or made a commitment");}
    private static String mode(View v){return read(v.council,"view").toString();}
    private static Council.Sheet document(View v,int id){
        check(tab(v.map,"REALM")&&number(v.court,"landPage")==3&&number(v.council,"section")==1&&
            Integer.valueOf(id).equals(read(v.council,"selected")),"wrong council dispatch "+id);
        var s=Council.page(v.c,id);check(s!=null,"no entry "+id);return s;
    }
    private static void service(int id,String image){
        act("J "+id,v->{unchanged(v);press(v.map,GLFW_KEY_J);});
        act("dispatch "+id,v->{
            unchanged(v);
            check(tab(v.map,"SERVICE")&&number(v.court,"rolePage")==0,"wrong service record");
            var active=ServicePath.dispatches(v.c);
            for(var post:active){
                check(Council.entries(v.c,1).contains(post),"wrong dispatch "+post);
                v.button(ServicePath.shortTitle(post));
            }
            if(active.size()==2){
                check(v.c.roll.rollPending()&&v.c.company.prisoners>0,"missing simultaneous service tasks");
                v.button("伤兵俘虏");
                var roll=Council.entries(v.c,2).stream().filter(e->e.id()==MusterRoll.ROLL).findFirst().orElseThrow();
                v.button("待答："+roll.title());
            }
            if(image!=null)photo(image);
            v.click(id==TENT?"军议":"战后");links++;
        });
    }
    private static void close(){
        act("to map",v->{unchanged(v);v.click("×");});
        act("check map",v->check(tab(v.map,"MAP"),"stale page"));
    }
    private static String trim(String text){return text.replaceAll("[\\s　]+","");}
    private static int textLeft(View v){
        return (boolean)read(v.council,"narrow")?number(v.council,"x"):number(v.council,"split")+8;
    }
    private static void turn(View v){v.click(v.find("下页")!=null?"下页":">");leaves++;}
    private static void replyBoundaries(View v,Council.Sheet s){
        try{
            var test=v.council.getClass().getDeclaredMethod("repeated",String.class,Council.Sheet.class);
            test.setAccessible(true);
            String row=s.lines()[0];
            for(String separator:new String[]{"\n"," · "})
                check((boolean)test.invoke(null,s.title()+separator+row,s),"duplicate answer "+separator);
            check(!(boolean)test.invoke(null,s.title()+row,s),"unrelated suffix swallowed");
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void readAll(int id,String image){
        var lines=new StringBuilder();
        waitFor("read "+id+" "+image,v->{
            unchanged(v);var s=document(v,id);
            check(mode(v).equals("LETTER"),"not an open letter "+mode(v));
            v.require(s.title());
            int rank=v.c.career.rank,leaf=number(v.council,"leaf"),count=number(v.council,"leaves");
            if(id!=GATES){
                check(s.subtitle().startsWith(Career.RANK[rank]+"    "),"wrong rank");
                if(id==TENT)ranks|=1<<rank;
                check(rank>=3||s.speaker()<0,"monarch seen outside the tent");
            }
            int x=textLeft(v),w=number(v.council,"right")-x;
            if(s.speaker()>=0){
                int cw=(boolean)read(v.council,"tight")?Math.min(79,w*3/10):Math.min(108,Math.max(98,w*34/100));
                x+=cw+9;
                var actor=(Soldier)read("ConversationActor","current");
                int who=s.speaker();
                check(actor!=null&&actor.face()==who&&actor.side()==Dominion.lord(v.c,who-8).faction&&
                    actor.getId()<0&&actor.level()==v.mc.level&&v.mc.level.getEntity(actor.getId())==null,"wrong person "+who);
                v.require(Stories.name(who));portraits++;
            }
            if(image!=null&&(leaf==0||leaf==count-1))photo(leaf==0?image:image+"-end");
            if(reads==0&&leaf==0)replyBoundaries(v,s);
            boolean score=false;
            for(var row:v.ink)if(row.box().x()==x+1){
                String painted=row.text();
                lines.append(painted);
                boolean value=id==GATES&&painted.startsWith("当前劝降值");
                if(value||s.subtitle().contains("    ")&&trim(painted).equals(trim(s.subtitle()))){
                    int inset=number(v.council,"right")-x-3-row.box().w();
                    check(inset>=0&&inset<9&&painted.contains("    "),"ragged field "+image+" dx="+inset+" "+painted);
                    aligned++;fonts|=serif()?2:1;
                }
                if(value)score=true;
            }
            if(id==GATES&&leaf==0){
                check(score&&trim(lines.toString()).contains("劝降值须达50点"),"threshold not on first leaf "+image);
                gateHeads++;
            }
            if(leaf+1<count){turn(v);return false;}
            String full=trim(s.subtitle()+String.join("",s.lines()));
            check(trim(lines.toString()).contains(full),"clipped posting "+image+" expected "+full+" saw "+lines);
            if(id==AFTER){
                orders++;
                String prefix=v.c.sites.get(s.place()).name+"    ";
                if(s.lines()[0].startsWith(prefix))outcomes.add(s.lines()[0].substring(prefix.length()));
            }
            Survey.trace("MARCH_READ id="+id+" rank="+rank+" scene="+image+" speaker="+s.speaker()+
                " pages="+count+" letters="+full.length()+" size="+v.map.width+"x"+v.map.height+
                " serif="+serif()+" title="+s.title()+" line="+s.lines()[0]);
            reads++;return true;
        });
    }
    private static Stories.Option option(Council.Sheet s,int act){
        return Arrays.stream(s.options()).filter(o->(o.packet()&31)==act).findFirst().orElseThrow();
    }
    private static void options(int id,String image){
        act("participate "+id,v->{
            unchanged(v);var s=document(v,id);
            long open=Arrays.stream(s.options()).filter(Stories.Option::available).count();
            v.click(open==0?"查看条件":"可选 "+open+" 项");
        });
        if(image!=null)act("read choices",v->photo(image));
    }
    private static void review(int id,int action,boolean available,String image){
        waitFor("choose "+id+"/"+action,v->{
            unchanged(v);var choice=option(document(v,id),action);
            check(mode(v).equals("ACTIONS")&&choice.available()==available,"wrong permissions "+choice);
            if(v.find(choice.label())==null&&number(v.council,"choicePage")+1<number(v.council,"choicePages")){
                turn(v);return false;
            }
            v.option(choice.label()).hit(v.map);return true;
        });
        var reviewText=new StringBuilder();
        waitFor("check terms "+id+"/"+action,v->{
            unchanged(v);
            var o=option(document(v,id),action);
            check(mode(v).equals("CHECK")&&o.equals(read(v.council,"review")),"wrong terms");
            for(var r:v.ink)if(r.box().x()==textLeft(v)+1)reviewText.append(r.text());
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                check(v.find("确认执行")==null,"signed unread terms");turn(v);return false;
            }
            check(trim(reviewText.toString()).contains(trim(o.label()+o.hint()+o.blocked())),"hidden terms "+o+" in "+reviewText);
            if(image!=null)photo(image);
            if(!available){
                check(v.find("确认执行")==null&&!o.blocked().isEmpty(),"could sign blocked offer");
                v.require("条件未足");v.click("返回选项");locks++;
            }else v.button("确认执行");
            return true;
        });
    }
    private static void outcome(Campaign c,int id,int action){
        int side=c.career.realm;
        var now=c.war.nations[side];var was=previous.war.nations[side];
        if(id==GATES){
            MarchStage.settled(c);
            check(c.career.merit==previous.career.merit+4&&c.battles==previous.battles&&
                c.sites.get(8).wall==previous.sites.get(8).wall&&c.company.prisoners==previous.company.prisoners,
                "unexpected battle or spoil");
            return;
        }
        var sheet=Council.page(c,id);
        check(sheet!=null&&Arrays.stream(sheet.options()).noneMatch(o->(o.packet()&31)==action),"answer still available");
        int rank=c.career.rank;
        if(id==AFTER){
            check(sheet.options().length==0&&c.renown==previous.renown+(action==3?1:0)&&
                c.morale==previous.morale+(action==1?5:0),"wrong signature on notice");
            if(rank==5)check(Council.page(c,TENT)!=null&&Council.page(c,TENT).options().length>0,"lost concurrent order");
            return;
        }
        int shift=rank==4&&action==2||rank>=5&&action==3?3:0;
        check(number(now,"muster")==number(was,"muster")+shift&&number(now,"decreeUntil")==number(was,"decreeUntil")+shift&&
            c.cargo[0]==previous.cargo[0]-(rank==1&&action==2?6:0)&&
            now.morale==was.morale+(rank==1&&action==2?2:rank==5&&(action==2||action==5)?5:0)&&
            c.gold==previous.gold-(action==5?120:0)&&now.treasury==was.treasury+(action==5?120:0)&&
            c.career.merit==previous.career.merit,"changed terms "+rank+"/"+action);
        if(rank==5){
            int moves=action==4?3:action==2?-3:0;
            check(Dominion.lord(c,number(now,"general")).count==Dominion.lord(previous,number(was,"general")).count+moves&&
                c.sites.get(1).guards()==previous.sites.get(1).guards()+(action==2?3:0)&&
                c.sites.get(1).recruits==previous.sites.get(1).recruits-(action==4?3:0),"men lost in transfer");
        }
    }
    private static void sign(int id,int action,String image){
        review(id,action,true,image);
        act("seal "+id+"/"+action,v->{
            unchanged(v);previous=v.c;
            var yes=v.button("确认执行");yes.hit(v.map);yes.hit(v.map);
        });
        waitFor("receipt "+id+"/"+action,v->{
            if(v.c==previous)return false;
            check(v.find("确认执行")==null,"seal still live");
            outcome(v.c,id,action);
            if(id!=GATES)check(mode(v).equals("LETTER")&&number(v.council,"leaf")==0,"stale reply");
            signatures++;ledger=stamp(v.c);
            var c=v.c;
            Survey.trace("MARCH_SIGN id="+id+" action="+action+" rank="+c.career.rank+" date="+number(c.war.nations[c.career.realm],"muster")+
                " bread="+c.cargo[0]+" silver="+c.gold+" fame="+c.renown+" merit="+c.career.merit+" battles="+c.battles);
            return true;
        });
    }
    private static void begin(Scene scene,String image,boolean small,boolean book){
        stage("summon "+scene,true,c->MarchStage.begin(c,scene));
        size(small,book);
        service(TENT,null);
        readAll(TENT,image);
    }
    private static void earlyRanks(){
        begin(BREAD,"1-recruit-small",true,false);
        options(TENT,"bread-small");
        review(TENT,2,true,null);
        act("no early donation",v->{unchanged(v);v.click("返回选项");});
        sign(TENT,2,null);
        stage("reload receipt",false,c->check(c.cargo[0]==0,"supplies charged twice"));
        readAll(TENT,"bread-paid-small");close();
        begin(CAMP,"2-veteran",false,false);
        options(TENT,null);sign(TENT,3,null);close();
        stage("the army returns",false,c->MarchStage.orders(c,CAMP));
        service(AFTER,null);readAll(AFTER,"elsewhere");close();
        dispatch(OPENED,3,"open-gate",false);
        dispatch(RETURN,3,"recall",true);
    }
    private static void scouts(Scene scene,String report){
        boolean narrow=scene==TOMORROW;
        begin(scene,scene==SCOUT?"3-scout":null,narrow,narrow);
        options(TENT,null);sign(TENT,1,null);
        act("map pin",v->{
            unchanged(v);v.button("前往");v.click("定位");
        });
        act("location only",v->{
            unchanged(v);check(tab(v.map,"MAP")&&v.c.tracking<0&&v.c.path.isEmpty(),"pin started travel");
        });
        stage("sight defences "+scene,false,c->MarchStage.scout(c,scene));
        service(TENT,null);readAll(TENT,report);close();
    }
    private static void dispatch(Scene scene,int choice,String record,boolean small){
        begin(scene,scene==KING?"4-king":scene==SUCCESSION?"two-officers":null,small,scene==MISSING);
        options(TENT,null);sign(TENT,choice,null);close();
        stage("orders "+scene,false,c->MarchStage.orders(c,scene));
        service(AFTER,null);readAll(AFTER,record);close();
    }
    private static void governors(){
        dispatch(KING,1,"lost-wheel",false);
        dispatch(WHEEL,2,"safe-wheel",false);
        dispatch(SUCCESSION,1,"new-crown",false);
        dispatch(MISSING,1,"missing-small",true);
        begin(PASS,"gatekeeper",false,false);options(TENT,null);sign(TENT,1,null);close();
        begin(ROUT,null,true,false);
        options(TENT,null);sign(TENT,3,null);close();
        stage("repulsed",false,c->MarchStage.siege(c,true));
        service(AFTER,null);readAll(AFTER,"retreat-small");close();
    }
    private static void reserves(){
        begin(RESERVES,"5-reserves",false,false);
        size(true,true);options(TENT,"five-choices-small");
        sign(TENT,4,"volunteers-small");
        options(TENT,null);sign(TENT,2,null);
        options(TENT,null);sign(TENT,5,"advance-small");
        size(false,false);readAll(TENT,"provisions");close();
        stage("victory and next dispatch",false,c->MarchStage.siege(c,true));
        size(true,false);
        service(AFTER,"full-ledger-small");readAll(AFTER,"notice-small");
        options(AFTER,null);sign(AFTER,3,"signature-small");
        stage("reopen after honours",false,c->check(ServicePath.dispatches(c).size()==2,"lost dispatches"));
        size(false,false);readAll(AFTER,"notice");close();
        service(TENT,null);readAll(TENT,"second-march");close();
    }
    private static void surrender(Scene scene){
        boolean king=scene==CROWNED;
        begin(scene,king?"7-royal":"6-vassal",king,false);
        options(TENT,null);
        review(TENT,2,false,king?"authority-small":"full-watch");
        sign(TENT,king?1:3,null);close();
        stage("outside fortress",false,c->MarchStage.siege(c,false));
        act("K",v->press(v.map,GLFW_KEY_K));
        act("gate",v->{
            unchanged(v);v.button("发起强攻");v.require("可劝降，劝降值与条件合计须达 50 点");
            v.click("劝降");
        });
        readAll(GATES,king?"gate-small":"gate");
        options(GATES,null);sign(GATES,king?1:2,king?null:"promise");
        stage("reopen after capitulation",false,MarchStage::settled);
        service(AFTER,null);
        if(king)size(false,false);
        readAll(AFTER,king?"royal-account":"capitulation");
        if(!king){
            options(AFTER,"after-terms");sign(AFTER,1,null);
            readAll(AFTER,"honours");
        }
        close();
    }
    private static void plan(){
        initial=null;failure=null;previous=null;outcomes.clear();
        ranks=orders=reads=signatures=locks=links=leaves=portraits=restores=fonts=aligned=gateHeads=0;
        earlyRanks();
        scouts(SCOUT,"early");scouts(BARRIER,"delayed");scouts(TOMORROW,"next-day-small");
        governors();reserves();surrender(TERMS);surrender(CROWNED);
        stage("restore fresh campaign",true,c->{});
        act("complete",v->{
            check(v.c.time==60&&v.c.career.realm<0&&ServicePath.dispatches(v.c).isEmpty()&&
                ranks==254&&orders>=11&&locks==2&&leaves>0&&portraits>0&&signatures==22,"incomplete hearings");
            check(fonts==3&&gateHeads==2&&aligned>=3,"unverified issue headers");
            check(outcomes.equals(java.util.Set.of("攻下（参战）","攻下（劝降）","攻下（围开）","攻下",
                "未攻下（参战）","未攻下","撤回")),"missing account "+outcomes);
            initial=null;
        });
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"march",SurveyMarch::plan,()->"ranks="+Integer.bitCount(ranks)+" hearings="+links+
            " after="+orders+" outcomes="+outcomes.size()+" read="+reads+" signs="+signatures+" locked="+locks+" portraits="+portraits+
            " turns="+leaves+" reloads="+restores+" aligned="+aligned+" fonts="+fonts+" gateHeads="+gateHeads);
    }
}
