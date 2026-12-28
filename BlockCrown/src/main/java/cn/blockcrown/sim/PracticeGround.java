package cn.blockcrown.sim;

/** Temporary camera and deployment frame. This search never moves a campaign
 * party, alters terrain or asks the world generator to load a chunk. */
public final class PracticeGround {
    private PracticeGround(){}
    private static final int[] RINGS={0,4,8,14,22,32,46,62,80,104,136,176,224,288};
    private static final int[] TURNS={0,1,-1,2,-2,3,-3,4};
    private static final int LIMIT=18000;

    public static FieldPlan choose(Terrain.Atlas atlas,int x,int z,Practice kind){
        int site=Realm.near(x,z);
        FieldPlan start=site<0?FieldPlan.choose(atlas,x,z,x,z-20):outside(Realm.PLACES[site]);
        Search search=new Search(atlas,kind);
        if(!start.choke()&&search.fits(start))return start;
        FieldPlan local=search.nearby(start);
        if(local==null)local=search.clearing(start);
        return local!=null?local:search.reserve(x,z);
    }
    private static FieldPlan outside(Realm.Place p){
        return new FieldPlan(p.bx(),p.bz()-(p.town()?72:45),0,-1,8,false);
    }

    private static final class Search {
        private final Terrain.Atlas atlas;
        private final Practice kind;
        // Direct-mapped, request-local caches. Overlapping corridors and the
        // neighbouring crowns reuse their samples without retaining an atlas.
        private final int[] keys=new int[4096],ground=new int[4096],treeKeys=new int[256];
        private final Tree[] trees=new Tree[256];
        private int reads;
        Search(Terrain.Atlas atlas,Practice kind){this.atlas=atlas;this.kind=kind;}
        private static int key(int x,int z){
            return 1+(x-Terrain.MIN_X)*(Terrain.MAX_Z-Terrain.MIN_Z+1)+(z-Terrain.MIN_Z);
        }

        private FieldPlan nearby(FieldPlan start){
            FieldPlan best=null;
            double cost=Double.POSITIVE_INFINITY;
            int files=start.files()>=5?start.files():9;
            double theta=Math.atan2(start.dx(),start.dz());
            for(int radius:RINGS){
                if(radius>=cost)break;
                int points=radius==0?1:radius<=14?8:16;
                for(int turn:TURNS){
                    double score=radius+Math.abs(turn)*7;
                    if(score>=cost)continue;
                    double direction=theta+turn*Math.PI/4;
                    double dx=turn==0?start.dx():Math.sin(direction),dz=turn==0?start.dz():Math.cos(direction);
                    for(int i=0;i<points;i++){
                        if(reads>=LIMIT)return best;
                        double angle=theta+i*2*Math.PI/points;
                        int x=start.x()+(int)Math.round(radius*Math.sin(angle));
                        int z=start.z()+(int)Math.round(radius*Math.cos(angle));
                        if(!Terrain.inside(x,z)||floor(x,z)<=0)continue;
                        var plan=new FieldPlan(x,z,dx,dz,files,false);
                        if(fits(plan)){cost=score;best=plan;break;}
                    }
                }
            }
            return best;
        }

        // A road link is at least 32 blocks long. In thick woods try those
        // narrow openings explicitly, then centre a field on a treeless tile.
        private FieldPlan clearing(FieldPlan start){
            int cx=Terrain.cellX(start.x()),cz=Terrain.cellY(start.z()),limit=reads+12000;
            int depth=kind==Practice.BLADE?3:14;
            double theta=Math.atan2(start.dx(),start.dz());
            for(int ring=0;ring<=16;ring++){
                for(int i=cx-ring;i<=cx+ring;i++)for(int j=cz-ring;j<=cz+ring;j++){
                    if(Math.max(Math.abs(cx-i),Math.abs(cz-j))!=ring)continue;
                    if(reads>=limit)return null;
                    int tile=atlas.kind(i,j);
                    if(tile==Terrain.WATER||tile==Terrain.BRIDGE)continue;
                    int x=Terrain.blockX(i),z=Terrain.blockZ(j);
                    for(int m=atlas.connections(i,j);m!=0;m&=m-1){
                        int bit=Integer.numberOfTrailingZeros(m),u=bit%3-1,v=bit/3-1;
                        double scale=u*v==0?1:Math.sqrt(.5);
                        FieldPlan p=new FieldPlan(x+v,z-u,u*scale,v*scale,8,false);
                        if(fits(p))return p;
                    }
                    if(atlas.land(i,j)==Terrain.FOREST)continue;
                    for(int turn:TURNS){
                        double a=theta+turn*Math.PI/4,dx=Math.sin(a),dz=Math.cos(a);
                        FieldPlan p=new FieldPlan(x-(int)Math.round(depth*dx),z-(int)Math.round(depth*dz),dx,dz,8,false);
                        if(fits(p))return p;
                    }
                }
            }
            return null;
        }

