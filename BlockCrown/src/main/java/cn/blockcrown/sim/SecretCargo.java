package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Terrain.W;

/** The guide's purchase and any replacements are separate from the company's
 * daily bread. Patrols are scouts on this road, not second copies of an army. */
final class SecretCargo {
    static final int BATCH=6; // two loaves in the normal 3:1 conversion
    int deadline,wheat,loaves,boughtGrain,boughtBread,losses;
    boolean departed;
    Post[] posts={};

    SecretCargo(){}
    SecretCargo(int deadline){this.deadline=deadline;}
    int next(){return !departed?0:loaded()?2:-1;}
    boolean loaded(){return wheat+3*loaves==BATCH;}
    String progress(Campaign c){
        String left=deadline>c.time?"余 "+Stories.waitTime(deadline-c.time):"即将到期";
        String task=!departed?"到青禾村装麦":loaded()?"送粮至石泉村，行军速度降至八成"+
            (c.domain.hostile(0,2)?"，夜间巡兵视野减半":"，已停战，巡兵不再查货"):
            "在别处购买 6 份小麦或 2 份面包补送";
        return task+"。"+left;
    }
    void collect(Campaign c,boolean fourth){
        Site farm=c.sites.get(0),mill=c.sites.get(2);
        // The fee covers the guide's previously acquired wheat. The covered
        // batch leaves the local granary once, never the player's provisions.
        departed=true;wheat=BATCH;
        farm.stock[1]=Math.max(0,farm.stock[1]-wheat);
        var road=c.route(farm.x,farm.y,mill.x,mill.y);
        if(road.isEmpty())return;
        posts=new Post[fourth?4:3];
        for(int i=0;i<posts.length;i++){
            int index=(i+1)*road.size()/(posts.length+1);
            posts[i]=Post.place(c,road.get(index),i);
        }
    }
    boolean check(Campaign c){
        if(!departed||!c.domain.hostile(0,2)||c.domain.lands(c,0)==0)return false;
        boolean possible=loaded()&&c.here<0&&c.encounter<0&&c.domain.siege<0;
        int vision=c.hour()<6||c.hour()>=19?5:10;
        boolean intercepted=false;
        for(Post post:posts)intercepted|=post.step(c,vision,possible);
        return intercepted;
    }
    boolean valid(){
        if(deadline<=0||losses<0||wheat<0||wheat>BATCH||loaves<0||loaves>BATCH/3||
            boughtGrain<0||boughtBread<0||boughtGrain+3*boughtBread>=BATCH||
            posts==null||(!departed?posts.length!=0:posts.length<3||posts.length>4))return false;
        for(Post p:posts)if(p==null||!p.valid())return false;
        return loaded()?departed&&boughtGrain==0&&boughtBread==0:wheat==0&&loaves==0&&(!departed||losses>0);
    }

    static final class Post {
        double x,y;
        int first,second,seenX,seenY;
        boolean back,hunting;
        List<Integer> path=new ArrayList<>();
        private static int edge(Campaign c,int mid,int sign){
            int x=mid%W,y=mid/W;
            for(int i=12;i>0;i--){
                int px=x+sign*i,py=y+sign*(i/4);
                if(Terrain.atlas(c.seed).connected(px,py))return px+py*W;
            }
            return mid;
        }
        static Post place(Campaign c,int mid,int i){
            Post p=new Post();
            int sign=Terrain.hash(c.seed,mid,i)%2==0?1:-1;
            p.first=edge(c,mid,sign);p.second=edge(c,mid,-sign);
            // The guide's last sighting is the initial marker. Subsequent
            // coordinates require the player to come within scouting distance.
            p.x=p.seenX=p.first%W;p.y=p.seenY=p.first/W;
            return p;
        }
        private boolean contact(Campaign c){
            return Math.hypot(x-c.x,y-c.y)<=1.35&&
                Terrain.at(c.seed,round((x+c.x)/2),round((y+c.y)/2))!=Terrain.WATER;
        }
        boolean step(Campaign c,int range,boolean possible){
            double gap=Math.hypot(x-c.x,y-c.y);
            boolean chase=possible&&gap<=range;
            if(chase&&contact(c))return true;
            // Refresh a moving target on a staggered cadence. Return to
            // the patrol circuit on losing sight, even after a reload.
            if(chase){
                if(!hunting||path.isEmpty()||(c.time+first)%4==0){
                    int tile=Campaign.anchor(c.seed,c.x,c.y);
                    if(tile>=0)path=c.route(x,y,tile%W,tile/W);
                }
            }else if(hunting||path.isEmpty()){
                if(!hunting&&x==(back?first:second)%W&&y==(back?first:second)/W)back=!back;
                int aim=back?first:second;
                path=c.route(x,y,aim%W,aim/W);
            }
            hunting=chase;
            Position pos=c.advance(x,y,path,chase?11.4:6.8);
            x=pos.x();y=pos.y();
            if(Math.hypot(x-c.x,y-c.y)<=range*2){
                seenX=round(x);seenY=round(y);
            }
            return possible&&contact(c);
        }
        boolean valid(){
            return TradeRoutes.tile(first)&&TradeRoutes.tile(second)&&TradeRoutes.point(x,y)&&
                Terrain.valid(seenX,seenY)&&TradeRoutes.steps(path);
        }
    }
}
