package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;

import java.util.Arrays;
import java.util.function.BiPredicate;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;
import static org.lwjgl.glfw.GLFW.*;

/** Input and authority checks in a disposable single-player campaign. Fixtures provide the
 * three commissions and a captured officer. The campaign itself executes the orders. */
final class SurveyWrits {
    private static final int HOME=0,ENEMY=2,OFFICER=1,REPORT=200,MOTION=209,ARMY=210;
    private static final int DRAFT=Relations.DRAFT+ENEMY,SEND=1,PAY=2,TRADE=4;
    private static Campaign prior;
    private static int receipts,locks,inspections,track,location,marshalTarget;
    private static boolean page(View v,int id,String mode){
        return tab(v.map,"REALM")&&number(v.court,"landPage")==3&&number(v.council,"section")==1&&
            Integer.valueOf(id).equals(read(v.council,"selected"))&&mode.equals(read(v.council,"view").toString());
    }
    private static Council.Sheet sheet(Campaign c,int id){
        var out=Council.page(c,id);
        check(out!=null,"missing policy sheet "+id);
        return out;
    }
    private static Stories.Option option(Campaign c,int id,int code){
        return Arrays.stream(sheet(c,id).options()).filter(o->(o.packet()&31)==code)
            .findFirst().orElseThrow(()->new AssertionError("missing option "+id+"/"+code));
    }
    private static boolean listed(Campaign c,int id){
        return Council.entries(c,1).stream().anyMatch(e->e.id()==id);
    }
    private static void rights(View v,boolean proposes,boolean commands){
        check(listed(v.c,MOTION)==proposes&&(Council.page(v.c,MOTION)!=null)==proposes,"wrong proposal rights");
        check(listed(v.c,ARMY)==commands&&(Council.page(v.c,ARMY)!=null)==commands,"wrong command rights");
        check(v.c.paused&&v.c.encounter<0,"campaign not at rest");
        trace("WRITS_RIGHTS rank="+v.c.career.position()+" motion="+proposes+" command="+commands);
    }
    private static void readPage(int id,String image){
        act("read "+id,v->{
            check(page(v,id,"LETTER"),"wrong national file "+id);
            var data=sheet(v.c,id);
            v.require(data.title());
            if(image!=null)photo(image);
            inspections++;
            trace("WRITS_READ id="+id+" title="+data.title()+" subtitle="+data.subtitle()+
                " options="+data.options().length+" size="+v.map.width+"x"+v.map.height);
        });
    }
    static void policy(int id,String image){
        act("open U "+id,v->press(v.map,GLFW_KEY_U));
        act("policy tab "+id,v->v.click(Council.TABS[Council.POLICY]));
        waitFor("seek "+id,v->{
            if(page(v,id,"LETTER"))return true;
            var item=Council.entries(v.c,1).stream().filter(e->e.id()==id).findFirst().orElseThrow();
            if((boolean)read(v.council,"narrow")&&v.find("目录")!=null){v.click("目录");return false;}
            if(v.find(item.title())!=null){v.click(item.title());return true;}
            check(number(v.council,"indexPage")+1<number(v.council,"indexPages"),"unreachable "+item.title());
            v.click(">");return false;
        });
        readPage(id,image);
    }
    private static void powers(){
        act("K overview",v->{
            if(tab(v.map,"REALM")&&number(v.court,"landPage")==3)v.click("领地");
            else if(!tab(v.map,"REALM"))press(v.map,GLFW_KEY_K);
        });
        act("K wars",v->v.click("诸国战况"));
    }
    private static void nationalReport(int side,String image){
        act("K to national report "+side,v->v.click(v.c.country(side)+"辖 "+v.c.domain.lands(v.c,side)+" 处"));
        readPage(REPORT+side,image);
    }
    private static void review(int id,int code,boolean ready,String image){
        act("open options "+id+"/"+code,v->{
            check(page(v,id,"LETTER"),"not reading expected sheet "+id);
            var options=sheet(v.c,id).options();
            long can=Arrays.stream(options).filter(Stories.Option::available).count();
            v.click(can==0?"查看条件":"可选 "+can+" 项");
        });
        waitFor("find action "+id+"/"+code,v->{
            check(page(v,id,"ACTIONS"),"no actions");
            var choice=option(v.c,id,code);
            check(choice.available()==ready,"unexpected availability "+choice);
            if(v.find(choice.label())==null&&number(v.council,"choicePage")+1<number(v.council,"choicePages")){
                v.click("下页");return false;
            }
            v.option(choice.label()).hit(v.map);
            return true;
        });
        waitFor("read seal "+id+"/"+code,v->{
            check(page(v,id,"CHECK"),"missing review");
            var offer=option(v.c,id,code);
            check(offer.equals(read(v.council,"review")),"wrong reviewed option");
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                check(v.find("确认执行")==null,"early seal");v.click("下页");return false;
            }
            if(ready)v.button("确认执行");
            else{
                check(v.find("确认执行")==null&&!offer.blocked().isBlank(),"blocked action executable");
                v.require(offer.blocked());locks++;
            }
            if(image!=null)photo(image);
            return true;
        });
    }
    private static void dismiss(){
        act("cancel",v->v.click("返回选项"));
        act("return to sheet",v->v.click("返回详情"));
    }
    private static void sign(int id,int code,String image,BiPredicate<Campaign,Campaign> result){
        review(id,code,true,image);
        act("sign "+id+"/"+code,v->{
            prior=v.c;
            var seal=v.button("确认执行");
            seal.hit(v.map);seal.hit(v.map);
        });
        waitFor("receipt "+id+"/"+code,v->{
            if(v.c==prior)return false;
            check(page(v,id,"LETTER")&&result.test(prior,v.c),"bad receipt "+id+"/"+code+" "+v.c.message);
            check(v.find("确认执行")==null,"repeatable receipt");
            receipts++;
            trace("WRITS_SIGN id="+id+" choice="+code+" influence="+v.c.career.influence+" gold="+v.c.gold+
                " response="+v.c.message);
            return true;
        });
    }
    private static void recruit(){
        size(true,false);
        change("recruit of the Red Ridge",c->{
            c.command("oath",0,0);
            c.command("council",MusterRoll.OATH,option(c,MusterRoll.OATH,1).packet());
            check(c.career.rank==1&&c.career.realm==HOME&&c.career.patron==OFFICER,"unexpected oath");
        });
        powers();
        act("no orders as recruit",v->{
            rights(v,false,false);
            check(v.find("调兵")==null&&v.find("宣战")==null&&v.find("派使者")==null&&Council.page(v.c,DRAFT)==null&&
                v.ink.stream().noneMatch(row->row.text().startsWith("攻")),"military orders offered to recruit");
            v.require("敌国");photo("soldier-small");
        });
        nationalReport(HOME,"report-small");
        review(REPORT,3,false,"bond-locked");dismiss();
        sign(REPORT,1,"pay",(a,b)->a.gold-b.gold==S&&b.war.nations[HOME].morale==a.war.nations[HOME].morale+10);
        size(false,false);readPage(REPORT,"paid");
    }
    private static void officer(){
        act("enter P",v->press(v.map,GLFW_KEY_P));
        act("choose lord",v->v.click("领主"));
        act("inspect neighbour",v->press(v.map,GLFW_KEY_LEFT));
        act("return to commander",v->{
            check(number(v.people,"id")==0,"left turn failed");
            press(v.map,GLFW_KEY_RIGHT);
        });
        act("track commissioned officer",v->{
            check(number(v.people,"id")==OFFICER,"wrong lord");
            track=v.c.parties.indexOf(lord(v.c,OFFICER));
            check(track>=0&&v.c.tracking<0,"invalid tracking fixture");
            photo("officer");
            v.click("追踪军团");
            // The map sends these inputs in order. The second input pauses the march,
            // preserving its party id and route while we inspect the server's reply.
            press(v.map,GLFW_KEY_SPACE);
        });
        waitFor("receive route",v->{
            if(v.c.tracking!=track)return false;
            check(tab(v.map,"MAP")&&v.c.paused&&!v.c.path.isEmpty(),"lost pursuit route");
            trace("WRITS_ROUTE actor="+LORDS[OFFICER]+" id="+track+" path="+v.c.path.size());
            photo("route");return true;
        });
        change("commander taken prisoner",c->{
            c.command("stop",0,0);c.compact.detain(c,OFFICER,ENEMY,7);
            check(c.compact.absent(c,OFFICER)&&lord(c,OFFICER).count==0,"not removed from the field");
        });
        size(true,true);
        act("P absentee",v->press(v.map,GLFW_KEY_P));
        act("read officer",v->v.click("领主"));
        act("no tracking a captive",v->{
            check(number(v.people,"id")==OFFICER&&v.find("追踪军团")==null&&v.find("实地察看")==null,
                "captured party still offered");
            v.require("被俘");photo("captive-small");v.click("人物线");
        });
        act("use story address",v->{
            location=v.c.stories.page(v.c,Stories.key(true,OFFICER)).place();
            check(location>=0&&v.find("追踪")==null,"legal story location lost");
            v.click("定位");
        });
        act("map pin",v->{
            check(tab(v.map,"MAP")&&number(v.map,"located")==location&&v.c.tracking<0,"location followed the prisoner");
            press(v.map,GLFW_KEY_J);
        });
        act("J roster",v->v.click("领主名册"));
        act("choose captive",v->v.click(LORDS[OFFICER]));
        act("no recruitment of a captive",v->{
            check(number(v.court,"roster")==OFFICER&&v.find("加入军团")==null&&v.find("实地察看")==null&&
                v.find("追踪军团")==null,"inactive officer command available");
            v.require("被俘");photo("missing-small");
        });
        policy(REPORT,"rescue-small");
        sign(REPORT,8+OFFICER,"ransom",(a,b)->a.gold-b.gold==S/2&&!b.compact.absent(b,OFFICER)&&
            b.war.relation(HOME,ENEMY)==a.war.relation(HOME,ENEMY)+3);
        change("restored field commission",c->{
            c.command("wait",1,0);
            for(int t=0;t<200&&!c.paused;t++)c.tick();
            check(c.paused&&lord(c,OFFICER).count>0&&Dominion.commander(c)==OFFICER,"no army on return");
        });
    }
    private static void general(){
        change("general's commission",c->{
            c.career.rank=5;c.career.merit=70;c.career.influence=4;c.renown=60;
            c.roll.battles=Career.BATTLES[5];c.roll.sieges=3;
            c.war.proposal(c,HOME,HOLD,-1,1);
            check(c.war.nations[HOME].top[0]>=0,"no border for first order");
        });
        powers();
        act("general lacks influence",v->{
            rights(v,true,true);v.require("暂缓");
            check(v.find("宣战")==null&&v.find("派使者")==null&&Council.page(v.c,DRAFT)==null,"treaty offered to general");
            photo("general-locked");
        });
        policy(MOTION,"petition-small");
        policy(ARMY,"army-small");
        review(ARMY,4,false,"cost-small");dismiss();
        change("earn influence",c->c.career.influence=15);
        review(ARMY,4,true,null);
        change("lose influence before signing",c->c.career.influence=4);
        act("old seal no longer executable",v->{
            check(page(v,ARMY,"CHECK")&&v.find("确认执行")==null,"stale seal");
            v.require("已变更");photo("stale-small");locks++;
        });
        dismiss();
        change("restore influence",c->c.career.influence=15);
        size(false,false);
        act("named commander",v->{
            check(Arrays.stream(sheet(v.c,ARMY).options()).allMatch(o->(o.packet()&31)<=6),
                "national command offered to general");
            v.require(LORDS[OFFICER]);photo("general-before");
        });
        sign(ARMY,4,"general-seal",(a,b)->{
            var army=b.war.nations[HOME];
            return a.career.influence-b.career.influence==5&&army.policy==RAID&&
                army.raid==a.war.nations[HOME].top[0]&&number(army,"decreeHero")==OFFICER&&
                number(army,"raider")==OFFICER&&number(army,"decreeUntil")==number(army,"raidMuster")+7;
        });
        readPage(ARMY,"general-after");
        review(ARMY,4,false,"duplicate");dismiss();
        powers();
        act("field commission from K",v->{
            prior=v.c;
            var attack=v.ink.stream().map(Ink::text).filter(label->label.startsWith("攻")).findFirst().orElseThrow();
            marshalTarget=-1;
            for(int i=0;i<v.c.sites.size();i++)if(attack.equals("攻"+v.c.sites.get(i).name))marshalTarget=i;
            check(marshalTarget>=0&&Dominion.orderBlock(v.c,OFFICER,marshalTarget).isEmpty(),"ineligible target "+attack);
            photo("general-front");v.click(attack);
        });
        waitFor("general decree",v->{
            if(prior==v.c)return false;
            var n=v.c.war.nations[HOME];
            check(n.policy==TAKE&&n.target==marshalTarget&&number(n,"general")==OFFICER&&v.c.domain.armyOrder<0&&
                prior.career.influence-v.c.career.influence==5,"not a single field commission "+v.c.message);
            trace("WRITS_ORDER actor="+LORDS[OFFICER]+" site="+n.target+" response="+v.c.message);
            receipts++;return true;
        });
        nationalReport(HOME,"general-take");
    }
    private static void siege(){
        // While investing the objective, an otherwise valid follow order stays readable.
        // The server forbids leaving the siege camp or signing an order at this point.
        change("invest the military objective",c->{
            travel(c,marshalTarget);c.command("invest",0,0);
            check(c.domain.siege==marshalTarget&&option(c,REPORT,4).available(),"missing siege restriction fixture");
        });
        act("read-only council during siege",v->{
            check(page(v,REPORT,"LETTER")&&v.find("前往")==null,"troops can leave the siege");
            v.button("定位");v.click("查看条件");
        });
        act("inspect follow order",v->v.option(option(v.c,REPORT,4).label()).hit(v.map));
        act("siege seal",v->{
            check(page(v,REPORT,"CHECK")&&v.find("确认执行")==null,"siege order accepted");
            v.require("围城中");photo("siege-lock");press(v.map,GLFW_KEY_J);
        });
        act("no patrol while investing",v->{
            v.click("军籍");
        });
        act("return to siege",v->{
            check(v.find("领令出战")==null&&v.find("继续军令")==null,"siege patrol still active");
            v.click("查看围城");
        });
        act("lift siege in K",v->{prior=v.c;v.click("撤围");});
        waitFor("siege lifted",v->{
            if(v.c==prior)return false;
            check(v.c.domain.siege<0,"army still bound");
            trace("WRITS_SIEGE blocked=true lifted=true");return true;
        });
    }
    private static void sovereign(){
        change("royal commission",c->{
            travel(c,HOME);
            c.career.realm=CROWN;c.career.rank=7;c.gear.color=CROWN;c.career.influence=25;c.gold=S-1;
            for(int i:new int[]{0,1,12}){
                var site=c.sites.get(i);site.faction=CROWN;site.lord=HOLDER;
            }
            lord(c,OFFICER).faction=CROWN;
            c.domain.war(CROWN,ENEMY,true);
            c.war.proposal(c,CROWN,HOLD,-1,1);
            check(c.compact.decrees.seat(c)==1&&c.war.nations[CROWN].top[0]>=0,"missing royal seat");
        });
        policy(ARMY,"king-before");
        act("nationwide commands",v->{
            rights(v,false,true);
            check(!option(v.c,ARMY,7).available()&&option(v.c,ARMY,8).available(),"no royal command");
        });
        sign(ARMY,8,"king-seal",(a,b)->{
            var n=b.war.nations[CROWN];
            return a.career.influence-b.career.influence==5&&n.policy==REST&&number(n,"decreeHero")==-1&&
                number(n,"decreeUntil")==b.day()+7&&!option(b,ARMY,8).available();
        });
        readPage(ARMY,"king-after");
        size(true,false);powers();
        act("K all armies",v->{
            check(v.c.gold==S-1&&listed(v.c,DRAFT),"missing unfunded embassy");
            v.button("派使者");
            prior=v.c;photo("king-front-small");v.click("调兵");
        });
        waitFor("royal decree",v->{
            if(prior==v.c)return false;
            var d=v.c.domain;
            check(d.armyOrder>=0&&v.c.sites.get(d.armyOrder).faction==ENEMY&&d.orderUntil==v.c.time+2*240&&
                prior.career.influence-v.c.career.influence==5,"royal decree did not reach the armies");
            check(v.find("调兵")==null,"repeatable royal levy");
            v.require("暂缓");photo("king-muster-small");
            trace("WRITS_ORDER actor=king site="+d.armyOrder+" until="+d.orderUntil+" response="+v.c.message);
            receipts++;return true;
        });
        act("K embassy",v->{prior=v.c;v.click("派使者");});
        readPage(DRAFT,"embassy-small");
        act("unfunded embassy",v->{
            check(prior==v.c&&v.c.relations.peace.fee(v.c,ENEMY)==S&&v.c.domain.hostile(CROWN,ENEMY)&&
                option(v.c,DRAFT,SEND).blocked().equals("尚缺 1 银"),"opening negotiations had a cost");
        });
        review(DRAFT,SEND,false,"embassy-short-small");dismiss();
        change("fund two distinct expenses",c->{
            c.gold=2*S;
            // Start with an offer between rejection and acceptance. Neither
            // indemnity nor trade alone gets the draft over the threshold.
            var rival=c.war.nations[ENEMY];rival.wear=0;
            while(rival.wear<100&&c.relations.peace.value(c,ENEMY)<42)rival.wear++;
            check(c.relations.peace.value(c,ENEMY)==42,"wrong resistance");
        });
        sign(DRAFT,PAY,"indemnity-small",(a,b)->b.gold==a.gold&&b.relations.peace.indemnity(ENEMY)==S&&
            b.war.nations[ENEMY].treasury==a.war.nations[ENEMY].treasury&&b.domain.hostile(CROWN,ENEMY)&&
            b.relations.peace.value(b,ENEMY)==46&&option(b,DRAFT,SEND).hint().contains("会被拒绝"));
        sign(DRAFT,TRADE,"trade-small",(a,b)->b.gold==a.gold&&b.domain.hostile(CROWN,ENEMY)&&
            !ParleyStage.trading(b,ENEMY)&&b.relations.peace.value(b,ENEMY)==51&&
            b.relations.peace.indemnity(ENEMY)==S&&option(b,DRAFT,SEND).hint().contains("可签约"));
        powers();
        act("uncommitted draft",v->{
            check(v.c.gold==2*S&&v.c.domain.hostile(CROWN,ENEMY),"draft signed on leaving");
            v.click("派使者");
        });
        readPage(DRAFT,"offer-small");
        review(DRAFT,SEND,true,"peace-seal-small");
        act("sign treaty",v->{
            prior=v.c;
            check(v.c.gold==2*S&&v.c.relations.peace.fee(v.c,ENEMY)==S&&v.c.relations.peace.indemnity(ENEMY)==S,
                "mispriced offer");
            var seal=v.button("确认执行");seal.hit(v.map);seal.hit(v.map);
        });
        waitFor("paid embassy",v->{
            if(prior==v.c)return false;
            check(v.c.gold==0&&!v.c.domain.hostile(CROWN,ENEMY)&&v.c.war.truce(CROWN,ENEMY)==v.c.day()+112&&
                v.c.domain.treaties==prior.domain.treaties+1&&v.c.war.nations[ENEMY].treasury==prior.war.nations[ENEMY].treasury+S&&
                ParleyStage.trading(v.c,ENEMY)&&Council.page(v.c,DRAFT)==null&&!listed(v.c,DRAFT)&&v.find("确认执行")==null,
                "wrong treaty or payment "+v.c.message);
            receipts++;
            trace("WRITS_PEACE day="+v.c.day()+" until="+v.c.war.truce(CROWN,ENEMY)+" gold="+v.c.gold+
                " fee="+S+" indemnity="+S+" trade=true");
            return true;
        });
        powers();
        act("signed armistice",v->{
            check(v.find("派使者")==null&&v.find("调兵")==null,"obsolete treaty action");
            photo("peace-small");
        });
        policy(ARMY,"peace-order-small");
        act("front no longer available",v->{
            var orders=sheet(v.c,ARMY).options();
            check(Arrays.stream(orders).noneMatch(Stories.Option::available),"post-peace offensive");
            check(receipts==9&&locks==5,"incomplete permissions");
            v.click("×");
        });
        act("leave campaign resting",v->check(tab(v.map,"MAP")&&v.c.paused,"map not restored"));
    }
    private static void plan(){
        prior=null;receipts=locks=inspections=0;track=location=marshalTarget=-1;
        recruit();officer();general();siege();sovereign();
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"writs",SurveyWrits::plan,()->"receipts="+receipts+" locked="+locks+
            " sheets="+inspections+" tracked="+track+" location="+location+" objective="+marshalTarget);
    }
}
