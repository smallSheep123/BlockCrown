package cn.blockcrown.sim;

import static cn.blockcrown.sim.Roster.Man;

/** One personal branch is earned after real service. Its next tier is derived
 * from the same fight counter as health. No per-frame lookup is necessary. */
public final class Discipline {
    private Discipline(){}
    public static final int SILVER=12, XP=6;
    private static final int GUARD=1, STRIKE=2, AIM=3, RAPID=4, IMPACT=5, RIDER=6;
    private static final String[] NAMES={"","守卫","强袭","精射","快弓","冲阵","游骑"};

    /** Values 1..6 denote a regular, 7..12 a veteran, zero an ordinary kit. */
    public static int sample(int role,int choice,boolean veteran){
        if(role<1||role>3||choice<1||choice>2)return 0;
        return (role-1)*2+choice+(veteran?6:0);
    }
    public static int stored(Man m){
        return m==null||m.fights<Barracks.VETERAN?0:sample(m.role,m.study(),m.fights>=Barracks.OLD_HAND);
    }
    public static int code(Man m){
        return m!=null&&(m.status==Roster.READY||m.status==Roster.POSTED)?stored(m):0;
    }
    private static int type(int code){return code<1||code>12?0:code>6?code-6:code;}
    private static int level(int code,int branch){return type(code)!=branch?0:code>6?2:1;}
    public static String name(int code){return NAMES[type(code)];}
    public static int armour(int code){return level(code,GUARD);}
    public static double melee(int code){return level(code,STRIKE)*.5;}
    public static int focus(int code){return level(code,AIM)*10;}
    public static int quick(int code){return switch(level(code,RAPID)){case 1->2;case 2->3;default->0;};}
    public static int reload(int code){return 22-quick(code);}
    /** Keep the five-tick scan cost. An archer who can reload in 19 ticks
     * moves the scan window by one tick after releasing an arrow. */
    public static int bowBeat(int code,int beat){
        return quick(code)==0?beat:Math.floorMod(beat-reload(code),5);
    }
    public static boolean decision(int tick,int entity,int lead,int beat){
        return (tick+entity+lead+beat)%5==0;
    }
    public static float impact(int code){return switch(level(code,IMPACT)){case 1->.75f;case 2->1.25f;default->0;};}
    public static int pace(int code){return switch(level(code,RIDER)){case 1->4;case 2->7;default->0;};}
    public static int initiative(int fights){return TroopKit.grade(fights);}
    public static int power(int code){return type(code)==0?0:code>6?14:8;}
    public static String effect(int code){
        return switch(type(code)){
            case GUARD->"护甲 +"+armour(code)+" 点";
            case STRIKE->"近战伤害 +"+melee(code)+" 点";
            case AIM->"瞄准误差 −"+focus(code)+"%";
            case RAPID->"换箭间隔 −"+quick(code)+" 刻";
            case IMPACT->"骑枪伤害 +"+impact(code)+" 点";
            case RIDER->"战马移速 +"+pace(code)+"%";
            default->"";
        };
    }
    static String blocked(Campaign c,Man m,int pick){
        if(m.role<=0)return "先将民兵晋升为任一兵种";
        if(m.study()==pick)return "已经习得";
        if(m.study()>0)return "本兵种已选"+name(stored(m));
        if(m.fights<Barracks.VETERAN)return "还须参战 "+(Barracks.VETERAN-m.fights)+" 场";
        int fee=SILVER-c.gold,need=XP-c.xp;
        if(fee>0)return "差 "+fee+" 银"+(need>0?"、"+need+" 点经验":"");
        return need>0?"差 "+need+" 点部队经验":"";
    }
    static void learn(Campaign c,Man m,int pick){
        c.gold-=SILVER;c.xp-=XP;
        m.learn(c,pick);
        c.note(m.name+"习得"+Campaign.UNITS[m.role]+"专修「"+name(code(m))+"」，支付 "+SILVER+" 银，消耗 "+XP+" 点经验");
    }

    /** Hundredths are added before morale. Horse training cannot turn into a
     * foot bonus in sieges. Only the real field leader assists the other men. */
    public static double strength(Campaign c){
        int home=c.defence();
        boolean walls=home>=0||c.domain.siege>=0||
            c.encounter>=0&&c.encounter<c.parties.size()&&c.parties.get(c.encounter).kind==Dominion.GATE;
        int sum=0;
        for(Man m:c.roster.people(c))if(m.status==Roster.READY&&(!walls||m.role!=3))sum+=power(code(m));
        if(home>=0)for(Man m:c.roster.station(c,home))if(m.role!=3)sum+=power(code(m));
        if(!walls&&Raid.mode(c)==Raid.FIELD&&!c.mission.active()&&!c.naval.sailing()){
            for(int group=Lineup.FOOT;group<=Lineup.HORSE;group++){
                int others=Lineup.count(c,group)-1;
                if(others<=0||c.lineup.leader(group)==0)continue;
                Man lead=c.lineup.leading(c,group);
                if(lead!=null)sum+=3*initiative(lead.fights)*Math.min(4,others);
            }
        }
        return sum/100.0;
    }
}
