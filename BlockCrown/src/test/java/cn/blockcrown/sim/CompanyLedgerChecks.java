package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.MusterRoll.*;
import static cn.blockcrown.sim.ServiceSteps.*;

/** The same settlement is checked on the map, in the roster and in the
 * immutable field receipt. All signed orders go through Campaign.command. */
public final class CompanyLedgerChecks {
    private static int checks,loads;
    private static final int KEEP=8;
    private static void check(boolean ok,String condition){checks++;if(!ok)throw new AssertionError(condition);}
    private static Campaign reload(Campaign c){return reload(c,false);}
    private static Campaign reload(Campaign c,boolean older){
        check(c.fieldRecord.valid()&&c.roster.valid(c)&&c.roll.valid(c),"invalid army");
        try{
            var type=Class.forName("com.google.gson.Gson");
            var gson=type.getConstructor().newInstance();
            String data=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
            if(older)data=data.replaceFirst("\"settlement\":\"[^\"]*\",","");
            var read=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,data,Campaign.class);
            check(read.fieldRecord.valid()&&read.roster.valid(read)&&read.roll.valid(read),"reloaded army");
            if(!older)check(data.equals(type.getMethod("toJson",Object.class).invoke(gson,read)),"save drift");
            loads++;return read;
        }catch(ClassNotFoundException missing){return c;}
        catch(ReflectiveOperationException fault){throw new AssertionError(fault);}
    }
    private static Campaign newCompany(int rank,int recruits){
        Campaign c=Campaign.create(143748L);enrol(c);
        c.career.rank=rank;c.gold=1000;
        if(recruits>0)c.roster.recruit(c,0,recruits,0,"招募");
        return c;
    }
    private static void at(Campaign c,int site){
        var s=c.sites.get(site);
        c.x=s.x;c.y=s.y;c.here=site;c.halt();
    }
    private static Roster.Man man(Campaign c,int id){
        var m=c.roster.get(c,id);check(m!=null,"absent man "+id);return m;
    }
    private static void lead(Campaign c,int id){
        if(id>0)man(c,id).fights=6;
        c.command("lineup",id,c.lineup.ticket(Lineup.FOOT,Lineup.HOLD));
        check(c.lineup.leader(Lineup.FOOT)==id,"appointment "+id+" "+c.message);
    }
    private static List<Roster.Man> posted(Campaign c,int site){
        return c.roster.history(c).stream().filter(m->m.status==Roster.POSTED&&m.post==site).toList();
    }
    private static void storm(Campaign c,boolean personal){
        at(c,KEEP);c.command("invest",0,0);c.command("storm",0,0);
        check(c.encounter>=0&&c.parties.get(c.encounter).kind==GATE,"no campaign siege "+c.message);
        if(personal){
            int[] ids=c.roster.people(c).stream().mapToInt(m->m.id).toArray();
            c.roster.field(ids,new int[0],new int[ids.length]);
        }
        c.finishBattle(true,new int[4],0,0,null,personal?new FieldDeeds(1,0,0,0,-1,-1):null);
        check(c.sites.get(KEEP).faction==0&&c.fieldRecord.won(),"lost occupation");
        check(c.fieldRecord.changes().stream().anyMatch(a->a.name().equals("威望")&&a.delta()==7),"no influence credit");
        check(c.fieldRecord.changes().stream().anyMatch(a->a.name().equals("忠诚")&&a.delta()==4),"no loyalty credit");
    }
    private static void campaign(){
        for(int grade=3;grade<=6;grade++){
            var c=newCompany(grade,7);
            int size=c.count();
            lead(c,10);man(c,9).fights=8;
            man(c,8).fit(Barracks.PLAIN);
            var p=lord(c,0);int soldiers=p.count;
            check(c.domain.control(c,KEEP).contains(grade<5?"本队不留守":"归你治理"),"misleading siege");
            storm(c,grade%2==0);
            var s=c.sites.get(KEEP);
            int stationed=grade<5?0:4;
            check((s.lord==HOLDER)==(grade>=5)&&p.count==soldiers&&s.guards()==stationed,"wrong owner or distant transfer");
            check(c.count()==size-stationed&&posted(c,KEEP).size()==stationed,"lost soldiers");
            check(c.fieldRecord.roll().stream().filter(m->m.status()==Roster.POSTED).count()==stationed,"posted in receipt");
            for(int id=8;id<=10;id++)check(man(c,id).status==Roster.READY,"automatic transfer of captain or veteran");
            check(c.lineup.leading(c,Lineup.FOOT).id==10&&man(c,8).fitting()==Barracks.PLAIN,"changed appointment or kit");
            var lines=c.fieldRecord.summary();
            check(lines.stream().anyMatch(t->t.contains(stationed==0?owner(s):"归你治理")&&t.contains("驻军 "+stationed+" 人")),"no ownership receipt");
            c=reload(c);
            if(stationed>0)for(var m:posted(c,KEEP))c.command("post",m.id,-1);
            c.sites.get(KEEP).lord=-1;
            check(c.count()==size&&lines.equals(c.fieldRecord.summary()),"post order corrupted battle history");
            if(grade==5)check(reload(c,true).fieldRecord.valid(),"old receipt");
        }
        for(int extra:new int[]{-1,0,1,3,8}){
            var c=newCompany(4,4);var s=c.sites.get(KEEP);var p=lord(c,0);
            p.camp=KEEP;p.x=s.x;p.y=s.y;
            p.count=Strategy.mind(p.hero).reserve()+extra;
            int before=p.count,expected=Math.min(4,Math.max(0,extra));
            c.domain.capture(c,KEEP);
            check(p.count+expected==before&&s.guards()==expected&&c.count()==7,"local garrison creation or loss");
            check(c.roster.valid(c)&&posted(c,KEEP).isEmpty(),"named troop donated to allied lord");
        }
        for(boolean full:new boolean[]{true,false}){
            var c=newCompany(5,5);
            if(full)c.cargo[0]=c.capacity();else c.company.prisoners=c.company.escort(c);
            c.domain.capture(c,KEEP);
            check(c.sites.get(KEEP).guards()==0&&c.count()==8,"automatic order broke baggage or escort");
        }
    }
    private static void earlierPosts(){
        var c=newCompany(3,3);
        var post=c.sites.get(0);int watch=post.guards();
        c.roster.garrison(c,0,0,2);
        c.roster.reinforce(c,0,1,1,"驻防");
        int id=posted(c,0).get(0).id;
        int nativeGuard=posted(c,0).stream().filter(m->m.enlistedAtPost>0).findFirst().orElseThrow().id;
        c=reload(c,true);
        int count=c.count();post=c.sites.get(0);
        c.command("garrison",0,-1);c.command("post",nativeGuard,-1);
        check(c.count()==count,"local or anonymous guard withdrawn");
        post.faction=2;c.command("post",id,-1);check(c.count()==count,"enemy post");
        post.faction=0;at(c,1);c.command("post",id,-1);check(c.count()==count,"distant post");
        at(c,0);c.command("post",id,-1);c.command("post",id,-1);
        check(c.count()==count+1&&post.guards()==watch+2&&man(c,id).returns==1,"recover old guard exactly once");
        check(man(reload(c),nativeGuard).status==Roster.POSTED,"local guard lost");
    }
    private static String bill(Campaign c,int unpaid){
        c.time+=PER_DAY;return c.roll.day(c,false,unpaid);
    }
    private static Campaign missed(int n){
        var c=newCompany(1,n);c.renown=30;c.gold=0;
        for(int i=0;i<3;i++)bill(c,5);
        check(c.roll.owed()==15&&c.roll.paySheet()==ARREARS,"first petition");
        return c;
    }
    private static void arrears(){
        for(boolean solvent:new boolean[]{false,true}){
            var c=missed(0);int trust=c.career.loyalty;
            check(!choice(c,ARREARS,3).available(),"dismissed nobody for free");
            pick(c,ARREARS,2);
            c.gold=solvent?50:14;
            int before=c.gold;
            for(int i=1;i<=2;i++){
                check(bill(c,0).isEmpty()&&c.gold==before&&c.roll.owed()==15,"grace ended on "+i);
                c=reload(c);
            }
            int packet=choice(c,SERVICE,4).packet();
            String notice=bill(c,0);
            check(notice.contains(solvent?"补发 15 银":"欠饷 15 银已逾期"),"missing notice "+notice);
            check(c.gold==before-(solvent?15:0)&&c.roll.owed()==(solvent?0:15),"wrong settlement");
            check(c.career.loyalty==trust-(solvent?0:20),"wrong breach");
            c.gold=100;c.command("council",SERVICE,packet);
            check(c.gold==100&&bill(c,0).isEmpty()&&c.career.loyalty==trust-(solvent?0:20),"stale request or repeated fine");
            if(!solvent){pick(c,SERVICE,4);check(c.gold==85&&c.roll.owed()==0,"unpayable old arrears");}
        }
        var c=missed(0);c.gold=100;
        pick(c,ARREARS,1);int trust=c.career.loyalty;
        var history=List.of(Council.page(c,ARREARS).lines());
        int pages=c.chronicle.pages.size();
        for(int turn=0;turn<2;turn++){
            for(int i=0;i<6;i++)bill(c,5);
            c=reload(c);c.gold=100;
            int quote=choice(c,SERVICE,4).packet();
            bill(c,5);c.command("council",SERVICE,quote);
            check(c.gold==100&&c.roll.owed()==35,"stale balance");
            c.career.debts=40;
            check(Payroll.oldDebt(c).contains("40")&&c.roll.payStatus().contains("35"),"mixed debts");
            pick(c,SERVICE,4);
            check(c.roll.owed()==0&&c.gold==65&&c.career.debts==40&&c.career.loyalty==trust,"double credit or loan");
            check(c.chronicle.pages.size()==pages&&history.equals(List.of(Council.page(c,ARREARS).lines())),"history replaced");
        }
        c=missed(6);lead(c,9);
        int offer=choice(c,ARREARS,3).packet();
        c.cargo[0]=c.capacity();
        check(!choice(c,ARREARS,3).available(),"overburdened by disbandment");
        c.command("council",ARREARS,offer);check(c.roll.owed()==15,"overload still paid");
        c.cargo[0]=5;lead(c,8);c.command("council",ARREARS,offer);
        check(c.roll.owed()==15,"substituted a different soldier");
        pick(c,ARREARS,3);
        check(c.count()==7&&man(c,8).status==Roster.READY&&c.roll.owed()==0,"wrong or double discharge");
        c=newCompany(1,0);bill(c,5);
        int first=choice(c,SERVICE,4).packet(),loyal=c.career.loyalty;
        pick(c,SERVICE,4);bill(c,5);c.command("council",SERVICE,first);
        check(c.roll.owed()==5&&c.career.loyalty==loyal,"old identical ticket or bonus");
        bill(c,5);check(c.roll.paySheet()==ARREARS,"missed days lost");
        check(!choice(c,ARREARS,2).available(),"credit without reputation");
        c.renown=20;
        pick(c,ARREARS,2);pick(c,SERVICE,4);int paid=c.gold;
        for(int i=0;i<4;i++)bill(c,0);
        check(c.gold==paid&&c.career.loyalty==loyal,"early settlement charged twice");
    }
    private static void home(){
        var c=newCompany(1,1);int who=1;
        lead(c,who);
        check(!choice(c,350,1).available()&&choice(c,350,1).blocked().contains("领队"),"dismissed captain");
        lead(c,0);
        c.cargo[0]=c.capacity();
        check(!choice(c,350,1).available()&&choice(c,350,1).blocked().contains("超载"),"cargo lost");
        c.cargo[0]=5;c.company.prisoners=c.company.escort(c);
        int ready=c.count(),prisoners=c.company.prisoners,shortage=prisoners-c.company.escortFor(ready-1);
        var blocked=choice(c,350,1);
        String reason=SignedEdition.read("Payroll").slot(16044,"Payroll","string","押队不足，请先安置 ")+shortage+" 名俘虏";
        check(shortage>0&&!blocked.available()&&blocked.blocked().equals(reason),"escort lost: "+blocked.blocked());
        c.command("council",350,blocked.packet());
        check(c.count()==ready&&c.company.prisoners==prisoners&&c.roster.people(c).contains(man(c,who)),"blocked escort released");
        c.company.prisoners=0;
        c.xp=500;c.command("promote",1,1);
        check(man(c,1).role==1,"promotion");
        man(c,1).learn(c,2);
        int before=c.wages(),packet=choice(c,350,1).packet();
        check(choice(c,350,1).hint().contains("青禾村"),"first leave");
        pick(c,350,1);c=reload(c);pick(c,350,4);
        check(man(c,1).study()==2&&man(c,1).fights==6&&c.wages()==before,"specialty forgotten");
        c.command("council",350,packet);
        check(c.count()==4&&choice(c,350,1).label().contains("永久")&&choice(c,350,1).hint().contains("不可再召回"),"second leave warning");
        pick(c,350,1);c=reload(c);
        check(Council.page(c,350).options().length==0&&Arrays.toString(Council.page(c,350).lines()).contains("不能再召回"),"unlimited recalls");
    }
    public static void main(String[] args){
        campaign();earlierPosts();arrears();home();
        System.out.println("COMPANY_LEDGER_OK checks="+checks+" loads="+loads);
    }
}
