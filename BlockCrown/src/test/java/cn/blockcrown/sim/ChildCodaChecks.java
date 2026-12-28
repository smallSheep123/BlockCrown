package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cn.blockcrown.sim.Afterword.*;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Campaign.PER_HOUR;
import static cn.blockcrown.sim.Dominion.lord;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyTableChecks.*;
import static cn.blockcrown.sim.Household.*;

/**
 * Close the book at a real weekly decision, save it while the world page is
 * still open, then change the household before the personal page is read.
 * The family and three wars are fixtures. All choices use council packets.
 */
public final class ChildCodaChecks {
    private ChildCodaChecks(){}
    private static final int HOME=1,PORT=4,TOWN=16,PARENT=3;
    private static final int SCHOOL=758,ROAD=760,WORKSHOP=762;
    private static int checks,closed,orders,reads,legacy;
    private static void check(boolean good,String why){
        if(!good)throw new AssertionError(why);
        checks++;
    }
    private static Afterword end(Campaign c){return c.compact.congress.ending;}
    private static String child(Campaign c,int n){return c.household.growth.title(c,c.household,n);}
    private static void days(Campaign c,int amount){
        check(amount>=0,"negative time");
        for(int i=0;i<amount;i++){
            c.time+=PER_DAY;
            c.household.day(c);
        }
        check(c.household.valid(c)&&end(c).valid(c),"invalid after "+amount+" days");
    }
    private static Campaign family(int... ages){
        Campaign c=wed(PARENT);
        c.time+=20*YEAR*PER_DAY;c.household.lastVisit=c.day();
        for(int n=0;n<ages.length;n++)baby(c,n,ages[n]);
        check(c.household.valid(c)&&WarCouncil.week(c)>64,"initial family");
        return c;
    }
    private static void choose(Campaign c,int id,int action){
        var page=Council.page(c,id);
        check(page!=null,"missing "+id);
        for(var option:page.options())if((option.packet()&31)==action){
            check(option.available(),"locked "+id+"/"+action+" "+option.blocked());
            int v=c.household.version;
            c.command("council",id,option.packet());
            check(c.household.valid(c)&&end(c).valid(c),"invalid "+id+"/"+action);
            if(id==ID){
                var changed=lines(c);
                check(!changed.equals(Arrays.asList(page.lines())),"stuck ending");
                c.command("council",id,option.packet());
                check(changed.equals(lines(c)),"stale ending receipt advanced the book");
            }else check(c.household.version>v,"ignored "+id+"/"+action);
            orders++;
            return;
        }
        throw new AssertionError("no offer "+id+"/"+action+" at "+c.here+" on "+c.day());
    }
    private static List<String> lines(Campaign c){
        var p=Council.page(c,ID);
        check(p!=null,"missing ending");
        var rows=List.of(p.lines());
        for(String row:rows)check(!row.contains("{")&&!row.contains("}"),"unexpanded "+row);
        return rows;
    }
    private static Campaign reload(Campaign c){
        Campaign loaded=save(c);
        if(loaded!=c){
            check(end(loaded)!=end(c)&&lines(loaded).equals(lines(c)),"book changed on reload");
            reads++;
        }
        return loaded;
    }
    private static Campaign seal(Campaign c){
        // A broken pact leaves deeds, borders and ongoing sieges untouched.
        c.compact.congress.assembly.failures=2;
        for(int i=0;i<6;i+=2)c.domain.war(i,i+1,true);
        var e=end(c);
        check(e.world()==0&&Council.page(c,ID)==null,"already closed");
        e.week(c);
        check(e.world()==BROKEN&&e.sealedWeek()==WarCouncil.week(c)&&e.attention()&&e.valid(c),"weekly trigger");
        closed++;
        return reload(c);
    }
    private static List<String> personal(Campaign c){
        int week=end(c).sealedWeek();
        end(c).week(c);
        check(week==end(c).sealedWeek(),"a later week made a new census");
        choose(c,ID,1);
        return lines(c);
    }
    private static void archive(Campaign c,List<String> personal){
        choose(c,ID,1);choose(c,ID,1);
        var book=lines(c);
        check(!end(c).attention()&&java.util.Collections.indexOfSubList(book,personal)>=0,"missing personal page");
        days(c,8*7);
        end(c).week(c);
        check(book.equals(lines(reload(c))),"archive changed during continued play");
    }
    private static void once(List<String> rows,String expected){
        check(!expected.isBlank()&&java.util.Collections.frequency(rows,expected)==1,"expected exactly one "+expected+" in "+rows);
    }
    private static void original(Campaign c,String key){
        List<String> page=personal(c);
        once(page,FamilyGrowth.word(key));
        archive(c,page);
    }
    private static void generic(){
        for(int i=0;i<5;i++){
            int age=new int[]{0,1,6,12,16}[i];
            Campaign c=seal(family(age));
            days(c,2*YEAR);
            original(c,"homeEnding"+i);
            original(seal(family(0,age)),"twoEnding"+i);
        }
    }
    private static Campaign single(){
        Campaign c=Campaign.create(143748L);
        c.time=9*YEAR*PER_DAY+60;c.gold=800;
        at(c,HOME);
        choose(c,HOUSE,TownHouse.BUY);
        choose(c,HOUSE,SingleAdoption.ASK);
        choose(c,CHILDREN,FamilyPlanning.OLDER);
        days(c,14);
        check(c.household.issue==1&&c.household.mother[0]==-1&&c.household.growth.children[0].hereByChoice,
            "missing solo adoption");
        return c;
    }
    private static Campaign onRoad(int lag){
        Campaign c=family(14);
        choose(c,GROWTH,2);days(c,1);
        choose(c,SCHOOL,11);days(c,1);
        choose(c,ROAD,15);days(c,lag);
        check(c.household.growth.children[0].travelling(c.day())==(lag<29)&&
            (ChildResidence.place(c,c.household,0)<0)==(lag<29),"letter is not arrival");
        return c;
    }
    private static Campaign evacuation(){
        Campaign c=family(7);
        var invader=lord(c,4);
        invader.count=25;invader.camp=HOME;invader.readyAt=c.time+38*PER_HOUR;
        invader.x=c.x;invader.y=c.y;
        c.war.startWar(c,Dominion.CROWN,invader.faction);
        c.household.table.newCamp(c,c.household,HOME);
        c.household.observe(c);
        int to=FamilyTable.escape(c,HOME);
        check(to>=0&&to!=HOME&&ChildResidence.place(c,c.household,0)==to,"failed evacuation");
        return c;
    }
    private static Campaign both(){
        Campaign c=family(16,18);
        choose(c,GROWTH,2);choose(c,YOUNGER,3);days(c,1);
        choose(c,WORKSHOP,22);choose(c,WORKSHOP+1,24);days(c,YEAR+56);
        at(c,PORT);choose(c,WORKSHOP,25);
        at(c,TOWN);choose(c,WORKSHOP+1,27);
        days(c,7);at(c,HOME);
        var g=c.household.growth;
        check(g.children[0].at()==PORT&&g.children[0].vocation()==1&&g.children[1].at()<0&&
            g.children[1].vocation()==3&&ChildResidence.place(c,c.household,1)==TOWN,"wrong work assignments");
        return c;
    }
    private static String says(Campaign c,int n,String script){
        return script.replace(FamilyText.CHILD,child(c,n));
    }
    private static String trained(Campaign c,int n,String script,int skill){
        return says(c,n,script).replace(FamilyText.CRAFT,FamilyGrowth.CRAFT[skill]);
    }
    private static String dated(String row,int when){
        return row.replace(FamilyText.DAY,Integer.toString(when));
    }
    private static String work(Campaign c,int n,String script,int place,String profession){
        return says(c,n,script).replace(FamilyText.SITE,c.sites.get(place).name)
            .replace(FamilyText.ROLE,profession);
    }
    private static void noGeneric(List<String> rows){
        for(String family:new String[]{"homeEnding","twoEnding","awayEnding","mixedEnding"})
            for(int i=0;i<=4;i++)check(!rows.contains(FamilyGrowth.word(family+i)),"generic text leaked "+family+i);
    }
    private static void personal(Campaign c,String... expected){
        List<String> rows=personal(c);
        noGeneric(rows);
        for(String line:expected)once(rows,line);
        check(rows.size()>=expected.length&&rows.subList(rows.size()-expected.length,rows.size()).equals(List.of(expected)),
            "order or wrong sibling: "+rows);
        archive(c,rows);
    }
    private static void marriage(Campaign c){
        // Only prep the unconnected courtship prerequisites. Sign the
        // ceremony and make the move after the ending, before reading it.
        var h=c.household;int next=0;
        at(c,HOME);
        var candidate=h.people[next];h.pair=next;
        candidate.met=candidate.disputed=candidate.lastContact=c.day()-20;
        candidate.jobs=2;candidate.choice=1;candidate.change(16);candidate.reply=BLESSING;
        FamilyLife.promise(c,next,HOME);
        if(h.parents<0)choose(c,WEDDING,2);
        days(c,h.due-c.day());choose(c,WEDDING,9);choose(c,WEDDING,12);
        days(c,1);at(c,PORT);choose(c,HOUSE,TownHouse.EXCHANGE);
        check(h.married(next)&&h.mother[0]==-1&&ChildResidence.place(c,h,0)==PORT,"later family did not change");
    }
    private static void differentParents(){
        Campaign c=seal(single());
        String adopted=says(c,0,SideWords.END_SMALL);
        marriage(c);c=reload(c);
        List<String> page=personal(c);
        noGeneric(page);once(page,adopted);
        check(!page.contains(FamilyWords.get(0,"ending")),"future spouse entered the old story");
        archive(c,page);

        // Every age boundary in a mixed register, including an older child
        // registered second. Their original parents are historical fixtures.
        int[] ages={0,1,5,6,7,11,12,15,16,22};
        String[] ageLine={SideWords.END_FAMILY,SideWords.END_OTHER,SideWords.END_OTHER,SideWords.END_PART,
            SideWords.END_SMALL,SideWords.END_SMALL,SideWords.END_TEEN,SideWords.END_TEEN,SideWords.END_ADULT,SideWords.END_ADULT};
        for(int j=0;j<ages.length;j++){
            int n=j%2,age=ages[j];
            c=family(n==0?age:0,n==1?age:0);
            var h=c.household;h.mother[1]=4;
            if(age==0)n=0;
            choose(c,GROWTH,4);choose(c,YOUNGER,6);
            check(h.mother[0]!=h.mother[1]&&FamilyGrowth.byAge(h,0)==n,"mixed register");
            String first=says(c,n,ageLine[j]),second=says(c,1-n,SideWords.END_FAMILY);
            c=seal(c);days(c,YEAR);
            personal(c,first,second);
        }
        c=family(10);c.household.separate(c,28);at(c,c.household.place(c,PARENT));
        check(ChildResidence.present(c,c.household,0),"separated parent and child did not meet");
        personal(seal(c),says(c,0,SideWords.END_SMALL));

        c=family(13);choose(c,HOUSE,TownHouse.BUY);c.household.detach(c,FORMER);
        int parent=c.household.place(c,PARENT);
        check(parent!=HOME,"former household never left");
        choose(c,GROWTH,27);c=seal(c);
        days(c,7);choose(c,GROWTH,28);
        check(ChildResidence.place(c,c.household,0)==parent,"no return after closing");
        personal(c,says(c,0,SideWords.END_TEEN));
    }
    private static void lessons(){
        Campaign c=family(10);choose(c,SCHOOL,11);
        String before=trained(c,0,SideWords.END_STUDY,3);
        c=seal(c);days(c,1);choose(c,GROWTH,1);
        check(!before.contains(child(c,0)),"late name identical to old form of address");
        personal(c,before);

        c=family(14);choose(c,SCHOOL,9);days(c,1);choose(c,ROAD,30);
        c=seal(c);String home=trained(c,0,SideWords.END_HAND,1);
        days(c,1);choose(c,ROAD,16);
        personal(c,home);
        for(int elapsed:new int[]{0,27,28,29}){
            c=onRoad(elapsed);
            String script=elapsed<28?SideWords.END_ROAD:elapsed==28?SideWords.END_WRITTEN:SideWords.END_REST;
            String expected=dated(trained(c,0,script,3),c.household.growth.children[0].trip+29);
            c=seal(c);days(c,30-elapsed);
            check(!c.household.growth.children[0].travelling(c.day()),"still travelling after return");
            personal(c,expected);
        }
        c=evacuation();int to=FamilyTable.escape(c,HOME);
        String escaped=says(c,0,SideWords.END_AWAY).replace(FamilyText.SITE,c.sites.get(to).name);
        c=seal(c);lord(c,4).camp=-1;c.household.observe(c);days(c,1);
        check(ChildResidence.place(c,c.household,0)==HOME,"siege was not lifted");
        personal(c,escaped);
    }
    private static void careers(){
        for(int skill:new int[]{0,2}){
            Campaign c=family(16);
            if(skill!=0){choose(c,SCHOOL,8+skill);days(c,1);}
            choose(c,WORKSHOP,20);
            String wait=dated(trained(c,0,skill==0?SideWords.END_BUSINESS:SideWords.END_WAIT,skill),c.day()+YEAR);
            c=seal(c);days(c,YEAR);choose(c,WORKSHOP,22);
            personal(c,wait);
        }
        Campaign c=family(16);choose(c,WORKSHOP,23);
        String opening=dated(says(c,0,SideWords.END_DATE).replace(FamilyText.ROLE,SideWords.TRADE_TWO),c.day()+56);
        days(c,55);c=seal(c);days(c,1);at(c,PORT);choose(c,WORKSHOP,25);
        personal(c,opening);

        c=both();
        String posted=work(c,0,SideWords.END_FIEF,PORT,SideWords.TRADE_ONE);
        String business=work(c,1,SideWords.END_JOB,TOWN,SideWords.TRADE_THREE);
        c=seal(c);
        choose(c,WORKSHOP,26);at(c,PORT);choose(c,WORKSHOP+1,27);
        days(c,7);choose(c,WORKSHOP,23);days(c,56);
        check(c.household.growth.children[0].vocation()==2&&ChildResidence.place(c,c.household,1)==PORT,
            "occupation and address unchanged");
        personal(reload(c),business,posted);
        c=both();
        c.sites.get(PORT).lord=0;
        int side=c.sites.get(TOWN).faction;
        c.domain.war(Dominion.CROWN,side,true);
        check(!FamilyGrowth.operating(c,PORT)&&!Household.accessible(c,TOWN),"suspension fixture");
        String lost=work(c,0,SideWords.END_TRANSFER,PORT,SideWords.TRADE_ONE);
        String hostile=work(c,1,SideWords.END_OUT,TOWN,SideWords.TRADE_THREE);
        c=seal(c);own(c,PORT);c.domain.war(Dominion.CROWN,side,false);
        personal(c,hostile,lost);
    }
    private static void keepers(){
        for(int n=0;n<2;n++){
            Campaign c=both();
            choose(c,SEAL,1+3*n);
            String name=child(c,n);
            String other=n==0?work(c,1,SideWords.END_JOB,TOWN,SideWords.TRADE_THREE)
                :work(c,0,SideWords.END_FIEF,PORT,SideWords.TRADE_ONE);
            c=seal(c);choose(c,SEAL,7);days(c,1);choose(c,SEAL,1+3*(1-n));
            check(c.household.growth.keeper==1-n,"did not transfer the seal");
            personal(reload(c),BookRows.line(FamilyGrowth.word("sitting"),name),
                FamilyWords.get(8,"sealend").replace(FamilyText.CHILD,name),other);
        }
    }
    private static void missingResidence(){
        Campaign c=family(16);
        choose(c,WORKSHOP,23);days(c,56);
        var h=c.household;
        // A pre-residence worker has no recorded base. If not a single
        // safe town is known, even the parent's fallback address is absent.
        h.growth.children[0].root=0;
        h.detach(c,FORMER);
        for(int i=0;i<c.sites.size();i++)c.war.burn(c,i,2);
        check(ChildResidence.place(c,h,0)<0&&h.valid(c),"no-address legacy fixture");
        String work=says(c,0,SideWords.END_WHO).replace(FamilyText.ROLE,SideWords.TRADE_TWO);
        c=seal(c);days(c,2);
        check(ChildResidence.place(c,c.household,0)>=0,"no address restored");
        personal(c,work);
    }
    /** Start with the week's actual serialized state and omit only the fields
     * unavailable at the time. No hand-coded text or synthetic phase numbers. */
    @SuppressWarnings("unchecked")
    private static void savedBooks()throws ReflectiveOperationException{
        Class<?> type;
        try{type=Class.forName("com.google.gson.Gson");}catch(ClassNotFoundException unavailable){return;}
        var gson=type.getConstructor().newInstance();
        var write=type.getMethod("toJson",Object.class);
        var read=type.getMethod("fromJson",String.class,Class.class);
        Campaign c=seal(both());
        var data=(Map<String,Object>)read.invoke(gson,write.invoke(gson,end(c)),Map.class);
        var records=(List<Map<String,Object>>)data.remove("personal");
        check(records!=null&&records.size()==2,"saved rows");
        c.compact.congress.ending=(Afterword)read.invoke(gson,write.invoke(gson,data),Afterword.class);
        original(reload(c),"twoEnding4");legacy++;

        // No family in the old .35 book. Today's household must be ignored.
        for(String key:new String[]{"family","apart","cityAtSeal","children","childrenAway","childAge",
            "childEnding","sealName","marchedTo","marchedWith","variants"})data.remove(key);
        c.compact.congress.ending=(Afterword)read.invoke(gson,write.invoke(gson,data),Afterword.class);
        Campaign blank=family();blank.household.detach(blank,FORMER);
        var rows=personal(reload(c));
        check(rows.equals(personal(seal(blank))),"household injected into the pre-family book");
        legacy++;

        c=both();choose(c,SEAL,4);c=seal(c);
        data=(Map<String,Object>)read.invoke(gson,write.invoke(gson,end(c)),Map.class);
        check(data.remove("personal")!=null,"missing second child fixture");
        c.compact.congress.ending=(Afterword)read.invoke(gson,write.invoke(gson,data),Afterword.class);
        var old=personal(reload(c));
        once(old,BookRows.line(FamilyGrowth.word("sitting"),child(c,1)));
        check(!String.join("\n",old).contains(child(c,0)),"invented a second row in a keeper-only book");
        legacy++;

        c=seal(both());
        data=(Map<String,Object>)read.invoke(gson,write.invoke(gson,end(c)),Map.class);
        var first=records.get(0);var second=records.get(1);
        var absent=new java.util.HashMap<>(second);absent.put("town","");
        var invalidDate=new java.util.HashMap<>(first);invalidDate.put("date",c.day()+1);
        var invalidJob=new java.util.HashMap<>(first);invalidJob.put("trade",0);
        var invalidAge=new java.util.HashMap<>(second);invalidAge.put("years",15);
        var invalidName=new java.util.HashMap<>(first);invalidName.put("address",0);
        for(var damaged:List.of(List.of(first),List.of(first,first),List.of(first,absent),List.of(invalidDate,second),
            List.of(invalidJob,second),List.of(first,invalidAge),List.of(invalidName,second),Arrays.asList(first,null))){
            data.put("personal",damaged);
            var bad=(Afterword)read.invoke(gson,write.invoke(gson,data),Afterword.class);
            check(!bad.valid(c),"invalid child archive accepted "+damaged);
        }
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        generic();differentParents();lessons();careers();keepers();missingResidence();savedBooks();
        System.out.println("CHILD_CODA_OK checks="+checks+" weeks="+closed+" orders="+orders+" reads="+reads+" legacy="+legacy);
    }
}
