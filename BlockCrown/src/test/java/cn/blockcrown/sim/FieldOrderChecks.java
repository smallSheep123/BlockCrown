package cn.blockcrown.sim;

import static cn.blockcrown.sim.FieldOrders.*;
import static cn.blockcrown.sim.Lineup.*;

/** Field commands never replace the standing commission or its parade order. */
public final class FieldOrderChecks {
    private static int assertions;
    private static void check(boolean ok,String why){
        assertions++;
        if(!ok)throw new AssertionError(why);
    }
    private static void cycle(int group,boolean foot,int... expected){
        int last=CHARGE;
        for(int n:expected){
            check(next(group,last,foot,false,false,false)==n,"order "+group+" / "+last+" -> "+n);
            check(next(group,last,foot,true,false,false)==STOP,"direct cease");
            check(next(group,last,foot,true,true,false)==RESUME,"resume while crouched");
            check(next(group,last,foot,false,true,false)==RESUME,"ordinary resume");
            check(next(group,last,foot,false,false,true)==(n==STOP?CHARGE:n),"resume loop");
            last=n;
        }
        check(last==STOP,"no hold fire in cycle");
    }
    private static void readout(){
        var report=new FieldOrders.Report();
        for(int a=-1;a<=STOP;a++)for(int b=-1;b<=STOP;b++)for(int d=-1;d<=STOP;d++){
            report.clear();
            if(a>=0)report.add(FOOT,a);
            if(b>=0){report.add(BOW,b);report.add(BOW,b);}
            if(d>=0)report.add(HORSE,d);
            String result=report.summary(0);
            check(result.length()<=24&&result.isEmpty()==(a<0&&b<0&&d<0),"order packet");
            check(report.paused()==(a==STOP||b==STOP||d==STOP),"stale pause");
            check(report.paused()==result.endsWith("停手"),"G prompt");
            if(a==WALL&&b==LOOSE&&d==WHEEL)check(result.equals("步卒盾墙  射手散阵  骑兵包抄"),"lost combined order");
            if(a==WALL&&b==LOOSE&&d<0)check(!result.contains("骑兵"),"phantom cavalry");
        }
        report.clear();report.add(FOOT,WALL);report.add(FOOT,HOLD);
        check(report.summary(FOOT).equals("分队"),"detached militia");
    }
    public static void main(String[] args){
        readout();
        for(boolean foot:new boolean[]{true,false}){
            cycle(0,foot,FOLLOW,WALL,HOLD,LOOSE,WHEEL,STOP);
            cycle(FOOT,foot,FOLLOW,WALL,HOLD,LOOSE,STOP);
            cycle(BOW,foot,FOLLOW,HOLD,LOOSE,STOP);
        }
        cycle(HORSE,false,FOLLOW,HOLD,WHEEL,STOP);
        cycle(HORSE,true,FOLLOW,HOLD,STOP);
        check(next(-1,0,false,false,false,false)==CHARGE&&next(4,1,true,false,false,false)==CHARGE,"group range");
        for(int size=2;size<33;size++)for(boolean down:new boolean[]{false,true}){
            var name="甲"+"𠀀".repeat((size-1)/2);
            String label=new Leader(3,name,true).unit("射手 36/120",down);
            check(label.length()<=24&&label.endsWith(down?"倒下，改由你指挥":"代领")&&
                label.codePoints().noneMatch(cp->cp>=0xd800&&cp<=0xdfff),"officer in field packet");
        }
        Campaign c=Campaign.create(143748);
        for(int role=1;role<=HORSE;role++)c.roster.recruit(c,role,5,0,"征兵");
        for(var m:c.roster.people(c))m.fights=m.together=3+m.id;
        check(leading(c,0)==null&&leading(c,HORSE)==null,"spurious appointment");
        int[] orders={0,WALL,LOOSE,WHEEL};
        for(int g=FOOT;g<=HORSE;g++){
            var man=c.roster.slot(c,g,4);
            int permanent=man.id;
            c.command("lineup",permanent,c.lineup.ticket(g,orders[g]));
            var officer=leading(c,g);
            check(officer!=null&&!officer.acting()&&officer.id()==permanent&&
                    officer.name().equals(man.name),"appointed man");
            c.roster.wound(c,g,4);c.troops[g]--;c.company.wounded[g]++;
            var replacement=leading(c,g);
            check(replacement!=null&&replacement.acting()&&replacement.id()==c.roster.slot(c,g,3).id&&
                    !replacement.rank(g).equals(officer.rank(g)),"acting officer");
            check(c.lineup.leader(g)==permanent&&c.lineup.order(g)==orders[g],"field appointment mutated");
            c.roster.recover(c,g,1);c.company.wounded[g]--;c.troops[g]++;
            check(officer.equals(leading(c,g)),"commission after recovery");
        }
        c.here=0;c.sites.get(0).lord=Dominion.HOLDER;
        int archer=c.lineup.leader(BOW);
        c.command("post",archer,1);
        check(leading(c,BOW).acting()&&c.roster.get(c,archer).status==Roster.POSTED,"posted officer");
        for(var m:c.roster.people(c))if(m.role==BOW&&m.id!=archer)m.fights=2;
        check(leading(c,BOW)==null&&c.lineup.leader(BOW)==archer,"unqualified replacement");
        c.command("post",archer,-1);
        check(leading(c,BOW).id()==archer&&!leading(c,BOW).acting()&&c.lineup.valid(),"returned officer");
        System.out.println("FieldOrderChecks "+assertions+" passed");
    }
}
