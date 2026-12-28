package cn.blockcrown.sim;

/** Local tactical frame. Select a line of advance on the actual battlefield (no flattening).
 * All samples are atlas reads. Only the final spawn points request Minecraft chunks.
 */
public record FieldPlan(int x,int z,double dx,double dz,int files,boolean choke) {
    public int bx(double lateral,double forward){return x+(int)Math.round(lateral*dz+forward*dx);}
    public int bz(double lateral,double forward){return z+(int)Math.round(-lateral*dx+forward*dz);}
    public float yaw(){return (float)-Math.toDegrees(Math.atan2(dx,dz));}
    /** A general waits for an opening volley or commits the flanks first. The clock
     * is absolute and a short-range threat overrides it, so a detachment never stalls. */
    public enum Opening {
        CHARGE(0,0,false,"来敌正面压上"),
        SCREEN(91,116,false,"敌军列盾掩护弓手"),
        HOOK(103,42,true,"敌骑离阵，留意两翼"),
        RESERVE(122,155,false,"敌守中军，骑兵尚未出动");
        private final int foot,horse;
        public final boolean wheels;
        public final String cue;
        Opening(int foot,int horse,boolean wheels,String cue){
            this.foot=foot;this.horse=horse;this.wheels=wheels;this.cue=cue;
        }
        public boolean waits(int elapsed,double rangeSq,boolean mounted){
            return elapsed<(mounted?horse:foot)&&rangeSq>81;
        }
    }
    public Opening opening(int hero){
        if(choke)return Opening.SCREEN;
        if(hero<0)return Opening.CHARGE;
        return switch(Strategy.type(hero)){
            case 1,2->Opening.SCREEN;
            case 3,7->Opening.RESERVE;
            case 4,5->Opening.HOOK;
            default->Opening.CHARGE;
        };
    }
    /** Local score. A fighter in immediate reach preempts distant reservations.
     * Prefer an unengaged opponent across the same lane over a crowded centre. */
    public static double threat(double rangeSq,double lateral,int assigned,boolean same,boolean bow,boolean rider,boolean archer,boolean cavalry){
        if(rangeSq<=(rider?13.25:5.55))return rangeSq*(same?.82:1);
        // A charging horse can be far closer than its line. A flat cap made
        // everyone pile on the same rider after the first few reservations.
        int n=Math.min(10,Math.max(0,assigned)),excess=Math.max(0,n-2);
        double weight=Math.min(68,Math.max(17,rangeSq*.34));
        double occupied=(weight*n+17*excess*excess)*(bow?.56:1);
        double crossing=Math.min(lateral*lateral,145)*(bow?.04:rider?.14:.43);
        double score=rangeSq+occupied+crossing;
        if(rider&&archer)score*=.69;
        if(!bow&&!rider&&cavalry)score*=.89;
        return Math.max((rider?13.25:5.55)+.01,score*(same?.93:1));
    }
    public static FieldPlan choose(Terrain.Atlas map,int x,int z,int enemyX,int enemyZ){
        var start=map.column(x,z);
        if(start.span())return new FieldPlan(x,z,enemyX<x?-1:1,0,3,true);
        double best=Double.POSITIVE_INFINITY;
        FieldPlan pick=null;
        for(int angle=0;angle<8;angle++){
            double theta=angle*Math.PI/4,dx=Math.sin(theta),dz=Math.cos(theta);
            FieldPlan test=new FieldPlan(x,z,dx,dz,9,false);
            double facing=(dx*(enemyX-x)+dz*(enemyZ-z))/Math.max(1,Math.hypot(enemyX-x,enemyZ-z));
            double cost=12-12*facing;
            int danger=0;
            for(int side:new int[]{0,-3,3,-8,8}){
                int prior=start.floor();
                for(int step=-8;step<=33;step++){
                    int u=test.bx(side,step),v=test.bz(side,step);
                    var p=map.column(u,v);
                    if(!Terrain.inside(u,v)||p.flooded()){
                        cost+=Math.abs(side)<4?230:17;danger++;
                    }
                    if(step>-8){
                        int rise=Math.abs(prior-p.floor());
                        if(rise>1){cost+=Math.abs(side)<4?25*rise:6*rise;danger++;}
                        else cost+=rise*.32;
                    }
                    prior=p.floor();
                    if(p.kind()==Terrain.FOREST&&p.road()>5)cost+=.23;
                    if(p.site()>=0){
                        var lot=Realm.PLACES[p.site()];
                        int xx=Math.abs(u-lot.bx()),zz=Math.abs(v-lot.bz());
                        if(xx<lot.radius()&&zz<lot.radius()&&Math.min(xx,zz)>3)cost+=6;
                    }
                }
            }
            if(cost<best){
                best=cost;
                pick=new FieldPlan(x,z,dx,dz,danger>8?3:danger>3?5:9,danger>8);
            }
        }
        return pick;
    }
}
