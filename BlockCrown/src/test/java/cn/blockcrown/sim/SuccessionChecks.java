package cn.blockcrown.sim;

import java.lang.reflect.Method;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Decrees.*;
import static cn.blockcrown.sim.Dominion.CROWN;
import static cn.blockcrown.sim.FrontTreaties.*;

/** Test the same papers on both sides of a succession. Country, territorial
 * and war fixtures describe the situation before a choice. All signatures,
 * decrees, withdrawal and the monarch's vote use the real option packets. */
public final class SuccessionChecks {
    private static int checks,reloads,actions;
    private static Object gson;
    private static Method read,write;
    private static String context;

    private static void check(boolean ok,String reason){
        checks++;
        if(!ok)throw new AssertionError(context+" · "+reason);
    }
    private static void codec()throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();
            read=type.getMethod("fromJson",String.class,Class.class);
            write=type.getMethod("toJson",Object.class);
        }catch(ClassNotFoundException missing){
            System.out.println("Succession save checks skipped (Gson unavailable)");
        }
    }
    private static Campaign reload(Campaign c){
        if(gson==null)return c;
        try{
            String data=(String)write.invoke(gson,c);
            Campaign copy=(Campaign)read.invoke(gson,data,Campaign.class);
            check(copy.compact.valid(copy)&&copy.fronts.valid(copy)&&copy.routes.valid(copy),"invalid state after load");
            check(data.equals(write.invoke(gson,copy)),"state changed on load");
            reloads++;
            return copy;
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748L);
        c.renown=60;c.gold=6000;
        return c;
    }
    private static void visit(Campaign c,int id){
        var site=Realm.PLACES[id];
        c.setFoot(site.bx(),site.bz(),true);
        check(c.here==id,"arrival "+id);
        c.compact.congress.arrived(c);
    }
    private static Stories.Option find(Campaign c,int id,int act){
        var sheet=page(c,id);
        if(sheet!=null)for(var o:sheet.options())if((o.packet()&31)==act)return o;
        return null;
    }
    private static int press(Campaign c,int id,int act){
        var o=find(c,id,act);
        check(o!=null,"missing action "+id+"/"+act+" on day "+c.day());
        check(o.available(),id+"/"+act+" · "+o.blocked());
        c.command("council",id,o.packet());actions++;
        return o.packet();
    }
    private static void climate(Campaign c,int f){
        int x=a(c,f),y=b(c,f);
        c.war.nations[x].wear=c.war.nations[y].wear=100;
        c.war.nations[x].treasury=c.war.nations[y].treasury=1800;
        c.war.relate(x,y,100-c.war.relation(x,y));
    }
    private static int paper(int f){return 100+FrontEvents.treaty(f);}
    private static void publish(Campaign c,int f){
        c.compact.trace(a(f),2);c.compact.trace(b(f),2);
        int x=a(c,f),y=b(c,f),treaties=c.domain.treaties;
        check(c.compact.publish(c,f),"cannot publish original evidence");
        check(c.war.suspended(x,y)&&c.domain.treaties==treaties&&!c.fronts.ended(c,f),"hearing counted as peace");
        check(c.fronts.active(FrontEvents.treaty(f)),"no negotiation");
    }
    private static void sign(Campaign c,int f,int t){
        int id=paper(f),x=a(c,f),y=b(c,f);
        FrontTreaties terms=c.fronts.deals[f];
        visit(c,terms.meeting(c,f));
        press(c,id,t);
        check(terms.draft==t,"draft not recorded");
        int ticket=press(c,id,9);
        check(terms.term==t&&c.fronts.ended(c,f)&&!c.war.suspended(x,y),"not signed");
        int money=c.gold,budget=c.war.nations[x].treasury,count=c.domain.treaties;
        c.command("council",id,ticket);
        check(c.gold==money&&c.war.nations[x].treasury==budget&&c.domain.treaties==count,"signature replay");
    }
    private static void occupy(Campaign c,int id,int side){
        var s=c.sites.get(id);s.faction=side;s.lord=-1;
    }
    private static void territory(){
        // f, term, disputed site, owner before, owner after. Score each
        // village separately, including the three-site winter settlement.
        int[][][] table={
            {{0,1},{9,0,2}},{{0,2},{9,0,0}},{{0,3},{9,2,0}},
            {{1,1},{23,3,1}},{{1,2},{23,3,1}},{{1,3},{23,1,3}},
            {{2,1},{28,5,4},{29,5,4},{32,4,5}},{{2,2},{28,5,5},{29,5,4},{32,4,4}},
            {{2,3},{28,5,5},{29,5,5},{32,4,4}},
            {{3,1},{40,7,6}},{{3,2},{40,7,6}},{{3,3},{40,7,7}}
        };
        for(int[][] row:table){
            int f=row[0][0],t=row[0][1],x=a(f),y=b(f);
            context="front "+f+" term "+t;
            Campaign c=fresh();climate(c,f);
            if(f==2&&t==3)c.war.points(x,y,25);
            publish(c,f);
            for(int j=1;j<row.length;j++){
                int site=row[j][0],from=row[j][1],to=row[j][2];
                var terms=c.fronts.deals[f];
                occupy(c,site,to);
                int first=terms.acceptance(c,f,t,true),second=terms.acceptance(c,f,t,false);
                occupy(c,site,from);
                int delta=from==to?0:to==x?15:-15;
                check(terms.acceptance(c,f,t,true)==first+delta&&terms.acceptance(c,f,t,false)==second-delta,
                      "territorial value at "+site);
            }
            int balance=c.war.nations[x].treasury;
            sign(c,f,t);c=reload(c);
            for(int j=1;j<row.length;j++)check(c.sites.get(row[j][0]).faction==row[j][2],"owner of "+row[j][0]);
            if(f==0&&t==2)check(c.war.goal(y,x)==9,"cession lost homeland claim");
            if(f==0&&t==3)check(c.war.nations[x].treasury==balance-5*WarCouncil.S&&c.compact.congress.legal(9)==x&&
                    c.war.goal(y,x)!=9,"purchase, title or old claim");
            if(f==1&&t==3)check(c.war.goal(x,y)==23,"river claim");
            if(f==2&&t==2)check(c.war.ownerOfRevenue(c,29)==y,"wrong lease beneficiary");
            if(f==3&&t==3)check(c.war.goal(x,y)==40,"well claim");
        }
        for(int f=0;f<4;f++){
            context="third party "+f;
            Campaign c=fresh();climate(c,f);publish(c,f);
            int site=land(f),other=(a(f)+3)%8;
            if(other==b(f))other=(other+1)%8;
            int law=c.compact.congress.legal(site);
            occupy(c,site,other);
            sign(c,f,f==0?3:1);
            check(c.sites.get(site).faction==other&&c.compact.congress.legal(site)==law,"third country displaced");
        }
    }
    private static Campaign inherit(Campaign c,int side){
        c.career.rank=5;c.career.realm=c.gear.color=side;c.career.patron=KING[side];
        c.morale=70;c.compact.decrees.support=1<<side;
        visit(c,WarRoutes.capital(c,side));
        press(c,FOUND,3);
        var d=c.compact.decrees;
        int seats=c.compact.congress.assembly.delegates(c);
        check(d.succeeded()&&d.sealed()&&d.effective(side)==CROWN&&d.original(CROWN)==side,"wrong state identity");
        check(seats==((255&~(1<<side))|(1<<CROWN)),"duplicate or missing seat");
        check(!d.resumeSuccession(c),"state transferred twice");
        press(c,NAME,1);
        return reload(c);
    }
    private static void handover(){
        for(int old=0;old<8;old++){
            context="successor of "+old;
            int f=front(old),other=rival(old);
            Campaign c=fresh();
            c.war.points(old,other,7);
            int opened=c.war.opened(old,other);
            c.compact.trace(old,2);
            int ledger=401+f;
            String west=find(c,ledger,2).label(),east=find(c,ledger,3).label();
            c=inherit(c,old);
            check(c.war.score(CROWN,other)==7&&c.war.opened(CROWN,other)==opened,"war reset");
            int expected=old==a(f)?7:-7;
            String record=String.join(" ",page(c,ledger).lines());
            check(record.contains(BookRows.line("战况","交战中"))&&record.contains(BookRows.line(c.country(a(c,f))+"战争分",expected+" 点")),"historical seat used for score");
            check(west.equals(find(c,ledger,2).label())&&east.equals(find(c,ledger,3).label()),"evidence owners changed");
            check(pair(c,CROWN,other)==f&&pair(c,old,other)==-1,"wrong front");
            check(c.compact.proof(old)==2&&c.compact.proof(other)==0,"evidence mixed");
            c.compact.trace(other,2);
            int wear=c.war.nations[CROWN].wear,retired=c.war.nations[old].wear;
            check(c.compact.publish(c,f)&&c.war.suspended(CROWN,other)&&!c.war.suspended(old,other),"ghost negotiation");
            check(c.war.nations[CROWN].wear==Math.min(100,wear+10)&&c.war.nations[old].wear==retired,"wrong wear");
            check(c.fronts.active(FrontEvents.treaty(f)),"new king has no terms");
            c=reload(c);climate(c,f);
            sign(c,f,1);
            check(c.war.truce(CROWN,other)>c.day()&&c.war.truce(old,other)==0,"truce signed by predecessor");
            check(String.join(" ",page(c,ledger).lines()).contains(BookRows.line("停战剩余",(c.war.truce(CROWN,other)-c.day())+" 天")),
                "missing successor's truce on evidence page");
            if(f!=2)check(c.war.trading(c,CROWN,other)&&!c.war.trading(c,old,other),"trade partner");
            if(f==0){
                int newcomer=c.war.nations[CROWN].food,gone=c.war.nations[old].food;
                c.time+=7*PER_DAY;c.fronts.deals[f].income(c,f);
                check(c.war.nations[CROWN].food==newcomer+3&&c.war.nations[old].food==gone,"royal revenue");
            }
            if(old==0){
                press(c,LAW,1);
                c.time+=112*PER_DAY;c.compact.decrees.day(c);
                check(page(c,SEAL)==null&&c.compact.decrees.sealed(),"ninth seat offered to successor");
            }
        }
        // A surviving lease follows its beneficiary rather than the retired banner.
        context="inherited lease";
        Campaign c=fresh();climate(c,2);publish(c,2);sign(c,2,2);
        c=inherit(c,5);
        check(c.war.ownerOfRevenue(c,29)==CROWN,"lease lost");
        c.war.startWar(c,4,CROWN);
        check(c.war.ownerOfRevenue(c,29)==4,"rent during war");
        c.war.pause(c,4,CROWN,30);
        check(c.war.ownerOfRevenue(c,29)==4,"rent during hearing");
        check(c.war.suspended(4,CROWN)&&String.join(" ",page(c,403).lines()).contains(BookRows.line("临时停战剩余","30 天")),
            "temporary armistice lost after handover");
        c.war.peace(c,4,CROWN,112);
        check(c.war.ownerOfRevenue(c,29)==CROWN,"rent not resumed");
    }
    private static void allies(){
        context="alliance withdrawal";
        Campaign c=fresh();
        c.time=16*7*PER_DAY+60;
        c.compact.congress.week(c);
        check(c.compact.allied(0,1)&&c.compact.allied(0,5),"southern bloc absent");
        c=inherit(c,0);
        check(c.compact.allied(CROWN,1)&&c.compact.allied(CROWN,5)&&!c.compact.allied(0,1),"old ally still present");
        int river=c.war.relation(CROWN,1),gulf=c.war.relation(CROWN,5),north=c.war.relation(CROWN,2);
        int packet=find(c,621,7).packet();
        Campaign late=reload(c);
        if(late!=c){
            late.time+=7*PER_DAY;
            late.command("council",621,packet);
            check(late.compact.allied(CROWN,1)&&find(late,621,7)==null,"late withdrawal accepted");
        }
        c.time+=6*PER_DAY;
        packet=press(c,621,7);
        c.command("council",621,packet);
        check(!c.compact.allied(CROWN,5)&&!c.compact.allied(CROWN,1)&&c.compact.allied(1,5),"withdrew other states");
        check(c.war.relation(CROWN,1)==river-10&&c.war.relation(CROWN,5)==gulf-10&&
              c.war.relation(CROWN,2)==north,"wrong withdrawal penalty");
    }
    private static void vote(){
        context="inherited vote";
        Campaign c=inherit(fresh(),0);visit(c,21);
        for(int i=0;i<6;i++)c.compact.copy(i);
        press(c,650,1);
        for(int i=0;i<10;i++){c.time+=PER_DAY;c.compact.congress.day(c);}
        check(page(c,660)==null&&page(c,668)!=null,"retired seat");
        press(c,650,9);
        c=reload(c);press(c,650,11);press(c,653,2);
        var tally=page(c,653).lines();
        check(tally.length==16,"wrong number of delegates or missing speech");
        for(int i=0;i<tally.length;i+=2)check((tally[i].endsWith("    支持")||tally[i].endsWith("    反对"))
            &&tally[i+1].startsWith("“")&&tally[i+1].endsWith("”"),"missing separate vote or speech "+i);
        check(String.join("",tally).contains(BookRows.line(nation(0),"支持")),"king did not cast inherited vote");
    }
    private static void representatives(){
        int[] sides={2,4,5,6};
        String[] yes={"签了张换粮契","字写错了我能改","印泥等得干了三回","放水的时辰写明了"};
        String[] no={"我替林子答应错过一回事","上回我话说早了","这份约少了一页","派谁去守闸"};
        for(boolean approve:new boolean[]{false,true})for(boolean guild:new boolean[]{false,true}){
            context="successor delegates "+approve+" guild="+guild;
            Campaign c=fresh();visit(c,21);
            for(int side:sides)c.war.nations[side].ruler=side==5&&guild?-1:GENERAL[side];
            for(int i=0;i<6;i++)c.compact.copy(i);
            press(c,650,1);
            for(int i=0;i<10;i++){c.time+=PER_DAY;c.compact.congress.day(c);}
            for(int side:sides){
                c.war.nations[side].wear=approve?100:0;
                int speaker=side==5&&guild?-1:8+GENERAL[side];
                check(page(c,660+side).speaker()==speaker,"proxy identity "+side);
            }
            press(c,650,11);c=reload(c);press(c,653,2);
            String record=String.join("",page(c,653).lines());
            for(int i=0;i<sides.length;i++){
                String wording=sides[i]==5&&guild?(approve?"行会算过账":"下周就轮到别人坐"):(approve?yes:no)[i];
                check(record.contains(wording),"delegate quote "+sides[i]);
            }
        }
    }
    private static void river(){
        context="temporary pause";
        Campaign c=fresh();climate(c,1);c.war.points(1,3,12);
        int opened=c.war.opened(1,3),treaties=c.domain.treaties;
        c.routes.peace(c);
        int until=c.day()+30;
        check(c.war.suspended(1,3)&&c.war.truce(1,3)==until&&c.fronts.active(7)&&!c.fronts.ended(c,1),"no provisional session");
        c=reload(c);c.time+=12*PER_DAY;
        c.routes.restorePeace(c,30);
        check(c.war.truce(1,3)==until&&c.fronts.events[7].until==until,"repair extended pause");
        c.time+=18*PER_DAY;c.war.lastWeek=WarCouncil.week(c);c.war.day(c);
        check(c.domain.hostile(1,3)&&!c.fronts.active(7)&&!c.fronts.signed(1)&&c.domain.treaties==treaties,
              "unsigned proposal became a treaty");
        check(c.war.score(1,3)==12&&c.war.opened(1,3)==opened,"expiry treated as a new war");
        context="early breach";
        c=fresh();c.war.points(1,3,-9);opened=c.war.opened(1,3);
        c.routes.peace(c);c.time+=10*PER_DAY;
        check(c.routes.breach(c)&&!c.fronts.active(7)&&!c.routes.breach(c),"breach not consumed");
        check(c.war.score(1,3)==-9&&c.war.opened(1,3)==opened&&c.domain.hostile(1,3),"new war instead of resumption");
        context="replacing an old pact";
        c=fresh();climate(c,1);c.routes.peace(c);sign(c,1,1);
        check(c.routes.signedAccord(c)&&!c.routes.breach(c)&&c.war.trading(c,1,3),"signed treaty vulnerable to breach");
        c.time+=14*PER_DAY;c.war.startWar(c,1,3);c.routes.peace(c);
        check(!c.routes.signedAccord(c)&&c.fronts.active(7)&&!c.war.trading(c,1,3),"old signature blocked renewal");
        c=reload(c);sign(c,1,2);
        check(c.routes.signedAccord(c)&&!c.war.trading(c,1,3),"old trade term survived replacement");
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        codec();territory();handover();allies();vote();representatives();river();
        System.out.println("Succession checks passed "+checks+" · choices "+actions+" saves "+reloads);
    }
}
