package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.CROWN;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyTableChecks.*;
import static cn.blockcrown.sim.ServiceSteps.choice;

public final class HomeStayChecks {
    private static int checks,waiting;
    private static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    private static Campaign set(){
        var c=Campaign.create(143748L);
        c.career.realm=c.gear.color=CROWN;c.career.rank=7;c.career.patron=-1;
        c.war.peace(c,0,2,112);c.war.peace(c,1,3,112);
        c.war.peace(c,4,5,112);c.war.peace(c,6,7,112);
        own(c,0);at(c,0);c.sites.get(0).stock[0]=96;
        c.gold=900;c.cargo[2]=4;c.cargo[0]=4;c.troops[3]++;c.roster.people(c);
        c.speed=2;c.fraction=3;
        c.command("council",HOUSE,choice(c,HOUSE,1).packet());
        ok(c.household.house==0&&c.dailyFood()==2&&c.wages()==7,"house "+c.message);
        return c;
    }
    private static void start(Campaign c){
        var option=choice(c,HOUSE,18);ok(option.available(),option.blocked());
        int balance=c.gold-c.wages()*28-HomeStay.quote(c);
        var facts=FamilyPages.review(c,HOUSE,option);
        ok(facts.get(2).endsWith(balance+" 银")&&!String.join(" ",facts).contains("声望"),"contract "+facts);
        c.command("council",HOUSE,option.packet());
        ok(c.residing()&&c.stay!=null&&c.waitUntil<0&&c.stayEnd==c.time+28*PER_DAY,"start "+c.message);
        for(int page:new int[]{FamilyPages.FAMILY,HOUSE,FamilyPages.KIN+3})for(var action:Council.page(c,page).options())
            ok(!action.available()&&action.blocked().equals(SideWords.CLOSE_HOME),"read-only agenda permits signature");
    }
    private static void block(Campaign c,String words){
        var o=choice(c,HOUSE,18);ok(!o.available()&&o.blocked().contains(words),words+" / "+o.blocked());
        c.command("council",HOUSE,o.packet());
        ok(!c.residing()&&c.stay==null,"blocked order");
    }
    private static int run(Campaign c,boolean slow){
        int before=c.time;
        while(!c.paused&&c.time-before<=28*PER_DAY){
            int now=c.time;
            c.tick(slow);
            ok(c.time>now&&c.time-now<=(slow?4:8),"pacing "+c.message);
        }
        ok(c.paused&&!c.residing()&&c.stay==null&&c.stayEnd==0&&c.waitUntil<0,"stopped "+c.message);
        ok(c.fraction==3&&c.speed==2,"speed changed");
        waiting++;return c.time-before;
    }
    private static void receipts(){
        Campaign c=set();int budget=HomeStay.quote(c);
        var local=c.sites.get(0);int wallet=c.gold,till=local.cash;
        ok(HomeStay.bread(c)==100&&budget>0&&body(c,HOUSE).contains(budget+" 银"),"quote");
        c.gold=28*c.wages()+budget-1;block(c,"还差 1 银");c.gold=wallet;
        local.stock[0]=51;block(c,"面包还差 1 份");local.stock[0]=96;
        int stale=choice(c,HOUSE,18).packet();local.stock[0]--;
        c.command("council",HOUSE,stale);ok(!c.residing()&&c.gold==wallet,"old quote");local.stock[0]++;
        c.questTo=3;block(c,"信");c.questTo=-1;
        c.domain.war(CROWN,2,true);block(c,"交战");c.domain.war(CROWN,2,false);
        start(c);c.command("wait",1,0);ok(c.residing()&&c.waitUntil<0,"conflicting movement");
        c.tick(true);ok(c.time==64,"slow");
        c.tick();ok(c.time==72,"normal");
        var backup=save(c);
        if(backup!=c)ok(backup.stay==null&&!backup.residing()&&backup.stayEnd==0&&backup.waitUntil<0,"persisted");
        c.command("pause",0,0);ok(c.paused&&!c.residing()&&c.gold==wallet&&local.cash==till,"cancel charge");
        start(c);
        int market=local.buy(0);int n=c.stay.buy(c,1);
        ok(n==1&&c.gold==wallet-market&&local.cash==till+market&&local.stock[0]==95&&c.cargo[0]==4,"cash");
        int before=c.gold;c.stay.buy(c,500);ok(wallet-c.gold<=budget&&c.gold<before,"over budget");
        c.halt();ok(c.stay==null&&c.gold>=wallet-budget,"halt");
        c=set();start(c);c.domain.war(CROWN,4,true);ok(run(c,false)<=1&&c.message.contains("交战"),"war "+c.message);
        c=set();start(c);c.sites.get(0).lord=0;ok(run(c,true)<=1,"lost");
        c=set();start(c);c.gold=0;c.sites.get(0).watch[3]=20;ok(run(c,false)==180&&c.message.contains("欠饷"),"wages "+c.message);
        c=set();c.cargo[0]=56;start(c);c.cargo[0]=0;
        ok(run(c,false)==180&&c.message.contains("断粮"),"no shopping without consent "+c.message);
    }
    private static void season(){
        var c=set();c.cargo[0]=56;
        var mirror=save(c);if(mirror==c){mirror=set();mirror.cargo[0]=56;}
        start(c);int elapsed=run(c,false);
        ok(elapsed==28*PER_DAY,"full "+elapsed+" "+c.message);
        var bill=c.household.account;
        ok(bill!=null&&bill.valid(c)&&bill.days()==28&&bill.wages()==196&&bill.consumed()==56&&
            bill.bought()==0&&bill.paid()==0&&bill.limit()==0,"charged carried provisions "+bill);
        ok(save(c).household.account.equals(bill),"missing statement");
        mirror.waitHours(28*24,false);
        int limit=20000;
        while(!mirror.paused&&limit-->0)mirror.tick();
        ok(mirror.time==c.time&&mirror.gold==c.gold&&mirror.morale==c.morale&&mirror.cargo[0]==c.cargo[0]&&
            mirror.domain.treaties==c.domain.treaties&&mirror.parties.size()==c.parties.size(),"ordinary wait");
        for(int i=0;i<c.sites.size();i++){
            var x=c.sites.get(i);var y=mirror.sites.get(i);
            ok(java.util.Arrays.equals(x.stock,y.stock)&&x.cash==y.cash&&x.recruits==y.recruits&&x.lord==y.lord,"site "+i);
        }
        for(int i=0;i<c.parties.size();i++){
            var x=c.parties.get(i);var y=mirror.parties.get(i);
            ok(x.x==y.x&&x.y==y.y,"party "+i);
        }
        c=set();start(c);elapsed=run(c,true);
        ok(elapsed==28*PER_DAY&&c.cargo[0]==0&&c.gold<mirror.gold&&c.gold>=mirror.gold-226,"food "+elapsed+" "+c.message);
        bill=c.household.account;
        ok(bill!=null&&bill.valid(c)&&bill.wages()==196&&bill.bought()==52&&bill.paid()==mirror.gold-c.gold&&
            bill.limit()==226&&bill.paid()<bill.limit()&&bill.consumed()==56,"wrong actual cost "+bill);
        ok(body(c,HOUSE).contains(BookRows.line("合计",bill.wages()+bill.paid()+" 银")),"wrong total");
        ok(save(c).household.account.equals(bill),"statement changed on save");
        c=set();start(c);
        while(c.day()<5)c.tick(false);
        c.command("pause",0,0);
        bill=c.household.account;
        ok(c.paused&&bill.valid(c)&&bill.days()==4&&bill.wages()==28&&bill.consumed()==8&&bill.bought()==4&&
            bill.paid()>0&&bill.paid()<bill.limit(),"charged full stay for a partial stay "+bill);
        ok(save(c).household.account.equals(bill),"partial account changed");
        c=set();var h=c.household;
        c.time+=(YEAR-3)*PER_DAY;
        baby(c,0,6);h.mother[0]=1;h.adoptions=1;h.births[0]+=3-YEAR;
        h.growth.arrived(c,h,0);ok(h.valid(c),"birthday fixture");
        start(c);elapsed=run(c,false);
        ok(elapsed==3*PER_DAY-60&&c.message.contains("满 7 岁"),"birthday "+elapsed+" "+c.message);
    }
    private static void arrivals(){
        String arrivalNotice=null;
        for(int action:new int[]{2,FamilyPlanning.OLDER,FamilyPlanning.TEEN,1}){
            var c=set();c.time+=PER_DAY;
            var h=c.household;var a=h.people[0];
            a.met=a.disputed=a.lastContact=1;a.jobs=2;a.choice=1;a.change(16);a.state=MARRIED;
            h.pair=0;h.affinity=16;h.marriage=1;h.wedding=HOME[0];h.realm=0;h.plan=ESTATE;h.land=c.here;
            h.lastVisit=c.day();h.hadThrone=true;h.observe(c);
            if(action==FamilyPlanning.TEEN)baby(c,0,0);
            int index=h.issue;
            ok(h.present(c,0)&&h.valid(c),"parent at home");
            c.command("council",HOME_LIFE,choice(c,HOME_LIFE,FamilyPlanning.OPEN_TALK).packet());
            var option=choice(c,CHILDREN,action);ok(option.available(),"offer "+action+" "+option.blocked());
            c.command("council",CHILDREN,option.packet());
            boolean adoption=action!=1;
            int due=c.day()+(adoption?14:84);
            ok(h.arrival==due&&h.issue==index&&h.valid(c),"arrival date "+action);
            if(!adoption)c.time+=70*PER_DAY;
            h.lastVisit=c.day();
            c=save(c);h=c.household;
            start(c);int elapsed=run(c,false);
            ok(elapsed==14*PER_DAY-60&&c.day()==due&&h.issue==index+1,"arrival interrupted "+action+" "+elapsed+" "+c.message);
            int age=adoption?FamilyPlanning.ageFor(action):0;
            ok(h.expect==0&&h.valid(c)&&FamilyGrowth.adopted(h,index)==adoption&&
                FamilyGrowth.years(c,h,index)==age&&h.history().get(0).day()==due,"arrival "+action);
            ok(c.message.contains(Council.TABS[Council.HOMES])&&!c.message.contains(h.growth.title(c,h,index))&&
                !c.message.contains(Integer.toString(age)),"arrival shown as birthday "+action+" "+c.message);
            if(arrivalNotice==null)arrivalNotice=c.message;
            ok(c.message.equals(arrivalNotice)==adoption,"birth and adoption announcements "+action);
            if(index>0)ok(FamilyGrowth.byAge(h,0)==index,"older adoptee did not sort first");
            ok(save(c).household.account.days()==14,"arrival account");
        }
    }
    public static void main(String[] args){
        receipts();season();arrivals();
        System.out.println("HOME_STAY_OK checks="+checks+" stays="+waiting);
    }
}
