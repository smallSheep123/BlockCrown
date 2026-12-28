package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Raid.*;

/** The map, route, encounter and ledger are real. No extra armies are
 * created and no scene-only gear is present in a saved campaign. */
public final class RaidChecks {
    private static int checks;
    private static final long SEED=143748L;
    private static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);checks++;}
    private static Campaign reload(Campaign c){
        try{
            var type=Class.forName("com.google.gson.Gson");
            Object gson=type.getConstructor().newInstance();
            String text=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
            ok(!text.contains("\"raidLost\""),"unsettled cargo in save");
            return (Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,text,Campaign.class);
        }catch(ClassNotFoundException missing){return c;}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Campaign cart(){
        Campaign c=Campaign.create(SEED);
        int found=4;
        Party p=c.parties.get(found),wagon=c.parties.get(0);
        c.time=174;c.safeUntil=195;
        c.setFoot(7040-102,5248,false);
        wagon.count=3;wagon.purse=34;wagon.good=0;wagon.freight=5;
        p.count=7;p.purse=0;p.path.clear();p.destination=-1;
        wagon.path.clear();wagon.destination=-1;
        p.x=wagon.x=Terrain.gridX(7040);p.y=wagon.y=Terrain.gridY(5248);
        c.command("wait",1,0);
        for(int t=0;t<35&&p.denUntil==0;t++)c.tick();
        ok(p.purse==34&&wagon.purse==0&&wagon.count==0&&wagon.freight==0,"real caravan transfer");
        ok(p.count>0&&p.purse>0&&p.kind==1&&!p.expedition,"stolen silver follows party");
        ok(hours(c,p)==Raid.STAY&&!Strategy.plan(c,p).isEmpty(),"invisible stop");
        ok(fits(Terrain.atlas(c.seed),Terrain.blockX(p.x),Terrain.blockZ(p.y)),"bad camp");
        int cash=p.purse,den=p.denUntil;
        ok(!camp(c,p,c.parties.get(1),40)&&cash==p.purse&&den==p.denUntil,"timer extended");
        double x=p.x,y=p.y;int n=p.count;
        c.time++;WorldAI.step(c);
        ok(p.x==x&&p.y==y&&n==p.count,"gliding camp");
        c.command("chase",found,0);
        for(int i=0;i<140&&!c.paused;i++)c.tick();
        ok(c.encounter==found&&!c.raidWatch&&Raid.mode(c)==STORM,"real right-click tracking "+c.message);
        return c;
    }
    private static void route(){
        Campaign c=cart();
        var p=c.parties.get(c.encounter);
        int timer=p.denUntil;
        var plan=layout(c);
        ok(plan!=null&&plan.bx(0,REACH)==Terrain.blockX(p.x)&&plan.bz(0,REACH)==Terrain.blockZ(p.y),"wrong 2D camp");
        int people=c.parties.size();
        c.command("flee",0,0);
        ok(p.denUntil==timer&&people==c.parties.size()&&c.encounter<0,"retreat consumed camp");
        c=cart();p=c.parties.get(c.encounter);
        c.time=19*PER_HOUR;
        ok(mode(c)==STEAL&&hint(c).contains("R ")&&!title(c).isEmpty(),"night objective");
        c=reload(c);p=c.parties.get(c.encounter);
        ok(mode(c)==STEAL&&hours(c,p)>0&&p.denUntil==timer,"lost night request");
        int loot=8+p.count*4+p.purse,before=c.gold;
        c.finishBattle(true,new int[4]);
        ok(c.gold==before+loot&&c.battles==1&&p.denUntil==0,"wrong purse");
        ok(p.inactiveUntil>=c.time+5*PER_DAY&&p.inactiveUntil<=c.time+7*PER_DAY,"not scattered");
        c.finishBattle(true,new int[4]);
        ok(c.gold==before+loot&&c.battles==1&&mode(c)==FIELD,"paid twice");
        c=Campaign.create(SEED);
        Party band=c.parties.get(4),wagon=c.parties.get(0);
        band.x=257.34;band.y=131.34;wagon.freight=0;
        ok(!camp(c,band,wagon,0),"empty cargo");
        var city=c.sites.get(1);band.x=city.x;band.y=city.y;
        ok(!camp(c,band,wagon,40),"camp on a rooftop");
        WorldAI.defeat(c,band);
        ok(band.inactiveUntil<=c.time+4*PER_DAY,"ordinary battle penalty");
    }
    private static void evenings(){
        for(long seed:new long[]{143748L,143749L,1L,42L}){
            var c=Campaign.create(seed);
            c.time=18*PER_HOUR;c.safeUntil=1000;
            int n=0;
            var map=Terrain.atlas(seed);
            for(int i=0;i<c.parties.size()&&n<4;i++){
                Party p=c.parties.get(i);if(p.kind!=1)continue;
                boolean found=false;
                for(int x=18+n*75;x<Terrain.W-3;x++){
                    int z=116+n*5;
                    if(!map.connected(x,z)||!fits(map,Terrain.blockX(x),Terrain.blockZ(z)))continue;
                    p.x=x;p.y=z;p.intent=Strategy.PATROL;
                    p.path=c.route(x,z,c.sites.get(1).x,c.sites.get(1).y);
                    if(p.path.isEmpty())continue;
                    n++;found=true;break;
                }
                ok(found,"no safe site for "+seed);
            }
            int[][] paths=new int[c.parties.size()][];
            for(int i=0;i<paths.length;i++)paths[i]=c.parties.get(i).path.stream().mapToInt(Integer::intValue).toArray();
            dusk(c);
            int rest=0;
            for(int i=0;i<paths.length;i++){
                Party p=c.parties.get(i);
                if(hours(c,p)==0)continue;
                rest++;
                ok(hours(c,p)==12&&p.path.size()==paths[i].length&&p.path.get(0)==paths[i][0],"route lost");
                ok(p.intent==Strategy.PATROL&&!night(c),"hunters cannot pitch");
                c.time=24*PER_HOUR+5*PER_HOUR+9;
                ok(hours(c,p)==1&&night(c),"dawn boundary");
                c.time++;
                ok(hours(c,p)==0&&!night(c)&&status(c,p).isEmpty(),"dawn departure");
                c.time=18*PER_HOUR;
            }
            ok(rest==2,"dusk count "+rest);
            c.time=30*PER_HOUR;WorldAI.step(c);
            for(Party b:c.parties)ok(b.denUntil==0||b.denUntil>c.time,"stale fire");
        }
    }
    private static Campaign defend(){
        Campaign c=Campaign.create(SEED);var p=c.parties.get(4);
        c.time=203;c.safeUntil=0;c.cargo[0]=8;
        c.setFoot(7040,5248,false);
        p.x=c.x+.81;p.y=c.y;p.count=6;p.path.clear();p.destination=-1;
        ok(!watching(c,p),"ordinary road encounter");
        c.command("wait",6,0);
        ok(watching(c,p)&&!watching(c,c.parties.get(0)),"guard criteria");
        c.tracking=4;ok(!watching(c,p),"chasing");c.tracking=-1;
        p.denUntil=221;ok(!watching(c,p),"cannot defend against a fixed camp");p.denUntil=0;
        for(int i=0;i<40&&!c.paused;i++)c.tick();
        ok(c.encounter==4,"wrong attacker");
        ok(c.raidWatch&&c.waitUntil<0&&mode(c)==GUARD&&layout(c)!=null,"wait lost before intercept");
        return c;
    }
    private static void guard(){
        Campaign c=reload(defend());
        ok(mode(c)==GUARD,"saved defence");
        c.raidLost=true;int bread=c.cargo[0];
        c.finishBattle(true,new int[4]);
        ok(c.cargo[0]==bread-1+3,"charge once after saving the cart");
        c=defend();c.raidLost=true;c.finishBattle(false,new int[4]);
        ok(c.cargo[0]==4,"defeat was double charged");
        c=defend();c.cargo[0]=0;c.raidLost=true;c.finishBattle(true,new int[4]);
        ok(c.cargo[0]==3,"did not burn the new food");
        c=defend();c.command("flee",0,0);
        c.intercept(4);
        ok(!c.raidWatch&&mode(c)==FIELD,"stale watch");
    }
    private static void detection(){
        ok(spot(300,false,false,true,false,1)<300,"saw through cover");
        ok(spot(0,false,true,false,false,9)==800,"sprint");
        int slow=0,fast=0;
        for(int t=0;t<40;t++){
            slow=spot(slow,true,false,true,true,68);
            fast=spot(fast,false,false,true,true,68);
            ok(slow<fast,"crouch");
        }
        ok(slow<800&&fast==800,"suspicion thresholds");
        for(int i=0;i<32;i++){
            ok(sentries(i)<=i&&sentries(i)<=2,"invented guard");
            ok(delay(STEAL,true,i)>delay(STEAL,false,i)&&delay(STORM,true,i)==0,"cut does not suppress defence");
        }
    }
    private static void coats(){
        int seen=0;
        for(int id=-41;id<=41;id++)for(int rank=0;rank<7;rank++){
            int mask=0;
            for(int k=0;k<4;k++){
                int f=outlawFace(SEED+id,177*id,4*rank+k);
                ok(f>=0&&f<8,"invalid face");
                seen|=1<<f;
                if(k<3)mask|=1<<(f%3);
            }
            ok(mask==7,"missing coat");
        }
        ok(seen==255,"lost old identity slots");
    }
    public static void main(String[] args){
        route();evenings();guard();detection();coats();
        System.out.println("RAID_OK checks="+checks+" modes=day/night/watch");
    }
}
