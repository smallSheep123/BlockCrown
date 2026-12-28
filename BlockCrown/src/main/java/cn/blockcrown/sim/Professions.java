package cn.blockcrown.sim;

import static cn.blockcrown.sim.Talents.*;

/**
 * Campaign careers share the same four proficiency thresholds as combat.
 * Only a settlement, a completed order or a resolved bargain can give credit.
 * Daily allowances are carried in the campaign, never in a client screen.
 */
public final class Professions {
    public static final int TRADE=0,HEALING=1,WORKS=2,PARLEY=3;
    public static final int TURNOVER=20,DAY_MAX=6;
    private static final String[] NAMES={"经商","医术","营造","交涉"};
    private static final String[][] PATHS={{"驮架","包车"},{"药箱","轮护"},{"赶工","砌石"},{"面谈","书信"}};
    private int[] earned=new int[COUNT],chosen=new int[COUNT],days=new int[COUNT],credited=new int[COUNT];
    private int sales;
    private boolean greeted;
    private static boolean track(int i){return i>=0&&i<COUNT;}
    public static String name(int i){return track(i)?NAMES[i]:"";}
    public static String name(int i,int pick){return track(i)&&(pick==1||pick==2)?PATHS[i][pick-1]:"";}
    public int points(int i){return track(i)?earned[i]:0;}
    public int selected(int i){return track(i)?chosen[i]:0;}
    public int level(int i){
        int p=points(i),n=0;
        while(n<TOP&&p>=need(n+1))n++;
        return n;
    }
    public int remainder(){return sales;}
    public int lastDay(int i){return track(i)?days[i]:0;}
    public int recent(int i){return track(i)?credited[i]:0;}
    public int today(Campaign c,int i){return track(i)&&days[i]==c.day()?credited[i]:0;}
    public boolean ready(int i){return level(i)>=SPECIAL&&selected(i)==0;}
    public boolean available(){for(int i=0;i<COUNT;i++)if(ready(i))return true;return false;}
    public int ticket(int i,int pick){
        return ready(i)&&(pick==1||pick==2)?((24+i)*8+level(i))*4+pick:-1;
    }
    void choose(Campaign c,int i,int packet){
        if(packet<0||c.domain.siege>=0||c.encounter>=0||c.mission.active()||c.naval.sailing())return;
        int pick=packet&3;
        if(packet!=ticket(i,pick))return;
        chosen[i]=pick;
        String text=name(i)+"专长已选定"+name(i,pick)+"，放弃"+name(i,3-pick);
        c.note(text);
        c.chronicle.reply(c,0,"学会专长「"+name(i,pick)+"」",text,answer(c,i,pick));
    }
    private static String witnessed(String who,String line){return who+"：“"+line+"”";}
    private static String scribe(Campaign c){
        return ComradeLook.present(c,2)?ComradeLook.name(2):c.count()>0?"文书":"";
    }
    private static String answer(Campaign c,int i,int pick){
        boolean first=pick==1;
        // Selection may happen anywhere. Only quote a trade when its
        // representative can be reached, never summon a shop on the road.
        if(i==TRADE&&!TradeGuide.open(c,c.here)&&!(first&&c.enterprise.accompanying(c)))return "";
        if(i==WORKS&&(!c.company.friendly(c)||!TradeGuide.open(c,c.here)))return "";
        if(i==HEALING&&first&&!c.company.friendly(c))return "";
        return switch(i){
            case TRADE->first?witnessed("赶车的","架子又绑高了一层。过树底下喊我一声，我好低头。"):
                witnessed("车行伙计","老主顾了，少收你点。车坏在半路，可别找我吵。");
            case HEALING->first?witnessed("医师","药你自己备？行，那我少收点。缺什么来找我。"):
                c.count()==0?"":witnessed("士兵","夜里轮流照看伤员？排我前半夜吧，后半夜我实在熬不住。");
            case WORKS->first?witnessed("木匠","赶工是能赶出来，就是得省下歇脚的工夫，木料也得随叫随到。"):
                witnessed("石匠","别光糊外头，里头也得填实。石头往我手边递，我就不下来了。");
            default->{
                String who=scribe(c);
                yield who.isEmpty()?"":witnessed(who,first?
                    "往后都是你当面去说？那我站后头，他们问日子我来答。":
                    "信归我抄？行。你说慢点，别我刚写完你又改主意。");
            }
        };
    }
    private static String remark(Campaign c,int i,int cause,int place){
        if(i==HEALING)return witnessed("伤愈的士兵","我这胳膊已经能抬起来了，你看。只是今儿个还使不上劲，重活先别排给我。");
        if(i==PARLEY){
            if(cause==Negotiation.FACE){
                String who=scribe(c);
                if(who.isEmpty()&&(c.here<0||c.sites.get(c.here).guards()==0))return "";
                return who.isEmpty()?witnessed("门口的卫兵","总算谈完了。我在门外站了这半天，腿都僵了。"):
                    witnessed(who,"你跟人谈事时，我都在后头一笔笔记着。看得多了，我自己拟词也比先前顺当。");
            }
            return ComradeLook.present(c,2)?
                witnessed(ComradeLook.name(2),"你的信都是我封的口。封多了，我拿手一掂，就知道你这回说得客不客气。"):
                witnessed("驿使","又是你的信？这条路我都跑熟了，马到岔口自己会拐。");
        }
        if(i!=WORKS||c.naval.sailing())return "";
        return switch(cause){
            case 0,SiegeTrain.ENGINE->witnessed("木匠","图是你画的？这根梁画短了一指。别的都对，我照着做了。");
            case SiegeTrain.LADDERS->witnessed("木匠","踏档是你叫人改密的？我爬上去试了，脚底下踏实。就是费钉子。");
            case SiegeTrain.POTS->witnessed("工匠","这批火罐挑得不错，厚薄匀称，塞上布也不漏油。记得挪远点再点火，这儿都是干木料。");
            case SiegeTrain.MAGAZINE->place<0||c.sites.get(place).guards()==0?"":witnessed("守军","石头和罐子都按你说的分开放了。原先堆一块儿，半夜去拿，谁都得磕一下。");
            case SiegeTrain.REPAIR->c.here==place?
                witnessed("石匠","那道缝我照你说的，从底下往上补的。你别靠上去，灰还没干。"):
                witnessed("传令兵",c.sites.get(place).name+"的石匠捎话来，墙补好了，照你说的从底下往上补的。他问你什么时候回去看看。");
            default->"";
        };
    }
    /** Only run after a player has reached a live stall and asked for a price.
     * Reading a map, looking at a preview or finding a closed market consumes nothing. */
    public boolean knowsMerchant(){return greeted;}
    public String askMerchant(Campaign c,int site){
        if(greeted||level(TRADE)<SPECIAL||site<0||site>=c.sites.size()||!TradeGuide.open(c,site))return "";
        greeted=true;
        return "您常来我这儿，您先看什么货我心里有数。这批都是新到的，价钱还按老规矩算。";
    }
    private void credit(Campaign c,int i,int amount,int cause,int place){
        int gain=Math.min(amount,Math.min(need(TOP)-earned[i],DAY_MAX-today(c,i)));
        if(gain<=0)return;
        int before=level(i);
        credited[i]=today(c,i)+gain;days[i]=c.day();earned[i]+=gain;
        if(level(i)>before){
            String line=name(i)+"升到 "+level(i)+" 阶"+(ready(i)?"，可在行装里选专长":"");
            c.chronicle.reply(c,0,name(i)+"进阶",line,level(i)==SPECIAL?remark(c,i,cause,place):"");
        }
    }
    /** Ordinary sales count actual turnover after stock/treasury limits. Split
     * sales are equivalent to one sale. No banking receipts past the daily cap. */
    void sold(Campaign c,int silver){
        if(silver<=0||today(c,TRADE)>=DAY_MAX||earned[TRADE]>=need(TOP))return;
        long total=(long)silver+sales;
        credit(c,TRADE,(int)(total/TURNOVER),0,-1);
        sales=today(c,TRADE)==DAY_MAX||earned[TRADE]>=need(TOP)?0:(int)(total%TURNOVER);
    }
    void healed(Campaign c,int n,boolean paid){
        if(n>0)credit(c,HEALING,Math.min(n,DAY_MAX)*(paid?1:2),0,-1);
    }
    void made(Campaign c,int kit){made(c,kit,c.here);}
    void made(Campaign c,int kit,int place){
        credit(c,WORKS,kit==0||kit==SiegeTrain.ENGINE?4:2,kit,place);
    }
    void negotiated(Campaign c,boolean success,int channel){credit(c,PARLEY,success?4:1,channel,-1);}
    void negotiated(Campaign c,int points,int channel){credit(c,PARLEY,points,channel,-1);}

