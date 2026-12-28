package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Items;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** Exercise both entrances, real roster buttons and the actual renderer. Only
 * the fixture wallet, campaign time, companion and patrol outcome are staged. */
final class SurveyRoster {
    private static int soldiers,changes,answers,id,face,visage;
    private static Campaign before;
    private static Object book(View v){check(tab(v.map,"ARMY"),"not on Army");return read(v.map,"army");}
    private static Roster.Man man(View v){return v.c.roster.get(v.c,number(book(v),"selected"));}
    private static void actor(View v,int role,boolean kit){
        var actor=(Soldier)read("ConversationActor","current");
        check(actor.getId()==-16400&&v.mc.level.getEntity(actor.getId())==null,"live entity instead of inspection");
        check(actor.equipped()==kit&&actor.unitClass()==role,"wrong armour or rank");
        var m=man(v);
        check(actor.visage()==(m.member<0?m.visage(v.c):ComradeLook.visage(v.c.seed,m.member)),"face drift");
        check(actor.comrade()==m.member,"wrong member");
        if(m.member<0)check(actor.face()==face&&actor.visage()==visage,"ordinary face changed");
        check(actor.getMainHandItem().is(switch(role){
            case 1->Items.IRON_SWORD;case 2->Items.BOW;case 3->Armoury.LANCE.get();default->kit?Items.STONE_SWORD:Items.WOODEN_SWORD;
        }),"wrong weapon");
        String stats="生命 "+TroopKit.health(role,kit,m.fights)+" 点，护甲 "+TroopKit.armour(role,kit)+" 点，日饷 "+TroopKit.pay(role,kit)+" 银";
        v.require(v.find(stats)!=null?stats:stats.replace(" ",""));soldiers++;
    }
    private static void spoken(View v,String expected){
        StringBuilder line=new StringBuilder();
        int x=-1,y=-1;
        for(var row:v.ink){
            if(line.length()==0){
                if(!row.text().startsWith("“"))continue;
                x=row.box().x();
            }else check(row.box().x()==x&&row.box().y()>y,"speech split across panels");
            y=row.box().y();
            line.append(row.text());
            if(line.toString().equals(expected))return;
            check(expected.startsWith(line.toString()),"unexpected words "+line);
        }
        throw new AssertionError("missing speech "+expected+" got "+line);
    }
    private static void wish(View v,int member,int role){
        var m=man(v);
        check(m.member==member&&TroopKit.wish(m)==role&&!TroopKit.wishTalk(m).isBlank(),"wrong volunteer or wish");
        spoken(v,"“"+TroopKit.wishTalk(m)+"”");
    }
    private static void lines(View v,String[] script){
        // Keep the full ordered text, allowing the active font to split one line into several.
        int x=(boolean)read(v.council,"narrow")?number(v.council,"x"):number(v.council,"split")+8;
        StringBuilder seen=new StringBuilder();
        for(var row:v.ink)if(row.box().x()>=x)seen.append(row.text());
        int pos=0;
        for(String line:script){
            int start=seen.indexOf(line,pos);
            check(!line.isBlank()&&start>=pos&&seen.indexOf(line)==seen.lastIndexOf(line),"lost or repeated line "+line+" in "+seen);
            pos=start+line.length();
        }
    }
    private static Stories.Option rollOption(Campaign c,int answer){
        var page=Council.page(c,MusterRoll.ROLL);
        check(c.roll.rollPending()&&page.options().length==3,"first call not pending");
        var o=page.options()[answer-1];
        check((o.packet()&31)==answer&&o.available()&&!o.label().isBlank(),"wrong roll choice "+answer);
        if(answer==2)check(o.label().equals(SurveyCopy.text("MusterRoll","阵亡")),"wrong death report");
        if(answer==3)check(o.label().equals(SurveyCopy.text("MusterRoll","报亡，并垫抚恤")),"wrong paid report");
        return o;
    }
    static void firstCall(View v){
        var page=Council.page(v.c,MusterRoll.ROLL);
        check(tab(v.map,"REALM")&&number(v.council,"selected")==MusterRoll.ROLL&&v.c.roll.rollPending()
            &&page.title().equals(SurveyVoices.rollTitle(MusterRoll.ROLL))&&page.lines().length==7,"wrong roll script");
        v.require(page.title());
        check(page.lines()[2].equals(SurveyCopy.text("MusterRoll","没有人应声。他出去探路，还没有回来。"))
            &&page.lines()[3].equals(SurveyCopy.text("MusterRoll","斥候：“找到了，在前头沟里。人已经没气了。”"))
            &&page.lines()[6].equals(SurveyCopy.text("MusterRoll","他是营里的人，不占你的兵额，也不计入你的战报。")),
            "different missing man or scout's report");
        lines(v,page.lines());
        for(int answer=1;answer<=3;answer++)v.button(rollOption(v.c,answer).label());
    }
    static void review(View v,int answer){
        var expected=rollOption(v.c,answer);
        check(number(v.council,"selected")==MusterRoll.ROLL&&"CHECK".equals(read(v.council,"view").toString())
            &&expected.equals(read(v.council,"review")),"wrong ticket at confirmation");
        v.require(expected.label());
        String cost=answer==3?"付 12 银，声望 +2 点，士气 +5 点":"声望 +1 点，军功 +2 点";
        check(expected.hint().equals(SurveyCopy.text(answer==3?14402:14400,"MusterRoll",cost)),"different payment at signing");
        v.require(expected.hint());
    }
    private static int payBefore;
    private static Soldier[] forms;
    private static void lineup(View v,int state,boolean same){
        Object b=book(v);
        check(number(b,"display")==state&&v.c.gold==payBefore,"preview made a purchase");
        Soldier[] current=(Soldier[])read("ConversationActor","samples");
        for(int role=0;role<4;role++){
            var actor=current[role];
            boolean kit=state==0?v.c.company.uses(role):state==2;
            check(actor!=null&&actor.unitClass()==role&&actor.equipped()==kit&&actor.isAlive()&&
                actor.side()==v.c.gear.color&&!actor.isAddedToWorld()&&
                v.mc.level.getEntity(actor.getId())==null,"wrong branch "+role);
            if(same)check(forms[role]==actor,"sample reallocated "+role);
            v.require("日饷 "+TroopKit.pay(role,kit)+" 银");
            v.button("查看"+Campaign.UNITS[role]);
            if(v.map.width>=720&&v.map.height>=450&&number(b,"page")==1)
                v.require(role==0?"征兵每人 "+v.c.hirePrice()+" 银":"晋升 "+v.c.trainingPrice(role)+" 银、"+Campaign.XP[role]+" 点经验");
        }
        forms=current.clone();
    }
    private static void command(String label){
        act(label,v->{before=v.c;v.click(label);});
        waitFor(label+" reply",v->{if(v.c==before)return false;changes++;return true;});
    }
    private static void layout(int width,int height,boolean bookFont){
        size(width,height,bookFont);
        act("read at "+width+"x"+height,v->{
            actor(v,1,false);
            if(width==320)photo("small-"+(bookFont?"book":"mc"));
            v.click("战法");
        });
        act("skill at "+width+"x"+height,v->{
            v.require("近战伤害 6 点，可为同伴截刀");
            if(width==320)photo("tactics-"+(bookFont?"book":"mc"));
            v.click("装备");
        });
        act("return to kit "+width,v->{
            actor(v,1,false);v.click("征兵升级");
        });
        act("drill at "+width,v->{
            check(number(book(v),"page")==1,"wrong drill");
            payBefore=v.c.gold;
            v.click(number(book(v),"dw")>=205?"兵种对照":"对照");
        });
        act("sample at "+width,v->{
            lineup(v,0,false);if(width==320)photo(bookFont?"line-small-serif":"line-small-mc");
            if(width==320){before=v.c;v.click("查看民兵");}else v.click("返回");
        });
        act("kit link at "+width,v->{
            check(number(book(v),"display")<0,"cannot leave drill");
            if(width==320){
                check(number(book(v),"division")==0&&v.c==before&&v.c.gold==payBefore,"militia preview signed a hire");
                v.button("查看骑兵");
                String compact="征1人，付"+v.c.hirePrice()+"银";
                var buy=v.button(v.find(compact)!=null?compact:"征 1 人，付 "+v.c.hirePrice()+" 银");
                check(buy.x()>v.panel.x()+v.panel.w()/2&&buy.y()>v.panel.y()+v.panel.h()*4/5,
                    "purchase is not in the lower right");
                photo(bookFont?"hire-detail-small-serif":"hire-detail-small-mc");
            }
            v.click(width<468?"换装":"军械换装");
        });
        act("kit at "+width,v->{
            check(number(book(v),"page")==2,"wrong kit");v.click(width<468?"伤俘":"伤兵俘虏");
        });
        act("hospital at "+width,v->{
            check(number(book(v),"page")==3,"wrong ward");v.click(width<468?"旧部":"驻防旧部");
        });
        act("former at "+width,v->{check(number(book(v),"page")==4,"history");v.click(width<468?"名册":"花名册");});
    }
    private static void plan(){
        soldiers=changes=answers=0;
        size(false,false);
        act("open B",v->press(v.map,GLFW_KEY_B));
        act("no experience",v->{
            check(man(v).id==1&&v.c.count()==3,"start");
            actor(v,0,false);v.click("升为骑兵");
        });
        act("cannot overdraw",v->{
            check(v.c.gold==200&&v.c.troops[3]==0,"trained for free");
            v.click(SurveyCopy.text("ArmyBook","交谈"));
        });
        act("personal conversation",v->{
            check((boolean)read(book(v),"speaking"),"not speaking");
            check(man(v).member==0&&v.c.career.rank==0,"wrong recruit");
            spoken(v,"“"+SurveyVoices.recruit()+"”");photo("talk");v.click(SurveyCopy.text("ArmyBook","问志愿"));
        });
        act("her wish",v->{
            wish(v,0,3);v.require("志愿当骑兵");photo("wish");v.click(SurveyCopy.text("ArmyBook","看装备"));
        });
        command("征 1 人，付 10 银");
        act("new recruit",v->{
            var m=man(v);id=m.id;face=m.face(v.c);visage=m.visage(v.c);
            check(m.member<0&&m.joined==1&&m.origin==0&&v.c.gold==190&&v.c.count()==4,"recruit");
            actor(v,0,false);check(v.find("军旅记事")==null,"unwritten ordinary plot");photo("volunteer");v.click("交谈");
        });
        act("new recruit speaks",v->{
            var m=man(v);
            check((boolean)read(book(v),"speaking")&&TroopKit.wish(m)<0&&v.find("问志愿")==null,"ordinary recruit offer");
            spoken(v,"“"+TroopKit.talk(v.c,m)+"”");photo("newcomer");v.click("看装备");
        });
        change("battle fund",c->{c.xp=155;c.gold=600;});
        command("升为射手");
        act("archer",v->{
            var m=man(v);
            check(m.id==id&&m.role==2&&m.promoted==1&&v.c.gold==582&&v.c.xp==147&&v.c.roll.cohort.role[0]==0,"wrong soldier, fee or XP");
            actor(v,2,false);photo("bow");v.click("战法");
        });
        act("bow tactics",v->{
            v.require("射程 3 至 26 格，城头 37 格");v.require("开弓 1 秒，木剑伤害 4 点");
            v.require("野战战力 1.65 点，驻防战力 1.85 点");photo("bow-tactics");v.click("试穿军械");
        });
        act("contract preview",v->{
            check(!v.c.company.owns(2)&&!v.c.company.uses(2),"premature purchase");
            v.require("护甲 +3 点，生命 +2 点，日饷 +1 银");actor(v,2,true);photo("try");v.click("看常装");
        });
        act("undo preview",v->{actor(v,2,false);v.click("试穿新装");});
        command("签约换发");
        act("issued",v->{
            check(v.c.company.uses(2)&&v.c.gold==477&&v.c.xp==137,"contract debit");
            v.require("护甲 −3 点，生命 −2 点，日饷 −1 银");
            v.require("换装后全队日饷 "+(v.c.wages()-v.c.company.paid(v.c,2))+" 银");
            actor(v,2,true);photo("unequip");v.click("战法");
        });
        act("longbow tactics",v->{
            v.require("开弓 1 秒，石剑伤害 5 点");v.require("野战战力 1.99 点，驻防战力 1.85 点");
            photo("issued-tactics");v.click("花名册");
        });
        act("rotate",v->{
            actor(v,2,true);Object b=book(v);
            check(v.map.mouseScrolled(number(b,"photo")+9,number(b,"faceTop")+9,1),"rotate");
        });
        act("issued archer",v->{
            check((float)read(book(v),"angle")==30,"rotation lost");
            actor(v,2,true);v.require("披挂   "+TroopKit.wrap(2,true));photo("issued");v.click("石满");
        });
        act("selected",v->{
            check(man(v).id==2,"wrong selection");actor(v,0,false);
            v.require("志愿当步兵，单独晋升士气最多 +3 点");photo("militia");v.click("战法");
        });
        act("militia tactics",v->{
            v.require("近战伤害 3.7 点，可举盾自保");photo("militia-tactics");v.click(SurveyCopy.text("ArmyBook","交谈"));
        });
        act("infantry choice",v->v.click(SurveyCopy.text("ArmyBook","问志愿")));
        act("infantry wish",v->{wish(v,1,1);photo("infantry-wish");v.click(SurveyCopy.text("ArmyBook","看装备"));
        });
        command("升为步兵");
        act("shield",v->{
            check(man(v).id==2&&man(v).role==1&&v.c.roll.cohort.role[1]==1&&v.c.xp==129,"comrade role");
            check(v.c.morale==before.morale+3&&v.c.message.contains("如愿"),"missed wish");
            actor(v,1,false);photo("infantry");v.click("战法");
        });
        act("shield drill",v->{
            v.require("近战伤害 6 点，可为同伴截刀");v.require("野战战力 1.6 点，驻防战力 1.45 点");
            photo("infantry-tactics");v.click(SurveyCopy.text("ArmyBook","交谈"));
        });
        act("new rank",v->{
            check(man(v).member==1&&man(v).role==1,"wrong infantryman");
            spoken(v,"“"+SurveyVoices.promotion()+"”");photo("promoted");v.click(SurveyCopy.text("ArmyBook","看装备"));
        });
        act("chronicle",v->{v.click("军旅记事");
        });
        act("three comrades",v->{
            check(number(v.council,"selected")==351,"wrong profile");
            var profile=Council.page(v.c,351);
            check(profile.title().equals(ComradeLook.name(1))&&v.c.roll.status(1)==Cohort.READY
                &&profile.lines().length==1,"wrong record for the infantryman");
            check(profile.lines()[0].equals(SurveyCopy.text("Cohort","石满站队的时候，总要往前多站半步。")),"other soldier's notes");
            lines(v,profile.lines());
            v.require("第 1 日在青禾村入队");v.button("去留");photo("profile");v.click(SurveyCopy.text("CouncilBook","装备、晋升与交谈"));
        });
        act("return soldier",v->{actor(v,1,false);v.click("军旅记事");});
        act("military register",v->v.click("返回名册"));
        act("recruit via journal",v->v.click("征兵与升级"));
        act("right page",v->{
            check(number(book(v),"page")==1,"training page");photo("train");
            payBefore=v.c.gold;v.click("兵种对照");
        });
        act("active units",v->{lineup(v,0,false);photo("line-active");v.click("常装");});
        act("without contracts",v->{lineup(v,1,false);photo("line-base");v.click("契约装");});
        act("all contracts",v->{lineup(v,2,false);photo("line-issue");v.click("转身");});
        act("held preview",v->{
            lineup(v,2,true);
            var b=book(v);
            check((float)read(b,"angle")==30,"line turn");
            photo("line-turn");
            check(v.map.mouseClicked(number(b,"x")+number(b,"w")*.875,number(b,"top")+53,0),"choose horse");
        });
        act("cavalry card",v->{
            check(number(book(v),"display")<0&&number(book(v),"division")==3&&v.c.gold==payBefore,"cavalry preview cost");
            photo("rider");v.click("战法");
        });
        act("rider tactics",v->{
            v.require("近战伤害 7 点，架枪伤害 9.5 点");v.require("野战战力 2.2 点，驻防战力 1.45 点");
            photo("rider-tactics");v.click("花名册");
        });
        layout(320,240,false);layout(320,240,true);layout(450,306,false);layout(512,320,true);
        layout(720,450,false);
        change("zero-death patrol",c->{
            c.roll.request(c,MusterRoll.OATH);
            var oath=Council.page(c,MusterRoll.OATH);
            c.command("council",MusterRoll.OATH,oath.options()[0].packet());
            c.command("patrol",0,0);
            int n=c.career.duty;check(n>=0,"no patrol "+c.message);
            var foe=c.parties.get(n);foe.x=c.x;foe.y=c.y;
            c.meet(n);check(c.encounter==n,"lost patrol");
            c.finishBattle(true,new int[4],3,0);
            check(c.roll.urgent()==MusterRoll.ROLL&&c.message.contains(Campaign.FIRST_CALL),"missing roll "+c.message);
        });
        act("battle history",v->{
            check(man(v).fights==1&&v.c.count()==4,"missed experience");
            actor(v,1,false);v.click("军旅记事");
        });
        act("military event",v->v.click(SurveyVoices.rollTitle(MusterRoll.ROLL)));
        act("question with consequences",v->{
            check(v.find("答复 3 项")==null,"duplicate action");
            firstCall(v);
            before=v.c;photo("choices");v.click(SurveyCopy.text("CouncilBook","花名册 B"));
        });
        act("roster while deciding",v->{
            check(v.c.roll.rollPending()&&man(v).id==2,"lost selected man");actor(v,1,false);
            photo("on-roll");v.click(SurveyCopy.text("ArmyBook","返回点名"));
        });
        act("training shortcut",v->{v.click("征兵升级");});
        act("training while deciding",v->{
            check(number(book(v),"page")==1&&v.c.roll.rollPending(),"not training");v.click(SurveyCopy.text("ArmyBook","返回点名"));
        });
        act("read again before signing",v->{
            check(v.c.roll.rollPending()&&number(v.council,"selected")==MusterRoll.ROLL&&
                v.c.gold==before.gold&&v.c.xp==before.xp&&v.c.morale==before.morale,"handled before confirmation");
            v.click(rollOption(v.c,3).label());
        });
        act("check exact choice",v->{
            review(v,3);
            photo("confirm");
        });
        command(SurveyCopy.text("CouncilBook","确认执行"));
        act("choice has cost",v->{
            check(v.c.gold==before.gold-12&&v.c.renown==before.renown+2&&v.c.roll.urgent()!=MusterRoll.ROLL,"outcome");
            v.require(SurveyCopy.text(14341,"MusterRoll","付 12 银，声望 +2 点，士气 +5 点"));
            var record=Council.page(v.c,MusterRoll.ROLL);
            check(v.c.morale==before.morale+5&&v.c.roll.rollDecision()==3&&record.lines().length==4
                &&record.lines()[0].contains(rollOption(before,3).label()),"lost choice or wrong morale");
            lines(v,record.lines());
            check(((String)read("ConversationPortrait","sentence")).isEmpty(),"cheerful exchange");
            answers++;photo("answer");press(v.map,GLFW_KEY_B);
        });
        change("companion and reinforcements",c->{
            c.tales.companion=0;c.tales.links[0].phase=Tales.FRIEND;
            c.command("hire",5,0);
        });
        act("all ranks",v->{
            check(v.c.count()==9&&man(v).id==2,"wrong people");
            actor(v,1,false);photo("company");v.click("桑禾（"+Roadfolk.ALL[0].work()+"）");
        });
        act("companion profile",v->{check(tab(v.map,"PEOPLE")&&number(v.people,"id")==0,"wrong profile");press(v.map,GLFW_KEY_B);});
        change("volunteers at home",c->{
            c.sites.get(c.here).recruits=4;
        });
        act("hire from archive",v->v.click("驻防旧部"));
        command("征 1 人，付 10 银");
        act("find last recruit",v->{
            check(number(book(v),"page")==0&&v.c.count()==10&&v.c.gold==before.gold-Campaign.HIRE,"lost recruit");
            var m=man(v);face=m.face(v.c);visage=m.visage(v.c);
            check(m.member<0&&m.id==10&&m.origin==v.c.here,"wrong volunteer "+m.id);
            actor(v,0,false);v.button("桑禾（"+Roadfolk.ALL[0].work()+"）");
            photo("hire-archive");
        });
        size(true,false);
        act("small company",v->{photo("small-party");v.click("伤俘");});
        act("small ward",v->{photo("ward");v.click("名册");});
        act("done",v->press(v.map,GLFW_KEY_B));
    }
    static void tick(Minecraft mc){
        run(mc,"roster",SurveyRoster::plan,()->"inspections="+soldiers+" receipts="+changes+" choices="+answers);
    }
}
