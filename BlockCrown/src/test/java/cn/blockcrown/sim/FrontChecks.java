package cn.blockcrown.sim;

import java.util.Arrays;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.FrontEvents.*;
import static cn.blockcrown.sim.FrontTreaties.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** Run independently with the same pure simulation class path as RuleChecks.
 * Arrange the geography, ranks, resources and dates. Every player action uses
 * a displayed, server-validated ticket or the actual field mission callback. */
public final class FrontChecks {
    private static int checks;
    private static void check(boolean value,String reason){
        checks++;
        if(!value)throw new AssertionError(reason);
    }
    private static Campaign world(){
        Campaign c=new Campaign();
        c.seed=c.random=143748L;
        Realm.populate(c);Dominion.init(c);
        for(var p:c.parties)p.readyAt=1000*PER_DAY;
        c.gold=6000;c.cargo[0]=110;c.cargo[1]=180;
        at(c,0);
        return c;
    }
    private static void at(Campaign c,int id){
        var s=c.sites.get(id);
        c.here=id;c.x=s.x;c.y=s.y;
    }
    private static void serve(Campaign c,int side,int rank){
        c.career.realm=side;c.career.rank=rank;
    }
    private static void date(Campaign c,int day){
        c.time=(day-1)*PER_DAY+190;
        c.fronts.expire(c);
    }
    private static void week(Campaign c,int w){
        date(c,1+(w-1)*7);
        c.fronts.week(c);
    }
    private static Stories.Option option(Campaign c,int n,int act){
        var sheet=Council.page(c,BASE+n);
        for(var o:sheet.options())if((o.packet()&31)==act)return o;
        throw new AssertionError("missing "+n+"/"+act+" at "+c.here+" day "+c.day()+" "+Arrays.toString(sheet.options()));
    }
    private static void pick(Campaign c,int n,int act){
        Stories.Option o=option(c,n,act);
        check(o.available(),"locked "+n+"/"+act+" "+o.blocked());
        int before=c.fronts.events[n].edition;
        c.command("council",BASE+n,o.packet());
        int rev=c.fronts.events[n].edition;
        check(rev>before,"unchanged "+n+"/"+act);
        int cash=c.gold,merit=c.career.merit;
        c.command("council",BASE+n,o.packet());
        check(c.fronts.events[n].edition==rev&&cash==c.gold&&merit==c.career.merit,"replayed ticket "+n+"/"+act);
        check(c.fronts.valid(c),"invalid after "+n+"/"+act);
    }
    private static void windows(){
        Campaign c=world();
        check(Council.entries(c,0).size()>=4&&!c.fronts.attention(c),"opening front rows");
        week(c,1);
        check(!c.fronts.active(A2),"player capacity is not the standing watch");
        week(c,2);
        check(c.fronts.active(A1)&&c.fronts.active(D1),"delayed arrival window");
        date(c,14);at(c,9);
        var o=option(c,A1,1);
        at(c,0);c.command("council",BASE+A1,o.packet());
        check(c.fronts.active(A1)&&!c.compact.witnessed(0),"remote ticket");
        at(c,9);date(c,15);c.command("council",BASE+A1,o.packet());
        check(!c.fronts.active(A1)&&!c.compact.witnessed(0)&&c.war.relation(0,2)==-60,"seventh day closed");
        date(c,15);c.fronts.week(c);c.fronts.week(c);
        check(c.war.relation(0,2)==-60&&c.fronts.active(B1)&&c.fronts.active(C1),"single default");
        check(c.fronts.page(c,99)==null&&c.fronts.page(c,116)==null,"invalid ids");
        for(int id:new int[]{-1,99,116,199,Integer.MAX_VALUE})c.fronts.choose(c,id,Integer.MAX_VALUE);
        c=world();at(c,9);week(c,2);pick(c,A1,1);
        check(c.compact.witnessed(0)&&c.audience.bonds[1].trust>0&&c.war.nations[0].discord==28,"sample");
        c=world();at(c,23);week(c,3);int money=c.gold;
        pick(c,B1,3);
        check(c.gold==money+S&&c.compact.profit==1,"bribe");
        c.renown=39;date(c,70);check(c.renown==39,"premature disclosure");
        date(c,71);date(c,72);check(c.renown==31,"late disclosure once");
        c=world();at(c,44);week(c,2);pick(c,D1,2);
        check(c.compact.witnessed(3)&&c.renown==4,"surviving herder");
        c=world();at(c,12);week(c,2);c.war.nations[0].wear=40;c.war.nations[0].discord=45;
        int men=c.war.armed(c,0);
        week(c,9);date(c,64);
        check(c.war.nations[0].food==110&&c.war.armed(c,0)<men,"harvest");
    }
    private static Campaign treatyWorld(int f,int score,int wear){
        Campaign c=world();
        c.war.nations[a(f)].wear=c.war.nations[b(f)].wear=wear;
        c.war.points(a(f),b(f),score);at(c,land(f));
        c.fronts.petition(c,a(f));
        check(c.fronts.active(treaty(f)),"no meeting "+f);
        return c;
    }
    private static void defaults(){
        int[][] cases={
            {0,19,60,1},{0,20,60,2},{0,-20,60,2},
            {1,14,60,1},{1,15,60,2},{1,-15,60,3},
            {2,25,65,1},{2,25,60,3},{2,24,60,2},
            {3,-25,60,3},{3,24,60,2}
        };
        for(int[] row:cases){
            int f=row[0];
            Campaign c=treatyWorld(f,row[1],row[2]);
            date(c,7);check(!c.fronts.signed(f),"early treaty");
            date(c,8);
            check(c.fronts.deals[f].term==row[3]&&!c.domain.hostile(a(f),b(f)),"treaty "+Arrays.toString(row));
            check(c.war.truce(a(f),b(f))==120,"sixteen weeks");
            int rep=c.war.relation(a(f),b(f));
            date(c,8);check(c.war.relation(a(f),b(f))==rep,"paid twice");
        }
        for(int f=0;f<4;f++){
            int score=f==1?20:f==3?30:25;
            Campaign c=treatyWorld(f,score,60);
            check(!option(c,treaty(f),1).available(),"commoner spoke as delegate");
            c.compact.testimony(c,f);pick(c,treaty(f),4);date(c,8);
            check(c.fronts.deals[f].term==1,"testimony did not change treaty "+f);
        }
        Campaign c=treatyWorld(0,0,10);
        date(c,8);check(!c.fronts.signed(0)&&c.domain.hostile(0,2),"one side rejected");
        c.fronts.petition(c,0);date(c,35);check(!c.fronts.active(A4),"cooldown");
        date(c,36);check(c.fronts.active(A4),"retry");
    }
    private static void offer(){
        Campaign c=treatyWorld(0,0,60);
        c.war.relate(0,2,50);c.renown=20;
        int gold=c.gold;
        pick(c,A4,1);pick(c,A4,5);pick(c,A4,7);
        var form=option(c,A4,9);
        c.gold=S;
        c.command("council",BASE+A4,form.packet());
        check(c.gold==S&&!c.fronts.signed(0),"changed funds after price quote");
        c.gold=gold;
        pick(c,A4,9);
        check(c.gold==gold-S*2-S/2&&c.fronts.signed(0),"gift and compensation");
        c=treatyWorld(1,0,10);c.renown=60;
        pick(c,B4,2);pick(c,B4,9);
        check(!option(c,B4,2).available()&&option(c,B4,1).available(),"same proposal twice");
        c=treatyWorld(3,0,10);
        c.war.burn(c,40,14);date(c,2);at(c,44);
        check(Council.page(c,BASE+D4).place()==44,"burned venue");
        c.war.burn(c,44,14);date(c,3);
        check(Council.page(c,BASE+D4).place()==Council.CAPITAL[7],"capital fallback");
    }
    private static void proof(Campaign c,int f){
        c.compact.trace(a(f),1);c.compact.trace(b(f),2);
        check(c.compact.publish(c,f)&&!c.compact.publish(c,f),"duplicate publication");
    }
    private static void witness(){
        Campaign c=world();at(c,25);c.renown=40;week(c,3);
        int gold=c.gold;pick(c,C1,1);
        check(c.gold==gold-S/2&&!c.compact.witnessed(2),"testimony confused with page");
        at(c,31);pick(c,C1,4);
        check(c.compact.witnessed(2)&&!c.fronts.publicStamp&&c.compact.weight(2)==1,"private seal");
        c.war.nations[4].wear=c.war.nations[5].wear=60;week(c,4);at(c,28);pick(c,C4,4);
        date(c,29);check(c.fronts.deals[2].term==1,"free witness path");
        c=world();c.tales.links[4].outcome=Tales.PUBLIC;at(c,25);week(c,3);
        gold=c.gold;pick(c,C1,1);check(c.gold==gold,"old household key");
        serve(c,5,3);at(c,31);c.audience.bonds[11].trust=8;pick(c,C1,3);
        check(c.fronts.publicStamp&&c.war.nations[5].discord==32,"public seal");
        c=world();at(c,9);c.war.points(0,2,31);proof(c,0);
        check(!c.domain.hostile(0,2)&&c.war.score(0,2)==31&&option(c,A4,1).available(),"public hearing");
        date(c,8);date(c,29);
        c.war.day(c);
        check(c.domain.hostile(0,2)&&!c.fronts.signed(0)&&!c.compact.publish(c,0),"temporary pause expired");
        c=treatyWorld(0,22,60);date(c,8);
        int until=c.war.truce(0,2),wear=c.war.nations[2].wear;
        proof(c,0);check(c.fronts.signed(0)&&c.fronts.active(A4)&&c.war.nations[2].wear==wear,"old deal not respected");
        date(c,36);
        check(c.fronts.deals[0].term==2&&c.war.truce(0,2)==until&&c.compact.broken==0,"review failure");
        c=treatyWorld(0,0,60);date(c,8);until=c.war.truce(0,2);proof(c,0);
        check(c.war.truce(0,2)==until+112&&!c.fronts.active(A4),"best treaty extension");
    }
    private static void hunger(){
        Campaign c=world();c.war.nations[4].food=10;at(c,28);week(c,1);
        pick(c,C2,6);date(c,8);
        check(c.fronts.active(C2),"accepted haul still expired");
        int gold=c.gold;pick(c,C2,2);check(c.message.contains("婚戒"),"first sale");
        pick(c,C2,8);check(c.message.contains("粮又卖出去"),"repeat sale");
        pick(c,C2,1);check(c.message.contains("又到了一车"),"repeat relief");
        pick(c,C2,7);check(c.message.contains("总算短了"),"relief completed");
        check(!c.fronts.active(C2)&&c.fronts.batches==4&&c.war.nations[4].food==30,"bread and wheat");
        check(c.compact.profit==1&&c.compact.standing[4]==-5&&c.gold==gold+2*S&&c.renown==6,"multiple sales");
        date(c,15);check(c.war.nations[4].wear==10,"ration applied twice");
        c=world();c.war.nations[4].food=10;at(c,28);week(c,1);
        pick(c,C2,1);date(c,15);
        check(c.war.nations[4].discord==35&&c.renown==3&&c.war.nations[4].food==15,"missed shipment");
        c=world();c.war.nations[4].food=22;at(c,28);week(c,1);
        check(c.fronts.ninth(c)&&!c.fronts.ninth(c)&&c.war.nations[4].food==52&&c.fronts.witness
            &&!c.compact.witnessed(2)&&!c.fronts.active(C2),"duplicate grain");
        c=world();c.war.nations[5].wear=30;
        int openingStock=c.war.nations[4].food;
        week(c,1);date(c,8);
        check(c.fronts.blockade==6,"blockade");
        for(int i=2;i<=8;i++)week(c,i);
        check(c.fronts.blockade==0&&c.war.nations[4].food==openingStock-30&&c.war.nations[4].wear>=22,"six weeks");
    }
    private static Campaign live(int n,int act){
        Campaign c=world();
        c.troops[0]=12;
        switch(n){
            case A2->{serve(c,0,5);at(c,9);c.fronts.besieged(c,9,0);}
            case B2->{at(c,15);c.fronts.besieged(c,15,1);}
            case B3->{
                serve(c,3,5);at(c,23);
                var p=Dominion.lord(c,7);
                p.x=c.x;p.y=c.y;p.readyAt=0;
                c.war.nations[3].discord=40;week(c,1);
            }
            case D2->{serve(c,7,3);at(c,40);c.war.points(6,7,-1);week(c,1);}
            case D3->{serve(c,7,3);at(c,42);c.war.nations[7].wear=40;week(c,1);}
        }
        pick(c,n,act);
        return c;
    }
    private static void battles(){
        for(int[] pair:new int[][]{{A2,1},{A2,2},{B2,1},{B3,1},{B3,2},{B3,3},{D2,1},{D2,2},{D3,1}}){
            int n=pair[0],act=pair[1];
            for(int outcome=-2;outcome<=2;outcome++){
                Campaign c=live(n,act);
                var m=c.mission;
                check(m.active()&&m.valid(c)&&m.type==FrontBattle.type(n,act)&&c.fronts.mission==n,"mission "+n+"/"+act);
                if(outcome==-2)c.command("withdraw",m.serial,m.type);
                else m.settle(c,outcome,outcome==1?1:0,n==D2,new int[4],0);
                check(!m.active()&&c.fronts.mission==-1&&c.encounter==-1&&c.fronts.valid(c),"stuck battle "+n);
                int edition=c.fronts.events[n].edition;
                m.settle(c,2,12,true,new int[4],0);c.fronts.result(c,m,2,12,true);
                check(c.fronts.events[n].edition==edition,"double battlefield settlement");
                if(n==A2&&act==2)check(c.career.merit==(outcome==2?10:outcome==1?5:0),"oil piles");
                if(outcome==-1)check(m.convalescent(c),"wound");
                if(n==D3&&outcome==2){pick(c,D3,2);pick(c,D3,6);check(c.fronts.ropes()==7,"combined influence");}
            }
            Campaign commanded=live(n,act+16);
            check(commanded.fronts.mission<0&&!commanded.mission.active(),"command created a live battle");
        }
        Campaign c=world();
        for(int i=1;i<=3;i++)week(c,i);
        c.domain.war(6,7,false);
        for(int i=4;i<=6;i++)week(c,i);
        c.domain.war(6,7,true);week(c,7);week(c,8);
        check(!c.fronts.active(D3),"peace counted as a losing week");
        week(c,9);check(c.fronts.active(D3),"six weeks without gains");
    }
    private static Event open(Campaign c,int n,int place,int side){
        at(c,place);
        Event e=new Event();
        e.day=e.known=c.day();e.until=e.day+7;e.site=place;e.side=side;e.edition=1;
        c.fronts.events[n]=e;
        return e;
    }
    private static java.util.List<String> news(Campaign c){
        var entries=new java.util.ArrayList<Council.Entry>();
        var values=new java.util.ArrayList<String>();
        var mail=c.compact.bulletins;
        mail.list(c,entries);
        for(var entry:entries)values.add(mail.page(c,entry.id()).lines()[0]);
        return values;
    }
    private static void results(){
        int seen=0;
        for(int seed=0;seed<64&&seen!=15;seed++)for(int act=0;act<=1;act++){
            Campaign c=world();c.seed=seed;open(c,B3,23,3);
            FrontBattle.lion(c,act,false,0);
            boolean caught=c.compact.detained(7)==Compact.PRISON;
            String line=news(c).get(0);
            check(caught==c.compact.absent(c,7),"expiry");
            check(line.contains(act==0?caught?"人没跟着回来":"退了回来":"倒靴子")&&
                (act==0||line.contains("被对面押走")==caught),"lion "+line);
            seen|=1<<(2*act+(caught?1:0));
        }
        check(seen==15,"all crossing outcomes");
        var edition=SignedEdition.read("FrontLines","FrontBattle");
        for(int act:new int[]{0,2,4}){
            Campaign c=world();open(c,B3,23,3);serve(c,3,7);
            FrontBattle.lion(c,act,true,0);
            String report=switch(act){
                case 0->edition.slot(12988,"FrontLines","string","格兰打赢了，回城时满街都在喊老狮。有人把锅端到街上，见人就盛。");
                case 2->edition.text("FrontBattle","渡口丢过一阵，旗也倒在水里。格兰从对岸杀回来，又夺了回去。");
                default->edition.text("FrontBattle","格兰带人上了岸，经过时看了你一眼：“你不让，我也过得来。”");
            };
            check(news(c).get(0).contains(report),"battle and private objective "+act);
        }
        Campaign c=world();at(c,9);c.fronts.besieged(c,9,0);
        int ticket=option(c,A2,1).packet();
        c.war.peace(c,0,2,30);c.command("council",BASE+A2,ticket);
        check(!c.mission.active()&&!option(c,A2,1).available(),"late rescue still launches");
        c.fronts.expire(c);
        check(!c.war.burned(c,9)&&!c.fronts.active(A2)&&news(c).get(0).contains("一根也没少"),"fire after truce");
        c=world();open(c,A2,9,2);FrontBattle.resolve(c,A2,1,1,2,false);
        check(c.message.contains("救出来几个"),"limited rescue");
        c=world();open(c,D2,40,6);FrontBattle.resolve(c,D2,1,2,3,true);
        check(c.message.contains("剩下的水")&&news(c).stream().noneMatch(s->s.contains("水囊破了")),"water reported broken");
        c=world();open(c,D3,42,7);serve(c,7,5);
        pick(c,D3,4);check(c.message.contains("老人收下"),"first gift");
        pick(c,D3,4);check(c.message.contains("另一位老人"),"second gift");
        c=world();open(c,D1,40,7);c.war.peace(c,6,7,28);c.compact.detain(c,14,6,7);
        FrontActions.automatic(c,D1);
        check(news(c).get(0).startsWith("停战")&&!news(c).get(0).contains("托岚"),"saddle on truce");
        c=world();c.renown=40;at(c,23);c.fronts.bribe=c.day();c.fronts.expire(c);
        check(c.renown==40&&news(c).get(0).contains("念到你时"),"renown changes names");
    }
    private static void continuedTalks(){
        for(int f=0;f<4;f++){
            Campaign c=treatyWorld(f,0,0);c.renown=70;
            int n=treaty(f);c.war.relate(a(f),b(f),-100);
            pick(c,n,2);pick(c,n,9);
            boolean available=false;
            for(var o:Council.page(c,BASE+n).options())if((o.packet()&31)<=3&&o.available())available=true;
            check(c.fronts.active(n)&&!option(c,n,2).available()&&c.message.equals(FrontLines.refusal(f,available)),
                "proposal mistaken for adjournment "+f+" "+c.message);
            if(!available)continue;
            if(f==1){
                pick(c,B4,3);pick(c,B4,9);
                check(c.message.contains("换一条")&&option(c,B4,1).available(),"final alternative");
                c.war.relate(1,3,200);c.war.nations[1].wear=c.war.nations[3].wear=95;
                pick(c,B4,1);pick(c,B4,9);
                check(c.fronts.signed(1)&&!c.fronts.active(B4)&&c.fronts.deals[1].term==1,"two refusals then signature");
            }
        }
        Campaign c=treatyWorld(1,0,0);c.renown=70;c.war.relate(1,3,-100);
        for(int act:new int[]{2,1,3}){pick(c,B4,act);pick(c,B4,9);}
        check(c.message.contains("人还没走")&&c.fronts.active(B4),"still sitting with no drafts");
        date(c,8);check(!c.fronts.active(B4)&&news(c).get(0).equals(FrontLines.line(B4,4)),"adjournment");
        c=treatyWorld(1,0,0);c.renown=70;c.war.burn(c,23,10);date(c,2);at(c,19);
        check(Council.page(c,BASE+B4).lines()[0].contains(c.sites.get(19).name),"relocated hall");
        pick(c,B4,2);pick(c,B4,5);int vote=option(c,B4,9).packet(),gold=c.gold;
        c.compact.congress.treaty(c);c.command("council",BASE+B4,vote);
        check(!c.fronts.active(B4)&&!c.fronts.signed(1)&&c.fronts.deals[1].aidA==0&&c.gold==gold&&
            news(c).stream().anyMatch(s->s.contains("这边的会也就散了")),"pact did not dismiss draft");
        var edition=SignedEdition.read("FrontReturn");
        check(FrontReturn.opening(1,1).equals(edition.slot(13272,"FrontReturn","string",
            "沉在河底的铁链又给捞了上来。船夫一看就明白，什么也没问，把船掉了头。")),"recovered chain");
        check(FrontReturn.opening(1,2).equals(edition.text("FrontReturn","河上的绞盘又响了。船夫一听就明白，什么也没问，把船掉了头。")),"winch");
        check(FrontReturn.opening(2,3).equals(edition.text("FrontReturn","上回那份契约早烧成了灰。两国又各拿出一本账，厚薄还是差一指。")),"burned contract");
        check(FrontReturn.opening(3,2).equals(edition.text("FrontReturn","盖了印的皮纸还在牧人手里，可羊群走到界上，又被赶了回来。")),"flocks");
        check(FrontReturn.opening(3,3).equals(edition.text("FrontReturn","赭岩驿的井边又站了兵。来打水的人得先说自己是哪边的。")),"well");
    }
    private static void absences(){
        for(int[] row:new int[][]{{A1,1,1,9},{A1,2,5,9},{B1,1,2,23},{B1,2,7,23},{A3,3,1,12}}){
            int n=row[0],act=row[1],hero=row[2];
            Campaign c=world();serve(c,0,7);Event e=open(c,n,row[3],0);
            int ticket=option(c,n,act).packet();c.compact.detain(c,hero,4,14);
            c.command("council",BASE+n,ticket);
            check(e.open()&&e.edition==1&&option(c,n,act).blocked().contains("不在"),"absent recipient "+n+"/"+act);
            if(n==A1&&act==1||n==A3)continue;
            c=world();open(c,n,row[3],0);pick(c,n,act);
            at(c,Dominion.SEATS[hero]);c.audience.bonds[hero].trust=8;
            pick(c,n,30);check(c.message.equals(FrontLines.rubbing(hero))&&c.compact.witnessed(n/4),"unclear copy "+hero);
        }
        Campaign c=world();open(c,A3,12,0);serve(c,0,7);c.compact.detain(c,0,4,28);
        var page=Council.page(c,BASE+A3);
        check(page.lines()[0].contains("陛下")&&!page.lines()[1].contains("芮娜"),"double request");
        pick(c,A3,3);check(c.message.contains("你在田册上盖了印"),"king submits to self");
        c=world();open(c,B2,15,3);serve(c,3,7);
        check(option(c,B2,2).label().equals("下令停止熔钟"),"king suggests to self");
        pick(c,B2,2);check(c.message.contains("你下了令"),"wrong heir");
        int[][] variants={{A2,8,5},{A3,3,0},{A4,3,5},{B2,5,6},{B2,6,6},{C1,3,11},{C1,4,11},{C2,8,9},{D1,4,14},{D2,10,13},{D3,7,15}};
        String[] words={"守林人","书记","老头","批文","上头","学徒","学徒","守仓的兵","营里的人","闸房","守帐的老人"};
        for(int i=0;i<variants.length;i++){
            c=world();int[] row=variants[i];c.compact.detain(c,row[2],4,28);
            check(FrontLines.line(c,row[0],row[1]).contains(words[i]),"missing substitute "+i);
        }
    }
    private static void saves() throws ReflectiveOperationException{
        try{
            Class<?> gson=Class.forName("com.google.gson.Gson");
            var codec=gson.getConstructor().newInstance();
            var write=gson.getMethod("toJson",Object.class);
            var read=gson.getMethod("fromJson",String.class,Class.class);
            Campaign c=treatyWorld(0,0,60);c.renown=60;pick(c,A4,1);pick(c,A4,5);
            String data=(String)write.invoke(codec,c);
            Campaign copy=(Campaign)read.invoke(codec,data,Campaign.class);
            check(copy.fronts.valid(copy)&&copy.fronts.deals[0].aidA==1,"draft save");
            pick(c,A4,7);pick(copy,A4,7);date(c,8);date(copy,8);
            check(write.invoke(codec,c).equals(write.invoke(codec,copy)),"reloaded outcome differed");
            Campaign field=live(A2,2);
            Campaign restored=(Campaign)read.invoke(codec,write.invoke(codec,field),Campaign.class);
            restored.mission.settle(restored,2,3,false,new int[4],0);
            check(restored.career.merit==10&&restored.fronts.valid(restored),"field save");
        }catch(ClassNotFoundException absent){
            System.out.println("Front saves skipped (Gson unavailable)");
        }
    }
    public static void main(String[] args) throws ReflectiveOperationException{
        results();continuedTalks();absences();
        windows();defaults();offer();witness();hunger();battles();saves();
        System.out.println("Front checks passed "+checks);
    }
}
