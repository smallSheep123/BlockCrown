package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.UNITS;
import static cn.blockcrown.sim.Roster.Man;

/** Individual orders are choices on a permanent roster id. Neither a public
 * contract nor the character's own inventory becomes a tradable second kit. */
public final class Barracks {
    private Barracks(){}
    public static final int FOLLOW=0,PLAIN=1,ISSUE=2;
    public static final int STUDY_A=3,STUDY_B=4;
    public static final int VETERAN=3,OLD_HAND=10;
    private static final String[] KIT={"随队","常装","契约装"};
    public static String kit(int mode){return mode>=0&&mode<KIT.length?KIT[mode]:"";}
    /** The named equipment comes from the followed or individually selected kit. */
    public static String worn(Campaign c,Man m){
        if(m.status==Roster.POSTED)return "驻防常装";
        if(m.status>Roster.WOUNDED&&!m.hasUniform())return "军械未记";
        String origin=m.hasUniform()?"离编时":m.fitting()==FOLLOW?"随队":"个人";
        return origin+(m.issued(c)?Company.ISSUE[m.role]:"常装");
    }
    public static int training(int role){return role>=1&&role<4?4+role:-1;}
    public static int role(Man m,int order){return order>=5&&order<=7?order-4:m.role;}
    public static boolean preview(Campaign c,Man m,int order){
        if(study(order))return m.issued(c);
        if(order>=5&&m.role==role(m,order))return m.issued(c);
        return order==ISSUE||order!=PLAIN&&c.company.uses(role(m,order));
    }
    public static int loadChange(Man m,int order){
        return ((role(m,order)==3?1:0)-(m.role==3?1:0))*TroopKit.HORSE_LOAD;
    }
    public static int wages(Campaign c,Man m,int order){
        if(m.status!=Roster.READY)return c.wages();
        int change=TroopKit.pay(role(m,order),preview(c,m,order))-TroopKit.pay(m.role,m.issued(c));
        return c.wagesWith(change);
    }
    public static int leader(Campaign c,Man m){
        for(int k=Lineup.FOOT;k<=Lineup.HORSE;k++)if(c.lineup.leader(k)==m.id)return k;
        return 0;
    }
    public static boolean permitted(int order){return order>=0&&order<=7;}
    private static boolean study(int order){return order==STUDY_A||order==STUDY_B;}
    public static String block(Campaign c,Man m,int order){
        if(m==null||!permitted(order))return "请重新选择兵员和命令";
        if(c.naval.sailing())return "航行途中请先靠港";
        if(c.encounter>=0||c.mission.active()||c.domain.siege>=0)return "交战或围城中，不能换装和转训";
        if(m.status!=Roster.READY)return switch(m.status){
            case Roster.WOUNDED->"伤愈归队后可调整";
            case Roster.POSTED->"须先从驻地召回";
            case Roster.CAPTURED->"须先赎回此人";
            default->"此人已离队";
        };
        if(study(order))return Discipline.blocked(c,m,order-2);
        if(order<=ISSUE){
            if(m.fitting()==order)return "已按此配装";
            if(order==ISSUE&&!c.company.owns(m.role))return "须先签下"+UNITS[m.role]+"军械契约";
            return "";
        }
        int to=role(m,order);
        if(m.role==to)return "已属此兵种";
        if(m.role>0&&m.fights<VETERAN)return "转训还需参战 "+(VETERAN-m.fights)+" 场";
        if(leader(c,m)>0&&Lineup.group(m.role)!=Lineup.group(to))return "先在野战布阵中改任队长";
        if(loadChange(m,order)<0&&c.load()>c.capacity()+loadChange(m,order))return "转训后超载，请先卸货";
        if(c.xp<Campaign.XP[to])return "还缺 "+(Campaign.XP[to]-c.xp)+" 点部队经验";
        if(c.gold<c.trainingPrice(to))return "还缺 "+(c.trainingPrice(to)-c.gold)+" 银";
        return "";
    }
    public static int ticket(Campaign c,Man m,int order){
        if(m==null||!permitted(order))return -1;
        int h=java.util.Objects.hash(m.id,m.revision(),m.status,m.role,m.fitting(),m.fights,m.study(),order,
            c.company.issued,c.company.contracts,leader(c,m),wages(c,m,order),
            order>=5?c.trainingPrice(role(m,order)):0,order>ISSUE?c.xp:0,order>ISSUE?c.gold:0);
        return ((h&0x0fff_ffff)<<3)|order;
    }
    public static void command(Campaign c,int id,int packet){
        Man m=c.roster.get(c,id);
        int order=packet&7;
        if(packet<0||m==null||packet!=ticket(c,m,order)){c.message="军籍或费用有变，请重新核对";return;}
        String why=block(c,m,order);
        if(!why.isEmpty()){c.message=why;return;}
        if(study(order)){Discipline.learn(c,m,order-2);return;}
        if(order<=ISSUE){
            m.fit(order);
            c.note(m.name+"改用"+worn(c,m)+"，全队日饷 "+c.wages()+" 银");
            return;
        }
        int to=role(m,order);
        // A first promotion follows the same wish, training and morale rules
        // as the existing roster button. Retraining never repeats that award.
        if(m.role==0){c.command("promote",id,to);return;}
        int price=c.trainingPrice(to),experience=Campaign.XP[to];
        c.gold-=price;c.xp-=experience;
        m.retrain(c,to);
        c.note(m.name+"转训为"+UNITS[to]+"，支付 "+price+" 银，消耗 "+experience+" 点经验。全队日饷 "+c.wages()+" 银");
    }
}
