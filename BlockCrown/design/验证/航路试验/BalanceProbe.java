package cn.blockcrown.sim;

import java.util.*;
import static cn.blockcrown.sim.Professions.PARLEY;

/** Read-only observations around the two published replays, without mutating
 * quotes, standings, input stocks, the game clock or the sequence of commands. */
public class BalanceProbe extends MerchantCareers {
    private final Map<Integer,Integer> attempts = new TreeMap<>();
    private final Map<String,Integer> idle = new TreeMap<>();
    private int duplicates, batches, yielded, unnumbered, repeatedYield, opening, first, last;
    private static boolean ledger;
    private String end;
    private int ticks;
    private static void logEncounter(Object... fields){
        System.out.println("!"+String.join("\t",Arrays.stream(fields).map(String::valueOf).toList()));
    }
    @Override void observed(NavalDuel d){
        ticks=d.now();
        if(d.raiderHeavy()!=c.naval.heavyRaider(c))throw new AssertionError("Hull class changed after briefing");
        if(d.phase()==NavalDuel.Phase.BOARD)end="接舷";
        else if(d.own.hp()<=0)end="我沉";
        else if(d.foe.hp()<=0)end="敌沉";
        else if(!d.ended()&&ticks==1300)end="脚本停手";
        else throw new AssertionError("Unclassified battle "+d.phase()+" at "+ticks);
    }

    BalanceProbe(long seed, Plan plan){super(seed,plan);}
    static void emit(Object... fields){
        System.out.println("@"+String.join("\t",Arrays.stream(fields).map(String::valueOf).toList()));
    }
    @Override void mission(){
        int id=c.naval.contact();
        int count=id<0?0:attempts.merge(id,1,Integer::sum);
        int before=scared,tollsBefore=bribes,retreats=withdraw,time=c.time;
        var n=c.naval;var a=n.calls;
        boolean heavy=n.heavyRaider(c),escort=n.escort();
        int previous=a.previous(c),nerve=a.nerve(c),need=a.need(c),wins=n.victories(),wings=n.fleet.manned(c);
        String opening=a.available(c)?a.openingKey(c):"-";
        String route=escort?(n.hired()<0?"常规护航":"随船单"):n.pursuing()?"巡缉":n.responding()?"驰援":n.underway()!=null?"运货":"自运";
        boolean mayHail=a.available(c)&&nerve>=need;
        end="-";ticks=0;
        super.mission();
        String decision=scared>before?"喊退":bribes>tollsBefore?"付钱":withdraw>retreats?"撤回":"交战";
        if(c.mission.active()||decision.equals("交战")!=!end.equals("-"))throw new AssertionError("Unsettled decision");
        if(ledger)logEncounter(plan,seed,time,pirates,route,id<0?0:id-NavalTraffic.TRADERS+1,heavy?"重弩船":"快袭桨艇",
            escort?1:0,previous,wins,wings,nerve,need,opening,decision,end,ticks);
        if(plan==Plan.SEA_BOW&&nerve==3&&((scared>before)!=(!heavy&&previous==0)))
            throw new AssertionError("Three-point bow trade");
        if(plan==Plan.SEA_WING&&nerve==4&&wins>=2&&wings==1&&
            (scared>before)!=(heavy?previous==0:previous<=1))throw new AssertionError("Four-point wing trade");
        if(plan==Plan.SEA_MIX&&(wins<2)!=decision.equals("交战"))throw new AssertionError("Mixed strategy");
        if(scared==before)return;
        if(!mayHail || c.mission.active())throw new AssertionError("Unresolved hail at day "+c.day());
        if(id<0)unnumbered++;
        else{
            yielded++;
            if(count>1)duplicates++;
            // A contact number denotes a pirate slot, not a particular living crew.
            if(!threatened.add(id))repeatedYield++;
        }
    }
    private final Set<Integer> threatened = new HashSet<>();
    @Override void tick(){
        int day=c.day();
        super.tick();
        if(day==c.day()||c.enterprise.count()==0)return;
        if(c.day()!=day+1)throw new AssertionError("Missed a dawn");
        var w=c.enterprise.shop(0);
        if(w.site()!=0||w.hold())throw new AssertionError("Wrong market or output policy");
        opening=w.opening();
        // Snapshot after the entire dayEnd, not an internal stop-reason counter.
        if(w.paid()==0)idle.merge(c.enterprise.status(c,w),1,Integer::sum);
        else{if(first==0)first=day+1;last=day+1;batches++;}
    }
    void collect(int days){
        run(days);
        if(checks!=days/7)throw new AssertionError("restore "+checks);
        if(c.enterprise.count()>0){
            var w=c.enterprise.shop(0);
            if(batches!=w.runs()||batches+idle.values().stream().mapToInt(i->i).sum()!=c.day()-opening)
                throw new AssertionError("Missing workshop day");
            emit(plan,seed,c.gold,checks,"shop",w.runs(),w.margin(),first,last,opening,idle);
        }else{
            if(unnumbered+yielded!=scared)throw new AssertionError("Bad count");
            emit(plan,seed,c.gold,checks,"sea",pirates,scared,yielded,duplicates,repeatedYield,attempts);
        }
    }
    static final class Borrower extends BargainBench {
        List<Integer> days=new ArrayList<>();
        int reused;
        Borrower(long k,Protocol mode){super(k,mode);}
        @Override void meet(int id){
            int wins=success;
            int xp=c.professions.points(PARLEY),at=c.day();
            super.meet(id);
            if(success>wins){
                if(!days.isEmpty()){
                    if(at<days.get(days.size()-1)+7)throw new AssertionError("Bypassed cooldown");
                    reused+=c.professions.points(PARLEY)-xp;
                }
                days.add(at);
            }
        }
        void collect(int elapsed){
            run(elapsed);
            if(success!=days.size()||checks!=elapsed/7)throw new AssertionError("Talk counts");
            emit(policy,seed,c.gold,checks,"hall",success,c.professions.points(PARLEY),reused,paidBack,
                c.relations.debt(1),days);
        }
    }
    public static void main(String[] args){
        int days=Integer.parseInt(args[0]),runs=Integer.parseInt(args[1]);
        ledger=args.length==3&&"ledger".equals(args[2]);
        boolean sea=ledger||args.length==3&&"sea".equals(args[2]);
        if(sea)header();
        if(ledger)logEncounter("plan","seed","time","event","route","ship","hull","escort","previous","winsBefore",
            "manned","nerve","need","opening","decision","end","ticks");
        emit("plan","seed","cash","reloads","type","A","B","C","D","E","trace");
        var plans=ledger?List.of(Plan.SEA_BOW,Plan.SEA_FLEET,Plan.SEA_LOOSE,Plan.SEA_WING,Plan.SEA_MIX,Plan.SEA_PAY):
            List.of(Plan.BAKER,Plan.ARMOUR,Plan.SEA_BOW,Plan.SEA_FLEET,Plan.SEA_LOOSE);
        for(Plan p:plans){
            if(sea&&!p.name().startsWith("SEA_"))continue;
            for(int i=0;i<runs;i++)new BalanceProbe(SEEDS[i],p).collect(days);
        }
        if(sea)return;
        for(var p:List.of(BargainBench.Protocol.LOAN,BargainBench.Protocol.CREDIT,BargainBench.Protocol.CONVINCE)){
            for(int i=0;i<runs;i++)new Borrower(SEEDS[i],p).collect(days);
        }
    }
}
