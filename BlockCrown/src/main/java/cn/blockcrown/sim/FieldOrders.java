package cn.blockcrown.sim;

import static cn.blockcrown.sim.Lineup.*;

/** Temporary battlefield orders. Never stored in the campaign's standing
 * deployment, so a company does not start its next battle with bows lowered. */
public final class FieldOrders {
    private FieldOrders(){}
    public static final int STOP=6,RESUME=7;
    public static final int STEADY_LIMIT=2,STEADY_GAP=100,RELAY=12;

    /** One live officer, one muster. A repeated signal to the same soldier
     * cannot inflate the report. No campaign attributes or rewards change. */
    public static final class Tally {
        private final java.util.HashSet<Integer> heard=new java.util.HashSet<>();
        private final java.util.HashSet<Integer> early=new java.util.HashSet<>();
        private final int group,id;
        private int first,second,next;
        public Tally(int group,int id){this.group=group;this.id=id;}
        private boolean member(int other,int role){
            return id>0&&other>0&&other!=id&&role>=0&&role<4&&Lineup.group(role)==group;
        }
        public boolean missing(int other,int role){return member(other,role)&&!heard.contains(other);}
        public void heard(int other,int role){if(member(other,role))heard.add(other);}
        public int relayed(){return heard.size();}
        /** A stable decision phase moves by the very same number of ticks
         * as its opening gate. Only a real first slot can prove a benefit. */
        public void opening(int other,int role,int now,int ready,int usual){
            if(ready<usual&&now>ready&&now<=ready+5&&member(other,role))early.add(other);
        }
        public int advanced(){return early.size();}
        public int steadied(){return first==0?0:second==0?1:STEADY_LIMIT;}
        public boolean available(int now,int other,int role){
            return group==FOOT&&now>=next&&member(other,role)&&first!=other&&second==0;
        }
        /** Called only after the terrain, threat and line of sight checks. */
        public boolean steady(int now,int other,int role){
            if(!available(now,other,role))return false;
            if(first==0)first=other;else second=other;
            next=now+STEADY_GAP;
            return true;
        }
    }

    /** Mixed ranks keep the full cycle. A single rank skips manoeuvres it
     * cannot perform. Direct charge and shield commands retain their bindings. */
    public static int next(int group,int previous,boolean onFoot,boolean crouching,boolean paused,boolean restored){
        if(group<0||group>HORSE||previous<0||previous>STOP)return CHARGE;
        if(paused)return RESUME;
        if(crouching)return STOP;
        for(int n=previous+1;n<=STOP;n++){
            if(n==STOP)return restored?CHARGE:STOP;
            if(group==0)return n;
            if(allows(group,n)&&!(n==WHEEL&&onFoot))return n;
        }
        return CHARGE;
    }
    /** Reused once per HUD report. Only living, commanded soldiers contribute.
     * A lone remaining division therefore cannot advertise an absent wing. */
    public static final class Report {
        private final int[] seen=new int[4];
        public void clear(){java.util.Arrays.fill(seen,0);}
        public void add(int rank,int order){seen[rank]|=1<<order;seen[0]|=1<<order;}
        public boolean paused(){return (seen[0]&1<<STOP)!=0;}
        public String summary(int selected){
            int all=seen[0];
            if(all==0)return "";
            if(all==1<<STOP)return "停手";
            if(paused())return "部分停手";
            if(Integer.bitCount(all)==1)return all==1<<WHEEL?"骑兵包抄":name(Integer.numberOfTrailingZeros(all));
            if(selected!=0)return "分队";
            var line=new java.util.StringJoiner("  ");
            for(int g=FOOT;g<=HORSE;g++)if(seen[g]!=0){
                String move=Integer.bitCount(seen[g])>1?"分队":name(Integer.numberOfTrailingZeros(seen[g]));
                line.add(division(g)+move);
            }
            return line.toString();
        }
    }
    public record Leader(int id,String name,boolean acting){
        public String rank(int group){return division(group)+(acting?"代领":"队长");}
        /** Net.Field.unit allows 24 UTF-16 units. A valid veteran's full
         * name may take 32. Keep the formation, count and current authority. */
        public String unit(String formation,boolean down){
            String suffix=down?"倒下，改由你指挥":acting?"代领":"领队";
            int room=24-formation.length()-1-suffix.length();
            if(room<=1)return formation;
            String who=name;
            if(who.length()>room){
                int end=room-1;
                if(Character.isHighSurrogate(who.charAt(end-1)))end--;
                who=who.substring(0,end)+"…";
            }
            return formation+" "+who+suffix;
        }
    }
    /** A replacement is chosen only at muster. The post and the old
     * officer's identity survive wounds, transfers, and absence. */
    public static Leader leading(Campaign c,int group){
        if(c.lineup.leader(group)==0)return null;
        var man=c.lineup.leading(c,group);
        return man==null?null:new Leader(man.id,man.name,man.id!=c.lineup.leader(group));
    }
}
