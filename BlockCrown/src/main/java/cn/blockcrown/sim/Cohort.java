package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;
import static cn.blockcrown.sim.WarCouncil.week;
import static cn.blockcrown.sim.Compact.has;

/** Three named identities occupy ordinary troop slots, not a second pool of soldiers.
 * Their recovery queue is separate because each wound has an individual return date. */
public final class Cohort {
    static final String[] NAME={"阿粟","石满","小杵"},RELIC={"木勺","断矛","半封家书"};
    private static final String[] WORDS={"今天的碗多摆了一只。阿粟在的时候，从没数错过。","石满最怕没人记得。你念名字的时候大声点，行吗？",
        "小杵就写了一句‘一切都好’。后头的谁来写？我可不行。"};
    private static final String[] STATE={"在队","重伤","被俘","返乡","阵亡"};
    public static String stateName(int code){return STATE[code];}
    public static final int READY=0,WOUNDED=1,CAPTURED=2,HOME=3,DEAD=4;
    public int[] status=new int[3],role=new int[3],until=new int[3],fallen=new int[3],keepsake=new int[3];
    private int[] edition=new int[3];
    private int battles,recall,post;
    int voice;
    boolean quicker;
    private transient int down=-1;
    void bind(Campaign c){
        int id=0;
        for(int arm=0;arm<4&&id<3;arm++)for(int slot=0;slot<c.troops[arm]&&id<3;slot++)role[id++]=arm;
        for(;id<3;id++)status[id]=HOME;
    }
    int member(Campaign c,int arm,int seat){
        if(arm<0||arm>=4||seat<0||seat>=c.troops[arm])return -1;
        for(int i=0;i<3;i++)if(status[i]==READY&&role[i]==arm&&seat--==0)return i;
        return -1;
    }
    int ordinary(Campaign c,int arm){
        if(arm<0||arm>=4)return 0;
        int n=c.troops[arm];
        for(int i=0;i<3;i++)if(status[i]==READY&&role[i]==arm)n--;
        return Math.max(0,n);
    }
    void promote(int id,int arm){role[id]=arm;edition[id]++;}
    int injured(){
        int n=0;for(int s:status)if(s==WOUNDED)n++;
        return n;
    }
    int wages(Campaign c){
        int n=0;
        for(int i=0;i<3;i++)if(status[i]==WOUNDED)
            n+=TroopKit.pay(role[i],ComradeLook.equipped(c,i));
        return n;
    }
    private static final int[][] SUBSTITUTES={{0,2,1},{1,0,2},{2,0,1}};
    String replacement(int id){return replacement(null,id);}
    String replacement(Campaign c,int id){
        for(int i:SUBSTITUTES[id]){
            if(c==null?status[i]==READY:ComradeLook.present(c,i))return NAME[i];
        }
        return id==0?"伙夫":id==1?"老卒":"文书";
    }
    private int random(Campaign c,int bound,int i,int branch){
        long seed=c.seed+0x9e3779b97f4a7c15L*(battles+1L)+i*5231L+branch*31337L;
        seed=(seed^seed>>>30)*0xbf58476d1ce4e5b9L;
        seed=(seed^seed>>>27)*0x94d049bb133111ebL;
        return (int)Math.floorMod(seed^seed>>>31,(long)bound);
    }
    private void remove(Campaign c,int i,int reason){remove(c,i,reason,false);}
    private void remove(Campaign c,int i,int reason,boolean ordered){
        c.roster.named(c,i,reason);
        status[i]=reason;edition[i]++;
        until[i]=reason==WOUNDED?c.day()+(c.tales.with(0)?5:7)-(i==1&&quicker?2:0):reason==CAPTURED?c.day()+28:0;
        if(reason==WOUNDED&&i==1)quicker=false;
        if(reason==DEAD){fallen[i]=Math.max(1,c.battles+1);c.wagon.fallen(c,i);}
        String line=NAME[i]+STATE[reason];
        if(reason==WOUNDED)line+="，第 "+until[i]+" 日归队";
        if(reason==CAPTURED)line+="，可在军旅簿赎回";
        if(ordered)RanksTalk.moved(c,i,1,has(recall,i),line+"。全队日饷 "+c.wages()+" 银");
        else{c.note(line);c.compact.news(c,-1,c.here,"同袍"+NAME[i],line);}
    }
    private void restore(Campaign c,int i,int action){
        c.roster.named(c,i,READY);
        status[i]=READY;until[i]=0;edition[i]++;c.troops[role[i]]++;
        String text=NAME[i]+"归队，任"+UNITS[role[i]];
        if(action>0)RanksTalk.moved(c,i,action,false,text+(action==2?"，换俘 1 人":action==3?"，赎金 "+S/2+" 银":""));
        else c.note(text);
    }
    private int troops(Campaign c,int arm,int n){
        int count=c.troops[arm],mask=0;
        if(n==0||count==0)return 0;
        for(int seat=0;seat<3;seat++){
            int id=member(c,arm,seat);if(id<0)break;
            // Sample without replacement. Removing a named soldier cannot also
            // be charged to the ordinary casualty pool of that same arm.
            if(down>=0?has(down,id):random(c,count-seat,id,arm)<n){
                mask|=1<<id;if(--n==0)break;
            }
        }
        return mask;
    }
    /** The field roster checked the living berth and debits it once. */
    void wreck(Campaign c,int i){remove(c,i,WOUNDED);}
    /** Ambush fallback, without another death or capture roll. */
    boolean fieldWound(Campaign c,int limit){
        int[] ranks=ComradeLook.deployment(c,limit);
        for(int arm=0;arm<4;arm++)if(ranks[arm]>0){
            int soldier=member(c,arm,ranks[arm]-1);
            if(soldier>=0)remove(c,soldier,WOUNDED);
            else{c.roster.wound(c,arm,ranks[arm]-1);c.company.wounded[arm]++;}
            c.troops[arm]--;
            c.stories.injuries(c,1);
            return true;
        }
        return false;
    }
    record Casualties(int dead,int injured,int captured){}
    void fieldLoss(int mask){down=mask&7;}
    Casualties casualties(Campaign c,boolean victory,int[] losses,boolean protectedRoll){
        return casualties(c,victory,losses,protectedRoll,false);
    }
    Casualties casualties(Campaign c,boolean victory,int[] losses,boolean protectedRoll,boolean withdrew){
        int deployed=c.roster.begin(c,losses,down>=0,withdrew);
        if(deployed>=0)down=deployed;
        int dead=0,injured=0,taken=0;boolean killed=false;
        if(losses!=null)for(int arm=0;arm<Math.min(4,losses.length);arm++){
            int total=Math.max(0,Math.min(losses[arm],c.troops[arm]));
            int named=troops(c,arm,total);
            int anon=Math.min(ordinary(c,arm),total-Integer.bitCount(named));
            int aid=c.company.admit(arm,anon,victory);
            c.roster.loss(c,arm,anon,aid);
            dead+=anon-aid;injured+=aid;
            for(int i=0;i<3;i++)if(has(named,i)){
                int die=random(c,100,i,8);
                int next=protectedRoll?WOUNDED:victory?(die<75?WOUNDED:DEAD):die<30?WOUNDED:die<60?CAPTURED:DEAD;
                if(next==DEAD&&killed)next=WOUNDED;
                if(next==DEAD){killed=true;dead++;}else if(next==WOUNDED)injured++;else taken++;
                remove(c,i,next);
            }
            c.troops[arm]-=anon+Integer.bitCount(named);
        }
        c.roster.finish();battles++;down=-1;
        return new Casualties(dead,injured,taken);
    }
    int veteran(Campaign c){
        for(int arm=3;arm>=0;arm--)if(ordinary(c,arm)>0)return arm;
        return -1;
    }
    boolean guard(Campaign c,boolean protectedRoll){
        boolean shiman=ComradeLook.present(c,1);
        int arm=shiman?role[1]:veteran(c);
        if(arm<0)return false;
        int number=Math.max(3,(c.count()*3+4)/5);
        boolean win=(c.count()+1)*(50+c.morale)>number*(100+random(c,100,1,20));
        int fate=random(c,100,1,21);
        c.roster.guard(c,shiman,arm,win);
        if(shiman){
            int next=win?(fate<30?WOUNDED:READY):fate<30?WOUNDED:fate<65?CAPTURED:DEAD;
            if(next!=READY){c.troops[arm]--;remove(c,1,protectedRoll?WOUNDED:next);}
        }else if(!win){c.troops[arm]--;c.company.admit(arm,1,false);}
        battles++;return win;
    }
    int absent(Campaign c){
        for(int arm=0;arm<4;arm++)if(ordinary(c,arm)>0){c.roster.leave(c,arm);c.troops[arm]--;return arm;}
        for(int id=2;id>=0;id--)if(status[id]==READY&&c.troops[role[id]]>0){
            int arm=role[id];c.troops[arm]--;remove(c,id,HOME);return arm;
        }
        return -1;
    }
    int captive(){
        for(int i=0;i<3;i++)if(status[i]==CAPTURED)return i;return -1;
    }
    void exchange(Campaign c,int id){
        if(id<0||id>=3||c.company.prisoners<=0||status[id]!=CAPTURED||c.company.occupied(c)>=c.limit())return;
        c.company.drop(c,1);restore(c,id,2);
    }
    void arrived(Campaign c){
        if(c.here!=0||post==0)return;
        for(int i=0;i<3;i++)if(has(post,i)){
            post&=~(1<<i);keepsake[i]=3;
            c.gainRenown(1);c.compact.localAid(c,0,10);
            String line=RanksTalk.family(i);
            Folio.reply(c,c.sites.get(0).faction,0,RELIC[i],line);
            c.chronicle.reply(c,0,RELIC[i],"送回青禾村",line);
        }
    }
    void day(Campaign c){
        for(int i=0;i<3;i++){
            if(status[i]==WOUNDED&&until[i]<=c.day())restore(c,i,0);
            if(status[i]==CAPTURED&&until[i]<=c.day())remove(c,i,HOME);
        }
    }
    boolean priority(int i){return status[i]==DEAD&&keepsake[i]==0;}
    boolean attention(Campaign c){
        for(int i=0;i<3;i++)if(priority(i)||status[i]==CAPTURED||status[i]==HOME&&c.here==0&&!has(recall,i))return true;
        return false;
    }
    void list(Campaign c,List<Entry> out){
        for(int i=0;i<3;i++)out.add(new Entry(350+i,NAME[i],STATE[status[i]]+"，"+UNITS[role[i]],c.career.realm,
            priority(i)||status[i]==CAPTURED||has(post,i)||status[i]==HOME&&c.here==0&&!has(recall,i)));
    }
    private Stories.Option departure(Campaign c,int i){
        var m=c.roster.get(c,i+1);
        int arm=role[i],remaining=c.count()-1,capacity=c.capacity()-4-(arm==3?TroopKit.HORSE_LOAD:0);
        int escort=c.company.escortFor(remaining);
        boolean permanent=has(recall,i);
        String why=m==null||m.member!=i||!ComradeLook.present(c,i)?"不在现役":
            c.naval.sailing()?"航行途中请先靠港":
            Barracks.leader(c,m)>0||c.lineup.leading(c,Lineup.group(arm))==m?"请先在野战布阵中解除领队职务":
            Payroll.departure(c,capacity,escort);
        int rev=java.util.Objects.hash(edition[i],arm,permanent,m==null?0:m.revision(),capacity,escort,c.wages(),
            c.company.uses(arm),c.load(),c.company.prisoners);
        int salary=c.wagesWith(-TroopKit.pay(arm,m!=null&&m.issued(c)));
        String terms=permanent?"已召回过一次，离队后不可再召回":"保留兵种和战历，在青禾村可召回一次";
        if(!permanent&&m!=null&&m.fitting()!=0)terms+="，归队时改用全队配装";
        return option(350+i,rev,1,permanent?"永久返乡":"准许返乡",
            terms+"。离队后余 "+remaining+" 人，全队日饷 "+salary+" 银，负重上限 "+capacity+" 份",why);
    }
    Sheet page(Campaign c,int id){
        int i=id-350;if(i<0||i>=3)return null;
        var f=new Folio(id,edition[i],NAME[i],"同期同袍，"+UNITS[role[i]]+"（"+STATE[status[i]]+"）",-1,c.career.realm,-1);
        String space=c.company.occupied(c)>=c.limit()?"须有空余兵额":"";
        switch(status[i]){
            case READY->{
                f.line(switch(i){
                    case 0->"阿粟管做饭，开饭前总要把碗数一遍。";
                    case 1->"石满站队的时候，总要往前多站半步。";
                    default->"小杵常替不识字的人写信，自己的那封还没写完。";
                });
                f.orders.add(departure(c,i));
            }
            case WOUNDED->f.line("在伤兵营，第 "+until[i]+" 日自动归队。仍占编制并照常领饷。");
            case CAPTURED->f.line("在敌营，至第 "+until[i]+" 日无人赎回，将由对方遣返。")
                .add(2,"以俘换人","交换一名俘虏",c.company.prisoners<1?"需要一名俘虏":space)
                .add(3,"支付赎金","60 银",space.isEmpty()?missing(c,S/2):space);
            case HOME->{
                f.place=0;f.line("已返回青禾村");
                if(has(recall,i))f.line("已召回过一次，不能再召回。");
                else{
                    int salary=c.wagesWith(TroopKit.pay(role[i],c.company.uses(role[i])));
                    f.orders.add(option(id,java.util.Objects.hash(edition[i],salary,c.company.uses(role[i])),4,
                        "召回","免招募费，归队后全队日饷 "+salary+" 银。仅此一次",c.here==0?space:"回到青禾村再来"));
                }
            }
            case DEAD->{
                f.line("第 "+fallen[i]+" 战阵亡，留下"+RELIC[i]);
                if(keepsake[i]==0){
                    f.line(RanksTalk.witnesses(c,i,WORDS[i]));
                    f.add(5,"送回青禾村","前往青禾村交给家属").add(6,"留在军中","士气 +5 点");
                }else{
                    if(has(post,i)){f.place=0;f.line("把"+RELIC[i]+"送回青禾村，交给家里人。");}
                    else f.line(keepsake[i]==2?"遗物留在营里，和名册收在一处。":RanksTalk.family(i));
                }
            }
        }
        return f.sheet();
    }
    void choose(Campaign c,int id,int a){
        int i=id-350;edition[i]++;
        switch(a){
            case 1->{c.troops[role[i]]--;remove(c,i,HOME,true);}
            case 2->exchange(c,i);
            case 3->{c.gold-=S/2;restore(c,i,3);}
            case 4->{recall|=1<<i;restore(c,i,4);}
            case 5->{keepsake[i]=1;post|=1<<i;arrived(c);}
            case 6->{keepsake[i]=2;c.morale=bound(c.morale+5);c.note("遗物留在营里，和名册收在一处。");}
        }
    }
    boolean valid(Campaign c){
        if(voice<0||voice>2||(recall&~7)!=0||(post&~7)!=0||battles<0)return false;
        for(int[] values:new int[][]{status,role,until,fallen,keepsake,edition})if(values==null||values.length!=3)return false;
        for(int i=0;i<3;i++)if(status[i]<0||status[i]>DEAD||role[i]<0||role[i]>3||until[i]<0||fallen[i]<0||
            keepsake[i]<0||keepsake[i]>3||edition[i]<0||keepsake[i]!=0&&status[i]!=DEAD||
            has(post,i)!=(keepsake[i]==1))return false;
        return true;
    }
}
