package cn.blockcrown.sim;

import cn.blockcrown.sim.Roster.Man;
import java.lang.reflect.Method;
import java.util.HashSet;
import static cn.blockcrown.sim.Payroll.*;
import static cn.blockcrown.sim.Campaign.*;

/** The ordinary payroll never creates recruits, rewards, items or a second
 * copy of an identity. Exercise production commands across dated saves. */
public final class PayrollChecks {
    private static int checks,loads;
    private static Method writer,reader;
    private static Object gson;
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static Campaign town(){
        var c=Campaign.create(143748L);
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        check(c.company.town(c)&&c.here==1&&c.count()==3,"town fixture");
        return c;
    }
    private static Campaign group(int role,int qty){
        var c=town();c.gold=600;c.cargo[0]=20;c.xp=80;
        c.roster.recruit(c,role,qty,1,"招募");return c;
    }
    private static Man man(Campaign c,int id){return c.roster.get(c,id);}
    private static Man trained(Campaign c,int id){
        var m=man(c,id);m.fights=11;m.together=10;m.kills=18;m.wounds=2;m.lastBattle=c.day();
        if(m.role>0)m.learn(c,2);
        return m;
    }
    private static void sound(Campaign c){
        check(c.roster.valid(c),"invalid roster");
        var ids=new HashSet<Integer>();int[] n=new int[4],hurt=new int[4];
        for(Man m:c.roster.people(c)){
            check(ids.add(m.id),"duplicate id");
            if(m.status==Roster.READY)n[m.role]++;
            if(m.status==Roster.WOUNDED&&m.member<0)hurt[m.role]++;
        }
        for(Man m:c.roster.history(c))check(ids.add(m.id),"archived twice");
        check(java.util.Arrays.equals(n,c.troops)&&java.util.Arrays.equals(hurt,c.company.wounded),"seat drift");
        check(waiting(c)<=PLACES,"too many billets");
    }
    private static Campaign reload(Campaign c)throws Exception{
        sound(c);if(gson==null)return c;
        String raw=(String)writer.invoke(gson,c);
        var r=(Campaign)reader.invoke(gson,raw,Campaign.class);loads++;
        check(raw.equals(writer.invoke(gson,r)),"save instability");
        sound(r);return r;
    }
    private static void act(Campaign c,int id,Offer q){
        check(q.available(),q.blocked());
        int oldCount=c.count(),oldRenown=c.renown,xp=c.xp,honour=c.honour.total(c),morale=c.morale;
        int local=c.sites.get(c.here).recruits,trained=c.trained,oldLog=c.log.size();
        long seed=c.random;
        c.command("payroll",id,q.ticket());
        check(c.count()==oldCount+(q.recall()?1:-1)&&c.company.occupied(c)==q.occupied(),"wrong transfer "+c.message);
        check(current(c).equals(q.after())&&c.capacity()==q.capacity()&&c.company.escort(c)==q.escort(),"wrong invoice");
        check(oldRenown==c.renown&&xp==c.xp&&honour==c.honour.total(c)&&morale==c.morale&&
            c.trained==trained&&seed==c.random&&local==c.sites.get(c.here).recruits,"minted reward");
        check(c.log.size()>=oldLog&&c.log.get(0).contains(man(c,id).name),"missing receipt");
        stale(c,id,q.ticket());sound(c);
    }
    private static void stale(Campaign c,int id,int packet){
        int n=c.count(),log=c.log.size();var old=current(c);
        c.command("payroll",id,packet);
        check(c.count()==n&&log==c.log.size()&&current(c).equals(old),"replayed ticket");
    }
    private static void forecast(){
        var c=town();check(c.gold==200&&c.cargo[0]==10,"opening funds");
        var offer=hires(c,17);
        check(offer.wages()==20&&offer.daily()==7&&offer.days()==1&&offer.silver()==30,"opening projection");
        c.sites.get(1).recruits=20;c.command("hire",17,0);
        check(current(c).equals(offer),"wage or ration mismatch after hiring");sound(c);
        var m=man(c,4);var q=quote(c,m);
        check(!q.kept()&&q.price()==0&&q.loaves()==0&&q.end()==0,"untrained billet");
        act(c,4,q);c.time+=PER_DAY;
        check(m.status==Roster.LEFT&&m.left==1&&!m.waiting(c)&&!quote(c,m).available(),"new hire called back");
        check(new Supply(0,7,0,2).days()==3,"zero wages");
    }
    private static void equipment()throws Exception{
        for(int arm=0;arm<4;arm++)for(int mask=0;mask<8;mask++){
            var c=group(arm,1);
            c.company.contracts=15;c.company.issued=(mask&1)>0?15:0;
            var m=trained(c,4);
            if((mask&2)>0)m.fit((mask&4)>0?Barracks.PLAIN:Barracks.ISSUE);
            int face=m.visage(c),fit=m.fitting(),skill=m.study(),side=c.gear.color;
            boolean kit=m.issued(c);int rate=TroopKit.pay(arm,kit);
            var q=quote(c,m);
            check(q.kept()&&q.billet()==rate&&q.site()==1&&q.end()==DAYS+1,"veteran terms");
            check(q.capacity()==c.capacity()-(arm==3?10:4),"capacity quote");
            int oldGold=c.gold,oldBread=c.cargo[0];
            act(c,m.id,q);
            check(m.waiting(c)&&m.uniformIssued()==kit&&m.uniformSide()==side&&m.fitting()==0&&
                m.study()==skill&&m.restSite()==1&&!quote(c,m).available(),"withdrawal snapshot");
            c.company.issued=(mask&4)>0?15:0;
            c.time+=PER_DAY*(1+mask);c.gear.color=2;
            if(mask==2||mask==7)c=reload(c);
            m=man(c,4);
            var cost=quote(c,m);
            int price=HIRE+(1+mask)*rate,bread=(3+mask)/3;
            check(cost.recall()&&cost.price()==price&&cost.loaves()==bread,"settlement cost");
            act(c,m.id,cost);
            check(c.gold==oldGold-price&&c.cargo[0]==oldBread-bread,"double charged");
            check(m.status==Roster.READY&&m.id==4&&m.visage(c)==face&&m.issued(c)==kit&&m.study()==skill&&
                m.fights==11&&m.together==10&&m.kills==18&&m.wounds==2&&m.returns==1&&m.lastRecovery==0&&
                m.joined==1&&m.origin==1&&m.rejoined()==c.day()&&!m.hasUniform(),"identity or actual kit lost");
            int expect=fit!=0||c.company.uses(arm)==kit?fit:kit?Barracks.ISSUE:Barracks.PLAIN;
            check(m.fitting()==expect,"individual kit lost");
            q=quote(c,m);check(!q.kept(),"repeated furlough");
            act(c,m.id,q);c.time+=PER_DAY;
            check(!m.waiting(c)&&!quote(c,m).available(),"second callback");
        }
    }
    private static void terms()throws Exception{
        var c=group(1,3);var m=trained(c,4);var q=quote(c,m);
        check(q.available(),"opening authorization");
        for(int i=1;i<=3;i++)check(!quote(c,man(c,i)).available(),"story cohort discharged");
        for(int id:new int[]{-1,0,1,5,Integer.MAX_VALUE})stale(c,id,q.ticket());
        for(int n:new int[]{1,32,4096,Integer.MIN_VALUE})stale(c,m.id,q.ticket()^n);
        c.gold--;stale(c,4,q.ticket());c.gold++;
        c.cargo[0]++;stale(c,4,q.ticket());c.cargo[0]--;
        c.cargo[1]=1;stale(c,4,q.ticket());c.cargo[1]=0;
        c.here=-1;stale(c,4,q.ticket());c.here=0;stale(c,4,q.ticket());c.here=1;
        c.domain.siege=2;stale(c,4,q.ticket());c.domain.siege=-1;
        c.encounter=0;stale(c,4,q.ticket());c.encounter=-1;
        c.command("lineup",4,c.lineup.ticket(Lineup.FOOT,Lineup.WALL));
        check(!quote(c,m).available(),"leader released");stale(c,4,q.ticket());
        c.roster.wound(c,1,0);c.company.wounded[1]++;c.troops[1]--;
        var standIn=trained(c,5);
        check(!quote(c,standIn).available()&&!quote(c,m).available(),"acting or wounded leader released");
        c.command("lineup",0,c.lineup.ticket(Lineup.FOOT,Lineup.WALL));
        check(c.roster.recoverOne(c,4),"recovery");stale(c,4,q.ticket());
        act(c,4,quote(c,m));c.time+=PER_DAY;
        var call=quote(c,m);check(call.available(),"first recall day");
        c.here=12;stale(c,4,call.ticket());c.here=1;
        c.gold=call.price()-1;check(!quote(c,m).available(),"free call");c.gold=600;
        c.cargo[0]=0;check(!quote(c,m).available(),"missing bread");c.cargo[0]=20;
        c.time+=PER_DAY*(DAYS-1);stale(c,4,call.ticket());c=reload(c);
        var due=quote(c,man(c,4));
        check(due.available()&&due.price()==HIRE+DAYS*2&&due.loaves()==5,"last recall day");
        c.time+=PER_DAY;
        stale(c,4,due.ticket());check(!man(c,4).waiting(c)&&waiting(c)==0,"expired veteran");
    }
    private static void pressure()throws Exception{
        var c=group(3,1);var m=trained(c,4);int load=c.capacity()-10;
        c.cargo[0]=load+1;
        check(!quote(c,m).available(),"horse overload");
        c.cargo[0]=load;check(quote(c,m).available(),"exact capacity");
        int quota=c.company.escort(c);
        while(c.company.prisoners<quota)check(c.company.capture(c,24)>0,"escort fixture");
        check(!quote(c,m).available(),"uncontrolled prisoner capacity");
        c.company.drop(c,1);act(c,4,quote(c,m));
        check(c.company.prisoners==c.company.escort(c),"wrong escort reduction");
        c=reload(c);m=man(c,4);c.time+=PER_DAY;
        c.roster.recruit(c,0,c.limit()-c.count(),1,"招募");
        check(!quote(c,m).available(),"overfull");
        c.roster.wound(c,0,3);c.troops[0]--;c.company.wounded[0]++;
        check(!quote(c,m).available(),"stole injured place");
        c.roll.cohort.status[0]=Cohort.CAPTURED;c.troops[0]--;
        check(!quote(c,m).available()&&quote(c,m).reserved()==1,"stole hostage place");
        sound(c);
        act(c,6,quote(c,man(c,6)));
        check(quote(c,m).available(),"freed soldier lost");act(c,4,quote(c,m));
        check(c.company.occupied(c)==c.limit()-1,"no rescue slot left");
        var sheet=Council.page(c,350);
        for(var option:sheet.options())if((option.packet()&31)==2)c.command("council",350,option.packet());
        check(c.roll.status(0)==Cohort.READY&&c.company.occupied(c)==c.limit(),"rescue after reduction");
        sound(c);
    }
    private static void backlog()throws Exception{
        var c=group(2,PLACES+1);
        for(int i=0;i<=PLACES;i++){
            var q=quote(c,trained(c,4+i));
            check(q.kept()==(i<PLACES),"reserve overflow");
            act(c,4+i,q);
        }
        for(int i=0;i<80;i++){
            c.roster.recruit(c,0,1,1,"招募");
            c.roster.leave(c,0);c.troops[0]--;
        }
        c=reload(c);
        check(c.roster.history(c).size()==32&&waiting(c)==PLACES,"lost retained veterans");
        c.time+=PER_DAY;
        for(int i=0;i<PLACES;i++)act(c,4+i,quote(c,man(c,4+i)));
        c=reload(c);check(waiting(c)==0&&c.troops[2]==PLACES,"backlog failed");
        if(gson==null)return;
        String raw=(String)writer.invoke(gson,c);
        var bad=(Campaign)reader.invoke(gson,raw.replaceFirst("\"retired\":1","\"retired\":0"),Campaign.class);
        check(!bad.roster.valid(bad),"corrupt return accepted");
        var old=town();old.roster.recruit(old,0,1,1,"招募");trained(old,4);
        old.roster.leave(old,0);old.troops[0]--;
        raw=((String)writer.invoke(gson,old)).replaceAll(",\"(?:restSite|retired|rejoined|retiredFit)\":0","");
        var read=(Campaign)reader.invoke(gson,raw,Campaign.class);
        check(read.roster.valid(read)&&!man(read,4).waiting(read)&&!quote(read,man(read,4)).available(),"legacy departure revived");
        sound(read);
    }
    public static void main(String[] args)throws Exception{
        try{
            var codec=Class.forName("com.google.gson.Gson");gson=codec.getConstructor().newInstance();
            writer=codec.getMethod("toJson",Object.class);reader=codec.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException ignored){}
        forecast();equipment();terms();pressure();backlog();
        System.out.println("PayrollChecks OK checks="+checks+" saves="+loads);
    }
}
