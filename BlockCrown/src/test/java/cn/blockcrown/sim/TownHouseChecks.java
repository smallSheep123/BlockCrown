package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyTableChecks.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.ServiceSteps.choice;
import static cn.blockcrown.sim.TownHouse.*;

/** A key to the front door grants no authority over the rest of town. */
public final class TownHouseChecks {
    private static int checks,signed,rejected,restored,towns,villages;
    private static void test(boolean b,String reason){checks++;if(!b)throw new AssertionError(reason);}
    private static boolean has(Campaign c,int id,int a){
        return Arrays.stream(Council.page(c,id).options()).anyMatch(o->(o.packet()&31)==a);
    }
    private static Campaign read(Campaign c){
        var copy=save(c);
        if(c!=copy)restored++;
        return copy;
    }
    private static void days(Campaign c,int count){
        for(int i=0;i<count;i++){
            c.time+=PER_DAY;c.household.day(c);
            test(c.household.valid(c),"invalid household at "+c.day());
        }
    }
    private static List<Integer> state(Campaign c){
        var h=c.household;
        return List.of(h.version,c.gold,c.cargo[2],c.cargo[5],h.house,h.estateLevel,h.deed?1:0,
            h.plans.domestic?1:0,h.plan,h.land,h.move,h.pair,h.affinity,h.chosenHouse,h.issue,
            h.expect,h.account==null?-1:h.account.house(),h.history().size());
    }
    private static void reject(Campaign c,int id,Stories.Option o){
        var before=state(c);c.command("council",id,o.packet());
        test(before.equals(state(c)),"stale offer accepted "+id+" / "+o.label());rejected++;
    }
    private static void block(Campaign c,int id,int a){
        var o=choice(c,id,a);test(!o.available()&&!o.blocked().isEmpty(),"no warning "+o.label());
        reject(c,id,o);
    }
    private static Stories.Option sign(Campaign c,int id,int a){
        int v=c.household.version;
        var o=choice(c,id,a);test(o.available(),"not offered "+id+" "+o.label()+" "+o.blocked());
        test(!o.hint().contains("{")&&!o.label().contains("{"),"placeholder");
        if(id==HOUSE&&transaction(a)){
            var proof=FamilyPages.review(c,id,o);int cost=price(a);
            test(o.hint().contains(Folio.site(c,c.here))&&o.hint().contains(Integer.toString(cost))&&
                proof.get(1).contains(Integer.toString(c.gold-cost)),"no price or change");
        }
        c.command("council",id,o.packet());
        test(c.household.version>v&&c.household.valid(c),"unsigned "+c.message);
        signed++;reject(c,id,o);
        return o;
    }
    private static Campaign ordinary(int site){
        var c=Campaign.create(143748L);c.gold=180;at(c,site);
        test(c.household.pair<0&&c.domain.held(c)==0&&c.career.realm<0,"settled fixture");
        test(Council.entries(c,Council.HOMES).stream().anyMatch(e->e.id()==HOUSE&&!e.hot()),"missing optional house");
        return c;
    }
    private static void map(){
        for(int i=0;i<48;i++){
            Campaign c=ordinary(i);var site=c.sites.get(i);
            if(!site.town||!accessible(c,i)){
                block(c,HOUSE,BUY);test(!c.household.deed,"deed for a village");villages++;continue;
            }
            towns++;int lord=site.lord,side=site.faction;var first=choice(c,HOUSE,BUY);
            c.gold=179;reject(c,HOUSE,first);block(c,HOUSE,BUY);
            c.gold=180;at(c,0);reject(c,HOUSE,first);at(c,i);
            c.domain.siege=i;reject(c,HOUSE,first);block(c,HOUSE,BUY);c.domain.siege=-1;
            sign(c,HOUSE,BUY);c=read(c);var h=c.household;site=c.sites.get(i);
            test(h.deed&&h.estateLevel==1&&h.house==i&&c.gold==0&&!has(c,HOUSE,BUY)&&!has(c,HOUSE,EXCHANGE),"single title");
            test(lord==site.lord&&side==site.faction&&c.domain.held(c)==0&&!FamilyGrowth.operating(c,i)&&
                !h.married()&&h.issue==0&&Council.page(c,CHILDREN)==null&&!has(c,HOUSE,1),"purchase awarded a seat");
            test(body(c,HOUSE).contains(site.name),"wrong town");
            site.lord=(lord+3)%16;site.faction=(side+1)%8;days(c,2);
            test(h.deed&&h.house==i&&h.estateLevel==1&&open(c,h),"new lord took private property");
            c.domain.siege=i;test(!open(c,h),"unsafe lodgings");block(c,HOUSE,HomeStay.ACTION);days(c,1);
            c.domain.siege=-1;test(h.house==i&&open(c,h),"lost title while besieged");
            int other=i==16?4:16;
            at(c,other);c.gold=89;block(c,HOUSE,EXCHANGE);
            c.gold=90;var swap=choice(c,HOUSE,EXCHANGE);at(c,i==1?4:1);reject(c,HOUSE,swap);at(c,other);
            sign(c,HOUSE,EXCHANGE);c=read(c);
            test(c.household.deed&&c.household.house==other&&c.gold==0&&c.domain.held(c)==0,"lost exchanged title");
        }
        test(towns>=8&&villages>=8,"coverage");
    }
    private static void independent(){
        var c=ordinary(16);sign(c,FamilyPages.FAMILY,2);int chosen=c.household.chosenHouse;
        test(chosen==1&&c.gold==180&&c.household.house<0,"surname required a spouse");
        sign(c,HOUSE,BUY);var h=c.household;
        c.war.peace(c,0,2,112);c.war.peace(c,1,3,112);c.war.peace(c,4,5,112);c.war.peace(c,6,7,112);
        c.gold=1400;c.cargo[0]=3;c.sites.get(16).stock[0]=120;
        int rations=c.dailyFood(),wages=c.wages();
        test(HomeStay.bread(c)>28*rations,"town market inaccessible");
        var stay=choice(c,HOUSE,HomeStay.ACTION);
        test(stay.available(),stay.blocked());
        c.command("council",HOUSE,stay.packet());test(c.residing(),"turned away from own room");
        int before=c.time;
        while(c.residing()&&c.time-before<2*PER_DAY)c.tick();
        c.command("pause",0,0);
        test(h.account!=null&&h.account.house()==16&&h.account.days()>=1&&h.account.wages()==wages*h.account.days()&&
            h.account.consumed()==rations*h.account.days(),"accounting");
        int bank=c.gold;at(c,4);sign(c,HOUSE,EXCHANGE);
        test(h.account.house()==16&&h.house==4&&h.chosenHouse==chosen&&c.gold==bank-90,"rewrote lodging history");
        own(c,4);c.cargo[2]=8;
        int lumber=c.cargo[2];var stale=choice(c,HOUSE,1);c.cargo[2]--;reject(c,HOUSE,stale);
        c.cargo[2]++;sign(c,HOUSE,1);test(h.estateLevel==2&&h.deed&&c.cargo[2]==lumber-8,"estate improvement");
        at(c,16);test(!has(c,HOUSE,EXCHANGE),"accidental forfeiture of upgrades");
        c.sites.get(4).lord=0;days(c,1);test(h.estateLevel==1&&h.house==4&&h.deed,"dependent wing retained");
        c=read(c);test(c.household.account.house()==16,"statement location");
    }
    private static void personal(int i){
        var c=wed(i);var h=c.household;
        int where=HOME[i]==16?4:16;
        at(c,where);sign(c,HOUSE,BUY);
        test(h.place(c,i)==1&&!h.plans.domestic&&h.plan==ESTATE,"move without consent");
        block(c,HOME_LIFE,JOIN);at(c,1);
        var old=choice(c,HOME_LIFE,JOIN);c.domain.siege=where;
        reject(c,HOME_LIFE,old);block(c,HOME_LIFE,JOIN);c.domain.siege=-1;
        Campaign before=read(c);int liking=h.affinity;
        var order=sign(c,HOME_LIFE,JOIN);
        if(before!=c){
            var reply=FamilyPages.response(before,c,HOME_LIFE,order);
            test(reply!=null&&reply.speaker()==24+i&&reply.place()==1&&reply.lines().length==1&&
                reply.lines()[0].startsWith(name(i))&&reply.lines()[0].contains(c.sites.get(where).name),"reply "+i);
            test(FamilyPages.response(before,c,HOME_LIFE,choice(before,HOME_LIFE,1))==null,"unrelated receipt");
        }
        test(h.plans.domestic&&h.base(c,i)==where&&h.plan==WORK&&h.land<0&&h.affinity==liking&&
            !h.plans.discussing()&&h.expect==0&&!h.travelling(i),"shared title mandated a career or child");
        c=read(c);h=c.household;at(c,where);test(h.present(c,i),"spouse vanished");
        for(int j=0;j<24;j++)h.hour(c);
        test(h.affinity==liking+1,"shared residence ignored");
        days(c,13);block(c,HOME_LIFE,1);days(c,1);
        int other=where==16?4:16;at(c,other);sign(c,HOUSE,EXCHANGE);
        test(h.base(c,i)==other&&h.present(c,i)&&h.plans.domestic,"house exchange split agreement");
        sign(c,HOME_LIFE,1);test(h.travelling(i)&&!h.plans.domestic,"change to follow");
        days(c,14);sign(c,HOME_LIFE,JOIN);h.separate(c,28);
        test(!h.plans.domestic&&h.house==other&&h.deed&&h.valid(c),"separation");
        h.detach(c,FORMER);c=read(c);h=c.household;
        test(h.deed&&h.house==other&&!h.married()&&!h.plans.domestic,"property transferred to former partner");
        h.estateLevel=0;test(!h.valid(c),"invalid title after reload");h.estateLevel=1;
        h.house=0;test(!h.valid(c),"village title");h.house=other;
        h.plans.domestic=true;test(!h.valid(c),"ghost resident");
    }
    private static void tenancy(){
        var c=wed(4);var h=c.household;
        c.cargo[2]=4;sign(c,HOUSE,1);sign(c,HOME_LIFE,JOIN);
        test(!h.deed&&h.plans.domestic,"fief acquired deed");
        c.sites.get(1).lord=0;days(c,1);
        test(!h.deed&&h.estateLevel==0&&h.house<0&&!h.plans.domestic&&h.plans.residencePending&&
            h.plan==WORK&&!h.travelling(4),"feudal house survives loss");
    }
    public static void main(String[] args){
        map();independent();tenancy();for(int i=0;i<COUNT;i++)personal(i);
        System.out.println("TOWN_HOUSE_OK checks="+checks+" signed="+signed+" rejected="+rejected+
            " restored="+restored+" towns="+towns+" other="+villages+" partners="+COUNT);
    }
}
