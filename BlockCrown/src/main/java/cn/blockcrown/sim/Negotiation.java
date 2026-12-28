package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.ParleyText.*;
import static cn.blockcrown.sim.Relations.*;

/**
 * A petition belongs to a person, a day and a channel. All pages, including
 * counteroffers, are projections of server state. Nothing is escrowed while
 * reading: only the resolution can move silver, soldiers or allegiance.
 */
final class Negotiation {
    private Negotiation(){}
    static final int FACE=1, LETTER=2, ENEMY=3;
    static final int REASON_START=6, REPAY=16, VISIT=17, COIN=18, APOLOGY_GOODS=19, DELIVER=20,
        EXTRA=21, WORD=24, SIGN=25, LEAVE=30;
    private static final int PROMISE=4;
    static int channel(Campaign c,Party p){
        if(p==null||c.encounter>=0||c.domain.siege>=0||c.mission.active()||c.compact.absent(c,p.hero))return 0;
        if(c.domain.hostile(c.career.realm,p.faction)){
            if(Audience.close(c,p)&&c.compact.decrees.passage(c,p.faction))return FACE;
            return neutral(c,p)&&c.renown>=20?ENEMY:0;
        }
        if(!c.audience.gate(c,p).isEmpty())return 0;
        return Audience.close(c,p)?FACE:LETTER;
    }
    static boolean neutral(Campaign c,Party p){
        if(c.here<0)return false;
        Site s=c.sites.get(c.here);
        return s.town&&s.faction!=p.faction&&s.faction!=c.career.realm&&c.domain.besieger(c,c.here)<0&&
                !c.domain.hostile(c.career.realm,s.faction)&&!c.domain.hostile(p.faction,s.faction);
    }
    private static boolean post(Campaign c){
        return c.here>=0&&c.sites.get(c.here).town&&c.company.friendly(c)&&
            c.domain.besieger(c,c.here)<0&&c.encounter<0&&c.domain.siege<0&&!c.mission.active();
    }
    static String gate(Campaign c,Party p,int how){
        if(how==ENEMY)return missing(c,12);
        if(how>0)return "";
        if(c.compact.absent(c,p.hero))return "本人不在军中，暂时无法相见";
        if(c.encounter>=0||c.domain.siege>=0||c.mission.active())return "等战事结束再谈";
        if(c.domain.hostile(c.career.realm,p.faction))
            return "两军交战。须有 20 点声望才能在中立城镇寄信，邮资 12 银。";
        return c.audience.gate(c,p);
    }
    private static boolean relative(Campaign c,int faction){
        if(!c.household.married())return false;
        Party parent=lord(c,Household.parent(c.household.partner()));
        return parent!=null&&parent.faction==faction;
    }
    static boolean watched(Campaign c){return c.career.realm>=0&&c.career.realm<CROWN&&c.career.rank>=3;}
    static void suspicion(Campaign c,int delta){
        if(watched(c)){
            int id=c.career.realm;
            c.compact.suspicion[id]=bound(c.compact.suspicion[id]+delta);
        }
    }
    private static int postage(int how){return how==ENEMY?12:0;}
    private static void mail(Campaign c,Party p,int how){
        c.gold-=postage(how);
        if(how==ENEMY&&!relative(c,p.faction))suspicion(c,5);
    }
    private static boolean leads(Campaign c,Party p){
        if(!WarCouncil.side(p.faction))return false;
        WarCouncil.Nation n=c.war.nations[p.faction];
        return n.ruler==p.hero||n.general==p.hero||p.faction<CROWN&&n.general<0&&GENERAL[p.faction]==p.hero;
    }
    private static int loan(Campaign c,int id){return trust(c,id)>=14?240:120;}
    static Contact contact(Campaign c,int id){
        Party p=lord(c,id);
        Deal d=c.relations.ties[id];
        if(p==null)return new Contact("",0,d.loan,d.due,"");
        if(c.naval.sailing())return new Contact("",0,d.loan,d.due,"航行途中请先靠港");
        int how=channel(c,p);
        String lane=how==FACE?"当面相商":how==LETTER?"驿骑传书":how==ENEMY?"敌国书信":"";
        if(d.loan>0)return new Contact(lane,0,d.loan,d.due,"");
        if(current(c,p,d,how))return new Contact(lane,0,0,0,SUBJECTS[d.subject]+"正在商议中");
        if(!offers(c,p,LOAN,how))return new Contact(lane,0,0,0,gate(c,p,how));
        String why=ask(c,p,LOAN,how,-1);
        return new Contact(lane,why.isEmpty()?loan(c,id):0,0,0,why);
    }
    private static boolean mediator(Campaign c,Party p,int other){
        if(other<0||other>=16||p.hero==other||trust(c,other)>=0||c.compact.absent(c,other))return false;
        Party q=lord(c,other);
        return q!=null&&(q.faction==p.faction||OLD[p.hero]==other);
    }
    static List<Integer> candidates(Campaign c,Party p){
        List<Integer> ids=new ArrayList<>(5);
        for(int i=0;i<16&&ids.size()<5;i++)if(mediator(c,p,i)&&lord(c,i).faction==p.faction)ids.add(i);
        if(ids.size()<5&&mediator(c,p,OLD[p.hero])&&!ids.contains(OLD[p.hero]))ids.add(OLD[p.hero]);
        return ids;
    }
    private static boolean offers(Campaign c,Party p,int subject,int how){
        if(p.faction==AMBER)return subject==MEDIATE;
        if(how==ENEMY&&subject!=PASS&&subject!=TRUCE)return false;
        return switch(subject){
            case PASS->p.faction!=CROWN&&how!=FACE&&c.domain.hostile(c.career.realm,p.faction);
            case TRUCE->p.faction!=CROWN&&WarCouncil.side(p.faction)&&c.war.fighting(c,p.faction)>0;
            case LOAN->p.faction!=CROWN&&c.relations.debt(p.hero)==0;
            case RECRUIT->p.faction!=CROWN&&c.career.realm==CROWN&&c.career.rank==7;
            default->true;
        };
    }
    static String ask(Campaign c,Party p,int subject,int how,int other){
        Deal d=c.relations.ties[p.hero];String block=gate(c,p,how);
        if(!block.isEmpty())return block;
        if(!offers(c,p,subject,how))return "当前无法提出这桩事";
        if(trust(c,p.hero)<=-6)return "旧怨未解，先赔礼";
        if(d.due<0)return "有借款逾期，先还钱";
        if(c.day()<d.next)return "下次商量在第 "+d.next+" 日";
        return switch(subject){
            case PASS->!leads(c,p)?"须与君主或主将商量":
                c.compact.decrees.pass[p.faction]>=c.day()+14?"已有通行文书":"";
            case MEDIATE->other<0?candidates(c,p).isEmpty()?"没有需要说和的同僚或旧识":"":
                mediator(c,p,other)?"":"对方已不便说和";
            case TRUCE->!leads(c,p)?"须与君主或主将商量":
                c.relations.backing(c,p.faction)>0?"已有人在军议上说情":"";
            case LOAN->trust(c,p.hero)<9?"交情须达 9 点":c.relations.count(true)>=2?"已有两笔借款":
                c.war.nations[p.faction].treasury<loan(c,p.hero)+120?"对方国库须留足 120 银":"";
            case RECRUIT->c.audience.oathBlock(c,p,"",Audience.landed(c,p.hero));
            default->"此事已过期";
        };
    }
    private record Ground(int friends,int word,int renown,int states,int suspicion,int cost,int practice){
        int total(){return 20+friends+word+renown+states-suspicion-cost+practice;}
        void explain(Folio f){
            f.line(BookRows.line("起算分","20 点"));
            f.line(BookRows.line("交情影响",delta(friends).strip()+" 点"));
            f.line(BookRows.line("守信影响",delta(word).strip()+" 点"));
            f.line(BookRows.line("声望影响",delta(renown).strip()+" 点"));
            f.line(BookRows.line("两国关系",delta(states).strip()+" 点"));
            f.line(BookRows.line("对方猜忌",delta(-suspicion).strip()+" 点"));
            f.line(BookRows.line("事项难度",delta(-cost).strip()+" 点"));
            if(practice!=0)f.line(BookRows.line("交涉本领",delta(practice).strip()+" 点"));
        }
    }
    private static Ground ground(Campaign c,Party p,int subject,int how){
        int hard=switch(subject){
            case MEDIATE->5;
            case TRUCE->15;
            case RECRUIT->Audience.landed(c,p.hero)?15:5;
            default->10;
        };
        boolean nation=WarCouncil.side(p.faction);
        return new Ground(2*trust(c,p.hero),c.honour.value(c,Honour.WORD)/2,c.renown/10,
            nation?c.war.relation(c.career.realm,p.faction)/10:0,nation?c.compact.suspicion[p.faction]/10:0,hard,c.professions.influence(how==FACE));
    }
    private static int strength(Campaign c,int how){
        return 5*c.honour.standing(c,Honour.VALOUR)+(how==FACE&&companion(c,3)?5:0);
    }
    static int score(Campaign c,Party p,int subject,int claim,int how){
        return ground(c,p,subject,how).total()+c.relations.preference(c,p.hero,claim)+(claim==MIGHT?strength(c,how):0);
    }
    private static boolean delivery(Campaign c,Party p,int subject){return subject==RECRUIT||p.faction==c.career.realm;}
    private static int period(Campaign c,Party p,int subject){
        return (delivery(c,p,subject)?14:28)+(companion(c,6)?3:0);
    }
    private static int extra(Campaign c,int terms){
        if(terms==0||terms==PROMISE)return 0;
        return 60*Math.max(1,terms-(companion(c,4)?1:0));
    }
    private static int charge(Campaign c,Party p,Deal d,int claim,int terms){
        return postage(d.channel)+(claim==GAIN?60:0)+extra(c,terms)+(d.subject==RECRUIT?fee(c,p.hero):0);
    }
    private static String condition(Campaign c,Party p,Deal d,int claim,int terms){
        String b=ask(c,p,d.subject,d.channel,d.other);
        if(!b.isEmpty())return b;
        if(claim==FRIEND&&trust(c,p.hero)<4)return "交情须达 4 点";
        if(claim==RIGHT&&c.honour.value(c,Honour.WORD)<0)return "守信不得低于 0 点";
        if(claim==MIGHT&&(d.channel!=FACE||c.count()<20&&c.career.support(c)==0))return "须当面相商，至少有 20 名可战部下或军团在场。";
        if(terms==PROMISE){
            if(d.pledge>0)return "上一桩承诺还没了结";
            if(c.relations.count(false)>=3)return "已有三项承诺";
            if(p.faction==AMBER&&!delivery(c,p,d.subject))return "关口不受私人承诺";
        }else if(terms>0&&!coins(p.hero))return "不收补银";
        int price=charge(c,p,d,claim,terms);
        if(d.subject==LOAN&&price>=loan(c,p.hero))return "费用不低于借款，另议条件";
        return missing(c,price);
    }
    private static String detail(Campaign c,Party p,int subject){
        return switch(subject){
            case PASS->"借道 14 天。两军交战时可寄信申请，主动追击仍会开战。";
            case MEDIATE->"替你说和。对方交情 +3 点，最多升至 0 点。中间人交情 −1 点。";
            case TRUCE->"在军议上主张停战。接下来 28 天，和议接受值 +10 点。";
            case LOAN->"借 "+loan(c,p.hero)+" 银，28 天内还清。逾期交情 −4 点，守信 −2 点。";
            case RECRUIT->"安家费 "+fee(c,p.hero)+" 银。军团改旗，原封地归还原国。";
            default->"";
        };
    }
    private static String approach(Campaign c,Party p,int subject,int other){
        if(subject==RECRUIT){
            int id=p.hero,heir=Audience.actingHeir(c,p),weeks=c.war.nations[CROWN].food/10;
            if((id==3||id==4||id==5||id==13)&&heir<0&&c.domain.lands(c,p.faction)>0)
                return player("招揽无主");
            boolean alt=switch(id){
                case 3,4,5,13->heir<0||c.domain.lands(c,p.faction)==0;
                case 7,8->weeks<1;
                case 12->c.compact.decrees.law==0;
                default->false;
            };
            return line("招揽",id,alt?2:1).replace("{接任}",heir<0?"":LORDS[heir]).replace("{周}",""+weeks);
        }
        return player(SUBJECTS[subject]).replace("{天}","十四").replace("{人}",other<0?"":LORDS[other]);
    }
    private static String pledge(Campaign c,Party p,Deal d){
        return player(delivery(c,p,d.subject)?"许货":"许地").replace("{天}",""+period(c,p,d.subject))
            .replace("{货}",Campaign.GOODS[Audience.good(p.hero)]);
    }
    private static String risks(Campaign c,Party p,int how){
        return how==ENEMY?"寄信收取邮资 12 银，谈崩不退。"+(watched(c)&&!relative(c,p.faction)?"本国猜忌 +5 点。":""):"";
    }
    private static String costLine(Campaign c,Party p,Deal d,int appeal,int extra){
        int success=charge(c,p,d,appeal,extra);
        return (success>0?"谈成共付 "+success+" 银"+(d.channel==ENEMY?"（含邮资）":"")+"。":"")+
            (d.subject==LOAN?"实得 "+(loan(c,p.hero)-success)+" 银。":"")+risks(c,p,d.channel);
    }
    private static int cooldown(int subject,boolean success){return success?7:subject==RECRUIT?28:14;}
    /** A different addressee of a mediation is a different request. The
     * channel, price, argument and change of allegiance are not. */
    private static int slot(Deal d,boolean success){
        int matter=switch(d.subject){
            case PASS->0;
            case TRUCE->1;
            case LOAN->2;
            case RECRUIT->3;
            case MEDIATE->4+d.other;
            default->throw new IllegalStateException("No active negotiation");
        };
        return 2*matter+(success?0:1);
    }
    private static int credited(Deal d,boolean success){
        return d.practice==null?0:d.practice[slot(d,success)];
    }
    private static int gain(Campaign c,Deal d,boolean success){
        int last=credited(d,success),age=c.day()-last;
        if(last>0&&age<28)return 0;
        int credit=success?last>0&&age<56?2:4:1;
        var p=c.professions;
        int left=Professions.DAY_MAX-p.today(c,Professions.PARLEY);
        int room=Talents.need(Talents.TOP)-p.points(Professions.PARLEY);
        return Math.min(credit,Math.min(left,room));
    }
    private static String practice(Campaign c,Deal d){
        int points=gain(c,d,true);
        if(points>0)return "谈成后交涉增加 "+points+" 点";
        if(c.professions.level(Professions.PARLEY)==Talents.TOP)return "交涉已满阶";
        int last=credited(d,true);
        int next=last==0?c.day()+1:Math.max(c.day()+1,last+28);
        return "第 "+next+" 日后再谈此事，才增加交涉";
    }
    private static String approachCost(Campaign c,Party p,Deal d,int claim,boolean known){
        int pref=c.relations.preference(c,p.hero,claim);
        String hint=known?"性格影响"+delta(pref)+" 点。":"";
        if(claim==MIGHT){
            int courage=5*c.honour.standing(c,Honour.VALOUR);
            if(courage!=0)hint+="勇武影响"+delta(courage)+" 点。";
            if(d.channel==FACE&&companion(c,3))hint+=Stories.name(3)+"在场，谈判分 +5 点。";
            if(known&&pref<20)hint+="谈成交情 −1 点。";
            if(!known)hint+="若不喜威吓，谈成交情 −1 点。";
        }
        if(!known)hint+="若犯忌，谈崩交情 −1 点。";
        else if(pref<0)hint+="犯忌，谈崩交情 −1 点。";
        return hint;
    }
    private static String reminder(Campaign c,Party p,Deal d){
        if(d.appeal!=MIGHT||c.relations.preference(c,p.hero,MIGHT)>=20)return "";
        return "以兵势谈成，交情 −1 点。";
    }
    private static String promiseTerms(Campaign c,Party p,Deal d){
        return "第 "+(c.day()+period(c,p,d.subject))+" 日前"+(delivery(c,p,d.subject)?"交付"+suppliesName(p.hero):"不攻其地，不追其军")+"。"+
            (companion(c,6)?Stories.name(6)+"已延长 3 天。":"")+
            "毁约交情 −4 点，守信 −2 点。";
    }
    private static String next(Campaign c,Party p){
        int t=trust(c,p.hero);
        if(t<=-6)return WarCouncil.side(p.faction)&&!c.compact.absent(c,p.hero)?"有旧怨，该国提案减 5 点。":"";
        if(p.faction==AMBER)return "";
        if(t<0)return "赔礼可挽回 3 点交情，每 56 天一次。";
        if(t<4)return "交情达到 4 点可当面闲坐。";
        if(t<6&&!companion(c,5))return "交情达到 6 点可看清四种说法的偏好。";
        if(t>=14&&p.faction==c.career.realm)return "过命的交情，请援只需 1 点威望。";
        if(p.faction==CROWN)return t<14?"交情达到 14 点后，请援只需 1 点威望。":"";
        if(t<9)return "交情达到 9 点可商借银钱。";
        return t<14?"交情达到 14 点可借 240 银。同国请援只需 1 点威望。":"过命的交情，可商借 240 银。";
    }
    private static String quote(int hero,String speech){return speech.isBlank()?"":LORDS[hero]+"：“"+speech+"”";}
    static String intervention(int who){return who<0?"":Stories.name(who)+"：“"+line("旅伴",who)+"”";}
    private static String stock(Campaign c,int id){
        return c.cargo[Audience.good(id)]<supplies(id)?"还需备齐"+suppliesName(id):"";
    }
    // Read receipts from earlier campaigns without changing their stored text or quoted replies.
    private static String shownReceipt(String receipt){
        if(!receipt.contains(" · "))return receipt;
        String[] fields=receipt.split(" · ");
        for(int i=0;i<fields.length;i++){
            String field=fields[i];
            if(field.startsWith("信 "))field="守信"+field.substring(1);
            if(field.startsWith("交情 ")||field.startsWith("守信 ")||field.startsWith("本国猜忌 "))field+=" 点";
            if(field.endsWith("/50"))field="谈判分 "+field.substring(0,field.length()-3)+" 点（50 点达标）";
            fields[i]=field;
        }
        return String.join("，",fields);
    }
    private static void main(Campaign c,Party p,Deal d,int how,Folio f){
        int id=p.hero,t=trust(c,id);String why=gate(c,p,how);
        String greet=c.relations.goodwill(c,id);
        boolean recent=!d.reply.isBlank()&&d.replyTime<=c.time&&c.time-d.replyTime<PER_DAY;
        if(recent){
            if(d.mode!=FACE||how!=FACE)f.line(LORDS[id]+(d.mode==FACE?"上次见面时说：“":"的信：“")+d.reply+"”");
            else f.line(quote(id,d.reply));
            f.line(d.witness);
        }else if(how==FACE&&!greet.isBlank())f.line(quote(id,greet));
        if(!d.receipt.isEmpty())f.line("第 "+(d.replyTime/PER_DAY+1)+" 日，"+shownReceipt(d.receipt));
        if(c.day()<d.next)f.line("第 "+d.next+" 日可再商量。");
        f.line("性格为"+trait(id)+"。");
        boolean known=false;
        for(int i=0;i<REASON.length;i++)if(c.relations.learned(c,id,i)){
            if(!known)f.line("说法对谈判分的影响");
            known=true;
            f.line(BookRows.line("谈"+REASON[i],delta(c.relations.preference(c,id,i)).strip()+" 点"));
        }
        if(!known)f.line("还摸不准对方的偏好。");
        if(t<6&&companion(c,5)&&d.known!=15)f.line(Stories.name(5)+"同行，能看清对方的偏好。");
        if(why.isEmpty()&&how!=ENEMY&&d.loan==0)f.line(next(c,p));
        if(!why.isEmpty())f.line(why);
        if(how==ENEMY)f.line(risks(c,p,how));
        if(d.loan>0){
            f.line(BookRows.line("尚欠",d.loan+" 银")).line(d.due<0?"借款已逾期。":"请在第 "+d.due+" 日结束前还清。");
            boolean relay=c.compact.absent(c,id)&&post(c);
            if(c.compact.absent(c,id)&&!relay)f.line("可在安全的友方城镇由驿站代还");
            f.add(REPAY,relay?"驿站代还 "+d.loan+" 银":player("还钱"),"归还 "+d.loan+" 银，不收利息。"+risks(c,p,how),
                !relay&&!why.isEmpty()?why:missing(c,d.loan+(relay?0:postage(how))));
        }
        if(c.relations.currentPledge(c,id)){
            f.line("承诺在"+c.relations.promise(id)+"。");
            if(d.pledge==SUPPLY)f.add(DELIVER,"交付"+suppliesName(id),"履行承诺。"+(t<12?"交情 +1 点。":"")+
                (c.relations.credit<4&&c.honour.value(c,Honour.WORD)<20?"守信最多 +1 点。":"")+risks(c,p,how),
                !why.isEmpty()?why:stock(c,id));
        }
        if(t<0){
            String repair=!why.isEmpty()?why:Folio.delay(c,d.sorry+56);
            if(coins(id))f.add(COIN,"赔礼（120 银）",player("赔礼")+"\n交情 +3 点，每 56 天一次。"+risks(c,p,how),
                !repair.isEmpty()?repair:missing(c,120+postage(how)));
            f.add(APOLOGY_GOODS,"赔礼（"+suppliesName(id)+"）",player("赔礼")+"\n交情 +3 点，每 56 天一次。"+risks(c,p,how),
                !repair.isEmpty()?repair:stock(c,id));
        }
        if(t<=-6)return;
        if(how==FACE&&p.faction!=AMBER)f.add(VISIT,player("闲坐"),"闲坐片刻，交情 +1 点，最多升至 12 点。每 14 天一次。",
             t<4?"交情须达 4 点":t>=12?"旧交已深，须并肩作战":Folio.delay(c,d.visit+14));
        for(int s=PASS;s<=RECRUIT;s++)if(offers(c,p,s,how)){
            String label=s==MEDIATE?"请你替我说和":s==LOAN?"借钱 "+loan(c,id)+" 银":player(SUBJECTS[s]).replace("{天}","十四");
            f.add(s,label,detail(c,p,s),ask(c,p,s,how,-1));
        }
    }
    private static void choices(Campaign c,Party p,Deal d,Folio f){
        int id=p.hero,how=d.channel;
        if(d.subject==MEDIATE&&d.other<0){
            f.line("请他替你向谁说和？");
            for(int i:candidates(c,p))f.add(i+1,approach(c,p,MEDIATE,i),LORDS[i]+
                (p.faction==lord(c,i).faction?"（同僚）":"（旧识）")+"，交情 "+trust(c,i)+" 点。",ask(c,p,MEDIATE,how,i));
            return;
        }
        if(d.appeal<0){
            if(d.subject==RECRUIT)f.line(quote(id,line("招揽",id))).line("你：“"+approach(c,p,RECRUIT,-1)+"”");
            else{
                f.line("你：“"+approach(c,p,d.subject,d.other)+"”");
                if(how==FACE&&d.subject>=MEDIATE){
                    boolean again=d.subject==LOAN&&d.paidLoanDay>0&&c.day()-d.paidLoanDay<28;
                    f.line(quote(id,again?line("续借",LIKES[id]):line("接话",LIKES[id],d.subject-MEDIATE)));
                }
            }
            Ground base=ground(c,p,d.subject,how);
            f.line(detail(c,p,d.subject)).line(BookRows.line("谈判底分",base.total()+" 点"));
            f.line("达到 50 点可谈成，35 至 49 点可还价。低于 35 点会谈崩。");
            f.line(practice(c,d));
            base.explain(f);
            f.line("谈成后 "+cooldown(d.subject,true)+" 天可再议。谈崩须等 "+cooldown(d.subject,false)+" 天。");
            for(int a=0;a<4;a++){
                if(a==MIGHT&&how!=FACE)continue;
                boolean known=c.relations.learned(c,id,a);
                String points=known?score(c,p,d.subject,a,how)+" 点":"未知";
                String hint="谈"+REASON[a]+"，谈判分"+(known?" ":"")+points+"，达标需 50 点。"+(a==GAIN?"添 60 银，谈崩不收。":"")+approachCost(c,p,d,a,known);
                f.add(REASON_START+a,player(REASON[a]),hint+costLine(c,p,d,a,0),condition(c,p,d,a,0));
            }
            return;
        }
        int base=score(c,p,d.subject,d.appeal,how),value=base+(d.terms==PROMISE?15:5*d.terms);
        f.line("你：“"+player(REASON[d.appeal])+"”");
        if(how==FACE&&c.relations.preference(c,id,d.appeal)>=20)f.line(quote(id,approval(c,id)));
        f.line(detail(c,p,d.subject)).line(BookRows.line("谈"+REASON[d.appeal]+"后的谈判分",value+" 点")).line("达标需 50 点。");
        f.line(practice(c,d));
        if(d.subject==RECRUIT&&value>=50){
            if(d.terms==PROMISE)f.line("你：“"+pledge(c,p,d)+"”");
            int cost=charge(c,p,d,d.appeal,d.terms);
            f.line(BookRows.line("合计应付",cost+" 银")).line(LORDS[id]+"带 "+p.count+" 人归入"+c.country(CROWN)+"。");
            String pledge=d.terms==PROMISE?promiseTerms(c,p,d):
                d.pledge!=0&&d.realm!=CROWN?"旧承诺解除。":"";
            int gain=Math.min(2,20-trust(c,id));
            f.add(SIGN,"接纳效忠（"+cost+" 银）",detail(c,p,d.subject)+(gain>0?"交情 +"+gain+" 点。":"")+
                reminder(c,p,d)+pledge,condition(c,p,d,d.appeal,d.terms));
        }else if(base>=35&&base<50){
            f.line(quote(id,line(how==FACE?"当面":"书信",id,0)));
            int n=(54-base)/5;
            if(coins(id)&&(d.subject!=LOAN||charge(c,p,d,d.appeal,n)<loan(c,id)))
                f.add(EXTRA+n-1,player("补银").replace("{银}",""+extra(c,n)),
                "谈判分 +"+n*5+" 点。"+(n>1&&companion(c,4)?Stories.name(4)+"省下 60 银。":"")+
                costLine(c,p,d,d.appeal,n)+reminder(c,p,d),condition(c,p,d,d.appeal,n));
            f.add(WORD,pledge(c,p,d),"谈判分 +15 点。"+promiseTerms(c,p,d)+costLine(c,p,d,d.appeal,PROMISE)+
                reminder(c,p,d),condition(c,p,d,d.appeal,PROMISE));
        }else f.line("形势有变，须重新商量");
    }
    private static boolean current(Campaign c,Party p,Deal d,int how){
        return d.subject>0&&d.day==c.day()&&how>0&&d.channel==how&&d.side==p.faction&&
            d.banner==c.career.realm&&!c.compact.absent(c,p.hero);
    }
    private static int inheritance(Campaign c,Party p){
        int seats=0;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(s.lord==p.hero&&s.faction==p.faction)seats=seats*257+i+1;
        }
        boolean ruler=WarCouncil.side(p.faction)&&c.war.nations[p.faction].ruler==p.hero;
        int heir=seats!=0||ruler?Audience.heir(c,p):-1;
        return Objects.hash(c.here,p.count,fee(c,p.hero),seats,ruler,heir);
    }
    /** The seal covers what will be charged and what this reply actually does.
     * In particular a hidden preference or an undisclosed change of liege can
     * alter the outcome even when the button and its visible price are equal. */
    private static int terms(Campaign c,Party p,Deal d,boolean live,int action){
        if(!live)return switch(action){
            case REPAY -> Objects.hash(d.treasury(c),d.due,d.loan);
            case DELIVER -> {
                int site=closest(c,p.x,p.y,p.faction,false);
                int stock=site<0?0:Math.min(c.sites.get(site).space(Audience.good(p.hero)),supplies(p.hero));
                yield Objects.hash(site,stock,d.until,d.supplySide(c),c.relations.credit<4);
            }
            case RECRUIT -> inheritance(c,p);
            default -> 0;
        };
        if(action==LEAVE)return 0;
        if(d.subject==MEDIATE&&d.other<0)return lord(c,action-1).faction;
        int claim=d.appeal<0?action-REASON_START:d.appeal;
        int n=action==SIGN?d.terms:action==WORD?PROMISE:action>=EXTRA?action-EXTRA+1:0;
        int result=score(c,p,d.subject,claim,d.channel);
        int subject=switch(d.subject){
            case RECRUIT -> inheritance(c,p);
            case MEDIATE -> {
                Party q=lord(c,d.other);
                yield Objects.hash(d.other,trust(c,d.other),q==null?-1:q.faction);
            }
            case LOAN -> loan(c,p.hero);
            default -> 0;
        };
        return Objects.hash(subject,gain(c,d,true),gain(c,d,false),d.subject,claim,n,result,c.relations.preference(c,p.hero,claim),
            charge(c,p,d,claim,n),n==PROMISE?period(c,p,d.subject):0);
    }
    static Sheet page(Campaign c,int id){
        Party p=lord(c,id);if(p==null)return null;
        Deal d=c.relations.ties[id];int how=channel(c,p);
        boolean live=current(c,p,d,how);
        String subject=live?SUBJECTS[d.subject]:how==ENEMY?"敌国书信":how==FACE?"当面相商":how==LETTER?"驿骑传书":"往来";
        int v=Objects.hash(d.revision,c.audience.bonds[id].revision,trust(c,id),how,p.faction,c.career.realm,c.day());
        Folio f=new Folio(HALL+id,v,LORDS[id]+"（"+subject+"）",c.country(p.faction)+"，"+standing(trust(c,id))+
            "（交情 "+trust(c,id)+" 点）",-1,p.faction,how==FACE?8+id:-1);
        if(live){choices(c,p,d,f);f.add(LEAVE,player("作罢"),"返回上页，不收银币，也不算失约。");}
        else main(c,p,d,how,f);
        return quoted(f,action->terms(c,p,d,live,action));
    }
    private static void start(Campaign c,Party p,int subject,int how){
        Deal d=c.relations.ties[p.hero];d.reset();
        d.subject=subject;d.side=p.faction;d.banner=c.career.realm;d.channel=how;d.day=c.day();
    }
    static void beginRecruit(Campaign c,Party p){
        int how=channel(c,p);String block=ask(c,p,RECRUIT,how,-1);
        if(!block.isBlank()){c.message=block;return;}
        Deal d=c.relations.ties[p.hero];
        if(!current(c,p,d,how))start(c,p,RECRUIT,how);
        c.message="请在人物簿与"+LORDS[p.hero]+"交涉，谈妥后才能宣誓。";
    }
    private static String approval(Campaign c,int id){
        boolean clean=c.compact.kept>0&&c.compact.broken==0&&c.relations.debit==0;
        boolean special=switch(id){case 1,4,11,12->clean;case 14->c.troops[3]>=5;default->false;};
        return line("对路",id,special?1:0);
    }
    private static void finish(Campaign c,Party p,int how,String title,String reply,int who,Movement before){
        Deal d=c.relations.ties[p.hero];
        d.mode=how;d.reply=reply;d.replyTime=c.time;d.witness=intervention(who);
        String effects=before.result(c,p.hero);
        d.receipt=title+(d.subject==MEDIATE&&!effects.isBlank()?"。中间人"+LORDS[p.hero]:"")+effects+"。";
        d.reset();
        String report=quote(p.hero,reply)+(d.witness.isBlank()?"":"\n"+d.witness);
        Folio.reply(c,p.faction,c.here,d.receipt,report);
    }
    private static void resolve(Campaign c,Party p,Deal d,boolean success){
        int id=p.hero,s=d.subject,how=d.channel,a=d.appeal,other=d.other;
        int scoreBeforeChanges=score(c,p,s,a,how)+(d.terms==PROMISE?15:5*d.terms);
        int pref=c.relations.preference(c,id,a),cost=success?charge(c,p,d,a,d.terms):postage(how);
        String result=success?"谈妥":"未谈妥";
        String reply=line(how==FACE?"当面":"书信",id,success?1:2);
        int helper=-1;
        Movement before=Movement.at(c,id);
        mail(c,p,how);
        d.next=c.day()+cooldown(s,success);
        if(success){
            c.gold-=cost-postage(how)-(s==RECRUIT?fee(c,id):0);
            if(how==FACE&&pref>=20&&d.terms==0&&s!=RECRUIT)reply=approval(c,id)+reply;
            if(d.terms==PROMISE){
                d.pledge=delivery(c,p,s)?SUPPLY:PEACEFUL;
                d.until=c.day()+period(c,p,s);d.realm=s==RECRUIT?CROWN:p.faction;
                if(companion(c,6))helper=6;
            }else if(d.terms>=2&&companion(c,4))helper=4;
            else if(a==MIGHT&&how==FACE&&companion(c,3))helper=3;
            switch(s){
                case PASS->{
                    int[] pass=c.compact.decrees.pass;
                    pass[p.faction]=Math.max(pass[p.faction],c.day()+14);
                    result="借道至第 "+pass[p.faction]+" 日";
                }
                case MEDIATE->{
                    adjust(c,other,Math.min(3,-trust(c,other)));adjust(c,id,-1);
                    result="与"+LORDS[other]+"的交情升至 "+trust(c,other)+" 点";
                    reply=line("说和成",LIKES[id]);
                }
                case TRUCE->{
                    c.relations.advocate(c,p.faction,28);
                    c.war.boost(c,p.faction,WarCouncil.PEACE,10,28);
                    result="推动求和，28 天内和议接受值 +10 点";
                }
                case LOAN->{
                    d.paidLoanDay=0;d.loan=loan(c,id);d.bank=p.faction;d.due=c.day()+28;
                    c.war.nations[d.bank].treasury-=d.loan;c.gold+=d.loan;
                    result="借得 "+d.loan+" 银，第 "+d.due+" 日到期";
                }
                case RECRUIT->{
                    c.audience.admit(c,p);
                    result=LORDS[id]+"宣誓效忠"+c.country(CROWN);
                    if(d.pledge!=0&&d.realm!=CROWN){d.pledge=d.until=0;d.realm=-1;result+="，旧承诺解除";}
                }
            }
            if(a==MIGHT&&pref<20)adjust(c,id,-1);
        }else if(pref<0){
            adjust(c,id,-1);
            if(how==FACE)reply=line("犯忌",id)+reply;
        }
        int credit=gain(c,d,success);
        if(credit>0){
            c.professions.negotiated(c,credit,how);
            if(d.practice==null)d.practice=new int[Deal.CREDITS];
            d.practice[slot(d,success)]=c.day();
        }
        finish(c,p,how,SUBJECTS[s]+"，"+result+"。谈判分 "+scoreBeforeChanges+" 点，达标需 50 点"+
            (cost>0?"，"+(success?"共付 ":"邮资 ")+cost+" 银":"")+(success&&s==LOAN?"，实得 "+(d.loan-cost)+" 银":""),reply,helper,before);
    }
    static void choose(Campaign c,int id,int action){
        Party p=lord(c,id);if(p==null)return;
        Deal d=c.relations.ties[id];int how=channel(c,p);
        if(current(c,p,d,how)){
            if(action==LEAVE){d.reset();return;}
            if(d.subject==MEDIATE&&d.other<0){d.other=action-1;d.revision++;return;}
            if(action==SIGN){resolve(c,p,d,true);return;}
            if(d.appeal<0){
                d.appeal=action-REASON_START;d.known|=1<<d.appeal;
                int result=score(c,p,d.subject,d.appeal,how);
                d.revision++;
                if(result<35)resolve(c,p,d,false);
                else if(result>=50&&d.subject!=RECRUIT)resolve(c,p,d,true);
                else c.message="与"+LORDS[id]+"交涉，谈判分 "+result+" 点。"+(result<50?"未达 50 点，可以还价。":"已达 50 点，等待签字。");
                return;
            }
            d.terms=action==WORD?PROMISE:action-EXTRA+1;
            d.revision++;
            if(d.subject!=RECRUIT)resolve(c,p,d,true);
            return;
        }
        if(action>=PASS&&action<=RECRUIT){start(c,p,action,how);return;}
        Movement before=Movement.at(c,id);
        mail(c,p,how);
        switch(action){
            case REPAY->{
                boolean late=d.due<0;
                c.gold-=d.loan;c.war.nations[d.treasury(c)].treasury+=d.loan;
                String receipt="偿清 "+d.loan+" 银";
                d.paidLoanDay=!late&&c.day()<=d.due?Math.max(0,d.due-28):0;
                d.loan=d.due=0;d.bank=-1;
                if(how==0){d.reset();d.reply=d.witness="";d.replyTime=c.time;d.receipt=receipt+"，已托驿站转交。";c.note(d.receipt);}
                else finish(c,p,how,receipt+(how==ENEMY?"，邮资 12 银":""),line("还钱",LIKES[id],late?1:0),-1,before);
            }
            case VISIT->{
                adjust(c,id,1);d.visit=c.day();
                String greeting=c.relations.goodwill(c,id);
                if(greeting.isBlank())greeting=c.audience.scene(c,id).speech();
                finish(c,p,how,"闲坐",greeting,-1,before);
            }
            case COIN,APOLOGY_GOODS->{
                if(action==COIN)c.gold-=120;
                else c.cargo[Audience.good(id)]-=supplies(id);
                adjust(c,id,3);d.sorry=c.day();
                String paid=action==COIN?"120 银":suppliesName(id);
                finish(c,p,how,"赔礼，送出 "+paid+(how==ENEMY?"，邮资 12 银":""),line("赔礼",LIKES[id]),-1,before);
            }
            case DELIVER->{
                c.cargo[Audience.good(id)]-=supplies(id);
                int site=closest(c,p.x,p.y,p.faction,false);
                if(site>=0){
                    Site s=c.sites.get(site);int good=Audience.good(id);
                    s.stock[good]+=Math.min(s.space(good),supplies(id));
                }
                c.relations.settle(c,id,true,before,how);
            }
        }
    }
}
