package cn.blockcrown.sim;

import static cn.blockcrown.sim.Governor.*;

/** Isolated survey. Start with the existing household-at-home fixture and
 * a veteran and recruit at the same post. Orders follow normal campaign input. */
public final class GovernorStage {
    private GovernorStage(){}
    public static final int SITE=0, KIN=3, START=640;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void arrange(Campaign c){
        KinStage.arrange(c,KIN,KinStage.AT_HOME,false);
        Campaign.Site s=c.sites.get(SITE);
        s.stock[0]=64;s.recruits=3;s.watch[1]=s.watch[2]=0;
        c.gold=START;c.battles=5;c.cargo[0]=20;
        for(var other:c.sites)if(other!=s&&other.faction==s.faction)other.stock[0]=80;
        for(int role=1;role<=2;role++){
            c.roster.recruit(c,role,1,SITE,"招募");
            var m=c.roster.people(c).stream().filter(e->e.member<0&&e.status==Roster.READY).findFirst().orElseThrow();
            m.fights=m.together=role==1?5:1;m.lastBattle=c.day();
            c.command("post",m.id,1);
            check(m.status==Roster.POSTED,"not posted "+c.message);
        }
        check(c.roster.valid(c)&&c.governor.valid(c)&&c.household.valid(c)&&c.household.present(c,KIN)&&
              c.governor.candidates(c,SITE).size()==2,"invalid governor fixture");
    }
    public static void clock(Campaign c,int days){
        int when=c.day();
        c.spendHours(days*24);c.paused=true;
        check(c.day()==when+days&&!c.mission.active()&&c.encounter<0&&c.governor.valid(c)&&
            c.household.valid(c)&&c.roster.valid(c),"interrupted governor clock");
    }
    /** In the first week the field army draws the local volunteers. A governor
     * cannot draw them twice or borrow recruits from the next day's arrivals. */
    public static void volunteers(Campaign c){
        var g=c.governor;
        var site=c.sites.get(SITE);
        var q=g.offer(c,SITE,MUSTER,0);
        check(site.recruits==0&&!q.available()&&q.blocked().equals("暂无志愿兵"),"expected exhausted local draft "+q);
        int balance=c.gold,watch=site.guards(),entries=g.statements(SITE).size();
        c.command("governor",SITE,q.packet());
        check(c.gold==balance&&site.recruits==0&&site.guards()==watch&&g.job(SITE)==null&&
            g.statements(SITE).size()==entries,"unavailable draft charged");
        clock(c,1);
        int recruits=site.recruits;
        var fresh=g.offer(c,SITE,MUSTER,0);
        check(recruits>0&&fresh.available()&&fresh.packet()!=q.packet(),"no new intake "+fresh);
        balance=c.gold;
        c.command("governor",SITE,q.packet());
        check(c.gold==balance&&site.recruits==recruits&&g.job(SITE)==null&&
            g.statements(SITE).size()==entries,"expired unavailable offer turned valid");
    }
    public static void main(String[] args){
        var c=Campaign.create(143748L);
        arrange(c);
        var governor=c.governor;var m=governor.candidates(c,SITE).get(0);
        c.command("governor",SITE,governor.offer(c,SITE,APPOINT,m.id).packet());
        var contract=governor.offer(c,SITE,FOOD,0);
        check(contract.available(),contract.blocked());
        c.command("governor",SITE,contract.packet());clock(c,3);
        check(governor.job(SITE).progress()==3,"clock stalled");
        clock(c,4);
        check(governor.job(SITE)==null&&governor.statements(SITE).get(0).contains("入库面包"),"market closed");
        volunteers(c);
        var recall=governor.offer(c,SITE,RECALL,0);
        check(recall.available(),recall.blocked());
        System.out.println("GOVERNOR_STAGE price="+contract.total()+" gold="+c.gold+" officer="+m.id+
            " candidate="+m.name+" job="+governor.statements(SITE).get(0)+" world="+c.sites.get(0).name);
        for(int action:new int[]{MUSTER,PATROL}){
            var q=governor.offer(c,SITE,action,0);
            check(q.available(),q.blocked());
            int before=c.gold;
            c.command("governor",SITE,q.packet());
            var follow=governor.offer(c,SITE,action==MUSTER?CANCEL:RECALL,0);
            check(follow.available(),follow.blocked());
            c.command("governor",SITE,follow.packet());
            check(c.gold==before-q.fee()&&governor.job(SITE)==null,"escrow residual");
        }
        check(governor.officer(c,SITE)==null&&m.status==Roster.READY&&c.household.married(KIN),"recall");
        System.out.println("GOVERNOR_WEEK_OK "+governor.statements(SITE).get(0));
    }
}
