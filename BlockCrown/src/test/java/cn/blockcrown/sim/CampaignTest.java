package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.List;

/** No Minecraft process or test framework required. Add Gson to classpath for save round trips. */
public final class CampaignTest {
    private static int checks;
    private static void expect(boolean ok,String reason) {
        checks++;
        if (!ok) throw new AssertionError(reason);
    }
    private static void run(Campaign c) {
        for(int i=0;i<20000 && !c.paused;i++) c.tick();
        expect(c.paused,"action must terminate");
    }
    private static void maps() {
        for(long seed:new long[]{0,1,-1,100,2468,Long.MIN_VALUE,Long.MAX_VALUE}) {
            Campaign c=Campaign.create(seed);
            for(Campaign.Site town:c.sites) {
                if(town==c.sites.get(0)) continue;
                List<Integer> path=Terrain.route(seed,(int)c.x,(int)c.y,town.x,town.y);
                expect(!path.isEmpty(),"isolated settlement "+town.name);
                int x=(int)c.x,y=(int)c.y;
                for(int i:path) {
                    int xx=i%Terrain.W, yy=i/Terrain.W;
                    expect(Terrain.at(seed,xx,yy)!=Terrain.WATER,"crossed water");
                    expect(Terrain.at(seed,x,yy)!=Terrain.WATER && Terrain.at(seed,xx,y)!=Terrain.WATER,"cut corner");
                    expect(Math.abs(xx-x)<=1 && Math.abs(yy-y)<=1,"nonadjacent step");
                    x=xx;y=yy;
                }
                expect(x==town.x && y==town.y,"route endpoint");
            }
        }
    }
    private static void clock() {
        Campaign c=Campaign.create(101);
        for(int i=0;i<100;i++) c.tick();
        expect(c.hour()==6 && c.minute()==0 && c.day()==1,"paused start");
        c.command("wait",18,0);
        run(c);
        expect(c.gold==197 && c.cargo[0]==8 && c.day()==2 && c.hour()==0,"single rollover");
        c.command("work",0,0);
        run(c);
        expect(c.hour()==6 && c.gold==212 && c.cargo[0]==10,"labor yield");
        c.command("work",0,0);
        expect(c.paused,"double work blocked");
        c.command("wait",5,0);
        c.command("pause",0,0);
        int t=c.time;
        for(int i=0;i<50;i++) c.tick();
        expect(c.time==t,"mid-route pause");
        c.command("stop",0,0);
        c.command("move",-1,0);
        expect(c.paused && c.here==0,"illegal route");
        c.command("move",Integer.MAX_VALUE,Integer.MIN_VALUE);
        c.command("speed",Integer.MAX_VALUE,0);
        c.command("visit",Integer.MAX_VALUE,0);
        c.command("chase",-3,0);
        expect(c.paused && c.speed==1,"invalid values");
    }
    private static void market() {
        Campaign c=Campaign.create(-55);
        Campaign.Site s=c.sites.get(0);
        int coins=c.gold+s.cash, wool=s.stock[3]+c.cargo[3];
        c.command("buy",3,15);
        expect(c.cargo[3]==15 && c.gold+s.cash==coins && s.stock[3]+15==wool,"market buy");
        c.command("sell",3,16);
        expect(c.cargo[3]==0 && s.stock[3]==wool && c.gold+s.cash==coins && c.gold<=200,"sale");
        int goldBefore=c.gold;
        c.command("buy",99,1);c.command("sell",3,Integer.MAX_VALUE);
        c.command("hire",-4,0);
        expect(c.gold==goldBefore,"invalid market input");
        c.command("hire",4,0);
        expect(c.count()==7 && c.gold==goldBefore-4*Campaign.HIRE && s.recruits==2,"hire");
        c.command("upgrade",1,1);
        expect(c.troops[1]==0,"xp required");
        c.xp=16;
        c.command("upgrade",1,4);
        expect(c.count()==7 && c.troops[1]==2 && c.troops[0]==5 && c.xp==0,"promotion bounds");
        c.command("buy",0,100);
        expect(c.load()<=c.capacity() && c.gold>=0,"cash and capacity");
        s.cash=0;
        int bread=c.cargo[0];
        c.command("sell",0,20);
        expect(c.cargo[0]==bread,"cannot sell to insolvent market");
    }
    private static void courier() {
        Campaign c=Campaign.create(99);
        c.parties.clear();
        c.command("quest",0,0);
        int to=c.questTo, pay=c.questReward;
        c.command("quest",0,0);
        expect(to>=0 && c.questTo==to,"one quest only");
        c.command("visit",to,0);
        run(c);
        expect(c.questTo<0 && c.here==to && c.renown==3,"delivered");
        expect(c.gold==200+pay-3*(c.day()-1),"courier paid once");
        int cash=c.gold;
        c.command("visit",to,0);
        expect(c.gold==cash,"no repeat reward");
        c.command("quest",0,0);
        if(c.questTo<0) { c.command("wait",24,0);run(c);c.command("quest",0,0); }
        expect(c.questTo>=0,"new quest");
        int term=c.questDays();expect(term>=3&&term<=5,"delivery allowance");
        for(int i=0;i<term;i++) { c.command("wait",24,0);run(c); }
        expect(c.questTo<0 && c.renown==3,"expired");
    }
    private static Campaign encounter() {
        Campaign c=Campaign.create(603);
        c.parties.removeIf(p -> p.kind!=1);
        Campaign.Party enemy=c.parties.get(0);
        enemy.x=c.x+1;enemy.y=c.y;enemy.path.clear();
        c.command("chase",0,0);
        run(c);
        expect(c.encounter==0 && c.paused,"found bandits");
        return c;
    }
    private static void fights() {
        Campaign c=encounter();
        c.command("visit",1,0);
        expect(c.encounter==0 && c.paused,"cannot evade by moving");
        c.finishBattle(true,new int[]{2,-3,9,10});
        expect(c.count()==1 && c.gold>200 && c.victories==1 && c.parties.get(0).count==0,"survivors");
        int purse=c.gold;
        c.finishBattle(true,new int[]{2});
        expect(c.gold==purse && c.count()==1 && c.battles==1,"no double settlement");
        c=encounter();
        c.finishBattle(false,new int[]{3});
        expect(c.here>=0 && c.gold==140 && c.cargo[0]==5 && c.count()==0,"defeat recovery");
        c.command("work",0,0); run(c);
        expect(c.gold==155,"rebuild");
        c=encounter(); c.command("flee",0,0);
        expect(c.paused && c.encounter<0 && c.battles==0 && c.safeUntil>c.time,"flee");
        c=encounter(); c.command("auto",0,0);
        expect(c.paused && c.encounter<0 && c.battles==1,"auto");
    }
    private static void noRepeatLoot() {
        Campaign c=encounter();
        c.finishBattle(true,new int[4]);
        Campaign.Party defeated=c.parties.get(0);
        int cash=c.gold, xp=c.xp, rank=c.renown, food=c.cargo[0];
        expect(defeated.inactiveUntil-c.time>=480,"two-day raider cooldown");
        for(int i=0;i<1000;i++) {
            c.command("chase",0,0);
            c.command("auto",0,0);
            c.finishBattle(true,new int[4]);
            c.tick();
        }
        expect(c.gold==cash && c.xp==xp && c.renown==rank && c.cargo[0]==food
                && c.victories==1 && c.encounter<0 && defeated.count==0,"replayed kill generated loot");
        c.command("wait",24,0);
        run(c);
        expect(defeated.count==0,"raider returned early");
    }
    private static void transport() {
        Campaign c=Campaign.create(101);
        c.parties.removeIf(p -> p.kind!=0);
        int[] sums=new int[6];
        for(Campaign.Site s:c.sites) for(int j=0;j<sums.length;j++) sums[j]+=s.stock[j];
        int cash=0;
        for(Campaign.Site s:c.sites) cash+=s.cash;
        for(Campaign.Party p:c.parties) {
            cash+=p.purse;
            if(p.good>=0) sums[p.good]+=p.freight;
        }
        expect(c.parties.stream().anyMatch(p->p.freight>0),"merchants carry cargo");
        int initial=c.parties.get(0).origin;
        boolean changed=false;
        for(int i=0;i<600;i++) {
            WorldAI.step(c);
            changed|=c.parties.get(0).origin!=initial;
        }
        expect(changed,"caravan entered another settlement");
        for(Campaign.Site s:c.sites) {
            cash-=s.cash;
            for(int j=0;j<sums.length;j++) sums[j]-=s.stock[j];
        }
        for(Campaign.Party p:c.parties) {
            cash-=p.purse;
            if(p.good>=0) sums[p.good]-=p.freight;
        }
        expect(cash==0 && Arrays.equals(sums,new int[6]),"transport conservation");
    }
    private static void longRun() throws ReflectiveOperationException {
        Campaign a=Campaign.create(81745),b=Campaign.create(81745);
        // Stop on day boundaries so the low-food warning never truncates a wait.
        a.time=b.time=0;
        b.command("speed",4,0);
        Class<?> json=null;
        try { json=Class.forName("com.google.gson.Gson"); }
        catch(ClassNotFoundException missing) { System.out.println("No Gson on classpath; save test skipped"); }
        Object gson=json==null?null:json.getConstructor().newInstance();
        int maxBytes=0;
        for(int k=0;k<60;k++)b.chronicle.add(b,Chronicle.VICTORY,"会战"+k,"马队穿过谷地，战旗在北坡集合。");
        for(int d=0;d<30;d++) {
            a.command("wait",24,0); b.command("wait",24,0);
            run(a);run(b);
            for(int i=0;i<a.sites.size();i++) {
                Campaign.Site s=a.sites.get(i), t=b.sites.get(i);
                expect(s.cash>=0 && s.cash==t.cash && Arrays.equals(s.stock,t.stock),"market state diverged");
                for(int j=0;j<s.stock.length;j++) expect(s.stock[j]>=0 && s.space(j)>=0,"inventory bounds");
            }
            for(int i=0;i<a.parties.size();i++) {
                Campaign.Party p=a.parties.get(i), q=b.parties.get(i);
                expect(p.x==q.x && p.y==q.y && p.count==q.count && p.freight==q.freight,"NPC state diverged");
                expect(Terrain.at(a.seed,Campaign.round(p.x),Campaign.round(p.y))!=Terrain.WATER,"NPC in water");
                expect(p.purse>=0 && p.freight>=0,"NPC cash or freight negative");
            }
            expect(a.time==b.time && a.gold==b.gold && a.time==(d+1)*240,"clock mismatch");
            if(gson!=null) {
                String save=(String)json.getMethod("toJson",Object.class).invoke(gson,b);
                maxBytes=Math.max(maxBytes,save.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
                b=(Campaign)json.getMethod("fromJson",String.class,Class.class).invoke(gson,save,Campaign.class);
                expect(b.chronicle.pages.size()==Chronicle.LIMIT&&b.chronicle.pages.get(0).title.equals("会战59")&&
                    b.chronicle.pages.get(Chronicle.LIMIT-1).title.equals("青禾村的清晨"),"history save corrupted");
            }
        }
        expect(a.log.size()<=16,"bounded log");
        if(gson!=null) System.out.println("30 Gson round trips; largest snapshot "+maxBytes+" bytes");
    }
    public static void main(String[] args) throws ReflectiveOperationException {
        maps(); clock(); market(); courier(); fights(); noRepeatLoot(); transport(); longRun();
        System.out.println("Campaign checks passed: "+checks);
    }
}
