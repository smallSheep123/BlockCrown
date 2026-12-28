package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.ParleyText.*;

/** Friendship follows a lord, not a faction. Only Audience owns the actual trust score. */
public final class Relations {
    static final int FRIEND=0,GAIN=1,RIGHT=2,MIGHT=3;
    static final String[] REASON={"交情","利害","公道","兵势"};
    static final int[] LIKES={3,2,0,1,2,0,1,0,1,0,1,2,2,2,3,2};
    static final int[] HATES={2,3,3,0,1,1,0,3,2,3,0,1,0,3,1,3};
    static final int[] OLD={-1,-1,10,7,8,-1,-1,3,4,-1,2,-1,-1,15,-1,13};
    private static final String[] TRAITS={
        "好面子，怕人揭短","护着村里人，记事清楚","爽快，嘴碎，不欠赌债","抠门，认死理",
        "客气，心里有愧","护短，话少","多疑，睡不好","随和，只在意手下",
        "事事先算粮","胆小，怕再出错","直接谈价，嘴硬","办事慢，怕担假账",
        "守规矩，不讲私情","要人把话说全","爱热闹，要排场","凡事问大伙儿"};
    static final int PASS=1,MEDIATE=2,TRUCE=3,LOAN=4,RECRUIT=5;
    static final String[] SUBJECTS={"","借道","说和","求和","借钱","招揽"};
    static final int PEACEFUL=1,SUPPLY=2;
    static final int HALL=800;
    public static final int GATES=820,FIELD=821,RAMPART=822,DRAFT=830;
    static final class Deal {
        int next,visit=-80,sorry=-80,past,known,grace;
        int loan,due,bank=-1,pledge,until,realm=-1;
        // One history per negotiator, independent of their current flag.
        // Pair slots retain dates of actual credit, not just the last conversation.
        int[] practice;
        int paidLoanDay;
        static final int CREDITS=2*(4+16);
        boolean dates(int today){
            if(paidLoanDay<0||paidLoanDay>today||loan!=0&&paidLoanDay!=0)return false;
            if(practice==null)return true;
            if(practice.length!=CREDITS)return false;
            for(int when:practice)if(when<0||when>today)return false;
            return true;
        }
        int subject,appeal=-1,other=-1,terms,side=-1,day,channel;
        int revision,hail,mode,replyTime,banner=-1;
        String reply="",witness="",receipt="";
        // The contract keeps the original flag for its history. A succession
        // transfers the treasury, not a personal debt to the lord's new liege.
        int treasury(Campaign c){return c.compact.decrees.effective(bank);}
        int supplySide(Campaign c){return c.compact.decrees.effective(realm);}
        void reset(){
            subject=terms=channel=day=0;appeal=other=side=-1;revision++;
        }
        boolean valid(){
            return next>=0&&known>=0&&known<16&&revision>=0&&loan>=0&&(loan==0||loan==120||loan==240)&&
                (loan==0?due==0&&bank==-1:due>=-1&&due!=0&&bank>=0&&bank<=CROWN)&&
                pledge>=0&&pledge<=2&&(pledge==0?until==0&&realm==-1:until>0&&realm>=0&&realm<=CROWN)&&
                subject>=0&&subject<=RECRUIT&&appeal>=-1&&appeal<4&&other>=-1&&other<16&&
                side>=-1&&side<=AMBER&&terms>=0&&terms<=4&&channel>=0&&channel<=3&&
                banner>=-1&&banner<=CROWN&&day>=0&&replyTime>=0&&hail>=0&&mode>=0&&mode<=3&&
                (subject==0?terms==0&&appeal==-1&&other==-1&&side==-1&&channel==0:
                  channel>0&&side>=0&&day>0&&(subject==MEDIATE||other<0)&&(appeal<0||subject!=MEDIATE||other>=0)&&
                  (terms==0||subject==RECRUIT&&appeal>=0))&&
                reply!=null&&reply.length()<460&&witness!=null&&witness.length()<130&&
                receipt!=null&&receipt.length()<=240;
        }
    }
    private static Deal[] init(){var a=new Deal[16];for(int i=0;i<16;i++)a[i]=new Deal();return a;}
    Deal[] ties=init();
    public Oarsman oar=new Oarsman();
    public DefenceParley wall=new DefenceParley();
    public FieldParley field=new FieldParley();
    public SiegeTerms gates=new SiegeTerms();
    public PeaceTerms peace=new PeaceTerms();
    public boolean mayParley(Campaign c){return field.available(c)||wall.available(c);}
    void interrupted(){
        for(Deal d:ties)if(d.subject!=0)d.reset();
        field.start();wall.start();
    }
    int[] support=new int[9],familyVoice=new int[9];
    int credit,debit;
    public static String standing(int v){
        return v< -5?"结怨":v<0?"有过节":v<4?"面熟":v<9?"说得上话":v<14?"朋友":"过命的交情";
    }
    public static String trait(int hero){return hero>=0&&hero<16?TRAITS[hero]:"";}
    static int trust(Campaign c,int hero){return c.audience.bonds[hero].trust;}
    static void adjust(Campaign c,int hero,int delta){Council.trust(c,hero,delta*5);}
    /** Give each choice a separate quotation. A changed fee, consequence or
     * lock invalidates that old choice without invalidating another one. */
    static Sheet quoted(Folio f,java.util.function.IntUnaryOperator consequences){
        for(int i=0;i<f.orders.size();i++){
            var offer=f.orders.get(i);int action=offer.packet()&31;
            int stamp=java.util.Objects.hash(f.edition,offer.label(),offer.hint(),offer.blocked(),consequences.applyAsInt(action));
            f.orders.set(i,option(f.node,stamp,action,offer.label(),offer.hint(),offer.blocked()));
        }
        return f.sheet();
    }
    static String delta(int n){return n==0?" 0":n<0?" −"+(-n):" +"+n;}
    record Movement(int trust,int word,int home,int suspicion){
        static Movement at(Campaign c,int id){
            int realm=Negotiation.watched(c)?c.career.realm:-1;
            return new Movement(Relations.trust(c,id),c.honour.value(c,Honour.WORD),realm,realm<0?0:c.compact.suspicion[realm]);
        }
        String result(Campaign c,int id){
            int seen=Relations.trust(c,id)-trust,promise=c.honour.value(c,Honour.WORD)-word;
            int watch=home<0?0:c.compact.suspicion[home]-suspicion;
            return (seen==0?"":"，交情"+delta(seen)+" 点")+(promise==0?"":"，守信"+delta(promise)+" 点")+
                (watch==0?"":"，本国猜忌"+delta(watch)+" 点");
        }
    }
    static boolean companion(Campaign c,int id){
        return c.tales.with(id)&&c.tales.links[id].phase==Tales.FRIEND&&!c.stories.silent(id)&&!c.stories.estranged(id);
    }
    static boolean coins(int hero){return hero!=4&&hero!=5&&hero!=11&&hero!=14;}
    static int fee(Campaign c,int hero){return Audience.landed(c,hero)?420:220;}
    static int supplies(int hero){return Audience.amount(Audience.good(hero))*2;}
    static String suppliesName(int hero){return GOODS[Audience.good(hero)]+" "+supplies(hero)+" 份";}
    public int debt(int hero){return hero<0||hero>=16?0:ties[hero].loan;}
    public boolean overdue(int hero){return hero>=0&&hero<16&&ties[hero].due<0;}
    public boolean pledged(int hero){return hero>=0&&hero<16&&ties[hero].pledge!=0;}
    public String promise(int hero){
        if(!pledged(hero))return "";
        Deal d=ties[hero];
        return "第 "+d.until+" 日前"+(d.pledge==SUPPLY?"交付"+suppliesName(hero):"不攻其地，不追其军");
    }
    public String obligations(int hero){
        if(hero<0||hero>=ties.length)return "";
        Deal d=ties[hero];
        String due=d.loan<=0?"":"尚欠 "+d.loan+" 银，"+(d.due<0?"已逾期":"第 "+d.due+" 日到期");
        String oath=promise(hero);
        if(due.isEmpty()||oath.isEmpty())return due+oath;
        return d.due<d.until?due+"，"+oath:oath+"，"+due;
    }
    /** A read-only summary of the actual audience. Eligibility is permission to
     * ask, never a prediction that the other party will grant the loan. */
    public record Contact(String channel,int request,int debt,int due,String condition){}
    public Contact contact(Campaign c,int hero){
        if(hero<0||hero>=ties.length)return new Contact("",0,0,0,"");
        return Negotiation.contact(c,hero);
    }
    int count(boolean loan){
        int total=0;for(var d:ties)if(loan?d.loan>0:d.pledge!=0)total++;return total;
    }
    public boolean learned(Campaign c,int id,int claim){
        return trust(c,id)>=6||companion(c,5)||(ties[id].known&(1<<claim))!=0;
    }
    public int preference(Campaign c,int id,int claim){
        if(id<0||id>=16||claim<0||claim>3)return 0;
        int likes=claim==LIKES[id]?20:claim==HATES[id]?-15:5;
        if(claim==RIGHT){
            if(id==0&&Household.outcome(c,8,3,1))likes=5;
            if(id==4&&Household.outcome(c,12,3,1))likes=25;
            if(id==6&&Household.outcome(c,14,3,1))likes=10;
            if(id==8&&(Household.outcome(c,16,3,1)||!c.stories.issued(8)&&Household.outcome(c,16,2,3)))likes=5;
        }
        if(claim==FRIEND&&(id==10&&Household.outcome(c,18,3,2)||id==12&&
            (Household.outcome(c,20,3,1)||Household.outcome(c,20,3,2))))likes=5;
        return likes;
    }
    public String personality(Campaign c,int id){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<4;i++)if(learned(c,id,i)){
            int n=preference(c,id,i);if(!b.isEmpty())b.append("，");
            b.append("谈").append(REASON[i]).append(delta(n)).append(" 点");
        }
        return b.isEmpty()?"还摸不准":b.toString();
    }
    public int proposal(Campaign c,int side){
        if(side<0||side>=9)return 0;
        for(int id=0;id<16;id++)if(trust(c,id)<=-6){
            Party p=lord(c,id);if(p!=null&&p.faction==side&&!c.compact.absent(c,id))return -5;
        }
        return 0;
    }
    void advocate(Campaign c,int side,int days){
        if(WarCouncil.side(side))support[side]=Math.max(support[side],c.day()+days);
    }
    int backing(Campaign c,int side){return WarCouncil.side(side)&&c.day()<Math.max(support[side],familyVoice[side])?10:0;}
    public String goodwill(Campaign c,int id){
        int bond=trust(c,id);
        if(bond<=-6||bond>=9)return line("交往",id,bond<0?0:bond<14?1:2);
        return "";
    }
    private boolean voidPledge(Campaign c,int hero,Deal d){
        Party p=lord(c,hero);
        // A provision order to a serving general survives the change of
        // crown. Don't award peace credit for inheriting one's former foe.
        int side=d.pledge==SUPPLY?d.supplySide(c):d.realm;
        if(p==null||p.faction!=side||c.domain.lands(c,side)==0&&c.war.nations[side].exile<=c.day())return true;
        if(side!=d.realm&&c.compact.detained(hero)==Compact.RETIRED&&c.compact.absent(c,hero))return true;
        if(d.pledge==PEACEFUL&&c.career.attached>=0){
            var attached=c.parties.get(c.career.attached);
            if(attached.camp>=0&&c.sites.get(attached.camp).lord==hero)return true;
        }
        return false;
    }
    boolean currentPledge(Campaign c,int hero){
        return pledged(hero)&&!voidPledge(c,hero,ties[hero]);
    }
    private void clear(Deal d){d.pledge=d.until=0;d.realm=-1;d.revision++;}
    // Deadlines keep running while the signatory is unavailable. Never date an
    // old reply anew or have a prisoner issue a fresh letter. A travelling
    // recipient can still receive a letter abroad from an available lord.
    private String notice(Campaign c,int id,int how,String words,String changes){
        Deal d=ties[id];
        d.replyTime=c.time;d.witness="";
        if(how==0||c.compact.absent(c,id)){
            d.reply="";d.mode=0;
            return LORDS[id]+changes;
        }
        d.reply=words;d.mode=how;
        return LORDS[id]+"：“"+d.reply+"”";
    }
    void settle(Campaign c,int id,boolean kept){
        settle(c,id,kept,Movement.at(c,id),Negotiation.LETTER);
    }
    void settle(Campaign c,int id,boolean kept,Movement before,int how){
        var d=ties[id];if(d.pledge==0)return;
        String action=d.pledge==SUPPLY?"交付"+suppliesName(id):"不攻其地，不追其军";
        clear(d);
        if(kept){
            if(credit<4){credit++;c.honour.mark(c,Honour.WORD,1,"对"+LORDS[id]+"守信");}
            if(trust(c,id)<12)adjust(c,id,1);
        }else{
            adjust(c,id,-4);fail(c,2,"对"+LORDS[id]+"失约");
        }
        String changes=before.result(c,id);
        d.receipt=(kept?"践诺":"失约")+"，"+action+(how==Negotiation.ENEMY?"，邮资 12 银":"")+changes+"。";
        Folio.reply(c,lord(c,id).faction,c.here,kept?"践诺":"失约",
                notice(c,id,how,line("承诺",LIKES[id],kept?0:1),changes));
    }
    void fail(Campaign c,int amount,String why){debit=Math.min(100000,debit+amount);c.honour.mark(c,Honour.WORD,-amount,why);}
    void pursuit(Campaign c,int id,boolean site){
        int hero=site?c.sites.get(id).lord:c.parties.get(id).hero;
        if(hero<0||hero>=16)return;
        Deal d=ties[hero];
        if(d.pledge==PEACEFUL){if(voidPledge(c,hero,d))clear(d);else settle(c,hero,false);}
    }
    void day(Campaign c){
        field.day(c);wall.day(c);gates.day(c);peace.day(c);oar.day(c);
        for(int i=0;i<16;i++){
            Deal d=ties[i];int t=trust(c,i),today=c.day();
            if(t<0&&t<d.past)d.grace=today+28;
            if(t<0&&t> -6&&d.grace>0&&today>=d.grace){adjust(c,i,1);d.grace=today+28;}
            d.past=trust(c,i);
            String first="";
            if(d.pledge!=0){
                if(voidPledge(c,i,d))clear(d);
                else if(today>=d.until){settle(c,i,d.pledge==PEACEFUL);first=d.receipt;}
            }
            if(d.loan>0&&d.due>0&&today>d.due){
                var before=Movement.at(c,i);
                d.due=-1;d.revision++;adjust(c,i,-4);fail(c,2,"未按期归还"+LORDS[i]+"的借款");
                String changes=before.result(c,i);
                d.receipt=first+"借款逾期，尚欠 "+d.loan+" 银"+changes+"。";
                Folio.reply(c,d.treasury(c),-1,"借款逾期，尚欠 "+d.loan+" 银",
                        notice(c,i,Negotiation.LETTER,line("催款",LIKES[i]),changes));
            }
            if(d.subject!=0&&(d.day!=today||d.banner!=c.career.realm||c.compact.absent(c,i)||lord(c,i).faction!=d.side))d.reset();
        }
    }
    public boolean valid(Campaign c){
        if(familyVoice==null||familyVoice.length!=9)return false;
        for(int day:familyVoice)if(day<0)return false;
        if(wall==null||!wall.valid(c)||oar==null||!oar.valid(c)||field==null||!field.valid(c)||gates==null||!gates.valid(c)||peace==null||!peace.valid(c))return false;
        if(ties==null||ties.length!=16||support==null||support.length!=9||credit<0||credit>4||debit<0||debit>100000)return false;
        for(var d:ties)if(d==null||!d.valid()||!d.dates(c.day()))return false;
        for(int day:support)if(day<0)return false;
        return count(true)<=2&&count(false)<=3;
    }
}
