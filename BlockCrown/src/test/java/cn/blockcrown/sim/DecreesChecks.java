package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.util.Arrays;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Decrees.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.MusterRoll.BANNER;
import static cn.blockcrown.sim.MusterRoll.CROWNED;
import static cn.blockcrown.sim.WarCouncil.S;

/** Court, commons and succession. Campaign fixtures can arrange an office,
 * a fief or an army. The laws, warrants, replies and stones are earned through
 * the same pages and commands as a player. No private ledger state is injected. */
public final class DecreesChecks {
    private static final int INDEX=490,LOCAL=491,STONE=500,HALL=650,ROYAL_SEAT=668;
    private static int checks,reloads,decisions;
    private static String current;
    private static Method read,write;
    private static Object gson;
    private static void check(boolean ok,String hint){
        checks++;
        if(!ok)throw new AssertionError(current+" · "+hint);
    }
    private static void codec()throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();
            read=type.getMethod("fromJson",String.class,Class.class);
            write=type.getMethod("toJson",Object.class);
        }catch(ClassNotFoundException missing){
            System.out.println("Decrees save checks skipped (Gson unavailable)");
        }
    }
    private static String json(Campaign c){
        try{return (String)write.invoke(gson,c);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Campaign reload(Campaign c){
        if(gson==null)return c;
        try{
            String before=json(c);
            Campaign copy=(Campaign)read.invoke(gson,before,Campaign.class);
            check(copy.compact.valid(copy)&&copy.roll.valid(copy)&&copy.stories.valid(copy),"invalid ledger");
            check(json(copy).equals(before),"read changed state");
            reloads++;
            return copy;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Campaign fresh(){return Campaign.create(143748L);}
    private static Decrees d(Campaign c){return c.compact.decrees;}
    private static WarCouncil.Nation n(Campaign c){return c.war.nations[CROWN];}
    private static void visit(Campaign c,int site){
        var p=Realm.PLACES[site];
        c.setFoot(p.bx(),p.bz(),true);
        check(c.here==site,"arrival "+site);
    }
    private static void office(Campaign c,int side,int rank){
        c.career.rank=rank;c.career.realm=c.gear.color=side;c.career.patron=side==CROWN?-1:KING[side];
    }
    private static void days(Campaign c,int amount){
        // Advance the royal calendar only. Finance and field AI have their own
        // integration tests below and must not start unrelated wars here.
        for(int i=0;i<amount;i++){c.time+=PER_DAY;d(c).day(c);}
        check(d(c).valid(c),"invalid on day "+c.day());
    }
    private static String words(Campaign c,int id){
        var p=page(c,id);
        return p==null?"":p.title()+p.subtitle()+String.join("",p.lines());
    }
    private static Stories.Option find(Campaign c,int id,int act){
        var p=page(c,id);
        if(p!=null)for(var o:p.options())if((o.packet()&31)==act)return o;
        return null;
    }
    private static Stories.Option option(Campaign c,int id,int act){
        var o=find(c,id,act);
        check(o!=null,"missing "+id+"/"+act+" · "+words(c,id));
        return o;
    }
    private static void blocked(Campaign c,int id,int act){
        var o=option(c,id,act);
        check(!o.available()&&!o.blocked().isBlank(),"unblocked "+id+"/"+act);
        int gold=c.gold,rank=c.career.rank;
        c.command("council",id,o.packet());
        check(c.gold==gold&&c.career.rank==rank,"blocked action changed finances");
    }
    private static void stale(Campaign c,int id,Stories.Option o){
        String before=gson==null?null:json(c);
        int gold=c.gold,renown=c.renown,rank=c.career.rank;
        c.command("council",id,o.packet());
        check(c.gold==gold&&c.renown==renown&&c.career.rank==rank&&
            (before==null||before.equals(json(c))),"stale "+id+"/"+o.label());
    }
    private static void sign(Campaign c,int id,int act){
        var o=option(c,id,act);
        check(o.available(),"locked "+id+"/"+o.label()+" · "+o.blocked());
        c.command("council",id,o.packet());decisions++;
        stale(c,id,o);
        check(d(c).valid(c),"invalid after "+id+"/"+o.label());
    }
    private static void rebel(Campaign c){
        office(c,0,2);
        c.sites.get(0).lord=HOLDER;c.sites.get(1).lord=HOLDER;
        c.command("rebel",0,0);sign(c,BANNER,2);
        check(c.career.realm==CROWN&&c.career.rank==2&&c.domain.lands(c,CROWN)==2,"rebel holdings");
        check(c.career.rebel()&&c.career.allegiance(c).equals("义军")&&
              page(c,MusterRoll.SERVICE).subtitle().equals("义军首领"),"uncrowned army shown as a kingdom");
        check(page(c,LAW)==null&&page(c,ROYAL)==null&&d(c).old==0,"early royal powers");
    }
    private static void established(Campaign c,int path){
        int flags=c.domain.lands(c,CROWN);
        check(c.career.realm==CROWN&&c.career.rank==7&&d(c).route==path,"wrong succession "+path);
        check(!c.career.rebel()&&c.career.allegiance(c).equals(d(c).name()),"unrecognized crown");
        check(d(c).succeeded()==(path==4||path==5)&&d(c).sealed()==d(c).succeeded(),"seal and original seats");
        int delegates=c.compact.congress.assembly.delegates(c);
        if(d(c).succeeded())check((delegates&1<<CROWN)!=0&&(delegates&1<<d(c).inherited)==0,"successor seat");
        else check((delegates&1<<CROWN)==0,"new country cannot bypass the ninth seal");
        check(c.gear.color==CROWN&&page(c,FOUND)==null&&d(c).seat(c)>=0,"court and colors");
        check(flags>0&&flags==d(c).origins()&&d(c).foundingSite(d(c).seat(c)),"original territory");
        check(entries(c,1).stream().anyMatch(e->e.id()==ROYAL),"no royal report");
        check(entries(c,2).stream().anyMatch(e->e.id()==CROWNED),"no coronation");
        check(page(c,CROWNED).options().length==3,"coronation not selectable");
    }
    private static Campaign independent(){
        Campaign c=fresh();rebel(c);
        c.gold=2400;c.renown=60;
        sign(c,FOUND,1);established(c,1);
        return c;
    }
    private static void independence(){
        current="break and found";
        Campaign c=fresh();
        check(c.career.rank==0&&c.career.realm==FREE&&page(c,ROYAL)==null,"new campaign");
        c.command("crown",0,0);
        String notices=words(c,FOUND);
        check(notices.contains("城镇")&&notices.contains("村庄")&&notices.contains("抄本"),"missing gaps");
        for(int a=1;a<=4;a++)blocked(c,FOUND,a);
        sign(c,FOUND,5);
        int troops=c.count(),guards=c.sites.get(1).guards();
        c.war.peace(c,0,CROWN,5);
        rebel(c);check(!c.domain.hostile(0,CROWN),"broke a truce");
        c.renown=39;c.gold=1200;blocked(c,FOUND,1);
        c.renown=40;c.gold=1199;blocked(c,FOUND,1);
        c.gold=1200;check(option(c,FOUND,1).available(),"wealth alternative");
        c.renown=60;c.gold=28*c.wages()-1;blocked(c,FOUND,1);
        c.gold++;
        for(int id:new int[]{0,1})Arrays.fill(c.sites.get(id).stock,0);
        c.cargo[0]=c.dailyFood()*28-1;blocked(c,FOUND,1);
        c.sites.get(0).stock[1]=1;
        check(option(c,FOUND,1).available(),"bread plus local grain");
        int silver=c.gold;sign(c,FOUND,1);established(c,1);
        check(c.count()==troops&&c.sites.get(1).guards()==guards&&c.gold==silver,"invented troops or fee");
        check(c.war.goal(0,CROWN)==d(c).seat(c)&&!c.domain.hostile(0,CROWN),"suppression objective");
        c=reload(c);days(c,4);check(!c.domain.hostile(0,CROWN),"early suppression");
        days(c,1);check(c.domain.hostile(0,CROWN),"no suppression");
        c.war.peace(c,0,CROWN,112);days(c,1);check(!c.domain.hostile(0,CROWN),"second declaration");
        int power=n(c).authority;blocked(c,CROWNED,2);sign(c,CROWNED,1);
        check(n(c).authority==power+10,"self coronation");

        current="published copies";
        c=fresh();c.gold=1600;c.renown=60;
        c.sites.get(0).lord=HOLDER;c.sites.get(1).lord=HOLDER;
        for(int i=0;i<4;i++)c.compact.copy(i);
        for(int i=0;i<3;i++)sign(c,410+i,1);
        blocked(c,FOUND,1);sign(c,413,1);sign(c,FOUND,1);established(c,3);
        check(c.compact.revealed()==4,"missing copies");
        int care=c.compact.care;sign(c,CROWNED,3);
        check(c.compact.care==care+1,"coronation on the roll");

        current="abandoned fief";
        c=fresh();office(c,0,6);
        c.gold=2000;c.renown=60;
        for(int i:new int[]{0,1,12})c.sites.get(i).lord=HOLDER;
        c.career.grant=12;blocked(c,FOUND,1);
        c.domain.conquer(c,12,2,4,3);
        sign(c,FOUND,1);established(c,2);
    }
    private static void story(Campaign c,int k,int choice){
        for(var o:c.stories.page(c,k).options())if((o.packet()&31)==choice){
            check(o.available(),"story blocked "+o.blocked());
            c.command("story",k,o.packet());return;
        }
        throw new AssertionError(current+" · missing personal choice "+choice+" "+c.stories.page(c,k).guide());
    }
    private static void hours(Campaign c,int count){
        for(int i=0;i<count*PER_HOUR;i++){c.time++;c.stories.tick(c);}
    }
    private static Campaign inheritanceOpening(boolean willing){
        current=willing?"succession":"seizure";
        Campaign c=fresh();
        int side=willing?5:0,hero=willing?10:1,k=8+hero,capital=CAPITAL[side];
        office(c,side,5);
        c.audience.bonds[hero].trust=16;c.morale=70;
        visit(c,capital);blocked(c,FOUND,willing?2:3);
        if(willing){
            story(c,k,3);visit(c,33);story(c,k,10);hours(c,6);
            visit(c,32);story(c,k,2);visit(c,30);story(c,k,10);hours(c,6);
            story(c,k,1);visit(c,31);story(c,k,10);
            c.compact.broken++;blocked(c,FOUND,2);c.compact.broken--;
        }else{
            visit(c,12);story(c,k,2);hours(c,8);story(c,k,10);hours(c,6);
            story(c,k,2);visit(c,1);story(c,k,10);hours(c,6);
            visit(c,12);story(c,k,1);visit(c,1);story(c,k,10);
            c.morale=69;blocked(c,FOUND,3);c.morale=70;
            visit(c,0);blocked(c,FOUND,3);visit(c,1);
        }
        check(c.stories.stage(k)==3,"unfinished prerequisite");
        return c;
    }
    private static void inheritedAccounts(boolean willing){
        Campaign c=inheritanceOpening(willing);
        int side=c.career.realm,king=KING[side],general=GENERAL[side];
        int kingPage=Relations.HALL+king,generalPage=Relations.HALL+general;
        c.renown=20;c.compact.suspicion[side]=0;
        c.war.nations[side].treasury=1200;
        int treasury=c.war.nations[side].treasury+n(c).treasury;
        // Both offices grant credit, both require a personal delivery.
        // Only the general will still be serving after the change of crown.
        for(int id:new int[]{general,king}){
            var p=lord(c,id);p.x=c.x;p.y=c.y;p.count=17;
            c.audience.bonds[id].trust=14;
            int node=Relations.HALL+id,claim=id==10?Relations.RIGHT:Relations.FRIEND;
            sign(c,node,Relations.LOAN);
            sign(c,node,Negotiation.REASON_START+claim);
            sign(c,node,Negotiation.WORD);
            check(c.relations.debt(id)==240&&c.relations.ties[id].pledge==Relations.SUPPLY,"unearned advance");
            c.cargo[Audience.good(id)]=Relations.supplies(id);
        }
        var oldSupply=option(c,generalPage,Negotiation.DELIVER);
        var oldRepayment=option(c,kingPage,Negotiation.REPAY);
        c=reload(c);sign(c,FOUND,willing?2:3);
        c=reload(c);
        check(n(c).treasury==treasury-480&&c.war.nations[side].treasury==0,"bad starting treasury");
        stale(c,generalPage,oldSupply);stale(c,kingPage,oldRepayment);
        check(find(c,kingPage,Negotiation.DELIVER)==null,"offered to deliver to retired monarch");
        c.time+=PER_DAY;c.relations.day(c);c=reload(c);
        check(c.relations.pledged(general)&&!c.relations.pledged(king)&&c.relations.credit==0&&c.relations.debit==0,
            "retirement cancelled a serving general's order or settled the former ruler's order");
        int goods=Audience.good(general),stock=c.cargo[goods],purse=c.gold;
        sign(c,generalPage,Negotiation.DELIVER);
        check(c.cargo[goods]==stock-Relations.supplies(general)&&!c.relations.pledged(general)&&c.relations.credit==1,
            "military delivery did not follow the army");
        sign(c,generalPage,Negotiation.REPAY);
        check(n(c).treasury==treasury-240&&c.gold==purse-240,"active creditor credited the old treasury");
        c.time+=28*PER_DAY;c.relations.day(c);c=reload(c);
        check(c.relations.overdue(king)&&!c.relations.overdue(general)&&c.relations.debit==2,"inherited arrears lost");
        check(option(c,kingPage,Negotiation.REPAY).label().contains("驿站"),"retired lender appeared in person");
        sign(c,kingPage,Negotiation.REPAY);c.relations.day(c);c=reload(c);
        check(c.relations.count(true)==0&&c.relations.debit==2&&c.war.nations[side].treasury==0&&
            n(c).treasury==treasury&&c.gold==purse-480&&c.relations.valid(c),"money lost after succession");
    }
    private static Campaign inherit(boolean willing){
        Campaign c=inheritanceOpening(willing);int side=c.career.realm;
        var previous=c.war.nations[side];
        int money=n(c).treasury+previous.treasury,food=n(c).food+previous.food;
        int land=c.domain.lands(c,side),fame=c.renown;
        check(fame<40,"waived fame not exercised");
        int enemy=Council.rival(side);check(c.domain.hostile(side,enemy),"missing previous war");
        var patrols=c.parties.stream().filter(p->p.kind==2&&p.faction==side).toList();
        int patrolSize=patrols.stream().mapToInt(p->p.count).sum(),companies=c.parties.size();
        c.war.points(side,enemy,16);
        int score=c.war.score(side,enemy),goal=c.war.goal(side,enemy);
        c.war.peace(c,side,7,35);
        sign(c,FOUND,willing?2:3);established(c,willing?4:5);
        check(previous.treasury==0&&previous.food==0&&n(c).treasury==money&&n(c).food==food,"state assets");
        check(c.domain.lands(c,side)==0&&c.domain.lands(c,CROWN)==land&&d(c).inherited==side,"land handover");
        check(c.domain.hostile(CROWN,enemy)&&!c.domain.hostile(side,enemy)&&c.war.truce(CROWN,7)==c.day()+35,"war or peace lost");
        check(c.war.goal(CROWN,enemy)==goal&&c.war.score(CROWN,enemy)==score,"objective or points reset");
        check(!patrols.isEmpty()&&c.parties.size()==companies&&patrols.stream().allMatch(p->p.faction==CROWN)&&
            patrols.stream().mapToInt(p->p.count).sum()==patrolSize,"patrol migration");
        check(lord(c,GENERAL[side]).faction==CROWN&&c.compact.absent(c,KING[side]),"officers not inherited");
        check(page(c,LAW)==null&&page(c,NAME)!=null,"missing identity choice");
        c=reload(c);sign(c,NAME,willing?1:2);
        check(page(c,NAME)==null&&d(c).name().equals(FACTIONS[willing?side:CROWN]),"country name");
        String country=d(c).name();
        Campaign royal=reload(c);royal.renown=60;
        relation(royal,1,-90);relation(royal,2,-90);
        sign(royal,LAW,2);check(royal.message.contains("明天也不要钱"),"tax decree declared retrospectively");
        days(royal,49);
        check(page(royal,SHEAF).title().equals(willing?"谁的王国":"谁的金穗"),"forgot royal name");
        String sealLetters=entries(royal,5).stream().filter(e->e.title().startsWith("国书")).map(e->words(royal,e.id()))
            .collect(java.util.stream.Collectors.joining());
        check(sealLetters.contains(willing?"你的名字还不认得":"海图上没有这个国家")&&
            sealLetters.contains(willing?"过头一个冬天":"熬过一个冬天"),"diplomatic letters "+sealLetters);
        check(c.country(CROWN).equals(country)&&c.career.allegiance(c).equals(country)&&
            page(c,MusterRoll.SERVICE).subtitle().endsWith(country),"military country after succession");
        check(FrontReport.page(c,c.fronts,willing?8:0).subtitle().contains(country),"old country in current war");
        check(page(c,Statecraft.FIRST+side).subtitle().equals("席位由"+country+"继承")&&
            page(c,Statecraft.FIRST+CROWN).title().equals(country),"archived and ruling seats confused");
        check(c.country(AMBER).equals(FACTIONS[AMBER])&&c.country(side).equals(FACTIONS[side]),"unrelated or ancestral banner");
        check(c.chronicle.pages.stream().anyMatch(p->p.key==Chronicle.CROWN&&p.country().equals(FACTIONS[CROWN])),
            "renaming retroactively changed coronation");
        c.chronicle.add(c,0,country,c.career.position());
        c.compact.news(c,CROWN,-1,country,c.career.position());
        int letter=entries(c,5).get(0).id();
        c=reload(c);
        check(c.chronicle.pages.get(0).country().equals(country)&&page(c,letter).subtitle().endsWith(country),
            "lost country for a new entry");
        // Historical captions still describe the flag when the entry was made.
        Campaign later=reload(c);
        for(int i=0;i<later.sites.size();i++)if(later.sites.get(i).faction==CROWN)later.domain.conquer(later,i,2,4,3);
        days(later,117);
        int last=entries(later,5).stream().filter(e->e.title().equals("流亡")).findFirst().orElseThrow().id();
        check(later.career.realm==FREE&&page(later,last).subtitle().endsWith(country),"misnamed last exile dispatch");
        check(later.chronicle.pages.stream().anyMatch(p->p.title.equals(country)&&p.country().equals(country))&&
            page(later,letter).subtitle().endsWith(country),"exile rewrote earlier records");
        return c;
    }
    private static void landCase(Campaign c){
        blocked(c,LOCAL,7);
        sign(c,LOCAL,18);sign(c,LOCAL,20);blocked(c,LOCAL,7);
        sign(c,LOCAL,19);sign(c,LOCAL,7);
    }
    private static Campaign election(){
        current="election from local work";
        Campaign c=fresh();
        // These settlements start with a well and then a land dispute on
        // this seed. Both popularity and service come from ordinary answers.
        int[] places={0,3,6,9,12};
        check(page(c,INDEX)!=null&&c.compact.stones(c,1,false)==0,"stone ledger");
        var old=option(c,LOCAL,2);visit(c,3);stale(c,LOCAL,old);
        for(int place:places){
            visit(c,place);sign(c,LOCAL,c.career.wounds==0?1:3);
            check(c.compact.served(place)&&page(c,LOCAL).options().length==0,"served");
        }
        days(c,4);check(page(c,LOCAL).options().length==0,"assignment cooldown");
        days(c,1);c=reload(c);
        for(int place:places){
            visit(c,place);landCase(c);
            check(c.compact.offered(c,place)&&c.compact.popularity(place)>=60,"no offer at "+place);
            blocked(c,FOUND,4);
            int support=c.compact.popularity(place);
            sign(c,STONE+place,4);
            check(c.compact.stone(place)==1&&c.compact.popularity(place)==Math.min(100,support+5),"stone reward");
            check(!c.compact.offered(c,place)&&find(c,STONE+place,6)==null,"repeat stone");
        }
        check(c.compact.stones(c,1,false)==5&&c.compact.stones(c,1,true)==0,"before election");
        check(c.renown<40&&c.career.realm==FREE&&!d(c).canFound(c),"independent election");
        c=reload(c);sign(c,FOUND,4);established(c,6);
        check(d(c).origins()==5&&c.compact.stones(c,1,true)==5,"elected territory");
        for(int place:places)check(c.sites.get(place).lord==HOLDER&&d(c).foundingSite(place),"elected household");
        int trust=c.compact.popularity(0);sign(c,CROWNED,2);
        check(c.compact.popularity(0)==Math.min(100,trust+10),"village coronation");
        return reload(c);
    }
    private static void stones(){
        current="offer, loss and burning";
        Campaign c=election();
        c.domain.conquer(c,6,3,7,5);
        check(c.compact.stone(6)==1&&c.compact.stones(c,1,true)==4,"lost stone counted");
        c.domain.conquer(c,6,CROWN,HOLDER,3);
        check(c.compact.stones(c,1,true)==5&&c.war.unsettled(6),"recovery");
        int treasury=n(c).treasury;
        c.gold=59;blocked(c,STONE+6,1);c.gold=60;sign(c,STONE+6,1);
        check(c.gold==0&&n(c).treasury==treasury&&!c.war.unsettled(6),"double charge to treasury");
        c.war.burn(c,6,56);
        check(c.compact.stone(6)==0&&c.compact.stones(c,1,false)==4,"burn did not revoke");
        visit(c,6);days(c,55);check(!c.compact.offered(c,6),"burn lockout");
        days(c,1);check(c.compact.offered(c,6),"offer after recovery");
        int trust=c.compact.popularity(6);sign(c,STONE+6,5);
        check(c.compact.popularity(6)==Math.min(100,trust+3)&&!c.compact.offered(c,6),"deferral");
        days(c,111);check(!c.compact.offered(c,6),"premature offer");
        days(c,1);sign(c,STONE+6,4);

        current="occupation before seizure";
        c=independent();
        int site=17;
        c.domain.conquer(c,site,CROWN,HOLDER,3);
        check(find(c,STONE+site,6)==null&&c.war.unsettled(site),"stone before settlement");
        int food=n(c).food,prosperity=c.sites.get(site).prosperity,r=c.war.relation(CROWN,1);
        sign(c,STONE+site,2);
        check(n(c).food==food+10&&c.sites.get(site).prosperity==prosperity-15&&
            c.war.relation(CROWN,1)==r-5,"requisition");
        int authority=n(c).authority,loyalty=c.war.loyalty(site);
        sign(c,STONE+site,7);check(c.compact.stone(site)==0,"untouched");
        sign(c,STONE+site,6);
        check(c.compact.stone(site)==2&&n(c).authority==authority+5&&c.war.loyalty(site)==loyalty-20,"seizure");
        c=reload(c);sign(c,STONE+site,8);
        check(c.compact.stone(site)==0&&n(c).authority==authority&&c.war.loyalty(site)==loyalty-10,"return");
        c.domain.conquer(c,4,CROWN,HOLDER,1);
        int loyalty0=c.war.loyalty(0);sign(c,STONE+4,3);
        check(c.war.burned(c,4)&&find(c,STONE+4,6)==null&&c.war.loyalty(0)==loyalty0-5,"burn choice");
        var old=option(c,STONE+site,6);
        c.domain.conquer(c,site,1,3,4);stale(c,STONE+site,old);
        check(c.compact.stone(site)==0&&!c.war.unsettled(site),"foreign seizure or AI waiting for me");
    }
    private static void local(){
        current="local decisions";
        for(int a=1;a<=16;a++){
            Campaign c=fresh();
            int site=switch((a-1)/4){case 1->1;case 3->2;default->0;};
            visit(c,site);
            if(a>=13){c.career.rank=3;c.career.realm=2;}
            if(a>=9&&a<=12){
                for(int i=0;i<4;i++)d(c).commons.shortage(true);
                check(find(c,LOCAL,a)==null,"early shortage");
                d(c).commons.shortage(true);
            }
            int gold=c.gold,food=c.cargo[0],morale=c.morale;
            if(a==7)landCase(c);
            else if(a==12){
                sign(c,LOCAL,12);blocked(c,LOCAL,17);days(c,2);
                c=reload(c);visit(c,1);blocked(c,LOCAL,17);visit(c,0);sign(c,LOCAL,17);
            }else sign(c,LOCAL,a);
            check(page(c,LOCAL).options().length==0,"local cooldown "+a);
            String proof=switch(a){
                case 1->c.career.wounds>0?"绳子拴牢":"一身泥";
                case 2->"靴子";case 3->"私井的锁";case 4->"铜子";case 5->"割完再走";case 6->"差了一步";
                case 7->"鸡蛋";case 8->"败诉者";case 9->"剩下那半";case 10->"粮能还回来";case 11->"咬了一口";
                case 12->"鹿角";case 13->"晚上也没点灯";case 14->c.morale<morale?"铺盖":"两块干饼";
                case 15->"修渠";default->"才敢咳嗽";
            };
            check(c.message.contains(proof),"local response "+a+" "+c.message);
            int silver=switch(a){case 4,8->S/10;case 5->-S/10;case 9->-S/5;default->0;};
            check(c.gold==gold+silver,"local payment "+a);
            switch(a){
                case 1->check(d(c).commons.well(),"well service");
                case 2,15->check(c.morale==morale-2,"work force");
                case 9->check(c.cargo[0]==food+3,"winter purchase");
                case 10->check(c.morale==morale+10&&c.war.yieldPercent(c,site)==50,"winter collection");
                case 11->check(c.cargo[0]==food-5&&c.morale==morale-10,"winter relief");
                case 12->check(c.morale==morale+8,"escort morale");
                case 13->check(c.morale==morale-5,"army discipline");
                case 16->{check(d(c).commons.desertion(c),"desertion");days(c,30);
                    check(!d(c).commons.desertion(c),"permanent desertion");}
            }
        }
        Campaign c=fresh();office(c,2,4);check(page(c,LOCAL).options().length==0,"hostile job");
        d(c).pass[0]=c.day()+1;
        check(option(c,LOCAL,2).available(),"no pass");
        days(c,1);check(page(c,LOCAL).options().length==0,"expired pass");
    }
    private static void villageReturns(){
        current="local trouble seen from both sides";
        for(int a:new int[]{1,8,14}){
            int found=0;
            for(int seed=0;seed<48&&found!=3;seed++){
                Campaign c=fresh();int site=a==1?0:a==8?1:2;visit(c,site);
                if(a==14){c.career.rank=3;c.career.realm=2;}
                c.random=seed;int morale=c.morale,esteem=c.compact.popularity(site);
                sign(c,LOCAL,a);
                boolean hurt=a==1?c.career.wounds>0:a==8?c.compact.popularity(site)<esteem:c.morale<morale;
                String line=switch(a){
                    case 1->hurt?"绳子拴牢":"一身泥";
                    case 8->hurt?"全村都看见":"我不服";
                    default->hurt?"铺盖":"两块干饼";
                };
                check(c.message.contains(line),"false local testimony "+a+" "+c.message);
                if((found&(hurt?2:1))==0){
                    Campaign after=reload(c);check(after.message.equals(c.message),"memory changed on load");
                    found|=hurt?2:1;
                }
            }
            check(found==3,"one-sided branch "+a);
        }
        for(int stock=0;stock<=8;stock++)for(int a:new int[]{9,10}){
            Campaign c=fresh();visit(c,0);for(int d=0;d<5;d++)d(c).commons.shortage(true);
            var s=c.sites.get(0);
            s.stock[0]=stock;int reserve=Math.min(6,stock),n=reserve/(a==9?2:1);
            int cost=a==9?8*n:0,bread=c.cargo[0],cash=c.gold,wood=c.cargo[2];
            var ticket=option(c,LOCAL,a);
            if(n==0){blocked(c,LOCAL,a);continue;}
            check(ticket.hint().contains((a==9?"按双倍价买 ":"征走 ")+n+" 份面包")&&
                (a==9?ticket.hint().contains("共付 "+cost+" 银"):ticket.hint().contains("四周内产出减半")),"winter quote "+stock+" "+ticket.hint());
            c.cargo[2]+=c.capacity()-c.load();blocked(c,LOCAL,a);c.cargo[2]=wood;
            s.stock[0]=stock==1?0:1;stale(c,LOCAL,ticket);s.stock[0]=stock;
            sign(c,LOCAL,a);
            check(s.stock[0]==stock-n&&c.gold==cash-cost&&c.cargo[0]==bread+n,"bread or money drift");
        }
    }
    private static void truce(){
        current="succession during a hearing";
        Campaign c=fresh();office(c,0,5);visit(c,1);c.morale=70;d(c).support=1;
        c.compact.trace(0,2);c.compact.trace(2,2);c.war.points(0,2,-14);
        check(c.compact.publish(c,0)&&c.war.suspended(0,2),"hearing");
        int expiry=c.war.truce(0,2),treaties=c.domain.treaties,score=c.war.score(0,2);
        int goal=c.war.goal(2,0),origin=c.war.goal(0,2);
        c.war.trade(c,0,1,14);
        sign(c,FOUND,3);c=reload(c);
        check(c.domain.treaties==treaties&&c.war.truce(CROWN,2)==expiry&&c.war.suspended(CROWN,2),"pause not inherited");
        check(c.war.trading(c,CROWN,1)&&!c.war.trading(c,0,1),"trade not inherited");
        check(!c.war.suspended(0,2)&&!c.domain.hostile(0,2)&&c.war.goal(2,0)==-1,"old front survived");
        check(c.war.goal(2,CROWN)==goal&&c.war.goal(CROWN,2)==origin&&c.war.score(CROWN,2)==score,"pause state");
        c.time=(expiry-2)*PER_DAY+60;c.war.day(c);
        check(!c.domain.hostile(CROWN,2)&&!c.war.trading(c,CROWN,1),"early resumption");
        c.time+=PER_DAY;c.war.day(c);
        check(c.domain.hostile(CROWN,2)&&!c.domain.hostile(0,2)&&c.war.score(CROWN,2)==score,"ghost war");

        current="ranked diplomacy";
        c=fresh();rebel(c);
        int gold=c.gold;c.command("treaty",0,0);
        check(c.domain.hostile(CROWN,0)&&c.gold==gold,"rebel negotiated");
        c.renown=60;sign(c,FOUND,1);
        c.gold=S-1;c.command("treaty",0,0);
        check(c.domain.hostile(CROWN,0)&&c.gold==S-1,"underfunded peace");
        check(!option(c,Relations.DRAFT,PeaceTerms.SEND).available(),"unfunded envoy");
        c.gold=S;c.command("treaty",0,0);c.command("treaty",0,0);
        check(c.gold==S&&c.domain.hostile(CROWN,0),"legacy truce bypass");
        c.war.nations[0].wear=100;
        sign(c,Relations.DRAFT,PeaceTerms.SEND);
        check(!c.domain.hostile(CROWN,0)&&c.war.truce(CROWN,0)==c.day()+112&&c.gold==0,"royal treaty");
    }
    private static void deputy(){
        current="succession with a serving deputy";
        Campaign c=fresh();var estates=c.compact.estates;
        c.war.nations[0].discord=90;
        int slot=c.parties.size(),strength=lord(c,1).count;
        estates.week(c);c.time+=112*PER_DAY;estates.day(c);
        check(c.parties.size()==slot+1&&estates.deputy(c,c.parties.get(slot)),"vacancy");
        office(c,0,5);visit(c,1);d(c).support=1;c.morale=70;
        var standIn=c.parties.get(slot);
        int ready=c.time+80;standIn.readyAt=ready;standIn.destination=8;
        sign(c,FOUND,3);check(standIn==c.parties.get(slot),"replaced party");
        c=reload(c);standIn=c.parties.get(slot);
        check(standIn.faction==CROWN&&standIn.readyAt==ready&&standIn.destination<0&&standIn.count==strength&&
              WarPlans.officer(c,standIn)==WarPlans.DEPUTY,"deputy rank, size or rest");
        sign(c,NAME,1);
        check(standIn.name.equals(FACTIONS[0]+"副将"),"deputy kept provisional name");
        standIn.name=FACTIONS[CROWN]+"副将";
        check(d(c).resumeSuccession(c)&&standIn.name.equals(FACTIONS[0]+"副将")&&!d(c).resumeSuccession(c),
              "updating an older deputy title should be idempotent");
        c.time+=113*PER_DAY;c.compact.estates.day(c);
        check(c.parties.size()==slot+1&&c.war.armed(c,0)==0,"second levy");
    }
    private static void caravan(Campaign c,int expected){
        // Make a genuinely profitable route. Let WorldAI load it rather than
        // checking the policy multiplier in isolation.
        // The first caravan belongs to the former sovereign, who is at war
        // with this new kingdom. Use a genuinely admitted trading partner.
        var port=c.sites.get(1);
        var wagon=c.parties.stream().filter(p->p.kind==0&&p.count>0&&!c.domain.hostile(p.faction,port.faction))
            .findFirst().orElseThrow();
        Arrays.fill(port.stock,0);port.stock[5]=144;
        var market=c.sites.get(0);market.stock[5]=0;market.cash=2000;
        wagon.x=port.x;wagon.y=port.y;wagon.destination=1;wagon.path.clear();
        wagon.rethink=c.time+20;wagon.purse=2000;wagon.good=-1;wagon.freight=0;
        int cash=port.cash;
        WorldAI.step(c);
        check(wagon.freight==expected&&wagon.good==5&&port.stock[5]==144-expected,"caravan "+wagon.freight);
        check(wagon.purse+port.cash==2000+cash,"trade minted money");
    }
    private static void beforeFirstAudience(){
        current="royal ledger before daily initialization";
        Campaign c=fresh();
        office(c,CROWN,7);
        c.sites.get(1).faction=CROWN;c.sites.get(1).lord=HOLDER;
        check(Council.page(c,NAME)==null&&Council.page(c,LAW)!=null,"invalid predecessor");
        for(Council.Entry item:Council.entries(c,1))
            check(item.id()!=NAME&&Council.page(c,item.id())!=null,"missing page "+item.title());
        check(d(c).valid(c)&&d(c).route==0,"preview mutated the ruler");
        d(c).day(c);
        check(d(c).route==1&&Council.page(c,NAME)==null&&Council.page(c,LAW)!=null,"lost accession");
    }
    private static void laws(){
        current="public granary";
        Campaign c=independent();
        n(c).food=9;int loyalty=c.war.loyalty(1);
        sign(c,LAW,1);check(c.message.contains("里头剩的还不够"),"unfunded law announced as paid");days(c,7);d(c).week(c);
        check(c.war.loyalty(1)==loyalty&&n(c).food==9,"food spent below reserve");
        int cash=c.gold;sign(c,208,2);
        check(n(c).food==19&&c.gold==cash-S,"grain supply");
        days(c,7);d(c).week(c);
        check(c.war.loyalty(1)==loyalty+15&&n(c).food==16,"first funded week");
        c=reload(c);d(c).week(c);days(c,1);d(c).week(c);
        check(n(c).food==16,"duplicate week");
        days(c,6);d(c).week(c);
        check(c.war.loyalty(1)==loyalty+15&&n(c).food==13,"recurring loyalty");
        days(c,90);blocked(c,LAW,2);
        days(c,1);c.gold=S-1;blocked(c,LAW,2);
        c.gold=S;sign(c,LAW,2);check(c.gold==0&&d(c).law==2,"replacement cost");
        days(c,7);d(c).week(c);
        check(c.war.loyalty(1)==loyalty+10&&n(c).food==13,"old granary law still active");

        current="tax and commerce";
        c=independent();caravan(c,14);
        sign(c,LAW,2);
        check(d(c).tax(CROWN)==85&&d(c).trade(CROWN)==115&&d(c).trade(0)==100,"trade exemption");
        caravan(c,WarCouncil.portion(14,115,c.day(),1));
        var town=c.sites.get(1);int wallet=town.cash;
        c.domain.day(c);
        int levy=WarCouncil.portion(Dominion.due(town),c.war.yieldPercent(c,1)*85/100,c.day(),1);
        check(wallet-town.cash==levy,"tax on exempt trade");
        check(town.net==levy-Dominion.upkeep(town)&&c.domain.collectible(c,1)==Math.min(levy,town.cash),"fief ledger preview");
        int reserve=town.cash;town.cash=1;
        check(c.domain.collectible(c,1)==1&&town.cash==1,"preview exceeds cash or changed treasury");
        town.cash=reserve;c.domain.siege=1;
        check(c.domain.collection(c,1)==Dominion.Collection.BESIEGED&&c.domain.collectible(c,1)==0,"besieged preview");
        c.domain.siege=-1;
        d(c).waive(c,1,2);wallet=town.cash;c.time+=PER_DAY;c.domain.day(c);
        check(town.cash==wallet&&town.net==-Dominion.upkeep(town),"tax waiver ignored");
        check(c.domain.collection(c,1)==Dominion.Collection.WAIVED&&c.domain.collectible(c,1)==0,"waived preview");
        d(c).exempt(c,1,2);
        check(c.war.recruitPercent(c,1)==0,"temporary exemption");
        days(c,111);int recruits=c.war.recruitPercent(c,1),grain=c.war.productPercent(c,1,0);
        int timber=c.war.productPercent(c,1,2);
        check(recruits>0&&grain>0,"waiver never lifted");
        sign(c,LAW,3);
        check(c.war.recruitPercent(c,1)==recruits*120/100&&c.war.productPercent(c,1,0)==grain*90/100&&
            c.war.productPercent(c,1,2)==timber,"farm and levy");
        check(d(c).trade(CROWN)==100&&d(c).tax(CROWN)==100,"multiple laws");
        days(c,112);sign(c,LAW,1);
        check(c.war.recruitPercent(c,1)==recruits&&c.war.productPercent(c,1,0)==grain,"farm persisted");

        current="autonomous holdings";
        d(c).autonomy(c,1);d(c).autonomy(c,0);
        check(d(c).seat(c)==-1&&!d(c).foundingSite(64)&&!d(c).foundingSite(-1),"invalid seat");
        check(!c.compact.controls(c,1)&&!c.compact.controls(c,0)&&c.war.recruitPercent(c,1)==0,"autonomy");
        check(page(c,LAW).place()==-1&&page(c,ROYAL).place()==-1&&page(c,208)!=null,"court lookup");
        check(WarEconomy.levy(c,town,1,1)==0&&!WarEconomy.canBuy(c,CROWN),"uncontrolled levy");
        c=reload(c);d(c).day(c);WarEconomy.settle(c,CROWN,false);
        check(c.war.valid(c)&&c.compact.valid(c),"disconnected court");
    }
    private static void relation(Campaign c,int side,int target){
        c.war.relate(CROWN,side,target-c.war.relation(CROWN,side));
    }
    private static void recognition(){
        current="recognition and consent";
        Campaign c=independent();
        for(int side=0;side<8;side++)relation(c,side,side<5?10:9);
        days(c,13);check(d(c).recognized()==0&&page(c,SHEAF)==null,"clock without a law");
        sign(c,LAW,2);days(c,6);check(d(c).recognized()==0,"early recognition");
        days(c,1);check(d(c).recognized()==5&&!d(c).recognizes(5),"40 score threshold");
        relation(c,0,-10);relation(c,1,-11);relation(c,5,10);
        days(c,27);check(d(c).recognizes(1)&&!d(c).recognizes(5),"early recall");
        c=reload(c);days(c,1);
        check(d(c).recognizes(0)&&!d(c).recognizes(1)&&d(c).recognizes(5),"20 score threshold");
        days(c,13);check(page(c,SHEAF)==null,"early petition");
        days(c,1);check(page(c,SHEAF).options().length==3,"no week 8 petition");
        c.gold=359;blocked(c,SHEAF,3);
        c.gold=360;
        int loyalty=c.war.loyalty(0),morale=c.morale;
        var offer=option(c,SHEAF,3);
        days(c,6);check(c.morale==morale,"early penalty");
        days(c,1);stale(c,SHEAF,offer);
        check(c.morale==morale-5&&c.war.loyalty(0)==loyalty-5&&c.gold==360,"week 8 default");
        for(int a=1;a<=3;a++){
            c=independent();sign(c,LAW,3);days(c,49);
            int silver=c.gold,happiness=c.morale,country=n(c).morale,people=n(c).loyalty;
            sign(c,SHEAF,a);
            int shift=a==1?15:a==2?-10:5;
            check(c.gold==silver-(a==3?360:0)&&c.morale==happiness+shift&&n(c).morale==country+shift&&
                n(c).loyalty==people+(a==1?-10:a==2?15:5),"week 8 decision "+a);
        }
    }
    private static void copies(Campaign c){
        c.renown=60;
        for(int i=0;i<6;i++)c.compact.copy(i);
    }
    private static void meeting(Campaign c,int days){
        for(int i=0;i<days;i++){
            c.time+=PER_DAY;
            d(c).day(c);c.compact.congress.assembly.day(c);
        }
    }
    private static boolean represented(Campaign c,int side){
        return Compact.has(c.compact.congress.assembly.delegates(c),side);
    }
    private static Campaign sixteenth(){
        Campaign c=independent();sign(c,LAW,2);
        check(!represented(c,CROWN),"unsealed monarch represented");
        days(c,104);check(page(c,SEAL)==null,"premature seal");
        days(c,1);check(page(c,SEAL).options().length==3,"no week 16 seal");
        return c;
    }
    private static void ninth(){
        current="ninth seal and X5";
        Campaign c=sixteenth();
        relation(c,5,-10);check(!d(c).recognizes(5),"recognition fixture");
        sign(c,SEAL,1);check(d(c).sealed()&&represented(c,CROWN),"ninth seat");
        days(c,14);check(d(c).recognizes(5),"missing +20");
        copies(c);for(var side:c.war.nations)side.wear=95;
        sign(c,HALL,1);meeting(c,7);
        check(page(c,ROYAL_SEAT)!=null&&c.compact.congress.assembly.sitting(c),"missing ninth vote");
        sign(c,HALL,3);meeting(c,1);sign(c,HALL,3);meeting(c,1);sign(c,HALL,3);
        meeting(c,1);c=reload(c);sign(c,HALL,9);
        check(find(c,HALL,10)==null&&words(c,ROYAL_SEAT).contains("已决定"),"double vote");
        sign(c,HALL,11);
        check(c.compact.finalPeace()&&page(c,653)!=null&&!c.domain.hostile(CROWN,0),"X5 did not settle");
        c=reload(c);c.command("treaty",0,1);check(!c.domain.hostile(CROWN,0),"broke active pact");

        c=sixteenth();int morale=c.morale,relation=c.war.relation(CROWN,1);
        sign(c,SEAL,2);check(!represented(c,CROWN)&&!d(c).sealed()&&c.morale==morale+10&&
            c.war.relation(CROWN,1)==relation-15,"declined seal");
        c=sixteenth();sign(c,SEAL,3);days(c,27);check(page(c,SEAL).options().length==0,"early reminder");
        days(c,1);sign(c,SEAL,3);c=reload(c);days(c,28);
        check(find(c,SEAL,3)==null&&page(c,SEAL).options().length==2,"third deferral");
        days(c,7);check(c.message.contains("重新递文书"),"silent expiry");visit(c,4);blocked(c,SEAL,4);visit(c,d(c).seat(c));
        c.gold=S-1;blocked(c,SEAL,4);c.gold=S;sign(c,SEAL,4);
        check(c.gold==0&&represented(c,CROWN)&&d(c).sealed(),"late application");
    }
    private static void rebels(){
        current="rebels cannot chair or testify";
        Campaign c=fresh();copies(c);
        var summons=option(c,HALL,1);rebel(c);visit(c,21);
        stale(c,HALL,summons);
        check(page(c,HALL)==null&&!represented(c,CROWN),"rebel convened");
        c=fresh();copies(c);sign(c,HALL,1);meeting(c,7);
        var motion=option(c,HALL,3);rebel(c);visit(c,21);c.renown=80;
        stale(c,HALL,motion);
        check(page(c,HALL).options().length==0&&page(c,651)==null,"player kept chair after rebellion");
        meeting(c,3);check(page(c,HALL).options().length==0&&page(c,ROYAL_SEAT)==null,"rebel voted");
        meeting(c,1);check(page(c,653)!=null,"AI failed to complete session");
    }
    private static Campaign occupied(){
        Campaign c=independent();sign(c,LAW,3);sign(c,STONE,6);
        c.domain.conquer(c,1,2,4,3);
        check(d(c).seat(c)==0&&page(c,RESTORE)==null,"did not move the court");
        c.domain.conquer(c,0,2,4,3);
        check(d(c).seat(c)==-1&&n(c).exile==c.day()+112&&page(c,RESTORE)!=null,"royal flight");
        check(c.compact.stone(0)==2&&c.compact.stones(c,2,true)==0,"lost royal stone");
        return reload(c);
    }
    private static void exile(){
        current="flight, restoration, second loss";
        for(int act=1;act<=3;act++){
            Campaign c=occupied();days(c,111);
            check(c.career.rank==7&&page(c,RESTORE).options().length==0,"royal title expired early");
            c.domain.conquer(c,0,CROWN,HOLDER,2);d(c).day(c);
            check(c.career.rank==7&&page(c,RESTORE).options().length==3&&n(c).exile==0,"no restoration");
            check(c.compact.stones(c,2,true)==1&&d(c).seat(c)==0,"stone or court lost");
            check(words(c,RESTORE).contains("褥子底下"),"village has an imaginary gate");
            c=reload(c);int loyal=c.war.loyalty(0);sign(c,RESTORE,act);
            check(c.message.contains(act==1?"我去叫人":act==2?"自己算不算":"另铺了一张"),"empty restoration");
            check(page(c,RESTORE)==null,"restoration repeated");
            if(act==3)check(d(c).law==0&&page(c,LAW).options().length==3,"law retained after rebuilding");
            else check(c.war.loyalty(0)==loyal+(act==1?10:-10),"restoration disposition");
            c.domain.conquer(c,0,2,4,3);
            check(c.career.rank==5&&c.career.realm==FREE&&page(c,LAW)==null,"second grace period");
        }
        Campaign c=occupied();int gold=c.gold,fame=c.renown;
        days(c,112);check(c.career.rank==5&&c.career.realm==FREE&&n(c).exile==0,"flight deadline");
        check(c.gold==gold&&c.renown==fame&&c.compact.stone(0)==2&&page(c,FOUND)!=null,"property stripped");

        current="old royal house in exile";
        for(int elapsed:new int[]{111,112}){
            c=fresh();
            for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==0)c.domain.conquer(c,i,2,4,1);
            check(c.domain.lands(c,0)==0&&c.war.nations[0].exile==c.day()+112,"AI did not flee");
            c.war.allegiance(1,-100);
            c=reload(c);days(c,elapsed);
            check(represented(c,0)==(elapsed==111),"exile seat");
            WarEconomy.settle(c,0,false);
            check(c.domain.lands(c,0)==(elapsed==111?1:0),"AI return boundary");
            if(elapsed==111)check(c.sites.get(1).faction==0&&c.war.nations[0].exile==0,"wrong return holding");
        }
    }
    public static void main(String[] args)throws Exception{
        codec();beforeFirstAudience();independence();inherit(true);inherit(false);local();villageReturns();stones();truce();deputy();laws();
        recognition();ninth();rebels();exile();inheritedAccounts(true);inheritedAccounts(false);
        System.out.println("Decrees checks passed "+checks+" · choices "+decisions+" saves "+reloads);
    }
}