    public int pack(){return 2*level(TRADE)+(chosen[TRADE]==1?8:0);}
    public int hire(int base){return chosen[TRADE]==2?base-base/4:base;}
    public int doctor(){return Company.DOCTOR-level(HEALING)-(chosen[HEALING]==1?2:0);}
    public int recovery(){return chosen[HEALING]==2?1:0;}
    public int buildingCost(int kit){
        int base=kit==0?85:SiegeTrain.silver(kit);
        return base-base*level(WORKS)/20;
    }
    public int hours(int kit){
        int h=kit==0?6:SiegeTrain.hours(kit);
        if(kit==SiegeTrain.REPAIR&&chosen[WORKS]==2)return 2;
        if(chosen[WORKS]==1&&kit>=0&&kit<=SiegeTrain.POTS)
            return h-(kit==0||kit==SiegeTrain.ENGINE?2:1);
        return h;
    }
    public int repair(){return chosen[WORKS]==2?40:25;}
    public int influence(boolean meeting){return level(PARLEY)+(chosen[PARLEY]==(meeting?1:2)?4:0);}
    public boolean valid(Campaign c){
        if(earned==null||chosen==null||days==null||credited==null||earned.length!=COUNT||
            chosen.length!=COUNT||days.length!=COUNT||credited.length!=COUNT||sales<0||sales>=TURNOVER)return false;
        for(int i=0;i<COUNT;i++){
            if(earned[i]<0||earned[i]>need(TOP)||chosen[i]<0||chosen[i]>2||chosen[i]>0&&level(i)<SPECIAL||
                days[i]<0||days[i]>c.day()||credited[i]<0||credited[i]>Math.min(DAY_MAX,earned[i])||
                (days[i]==0)!=(credited[i]==0)||(earned[i]==0)!=(days[i]==0))return false;
        }
        return (!greeted||level(TRADE)>=SPECIAL)&&(sales==0||level(TRADE)<TOP&&today(c,TRADE)<DAY_MAX);
    }
}
