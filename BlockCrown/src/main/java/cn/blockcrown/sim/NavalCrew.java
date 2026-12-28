package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalDuel.CUTTER;
import static cn.blockcrown.sim.NavalDuel.OWN;

/** A plan for the current healthy ranks, never another copy of the company.
 * File order and within-rank seat numbers match Battle.deployOperation. */
public final class NavalCrew {
    private static final int[] FIELD={1,0,3,2},WALL={1,0,2,3},VOLLEY={2,1,0,3};
    private final int[] ranks,flag,role,seat,ship;
    private final int[] leads={-1,-1};
    private final int main;
    public static String name(int watch){
        return switch(watch){case 1->"盾手守板";case 2->"射手上舰";default->"自动分派";};
    }

    private static int take(int[] seats,int[] pool,int arm,int want){
        int n=Math.min(want,pool[arm]-seats[arm]);
        seats[arm]+=n;
        return n;
    }

    /** A large shield watch leaves up to two archers in the second line.
     * A volley watch commits bow crews even if this exposes both approaches. */
    private static void fill(int policy,int[] seats,int[] pool,int total,int main){
        int open=total;
        for(int n:seats)open-=n;
        if(policy==1){
            int shields=Math.min(open,Math.max(0,Math.min(2,main)-seats[1]-seats[0]));
            int swords=take(seats,pool,1,shields);
            open-=swords+take(seats,pool,0,shields-swords);
            int bows=main>=6?2:main>=4?1:0;
            open-=take(seats,pool,2,Math.min(open,Math.max(0,bows-seats[2])));
        }
        for(int arm:policy==1?WALL:VOLLEY)open-=take(seats,pool,arm,open);
    }

    public static int[] deployment(Campaign c){
        NavalFleet fleet=c.naval.fleet;
        int n=fleet.aboard(c);
        if(fleet.watch()==0)return ComradeLook.deployment(c,n);
        int[] ranks=new int[4];
        // Named comrades occupy the same real seats as on land.
        for(int i=0;i<ComradeLook.COUNT;i++)if(ComradeLook.present(c,i))
            ranks[ComradeLook.role(c,i)]++;
        fill(fleet.watch(),ranks,c.troops,n,n-2*fleet.manned(c));
        return ranks;
    }

    public NavalCrew(Campaign c){
        NavalFleet f=c.naval.fleet;
        int n=f.aboard(c);
        main=n-2*f.manned(c);
        ranks=deployment(c);flag=new int[4];
        if(f.watch()!=0)fill(f.watch(),flag,ranks,main,main);
        else{
            int open=main;
            for(int arm:FIELD)open-=take(flag,ranks,arm,open);
        }
        role=new int[n];seat=new int[n];ship=new int[n];
        int i=0,escort=0;
        for(int r:FIELD)for(int j=0;j<ranks[r];j++){
            role[i]=r;seat[i]=j;
            if(j<flag[r])ship[i]=OWN;
            else{
                int k=escort++/2;
                ship[i]=CUTTER+k;
                if(leads[k]<0)leads[k]=i;
            }
            i++;
        }
        if(i!=n||escort!=n-main)throw new IllegalStateException("Incomplete naval watch");
    }
    /** In battle-file order, followed by the healthy reserve. The ledger
     * presents the same READY seats as Roster.slot, in one pass across the
     * company instead of syncing it once per printed name. */
    public Roster.Man[] manifest(Campaign c){
        int[] head=new int[4],seen=new int[4];
        int offset=0;
        for(int arm:FIELD){head[arm]=offset;offset+=ranks[arm];}
        var members=new Roster.Man[c.count()];
        for(var m:c.roster.people(c))if(m.status==Roster.READY){
            int arm=m.role,ordinal=seen[arm]++;
            members[ordinal<ranks[arm]?head[arm]+ordinal:offset++]=m;
        }
        return members;
    }
    /** Spawn at the rail where the entity will ride, before the first
     * tracking packet. The captain is not a numbered passenger. */
    public record Berth(int ship,int post,double x,double z){}
    public Berth station(NavalDuel duel,boolean ally,int file){
        int id=ally?vessel(file):NavalDuel.RAIDER,post=file;
        if(ally)for(int i=0;i<file;i++)if(vessel(i)!=id)post--;
        var seat=NavalGangway.seat(id>=CUTTER,post);
        var h=duel.hull(id);
        return new Berth(id,post,h.x()-h.dz()*seat.u()+h.dx()*seat.v(),
            h.z()+h.dx()*seat.u()+h.dz()*seat.v());
    }
    /** Bowmen defend themselves inside knife range. Beyond it a shield
     * presented to the shot, or a swordsman still across the gap, is a
     * poorer target than a bow that just loosed. Archery still applies its
     * own draw reservation, friendly cover and exact impact test. */
    public static double bowMark(double distanceSq,boolean hostileBow,boolean shield,boolean separated){
        if(distanceSq<=TroopKit.BOW_NEAR*TroopKit.BOW_NEAR)return distanceSq;
        if(shield)return distanceSq+96;
        if(hostileBow)return Math.min(distanceSq,13+distanceSq*.003);
        return separated?distanceSq+6:distanceSq;
    }
    public int size(){return role.length;}
    public int aboard(){return main;}
    public int flagship(int arm){return flag[arm];}
    public int role(int file){return role[file];}
    public int seat(int file){return seat[file];}
    public int vessel(int file){return ship[file];}
    public int leader(int cutter){return leads[cutter];}
}
