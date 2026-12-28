package cn.blockcrown.sim;

/**
 * Survey of the marches. Strategic integer coordinates mark the centre of the public square.
 * The first eight indices are stable to permit migration of 0.1 ledgers.
 */
public final class Realm {
    private Realm() {}
    public static final int WALL=60, WALK=14;
    public static int towerHeight(boolean gate,boolean front){return front?24:gate?21:23;}
    public static int spireHeight(boolean gate,boolean front,boolean spire){
        return (int)Math.round((gate?5:6)*(front||spire?1.68:1.05));
    }
    public record Stair(int top,int baseY,int topY) {
        public int level(int a,int localBed) {
            if(a>top)return localBed+WALK;
            int interpolated=baseY+Math.floorDiv((topY-baseY)*(a-17),top-17);
            return Math.max(localBed,interpolated);
        }
    }
    public static Stair stair(Terrain.Atlas map,int bx,int bz,int sx,int sz,boolean across){
        int x=bx+(across?0:WALL*sx),z=bz+(across?WALL*sz:0);
        int u=across?sx:0,v=across?0:sz;
        int bottom=map.column(x+17*u,z+17*v).bed();
        int a=41,top=map.column(x+a*u,z+a*v).bed()+WALK;
        // A new landing may itself be higher. Re-sample until the flight has room
        // for every riser, leaving at least two clear columns before a corner drum.
        while(a<50&&top-bottom>a-17){
            a++;
            top=map.column(x+a*u,z+a*v).bed()+WALK;
        }
        while(a>28&&top<bottom){
            a--;
            top=map.column(x+a*u,z+a*v).bed()+WALK;
        }
        return new Stair(a,bottom,top);
    }
    public record Place(String name, int x, int y, int side, boolean town, int produce) {
        public int bx() { return Terrain.blockX(x); }
        public int bz() { return Terrain.blockZ(y); }
        public int radius() { return town ? 94 : 40; }
        public int motif(){return Math.floorMod(x*17+y,5);}
    }
    public static final Place[] PLACES = {
        new Place("青禾村",72,147,0,false,1),
        new Place("赤脊镇",120,72,0,true,5),
        new Place("石泉村",39,45,2,false,4),
        new Place("风车村",132,228,3,false,0),
        new Place("双桅镇",261,138,1,true,0),
        new Place("松垒村",291,45,2,false,2),
        new Place("牧风村",330,213,1,false,3),
        new Place("渔灯村",234,237,3,false,2),
        new Place("雾峡堡",154,31,2,true,4),
        new Place("白桦驿",83,93,2,false,2),
        new Place("石鹿村",34,124,0,false,3),
        new Place("磨坊湾",159,141,0,false,0),
        new Place("砾丘镇",61,210,0,true,3),
        new Place("苇塘村",111,174,0,false,1),
        new Place("盐沼村",95,247,3,false,4),
        new Place("荒钟堡",142,196,3,true,5),
        new Place("银杉镇",232,56,2,true,2),
        new Place("鸦岭关",332,84,1,true,5),
        new Place("鹿角村",269,96,2,false,4),
        new Place("落帆村",222,114,1,false,1),
        new Place("草汀驿",309,156,1,false,0),
        new Place("白石渡",226,193,3,false,5),
        new Place("暮砧镇",281,212,3,true,5),
        new Place("海崖村",306,247,1,false,3),
        // The old charter and all player site indices remain intact. Each frontier has
        // two chartered towns, four villages, its own producers and a distinct skyline.
        new Place("白炬关",409,57,4,true,5),
        new Place("霜镜城",513,84,4,true,4),
        new Place("狩雪村",377,99,4,false,4),
        new Place("雪脂村",467,33,4,false,3),
        new Place("松针驿",449,94,4,false,2),
        new Place("旧矿营",539,47,4,false,5),
        new Place("风帆港",512,171,5,true,0),
        new Place("青釉城",437,215,5,true,5),
        new Place("沉锚村",470,143,5,false,2),
        new Place("织网村",539,131,5,false,3),
        new Place("桶箍村",396,174,5,false,1),
        new Place("灯螺村",519,239,5,false,0),
        new Place("琥珀关",397,319,6,true,5),
        new Place("日轮城",290,363,6,true,0),
        new Place("铜井村",340,285,6,false,5),
        new Place("椰影村",463,342,6,false,1),
        new Place("赭岩驿",247,319,6,false,4),
        new Place("陶渠村",341,394,6,false,1),
        new Place("大角城",96,339,7,true,4),
        new Place("红栎寨",157,385,7,true,2),
        new Place("渡鸦驿",142,308,7,false,0),
        new Place("野蜂村",54,302,7,false,1),
        new Place("牧鹿村",118,384,7,false,4),
        new Place("黑麦村",43,380,7,false,1)
    };
    public static String landmark(int index){
        return switch(index){
            case 1->"炭炉坊";case 4->"双桅行会";case 8->"峡口烽台";case 12->"砾丘马场";
            case 15->"荒钟楼";case 16->"银杉猎苑";case 17->"鸦岭箭楼";case 22->"双炉铁厂";
            case 24->"三炬烽台";case 25->"冰湖望星台";case 30->"海风灯楼";case 31->"青釉官窑";
            case 36->"双拱水渠";case 37->"日晷庭";case 42->"角旗大帐";case 43->"栎木长厅";
            default->"风磨";
        };
    }
    public record Quarters(int hallX,int hallZ,int yardX,int yardZ){}
    /** The lord builds on the highest spur. Commerce uses low ground, lookouts take the
     * next highest ridge. Positions are stable for both real blocks and distant rendering. */
    public static Quarters quarters(Terrain.Atlas map,int id){
        Place p=PLACES[id];
        int seat=0,yard=0,high=Integer.MIN_VALUE,best=Integer.MIN_VALUE;
        int[] heights=new int[4];
        for(int i=0;i<4;i++){
            int u=(i&1)*2-1,v=(i>>1)*2-1;
            int y=heights[i]=map.column(p.bx()+u*39,p.bz()+v*39).floor();
            if(y>high){high=y;seat=i;}
        }
        // Watchtowers face the heights. The harbour light faces its southern anchorage.
        boolean lookout=id==8||id==15||id==17||id==24||id==25;
        for(int i=0;i<4;i++){
            if(i==seat)continue;
            int score=lookout?heights[i]:-heights[i];
            if(score>best){best=score;yard=i;}
        }
        return new Quarters(39*((seat&1)*2-1),39*((seat>>1)*2-1),42*((yard&1)*2-1),42*((yard>>1)*2-1));
    }
    /** Shared massing and door survey. Signed depth points from the door into the house.
     * Both real blocks and the far model start from this plan, including rotated roofs. */
    public record Home(int x,int z,int doorX,int doorZ,int floor,int eave,boolean cottage,boolean timber){
        public boolean turned(){return doorX==x;}
        public int depth(){return turned()?Integer.signum(z-doorZ):Integer.signum(x-doorX);}
    }
    private static void lot(java.util.List<Home> out, Terrain.Atlas map,Place town,int x,int z,
                            boolean cottage,boolean upper){
        int mx=town.bx()+x,mz=town.bz()+z;
        int side=Integer.signum(x),entrance=Math.abs(z)<32?-Integer.signum(z):Integer.signum(z);
        boolean lane=Math.abs(x)==43&&Math.abs(z)>=20||Math.abs(x)==27&&Math.abs(z)<=12;
        boolean turn=!cottage&&town.town()&&Math.abs(x)<=12;
        if(!cottage&&town.town()&&lane){
            int center=map.column(mx,mz).bed();
            turn=Math.abs(map.column(mx,mz-entrance*5).bed()-center)<Math.abs(map.column(mx-5*side,mz).bed()-center)
                    ||((x+z+town.motif())&1)==0;
        }
        int doorX=turn?x:x-side*(cottage?4:5),doorZ=turn?z-5*entrance:z;
        boolean wood=((cottage?side:x)+z+town.motif())%3==0;
        out.add(new Home(x,z,doorX,doorZ,map.column(town.bx()+doorX,town.bz()+doorZ).bed()+1,
                upper?(cottage?6:7):4,cottage,wood));
    }
    public static java.util.List<Home> homes(Terrain.Atlas map,Place p,Quarters q,int side){
        var lots=new java.util.ArrayList<Home>(p.town()?16:3);
        lot(lots,map,p,15*side,side<0?-9:-8,true,false);
        lot(lots,map,p,15*side,side<0?8:10,true,p.town());
        if(!p.town()){
            lot(lots,map,p,22*side,side<0?-22:23,false,false);
            return lots;
        }
        for(int z:new int[]{-26,-12,12,26})lot(lots,map,p,27*side,z,false,z>0);
        lot(lots,map,p,11*side,-26,false,false);
        lot(lots,map,p,11*side,28,false,true);
        for(int z:new int[]{-23,-10,11,23})lot(lots,map,p,43*side,z,false,(z+side+p.motif())%3!=0);
        for(int v:new int[]{-1,1}){
            lot(lots,map,p,12*side,43*v,false,v!=side);
            if((q.hallX()!=39*side||q.hallZ()!=39*v)&&(q.yardX()!=42*side||q.yardZ()!=42*v))
                lot(lots,map,p,40*side,41*v,false,true);
        }
        return lots;
    }
    // Edges are survey endpoints; the actual roads are routed along passable slopes.
    public static final int[][] ROUTES={
        {2,9},{2,10},{1,8},{1,9},{10,0},{0,9},{0,13},{0,12},{13,11},{13,15},
        {11,1},{11,15},{12,14},{12,13},{14,3},{3,15},{12,3},{8,16},{1,19},
        {11,4},{15,21},{3,7},{16,5},{16,18},{16,19},{5,17},{17,18},{18,19},
        {18,4},{19,4},{4,20},{4,21},{17,20},{20,6},{6,22},{6,23},{23,22},
        {21,22},{22,7},{21,7},{4,22},
        {17,26},{17,24},{20,26},{26,24},{26,28},{24,27},{24,28},{27,25},{27,29},
        {28,25},{25,29},{25,33},{25,32},{28,32},{26,34},{20,34},{34,32},{34,31},
        {32,33},{32,30},{32,31},{33,30},{30,35},{35,31},{31,38},{34,23},{23,38},
        {22,38},{7,40},{22,40},{38,40},{38,36},{31,36},{35,36},{35,39},{36,39},
        {39,41},{36,41},{36,37},{40,37},{41,37},{40,44},{37,43},
        {14,45},{14,44},{3,44},{3,45},{44,42},{44,43},{45,42},{45,47},
        {42,47},{42,46},{42,43},{43,46},{46,47}
    };
    public static int near(int bx,int bz) {
        for(int i=0;i<PLACES.length;i++){
            Place s=PLACES[i];
            int dx=bx-s.bx(),dz=bz-s.bz(),r=s.radius();
            if(i==HarbourPlan.SITE&&HarbourPlan.ashore(dx,dz))return i;
            if(Math.abs(dx)<=r && Math.abs(dz)<=r && dx*dx+dz*dz<=r*r)return i;
        }
        return -1;
    }
    static void populate(Campaign c) {
        for (int i=0;i<PLACES.length;i++) {
            Place p=PLACES[i];
            int[] stock, rates;
            if (i==0) { stock=new int[]{85,104,42,65,17,15}; rates=new int[]{4,10,-1,4,-2,-2}; }
            else if (i==1) { stock=new int[]{38,31,27,18,14,81}; rates=new int[]{-4,-4,-5,-4,-3,8}; }
            else if (i==2) { stock=new int[]{34,17,29,22,59,69}; rates=new int[]{-4,-3,-3,-1,5,4}; }
            else if (i==3) { stock=new int[]{116,99,38,49,27,20}; rates=new int[]{8,6,-2,3,-1,-1}; }
            else if (i==4) { stock=new int[]{128,18,35,24,18,12}; rates=new int[]{10,-7,-3,-3,-4,-7}; }
            else if (i==5) { stock=new int[]{50,59,110,26,17,19}; rates=new int[]{-4,4,11,-2,-1,-3}; }
            else if (i==6) { stock=new int[]{40,32,25,86,68,24}; rates=new int[]{-3,-3,-4,5,7,-1}; }
            else if (i==7) { stock=new int[]{48,25,84,30,34,54}; rates=new int[]{-3,-3,7,-2,0,2}; }
            else {
                stock=new int[]{55,32,36,26,21,24};
                rates=new int[]{-3,-3,-3,-2,-2,-2};
                int other=(p.produce+2+i%3)%6;
                stock[p.produce]+=55; stock[other]+=28;
                rates[p.produce]=8; rates[other]=3;
                if (p.town) for(int k=0;k<6;k++) if(rates[k]<0) rates[k]--;
            }
            c.sites.add(new Campaign.Site(p.name,p.x,p.y,p.side,p.town,stock,rates));
        }
    }
}
