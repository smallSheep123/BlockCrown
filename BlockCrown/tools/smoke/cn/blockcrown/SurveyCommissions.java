package cn.blockcrown;

import cn.blockcrown.sim.*;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.MusterRoll.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_J;

/** Exercise the rank links, the field receipt and a real promotion on a
 * disposable Survey world. Only milestones between the UI steps are staged. */
final class SurveyCommissions {
    private static int cards,links,replies,accounts;
    private static Campaign previous;
    private static String unchanged;
    private static String signature(Campaign c){
        return c.gold+"/"+c.renown+"/"+c.xp+"/"+c.time+"/"+c.career.merit+"/"+c.career.influence+"/"+
            c.career.rank+"/"+c.career.attached+"/"+c.career.duty+"/"+c.roll.battles+"/"+
            Arrays.toString(c.gear.own)+"/"+c.tracking+"/"+c.path.size()+"/"+c.company.prisoners+"/"+
            c.count()+"/"+c.wages()+"/"+Net.JSON.toJson(c.roll);
    }
    private static void unspent(View v){
        check(signature(v.c).equals(unchanged),"book changed service, resources or route");
    }
    private static void card(View v,int expected){
        check(tab(v.map,"SERVICE")&&number(v.court,"rolePage")==4&&number(v.court,"grade")==expected,
            "wrong rank "+expected);
        var page=ServicePath.read(v.c,expected);
        check(page.equals(read(read(v.court,"career"),"card")),"stale rank card");
        for(int i=1;i<Career.RANK.length;i++)v.button(Career.RANK[i]);
        for(var mark:page.marks())v.require(mark.text());
        v.require(page.pay());v.require(page.rights());v.require(page.award());v.require(page.note());
        if(!page.condition().isEmpty())v.require(page.condition());
        v.button(page.next().title());v.button(page.duty().title());v.button(page.history().title());
        cards++;
    }
    private static void link(int id){
        act("council route "+id,v->{
            check(tab(v.map,"REALM")&&number(v.court,"landPage")==3&&
                number(v.council,"section")== (id<300?1:2)&&Integer.valueOf(id).equals(read(v.council,"selected"))&&
                read(v.council,"view").toString().equals("LETTER"),"wrong destination "+id);
            v.require(Council.page(v.c,id).title());unspent(v);links++;
        });
    }
    private static Stories.Option choice(Campaign c,int id,int pick){
        return Arrays.stream(Council.page(c,id).options()).filter(o->(o.packet()&31)==pick).findFirst().orElseThrow();
    }
    private static void take(Campaign c,int id,int pick){
        var offer=choice(c,id,pick);
        check(offer.available(),"staged offer blocked "+offer.blocked());
        c.command("council",id,offer.packet());
    }
    private static void service(int id,int answer){
        waitFor("read "+id,v->{
            String option=choice(v.c,id,answer).label();
            if(v.find(option)!=null)return true;
            for(var ink:v.ink)if(ink.text().startsWith("答复 ")||ink.text().equals("营救")){v.click(ink.text());return true;}
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            v.option(option);return true;
        });
        act("select "+id,v->{unspent(v);v.option(choice(v.c,id,answer).label()).hit(v.map);});
        waitFor("sign "+id,v->{
            unspent(v);
            check(read(v.council,"view").toString().equals("CHECK")&&choice(v.c,id,answer).equals(read(v.council,"review")),
                "not on confirmation "+id);
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            previous=v.c;
            var sign=v.button("确认执行");sign.hit(v.map);sign.hit(v.map);
            return true;
        });
        waitFor("receipt "+id,v->{
            if(v.c==previous)return false;
            check(v.c.fieldRecord.summary().equals(previous.fieldRecord.summary()),"past battle altered");
            if(id==CHEERS)check(v.c.career.rank==5&&previous.career.rank==4&&v.c.gold==previous.gold+60&&
                v.c.career.influence==previous.career.influence+3&&v.c.gear.owns(1,4),"lost or duplicate award");
            else check(id==352&&answer==2&&previous.roll.status(2)==2&&ComradeLook.present(v.c,2)&&
                v.c.gold==previous.gold&&v.c.count()==previous.count()+1&&v.c.wages()==previous.wages()+1&&
                v.c.company.prisoners==previous.company.prisoners-1,"lost or repeated exchange");
            check(v.find("确认执行")==null,"stale signature");
            v.click("军役");replies++;return true;
        });
    }
    private static void campaign(Campaign c,int goal){
        while(c.roll.battles<goal){
            int prior=c.roll.battles;
            if(c.career.duty<0&&c.career.lastDuty==c.day())c.time+=Campaign.PER_DAY;
            if(c.career.duty<0)c.command("patrol",0,0);
            int id=c.career.duty;
            check(id>=0,"no dispatch "+c.message);
            var foe=c.parties.get(id);foe.x=c.x;foe.y=c.y;
            if(prior>=6)foe.count=Math.max(15,foe.count);
            c.meet(id);check(c.encounter==id,"no encounter");
            c.finishBattle(true,new int[4],3,0,null,new FieldDeeds(1,1,0,1,-1,-1));
            check(c.roll.battles==prior+1&&c.career.duty<0&&c.here==0,"lost patrol");
        }
    }
    private static void dispatches(){
        act("return to service",v->v.click("军役"));
        act("rank journal",v->v.click("军旅年表"));
        act("promotion entry",v->{
            var last=v.c.chronicle.pages.get(0);
            check(last.rank==5&&last.merit==v.c.career.merit&&last.gold==v.c.gold,"promotion history");
            v.require("晋升将军");v.click("军籍");
        });
        change("national offensive",c->{
            int site=c.war.goal(0,2);
            check(site>=0&&c.career.realm==0,"missing national objective");
            var army=c.war.nations[0];army.food=90;
            if(army.target==site)c.war.proposal(c,0,WarCouncil.HOLD,-1,1);
            c.war.proposal(c,0,c.sites.get(site).town?WarCouncil.SIEGE:WarCouncil.TAKE,site,7);
            check(Council.page(c,211)!=null&&ServicePath.dispatches(c).stream().anyMatch(e->e.id()==211&&e.hot()),"no invitation");
        });
        act("field meeting",v->{
            unchanged=signature(v.c);v.button("伤兵俘虏");photo("briefing-small");v.click("军议");
        });
        link(211);
        act("return from tent",v->v.click("军役"));
        change("order reversed",c->{
            c.war.proposal(c,0,WarCouncil.HOLD,-1,1);c.compact.decrees.orders.day(c);
            check(Council.page(c,211)==null&&Council.page(c,212)!=null,"no closing record");
        });
        size(true,true);
        act("post campaign",v->{
            unchanged=signature(v.c);check(v.find("军议")==null,"stale order");
            v.click("战后");
        });
        link(212);
        act("back from debrief",v->v.click("军役"));
        change("service casualties",c->{
            campaign(c,18);c.command("hire",2,0);
            c.roll.operationLoss(c,false,new int[]{3,0,0,0},7);
            check(c.roll.status(0)==4&&c.roll.status(1)==1&&c.roll.status(2)==2&&
                c.company.prisoners>0&&c.count()==2&&c.wages()==3,"wrong active squad");
        });
        act("visit ward",v->{
            unchanged=signature(v.c);v.button("战后");v.button("伤兵俘虏");
            for(int i=0;i<3;i++){
                String name=ComradeLook.name(i)+" "+Cohort.stateName(v.c.roll.status(i));
                if(v.find(name)==null)name+="，民兵";
                v.button(name);
            }
            photo("losses-serif");v.click("伤兵俘虏");
        });
        act("patient register",v->{
            v.require("伤员 1 人，普通兵 0 人，同袍 1 人");
            v.button("重伤同袍");v.click("收取赎金");
        });
        act("exchange link",v->{unspent(v);v.click("军旅换人");});
        link(352);service(352,2);
        act("after exchange",v->{
            unchanged=signature(v.c);
            check(v.c.wages()==4&&v.c.career.stipend()==31&&v.c.company.injured(v.c)==1,"injured man's wages");
            v.require("日领 31 银");v.require("日付 4 银");
            accounts++;press(v.map,GLFW_KEY_B);
        });
        act("roster",v->v.click("名册"));
        act("payroll",v->v.click("粮饷"));
        size(true,false);
        act("B account",v->{
            v.require("日付 4 银");v.require("日耗 "+v.c.dailyFood()+" 份");
            v.require(Payroll.remit(v.c));unspent(v);accounts++;photo("accounts-small");v.click("军旅");
        });
        link(SERVICE);
        StringBuilder words=new StringBuilder();
        waitFor("U account",v->{
            unspent(v);for(var i:v.ink)words.append(i.text());
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            check(words.indexOf(Payroll.remit(v.c))>=0&&words.indexOf(Payroll.rations(v.c))>=0,"missing account "+words);
            accounts++;return true;
        });
    }
    private static void plan(){
        cards=links=replies=accounts=0;previous=null;unchanged="";
        size(true,false);
        act("open military ledger",v->{unchanged=signature(v.c);press(v.map,GLFW_KEY_J);});
        act("rank tab",v->v.click("军阶"));
        for(int i=1;i<=7;i++){
            int grade=i;
            act("inspect "+grade,v->{
                card(v,grade);unspent(v);
                if(grade==1)photo("militia-small");
                if(grade<7)v.click(Career.RANK[grade+1]);
                else check(v.map.mouseScrolled(v.panel.x()+26,v.panel.y()+75,1),"rank wheel ignored");
            });
        }
        act("wheel",v->{card(v,6);v.click("投军条件");});link(SERVICE);
        act("return",v->v.click("军役"));
        change("enlist",c->{
            c.command("oath",0,0);take(c,OATH,1);
            c.command("patrol",0,0);c.command("stop",0,0);
            check(c.career.rank==1&&c.career.duty>=0&&c.tracking<0,"no stopped order");
        });
        act("find service",v->{unchanged=signature(v.c);v.click("军阶");});
        act("patrol route",v->{card(v,2);v.click("军令定位");});
        act("map marker",v->{
            unspent(v);check(tab(v.map,"MAP")&&number(v.map,"locatedParty")==v.c.career.duty,"no marker");
            press(v.map,GLFW_KEY_J);
        });
        change("first campaign",c->campaign(c,1));
        act("roll pending",v->{unchanged=signature(v.c);v.click("军阶");});
        act("check first letter",v->{card(v,2);photo("recruit-small");v.click("本战清册");});
        size(false,false);
        var shown=new java.util.HashSet<String>();
        waitFor("battle credit",v->{
            check(tab(v.map,"FIELD_RECORD"),"receipt route");
            unspent(v);
            for(var line:v.ink)shown.add(line.text().replaceAll("\\s+",""));
            if(v.find("下页")!=null){v.click("下页");return false;}
            check(shown.containsAll(java.util.List.of("基础军功5点","亲击军功1点","护援军功1点","军功+7点")),
                "missing credit items "+shown);
            photo("credit");
            var notices=v.c.fieldRecord.wrap(v.c,java.util.List::of).stream().filter(row->row.page()==ROLL).toList();
            check(notices.size()==1&&notices.get(0).text().contains(SurveyVoices.rollTitle(ROLL)),"wrong linked duty");
            v.click(notices.get(0).text());return true;
        });
        link(ROLL);
        act("first roll to army",v->press(v.map,GLFW_KEY_B));
        act("B roll call",v->{unspent(v);v.click(SurveyCopy.text("ArmyBook","首次点名"));});
        link(ROLL);
        act("return from B roll",v->v.click("军役"));
        act("reopen receipt",v->{card(v,2);v.click("本战清册");});
        act("back to rank",v->v.click("军阶"));
        act("back to next task",v->{card(v,2);unspent(v);v.click("答复点名");});
        link(ROLL);act("return to ranks",v->v.click("军役"));
        change("approach general's commission",c->{
            take(c,ROLL,2);campaign(c,3);take(c,REAR,3);campaign(c,6);take(c,SHARE,1);
            campaign(c,11);take(c,ORDERS,1);campaign(c,16);
            check(c.career.rank==4&&c.roll.sieges>=3,"wrong field career");
        });
        size(true,true);
        act("suggest next",v->{unchanged=signature(v.c);v.click("军阶");});
        act("last patrol serif",v->{card(v,5);v.require("历战 16/17 场");photo("general-serif");v.click("主攻提案");});
        link(209);act("back from strategy",v->v.click("军役"));
        size(false,false);
        act("last patrol",v->{card(v,5);unspent(v);photo("last-patrol");});
        change("final patrol",c->campaign(c,17));
        act("recognition",v->{card(v,5);unchanged=signature(v.c);photo("commission");v.click("晋升答复");});
        link(CHEERS);service(CHEERS,1);
        act("earned rank",v->{card(v,5);unchanged=signature(v.c);photo("general");v.click("本军调度");});
        link(210);
        act("back from general orders",v->v.click("军役"));
        size(true,false);act("next post",v->v.click("军阶"));
        act("fief conditions",v->{card(v,6);unspent(v);photo("fief-small");v.click("受封条件");});
        link(SERVICE);
        dispatches();
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"commissions",SurveyCommissions::plan,()->"cards="+cards+" routes="+links+
            " signed="+replies+" accounts="+accounts);
    }
}
