package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;

/** The three people in the roll are real seats in the player's existing formations.
 * A field seat changes on promotion or discharge. A person's appearance never does. */
public final class ComradeLook {
    private ComradeLook(){}
    public static final int COUNT=3;
    private static final int[] ROAD={3,1,2,0},FIELD={1,0,3,2};

    public static String name(int id){return id>=0&&id<COUNT?Cohort.NAME[id]:"";}
    public static int role(Campaign c,int id){return id>=0&&id<COUNT?c.roll.cohort.role[id]:-1;}
    public static boolean equipped(Campaign c,int id){
        int arm=role(c,id);return arm>=0&&arm<4&&c.roster.comradeIssue(c,id,arm);
    }
    /** Also handles a partially restored or externally supplied army with too few seats. */
    public static boolean present(Campaign c,int id){
        int arm=role(c,id);
        if(arm<0||arm>=4||c.roll.status(id)!=Cohort.READY)return false;
        for(int seat=0;seat<COUNT;seat++)if(member(c,arm,seat)==id)return true;
        return false;
    }
    public static int face(long seed,int id){
        return id>=0&&id<COUNT?Terrain.hash(seed,-1,id+1)%8:0;
    }
    public static int visage(long seed,int id){
        return id>=0&&id<COUNT?Visage.soldier(seed,-1,0,id+1):0;
    }
    public static int member(Campaign c,int role,int seat){return c.roll.member(c,role,seat);}

    /** Number is a stable one-based appearance/mount key, not the zero-based field seat.
     * Reserve the original three levy keys even when all three are absent or promoted. */
    public record Slot(int role,int number,int member){}
    public static Slot slot(Campaign c,int role,int seat){
        if(role<0||role>=4||seat<0||seat>=c.troops[role])throw new IllegalArgumentException("Missing troop");
        Roster.Man m=c.roster.slot(c,role,seat);
        return new Slot(role,m.id,m.member);
    }

    // A small detachment and the road escort both prioritise the named levies.
    // still deploys infantry first, so bowmen do not spawn on the front line.
    private static int[] select(Campaign c,int limit,int[] preference){
        int[] units=new int[4];
        int left=Math.min(c.count(),Math.max(0,limit));
        for(int id=0;id<COUNT&&left>0;id++){
            int arm=role(c,id);
            if(present(c,id)){
                units[arm]++;left--;
            }
        }
        for(int arm:preference){
            int add=Math.min(left,c.troops[arm]-units[arm]);
            units[arm]+=add;left-=add;
        }
        return units;
    }
    public static int[] deployment(Campaign c,int limit){return select(c,limit,FIELD);}
    public static List<Slot> retinue(Campaign c){
        int[] units=select(c,6,ROAD);
        var out=new ArrayList<Slot>(6);
        for(int arm:ROAD)for(int seat=0;seat<units[arm];seat++)out.add(slot(c,arm,seat));
        out.sort(java.util.Comparator.comparingInt(s->s.member()<0?COUNT:s.member()));
        if(!c.lineup.active()||out.isEmpty())return out;
        // A captain need not be one of the first six names in the ledger.
        // A wounded officer keeps the post but the deputy rides in his place.
        var ranked=new ArrayList<Slot>(out.size());
        for(var seat:out)if(seat.member()>=0)ranked.add(seat);
        for(int group=Lineup.FOOT;group<=Lineup.HORSE&&ranked.size()<out.size();group++){
            var man=c.lineup.leading(c,group);
            if(man!=null&&man.member<0)ranked.add(new Slot(man.role,man.id,man.member));
        }
        for(var seat:out){
            if(ranked.size()==out.size())break;
            if(!ranked.contains(seat))ranked.add(seat);
        }
        return ranked;
    }
}