        /** Very steep ridges and continuous woodland can exhaust the local
         * budget. Try the nearest settlement approaches in distance order.
         * A transverse lane just outside a curtain wall also works on a hill. */
        private FieldPlan reserve(int x,int z){
            boolean[] tried=new boolean[Realm.PLACES.length];
            for(int n=0;n<tried.length;n++){
                int id=-1;
                double best=Double.POSITIVE_INFINITY;
                for(int i=0;i<tried.length;i++)if(!tried[i]){
                    var p=Realm.PLACES[i];
                    double distance=Terrain.sq((double)x-p.bx())+Terrain.sq((double)z-p.bz());
                    if(distance<best){best=distance;id=i;}
                }
                tried[id]=true;
                var p=Realm.PLACES[id];
                FieldPlan plan=outside(p);
                if(fits(plan))return plan;
                if(!p.town())continue;
                for(int side:new int[]{-1,1}){
                    plan=new FieldPlan(p.bx()-14*side,p.bz()-81,side,0,8,false);
                    if(fits(plan))return plan;
                }
            }
            throw new IllegalStateException("No surveyed practice lane for "+kind);
        }

        private boolean fits(FieldPlan p){
            int base=floor(p.x(),p.z());
            if(base<=0)return false;
            if(kind==Practice.BLADE)return strip(p,0,0,6,2);
            int end=at(p,0,29);
            if(end<=0||Math.abs(end-base)>8||at(p,0,15)<=0)return false;
            int width=kind==Practice.PASS?8:6;
            // Reject broken flanks cheaply before walking the whole track.
            for(int side=-width;side<=width;side+=2*width){
                int prev=0;
                for(int i=0;i<=28;i+=4){
                    int h=Math.abs(at(p,side,i));
                    if(h==0||i>0&&Math.abs(h-prev)>3||Math.abs(h-Math.abs(at(p,0,i)))>5)return false;
                    prev=h;
                }
            }
            if(!strip(p,0,-1,29,8))return false;
            if(kind==Practice.PASS&&(!strip(p,-3,-1,29,8)||!saddle(p,-3,-1,1)))return false;
            // Match Battle.spawn's files and offsets, including back-rank horses.
            for(int team=0;team<2;team++){
                boolean ours=team==0;
                int count=kind.count(ours),files=Math.min(p.files(),count);
                for(int i=0;i<count;i++){
                    int role=kind.role(ours,i),row=i/files;
                    double side=(i%files-(files-1)*.5)*1.99;
                    double depth=ours?3-row*2.29-(role==2?3:0):25+row*2.17+(role==2?4:0);
                    int h=at(p,side,depth);
                    if(h<=0||Math.abs(h-at(p,0,depth))>5)return false;
                    if(role==3&&!saddle(p,side,depth,3))return false;
                    // The first order on the range posts both friendly bows
                    // five blocks behind the player. Check the path back too.
                    if(kind==Practice.VOLLEY&&ours&&role==2){
                        int prior=base;
                        for(int back=1;back<=5+row;back++){
                            int y=at(p,side*.52,-back);
                            if(y<=0||Math.abs(y-prior)>(back==1?2:1))return false;
                            prior=y;
                        }
                    }
                }
            }
            return true;
        }
        private int at(FieldPlan p,double side,double depth){
            return floor(p.bx(side,depth),p.bz(side,depth));
        }
        // A three-block-wide footprint around every step also tests the two
        // intervening squares of a diagonal. No diagonal corner cutting.
        private boolean strip(FieldPlan p,int side,int from,int to,int relief){
            int low=Integer.MAX_VALUE,high=0;
            for(int i=from;i<=to;i++){
                int x=p.bx(side,i),z=p.bz(side,i),h=floor(x,z);
                if(h<=0)return false;
                low=Math.min(low,h);high=Math.max(high,h);
                if(high-low>relief)return false;
                for(int u=x-1;u<=x+1;u++)for(int v=z-1;v<=z+1;v++)
                    if(Math.abs(floor(u,v)-h)>1)return false;
            }
            return true;
        }
        private boolean saddle(FieldPlan p,double side,double depth,int radius){
            int x=p.bx(side,depth),z=p.bz(side,depth);
            for(int r=0;r<=radius;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++){
                if(Math.max(Math.abs(i),Math.abs(j))!=r)continue;
                int h=floor(x+i,z+j);
                if(h<=0)continue;
                boolean clear=true;
                for(int u=x+i-1;clear&&u<=x+i+1;u++)for(int v=z+j-1;v<=z+j+1;v++){
                    int next=floor(u,v);
                    if(next>h||next<h-1){clear=false;break;}
                }
                if(clear)return true;
            }
            return false;
        }

