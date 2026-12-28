package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import static cn.blockcrown.sim.Campaign.PER_HOUR;

/** A raiding camp is a timed stop by the very same outlaw party.
 * No extra world markers, simulated armies or rewards live in the save. */
public final class Raid {
    private Raid(){}
    public static final int FIELD=0,STORM=1,STEAL=2,GUARD=3;
    static final int STAY=18;
    static final int SCATTER=3*Campaign.PER_DAY;
    public static boolean night(Campaign c){return c.hour()<6||c.hour()>=19;}
    /** Files 0..2 of each rank are footmen, then a bow. Keep the same
     * identity on the road and in battle, with one of each coat per rank. */
    public static int outlawFace(long seed,int band,int file){
        int style=(Terrain.hash(seed,band,-1-file/4)%3+file%4)%3;
        int faces=style==2?2:3;
        return style+3*(Terrain.hash(seed,band,1+file)%faces);
    }
    private static boolean band(Party p){
        return p!=null&&p.kind==1&&!p.expedition&&p.camp<0&&p.count>0;
    }
    public static int hours(Campaign c,Party p){
        if(!band(p)||p.inactiveUntil>c.time||p.denUntil<=c.time)return 0;
        return 1+(p.denUntil-c.time-1)/PER_HOUR;
    }
    public static String status(Campaign c,Party p){
        int h=hours(c,p);
        if(h==0)return "";
        int hour=p.denUntil/PER_HOUR%24,minute=p.denUntil%PER_HOUR*6;
        return "匪营将在 "+(hour<10?"0":"")+hour+":"+(minute<10?"0":"")+minute+" 拔营（约剩 "+h+" 小时）";
    }
    /** Capture the actual wait before intercept() clears the route. An escort,
     * a siege or a fort stay must never turn into a defence of a stray wagon. */
    public static boolean watching(Campaign c,Party p){
        return band(p)&&hours(c,p)==0&&c.time>=p.inactiveUntil&&night(c)&&
            c.here<0&&c.waitUntil>c.time&&c.workSite<0&&c.tracking<0&&c.path.isEmpty()&&
            c.career.attached<0&&c.domain.siege<0&&!c.mission.active()&&!c.naval.sailing()&&
            !c.enterprise.accompanying(c)&&!c.routes.active(TradeRoutes.SHIP)&&
            !c.routes.active(TradeRoutes.SAIR)&&!c.routes.active(TradeRoutes.WHEAT);
    }
    public static int mode(Campaign c){
        if(c.encounter<0||c.encounter>=c.parties.size()||c.mission.active()||c.naval.sailing())return FIELD;
        Party p=c.parties.get(c.encounter);
        if(!band(p))return FIELD;
        if(hours(c,p)>0)return night(c)?STEAL:STORM;
        return c.raidWatch&&night(c)&&c.here<0?GUARD:FIELD;
    }
    public static String title(Campaign c){
        return switch(mode(c)){
            case STORM->"强攻匪营";
            case STEAL->"夜袭匪营";
            case GUARD->"营地夜防";
            default->"";
        };
    }
    public static String hint(Campaign c){
        return switch(mode(c)){
            case STORM->"哨兵已有戒备。破营后，匪队要多休整三天";
            case STEAL->"潜行绕哨，靠近号架按 R 割断号绳，延迟增援";
            case GUARD->{
                boolean asleep=c.count()-c.troops[3]>1;
                yield asleep?(supply(c)>=0?"靠近号架按 R 唤醒同伴，守住辎重":"靠近号架按 R 唤醒同伴"):
                    supply(c)>=0?"拦下纵火者，守住辎重":"击退来犯的游匪";
            }
            default->"";
        };
    }
    /** Actual ground only. Do not snap travelling parties to convenient
     * villages or bridges, or start a camp in the middle of a settlement. */
    public static boolean fits(Terrain.Atlas map,int x,int z){
        if(!Terrain.inside(x,z)||Realm.near(x,z)>=0)return false;
        var center=map.column(x,z);
        if(center.flooded()||center.span())return false;
        int good=0;
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++){
            int u=x+i*4,v=z+j*4;
            if(!Terrain.inside(u,v))return false;
            var col=map.column(u,v);
            if(col.span()||col.flooded()||Realm.near(u,v)>=0)return false;
            if(Math.abs(col.floor()-center.floor())<=2)good++;
        }
        return good>=19;
    }
    /** One stop per successful theft. Keep the original position, purse,
     * identity, size and active contracts. An empty cart is not plunder. */
    static boolean camp(Campaign c,Party p,Party cart,int silver){
        if(!band(p)||cart.kind!=0||cart.count<=0||cart.freight<=0&&silver<=0||
            p.denUntil>c.time||!fits(Terrain.atlas(c.seed),Terrain.blockX(p.x),Terrain.blockZ(p.y)))return false;
        p.denUntil=c.time+STAY*PER_HOUR;
        p.intent=Strategy.REST;p.destination=-1;p.path.clear();
        return true;
    }
    /** Stop a couple of idle travelling bands for the night, prioritising
     * a camp within a rider's reach. Hunters, escorts and pursued companies
     * keep moving. Their exact patrol routes remain in the ledger for dawn. */
    static void dusk(Campaign c){
        if(c.time%Campaign.PER_DAY!=18*PER_HOUR)return;
        Party first=null,second=null;
        double one=Double.POSITIVE_INFINITY,two=Double.POSITIVE_INFINITY;
        int occupied=0;
        for(int i=0;i<c.parties.size();i++){
            Party p=c.parties.get(i);
            if(!band(p))continue;
            if(hours(c,p)>0){if(++occupied==2)return;continue;}
            if(c.tracking==i||p.inactiveUntil>c.time||p.intent!=Strategy.PATROL||p.path.isEmpty())continue;
            double d=Math.hypot(c.x-p.x,c.y-p.y);
            if(d<2.5||d>two)continue;
            if(!fits(Terrain.atlas(c.seed),Terrain.blockX(p.x),Terrain.blockZ(p.y)))continue;
            if(d<one){second=first;two=one;first=p;one=d;}
            else{second=p;two=d;}
        }
        if(first!=null)first.denUntil=c.time+12*PER_HOUR;
        if(second!=null&&occupied==0)second.denUntil=c.time+12*PER_HOUR;
    }
    /** The guard of the camp is part of that party, never a new reserve. */
    public static int sentries(int men){return men<=0?0:men<6?1:2;}
    /** The raiders do not move to meet the player in another biome.
     * Face the approach used on the chart, reversing the same analysed
     * ground for a raid, so the camp centre remains the exact ledger fix. */
    public static final int REACH=26;
    public static FieldPlan layout(Campaign c){
        int kind=mode(c);
        if(kind==FIELD)return null;
        Party p=c.parties.get(c.encounter);
        int x=Terrain.blockX(c.x),z=Terrain.blockZ(c.y),u=Terrain.blockX(p.x),v=Terrain.blockZ(p.y);
        var atlas=Terrain.atlas(c.seed);
        boolean defend=kind==GUARD;
        int a=defend?x:u,b=defend?z:v;
        if(!fits(atlas,a,b))return null;
        var arrival=FieldPlan.choose(atlas,a,b,defend?u:x,defend?v:z);
        if(arrival.choke())return null;
        if(defend)return arrival;
        int start=arrival.bx(0,REACH),end=arrival.bz(0,REACH);
        if(Realm.near(start,end)>=0||atlas.column(start,end).flooded())return null;
        return new FieldPlan(start,end,-arrival.dx(),-arrival.dz(),arrival.files(),false);
    }
    /** Eighths of one suspicion point. A blind sentry cannot see through
     * a tree. Sprinting within arm's reach still makes enough noise. */
    public static int spot(int prior,boolean crouched,boolean running,boolean facing,boolean sight,double sq){
        if(sight&&sq<3.24||running&&sq<36)return 800;
        boolean seen=sight&&(sq<16||facing&&sq<196);
        if(!seen)return Math.max(0,prior-7);
        return Math.min(800,prior+(crouched?7:running?36:21)*(sq<36?2:1));
    }
    /** A cut rope buys time, not permanent immunity. A distant sleeper
     * eventually wakes even when every sentry was taken down silently. */
    public static int delay(int mode,boolean cut,int seat){
        int stagger=Math.floorMod(seat,4)*5;
        return switch(mode){
            case STORM->0;
            case GUARD->170+stagger;
            case STEAL->(cut?138:18)+stagger;
            default->0;
        };
    }
    /** Apply only after the ordinary win has been validated. A defeat already
     * loses half the cargo. Never take newly awarded spoils or mission items. */
    public static int supply(Campaign c){return c.cargo[0]>0?0:-1;}
    public static boolean burned(Campaign c,int good){
        if(good!=0||c.cargo[good]<=0)return false;
        c.cargo[good]--;
        return true;
    }
}
