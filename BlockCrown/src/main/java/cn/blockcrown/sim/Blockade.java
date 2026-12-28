package cn.blockcrown.sim;

/** Eligibility and layout of the existing gates. No new campaign or chunk
 * state: the siege army, the town's current owner and safe conduct decide. */
public final class Blockade {
    private Blockade(){}
    private static Campaign.Party camp(Campaign c,int id){
        if(id<0||id>=c.sites.size()||!c.sites.get(id).town)return null;
        int index=c.domain.besieger(c,id);
        if(index<0)return null;
        var army=c.parties.get(index);
        return c.domain.hostile(army.faction,c.sites.get(id).faction)&&
                (army.hero<0||!c.compact.absent(c,army.hero))?army:null;
    }
    /** Civilian pass, diplomatic invitation and the unpledged traveller are
     * checked exactly as they are at the counter. Market closure is separate. */
    public static boolean barred(Campaign c,int id){
        return id>=0&&id<c.sites.size()&&c.sites.get(id).town&&Civic.barred(c,id)&&
                (c.domain.siege==id||camp(c,id)!=null);
    }
    public static boolean field(Campaign c,int id){
        if(c.encounter<0||c.encounter>=c.parties.size()||c.defence()>=0||c.mission.active())return false;
        var enemy=c.parties.get(c.encounter);
        if(enemy.kind!=Dominion.NOBLE&&enemy.kind!=2||enemy.count<=0)return false;
        var camp=camp(c,id);
        if(camp==null)return false;
        if(enemy==camp||SiegeColumn.partner(c,enemy)==camp)return true;
        if(c.career.vanguard(c)==0||enemy.faction!=c.sites.get(id).faction)return false;
        var ally=c.parties.get(c.career.attached);
        return (ally==camp||SiegeColumn.partner(c,ally)==camp)&&SiegeColumn.approaching(enemy,camp);
    }
    /** A camp uses the site's strategic tile. Its two standards stand on
     * different sides of the north road, never in the defenders' market. */
    public record Post(int site,int x,int z){}
    public static Post post(Campaign c,Campaign.Party p){
        if(p.count<=0||p.kind!=Dominion.NOBLE&&p.kind!=2)return null;
        int id=p.camp>=0?p.camp:p.intent==Strategy.STORM?p.destination:-1;
        if(id<0)return null;
        var commander=camp(c,id);
        if(commander==null||p!=commander&&SiegeColumn.arrived(c,commander)!=p)return null;
        var town=Realm.PLACES[id];
        return new Post(id,town.bx()+(p==commander?-7:7),town.bz()-Realm.WALL-18);
    }
    static boolean near(Campaign c,Post post){
        int x=Terrain.blockX(c.x),z=Terrain.blockZ(c.y);
        return c.here==post.site&&radius(x,z,post.site)>Realm.WALL&&Math.hypot(x-post.x,z-post.z)<=14;
    }
    /** North is the normal approach. Resolve an arrival from inside to the
     * nearest road, including a deterministic tie at the town centre. */
    public static int side(int dx,int dz){
        if(Math.abs(dx)>Math.abs(dz))return dx>0?1:3;
        return dz>0?2:0;
    }
    public static int dx(int side){return side==1?1:side==3?-1:0;}
    public static int dz(int side){return side==0?-1:side==2?1:0;}
    public static int radius(int x,int z,int site){
        var town=Realm.PLACES[site];
        return Math.max(Math.abs(x-town.bx()),Math.abs(z-town.bz()));
    }
    /** Leave space behind the last rank, including split militia or mounted
     * wings. Only a relief fight uses this origin; the siege gate is at 60. */
    static int depth(Campaign c,int files){
        int ranks=Math.max(0,c.count()+c.career.support(c)-1)/files;
        double rear=Math.max(2.29*ranks,2.8*ranks-3);
        if(Deployment.split(c))rear=Math.max(rear,7.25+2.29*((c.count()-1)/files));
        if(c.troops[3]>0)rear=Math.max(rear,4.85+1.24*Math.min(3,(c.troops[3]-1)/2)+3.35*((c.troops[3]-1)/8));
        return Math.min(36,Math.max(12,(int)Math.ceil(rear)+7));
    }
}
