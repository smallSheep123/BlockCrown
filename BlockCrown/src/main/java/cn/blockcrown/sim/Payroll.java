package cn.blockcrown.sim;

import java.util.Objects;
import cn.blockcrown.sim.Roster.Man;

/** A transfer concerns one named soldier. No recruits, coin or field credit
 * are minted here. A dated former billet is part of that soldier's old roll. */
public final class Payroll {
    private Payroll(){}
    public static final int DAYS=14, PLACES=6;
    public static int reserved(Campaign c){
        int n=0;
        for(int state:c.roll.cohort.status)if(state==Cohort.CAPTURED)n++;
        return n;
    }
    /** The company screen quotes provisions in hand, without forecasting
     * market purchases, relief, future casualties or unpaid arrears. */
    public record Supply(int silver,int bread,int wages,int daily){
        public int payDays(){return wages==0?Integer.MAX_VALUE:Math.max(0,silver)/wages;}
        public int foodDays(){return Math.max(0,bread)/daily;}
        public int days(){return Math.min(payDays(),foodDays());}
    }
    public static Supply after(Campaign c,int silver,int bread,int wages,int sizeChange){
        return new Supply(c.gold-silver,c.cargo[0]-bread,wages,c.foodFor(c.company.occupied(c)+sizeChange));
    }
    public static Supply current(Campaign c){return after(c,0,0,c.wages(),0);}
    /** Only daily army pay is compared. Loans, businesses, taxes, arrears
     * and other transfers are not part of the projected military balance. */
    public static String remit(Campaign c){
        int received=c.career.stipend(c),paid=c.wages(),net=received-paid;
        return (ServiceColours.unpaid(c)?"流亡停饷，":"")+"本人日领 "+received+" 银，每日发饷 "+paid+" 银，净额 "+(net>0?"+":"")+net+" 银";
    }
    /** Quote current, collectible fief taxes, not yesterday's levy or a
     * promise that today's siege, wealth and garrison will remain unchanged. */
    public static String estates(Campaign c){
        int tax=0,cost=0,held=0;
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).lord==Dominion.HOLDER){
            held++;tax+=c.domain.collectible(c,i);cost+=Dominion.upkeep(c.sites.get(i));
        }
        if(held==0)return "";
        return "封地预计日税 "+tax+" 银，驻防费 "+cost+" 银，净额 "+(tax>cost?"+":"")+(tax-cost)+" 银";
    }
    public static String oldDebt(Campaign c){
        return c.career.debts==0?"":"个人借款 "+c.career.debts+" 银，每日还款至多 12 银";
    }
    static String departure(Campaign c,int capacity,int escort){
        if(c.load()>capacity)return "离队后超载，请先卸下 "+(c.load()-capacity)+" 份货物";
        if(c.company.prisoners>escort)return "押俘不足，请先安置 "+(c.company.prisoners-escort)+" 名俘虏";
        return "";
    }
    public static String rations(Campaign c){
        return "口粮每日 "+c.dailyFood()+" 份"+(c.career.stipend(c)>0?"，军需日拨至多 2 份，须有剩余载重":"");
    }
    public static Supply hires(Campaign c,int qty){
        return after(c,c.hirePrice()*qty,0,c.wagesWith(qty*TroopKit.pay(0,c.company.uses(0))),qty);
    }
    public static int waiting(Campaign c){return c.roster.waiting(c);}
    public record Offer(boolean recall,boolean kept,int site,int end,int price,int loaves,int billet,
                        int escort,int capacity,int occupied,int reserved,Supply after,int ticket,String blocked){
        public boolean available(){return blocked.isEmpty()&&ticket>=0;}
    }
    private static String block(Campaign c,Man m,boolean recall,int price,int loaves,int escort,
                                int capacity,int occupied,int held){
        if(m.member>=0)return "同袍返乡与召回请去军旅名册";
        if(!recall&&m.status!=Roster.READY)return "只可为在队的普通士兵办退役";
        if(recall&&!m.waiting(c))return "此人已不可重雇";
        if(c.encounter>=0||c.mission.active()||c.domain.siege>=0||c.domain.underArms())return "请先结束战斗或围城";
        if(c.naval.sailing())return "航行途中请先靠港";
        if(recall&&m.restSite()!=c.here)return "请到"+c.sites.get(m.restSite()).name+"重雇";
        if(!c.company.town(c)||c.war.burned(c,c.here))return "须在未焚毁、未受围的友好城镇";
        if(!recall){
            if(Barracks.leader(c,m)>0||m==c.lineup.leading(c,Lineup.group(m.role)))
                return "请先在野战布阵中解除领队职务";
            return departure(c,capacity,escort);
        }
        if(c.day()<=m.retired())return "第 "+(m.retired()+1)+" 日起可重雇";
        if(c.compact.draftFrozen(c,c.here))return "此地暂停征兵";
        if(m.uniformIssued()&&!c.company.owns(m.role))return "须先签下"+Company.ISSUE[m.role]+"契约";
        if(occupied>c.limit())return "编制已满，含伤员";
        if(occupied+held>c.limit())return "须为被俘同袍留出 "+held+" 个编制";
        if(c.gold<price)return "还缺 "+(price-c.gold)+" 银";
        if(c.cargo[0]<loaves)return "还缺 "+(loaves-c.cargo[0])+" 份面包";
        return "";
    }
    public static Offer quote(Campaign c,Man m){
        if(m==null)return null;
        boolean recall=m.status==Roster.LEFT;
        boolean keep=!recall&&m.member<0&&m.status==Roster.READY&&m.fights>=Barracks.VETERAN&&
            m.retired()==0&&waiting(c)<PLACES;
        int site=recall?m.restSite():c.here,end=recall?m.deadline():keep?c.day()+DAYS:0;
        int direction=recall?1:-1;
        int occupied=c.company.occupied(c)+direction,held=reserved(c);
        int capacity=c.capacity()+direction*(4+(m.role==3?TroopKit.HORSE_LOAD:0));
        int escort=c.company.escortFor(c.count()+direction);
        // The former billet holds the full rate for that soldier's actual
        // kit. Swapping company defaults or the spouse discount cannot lower it.
        int billet=TroopKit.pay(m.role,m.issued(c));
        int days=recall?Math.max(1,Math.min(DAYS,c.day()-m.retired())):0;
        int price=recall?Campaign.HIRE+days*billet:0,loaves=(days+2)/3;
        Supply supply=after(c,price,loaves,c.wagesWith(direction*billet),direction);
        String why=block(c,m,recall,price,loaves,escort,capacity,occupied,held);
        int seal=Objects.hash(c.seed,c.day(),c.here,m.id,m.revision(),m.status,m.member,m.fights,m.role,
            m.fitting(),m.study(),site,end,keep,price,loaves,billet,supply,c.limit(),occupied,held,c.load(),
            capacity,escort,c.company.prisoners,c.company.issued,c.company.contracts,c.wages(),c.dailyFood());
        int ticket=why.isEmpty()?((seal&0x3fff_ffff)<<1)|(recall?1:0):-1;
        return new Offer(recall,keep,site,end,price,loaves,billet,escort,capacity,occupied,held,supply,ticket,why);
    }
    public static void command(Campaign c,int id,int ticket){
        Man m=c.roster.get(c,id);
        if(m==null||ticket<0){c.message="请重新核对军饷与兵籍";return;}
        Offer q=quote(c,m);
        if(!q.available()){c.message=q.blocked;return;}
        if(ticket!=q.ticket){c.message="名册或费用有变，请重新核对";return;}
        if(!(q.recall?c.roster.rehire(c,m):c.roster.retire(c,m,q.kept))){
            c.message="兵籍有变，请重新核对";return;
        }
        c.gold-=q.price;c.cargo[0]-=q.loaves;
        String town=c.sites.get(q.site).name;
        String change=q.recall?"重雇"+m.name+"需付 "+q.price+" 银、"+q.loaves+" 份面包":
            m.name+"退役，"+(q.kept?town+"可重雇至第 "+q.end+" 日":"不再归队");
        RanksTalk.record(c,m.name+(q.recall?"归队":"退役"),change+"。全队日饷 "+c.wages()+" 银",
            RanksTalk.pay(m.name,q.recall,q.kept,town));
    }
}