        /** Zero marks water, a span or a built-up lot. A negative grade has a
         * local obstruction, so a wing can pass nearby but nobody spawns in it. */
        private int floor(int x,int z){
            if(!Terrain.inside(x,z))return 0;
            int slot=(x&63)|((z&63)<<6),key=key(x,z);
            if(keys[slot]==key)return ground[slot];
            keys[slot]=key;reads++;
            var c=atlas.column(x,z);
            if(c.span()||c.flooded())return ground[slot]=0;
            if(c.site()>=0){
                var p=Realm.PLACES[c.site()];
                int dx=x-p.bx(),dz=z-p.bz();
                int radius=Math.max(Math.abs(dx),Math.abs(dz));
                boolean gate=p.town()&&radius>=66&&Math.min(Math.abs(dx),Math.abs(dz))<=3;
                if((!gate&&radius<=(p.town()?68:36))||
                        (c.site()==HarbourPlan.SITE&&HarbourPlan.district(dx,dz)))return ground[slot]=0;
                if(atlas.crop(x,z,c)==5)return ground[slot]=-c.floor();
            }
            for(int a=Math.floorDiv(x-3,6);a<=Math.floorDiv(x+3,6);a++)
                for(int b=Math.floorDiv(z-3,6);b<=Math.floorDiv(z+3,6);b++){
                    Tree tree=tree(a,b);
                    if(tree==null)continue;
                    int dx=x-tree.x,dz=z-tree.z;
                    if(dx==0&&dz==0||tree.leaves<=c.floor()+(kind==Practice.PASS?4:3)&&dx*dx+dz*dz<=10)
                        return ground[slot]=-c.floor();
                }
            return ground[slot]=c.floor();
        }
        private record Tree(int x,int z,int leaves){}
        // MarchGenerator.Painter.forest uses the same jittered six-block grid.
        // Check the lowest possible branch of each crown against head height.
        private Tree tree(int a,int b){
            int slot=(a&15)|((b&15)<<4),key=key(a,b);
            if(treeKeys[slot]==key)return trees[slot];
            treeKeys[slot]=key;
            int r=Terrain.hash(atlas.seed+43,a,b),x=a*6+r%5,z=b*6+r/7%5;
            int zone=Provinces.at(x,z);
            if(r/57%100>=Provinces.density(zone,Terrain.FOREST))return trees[slot]=null;
            reads++;
            var c=atlas.column(x,z);
            if(c.bed()<Terrain.SEA+3||c.bed()>215||c.road()<6||c.span()||c.kind()==Terrain.SAND
                    ||r/57%100>=Provinces.density(zone,c.kind()))return trees[slot]=null;
            if(c.site()>=0){
                var p=Realm.PLACES[c.site()];
                int dx=x-p.bx(),dz=z-p.bz();
                if(Math.hypot(dx,dz)<p.radius()+13||c.site()==HarbourPlan.SITE&&HarbourPlan.district(dx,dz))
                    return trees[slot]=null;
            }
            boolean pine=Provinces.pine(zone,c.bed(),z,r);
            int bottom=pine?3:Provinces.height(zone,false,r)-(zone==Provinces.DUNES?1:3);
            return trees[slot]=new Tree(x,z,c.bed()+1+bottom);
        }
    }
}
