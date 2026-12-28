package cn.blockcrown.sim;

import java.util.HashSet;
import static cn.blockcrown.sim.SkirmishLine.*;

public final class SkirmishLineChecks {
    private static int checks,files,tree,overlap,detoured,sampled;
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
        checks++;
    }
    private static void choices(){
        check(consider(36,64,false,false)&&!consider(36,130,false,false),"wild chase");
        check(consider(1,13,false,true)&&!consider(36,400,true,false),"contact or long run");
        check(consider(400,600,true,false)&&!consider(400,600,false,false),"bow envelope");
        check(!consider(400,300,false,true),"rider lost his opponent");
        for(int n=0;n<140;n++)for(int k=0;k<6;k++){
            int escorts=escorts(n,k);
            check(escorts>=0&&escorts<=k&&escorts<=2&&escorts<=n/2,"screen too large");
        }
        check(escorts(2,1)==1&&escorts(9,3)==2&&escorts(40,0)==0,"body count");
        for(int i=0;i<=6;i++)for(int j=0;j<8;j++)
            check(eligible(i,(j&1)!=0,(j&2)!=0,(j&4)!=0)==(i==0&&j==0),"orders overridden");
        check(urgent(35,false,false,-.09)&&!urgent(42,false,false,0),"nearby footman");
        check(urgent(42,false,true,0)&&!urgent(70,false,true,.5),"infantry approaching");
        check(urgent(120,true,false,.15)&&urgent(165,true,true,0),"rider not detected");
        check(!urgent(120,true,false,-.2)&&!urgent(225,true,true,.41),"departing or distant horse");
        for(int i=0;i<32;i++)for(int side:new int[]{1,-1})for(boolean horse:new boolean[]{true,false}){
            double a=i*Math.PI/16,ux=Math.sin(a),uz=Math.cos(a);
            var p=screen(100,-60,100+10*ux,-60+10*uz,100+side*uz,-60-side*ux,horse);
            double x=p.x()-100,z=p.z()+60,along=x*ux+z*uz,cross=x*uz-z*ux;
            check(along>2&&along<4&&Math.abs(cross)>1.2&&Math.signum(cross)==side,"archer blocked or wrong flank");
            check(horse==(along>3),"horse interception");
        }
        check(screen(0,0,0,0,-1,2,false)==null,"zero target");
    }
    private static void stuck(){
        var s=new Stuck();
        int total=0;
        for(int i=0;i<500;i++)if(s.turn(i,.1*(i%2),-.1))total++;
        check(total>3&&total<=10,"detour limit");
        s.clear();
        for(int i=0;i<=80;i++)check(!s.turn(i,.09*i,2),"moving man asked to turn");
        s.clear();
        check(!s.turn(103,1,2)&&!s.turn(129,1,2)&&s.turn(130,1,2),"stuck threshold");
    }
    /** Fixed tree columns from the real test grove, seed 143748. The Forge
     * scene separately checks the live blocks and mob navigation. */
    private static boolean tree(int x,int z){
        return x==-3458&&z==210||x==-3453&&z==205||x==-3446&&z==193||x==-3442&&z==229||
                x==-3470&&z==192||x==-3438&&z==189;
    }
    private static void form(int startX,int startZ,int yaw,int order){
        double a=Math.toRadians(yaw),cos=Math.cos(a),sin=Math.sin(a);
        var posts=new Posts((x,z)->tree(x,z)?Muster.CLOSED:119);
        var seats=new Posts.Seat[18];
        var before=new HashSet<Post>();var after=new HashSet<Post>();
        for(int i=0;i<18;i++){
            double lane=(i%9-4)*1.99;
            double x=lane*(order==4?1.21:order==2?.52:.82);
            double z=(i>=12?-5:order==2?3:0)-i/9*1.32-(order==1?3:0);
            int bx=(int)Math.floor(startX+.5+cos*x-sin*z);
            int bz=(int)Math.floor(startZ+.5+sin*x+cos*z);
            if(!before.add(new Post(bx,119,bz)))overlap++;
            if(tree(bx,bz))tree++;
            seats[i]=posts.new Seat();
            var safe=seats[i].take(bx,119,bz,lane<0?-1:1,3);
            check(safe!=null&&after.add(safe)&&!tree(safe.x(),safe.z()),"trunk or multiple ranks on a cell");
            check(Math.abs(safe.x()-bx)+Math.abs(safe.z()-bz)<=2,"changed rank");
            check(safe==seats[i].take(bx,119,bz,1,3),"did not cache");
            files++;
        }
        check(posts.peak<=TILES&&posts.reused==18,"over budget");
        detoured+=posts.rerouted;sampled+=posts.probes;
    }
    private static void budget(){
        var bad=new Posts((x,z)->x<10?Muster.CLOSED:23);
        var a=bad.new Seat();
        check(a.take(0,23,0,1,3)==null,"standing in water");
        check(a.take(15,10,0,1,3)==null,"cliff reached");
        for(int i=0;i<90;i++)bad.new Seat().take(0,13,0,1,1);
        check(bad.peak==TILES&&bad.probes==TILES&&bad.delayed>0,"no terrain budget");
        bad.tick(1);
        var first=a.take(10,23,0,1,3);a.drop();
        var second=bad.new Seat().take(10,23,0,1,3);
        check(first!=null&&first.equals(second),"released slot not freed");
        var massive=new Posts((x,z)->10);
        var count=new Posts.Seat[160];
        for(int j=0;j<count.length;j++)count[j]=massive.new Seat();
        for(int t=1;t<=40;t++){
            massive.tick(t);
            for(int i=0;i<160;i++)count[i].take(i,10,1,1,2);
            check(massive.peak<=TILES,"burst in mass deployment");
        }
        for(var rank:count)check(rank.current()!=null,"never revisited a deferred order");
    }
    public static void main(String[] args){
        choices();stuck();budget();
        for(int start:new int[]{-3451,7025})for(int x=-8;x<=8;x++)for(int z=-5;z<=12;z++){
            int bx=start+x,bz=(start<0?201:5236)+z;
            if(tree(bx,bz))continue;
            for(int yaw=0;yaw<360;yaw+=45)for(int order=1;order<=4;order++)form(bx,bz,yaw,order);
        }
        check(tree>600&&overlap>2000&&detoured>=tree,"insufficient collisions");
        System.out.println("SKIRMISH_LINE_OK checks="+checks+" seats="+files+" trunk="+tree+" overlap="+overlap+
                " shifted="+detoured+" samples="+sampled+" caps="+TILES+"/"+SIGHT);
    }
}
