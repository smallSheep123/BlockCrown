package cn.blockcrown.sim;

/** Tangential lists outside the four curtain walls. Coordinates in the
 * FieldPlan are measured from the near horse's marker, 12 m from centre. */
public final class TourneyGround {
    private TourneyGround(){}
    public static final int MID=12;
    public static FieldPlan choose(Terrain.Atlas atlas,int id){
        if(!Tourney.town(id))throw new IllegalArgumentException("A town is required");
        var home=Realm.PLACES[id];
        FieldPlan best=null;
        int cost=Integer.MAX_VALUE;
        // A gatehouse reaches 70 metres and the first trees are at 107 m.
        // The north entrance is preferred so the city banner remains visible.
        for(int offset:new int[]{0,-24,24})for(int radius:new int[]{82,87,93})
        for(int side=0;side<4;side++){
            if(id==HarbourPlan.SITE&&side==2)continue;
            int u=side==1?1:side==3?-1:0,v=side==0?-1:side==2?1:0;
            var plan=new FieldPlan(home.bx()+u*radius-v*(offset-MID),home.bz()+v*radius+u*(offset-MID),-v,u,8,false);
            int score=grade(atlas,plan,cost);
            if(score==Integer.MAX_VALUE)continue;
            score+=side*2+(radius-82)+Math.abs(offset)/3;
            if(score>=cost)continue;
            cost=score;best=plan;
            if(cost<=6)return best;
        }
        // A coastal remnant or a very steep imported seed still has a
        // surveyed riding lane. Never bulldoze or fill a wet cell.
        if(best!=null)return best;
        return PracticeGround.choose(atlas,home.bx(),home.bz(),Practice.PASS);
    }
    private static int grade(Terrain.Atlas atlas,FieldPlan p,int best){
        int cost=0,low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
        int[] rows=new int[17];
        for(int d=-17;d<=17;d++){
            int prev=0;
            for(int lane=-8;lane<=8;lane++){
                int x=p.bx(lane,d+MID),z=p.bz(lane,d+MID);
                if(!Terrain.inside(x,z))return Integer.MAX_VALUE;
                var q=atlas.column(x,z);
                int h=q.floor();
                if(q.flooded()||q.span())return Integer.MAX_VALUE;
                int change=d==-17?0:Math.abs(h-rows[lane+8]);
                int across=lane==-8?0:Math.abs(h-prev);
                if(change>1||across>1)return Integer.MAX_VALUE;
                if(Math.abs(lane)<=1&&Math.abs(d)<=14)cost+=change+across;
                // Prefer a continuous turf centre to a gate approach. A
                // road remains a valid fallback on narrow mountain sites.
                if(Math.abs(lane)<=6){
                    boolean paved=q.road()<=2.75;
                    if(!paved&&q.site()>=0){
                        var site=Realm.PLACES[q.site()];
                        // TownScenery.street carries the dressed paving
                        // beyond the gate before the atlas verge begins.
                        paved=site.town()&&Math.abs(x-site.bx())<=3&&Math.abs(z-site.bz())<=85;
                    }
                    if(paved)cost+=lane==0?(Math.abs(d)<=8?10:3):Math.abs(d)<=8?2:1;
                }
                if(cost>=best)return Integer.MAX_VALUE;
                prev=rows[lane+8]=h;
                low=Math.min(low,h);high=Math.max(high,h);
            }
        }
        return cost+(high-low)*4;
    }
}
