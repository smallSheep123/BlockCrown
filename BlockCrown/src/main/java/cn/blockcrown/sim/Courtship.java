package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyJob.*;
import static cn.blockcrown.sim.FamilyLife.*;

/** All social choices are reconstructed from the live facts. No gift command grants affection. */
final class Courtship {
    private Courtship(){}
    static final int INTRO=1,CHAT=2,LETTER=3,ACCEPT=4,PROCEED=5,REFUSE=6,FAST=7,FUND=8,
        ASK_A=9,ASK_B=10,ASK_C=11,REPAIR_JOB=12,FRIENDSHIP=13,DECLARE=14,TELL=15,LIE=16,
        VISIT=17,EARN=18,PAY=19,PARENT_JOB=20,SECRET=21,ENGAGE=22,LET_GO=23,SPEAK=24,
        CANCEL_ORDER=25,WOUNDED_ONLY=26,TRUTH=27,RESUME=28,CONCEDE=29,REQUISITION=30,READ_BACK=31;
    static String baseBlock(Campaign c,int i){
        var h=c.household;
        if(h.people[i].unavailable>=c.day())return "第 "+(h.people[i].unavailable+1)+" 日再来";
        if(h.pair==i&&h.held>=0)return "先解救"+name(i);
        int at=h.place(c,i);
        if(!h.present(c,i))return site(at)?"到"+Folio.site(c,at)+"当面谈":"等待安全的会面地点";
        return "";
    }
    static String major(Campaign c,int i){
        String lock=baseBlock(c,i);
        return !lock.isEmpty()?lock:c.household.enacted==c.day()?"明日再谈":"";
    }
    static int other(Household h,int i){
        for(int n=0;n<COUNT;n++)if(n!=i){
            var a=h.people[n];
            if(a.willing()&&a.choice!=0&&a.affinity>=9&&(h.people[i].truth&(1<<n))==0)return n;
        }
        return -1;
    }
    private static String lock(String prior,boolean invalid,String why){return !prior.isEmpty()?prior:invalid?why:"";}
    /** A visit can keep a relationship alive after all six introductions
     * have been heard. Determine the exact effect before displaying a seal. */
    private record Chat(String hint,String key,boolean gain,boolean counted,boolean casual){}
    private static Chat chat(Campaign c,Household.Bond a){
        if(a.ashes(c))return new Chat("情分不变","ashes",false,false,false);
        boolean debt=a.unsettled();
        boolean uneasy=a.state==CONSENT&&a.affinity<16;
        boolean absent=!debt&&c.day()-Math.max(a.lastContact,a.met)>=42;
        boolean counted=!debt&&!uneasy&&!absent&&a.chats<6;
        int limit=a.friend()?14:a.state==CONSENT?16:13;
        boolean gain=!debt&&!a.closed()&&(counted||a.affinity<limit);
        String hint=debt?"旧事未了，情分不变。":counted?"第 "+(a.chats+1)+"/6 次长谈，情分增加 1 点。":
            gain?"情分增加 1 点，平日往来最高到 "+limit+" 点。":"听听近况";
        String line=uneasy&&gain&&a.affinity==15?"settled":absent?"longback":
            uneasy&&!a.uneasy?"uneasy":counted?"chat"+(a.chats+1):a.friend()?"friend":
            (a.visits&1)==0?"busy":"late";
        return new Chat(hint,line,gain,counted,line.equals("busy")||line.equals("late"));
    }
    static int revision(Campaign c,int i){
        var h=c.household;var a=h.people[i];int rev=h.version*41+c.day();
        rev=rev*53+c.here+1;rev=rev*31+familyScore(c,i);rev=rev*31+a.affinity;
        rev=rev*19+a.reply;rev=rev*19+a.state;rev=rev*53+(a.job==null?0:a.job.cursor+1);
        if(a.choice==0&&a.jobs==SHARED_JOBS&&!a.together())rev=rev*41+FamilyWords.variant(c,i,"fork").hashCode();
        if(a.willing()){
            rev=rev*41+c.honour.value(c,VALUE[i]);
            rev=rev*41+other(h,i);
        }
        if(FamilyPast.secondRequest(c,i))rev=rev*41+7;
        if(FamilyPast.motherWrote(c,i))rev=rev*41+11;
        if(a.state==CONSENT)rev=TownHouse.signature(c,h,rev)*997+c.gold;
        return rev*3+(h.present(c,i)?1:0)+(a.job!=null&&a.job.finish()?2:0);
    }
    private static void speech(Folio f,Campaign c,int i,String key){
        String line=FamilyWords.get(i,FamilyWords.variant(c,i,key));
        if(line.isBlank()||!c.household.present(c,i))return;
        // A letter may have cleared the portrait earlier on this sheet.
        // Bring back only a speaker who is here and has a new spoken line.
        if(f.actor<0)f.actor=24+i;
        f.line(name(i)+"：“"+line+"”");
    }
    static boolean awaiting(Campaign c,int i){
        var a=c.household.people[i];
        return a.reply==UNKNOWN||a.reply==OPPOSED||a.reply==NO_REPLY&&!a.quiet&&!noParent(c,i);
    }
    private static String direction(Campaign c,int i){
        var h=c.household;var a=h.people[i];
        if(a.closed())return "公事往来不受影响";
        if(a.met==0)return "相识需 20 点声望，或任本国队正，或办完"+LORDS[PARENT[i]]+"第一章";
        if(a.job!=null)return a.job.describe(c,i);
        if(a.state==BETROTHED)return h.openDate()?SideWords.WAITING_DATE:"第 "+h.due+" 日在"+Folio.site(c,h.wedding)+"成婚。";
        if(h.married(i))return "婚后相处 "+h.closenessPoints()+"，按 U 可安排"+Council.TABS[Council.KINSHIP]+"。";
        if(a.state==CONSENT)return a.reply==UNKNOWN?"该征询家人了":a.reply==TERMS?"家人另有条件":a.reply==OPPOSED?"家人反对":
            a.reply==NO_REPLY?(a.quiet?"定下婚期":noParent(c,i)?"等候回信，第 "+(a.replyDay+28)+" 日再议":"该征询家人了"):"两家可议婚期";
        if(a.friend())return a.wish!=0?FamilyWishes.status(c,i):SideWords.FRIEND_WISH;
        if(h.pair<0&&a.willing()&&a.choice==0&&a.affinity<13)return SideWords.KNOW_EACH_OTHER;
        if(a.jobs<SHARED_JOBS&&a.affinity<13)return "情分满 "+(a.jobs==0?3:6)+" 点，可共办第 "+(a.jobs+1)+" 件差事。";
        if(a.choice==0&&a.affinity<13)return "情分满 9 点后可谈「"+FamilyPast.dispute(c,i)+"」。";
        if(h.pair>=0&&h.pair!=i)return "已有婚约，可继续作为朋友往来。";
        return "情分满 13 点可说明心意，"+Honour.VALUES[VALUE[i]]+"须高于 −8 点。";
    }
    private static void record(Campaign c,Folio f,int i){
        var h=c.household;var a=h.people[i];
        boolean local=h.present(c,i);
        if(a.met==0){if(local)speech(f,c,i,"street");return;}
        boolean recent=a.day==c.day()&&!a.line.isBlank();
        if(recent){
            String quote=FamilyTable.words(c,i,i,a.line,a.site,-1);
            if(a.speaker==1){
                boolean face=!a.parentLetter&&FamilyLife.face(c,i)&&a.site==c.here;
                f.actor=face?8+PARENT[i]:-1;
                f.line(LORDS[PARENT[i]]+(face?"：“":a.parentLetter?"的回信：“":"上次见面时说：“")+quote+"”");
            }else if(a.speaker==2||!local||a.site!=c.here){
                f.actor=-1;f.line(name(i)+(a.speaker==2?"的信":"上次见面时说")+"：“"+quote+"”");
            }else f.line(name(i)+"：“"+quote+"”");
        }else if(!local&&!a.line.isBlank()){
            f.actor=-1;
            f.line("第 "+a.day+" 日，"+(a.speaker==1?LORDS[PARENT[i]]:name(i))+"：“"+FamilyTable.words(c,i,i,a.line,a.site,-1)+"”");
        }
    }
    /** Only fill a genuinely quiet meeting with a greeting. A letter and a
     * live answer can both be read, but a question needs no chat preamble. */
    private static Sheet meeting(Campaign c,int i,Folio f){
        if(f.actor==24+i){
            String mark=name(i)+"：“";
            for(String line:f.body)if(line.startsWith(mark))return f.sheet();
            f.body.add(1,mark+c.household.greeting(c,i)+"”");
        }
        return f.sheet();
    }
    static Sheet page(Campaign c,int i){
        if(!known(i))return null;
        var h=c.household;var a=h.people[i];
        String here=baseBlock(c,i),event=major(c,i);
        int today=c.day();boolean local=h.present(c,i);
        int at=a.job==null?h.place(c,i):a.job.destination(c,i,false);
        if(a.state==CONSENT&&awaiting(c,i)&&mustVisit(c,i))
            at=parentSite(c,i);
        var f=new Folio(710+i,revision(c,i),name(i),trade(i)+"（"+age(c,i)+" 岁），"+h.stage(c,i),at,h.side(c,i),local?24+i:-1);
        f.line(kin(i)).line(BookRows.line("现在何处",h.where(c,i)));
        if(a.met!=0)f.line(BookRows.line("情分",h.fondnessPoints(i)));
        if(a.met==0&&a.closed())
            return f.line(name(i)+"没有见你。守门的说，她知道你是谁。").line(direction(c,i)).sheet();
        // The wartime request takes the whole meeting. Earlier conversations
        // remain in the dated household record.
        boolean order=local&&event.isBlank()&&FamilyPast.secondRequest(c,i);
        if(!order)record(c,f,i);
        if(a.closed())return meeting(c,i,f.line(direction(c,i)));
        if(a.met==0){
            return f.line(direction(c,i)).add(INTRO,"上前相识",name(i)+"（"+trade(i)+"）",
                lock(here,!metGate(c,i),"先立些名声，或请她的家人引见")).sheet();
        }
        if(order){
            f.line("再借一次");
            speech(f,c,i,"x6");
            f.add(CANCEL_ORDER,FamilyWords.get(i,"x7"),"撤回军令")
             .add(WOUNDED_ONLY,FamilyWords.get(i,"x8"),"只许转运伤员")
             .add(REQUISITION,FamilyWords.get(i,"x9"),h.married(i)?"她会离开一段日子":"往后只谈公事");
            return f.sheet();
        }
        if(local&&FamilyPast.motherWrote(c,i))f.add(READ_BACK,"问起母亲的回信","火熄以后",event);
        if(a.grievance!=0){
            String dispute=FamilyPast.source(i,a.grievance);
            f.line("「"+dispute+"」还没了结。");
            if(i==0&&(a.grievance&FamilyPast.SILENCE)!=0){
                if(a.day!=today||!a.line.equals("x13"))speech(f,c,i,"x13");
                f.add(TRUTH,"把当年的事说清楚","交代口令，情分增加 3 点",event);
            }else if(a.job==null){
                var fix=FamilyJob.begin(c,i,REPAIR);
                f.add(SPEAK,"弥补「"+dispute+"」",fix.preview(c,i)+"，情分增加 3 点",event);
            }
        }
        boolean court=a.willing()&&h.pair<0&&today>=h.reconsider&&today>=a.retry&&!a.unsettled()&&!a.ashes(c);
        boolean ready=court&&a.affinity>=13;
        boolean question=false;
        if(a.job!=null){
            var j=a.job;
            f.line(j.title(i)).line(j.describe(c,i));
            if(j.finish()){
                if(j.kind==WISH&&FamilyWishes.paused(c,i))event=FamilyWishes.obstacle(c,i);
                String effect=j.kind==WISH?"五日后办妥"+(h.married(i)&&h.separated==0?"，相处增加 2 点":""):
                    j.expired?"未能按时办妥":"结清这件事";
                f.add(PROCEED,j.expired?"回去交代":"复命",effect,event);
            }else{
                if(!j.test()&&(j.needsGoods()||j.duration(i)==0))
                    f.add(PROCEED,j.needsGoods()?"交给当地人":"在此办理",j.describe(c,i),j.locked(c,i));
                else if(!j.test()&&c.here==j.target)
                    f.add(RESUME,"等候 "+j.waitLength(c,i)+" 小时",j.describe(c,i),j.locked(c,i));
                if(j.shortcut(i)){
                    f.add(FAST,"请人出面","声望满 40 点可直接办妥",lock(here,c.renown<40,"需要 40 点声望"));
                    f.add(FUND,"出资安置","支付 240 银",lock(here,c.gold<240,missing(c,240)));
                }
                f.add(REFUSE,"交还差事","停止办理",here);
            }
        }else if(!a.together()&&a.jobs<SHARED_JOBS){
            int n=a.jobs+1,min=n*3;
            String gate=lock(event,a.affinity<min,"情分须达 "+min);
            // Giving a task back must not turn the four-day safe-conduct
            // for the escort into a succession of overlapping permits.
            int again=a.lastJob+3;
            if(i==7&&a.jobs==1&&c.compact.decrees.pass[7]==a.lastJob+4)again++;
            if(a.lastJob>0)gate=lock(gate,today<again,"第 "+again+" 日再谈");
            if(i==7&&a.jobs==1&&c.domain.siege>=0)gate="先撤围";
            if(i==2&&a.jobs==0&&noParent(c,i))gate="等伊蕾娜有了下落";
            if(!ready&&local&&gate.isEmpty())speech(f,c,i,n==1?"one":"two");
            var offer=FamilyJob.begin(c,i,n);
            if(local||a.affinity>=min)f.line(offer.title(i)).line(offer.preview(c,i));
            f.add(ACCEPT,"接下「"+offer.title(i)+"」",SideWords.ERRAND_REWARD,gate);
        }else if(!a.together()&&a.choice==0){
            String gate=lock(event,a.affinity<9,"情分须达 9");
            if(FamilyPast.needsParent(c,i))gate=lock(gate,noParent(c,i),"家长被俘或流亡，等人回来");
            f.line(FamilyPast.dispute(c,i));
            if(gate.isBlank()){speech(f,c,i,"fork");question=true;}
            for(int n=0;n<3;n++)f.add(ASK_A+n,FamilyWords.get(i,FamilyWords.variant(c,i,"ask"+(char)('A'+n))),
                n==0?"情分增加 4 点":n==1?"情分增加 1 点":"情分减少 4 点，可当面补救",gate);
        }
        if(a.job==null&&a.state!=MARRIED&&a.state!=BETROTHED){
            if(a.choice==3&&!a.fixed){
                var repair=FamilyJob.begin(c,i,REPAIR);
                f.add(REPAIR_JOB,"当面认错",repair.preview(c,i)+"，情分增加 3 点",event);
            }
            if(court){
                int second=other(h,i);String gate=lock(event,a.affinity<13,"情分须达 13");
                if(second>=0){
                    if(!question&&gate.isBlank())speech(f,c,i,"truth");
                    f.add(TELL,"把实情告诉她",name(second)+"以后只做朋友",gate)
                     .add(LIE,"不提这件事","两人的情分各减 4 点，守信减少 2 点，28 天后再谈",gate);
                }else{
                    if(!question&&gate.isBlank())speech(f,c,i,"confide");
                    f.add(DECLARE,"说明心意",Honour.VALUES[VALUE[i]]+" "+c.honour.value(c,VALUE[i])+
                        (c.honour.value(c,VALUE[i])<=-8?" 点，不高于 −8 点，她会拒绝。":" 点，由她答复。"),gate);
                    if(c.honour.value(c,VALUE[i])<=-8)f.line(a.declined>0?SideWords.REFUSE_LAST:SideWords.REFUSE_ONCE);
                }
            }
            if(a.state==CONSENT)parent(c,i,f,event);
        }
        if(a.willing())f.add(FRIENDSHIP,"只做朋友","不再求婚，差事和心愿照常。",here);
        if(a.state==CONSENT&&a.job==null)f.add(LET_GO,"就做朋友吧","结束这段追求，彼此再无婚约",here);
        if(a.state!=MARRIED&&a.state!=BETROTHED){
            String wait=Folio.delay(c,a.lastTalk+3);
            f.add(CHAT,"坐下聊聊",chat(c,a).hint(),lock(here,!wait.isEmpty(),wait));
        }else f.add(CHAT,"听听近况",h.where(c,i),lock(here,a.lastTalk>=today,"今日已交谈"));
        f.add(LETTER,"写封信",(a.ashes(c)||!h.married(i)&&a.unsettled())?"每七天可写一次，情分不变。":h.married(i)?"寄家书可免于久别疏远。":"每七天可写一次，情分最高到 13 点。",
            h.travelling(i)?"人就在队里，当面说吧":h.held>=0&&i==h.pair?"暂时无法送信":!eligible(c)?"到安全的聚落寄信":Folio.delay(c,a.lastLetter+7));
        if(a.state==BETROTHED)f.add(CONCEDE,"退婚","守信减少 5 点，家长交情减少 6 点。退婚后不能反悔。",here);
        if(a.job==null){
            f.line(direction(c,i));
            if(a.willing()&&a.choice==0&&a.jobs<SHARED_JOBS&&!a.unsettled())
                f.orders.sort(java.util.Comparator.comparingInt(o->priority(o.packet()&31,ready)));
        }
        if(a.retry>today&&a.willing())f.line("第 "+a.retry+" 日后可再表明心意");
        if(h.reconsider>today)f.line("和离后第 "+h.reconsider+" 日可再谈婚事");
        return meeting(c,i,f);
    }
    // A commission remains optional even when enough goodwill has been
    // earned by visits, letters and witnessed deeds alone.
    private static int priority(int action,boolean ready){
        return switch(action){
            case DECLARE,TELL,LIE -> ready?0:4;
            case CHAT,LETTER -> 1;
            case FRIENDSHIP -> 2;
            case ACCEPT -> 3;
            default -> 0;
        };
    }
    private static void parent(Campaign c,int i,Folio f,String gate){
        var h=c.household;var a=h.people[i];
        String parent=LORDS[PARENT[i]],when=Folio.delay(c,a.replyDay+28);
        if(awaiting(c,i)){
            int value=familyScore(c,i);
            f.line(kin(i)).line(BookRows.line("家长交情",c.audience.bonds[PARENT[i]].trust+" 点"))
                .line(BookRows.line("家长态度",value+" 点"));
            boolean visit=mustVisit(c,i),there=face(c,i);
            String lock=visit&&!there?"去"+Folio.site(c,parentSite(c,i))+"当面拜访":
                !eligible(c)&&!there?"到聚落送信或当面问":h.enacted==c.day()?"明日再议":
                a.reply==OPPOSED?when:"";
            f.add(VISIT,(there||visit?"当面拜访":"致信")+parent,noParent(c,i)?"被俘或流亡，需等二十八天。":
                "满 50 点赞成，25 至 49 点会提条件，低于 25 点反对。",lock);
        }
        if(a.reply==TERMS){
            var offer=FamilyJob.begin(c,i,PARENTAL);
            f.line(offer.title(i)).line(offer.preview(c,i));
            f.add(EARN,"凭自己的名望","声望须满 40 点",lock(gate,c.renown<40,"还差 "+(40-c.renown)+" 点声望"));
            if(TownHouse.open(c,h))f.add(PAY,SideWords.PROOF_LABEL,
                SideWords.PROOF_VALUE.replace(FamilyText.SITE,Folio.site(c,h.house)),gate);
            else f.add(PAY,SideWords.PUBLIC_PROVIDE,/* @retired 9481 */ SideWords.PUBLIC_SILVER /* @retired 9482 */,lock(gate,c.gold<240,missing(c,240)));
            f.add(PARENT_JOB,"答应这件差事",FamilyWords.at(c,i,"errand"),gate);
        }
        if(a.reply==OPPOSED||a.reply==NO_REPLY&&noParent(c,i)&&!a.quiet){
            String reason=a.reply==NO_REPLY&&!when.isEmpty()?when:
                lock(gate,a.affinity<16,"情分须达 16");
            f.add(SECRET,a.reply==NO_REPLY?"由她作主":SideWords.PRIVATE_AGREE /* @retired 9486 */,a.reply==NO_REPLY?"等满二十八日不扣家长交情":
                SideWords.PRIVATE_EFFECT /* @retired 9488 */,reason);
        }
        if(a.reply==BLESSING||a.reply==CONDITION||a.reply==PRIVATE||
                a.reply==NO_REPLY&&a.quiet){
            boolean home=a.reply==BLESSING||a.reply==CONDITION||TownHouse.open(c,h)||c.domain.held(c)>0||c.gold>=240;
            String reason=lock(gate,a.affinity<16,"情分须达 16");
            reason=lock(reason,!home,SideWords.HOME_TERM); /* @retired 9490 */
            reason=lock(reason,c.here<0||!accessible(c,c.here),"请到安全聚落相见");
            f.line(SideWords.VOW_HINT).line(SideWords.LATE_ONE).line(SideWords.LATE_TWO);
            f.add(WeddingPlans.FLEXIBLE,SideWords.PLEDGE_FLEX,SideWords.PLEDGE_HINT,reason);
            f.add(ENGAGE,"定下婚期",/* @retired 9493 */ /* @retired 9494 */ SideWords.ACTIVE_PROMISE+(a.reply==BLESSING?"。婚礼后获得 240 银嫁妆":""),reason);
        }
    }
    private static void contact(Campaign c,int i,Household.Bond a){
        a.lastContact=c.day();
        if(a.met==0)a.met=c.day();
        if(c.household.married(i))c.household.lastVisit=c.day();
    }
    private static void task(Campaign c,Household h,int i,int kind){
        var a=h.people[i];
        if(kind==SECOND&&i==7)pass(c,7,c.day()+4);
        a.job=FamilyJob.begin(c,i,kind);
        if(kind==PARENTAL)h.reply(c,i,"errand",1);
        else h.say(c,i,kind==FIRST?"one":kind==SECOND?"two":"mend");
    }
    private static void report(Campaign c,Household h,int i,boolean success){
        var a=h.people[i];int kind=a.job.kind;String line=a.job.response;
        boolean expired=a.job.expired;a.job=null;
        if(kind==FIRST||kind==SECOND){
            a.lastJob=c.day();
            if(success){a.jobs++;a.change(3);}
            if(success||expired){
                h.replyExact(c,i,success?line:kind==FIRST?"onefail":"twofail",0);
                return;
            }
        }
        if(!success){
            if(kind==WISH)a.wishDay=0;
            a.credit=0;c.message="已交还差事";return;
        }
        else if(kind==REPAIR){
            a.change(3);
            if(a.credit!=0){a.grievance&=~a.credit;a.credit=0;}
            else a.fixed=true;
            h.say(c,i,"mended");
        }
        else if(kind==PARENTAL){a.reply=CONDITION;h.reply(c,i,"errandend",1);}
        else if(kind==WISH)FamilyWishes.report(c,i,true);
    }
    private static String yearsTogether(int days,Household.Bond a){
        if(days<3*YEAR)return "old";
        return switch(a.visits++%(days>=8*YEAR?3:2)){case 0->"old";case 1->"old2";default->"old3";};
    }
    static void choose(Campaign c,int i,int action){
        Household h=c.household;var a=h.people[i];var j=a.job;
        int today=c.day();
        switch(action){
            case INTRO->{
                contact(c,i,a);a.chats=0;h.say(c,i,"first");
            }
            case CHAT->{
                Chat visit=a.state==MARRIED||a.state==BETROTHED?null:chat(c,a);
                contact(c,i,a);a.lastTalk=today;
                if(a.state==MARRIED)h.say(c,i,h.separated>0?"away":h.homecoming>=0?"hometown":h.travelling(i)?"road":h.plan==ESTATE?"job":
                    today>=h.marriage+YEAR?yearsTogether(today-h.marriage,a):(a.visits++&1)==0?"home2":"home1");
                else if(a.state==BETROTHED)h.say(c,i,"waiting");
                else{
                    if(visit.counted())a.chats++;
                    if(visit.casual())a.visits++;
                    if(visit.gain())a.change(1);
                    if(visit.key().equals("uneasy"))a.uneasy=true;
                    h.say(c,i,visit.key());
                }
            }
            case LETTER->{
                a.lastLetter=a.lastContact=today;
                if(a.ashes(c))h.reply(c,i,"ashes",2);
                else if(h.married(i)){
                    h.lastLetter=today;
                    h.reply(c,i,h.separated>0?"coldletter":h.homecoming>=0?"hometown":"letter"+(1+a.letters++%2),2);
                }
                else{if(!a.unsettled()&&a.affinity<13)a.change(1);h.reply(c,i,"write"+(1+a.letters++%4),2);}
            }
            case ACCEPT->{task(c,h,i,a.jobs+1);a.lastContact=today;}
            case REPAIR_JOB->{a.credit=0;task(c,h,i,REPAIR);}
            case SPEAK->{a.credit=Integer.lowestOneBit(a.grievance);task(c,h,i,REPAIR);}
            case TRUTH->{a.grievance&=~FamilyPast.SILENCE;a.change(3);contact(c,i,a);h.say(c,i,"x14");}
            case CANCEL_ORDER,WOUNDED_ONLY,REQUISITION->{
                contact(c,i,a);a.notice|=8;
                if(action==REQUISITION)h.breach(c,i,false);
                else h.say(c,i,action==CANCEL_ORDER?"x10":"x11");
            }
            case READ_BACK->{contact(c,i,a);a.notice|=4;h.say(c,i,"x12");}
            case PARENT_JOB->task(c,h,i,PARENTAL);
            case PROCEED->{
                if(!j.finish()){j.act(c,i);return;}
                contact(c,i,a);report(c,h,i,!j.expired);
            }
            case RESUME->{c.waitHours(j.waitLength(c,i),false);return;}
            case FAST,FUND->{
                if(action==FUND)c.gold-=240;
                j.advance(c,i);return;
            }
            case REFUSE->report(c,h,i,false);
            case ASK_A,ASK_B,ASK_C->{
                contact(c,i,a);a.choice=action-ASK_A+1;a.disputed=today;
                if(i==4&&a.choice==1&&c.stories.stores(c)==2)a.grainDue=today+14;
                a.change(a.choice==1?4:a.choice==2?1:-4);
                h.say(c,i,"say"+(char)('A'+a.choice-1));
            }
            case FRIENDSHIP,LET_GO->{
                if(action==LET_GO)h.detach(c,FRIEND);
                contact(c,i,a);a.platonic();a.change(0);h.say(c,i,"pals");
            }
            case TELL,LIE->{
                int second=other(h,i);if(second<0)return;
                if(action==TELL){
                    contact(c,i,a);contact(c,second,h.people[second]);
                    h.people[second].platonic();a.truth|=1<<second;h.say(c,i,"clear");
                }else{
                    h.people[second].change(-4);a.change(-4);h.people[second].retry=a.retry=today+28;
                    c.honour.mark(c,Honour.WORD,-2,"隐瞒往来");h.say(c,i,"lie");
                }
            }
            case DECLARE->{
                contact(c,i,a);
                if(c.honour.value(c,VALUE[i])<=-8){
                    a.declined++;a.retry=today+28;
                    if(a.declined>=2)a.platonic();
                    h.say(c,i,"no");
                }else{
                    a.state=CONSENT;a.confessed=today;a.change(3);h.pair=i;h.say(c,i,"yes");
                }
            }
            case VISIT->response(c,i);
            case EARN,PAY->{
                if(action==PAY&&TownHouse.open(c,h)){
                    a.reply=CONDITION;a.replyDay=today;
                    h.remember(c,i,SideWords.PROOF_LABEL,SideWords.OWN_AGREED.replace(FamilyText.SITE,Folio.site(c,h.house)));
                    break;
                }
                if(action==PAY)c.gold-=240;
                a.reply=CONDITION;a.replyDay=today;c.message="家长已首肯，成婚时没有嫁妆。";
            }
            case SECRET->{
                if(a.reply==NO_REPLY){a.quiet=true;h.say(c,i,FamilyWords.alone(i));}
                else{a.reply=PRIVATE;h.say(c,i,"quiet");}
            }
            case WeddingPlans.FLEXIBLE->WeddingPlans.promise(c,i);
            case ENGAGE->promise(c,i,c.here);
            case CONCEDE->dismiss(c,h,false);
            default->{return;}
        }
        if(action!=CHAT&&action!=LETTER&&action!=INTRO)h.enacted=today;
    }
}
