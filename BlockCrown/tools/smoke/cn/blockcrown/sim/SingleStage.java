package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.HomesteadStage.FIRST;
import static cn.blockcrown.sim.HomesteadStage.NEXT;
import static cn.blockcrown.sim.FamilyPages.*;

/** No relatives, names, jobs or choices are assigned here. The fixture only
 * brings a free civilian to an accessible shop and advances the family clock.
 * Every contract goes through the actual client and is read back from NBT. */
public final class SingleStage {
    private SingleStage(){}
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void start(Campaign c){
        check(c.day()==1&&c.time==60&&c.here==0&&c.household.houseSite()<0&&c.battles==0,"not fresh");
        c.gold=960;
        TiesStage.move(c,FIRST,0);
        check(Household.accessible(c,FIRST)&&c.sites.get(FIRST).town,"no safe market");
        civilian(c);
    }
    public static void civilian(Campaign c){
        var h=c.household;
        check(h.valid(c)&&c.career.realm<0&&c.career.rank==0&&c.domain.held(c)==0&&
            h.pair==-1&&h.expect==0&&h.arrival==0&&h.mother[0]==-1&&h.mother[1]==-1&&h.issue<=1,
            "a partner, fief or pregnancy was added");
        var entries=Council.entries(c,Council.KINSHIP);
        check(entries.stream().noneMatch(e->e.id()==WEDDING||e.id()==HOME_LIFE||e.id()==IN_LAWS),
            "spouse's business on the single household register");
        for(var m:h.history()){
            check(m.who()==-1,"incorrectly attributed family record "+m);
            clean(m.title());clean(m.words());
        }
    }
    public static void clean(String text){
        check(text!=null&&!text.contains("{")&&!text.contains("母亲")&&!text.contains("娘亲")&&
            !text.contains("养母")&&!text.contains("生母")&&!text.contains("妈妈")&&!text.contains("父母"),
            "invented parent or unbound text "+text);
    }
    public static void checkPage(Council.Sheet page){
        check(page!=null&&!(page.speaker()>=24&&page.speaker()<32),"missing page or unexplained adult");
        clean(page.title());clean(page.subtitle());
        for(String row:page.lines())clean(row);
        for(var o:page.options()){clean(o.label());clean(o.hint());clean(o.blocked());}
    }
    public static void owner(Campaign c){
        civilian(c);
        var h=c.household;
        check(h.deed&&h.house==FIRST&&h.estateLevel==1&&h.address(c,FIRST)!=null,"lost civilian residence");
    }
    public static String candidate(Campaign c,int age){
        return FamilyGrowth.savedName(FamilyPlanning.candidate(c,c.household,0,-1,age));
    }
    public static void enquiry(Campaign c,boolean open){
        owner(c);var h=c.household;
        check(h.issue==0&&h.plans.seeking==open&&h.plans.soloAt==0&&h.plans.soloAge==0&&
            KinPortrait.of(c,0)==null,"enquiry became a commitment");
        var page=Council.page(c,CHILDREN);
        if(!open){check(page==null,"closed enquiry listed as a child");return;}
        checkPage(page);
        check(page.options().length==4&&Arrays.stream(page.options()).allMatch(Stories.Option::available),
            "wrong independent choices "+Arrays.toString(page.options()));
        for(int choice:new int[]{2,16,17,3}){
            var o=Arrays.stream(page.options()).filter(a->(a.packet()&31)==choice).findFirst().orElseThrow();
            if(choice==3)continue;
            int age=choice==2?6:choice==16?10:14;
            check(o.label().contains(candidate(c,age))&&o.label().contains(Integer.toString(age)),
                "candidate or age omitted "+o);
        }
    }
    public static void waiting(Campaign c,int promised){
        owner(c);var h=c.household;
        check(c.day()<promised&&h.issue==0&&h.plans.soloAge==14&&h.plans.soloAt==promised&&
            !h.plans.seeking&&KinPortrait.of(c,0)==null,"premature arrival or missing promise");
        var sheet=Council.page(c,CHILDREN);
        checkPage(sheet);var lines=String.join("",sheet.lines());
        check(lines.contains(candidate(c,14))&&lines.contains(Integer.toString(promised))&&
            sheet.options().length==0,"no record of who or when: "+lines);
    }
    public static void days(Campaign c,int n){
        int start=c.day();
        for(int d=n;d>0;d-=28)TiesStage.move(c,c.here,24*Math.min(28,d));
        check(c.day()==start+n,"bad family clock");owner(c);
    }
    public static void child(Campaign c,int promised,String name){
        owner(c);var h=c.household;var k=h.growth.children[0];
        int age=14+(c.day()-promised)/Household.YEAR;
        check(c.day()>=promised&&h.issue==1&&h.adoptions==1&&k.adoptedAt==14&&
            h.plans.soloAge==0&&h.plans.soloAt==0&&!h.plans.seeking&&
            h.births[0]==promised-14*Household.YEAR&&FamilyGrowth.years(c,h,0)==age&&
            h.growth.title(c,h,0).equals(name)&&h.growth.label(c,h,0).equals(name)&&
            k.given==FamilyPlanning.candidate(c,h,0,-1,14),"arrived late, changed identity or age");
        var face=KinPortrait.of(c,0);
        check(face!=null&&face.name().equals(name)&&face.age()==age&&face.features()!=0,"lost portrait");
        var entry=Council.entries(c,Council.HOMES);
        check(entry.stream().anyMatch(e->e.id()==GROWTH&&e.title().equals(name))&&
            entry.stream().noneMatch(e->e.id()==YOUNGER),"wrong child index");
        checkPage(Council.page(c,CHILDREN));
        var topics=childTabs(c,GROWTH);
        int[] open=age<16?new int[]{747,758,760}:new int[]{747,758,760,762};
        if(ChildResidence.present(c,h,0)){
            open=Arrays.copyOf(open,open.length+1);open[open.length-1]=764;
        }
        check(Arrays.equals(topics,open),
            "locked or missing topics "+Arrays.toString(topics));
        for(int id:topics){
            var page=Council.page(c,id);checkPage(page);
            check(page.title().equals(name),"wrong person on "+id);
            if(id==GROWTH)check(Arrays.stream(page.options()).noneMatch(o->(o.packet()&31)<=8),"renaming offered");
        }
        check(k.craft==0&&k.studied==0&&k.trip==0&&!k.homeStudy,"forced schooling or journey");
        if(k.job==0)check(k.hereByChoice&&k.root==0&&ChildResidence.place(c,h,0)==FIRST,"left the household without being asked");
    }
    public static void adult(Campaign c,int promised){
        int goal=promised+2*Household.YEAR;
        days(c,goal-c.day());
        var k=c.household.growth.children[0];
        check(k.trade==0&&k.job==0&&k.post==0&&FamilyGrowth.years(c,c.household,0)==16,"forced trade");
    }
    public static void work(Campaign c,int job,boolean working){
        owner(c);var k=c.household.growth.children[0];
        check(k.trade==1&&k.job==job&&k.working(c.day())==working&&k.post==0,"wrong start date or a fief was assigned");
    }
    public static void elsewhere(Campaign c){
        TiesStage.move(c,NEXT,0);
        check(c.here==NEXT&&Household.accessible(c,NEXT)&&!FamilyLife.owned(c,NEXT),"not another public town");
    }
    public static void settled(Campaign c,int job){
        work(c,job,true);
        var h=c.household;var k=h.growth.children[0];
        check(c.here==NEXT&&k.root==NEXT+1&&!k.hereByChoice&&k.moved==job&&
            ChildResidence.present(c,h,0)&&Council.page(c,762).place()==NEXT&&h.houseSite()==FIRST&&h.address(c,NEXT)==null,
            "moving the adult failed or changed the parent's deed");
    }
}
