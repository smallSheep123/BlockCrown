package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.TrainingRoll.*;

/** Exercise legacy orders and selection by roster position using the real campaign dispatcher. */
public final class TrainingChecks {
    private static int checks,loads;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static Campaign group(int extra){
        var c=Campaign.create(143748L);
        c.gold=800;c.xp=520;c.morale=73;
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.roster.recruit(c,0,extra,c.here,"招募");
        check(c.count()==3+extra&&roll(c).size()==c.count()&&c.roster.valid(c),"fixture");
        return c;
    }
    private static void send(Campaign c,Offer q){c.command("training",q.slots(),q.ticket());}
    private static void noChange(Campaign c,Offer q){
        int pay=c.wages(),cash=c.gold,xp=c.xp,trained=c.trained,spirit=c.morale;
        int[] start=c.troops.clone();
        send(c,q);
        check(c.gold==cash&&pay==c.wages()&&xp==c.xp&&trained==c.trained&&c.morale==spirit&&
            java.util.Arrays.equals(c.troops,start),"stale order "+q);
    }
    private static void chosen(){
        for(int arm=1;arm<=3;arm++){
            var c=group(37);
            c.company.contracts=15;c.company.issued=1|1<<arm;
            var chosen=List.of(40,1,31,4,13);
            c.command("soldier",1,Barracks.ticket(c,c.roster.get(c,1),Barracks.PLAIN));
            var q=offer(c,arm,chosen);
            check(q.available()&&q.qty()==5&&q.uniforms()==1&&q.silver()==c.trainingPrice(arm)*5&&
                q.xp()==Campaign.XP[arm]*5&&q.wishes()==(arm==3?1:0)&&q.spirit()==0,"quote");
            int load=c.capacity();send(c,q);noChange(c,q);
            check(c.troops[arm]==5&&c.troops[0]==35&&c.xp==520-q.xp()&&c.gold==800-q.silver()&&
                c.capacity()==load+q.load()&&c.wages()==q.wages()&&c.trained==5&&c.morale==73,"charge");
            for(var m:c.roster.people(c)){
                check(m.role==(chosen.contains(m.id)?arm:0)&&m.fitting()==0&&m.issued(c),"substitution "+m.id);
                if(m.member>=0)check(m.role==c.roll.cohort.role[m.member],"missing cohort");
            }
            check(c.roster.valid(c)&&roll(c).size()==35,"ledger");
        }
    }
    private static void tamper(){
        var c=group(8);
        for(var ids:List.of(List.<Integer>of(),List.of(4,4),List.of(4,1,5,2,6,3),List.of(Integer.MAX_VALUE),List.of(-3))){
            var q=offer(c,1,ids);check(!q.available(),"invalid roster");noChange(c,q);
        }
        check(!offer(c,0,List.of(2)).available()&&!offer(c,4,List.of(1)).available(),"invalid arm");
        var q=offer(c,2,List.of(4,8,1,3,6));
        for(int bits:new int[]{1,128,256,65536,Integer.MAX_VALUE,Integer.MIN_VALUE}){
            c.command("training",q.slots()^bits,q.ticket());c.command("training",q.slots(),q.ticket()^bits);
            check(c.trained==0&&c.gold==800&&c.xp==520&&c.troops[0]==11,"tampered slot");
        }
        c.gold--;noChange(c,q);c.gold++;
        c.xp--;noChange(c,q);c.xp++;
        c.morale++;noChange(c,q);c.morale--;
        c.company.contracts=1;noChange(c,q);c.company.contracts=0;
        c.sites.get(c.here).lord=Dominion.HOLDER;c.sites.get(c.here).watch[0]=0;
        c.roster.post(c,8,1);c.roster.post(c,8,-1);noChange(c,q);
        c.command("promote",4,1);noChange(c,q);
        check(c.trained==1&&c.troops[1]==1&&c.troops[2]==0,"stale selection");
    }
    private static void gates(){
        var c=group(1);
        var officer=c.roster.get(c,4);
        c.battles=3;officer.fights=officer.together=3;officer.lastBattle=c.day();
        var q=offer(c,3,List.of(4));
        c.command("lineup",4,c.lineup.ticket(Lineup.FOOT,Lineup.WALL));
        check(c.lineup.leader(Lineup.FOOT)==4,"captain");
        noChange(c,q);
        c.command("promote",4,3);check(officer.role==0,"quick order displaced captain");
        c.command("upgrade",2,5);
        check(c.troops[0]==1&&c.troops[2]==3&&officer.role==0&&c.morale==73&&c.trained==3&&
            c.gold==800-3*c.trainingPrice(2),"bulk order displaced or charged captain");
        check(!offer(c,2,List.of(4)).available()&&offer(c,1,List.of(4)).available(),"captain eligibility");
        c.command("upgrade",2,1);check(officer.role==0&&c.trained==3,"paid for empty order");
        var foot=offer(c,1,List.of(4));
        c.domain.siege=c.here;
        c.command("promote",4,1);c.command("upgrade",1,1);noChange(c,foot);
        check(c.trained==3&&officer.role==0,"siege bypass");
        c.domain.siege=-1;send(c,foot);
        check(c.troops[1]==1&&c.trained==4&&officer.role==1&&c.lineup.leading(c,Lineup.FOOT)==officer,"foot command lost");
    }
    private static void single(){
        var c=group(0);
        c.morale=99;
        var q=offer(c,3,List.of(1));check(q.spirit()==1&&q.available(),"morale ceiling");send(c,q);
        check(c.roll.cohort.role[0]==3&&c.morale==100&&c.wages()==q.wages(),"single wish");
        c.morale=52;c.command("upgrade",1,1);
        check(c.roll.cohort.role[1]==1&&c.morale==52,"legacy batch");
        c.command("promote",3,2);check(c.morale==55&&c.trained==3,"named legacy wish");
        c=group(4);var two=List.of(5,7);q=offer(c,1,two);
        c.xp=q.xp()-1;check(!offer(c,1,two).available(),"poor xp");noChange(c,q);
        c.xp=q.xp();c.gold=q.silver()-1;check(!offer(c,1,two).available(),"poor silver");noChange(c,q);
        c.gold=q.silver();send(c,offer(c,1,two));
        check(c.trained==2&&c.xp==0&&c.gold==0&&c.troops[1]==2,"exact budget");
    }
    private static void saves()throws Exception{
        Object gson;
        try{gson=Class.forName("com.google.gson.Gson").getConstructor().newInstance();}
        catch(ClassNotFoundException e){return;}
        var writer=gson.getClass().getMethod("toJson",Object.class);
        var reader=gson.getClass().getMethod("fromJson",String.class,Class.class);
        Campaign c=group(6);var q=offer(c,2,List.of(7,9,5,2,4));
        for(int i=0;i<2;i++){
            c=(Campaign)reader.invoke(gson,writer.invoke(gson,c),Campaign.class);loads++;
            send(c,q);check(c.trained==5&&c.wages()==q.wages()&&c.roster.valid(c)&&c.gold==800-q.silver(),"reloaded quote");
        }
    }
    public static void main(String[] args)throws Exception{
        chosen();tamper();gates();single();saves();
        System.out.println("TRAINING_OK checks="+checks+" loads="+loads);
    }
}
