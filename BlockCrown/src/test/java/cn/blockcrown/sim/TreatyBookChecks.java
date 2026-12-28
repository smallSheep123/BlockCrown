package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Council.*;

/** The treaty tab must never be an alternate path to signing, paying for
 * or consuming the same exhibit twice. Exercise the real council router. */
public final class TreatyBookChecks {
    private static int checks;
    private static void check(boolean b,String why){
        checks++;
        if(!b)throw new AssertionError(why);
    }
    private static Campaign world(int at){
        Campaign c=new Campaign();c.seed=c.random=143748L;Realm.populate(c);Dominion.init(c);
        visit(c,at);
        return c;
    }
    private static void visit(Campaign c,int site){
        c.here=site;c.x=c.sites.get(site).x;c.y=c.sites.get(site).y;
    }
    private static String words(Campaign c,int id){
        var page=Council.page(c,id);
        return page.subtitle()+" "+String.join(" ",page.lines());
    }
    private static Stories.Option option(Campaign c,int id,int action){
        var options=Council.page(c,id).options();
        return Arrays.stream(options).filter(o->(o.packet()&31)==action).findFirst()
            .orElseThrow(()->new AssertionError(id+"/"+action+" "+Arrays.toString(options)));
    }
    private static void pick(Campaign c,int id,int action){
        var o=option(c,id,action);
        check(o.available(),"unavailable "+o.blocked());
        c.command("council",id,o.packet());
        var q=c.compact;
        int gold=c.gold,kept=q.kept,broken=q.broken,profit=q.profit;
        c.command("council",id,o.packet());
        check(c.gold==gold&&q.kept==kept&&q.broken==broken&&q.profit==profit,"duplicate packet");
        check(q.valid(c)&&c.fronts.valid(c),"save validity "+id+"/"+action);
    }
    private static void sources(){
        Campaign c=world(0);
        var entries=Council.entries(c,3);
        check(entries.stream().filter(e->e.id()>=400&&e.id()<490).count()==13,"index");
        for(int i=0;i<8;i++){
            String page=words(c,410+i);
            check(page.contains(Stories.name(i))&&page.contains(Dominion.LORDS[KING[i]])&&
                page.contains(Dominion.LORDS[GENERAL[i]])&&page.contains(c.sites.get(CAPITAL[i]).name),"source "+i);
            var scene=StoryText.ALL[8+GENERAL[i]].chapters()[1];
            String caseText=words(c,401+front(i));boolean path=false;
            for(int a=0;a<scene.answers().length;a++)if(CourtActs.evidence(GENERAL[i]*100+21+a)){
                path=true;check(caseText.contains(scene.answers()[a].label()),"wrong general route "+i);
            }
            check(path,"missing general route "+i);
        }
        check(Council.page(c,409)==null&&Council.page(c,418)==null&&Council.page(c,489)==null,"range");
        c.compact.copy(0);check(Council.page(c,410).options().length==0,"one copy");
        for(int i=1;i<8;i++)c.compact.copy(i);
        String milestones=words(c,400);
        for(String name:new String[]{"同一枚印","四种真话","缺席的两页","念出声来"})check(milestones.contains(name),name);
        check(c.compact.revealed()==0&&!c.compact.publicCase(0),"automatic publication");
    }
    private static void decisions(){
        Campaign c=world(0);var q=c.compact;
        q.copy(0);q.copy(1);q.copy(2);
        var stale=option(c,410,1);
        int gold=c.gold;
        pick(c,410,2);
        check(c.gold==gold+120&&q.profit==1&&c.audience.bonds[0].trust==-4,"ransom");
        c.command("council",410,stale.packet());check(!q.exposed(0),"stale before blackmail");
        pick(c,410,1);
        check(q.revealed()==1&&q.broken==1&&q.kept==1&&q.coerced(0),"extorted publication");
        for(int i=0;i<8;i++)check(c.war.nations[i].loyalty==55&&c.war.nations[i].wear==20,"first copy");
        pick(c,411,1);
        for(int i=0;i<8;i++)check(c.war.nations[i].loyalty==(i==1?50:55)&&
            c.war.nations[i].wear==(i==1?23:20),"later copy");
        check(q.revealed()==2&&q.kept==1&&Council.page(c,410).options().length==0,"reveal once");
        pick(c,412,4);check(q.copies==7&&!q.exposed(2),"keep copy");
    }
    private static void burning() throws ReflectiveOperationException {
        Campaign c=world(0);var q=c.compact;q.copy(0);q.copy(1);
        check(!option(c,410,3).available(),"remote fire");
        visit(c,1);pick(c,410,3);
        check(q.discarded()==0&&words(c,410).contains("八份抄本再也凑不齐")&&words(c,410).contains("焚毁后无法恢复")&&
            option(c,410,5).hint().contains("真约永久关闭"),"no warning");
        var first=option(c,410,5);
        pick(c,410,4);pick(c,410,3);
        c.command("council",410,first.packet());check(q.discarded()==0,"canceled ticket");
        var current=option(c,410,5);
        visit(c,0);c.command("council",410,current.packet());check(q.discarded()==0,"left the court");
        visit(c,1);c.time+=Campaign.PER_DAY;
        c.command("council",410,current.packet());check(q.discarded()==0,"expired warning");
        pick(c,410,3);
        try{
            Class<?> gson=Class.forName("com.google.gson.Gson");var codec=gson.getConstructor().newInstance();
            String data=(String)gson.getMethod("toJson",Object.class).invoke(codec,c);
            c=(Campaign)gson.getMethod("fromJson",String.class,Class.class).invoke(codec,data,Campaign.class);
            q=c.compact;
        }catch(ClassNotFoundException absent){System.out.println("Treaty confirmation save skipped (Gson unavailable)");}
        pick(c,410,5);
        q.copy(0);
        check(q.copies==2&&q.discarded()==1&&q.standing[0]==25&&q.revealed()==0&&
            words(c,400).contains("真约不可达成"),"irreversible fire");
        pick(c,411,1);check(q.revealed()==1,"remaining copy");
        c=world(30);q=c.compact;q.copy(5);q.copy(4);
        c.war.nations[5].ruler=-1;
        q.detain(c,11,4,5);check(option(c,415,3).available(),"guild substitute");
    }
    private static void cases(){
        for(int f=0;f<4;f++){
            int a=WEST[f],b=EAST[f],id=401+f;
            var c=world(21);var q=c.compact;
            q.trace(a,2);q.testimony(c,f);
            c.renown=60;
            check(!option(c,id,1).available(),"one side only");
            q.trace(b,1);q.trace(b,1);q.testimony(c,f);
            check(q.weight(f)==4&&words(c,id).contains(FrontReport.EVIDENCE[f]),"highest only");
            pick(c,id,5);check(q.outcome(f)==0&&q.canShow(c,f),"retain");
            var sale=option(c,id,2);
            pick(c,id,1);
            check(q.publicCase(f)&&q.kept==1&&!c.domain.hostile(a,b)&&c.war.truce(a,b)==c.day()+28&&
                c.war.nations[a].wear==20&&c.war.nations[b].wear==20,"hearing");
            c.command("council",id,sale.packet());
            check(q.profit==0&&q.revealed()==0&&!c.fronts.signed(f)&&Council.page(c,id).options().length==0,"remaining offer");

            c=world(21);q=c.compact;q.trace(a,1);q.trace(b,1);c.renown=39;
            check(!option(c,id,1).available(),"guarantee");
            c.renown=40;int gold=c.gold;
            pick(c,id,3);
            check(q.outcome(f)==Compact.SOLD&&c.gold==gold+240&&q.buyer[f]==b+1&&
                c.war.nations[b].authority==70&&q.standing[a]==-20&&c.domain.hostile(a,b),"sale");
            c=world(CAPITAL[a]);q=c.compact;q.trace(a,1);q.trace(b,1);q.testimony(c,f);
            pick(c,id,4);
            check(q.outcome(f)==Compact.HELD&&q.broken==1&&q.profit==1&&q.suspicion[a]==20&&q.suspicion[b]==20,"pressure");
        }
        Campaign c=world(0);var q=c.compact;
        q.trace(0,2);q.trace(2,2);
        check(!option(c,401,1).available(),"remote trial");
        visit(c,21);c.war.peace(c,0,2,112);var t=c.fronts.deals[0];t.term=1;t.day=c.day();
        pick(c,401,1);check(c.war.truce(0,2)==c.day()+224&&t.term==1&&t.reviewed,"old best agreement");
        c=world(21);q=c.compact;q.trace(0,2);q.trace(2,2);
        for(int side=0;side<8;side++){
            q.copy(side);c.war.nations[side].wear=100;
            c.audience.bonds[KING[side]].trust=20;
        }
        for(int side=0;side<8;side++)q.reveal(c,1,side);
        c.time+=32*7*Campaign.PER_DAY;
        q.congress.assembly.week(c);
        for(int i=0;i<11;i++){c.time+=Campaign.PER_DAY;q.congress.assembly.day(c);}
        check(q.finalPeace()&&q.valid(c),"assembly fixture");
        int wear=c.war.nations[0].wear;
        pick(c,401,1);
        check(q.publicCount()==1&&!c.fronts.active(3)&&c.war.nations[0].wear==wear,"after congress");
    }
    public static void main(String[] args) throws ReflectiveOperationException{
        sources();decisions();burning();cases();
        System.out.println("Treaty book checks passed "+checks);
    }
}
