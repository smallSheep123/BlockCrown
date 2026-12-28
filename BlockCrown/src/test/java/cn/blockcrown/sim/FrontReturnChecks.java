package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.FrontEvents.*;
import static cn.blockcrown.sim.FrontTreaties.*;

/** Post-treaty windows, changing seats and the revised front events. A
 * displayed action is sent through the same council command as the HUD. */
public final class FrontReturnChecks {
    private static int checks;
    private static void expect(boolean ok,String message){
        checks++;if(!ok)throw new AssertionError(message);
    }
    private static Campaign world(){
        Campaign c=new Campaign();c.seed=c.random=143748;
        Realm.populate(c);Dominion.init(c);
        for(var p:c.parties)p.readyAt=PER_DAY*400;
        c.gold=6000;visit(c,0);return c;
    }
    private static void visit(Campaign c,int site){
        c.here=site;c.x=c.sites.get(site).x;c.y=c.sites.get(site).y;
    }
    private static void day(Campaign c,int n){
        c.time=(n-1)*PER_DAY+72;
        c.fronts.expire(c);
        expect(c.fronts.valid(c),"bad receipt on day "+n);
    }
    private static Stories.Option option(Campaign c,int id,int act){
        var sheet=Council.page(c,id);
        expect(sheet!=null,"no page "+id);
        return Arrays.stream(sheet.options()).filter(o->(o.packet()&31)==act).findFirst()
            .orElseThrow(()->new AssertionError("no action "+id+"/"+act));
    }
    private static void send(Campaign c,int id,Stories.Option o){
        expect(o.available(),"blocked "+o.label()+" "+o.blocked());
        c.command("council",id,o.packet());
        expect(c.fronts.valid(c),"invalid after "+o.label());
    }
    private static void wear(Campaign c,int f,int value){
        c.war.nations[a(c,f)].wear=c.war.nations[b(c,f)].wear=value;
    }
    private static Campaign restart(int f){
        Campaign c=world();visit(c,land(f));
        int x=a(f),y=b(f);
        wear(c,f,65);
        c.fronts.petition(c,x);day(c,8);
        expect(c.fronts.signed(f)&&c.fronts.ended(c,f)&&c.compact.congress.ended(c)==1,"first signature "+f);
        int until=c.war.truce(x,y);
        day(c,until);wear(c,f,15);
        expect(c.war.declare(c,x,y),"cannot declare "+f);
        expect(!c.fronts.ended(c,f)&&c.compact.congress.ended(c)==0,"signed but fighting "+f);
        day(c,until+6);
        expect(Council.page(c,FrontReturn.FIRST+f)==null,"early reading");
        day(c,until+7);
        expect(Council.entries(c,0).stream().anyMatch(e->e.id()==FrontReturn.FIRST+f&&e.hot()),"missing reading "+f);
        var sheet=Council.page(c,FrontReturn.FIRST+f);visit(c,sheet.place());
        expect(sheet.title().equals("旧约重读")&&sheet.options().length==3,"reading "+f);
        return c;
    }
    private static Campaign copy(Campaign c) throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");
            Object gson=type.getConstructor().newInstance();
            String json=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
            Campaign loaded=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
            expect(loaded.fronts.valid(loaded),"invalid saved reading");
            return loaded;
        }catch(ClassNotFoundException ignored){return c;}
    }
    private static void readings() throws ReflectiveOperationException{
        for(int f=0;f<4;f++){
            Campaign c=restart(f);int id=FrontReturn.FIRST+f,x=a(f),y=b(f),today=c.day();
            var read=option(c,id,1);
            int fame=c.renown;
            expect(!option(c,id,2).available(),"neutral renown");
            c.career.realm=x;c.career.rank=2;c.renown=85;
            expect(!option(c,id,2).available(),"low rank");
            c.career.rank=3;c.career.merit=2;c.renown=1;
            expect(!option(c,id,2).available(),"low proposal");
            c.career.realm=-1;c.career.rank=0;c.renown=fame;
            if(f==0){
                int before=c.war.nations[x].food;
                c.fronts.week(c);
                expect(c.war.nations[x].food==before,"food paid during conflict");
            }
            int meeting=c.here;visit(c,0);send(c,id,read);
            expect(c.renown==fame,"read away from meeting");
            visit(c,meeting);c=copy(c);
            send(c,id,read);send(c,id,read);
            expect(c.renown==fame+2&&c.war.nations[x].wear==20&&c.war.nations[y].wear==20,"read twice");
            day(c,today+15);expect(Council.page(c,id)==null&&c.domain.hostile(x,y),"reading reopened");
            expect(c.fronts.negotiate(c,x,y)&&c.fronts.ended(c,f),"later petition");
            day(c,c.war.truce(x,y));expect(c.war.declare(c,x,y),"second restart");
            day(c,c.day()+7);send(c,id,read);
            expect(c.renown==fame+2&&option(c,id,1).available(),"previous war packet accepted");
            c.renown=60;wear(c,f,100);c.war.relate(x,y,100);
            expect(!option(c,id,3).available(),"no public case");
            int term=c.fronts.deals[f].term;
            if(f%2==0){
                c.compact.trace(x,2);c.compact.trace(y,2);
                expect(c.compact.publish(c,f)&&c.domain.hostile(x,y),"publication signed automatically");
                send(c,id,option(c,id,3));term=1;
            }else{
                int date=c.day();
                send(c,id,option(c,id,2));
                expect(c.war.truce(x,y)==date+112,"wrong restored duration");
            }
            expect(c.fronts.deals[f].term==term&&c.fronts.ended(c,f),"signed replacement "+f);
        }
    }
    private static void defaults(){
        Campaign c=world();
        c.war.pause(c,0,2,60);
        expect(!c.fronts.ended(c,0),"temporary hearing counted");
        c.war.peace(c,0,2,60);day(c,32);
        expect(c.fronts.ended(c,0),"29 days remaining");
        day(c,33);expect(!c.fronts.ended(c,0),"28 days remaining");
        for(int path=0;path<3;path++){
            c=restart(1);
            int id=FrontReturn.FIRST+1;
            var old=option(c,id,1);
            int until=c.day()+7;
            if(path==0)c.fronts.petition(c,3);
            if(path==1)wear(c,1,60);
            day(c,until-1);expect(c.domain.hostile(1,3)&&option(c,id,1).available(),"premature default");
            day(c,until);send(c,id,old);
            expect(Council.page(c,id)==null&&c.renown==0,"expired reading");
            expect(c.domain.hostile(1,3)==(path==2),"wrong default "+path);
        }
        c=world();c.war.pause(c,1,3,30);c.fronts.openChain(c,30);
        expect(c.fronts.active(B4)&&!c.fronts.ended(c,1),"interpreter truce");
        wear(c,1,100);day(c,31);
        expect(!c.fronts.active(B4)&&!c.fronts.signed(1),"unattended interpreter truce ratified");
        c.war.day(c);expect(c.domain.hostile(1,3),"interpreter deadline failed to resume");
        c=world();c.war.pause(c,1,3,30);c.fronts.openChain(c,30);c.fronts.cancelChain(c);
        expect(!c.fronts.active(B4)&&!c.fronts.signed(1),"cancel");
    }
    private static void interpreter() throws ReflectiveOperationException{
        int id=BASE+B4,reading=FrontReturn.FIRST+1;
        Campaign c=restart(1);
        int onset=c.war.opened(1,3),today=c.day(),first=c.fronts.deals[1].term;
        c.war.points(1,3,13);
        int score=c.war.score(1,3);
        var old=option(c,reading,1);
        c.routes.peace(c);c=copy(c);
        expect(c.fronts.active(B4)&&c.war.suspended(1,3)&&!c.fronts.ended(c,1)&&Council.page(c,reading)==null,
            "the two hearings cannot run together");
        send(c,reading,old);
        expect(c.renown==0,"paused reading accepted");
        c.renown=70;
        send(c,id,option(c,id,2));send(c,id,option(c,id,5));
        var vote=option(c,id,9);int purse=c.gold;
        day(c,today+29);expect(c.fronts.active(B4)&&!c.routes.signedAccord(c),"premature signature");
        day(c,today+30);c.war.day(c);
        expect(c.domain.hostile(1,3)&&c.war.opened(1,3)==onset&&c.war.score(1,3)==score,"restarted war");
        send(c,id,vote);
        day(c,today+31);
        expect(!c.fronts.active(B4)&&c.fronts.deals[1].term==first&&!c.routes.signedAccord(c)&&
            c.gold==purse&&Council.page(c,reading)==null,"interpreter timeout repeated reading or signed");

        c=restart(1);c.routes.peace(c);
        c.renown=70;wear(c,1,100);c.war.relate(1,3,100);
        send(c,id,option(c,id,2));send(c,id,option(c,id,9));
        expect(c.fronts.ended(c,1)&&c.fronts.deals[1].term==2&&c.routes.signedAccord(c)&&!c.routes.breach(c),
            "new terms did not supersede old agreement");

        c=world();visit(c,land(1));c.renown=70;
        c.fronts.petition(c,1);wear(c,1,0);c.war.relate(1,3,-100);
        send(c,id,option(c,id,2));send(c,id,option(c,id,9));
        expect(!option(c,id,2).available(),"same sitting retried");
        send(c,id,option(c,id,3));send(c,id,option(c,id,5));vote=option(c,id,9);purse=c.gold;
        c.routes.peace(c);send(c,id,vote);
        expect(c.gold==purse&&option(c,id,2).available()&&c.fronts.deals[1].aidA==0,"old sitting polluted chain");
    }
    private static void substitutes(){
        int[][] rows={{A3,1},{A3,0},{B4,2},{C1,11},{C2,9},{C3,10},{C4,8},{D3,14},{D4,13}};
        String[] fragments={"粥稀了","旗如今","拉不住粮价","少的那一页","他说过冬天",
            "印不投票","雪上有车辙","八根绳都还在","先写时辰"};
        for(int i=0;i<rows.length;i++){
            int event=rows[i][0],actor=rows[i][1];
            Campaign c=world();c.compact.detain(c,actor,actor<2?2:0,30);
            var text=new ArrayList<String>();int portrait=FrontLines.introduce(c,event,text);
            String msg=String.join(" ",text);
            expect(!msg.contains(Dominion.LORDS[actor]+"：")&&msg.contains(fragments[i])&&
                portrait==Stories.key(true,actor^1),"wrong substitute "+event+" "+msg);
            c.compact.detain(c,actor^1,actor<2?2:0,30);text.clear();
            expect(FrontLines.introduce(c,event,text)==-1&&!String.join("",text).contains(fragments[i]),"both absent");
        }
    }
    private static void attributions() throws ReflectiveOperationException{
        var field=FrontLines.class.getDeclaredField("INTRO");field.setAccessible(true);
        String[][] lines=(String[][])field.get(null);
        for(int[] entry:new int[][]{{A3,0,1},{B3,1,7},{B4,1,2},{C1,1,11},{C2,1,9},{C3,1,10},
            {C4,1,8},{D3,1,14},{D4,1,13}}){
            int n=entry[0],index=entry[1],hero=entry[2];
            String original=lines[n][index];
            try{
                // Removing the byline may change appearance, never who is present.
                lines[n][index]=original.substring(original.indexOf('：')+1);
                var c=world();
                var shown=new ArrayList<String>();
                expect(FrontLines.introduce(c,n,shown)==Stories.key(true,hero)&&shown.contains(lines[n][index]),
                    "unlabelled speech lost its speaker "+n);
                c.compact.detain(c,hero,hero<2?2:0,30);
                shown.clear();
                int portrait=FrontLines.introduce(c,n,shown);
                expect(!shown.contains(lines[n][index])&&portrait==(n==B3?-1:Stories.key(true,hero^1)),
                    "absent speaker survived a punctuation change "+n);
                if(index==0)expect(FrontLines.notice(c,n).equals(shown.get(0)),"dispatch ignored replacement");
            }finally{lines[n][index]=original;}
        }
    }
    private static void rulers(){
        for(int side:new int[]{0,2})for(int discord:new int[]{49,50}){
            var c=world();c.sites.get(9).faction=side;
            c.war.nations[side].discord=discord;c.war.nations[2-side].discord=99-discord;
            c.fronts.besieged(c,9,2-side);c.fronts.contact(c,9);
            expect(c.war.burned(c,9)==(discord<50),"wrong garrison discord");
            if(discord<50){
                day(c,56);expect(c.war.burned(c,9),"short burn");day(c,57);expect(!c.war.burned(c,9),"long burn");
                expect(!FrontLines.line(A2,7).contains("换了主人"),"premature capture");
            }else expect(c.fronts.events[A2].result==(side==0?9:8),"wrong withdrawal");
        }
        Campaign c=world();day(c,8);c.fronts.week(c);
        c.compact.ruler(c,0,1);var n=c.war.nations[0];n.wear=40;
        int food=n.food;
        int[] before=c.parties.stream().mapToInt(p->p.count).toArray();
        day(c,57);c.fronts.week(c);
        expect(n.food==food+20&&!c.fronts.active(A3)&&c.fronts.events[A3].result==8,"Reina harvest");
        for(int i=0;i<before.length;i++){
            var p=c.parties.get(i);
            if(p.kind==Dominion.NOBLE&&p.faction==0)
                expect(p.count==Math.max(1,before[i]-(before[i]*15+50)/100),"release");
        }
        c=world();c.compact.ruler(c,3,7);
        expect(FrontLines.line(c,B2,5).contains("这炉不开")&&FrontLines.line(c,B2,6).contains("打完再骂我"),"Glan");
    }
    private static Stories.Progress choice(Campaign c,int k,int chapter,int answer) throws ReflectiveOperationException{
        var field=Stories.class.getDeclaredField("ledger");field.setAccessible(true);
        Stories.Progress[] records=(Stories.Progress[])field.get(c.stories);
        if(records[k]==null)records[k]=new Stories.Progress();
        Stories.Progress p=records[k];p.completed=Math.max(chapter,p.completed);p.pick[chapter-1]=answer;
        return p;
    }
    private static void succession() throws ReflectiveOperationException{
        // Hand over each of the eight seats during a live reading. The old
        // realm cannot remain a second signatory or collect the wear twice.
        for(int side=0;side<8;side++){
            int f=Council.front(side),other=Council.rival(side),hero=Council.KING[side];
            int id=FrontReturn.FIRST+f,player=Dominion.CROWN;
            Campaign c=restart(f);
            int day=c.war.opened(side,other);
            c.career.realm=side;c.career.rank=5;c.audience.bonds[hero].trust=16;
            choice(c,8+hero,3,1);
            send(c,Decrees.FOUND,option(c,Decrees.FOUND,2));
            expect(c.career.realm==player&&c.war.opened(player,other)==day&&
                pair(c,player,other)==f&&pair(c,side,other)<0,"unmapped handover "+side);
            c=copy(c);
            expect(!c.fronts.ended(c,f)&&Council.page(c,id)!=null,"war ended on succession "+side);
            int before=c.war.nations[side].wear;
            send(c,id,option(c,id,1));
            expect(c.war.nations[side].wear==before&&c.war.nations[player].wear==20&&
                c.war.nations[other].wear==20,"old seat received new reading "+side);
            c.fronts.petition(c,player);day(c,c.day()+7);
            expect(c.fronts.ended(c,f)&&c.war.truce(player,other)==c.day()+112&&
                !c.domain.hostile(player,other),"wrong successor peace "+side);
        }
    }
    private static Campaign dry(){
        Campaign c=world();c.war.points(6,7,-1);return c;
    }
    private static void waterAndRiders() throws ReflectiveOperationException{
        for(int[] path:new int[][]{{6,1},{6,3},{21,1},{21,2}}){
            var c=dry();choice(c,path[0],3,path[1]);c.fronts.week(c);
            expect(!c.fronts.active(D2),"opened after water agreement");
            c=dry();c.fronts.week(c);expect(c.fronts.active(D2),"no closure");
            choice(c,path[0],3,path[1]);c.fronts.gateChoice(c);
            expect(!c.fronts.active(D2)&&c.war.yieldPercent(c,38)==100,"closed after agreement");
            int revision=c.fronts.events[D2].edition;c.fronts.gateChoice(c);
            expect(c.fronts.events[D2].edition==revision,"repeated gate settlement");
        }
        Campaign c=dry();choice(c,21,3,3);c.fronts.week(c);
        expect(c.war.yieldPercent(c,38)==80,"normal water shortage");
        choice(c,6,4,1);c.fronts.gateChoice(c);expect(c.war.yieldPercent(c,38)==90,"survey post");
        day(c,42);expect(c.war.yieldPercent(c,38)==90,"short leverage");
        day(c,43);expect(c.war.yieldPercent(c,38)==100,"long leverage");
        c=dry();c.fronts.week(c);day(c,11);choice(c,6,3,1);c.fronts.gateChoice(c);
        expect(c.war.yieldPercent(c,38)==100,"closed but still affecting output");
        choice(c,6,4,3);expect(water(c)==0,"burnt notes");
        c=world();choice(c,6,3,1);choice(c,6,4,3);
        c.fronts.gateChoice(c);
        expect(c.fronts.active(D2)&&c.fronts.waterUntil==29&&c.war.yieldPercent(c,38)==80,"forced closure");
        int issue=c.fronts.events[D2].edition;
        day(c,2);c.fronts.gateChoice(c);
        expect(c.fronts.waterUntil==29&&c.fronts.events[D2].edition==issue,"forced closure extended");
        choice(c,21,3,1);c.fronts.gateChoice(c);
        expect(!c.fronts.active(D2)&&c.fronts.events[D2].result==10&&c.war.yieldPercent(c,38)==100,"Isa opened");
        c=dry();c.fronts.week(c);day(c,10);issue=c.fronts.events[D2].edition;
        choice(c,21,3,3);choice(c,6,4,3);c.fronts.gateChoice(c);
        expect(!c.fronts.active(D2)&&c.fronts.events[D2].edition==issue&&c.fronts.waterUntil==52,"old event replay");
        c.fronts.deals[3].term=1;c.fronts.deals[3].day=c.day();c.fronts.gateChoice(c);
        expect(c.fronts.agreedWater(c)&&c.war.yieldPercent(c,38)==100,"shared well");
        c=world();choice(c,7,3,3);expect(!identified(c),"buried testimony");
        for(int i=1;i<=2;i++){
            choice(c,7,3,i);choice(c,7,4,i);
            expect(identified(c)&&FrontLines.notice(c,D1).contains("铜扣是新的")&&
                FrontLines.line(c,D1,2).contains("到家"),"returned rider "+i);
            choice(c,5,3,i);expect(votes(c)==2,"tide chart "+i);
        }
        day(c,8);visit(c,44);c.fronts.week(c);
        expect(option(c,BASE+D1,3).blocked().equals("村里都听过那句口信"),"public accusation");
    }
    private static void grain() throws ReflectiveOperationException{
        Campaign c=world();visit(c,28);c.war.nations[4].food=10;choice(c,4,2,1);
        c.fronts.week(c);expect(!c.fronts.ninth&&c.fronts.active(C2),"inspection opened store");
        visit(c,25);expect(!option(c,BASE+C2,5).available(),"opened in archive");
        visit(c,24);var opening=option(c,BASE+C2,5);
        c.sites.get(24).faction=5;
        expect(!option(c,BASE+C2,5).available(),"lost visible granary");
        send(c,BASE+C2,opening);
        expect(!c.fronts.ninth,"stale grant");
        c.sites.get(24).faction=4;
        int town=c.war.loyalty(24),archive=c.war.loyalty(25);
        send(c,BASE+C2,opening);send(c,BASE+C2,opening);
        expect(c.fronts.ninth&&!c.fronts.active(C2)&&c.war.nations[4].food==40&&
            c.war.loyalty(24)==town+10&&c.war.loyalty(25)==archive&&!c.fronts.ninth(c),"wrong stock or loyalty");
        c=world();int stock=c.war.nations[4].food;town=c.war.loyalty(24);
        expect(c.fronts.takeStore(c)&&!c.fronts.ninth(c)&&!c.fronts.takeStore(c)&&
            c.war.nations[4].food==stock&&c.war.loyalty(24)==town,"private supplies treated as relief");
        c=world();visit(c,28);c.war.nations[4].food=10;c.cargo[0]=100;c.tales.companion=4;
        c.tales.links[4].phase=Tales.FRIEND;
        var keeper=choice(c,4,1,1);c.fronts.week(c);
        send(c,BASE+C2,option(c,BASE+C2,2));send(c,BASE+C2,option(c,BASE+C2,2));
        expect(keeper.warnings==1,"sale warning count "+keeper.warnings);
    }
    private static void bell() throws ReflectiveOperationException{
        for(int site:new int[]{15,22})for(int kind:new int[]{0,1,2}){
            Campaign c=world();visit(c,site);
            if(kind==1)c.tales.links[3].outcome=Tales.PUBLIC;
            if(kind==2)choice(c,3,4,1);
            int morale=c.war.morale(site);
            c.fronts.besieged(c,site,1);
            boolean rang=site==15&&kind==2;
            expect(c.war.morale(site)==morale+(site!=15?0:kind==1?8:rang?15:0),"morale "+site);
            expect(c.war.warned(c,site)==rang,"unearned warning "+site);
            var page=Council.page(c,BASE+B2);
            expect(page.title().equals(rang?"警钟":"无声的警钟")&&
                String.join("",page.lines()).contains("又连响三声")==rang,"bell title "+site);
            send(c,BASE+B2,option(c,BASE+B2,1));
            expect(c.mission.initial(c)==(site!=15?0:kind==1?3:rang?5:0)&&c.mission.title().equals(page.title()),"awake "+site);
        }
    }
    public static void main(String[] args) throws ReflectiveOperationException{
        readings();defaults();interpreter();substitutes();attributions();rulers();succession();waterAndRiders();grain();bell();
        System.out.println("Front return checks passed "+checks);
    }
}
