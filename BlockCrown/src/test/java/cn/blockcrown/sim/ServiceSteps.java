package cn.blockcrown.sim;

import java.util.Arrays;

/** Operate only on server-generated choices, exactly as a player in the council does. */
final class ServiceSteps {
    private ServiceSteps(){}
    static Stories.Option choice(Campaign c,int id,int action){
        var page=Council.page(c,id);
        if(page==null)throw new AssertionError("No sheet "+id+" · "+c.message+" · "+c.roll.requirement(c));
        return Arrays.stream(page.options()).filter(x->(x.packet()&31)==action).findFirst()
            .orElseThrow(()->new AssertionError("No option "+id+"/"+action+" · "+Arrays.toString(page.lines())+
                " · "+Arrays.toString(page.options())));
    }
    static void pick(Campaign c,int id,int action){
        var x=choice(c,id,action);
        if(!x.available())throw new AssertionError("Blocked "+id+"/"+action+" "+x.blocked()+" · "+c.message);
        c.command("council",id,x.packet());
        int coins=c.gold,fame=c.renown,rank=c.career.rank,merit=c.career.merit,men=c.count(),pages=c.chronicle.pages.size();
        int loyalty=c.career.loyalty,morale=c.morale;
        c.command("council",id,x.packet());
        if(c.gold!=coins||c.renown!=fame||rank!=c.career.rank||merit!=c.career.merit||c.count()!=men||
            c.chronicle.pages.size()!=pages||c.career.loyalty!=loyalty||c.morale!=morale)
            throw new AssertionError("Double application of "+id+"/"+action);
    }
    static void enrol(Campaign c){
        c.command("oath",0,0);
        if(c.career.realm!=-1)throw new AssertionError("Unconfirmed oath");
        pick(c,301,1);
        if(c.career.rank!=1||c.career.realm!=c.sites.get(c.here).faction||c.roll.falseName())
            throw new AssertionError("Unauthorised or incomplete oath");
    }
}
