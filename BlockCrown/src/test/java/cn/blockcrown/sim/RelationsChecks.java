package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.HashSet;
import java.lang.reflect.Method;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Negotiation.*;
import static cn.blockcrown.sim.Relations.*;
import static cn.blockcrown.sim.ServiceSteps.choice;

/** Campaign-side negotiation paths. Resolve through the same signed actions
 * as the client, including replay, save/reload and a live change of flags. */
public final class RelationsChecks {
    private static int checks,saves,presses;
    private static Object gson;
    private static Method encode,decode;
    private static void ok(boolean pass,String why){
        checks++;if(!pass)throw new AssertionError(why);
    }
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748L);c.renown=60;c.gold=1800;
        Arrays.fill(c.cargo,14);return c;
    }
    private static Campaign visit(int id,int trust){
        Campaign c=fresh();Party p=lord(c,id);
        c.career.realm=p.faction;c.career.rank=3;
        c.audience.bonds[id].trust=trust;
        p.x=c.x;p.y=c.y;p.count=17;
        return c;
    }
    private static Campaign war(){
        Campaign c=fresh();c.career.realm=CROWN;c.career.rank=7;
        c.sites.get(0).faction=CROWN;c.sites.get(0).lord=HOLDER;
        c.domain.war(CROWN,2,true);
        return c;
    }
    private static String state(Campaign c){
        try{return gson==null?"":(String)encode.invoke(gson,c);}
        catch(Exception ex){throw new AssertionError(ex);}
    }
    private static Campaign reload(Campaign c){
        if(gson==null)return c;
        try{
            String text=state(c);
            Campaign copy=(Campaign)decode.invoke(gson,text,Campaign.class);
            ok(copy.relations.valid(copy),"invalid saved relations "+c.message);
            ok(state(copy).equals(text),"reload mismatch "+c.message);
            saves++;return copy;
        }catch(Exception ex){throw new AssertionError(ex);}
    }
    private static boolean has(Campaign c,int id,int act){
        var sheet=Council.page(c,id);
        return sheet!=null&&Arrays.stream(sheet.options()).anyMatch(o->(o.packet()&31)==act&&o.available());
    }
    private static void press(Campaign c,int id,int act){
        int old=choice(c,id,act).packet();
        ServiceSteps.pick(c,id,act);
        ok(c.relations.valid(c),"state after "+id+"/"+act+" "+c.message);
        var sheet=Council.page(c,id);
        ok(sheet==null||Arrays.stream(sheet.options()).noneMatch(o->o.packet()==old),"action remained live "+id+"/"+act);
        presses++;
    }
    private static void inspect(Campaign c,int id){
        String before=state(c);var sheet=Council.page(c,id);ok(sheet!=null,"missing "+id);
        var seen=new HashSet<Integer>();
        for(var o:sheet.options()){
            ok(seen.add(o.packet()&31)&&o.packet()>=0,"duplicate or negative signature "+id);
            ok(!o.label().isBlank()&&!(o.label()+o.hint()+o.blocked()).contains("{"),"unbound option "+o);
        }
        for(String line:sheet.lines())ok(!line.contains("{")&&!line.contains("null"),"bad line "+line);
        ok(before.equals(state(c)),"reading a sheet changed the campaign "+id);
    }
    private static void voices(){
        ok(ParleyText.count()>=230,"missing dialogue");
        for(int i=0;i<16;i++){
            var c=visit(i,3);
            ok(c.relations.preference(c,i,LIKES[i])==20&&c.relations.preference(c,i,HATES[i])==-15,"preferences");
            ok(!c.relations.learned(c,i,0)&&c.relations.personality(c,i).equals("还摸不准"),"revealed early");
            var peer=c.audience.scene(c,i);
            ok(!peer.title().contains(" · "),"unlabeled audience header");
            for(int n:new int[]{-9,-2,0,5,9,14,20}){
                c.audience.bonds[i].trust=n;
                inspect(c,HALL+i);
                ok(c.relations.goodwill(c,i).isEmpty()==(n> -6&&n<9),"lord "+i);
                ok(c.relations.learned(c,i,3)==(n>=6),"learning");
                var sheet=Council.page(c,HALL+i);
                String page=String.join("\n",sheet.lines());
                ok(!page.contains(" · ")&&sheet.subtitle().contains("交情 "+n+" 点"),"unlabeled audience result");
                ok((n>=6)==page.contains("说法对谈判分的影响"),"premature preference");
                if(n>=6)for(int claim=0;claim<4;claim++)
                    ok(page.contains(BookRows.line("谈"+REASON[claim],delta(c.relations.preference(c,i,claim)).strip()+" 点")),"wrong preference score");
            }
            Party p=lord(c,i);c.audience.battle(c,p,true,-1);
            ok(c.audience.bonds[i].trust==18&&c.audience.bonds[i].memory.equals(ParleyText.line("战败",Strategy.type(i))),"defeat memory "+i);
            c.audience.battle(c,p,false,-1);ok(c.audience.bonds[i].trust==18,"win malus "+i);
            for(int col=0;col<5;col++)ok(!ParleyText.line("阵前",i,col).isEmpty(),"field reply "+i);
        }
    }
    private static void friends(){
        Campaign c=visit(2,-8);
        ok(c.relations.proposal(c,1)==-5&&!has(c,802,MEDIATE)&&!has(c,802,LOAN),"enmity");
        int gold=c.gold;
        press(c,802,COIN);ok(c.gold==gold-120&&trust(c,2)==-5&&c.relations.proposal(c,1)==0,"apology");
        ok(!has(c,802,COIN),"rapid apologies");
        c.relations.day(c);c.time+=28*PER_DAY;c.relations.day(c);
        ok(trust(c,2)==-4,"cooling off");
        c=visit(4,-1);ok(!has(c,804,COIN)&&has(c,804,APOLOGY_GOODS),"refuses coins");
        int n=c.cargo[Audience.good(4)];press(c,804,APOLOGY_GOODS);
        ok(trust(c,4)==2&&c.cargo[Audience.good(4)]==n-supplies(4),"double issue");
        c=visit(2,11);press(c,802,VISIT);
        ok(trust(c,2)==12&&!has(c,802,VISIT),"visits capped");
        c=visit(2,13);ok(Audience.assistCost(c,lord(c,2))==2,"ordinary aid");
        adjust(c,2,1);ok(Audience.assistCost(c,lord(c,2))==1,"trusted aid");
        c=visit(2,12);c.audience.bonds[10].trust=-2;
        press(c,802,MEDIATE);inspect(c,802);press(c,802,11);press(c,802,REASON_START+FRIEND);
        ok(trust(c,10)==0&&trust(c,2)==11,"old friend mediation capped");
        c=visit(12,9);lord(c,12).faction=AMBER;c.audience.bonds[13].trust=-3;
        inspect(c,812);ok(!has(c,812,LOAN)&&!has(c,812,TRUCE)&&!has(c,812,VISIT),"amber restrictions");
    }
    private static int skill(Campaign c){return c.professions.points(Professions.PARLEY);}
    private static String words(Campaign c,int who){return String.join("\n",Council.page(c,HALL+who).lines());}
    private static Campaign borrowed(Campaign c,int elapsed,int amount,boolean again){
        c.time+=elapsed*PER_DAY;c.relations.day(c);
        int silver=c.gold,bank=c.war.nations[1].treasury,old=skill(c),on=c.day();
        var d=c.relations.ties[2];
        int credited=d.practice==null?0:d.practice[4];
        press(c,802,LOAN);inspect(c,802);
        String lines=words(c,2);
        ok(lines.contains(again?ParleyText.line("续借",0):ParleyText.line("接话",0,2))&&
            !lines.contains(again?ParleyText.line("接话",0,2):ParleyText.line("续借",0)),"loan response "+lines);
        ok(lines.contains(amount>0?"谈成后交涉增加 "+amount+" 点":
            "第 "+(credited+28)+" 日后再谈此事，才增加交涉"),"credit preview "+lines);
        c=reload(c);
        int packet=choice(c,802,REASON_START+FRIEND).packet();
        press(c,802,REASON_START+FRIEND);c.command("council",802,packet);
        d=c.relations.ties[2];
        ok(skill(c)==old+amount&&d.loan==240&&d.due==on+28&&d.next==on+7&&d.paidLoanDay==0&&
            c.gold==silver+240&&c.war.nations[1].treasury==bank-240,"wrong repeat credit "+elapsed);
        press(c,802,REPAY);
        ok(d.paidLoanDay==on&&d.due==0&&c.gold==silver&&c.war.nations[1].treasury==bank&&
            d.practice[4]==(amount>0?on:credited)&&!has(c,802,LOAN),"repayment moved credit deadline");
        return reload(c);
    }
    private static void practice(){
        Campaign c=visit(2,14);c.war.nations[1].treasury=600;
        ok(c.relations.ties[2].practice==null,"unmet negotiator allocated history");
        c=borrowed(c,0,4,false);
        for(int gap:new int[]{7,27,28,55,56}){
            Campaign fresh=visit(2,14);fresh.war.nations[1].treasury=600;
            borrowed(borrowed(fresh,0,4,false),gap,gap<28?0:gap<56?2:4,gap<28);
        }
        // Borrow again on day 8 and day 29. The second loan affects speech
        // immediately but cannot postpone the first eligible half-credit.
        c=borrowed(c,7,0,true);c=borrowed(c,21,2,true);c=borrowed(c,56,4,false);
        ok(skill(c)==10,"ignored loans restarted the 28-day clock");
        for(int who:new int[]{0,1,2,3}){
            Campaign hearing=visit(who,14);hearing.renown=90;
            hearing.war.nations[hearing.career.realm].treasury=900;
            if(LIKES[who]==MIGHT)hearing.roster.recruit(hearing,0,20-hearing.count(),0,"青禾村");
            int address=HALL+who;
            press(hearing,address,LOAN);press(hearing,address,REASON_START+LIKES[who]);press(hearing,address,REPAY);
            hearing=reload(hearing);hearing.time+=7*PER_DAY;hearing.relations.day(hearing);
            press(hearing,address,LOAN);
            ok(words(hearing,who).contains(ParleyText.line("续借",LIKES[who]))&&
                !words(hearing,who).contains(ParleyText.line("接话",LIKES[who],2)),"wrong lender "+who);
        }

        // An address is personal. Switching arguments or ending and
        // reopening the request cannot circumvent the same-person window.
        c=visit(2,14);c.war.nations[1].treasury=800;
        c=borrowed(c,0,4,false);c.time+=7*PER_DAY;c.relations.day(c);
        press(c,802,LOAN);press(c,802,LEAVE);
        ok(skill(c)==4&&c.relations.ties[2].paidLoanDay==1,"cancel changed memory");
        var p=lord(c,2);p.x=c.x+70;p.y=c.y;
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        ok(channel(c,p)==LETTER,"expected letter");
        press(c,802,LOAN);
        ok(!words(c,2).contains(ParleyText.line("续借",0))&&words(c,2).contains("第 29 日后"),"borrower greeted by mail");
        press(c,802,REASON_START+FRIEND);press(c,802,REPAY);
        ok(skill(c)==4,"channel switch bypassed same matter");

        c=visit(2,14);c.audience.bonds[10].trust=-8;c.audience.bonds[3].trust=-8;
        for(int who:new int[]{10,3,10}){
            int prior=skill(c);
            press(c,802,MEDIATE);press(c,802,who+1);
            press(c,802,REASON_START+FRIEND);
            ok(skill(c)==prior+(prior<8?4:0),"mixed mediation addresses "+who);
            c=reload(c);c.time+=7*PER_DAY;c.relations.day(c);
        }
        c.war.nations[1].treasury=800;
        press(c,802,LOAN);press(c,802,REASON_START+FRIEND);
        ok(skill(c)==12,"loan confused with mediation");

        c=visit(2,13);c.renown=0;c.war.nations[1].treasury=800;
        c.roster.recruit(c,0,20-c.count(),0,"青禾村");
        for(int wanted:new int[]{1,1,2}){
            press(c,802,LOAN);
            ok(score(c,lord(c,2),LOAN,MIGHT,FACE)<35,"failure no longer deterministic");
            press(c,802,REASON_START+MIGHT);
            ok(c.relations.debt(2)==0&&skill(c)==wanted&&c.relations.ties[2].next==c.day()+14,
                "failed repeat gave credit or reset contract");
            c=reload(c);c.time+=14*PER_DAY;c.relations.day(c);
        }
        c.renown=60;press(c,802,LOAN);press(c,802,REASON_START+FRIEND);
        ok(skill(c)==6&&c.relations.debt(2)>0,"failure suppressed first agreement");

        c=visit(2,14);c.renown=120;
        for(int who:new int[]{2,5,9}){
            var speaker=lord(c,who);speaker.x=c.x;speaker.y=c.y;
            c.audience.bonds[who].trust=14;c.war.nations[speaker.faction].treasury=900;
            int prior=skill(c),gain=Math.min(4,6-prior);
            press(c,HALL+who,LOAN);
            ok(words(c,who).contains(gain==0?"第 2 日后":"谈成后交涉增加 "+gain+" 点"),"daily cap preview");
            press(c,HALL+who,REASON_START+FRIEND);press(c,HALL+who,REPAY);
            ok(skill(c)==prior+gain,"daily cap applied after date award");
        }
        ok(c.relations.ties[9].practice==null,"no credit consumed a date");
        c.time+=7*PER_DAY;c.relations.day(c);press(c,809,LOAN);press(c,809,REASON_START+FRIEND);
        ok(skill(c)==10,"different lord blocked by prior daily cap");
        var d=c.relations.ties[9];d.practice=new int[1];ok(!c.relations.valid(c),"short history accepted");
        d.practice=new int[40];d.practice[0]=c.day()+1;ok(!c.relations.valid(c),"future award accepted");
        d.practice[0]=-1;ok(!c.relations.valid(c),"negative award accepted");
        d.practice=null;d.paidLoanDay=c.day()+1;ok(!c.relations.valid(c),"future loan accepted");
    }
    private static void loans(){
        Campaign c=visit(2,14);
        int reserve=c.war.nations[1].treasury=480;int gold=c.gold;
        press(c,802,LOAN);inspect(c,802);
        c=reload(c);press(c,802,REASON_START+FRIEND);
        ok(c.gold==gold+240&&c.relations.debt(2)==240&&c.war.nations[1].treasury==reserve-240,"bank debit");
        ok(!has(c,802,LOAN),"borrow twice");
        c.time+=28*PER_DAY;c.relations.day(c);ok(!c.relations.overdue(2),"last day");
        c.time+=PER_DAY;c.relations.day(c);int t=trust(c,2);
        c=reload(c);c.relations.day(c);
        ok(c.relations.overdue(2)&&t==10&&trust(c,2)==t&&c.career.debts==0&&c.relations.debit==2,"penalty applied more than once");
        ok(!has(c,802,TRUCE),"debtor asked again");
        c.compact.detain(c,2,3,28);
        c.setFoot(Realm.PLACES[17].bx(),Realm.PLACES[17].bz(),true);
        press(c,802,REPAY);
        ok(c.gold==gold&&c.war.nations[1].treasury==reserve&&c.relations.debt(2)==0,"repay through a town");
        ok(c.relations.ties[2].paidLoanDay==0,"overdue payment marked timely");
        c=visit(2,9);c.war.nations[1].treasury=239;
        ok(!has(c,802,LOAN),"loan would deplete reserve");
        c.war.nations[1].treasury=240;press(c,802,LOAN);press(c,802,REASON_START+FRIEND);
        ok(c.relations.debt(2)==120,"small loan");press(c,802,REPAY);
        ok(c.war.nations[1].treasury==240&&trust(c,2)==9&&c.relations.debit==0,"timely repayment");
        c=visit(2,9);c.renown=90;
        for(int id:new int[]{2,5,7}){
            var p=lord(c,id);p.x=c.x;p.y=c.y;c.career.realm=p.faction;
            c.audience.bonds[id].trust=9;
            if(id==7){ok(!has(c,HALL+id,LOAN),"third outstanding loan");break;}
            press(c,HALL+id,LOAN);press(c,HALL+id,REASON_START+FRIEND);
        }
        ok(c.relations.count(true)==2,"loan limit");
    }
    /** The receipt and the signature are independent. A debt still falls due
     * while the creditor is held. Releasing that person cannot replay it. */
    private static void absentSignatories(){
        int id=HALL+2;
        for(int condition:new int[]{0,Compact.PRISON,Compact.EXILE,Compact.RETIRED,Compact.HOUSE}){
            Campaign c=visit(2,14);
            int silver=c.gold,bank=c.war.nations[1].treasury=480;
            press(c,id,LOAN);press(c,id,REASON_START+FRIEND);
            String original=c.relations.ties[2].reply;
            ok(!original.isEmpty()&&c.relations.ties[2].mode==FACE,"missing signature before absence");
            c.time+=28*PER_DAY;c.relations.day(c);
            if(condition==Compact.PRISON)c.compact.detain(c,2,3,28);
            else if(condition!=0)c.compact.absentUntil(c,2,condition,28);
            else {c.here=-1;c.x+=11;} // Away from post and from the lender.
            c=reload(c);
            ok(c.relations.ties[2].reply.equals(original)&&channel(c,lord(c,2))==0,"lost old reply or active channel");
            c.time+=PER_DAY;c.relations.day(c);
            c=reload(c);
            Deal d=c.relations.ties[2];
            String reminder=ParleyText.line("催款",LIKES[2]);
            ok(d.due==-1&&d.loan==240&&d.replyTime==c.time&&trust(c,2)==10&&c.relations.debit==2&&
                !d.receipt.isBlank()&&words(c,2).contains(d.receipt),"missing balance after deadline");
            ok(d.witness.isEmpty()&&c.message.contains(LORDS[2])&&
                c.message.contains(reminder)==(condition==0)&&words(c,2).contains(reminder)==(condition==0),
                "notice attributed to absent creditor "+condition);
            if(condition==0){
                ok(d.mode==LETTER&&d.reply.equals(reminder),"travelling player lost incoming mail");
                continue;
            }
            ok(d.mode==0&&d.reply.isEmpty(),"absent creditor signed a notice");
            int stamp=d.revision;
            c.relations.day(c);
            ok(d.revision==stamp&&trust(c,2)==10&&c.relations.debit==2,"repeated arrears");
            c.setFoot(Realm.PLACES[17].bx(),Realm.PLACES[17].bz(),true);
            press(c,id,REPAY);
            ok(c.gold==silver&&c.war.nations[1].treasury==bank&&d.loan==0&&d.reply.isEmpty(),"silent post repayment");
            c.compact.release(2);c.relations.day(c);
            ok(d.reply.isEmpty()&&d.loan==0&&trust(c,2)==10,"old letter returned after release");
        }
        for(boolean foreign:new boolean[]{false,true}){
            Campaign c=visit(2,9);c.renown=40;
            if(foreign)c.career.realm=0;
            press(c,id,LOAN);press(c,id,REASON_START+RIGHT);press(c,id,WORD);
            Deal signed=c.relations.ties[2];
            ok(signed.pledge==(foreign?PEACEFUL:SUPPLY),"wrong type of promise");
            c.time+=(signed.until-c.day()-1)*PER_DAY;c.compact.detain(c,2,3,28);
            c=reload(c);c.time+=PER_DAY;c.relations.day(c);
            Deal d=c.relations.ties[2];
            ok(d.pledge==0&&d.loan==120&&d.replyTime==c.time&&d.mode==0&&d.reply.isEmpty()&&d.witness.isEmpty()&&
                !d.receipt.isBlank()&&words(c,2).contains(d.receipt)&&
                !c.message.contains(ParleyText.line("承诺",LIKES[2],foreign?0:1)),"absent promisor supplied a voice");
            ok(trust(c,2)==(foreign?10:5)&&c.relations.credit==(foreign?1:0)&&c.relations.debit==(foreign?0:2),
                "absence changed the agreement");
        }
    }
    private static void bargaining(){
        Campaign c=visit(2,9);int id=HALL+2,gold=c.gold;
        c.renown=40;
        press(c,id,LOAN);
        int objection=choice(c,id,REASON_START+FRIEND).packet();
        press(c,id,LEAVE);
        c.command("council",id,objection);
        ok(c.gold==gold&&c.relations.ties[2].next==0&&c.relations.debt(2)==0,"browsing charged");
        press(c,id,LOAN);
        press(c,id,REASON_START+RIGHT);inspect(c,id); // 20 + 18 + 4 + 5 - 10 = 37
        ok(!has(c,id,EXTRA+2)&&has(c,id,WORD),"losing loan offered");
        c=reload(c);press(c,id,WORD);
        Deal d=c.relations.ties[2];
        ok(d.pledge==SUPPLY&&d.until==c.day()+14&&c.gold==gold+120,"supply undertaking");
        int supply=Audience.good(2),stock=c.cargo[supply];press(c,id,DELIVER);
        ok(d.pledge==0&&c.relations.credit==1&&c.cargo[supply]==stock-supplies(2)&&trust(c,2)==10,"physical delivery");
        ok(d.mode==FACE&&d.reply.equals(ParleyText.line("承诺",LIKES[2],0)),"face-to-face delivery lost its voice");
        c=visit(2,9);c.renown=40;press(c,id,LOAN);press(c,id,REASON_START+RIGHT);press(c,id,WORD);
        c.time+=14*PER_DAY;c.relations.day(c);
        ok(trust(c,2)==5&&c.relations.debit==2&&c.relations.ties[2].pledge==0,"broken pledge");
        c=visit(2,14);c.renown=40;press(c,id,LOAN);press(c,id,REASON_START+GAIN);
        int before=c.gold;c.gold=119;
        ok(!has(c,id,EXTRA),"coin limit includes up-front gift");
        c.gold=before;
        ok(choice(c,id,EXTRA).hint().contains("实得 120 银"),"hidden loan proceeds");
        press(c,id,EXTRA);
        ok(c.gold==before+240-60-60,"counteroffer and cost");
        c=visit(2,9);c.renown=40;press(c,id,LOAN);press(c,id,REASON_START+RIGHT);
        int packet=choice(c,id,WORD).packet();
        lord(c,2).faction=5;c.command("council",id,packet);
        ok(c.gold==gold&&c.relations.ties[2].pledge==0,"changed allegiance");
        c=visit(2,9);c.troops[0]=20;press(c,id,LOAN);press(c,id,REASON_START+MIGHT);
        ok(c.relations.ties[2].next==c.day()+14&&trust(c,2)==8&&c.gold==gold&&c.relations.debt(2)==0,"taboo");
        c=visit(2,14);press(c,id,LOAN);
        packet=choice(c,id,REASON_START+FRIEND).packet();
        c.intercept(0);c.encounter=-1;c.command("council",id,packet);
        ok(c.relations.ties[2].subject==0&&c.relations.debt(2)==0,"interrupted petition");
    }
    private static void quoteGuards(){
        Campaign c=war();Party lord=lord(c,1);lord.x=c.x;lord.y=c.y;lord.count=17;
        c.audience.bonds[1].trust=18;c.renown=90;
        for(Site s:c.sites)if(s.lord==1)s.lord=-1;
        press(c,801,RECRUIT);press(c,801,REASON_START+RIGHT);
        int first=choice(c,801,SIGN).packet(),silver=c.gold;
        ok(fee(c,1)==220,"landless before signing");
        c.sites.get(1).lord=1;
        int second=choice(c,801,SIGN).packet();
        ok(fee(c,1)==420&&first!=second,"price changed without a fresh seal");
        c.command("council",801,first);
        ok(lord.faction==0&&c.gold==silver&&c.sites.get(1).lord==1,"charged a superseded price");
        lord.count++;
        c.command("council",801,second);
        ok(lord.faction==0&&c.gold==silver,"changed army");
        int actual=choice(c,801,SIGN).packet();
        c=reload(c);c.gold++;c.renown++;c.audience.bonds[4].trust++;
        ok(choice(c,801,SIGN).packet()==actual,"unrelated purse or bond cancelled an unchanged deal");
        c.command("council",801,actual);
        ok(lord(c,1).faction==CROWN&&c.gold==silver+1-420&&trust(c,1)==20,"reconfirmed price");
        var signed=c.relations.ties[1].receipt;
        ok(signed.contains("420 银")&&signed.contains("交情 +2")&&reload(c).relations.ties[1].receipt.equals(signed),"lost receipt");
        if(gson!=null)try{
            var old=state(c).replace(",\"receipt\":\""+signed+"\"","");
            Campaign earlier=(Campaign)decode.invoke(gson,old,Campaign.class);
            ok(earlier.relations.valid(earlier)&&earlier.relations.ties[1].receipt.isEmpty()&&
                earlier.relations.ties[1].reply.equals(c.relations.ties[1].reply),"legacy replies");
        }catch(Exception e){throw new AssertionError(e);}

        c=visit(2,13);c.war.nations[1].treasury=900;
        press(c,802,LOAN);
        int claim=REASON_START+FRIEND,offer=choice(c,802,claim).packet();
        silver=c.gold;
        c.audience.bonds[2].trust=14;
        c.command("council",802,offer);
        ok(c.gold==silver&&c.relations.debt(2)==0&&c.war.nations[1].treasury==900,"120 became 240");
        int changed=choice(c,802,claim).packet();
        c.war.nations[1].treasury=359;
        c.command("council",802,changed);
        ok(c.gold==silver&&c.war.nations[1].treasury==359&&!has(c,802,claim),"bank reserve");
        c.war.nations[1].treasury=480;
        ok(choice(c,802,claim).packet()==changed,"different reserves still honour the same amount");
        press(c,802,claim);
        ok(c.relations.debt(2)==240&&c.war.nations[1].treasury==240,"resigned loan");

        c=visit(2,9);c.renown=40;press(c,802,LOAN);press(c,802,REASON_START+RIGHT);press(c,802,WORD);
        var d=c.relations.ties[2];String note=c.relations.obligations(2);
        ok(note.startsWith("第 "+d.until+" 日前")&&note.contains(suppliesName(2))&&
            note.contains("第 "+d.due+" 日到期")&&note.contains("120 银"),"double due dates "+note);
        press(c,802,REPAY);
        c=reload(c);
        ok(c.relations.pledged(2)&&c.relations.obligations(2).equals(c.relations.promise(2)),"forgot the earlier obligation");
        press(c,802,DELIVER);
        ok(!c.relations.pledged(2)&&c.relations.obligations(2).isEmpty()&&
            c.relations.ties[2].receipt.contains("交情 +1 点")&&c.relations.ties[2].receipt.contains("守信 +1 点"),"uncredited supplies");

        c=visit(2,13);c.renown=40;press(c,802,LOAN);
        int low=choice(c,802,REASON_START+GAIN).packet();
        silver=c.gold;c.renown=160;
        c.command("council",802,low);
        ok(c.gold==silver&&c.relations.ties[2].appeal<0,"counteroffer turned into an immediate fee");
        c=visit(2,13);c.audience.bonds[10].trust=-4;press(c,802,MEDIATE);press(c,802,11);
        int mediator=choice(c,802,claim).packet();c.audience.bonds[10].trust=-1;
        c.command("council",802,mediator);
        ok(trust(c,10)==-1&&trust(c,2)==13&&c.relations.ties[2].appeal<0,"changed third party");

        c=visit(3,14);c.troops[0]=24;c.renown=250;press(c,803,LOAN);
        var terms=choice(c,803,REASON_START+MIGHT);
        ok(terms.hint().contains("谈成交情 −1 点"),"pressure appeared free");
        var summary=String.join("\n",Council.page(c,803).lines());
        ok(summary.contains(BookRows.line("起算分","20 点"))&&summary.contains(BookRows.line("交情影响","+28 点"))&&
            summary.contains(BookRows.line("声望影响","+25 点"))&&summary.contains(BookRows.line("守信影响","0 点"))&&
            summary.contains(BookRows.line("事项难度","−10 点"))&&summary.contains("35 至 49 点可还价。"),
            "missing negotiation breakdown "+summary);
        press(c,803,REASON_START+MIGHT);
        ok(trust(c,3)==13&&c.relations.ties[3].receipt.contains("交情 −1 点"),"pressure cost hidden");
        c=visit(2,2);c.audience.bonds[10].trust=-1;press(c,802,MEDIATE);press(c,802,11);
        var unknown=choice(c,802,REASON_START+MIGHT);
        ok(unknown.hint().contains("谈判分未知，达标需 50 点")&&!unknown.hint().contains("性格")&&
            unknown.hint().contains("若不喜威吓"),"hidden preference exposed");
        c=visit(2,9);
        var old=c.relations.ties[2];
        old.receipt="践诺 · 交情 +1 · 信 +1 · 53/50";old.replyTime=c.time;
        String stored=state(c),previous=String.join("",Council.page(c,802).lines());
        ok(!previous.contains(" · ")&&previous.contains("交情 +1 点")&&previous.contains("守信 +1 点")&&
            previous.contains("谈判分 53 点")&&stored.equals(state(c)),"legacy receipt changed history "+previous);
    }
    private static void ledgers(){
        var c=visit(0,8);
        var h=c.honour;
        c.compact.kept=2;c.compact.broken=1;c.company.pardoned=10;
        h.mark(c,Honour.CARE,19,"青禾村 · 安抚");
        h.mark(c,Honour.VALOUR,-2,"留下伤兵撤退");
        var row=FamilyPages.page(c,FamilyPages.REPUTATION);
        var figures=Arrays.asList(row.lines());
        ok(figures.contains(BookRows.line("守信","0 点"))&&figures.contains(BookRows.line("体恤","20 点"))&&
            figures.contains(BookRows.line("勇武","-2 点"))&&figures.contains(BookRows.line("荣誉合计","18 点")),
            "honour ledger did not show actual totals "+figures);
        ok(!h.addsPoint(c,Honour.CARE)&&h.addsPoint(c,Honour.WORD)&&h.addsPoint(c,Honour.VALOUR),"honour cap preview");
        var history=String.join("",FamilyPages.page(c,FamilyPages.DEEDS).lines());
        ok(history.contains("青禾村，安抚")&&!history.contains(" · ")&&h.history().get(1).reason().equals("青禾村 · 安抚"),
            "legacy event modified or mislabeled");
        c.compact.broken=9;
        ok(h.value(c,Honour.WORD)==-20&&!h.addsPoint(c,Honour.WORD),"inherited debt incorrectly promised a point");
        c=visit(0,8);
        var supply=c.audience.scene(c,0).options()[0];
        ok(supply.hint().contains("交情 +1 点")&&supply.label().contains(Audience.amount(Audience.good(0))+" 份"),"gift limit");
        c.audience.bonds[0].trust=15;
        ok(c.audience.scene(c,0).options()[0].hint().contains("交情不再增加"),"offered improvement beyond cap");
        var traveller=c.tales.links[0];
        traveller.phase=Tales.VERDICT;traveller.site=c.here;traveller.trust=3;
        c.renown=99;c.sites.get(c.here).prosperity=98;
        var opts=c.tales.scene(c,0).options();
        ok(opts[0].code()==Tales.PUBLIC&&opts[0].hint().contains("声望 +1 点，当地繁荣 +2 点，信任 +3 点"),"uncapped travel offer");
        c.command("talk",0,Tales.token(traveller,Tales.PUBLIC));
        ok(c.renown==100&&c.sites.get(c.here).prosperity==100&&traveller.trust==6&&c.message.contains(opts[0].hint()),
            "actual companion reward disagrees with printed gains");
    }
    private static void remoteAudience(){
        int id=2;
        Campaign c=Campaign.create(143748L);
        c.compact.detain(c,id,3,28);
        c=reload(c);
        var prisoner=c.audience.scene(c,id);
        ok(c.stories.stage(Stories.key(true,id))==0&&c.audience.bonds[id].revision==0&&
            channel(c,lord(c,id))==0&&prisoner.speech().isEmpty()&&!prisoner.aside().isBlank(),
            "unmet prisoner spoke in the register");
        for(int i=0;i<LORDS.length;i++){
            c=visit(i,3);
            Party p=lord(c,i);
            ok(Audience.present(c,i)&&c.audience.scene(c,i).speech().equals(Audience.recollection(i)),
                "no personal introduction "+i);
            p.x=c.x+20;
            var away=c.audience.scene(c,i);
            ok(!Audience.present(c,i)&&away.speech().isEmpty()&&away.aside().equals(Strategy.reason(c,p))&&
                !away.aside().isBlank()&&c.audience.bonds[i].memory.isEmpty(),"remote introduction "+i);
        }
        c=visit(0,3);
        lord(c,0).x=c.x+20;
        ok(channel(c,lord(c,0))==LETTER&&c.audience.scene(c,0).speech().isEmpty(),
            "a possible dispatch was mistaken for a reply");
        c.command("audience",0,Audience.ticket(c,0,Audience.SUPPLY));
        String receipt=c.audience.bonds[0].memory;
        ok(!receipt.isEmpty()&&c.audience.scene(c,0).speech().equals(receipt),"missing actual dispatch");
        c.compact.detain(c,0,3,28);
        c=reload(c);
        ok(!Audience.present(c,0)&&c.audience.scene(c,0).speech().equals(receipt),
            "capture discarded the previous acknowledgement");
    }
    private static void audienceGuards(){
        Campaign c=visit(0,8);int g=Audience.good(0),stock=c.cargo[g];
        var p=lord(c,0);p.count=26;
        int old=Audience.ticket(c,0,Audience.SUPPLY);
        p.count=18;
        int fresh=Audience.ticket(c,0,Audience.SUPPLY);
        ok(old!=fresh,"unchanged gift quote after recruits became available");
        c.command("audience",0,old);c.command("audience",0,Audience.SUPPLY);
        ok(c.cargo[g]==stock&&trust(c,0)==8&&p.count==18,"stale or unsealed gift");
        c.cargo[(g+1)%6]++;c.gold++;
        c.command("audience",0,fresh);
        ok(c.cargo[g]==stock-Audience.amount(g)&&trust(c,0)==9&&p.count==20&&
            c.audience.scene(c,0).speech().equals(c.audience.bonds[0].memory),"gift lost to automatic greeting");
        c=reload(c);
        ok(c.audience.scene(c,0).speech().equals(c.audience.bonds[0].memory),"reloaded gift reply");
        c.time+=PER_DAY;
        ok(c.audience.scene(c,0).speech().equals(c.relations.goodwill(c,0)),"friend greeting did not return");
        c.career.influence=4;
        int expensive=Audience.ticket(c,0,Audience.ASSIST);
        c.audience.bonds[0].trust=14;
        c.command("audience",0,expensive);
        ok(c.career.influence==4&&c.audience.bonds[0].post<0,"old two-point request spent influence");
        int assist=Audience.ticket(c,0,Audience.ASSIST);
        c.command("audience",0,assist);
        ok(c.career.influence==3&&c.audience.bonds[0].post==c.here&&
            c.audience.scene(c,0).speech().equals(c.audience.bonds[0].memory),"new request or answer missing");
        c.command("audience",0,assist);
        ok(c.career.influence==3,"repeated support");
    }
    private static void letters(){
        Campaign c=visit(4,16);int id=804;
        c.career.realm=0;c.career.rank=3;c.domain.war(0,2,true);
        ok(!has(c,id,PASS),"passed in friendly territory");
        int neutral=-1;
        for(int i=0;i<c.sites.size();i++){
            if(!c.sites.get(i).town)continue;
            c.setFoot(Realm.PLACES[i].bx(),Realm.PLACES[i].bz(),true);
            if(Negotiation.neutral(c,lord(c,4))){neutral=i;break;}
        }
        ok(neutral>=0&&has(c,id,PASS)&&!has(c,id,LOAN),"letter eligibility");
        int silver=c.gold,heat=c.compact.suspicion[0];
        press(c,id,PASS);
        ok(!has(c,id,REASON_START+MIGHT)&&c.gold==silver,"letters and troop pressure");
        press(c,id,REASON_START+RIGHT);
        if(has(c,id,WORD))press(c,id,WORD);
        ok(c.gold==silver-12&&c.compact.suspicion[0]==heat+5&&c.compact.decrees.pass[2]==c.day()+14,
            "letter stamp or duration "+c.message);
        ok(!has(c,id,PASS),"repeat pass");
        c.time+=8*PER_DAY;c.relations.day(c);press(c,id,PASS);press(c,id,REASON_START+RIGHT);
        if(has(c,id,WORD))press(c,id,WORD);
        ok(c.compact.decrees.pass[2]==c.day()+14,"pass stacking");
        c.time+=14*PER_DAY;c.relations.day(c);c.audience.bonds[4].trust=0;
        silver=c.gold;press(c,id,TRUCE);press(c,id,REASON_START+GAIN);
        ok(c.gold==silver-12&&c.relations.ties[4].next==c.day()+14,"lost only postage");
        c=visit(2,9);c.career.realm=0;c.renown=40;
        press(c,802,LOAN);press(c,802,REASON_START+RIGHT);press(c,802,WORD);
        ok(c.relations.ties[2].pledge==PEACEFUL,"foreign promise");
        int seat=-1;
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).lord==2){seat=i;break;}
        ok(seat>=0,"test has a real fief");
        c.setFoot(Realm.PLACES[seat].bx(),Realm.PLACES[seat].bz(),true);
        c.domain.war(0,1,true);c.command("invest",0,0);
        ok(c.domain.siege==seat&&c.relations.debit==2&&trust(c,2)==5,"broke promise to lord");
    }
    private static boolean canSpeak(Campaign c,int act){
        return Arrays.stream(c.tales.scene(c,0).options()).anyMatch(r->r.code()==act&&r.available());
    }
    private static void speak(Campaign c,int act){
        int signed=Tales.token(c.tales.links[0],act);
        ok(canSpeak(c,act),"blocked companion reply "+act+" at "+c.here);
        c.command("talk",0,signed);
        int version=c.tales.links[0].revision,gold=c.gold,load=c.load();
        c.command("talk",0,signed);
        ok(c.tales.links[0].revision==version&&c.gold==gold&&c.load()==load,"duplicate passage handover");
    }
    private static void crossing(){
        // Both places change hands while the letter is on the road.
        // Only a real negotiated pass can reopen the selected route.
        for(int variant=0;variant<3;variant++){
            Campaign c=visit(4,16);c.career.realm=0;c.career.rank=3;c.domain.war(0,2,true);
            var person=Roadfolk.ALL[0];
            c.setFoot(Realm.PLACES[person.home()].bx(),Realm.PLACES[person.home()].bz(),true);
            speak(c,variant==0?Tales.VILLAGE:Tales.COURT);
            int end=c.tales.until,dest=c.tales.destination(0),hand=variant==2?Tales.BOND:Tales.PROOF;
            c.sites.get(person.refuge()).faction=c.sites.get(person.seat()).faction=2;
            ok(!canSpeak(c,hand)&&!canSpeak(c,Tales.SWITCH),"hostile road had no border check");
            for(int site=0;site<c.sites.size();site++)if(c.sites.get(site).town){
                c.setFoot(Realm.PLACES[site].bx(),Realm.PLACES[site].bz(),true);
                if(Negotiation.neutral(c,lord(c,4)))break;
            }
            press(c,804,PASS);press(c,804,REASON_START+RIGHT);
            if(has(c,804,WORD))press(c,804,WORD);
            c=reload(c);
            ok(c.compact.decrees.passage(c,2)&&c.tales.until==end&&c.tales.active==0,"pass did not travel with player");
            c.setFoot(Realm.PLACES[dest].bx(),Realm.PLACES[dest].bz(),true);
            ok(c.here==dest&&!c.company.friendly(c)&&canSpeak(c,hand),"personal pass vs military access");
            var pass=c.compact.decrees.pass;int limit=pass[2],cash=c.gold,goods=c.cargo[person.good()];
            int ticket=Tales.token(c.tales.links[0],hand);
            pass[2]=c.day();
            c.command("talk",0,ticket);
            ok(c.gold==cash&&c.cargo[person.good()]==goods&&c.tales.active==0&&!canSpeak(c,hand),"expired pass re-used");
            pass[2]=limit;
            c.domain.siege=dest;c.command("talk",0,ticket);
            ok(!canSpeak(c,hand)&&c.tales.active==0&&c.gold==cash,"writ bypassed a siege");
            c.domain.siege=-1;
            speak(c,hand);
            ok(c.tales.active<0&&c.gold==cash+person.fee()-(variant==2?50:0)&&
                c.cargo[person.good()]==goods-(variant==0?person.amount():0),"handover costs");
            c=reload(c);speak(c,Tales.PUBLIC);speak(c,Tales.INVITE);speak(c,Tales.PART);
            ok(!c.tales.with(0)&&c.tales.where(0)==dest,"companion stranded");
            speak(c,Tales.INVITE);ok(c.tales.with(0),"no reunion under pass");
        }
    }
    private static int band(Campaign c,int kind){
        for(int i=0;i<c.parties.size();i++)if(c.parties.get(i).kind==kind)return i;
        throw new AssertionError("missing warband "+kind);
    }
    private static Campaign contact(int kind){
        Campaign c=fresh();int i=band(c,kind);var p=c.parties.get(i);
        p.count=8;c.here=-1;c.career.realm=kind==1?FREE:CROWN;
        if(kind>1)c.domain.war(CROWN,p.faction,true);
        c.intercept(i);return c;
    }
    private static void exchangeGuards(){
        Campaign c=contact(NOBLE);
        int opponent=c.encounter,id=c.parties.get(opponent).hero;
        int side=c.parties.get(opponent).faction,other=(side+1)%8;
        c.audience.bonds[id].trust=10;
        Parole p=c.company.parole;
        p.append(c,3,0,other,"战后收俘",false);c.company.prisoners=3;
        var locked=choice(c,FIELD,4);
        ok(!locked.available()&&locked.blocked().contains("对方俘虏需 3 名，现有 0 名"),"unrelated captives accepted");
        c.command("council",FIELD,locked.packet());
        ok(c.encounter==opponent&&p.identified(other)==3&&trust(c,id)==10,"locked handover");
        p.append(c,1,-1,-1,"旧册未记",true);p.append(c,2,1,side,"战后收俘",false);c.company.prisoners+=3;
        var mixed=choice(c,FIELD,4);
        ok(mixed.available()&&mixed.hint().contains("旧册未记 1 名"),"legacy not shown");
        p.append(c,1,1,side,"战后收俘",false);c.company.prisoners++;
        c.command("council",FIELD,mixed.packet());
        ok(c.encounter==opponent&&p.identified(side)==3&&c.company.prisoners==7,"stale escort quote");
        int offer=choice(c,FIELD,4).packet();c.audience.bonds[id].trust=11;
        c.command("council",FIELD,offer);
        ok(c.encounter==opponent&&p.identified(side)==3,"changed lord");
        c=reload(c);p=c.company.parole;press(c,FIELD,4);
        ok(c.company.prisoners==4&&p.identified(other)==3&&p.identified(side)==0&&p.exchangeable(c,side)==1&&
            trust(c,id)==12&&p.valid(c),"release did not prioritise matching banner");
        c=contact(2);side=c.parties.get(c.encounter).faction;other=(side+1)%8;p=c.company.parole;
        p.append(c,2,0,other,"战后收俘",false);
        p.append(c,1,-1,-1,"旧册未记",true);p.append(c,1,1,side,"战后收俘",false);c.company.prisoners=4;
        press(c,FIELD,4);
        ok(c.company.prisoners==2&&p.identified(other)==2&&p.exchangeable(c,side)==0&&p.valid(c),"legacy mixed release");
        c=contact(2);c.company.prisoners=2;
        int noRisk=choice(c,FIELD,4).packet();
        c.roll.cohort.status[0]=c.roll.cohort.status[1]=Cohort.CAPTURED;
        var reserved=choice(c,FIELD,4);
        ok(reserved.hint().contains("营救亲友尚需 2 名")&&reserved.packet()!=noRisk,"incomplete rescue disclosure");
        c.command("council",FIELD,noRisk);
        ok(c.encounter>=0&&c.company.prisoners==2,"old exchange consumed a new rescue reserve");
        press(c,FIELD,4);
        ok(c.encounter<0&&c.roll.status(0)==Cohort.CAPTURED&&c.roll.status(1)==Cohort.CAPTURED,
            "ordinary exchange altered named captives");
    }
    private static void witnesses(){
        for(int branch=0;branch<3;branch++){
            Campaign c;
            if(branch==2){
                c=fresh();c.career.realm=CROWN;c.here=-1;c.cargo[0]=60;
                var p=lord(c,8);
                c.domain.war(CROWN,p.faction,true);
                c.intercept(c.parties.indexOf(p));
            }else c=contact(1);
            if(branch==1)c.troops[0]=20;
            int target=c.encounter,act=branch==1?2:1;
            c.roll.cohort.voice=0;
            for(int i=0;i<3;i++){
                inspect(c,FIELD);
                int packet=choice(c,FIELD,act).packet(),count=c.parties.get(c.encounter).count;
                String text=branch==2?ParleyText.line("同袍","面包",i):
                    ParleyText.line("同袍",i,branch).replace("{人}",Integer.toString(count));
                press(c,FIELD,act);
                c.command("council",FIELD,packet);
                c=reload(c);
                var receipt=c.chronicle.pages.get(0);
                ok(receipt.answerRole==Chronicle.WITNESS&&receipt.answer.equals(RanksTalk.mate(i,text))&&
                    c.roll.cohort.voice==(i+1)%3,"speaker or replay changed "+branch+" "+i+" "+receipt.answer);
                c.time+=PER_DAY;c.intercept(target);
            }
        }
        var c=contact(1);c.roll.cohort.voice=0;
        c.roll.cohort.status[0]=Cohort.HOME;c.troops[0]--;
        press(c,FIELD,1);
        ok(c.chronicle.pages.get(0).answer.startsWith(Cohort.NAME[1]+"：")&&c.roll.cohort.voice==2,"absent witness");
        c=contact(1);
        Arrays.fill(c.roll.cohort.status,Cohort.HOME);c.troops[0]=0;
        int before=c.roll.cohort.voice;
        press(c,FIELD,1);
        ok(c.chronicle.pages.get(0).answer.isEmpty()&&c.roll.cohort.voice==before,"empty party spoke");
        c=contact(1);before=c.roll.cohort.voice;
        press(c,FIELD,2);
        ok(c.chronicle.pages.get(0).answerRole==Chronicle.RESULT&&c.roll.cohort.voice==before,"failed bluff chose a witness");
    }
    private static void field(){
        Campaign c=contact(1);int id=c.encounter,gold=c.gold;
        ok(c.relations.mayParley(c),"outlaw");
        c.parties.get(id).name="鹿角逃兵";inspect(c,FIELD);
        c=reload(c);
        ok(!has(c,FIELD,3)&&!c.parties.get(id).deserters,"a name alone unlocked enlistment");
        int old=choice(c,FIELD,1).packet();press(c,FIELD,1);
        ok(c.gold==gold-26&&c.battles==0&&c.victories==0&&c.encounter<0,"bought passage");
        c=reload(c);c.time+=79;ok(!c.domain.enemy(c,c.parties.get(id)),"pass did not survive");
        c.time++;ok(c.domain.enemy(c,c.parties.get(id)),"pass too long");
        c.intercept(id);c.command("council",FIELD,old);
        ok(c.gold==gold-26&&c.encounter==id,"replayed old buy");
        press(c,FIELD,2);
        ok(c.encounter==id&&!c.relations.mayParley(c)&&!c.relations.field.refusal().isBlank(),"bluff");
        c.command("flee",0,0);ok(c.encounter<0,"flee after rejection");
        int bands=0;
        var world=fresh();
        for(int j=0;j<world.parties.size();j++){
            var band=world.parties.get(j);
            if(!band.deserters)continue;
            bands++;
            ok(band.kind==1&&band.faction==-1,"not a free band");
            c=fresh();c.here=-1;c.career.realm=FREE;c.intercept(j);
            int strength=c.count();
            var order=choice(c,FIELD,3);
            c.parties.get(j).name=c.parties.get(id).name;
            c=reload(c);
            ok(has(c,FIELD,3)&&choice(c,FIELD,3).equals(order),"renamed deserters lost their enlistment");
            String voice=ParleyText.line("匪队","逃兵",(j+c.day())&1);
            ok(Arrays.stream(Council.page(c,FIELD).lines()).anyMatch(line->line.contains(voice)),"lost greeting");
            press(c,FIELD,3);
            var routed=c.parties.get(j);
            ok(routed.count==0&&c.count()==strength+3&&c.gold==gold-30&&c.victories==0,"enlist deserters");
            c.time=routed.inactiveUntil;WorldAI.step(c);
            ok(routed.deserters&&routed.count>0,"identity lost upon re-forming");
            c.intercept(j);
            ok(has(c,FIELD,3),"no enlistment after re-forming");
        }
        ok(bands==2,"wrong regional deserter count");
        c=contact(2);id=c.encounter;c.company.prisoners=2;
        press(c,FIELD,4);ok(c.company.prisoners==0&&c.encounter<0,"prisoner exchange");
        c.command("chase",id,0);ok(c.domain.enemy(c,c.parties.get(id)),"chase override");
        c=contact(2);id=c.encounter;int side=c.parties.get(id).faction;
        press(c,FIELD,5);c.time+=PER_DAY;c.intercept(id);
        ok(!has(c,FIELD,5),"picket cooldown");
        c=contact(NOBLE);id=c.encounter;Party p=c.parties.get(id);
        c.audience.bonds[p.hero].trust=11;press(c,FIELD,6);
        c.time+=PER_DAY;c.intercept(id);ok(!has(c,FIELD,6),"friend cooldown");
        c=contact(NOBLE);id=c.encounter;p=c.parties.get(id);
        p.camp=8;c.troops[0]=22;
        press(c,FIELD,2);ok(p.camp<0&&p.count==8&&p.readyAt==c.time+PER_DAY&&c.battles==0,"withdrawal");
        c=contact(1);c.career.duty=c.encounter;ok(!c.relations.mayParley(c),"bypass duty");
        c.career.duty=-1;c.career.attached=0;ok(!c.relations.mayParley(c),"bypass captain");
        c.career.attached=-1;c.parties.get(c.encounter).kind=GATE;ok(!c.relations.mayParley(c),"bypass castle");
    }
    private static Campaign invested(){
        Campaign c=war();c.time=10*PER_DAY;
        int i=8;Site s=c.sites.get(i);s.watch=new int[]{9,0,0,0};
        c.setFoot(Realm.PLACES[i].bx(),Realm.PLACES[i].bz(),true);
        c.command("invest",0,0);ok(c.domain.siege==i,"not invested");
        return c;
    }
    private static void siege(){
        Campaign c=invested();int i=8;
        ok(!has(c,GATES,1),"early surrender");c.sites.get(i).stock[0]=0;
        c.domain.invested=c.time-8*PER_HOUR;
        ok(has(c,GATES,1),"hungry gate");press(c,GATES,3);
        ok(c.domain.siege==8&&!has(c,GATES,1),"repeated summons");
        c=reload(c);ok(!has(c,GATES,2),"reload advanced the clock");
        for(int action=1;action<=3;action++){
            c=invested();Site s=c.sites.get(i);
            s.stock[0]=0;c.troops[0]=17;c.domain.invested=c.time-7*PER_DAY;
            int gold=c.gold,w=s.wall,b=c.battles,merit=c.career.merit,siegeWins=c.roll.sieges;
            inspect(c,GATES);press(c,GATES,action);
            ok(s.faction==CROWN&&s.lord==HOLDER&&c.domain.siege<0&&s.wall==w&&c.battles==b&&
                c.career.merit==merit+4&&c.roll.sieges==siegeWins,"bloodless capitulation "+action);
            ok(c.company.prisoners==(action==3?2:0),"captured wrong men");
            ok(c.relations.gates.promised(c,i)==(action==2),"promise recorded");
            Campaign violent=reload(c);c=reload(c);
            press(c,500+i,1);
            ok(c.gold==gold-(action==2?0:60)&&!c.war.unsettled(i),"settlement cost");
            if(action==2){
                ok(c.relations.gates.promised(c,i),"premature expiry");
                if(gson!=null){
                    int old=violent.compact.popularity(i);
                    ok(choice(violent,500+i,3).hint().contains("背弃"),"hidden breach");
                    press(violent,500+i,3);
                    ok(!violent.relations.gates.promised(violent,i)&&violent.relations.debit==4&&
                        violent.compact.popularity(i)<=old-15,"pillaged a sworn town");
                }
                c.war.cede(c,i,2);ok(!c.relations.gates.promised(c,i),"promise after cession");
            }
        }
        c=invested();c.career.realm=0;c.career.rank=3;c.domain.war(0,2,true);
        c.sites.get(8).wall=30;
        ok(has(c,GATES,1)&&!has(c,GATES,2),"captain guaranteed a town he does not control");
    }
    private static void treaties(){
        int side=2,id=DRAFT+side;Campaign c=war();int money=c.gold;
        int t=c.domain.treaties;c.domain.war(2,0,false);
        c.war.nations[side].wear=0;c.war.points(CROWN,side,-30);
        inspect(c,id);int packet=choice(c,id,PeaceTerms.SEND).packet();
        press(c,id,PeaceTerms.PAY);
        c.command("council",id,packet);ok(c.gold==money&&c.domain.hostile(CROWN,side),"stale contract");
        press(c,id,PeaceTerms.SEND);
        ok(c.gold==money-120&&c.domain.hostile(CROWN,side)&&c.domain.treaties==t,"premature indemnity");
        ok(!has(c,id,PeaceTerms.SEND),"rejection cooldown");
        c.time+=14*PER_DAY;c.war.nations[side].wear=92;
        c.war.points(CROWN,side,75);
        c.compact.detain(c,4,CROWN,28);
        int foreign=c.war.nations[side].treasury;
        int home=8,second=9,claim=10;
        for(int place:new int[]{home,second}){
            c.sites.get(place).faction=CROWN;c.sites.get(place).lord=HOLDER;
            c.compact.congress.adopt(place,side);
        }
        c.sites.get(claim).faction=side;c.compact.congress.adopt(claim,CROWN);
        press(c,id,PeaceTerms.CEDE);press(c,id,PeaceTerms.RETURN);press(c,id,PeaceTerms.RECOVER);
        press(c,id,PeaceTerms.TRADE);press(c,id,PeaceTerms.FREE_LORDS);
        c=reload(c);
        var d=c.relations.peace.papers[side];
        ok(d.first==home&&d.second==second&&d.take==claim,"land choice order");
        ok(c.sites.get(home).faction==CROWN&&c.compact.absent(c,4),"draft had an effect");
        ok(c.relations.peace.value(c,side)>=50,"score too low");
        press(c,id,PeaceTerms.SEND);
        ok(c.gold==money-360&&c.war.nations[side].treasury==foreign+120&&c.domain.treaties==t+1&&
            !c.domain.hostile(CROWN,side)&&c.war.truce(CROWN,side)==c.day()+112&&c.war.trading(c,CROWN,side),"signature");
        ok(c.sites.get(home).faction==side&&c.sites.get(second).faction==side&&c.sites.get(claim).faction==CROWN&&
            !c.compact.absent(c,4),"exchange applied");
        for(int reply=11;reply<=14;reply++){
            c=war();c.war.points(CROWN,side,34);
            c.war.nations[side].policy=WarCouncil.PEACE;
            c.relations.day(c);int r=c.war.relation(CROWN,side);int bank=c.war.nations[side].treasury;
            ok(c.relations.peace.attention(c),"no messenger");c=reload(c);
            if(reply==14){c.time+=7*PER_DAY;c.relations.day(c);}
            else press(c,id,reply);
            if(reply==11)ok(c.gold==money+360&&c.war.nations[side].treasury==bank-360&&!c.domain.hostile(CROWN,side),"incoming offer");
            else if(reply==12)ok(c.relations.peace.fee(c,side)==0&&c.relations.peace.indemnity(side)==-360,"amend offer");
            else ok(c.war.relation(CROWN,side)==r-5&&!c.relations.peace.attention(c)&&c.domain.hostile(CROWN,side),"dismissal");
        }
        c=war();c.career.rank=6;c.war.nations[side].policy=WarCouncil.PEACE;c.relations.day(c);
        ok(Council.page(c,id)==null&&!c.relations.peace.attention(c),"uncrowned rebel got an envoy");
    }
    public static void main(String[] args)throws Exception{
        try{
            var cls=Class.forName("com.google.gson.Gson");gson=cls.getConstructor().newInstance();
            encode=cls.getMethod("toJson",Object.class);decode=cls.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException missing){System.out.println("Gson unavailable");}
        voices();friends();practice();loans();absentSignatories();bargaining();quoteGuards();ledgers();remoteAudience();audienceGuards();letters();crossing();field();witnesses();exchangeGuards();siege();treaties();
        System.out.println("RELATIONS_OK checks="+checks+" signatures="+presses+" reloads="+saves+" voices="+ParleyText.count());
    }
}
