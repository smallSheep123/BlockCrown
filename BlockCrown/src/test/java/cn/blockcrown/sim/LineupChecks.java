package cn.blockcrown.sim;

import java.util.HashSet;
import java.util.Arrays;
import static cn.blockcrown.sim.Lineup.*;

public final class LineupChecks {
    private static int assertions;
    private static void check(boolean condition,String reason){
        assertions++;if(!condition)throw new AssertionError(reason);
    }
    private static Campaign troops(){
        Campaign c=Campaign.create(143748);
        c.roster.recruit(c,1,5,0,"征兵");
        c.roster.recruit(c,2,5,0,"征兵");
        c.roster.recruit(c,3,4,0,"征兵");
        for(var m:c.roster.people(c))m.fights=m.id+1;
        return c;
    }
    private static void order(Campaign c,int g,int id,int command){
        int ticket=c.lineup.ticket(g,command);
        c.command("lineup",id,ticket);
        check(id==c.lineup.leader(g)&&c.lineup.order(g)==command,"order rejected "+c.message);
        check(c.lineup.valid(),"invalid order");
    }
    private static int verify(Campaign c,int files,boolean narrow){
        var field=c.lineup.deploy(c,files,c.count()+3,narrow);
        check(field.line().size()==c.count(),"added a soldier");
        int[] roles=new int[4];
        var seen=new HashSet<Integer>();int actors=0,officers=0;
        for(var post:field.line()){
            var real=ComradeLook.slot(c,post.role(),post.seat()-1);
            check(real.number()==post.id()&&seen.add(post.id()),"wrong, duplicate or missing identity");
            check(c.roster.get(c,post.id()).name.equals(post.name()),"misnamed soldier");
            roles[post.role()]++;
            if(post.captain()){
                officers++;
                check(post.id()==c.lineup.leading(c,group(post.role())).id,"captain had wrong slot");
                if(post.acting())actors++;
            }
        }
        check(Arrays.equals(c.troops,roles),"changed roles");
        int expected=0;
        for(int g=FOOT;g<=HORSE;g++)if(c.lineup.leading(c,g)!=null)expected++;
        check(expected==officers,"captain absent");
        check(field.dismounted()==(narrow&&c.lineup.order(HORSE)==WHEEL)&&
            field.order(HORSE)==(field.dismounted()?HOLD:c.lineup.order(HORSE)),"unsafe cavalry order");
        return actors;
    }
    private static void permissions(){
        var c=Campaign.create(143748);var l=c.lineup;
        check(!l.active()&&l.valid()&&l.leader(FOOT)==0&&l.order(BOW)==CHARGE,"bad empty save");
        for(int g=-2;g<6;g++)for(int n=-1;n<=7;n++)
            if(!allows(g,n))check(l.ticket(g,n)<0,"illegal order");
        for(int n=-4;n<=37;n++)c.command("lineup",18,n);
        check(!l.active(),"invented officer");
        c.command("lineup",0,l.ticket(HORSE,WHEEL));
        c.command("lineup",1,l.ticket(FOOT,WALL));
        check(!l.active(),"no cavalry or too little experience");
        int money=c.gold,xp=c.xp,pay=c.wages(),morale=c.morale,number=c.count();
        c.roster.get(c,1).fights=3;
        int stale=l.ticket(FOOT,WALL);
        c.encounter=0;c.command("lineup",1,stale);c.encounter=-1;
        c.domain.siege=0;c.command("lineup",1,stale);c.domain.siege=-1;
        check(!l.active(),"changed rank in combat");
        order(c,FOOT,1,WALL);
        c.command("lineup",0,stale);
        check(l.leader(FOOT)==1&&l.order(FOOT)==WALL,"stale packet changed rank");
        check(l.leading(c,FOOT).id==1,"comrade could not lead");
        order(c,FOOT,0,CHARGE);
        check(!l.active()&&c.gold==money&&c.xp==xp&&c.wages()==pay&&c.morale==morale&&c.count()==number,"free progression");
    }
    private static void formation(){
        var c=troops();var l=c.lineup;var start=l.deploy(c,9,c.count(),false);
        verify(c,9,false);
        int[] arms={1,0,3,2};int at=0;
        for(int k:arms)for(int n=0;n<c.troops[k];n++){
            var s=start.line().get(at++);
            check(s.role()==k&&s.seat()==n+1&&!s.captain(),"default deployment changed");
        }
        order(c,FOOT,3,WALL);
        int bow=c.roster.slot(c,2,4).id,rider=c.roster.slot(c,3,3).id;
        order(c,BOW,bow,LOOSE);order(c,HORSE,rider,WHEEL);
        int[] ids=c.roster.people(c).stream().mapToInt(m->m.id).toArray();
        for(int n=1;n<=11;n++)for(boolean choke:new boolean[]{false,true})check(verify(c,n,choke)==0,"spurious acting captain");
        check(Arrays.equals(ids,c.roster.people(c).stream().mapToInt(m->m.id).toArray()),"permanent roster reordered");
        var parade=l.deploy(c,9,c.count(),false);
        check(parade.line().get(4).id()==3&&parade.line().get(4).role()==0,"militia captain not at front");
        check(parade.line().get(8).id()==rider,"rider not at wing");
        check(parade.order(BOW)==LOOSE&&parade.order(FOOT)==WALL,"lost orders");
        c.command("lineup",rider,l.ticket(BOW,FOLLOW));
        check(l.leader(BOW)==bow&&l.order(BOW)==LOOSE,"wrong division");
        c.roster.wound(c,2,4);c.troops[2]--;c.company.wounded[2]++;
        check(l.leading(c,BOW).id==c.roster.slot(c,2,3).id&&verify(c,9,false)==1,"wounded captain still deployed");
        c.roster.recover(c,2,1);c.company.wounded[2]--;c.troops[2]++;
        check(l.leading(c,BOW).id==bow&&verify(c,9,false)==0,"no return after recovery");
        c.here=0;c.sites.get(0).lord=Dominion.HOLDER;
        c.command("post",rider,1);
        check(c.roster.get(c,rider).status==Roster.POSTED&&verify(c,9,false)==1,"posted captain still deployed");
        c.command("post",rider,-1);
        check(l.leading(c,HORSE).id==rider&&verify(c,9,false)==0,"no return from garrison");
        c.roster.leave(c,HORSE);c.troops[HORSE]--;
        check(verify(c,9,false)==1&&l.leader(HORSE)==rider,"archive showed a live actor");
        for(var m:c.roster.people(c))if(m.role==HORSE)m.fights=1;
        check(l.leading(c,HORSE)==null&&verify(c,9,false)==0,"inexperienced successor");
        order(c,HORSE,0,HOLD);
        check(l.valid()&&c.roster.valid(c),"broken roster");
    }
    public static void main(String[] args){
        permissions();formation();System.out.println("LINEUP_OK assertions="+assertions);
    }
}
