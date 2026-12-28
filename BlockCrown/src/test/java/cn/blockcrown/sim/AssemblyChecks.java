package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** X1, X2, X4 and X5 fixtures. Only advance the international calendar.
 * Do not let unrelated movement, random casualties or payroll decide a vote. */
public final class AssemblyChecks {
    private AssemblyChecks(){}
    private static final int WINTER=620,BLOCS=621,HUNT=622,GIVE=623;
    private static final int HALL=650,TESTIFY=651,PACT=652,MINUTES=653,SEAT=660;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Campaign fresh(){return Campaign.create(143748);}
    private static Congress world(Campaign c){return c.compact.congress;}
    private static Assembly hall(Campaign c){return world(c).assembly;}
    private static Council.Sheet read(Campaign c,int id){
        var sheet=Council.page(c,id);
        check(sheet!=null,"missing page "+id+" on day "+c.day());
        return sheet;
    }
    private static String lines(Campaign c,int id){return String.join("\n",read(c,id).lines());}
    private static boolean message(Campaign c,String text){
        for(var mail:Council.entries(c,5))if(lines(c,mail.id()).contains(text))return true;
        return false;
    }
    private static Stories.Option find(Campaign c,int item,int act){
        var sheet=Council.page(c,item);
        if(sheet!=null)for(var o:sheet.options())if((o.packet()&31)==act)return o;
        return null;
    }
    private static void press(Campaign c,int item,int act){
        var option=find(c,item,act);
        check(option!=null,"missing action "+item+"/"+act+" on day "+c.day());
        check(option.available(),item+"/"+act+" · "+option.blocked());
        c.command("council",item,option.packet());
        int silver=c.gold,failures=hall(c).failures;
        c.command("council",item,option.packet());
        check(silver==c.gold&&failures==hall(c).failures&&world(c).valid(c),"repeat or invalid "+item+"/"+act);
    }
    private static void at(Campaign c,int id){
        var site=c.sites.get(id);c.x=site.x;c.y=site.y;c.here=id;
        world(c).arrived(c);
    }
    private static void week(Campaign c,int week){
        c.time=(week-1)*7*PER_DAY+60;world(c).week(c);
        check(world(c).valid(c),"invalid week "+week);
    }
    private static void days(Campaign c,int count){
        for(int i=0;i<count;i++){c.time+=PER_DAY;world(c).day(c);}
        check(world(c).valid(c),"invalid day "+c.day());
    }
    private static void occupy(Campaign c,int site,int side){
        var s=c.sites.get(site);s.faction=side;s.lord=side==CROWN?HOLDER:-1;
    }
    private static Campaign reload(Campaign c) throws ReflectiveOperationException{
        return reload(c,false);
    }
    private static Campaign reload(Campaign c,boolean legacy) throws ReflectiveOperationException{
        Class<?> type;
        try{type=Class.forName("com.google.gson.Gson");}catch(ClassNotFoundException e){return c;}
        Object gson=type.getConstructor().newInstance();
        String json=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
        if(legacy)json=json.replaceFirst("\"banner\":-?\\d+,\"oath\":-?\\d+,","");
        Campaign loaded=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
        check(world(loaded).valid(loaded),"resumed international calendar");
        return loaded;
    }
    private static void winter(){
        Campaign c=fresh();var w=world(c);
        // Exactly four weeks after one winter loss, independent of opening grain.
        c.war.nations[2].food=50;c.war.nations[4].food=5;
        week(c,12);check(Council.page(c,WINTER)==null,"early frost");
        week(c,13);week(c,13);
        check(w.famine(c)&&c.compact.grainPercent(c,0)==50&&c.war.nations[2].food==40&&c.war.nations[4].food==0,"one frost");
        at(c,8);check(read(c,WINTER).options().length==0,"four weeks is enough");
        at(c,24);c.gold=S-1;
        var gift=find(c,WINTER,1);check(gift!=null&&!gift.available(),"short purse");
        c.command("council",WINTER,gift.packet());check(c.gold==S-1&&c.compact.care==0,"failed gift");
        c.gold=S;press(c,WINTER,1);
        check(c.gold==0&&c.compact.care==1&&c.renown==5&&c.war.nations[4].food==10,"one donation");
        at(c,25);check(read(c,WINTER).options().length==0,"same country");
        c.war.nations[2].food=39;at(c,8);int prior=c.compact.popularity(8);press(c,WINTER,2);
        check(c.renown==7&&c.compact.popularity(8)==prior+5,"distribute");
        c.war.nations[0].food=30;at(c,1);
        var market=c.sites.get(1);int bread=market.stock[0],cash=market.cash;
        c.cargo[0]=2;c.cargo[1]=0;
        int value=2*(market.price(0,bread,false)+market.price(0,bread+1,false));
        var sale=find(c,WINTER,3);
        check(sale.available()&&sale.hint().contains(Campaign.GOODS[0]+" 2 份")&&sale.hint().contains(value+" 银"),"quote full batch before selling");
        c.cargo[0]=0;c.cargo[1]=3;
        c.command("council",WINTER,sale.packet());
        check(c.cargo[1]==3&&c.gold==0&&market.cash==cash&&c.compact.profit==0,"old offer quietly sold another crop");
        c.cargo[0]=3;c.cargo[1]=0;
        c.command("council",WINTER,sale.packet());
        check(c.cargo[0]==3&&c.gold==0&&market.cash==cash,"old offer sold a larger lot");
        c.cargo[0]=2;market.stock[0]=2;
        check(find(c,WINTER,3).packet()!=sale.packet(),"different winter prices need a new signature");
        c.command("council",WINTER,sale.packet());
        check(c.cargo[0]==2&&c.gold==0&&market.cash==cash,"trade settled at another price");
        market.stock[0]=bread;
        press(c,WINTER,3);
        check(c.cargo[0]==0&&c.sales==value&&c.gold==value&&market.cash==cash-value&&
            market.stock[0]==bread+2&&c.compact.profit==1&&c.compact.popularity(1)==32,"grain batch conserves stock");
        c.war.nations[1].food=30;at(c,4);check(!find(c,WINTER,4).available(),"army grain rank");
        c.career.realm=1;c.career.rank=5;press(c,WINTER,4);
        check(c.morale==50&&c.war.loyalty(4)==68,"army stores");
        week(c,14);check(message(c,"隔日开门"),"winter second week");
        week(c,16);check(w.famine(c),"full four weeks");
        week(c,17);check(!w.famine(c)&&Council.page(c,WINTER)==null&&message(c,"新芽出来了"),"winter ends");
        c=fresh();week(c,13);at(c,1);c.war.nations[0].food=30;c.cargo[0]=8;
        int staleSale=find(c,WINTER,3).packet(),initial=c.gold;
        c.war.burn(c,1,3);
        check(!find(c,WINTER,3).available()&&find(c,WINTER,1).available()&&find(c,WINTER,2).available(),"closed market must not withhold relief");
        c.command("council",WINTER,staleSale);check(c.cargo[0]==8&&c.gold==initial&&c.sales==0,"winter sale escaped closure");
        press(c,WINTER,1);check(c.gold==initial-S&&c.war.nations[0].food==40,"relief still reaches a closed city");
        c=fresh();week(c,13);week(c,17);check(message(c,"各国都说撑住了"),"unattended winter");
        c=fresh();week(c,13);
        c.war.nations[1].food=c.war.nations[2].food=c.war.nations[5].food=30;
        at(c,17);int other=find(c,WINTER,1).packet();c.gold=S;
        at(c,30);press(c,WINTER,2);at(c,16);
        c.command("council",WINTER,other);
        check(c.gold==S&&c.war.nations[2].food==30,"signed donation cannot travel between towns");
        int old=find(c,WINTER,1).packet();occupy(c,16,1);
        c.command("council",WINTER,old);
        check(c.gold==S&&c.war.nations[1].food==30,"signed donation cannot change beneficiary");
    }
    private static void provisions(){
        Campaign c=fresh();c.war.nations[4].food=40;week(c,13);at(c,24);
        var s=c.sites.get(24);
        // Empty local granaries offer 6 per wheat, 8 per bread for these quantities.
        s.stock[0]=s.stock[1]=0;s.cash=0;c.gold=0;c.cargo[0]=11;c.cargo[1]=4;
        var shortfall=find(c,WINTER,5);
        check(!shortfall.available()&&shortfall.blocked().contains("8 银"),"112 silver of food");
        c.command("council",WINTER,shortfall.packet());
        check(c.cargo[0]==11&&c.cargo[1]==4&&c.renown==0&&c.compact.care==0,"no partial donation");
        c.cargo[0]=35;
        var pledge=find(c,WINTER,5);
        check(pledge.available()&&pledge.hint().contains("小麦 4 份")&&pledge.hint().contains("面包 12 份"),"food quote");
        s.stock[0]=72;
        check(find(c,WINTER,5).available(),"still able to donate");
        c.command("council",WINTER,pledge.packet());
        check(c.cargo[0]==35&&c.cargo[1]==4,"market price change invalidates quantity");
        s.stock[0]=0;c.cargo[1]=0;
        c.command("council",WINTER,pledge.packet());
        check(c.cargo[0]==35,"do not substitute rations without consent");
        c.cargo[1]=4;
        int silver=find(c,WINTER,1).packet();
        press(c,WINTER,5);
        check(c.war.nations[4].food==40&&c.renown==5&&c.compact.care==1&&c.gold==0&&
            c.cargo[0]==23&&c.cargo[1]==0&&s.cash==0&&s.stock[0]==0&&s.stock[1]==0&&c.sales==0,"a gift is not a sale");
        c.gold=S;c.war.nations[4].food=20;
        c.command("council",WINTER,silver);
        check(c.gold==S&&c.compact.care==1&&read(c,WINTER).options().length==0,"one gift per country");
        c=fresh();week(c,13);at(c,24);
        c.cargo[1]=30;s=c.sites.get(24);s.stock[1]=0;
        press(c,WINTER,5);
        check(c.cargo[1]>0&&c.cargo[0]==10&&c.gold==200,"spend grain before bread");
        int value=0,used=30-c.cargo[1];
        for(int i=0;i<used;i++)value+=s.price(1,i,false);
        check(value>=S&&value-s.price(1,used-1,false)<S,"first sufficient whole grain unit");
    }
    private static void coalitions(){
        Campaign c=fresh();var b=world(c).blocs;
        week(c,16);check(Council.page(c,BLOCS)==null,"no early alliances");
        c.war.nations[2].wear=c.war.nations[3].wear=50;
        week(c,17);
        check(b.allied(2,3)&&b.allied(3,4)&&b.allied(1,5)&&!b.allied(0,2),"north and south");
        check(textOfPolicy(c,2).contains(Campaign.FACTIONS[3]),"allies reported in national ledger");
        days(c,6);check(!c.domain.hostile(1,4)&&!c.domain.hostile(0,3),"no early second front");
        days(c,1);
        check(c.domain.hostile(1,4)&&world(c).limited(1,4)&&c.war.goal(4,1)==17,"Y1 shares X2 declaration");
        check(c.domain.hostile(0,3)&&c.war.nations[0].decreeSite==15,"one second front per bloc");
        check(c.war.goal(0,3)==15&&!world(c).limited(0,3),"keep X2 target before W1 is settled");
        for(int i=0;i<8;i++)check(c.war.fighting(c,i)<=2,"war limit "+i);
        c.war.nations[0].treasury=20*S;
        int stock=c.war.nations[0].food,sand=c.war.nations[6].food,horse=c.war.nations[7].treasury;
        week(c,21);
        check(c.war.nations[0].food==stock+10&&c.war.nations[6].food==sand-10&&c.war.nations[0].treasury==17*S&&
            c.war.nations[7].treasury==horse+2*S&&b.cavalry(c,5)==20&&b.cavalry(c,2)==0,"auction");
        days(c,28);check(b.cavalry(c,5)==0,"mercenaries expire");
        b.dissolve(c);check(!b.allied(3,4)&&!b.allied(1,5),"dissolved");
        c=fresh();at(c,16);week(c,17);
        check(find(c,BLOCS,1)!=null&&find(c,BLOCS,3)==null,"messenger only");
        int bond=c.audience.bonds[0].trust;
        press(c,BLOCS,2);check(read(c,BLOCS).place()==4,"letter route");
        at(c,4);days(c,7);
        check(c.audience.bonds[0].trust==bond+1&&c.compact.allied(0,5),"delivery before sealing");
        c=fresh();at(c,4);c.career.realm=0;c.career.rank=3;c.renown=100;c.career.merit=80;c.gold=S;
        week(c,17);press(c,BLOCS,4);days(c,7);
        check(c.gold==0&&!c.compact.allied(0,5)&&c.compact.allied(1,5)&&c.war.nations[0].wear==5,"paid motion to abstain");
        c=fresh();
        for(int a=2;a<=4;a++)for(int other=a+1;other<=4;other++)c.war.relate(a,other,-100);
        week(c,17);check(!c.compact.allied(2,3)&&!c.compact.allied(3,4)&&c.compact.allied(0,1),"failed northern bloc");
        c=fresh();c.war.peace(c,0,2,112);c.war.peace(c,1,3,112);c.war.peace(c,4,5,112);
        week(c,17);check(Council.page(c,BLOCS)==null,"only one opening war");
    }
    private static String textOfPolicy(Campaign c,int side){return lines(c,Statecraft.FIRST+side);}

    private static Campaign expansion(boolean crown){
        Campaign c=fresh();
        if(crown){
            c.career.rank=7;c.career.realm=CROWN;
            for(int i=0;i<16;i++)occupy(c,i,CROWN);
        }else for(int i=0;c.domain.lands(c,0)<16;i++)occupy(c,i,0);
        world(c).blocs.week(c);
        check(world(c).blocs.hegemon==(crown?CROWN:0)&&read(c,HUNT).faction()==world(c).blocs.hegemon,"hunt");
        return c;
    }
    private static void hegemony(){
        Campaign c=expansion(true);var b=world(c).blocs;
        check(b.attention(c)&&find(c,HUNT,5)!=null,"royal response");
        for(int i=0;i<8;i++)for(int j=i+1;j<8;j++)
            if(c.war.adjacent(c,i,CROWN)&&c.war.adjacent(c,j,CROWN))
                check(!c.domain.hostile(i,j)&&c.war.truce(i,j)>=c.day()+84&&!b.allowed(i,j),"hunters disengage");
        press(c,HUNT,5);
        for(int i=0;i<4;i++)press(c,GIVE,i+1);
        check(c.domain.lands(c,CROWN)==12&&b.hegemon==CROWN,"twelve is not below twelve");
        press(c,GIVE,5);
        check(c.domain.lands(c,CROWN)==11&&b.hegemon==-1&&c.compact.kept==1&&Council.page(c,HUNT)==null,"voluntary retreat");
        c=expansion(true);
        int neighbor=-1;
        for(int i=0;i<8;i++)if(find(c,HUNT,6+i)!=null){neighbor=i;break;}
        check(neighbor>=0,"peace envoy");
        c.gold=2*S-1;check(!find(c,HUNT,6+neighbor).available(),"insufficient peace offering");
        c.gold=2*S;int treasury=c.war.nations[neighbor].treasury;press(c,HUNT,6+neighbor);
        check(c.gold==0&&c.war.nations[neighbor].treasury==treasury+2*S&&find(c,HUNT,6+neighbor)==null,"one hunter leaves");
        c=expansion(true);press(c,HUNT,4);
        check(c.war.nations[CROWN].morale==70&&c.war.nations[CROWN].wear==15,"royal resistance");
        c=expansion(false);b=world(c).blocs;days(c,84);
        check(b.hegemon==0&&message(c,"再打八周")&&!message(c,"有几国打不动"),"eight extra weeks without withdrawals");
        days(c,56);check(b.hegemon==-1,"only one extension");
        days(c,83);b.week(c);check(b.hegemon==-1,"32-week cooldown");
        days(c,1);b.week(c);check(b.hegemon==0,"cooldown over");
        for(var n:c.war.nations)n.wear=60;
        days(c,84);check(b.hegemon==-1,"no tired hunters renew");
    }
    private static Campaign hunt(int oath,int rank,boolean peace){
        Campaign c=fresh();c.career.realm=oath;c.career.rank=rank;
        for(int i=0;c.domain.lands(c,0)<16;i++)c.war.cede(c,i,0);
        if(peace)for(int n=1;n<=CROWN;n++)c.war.peace(c,0,n,224);
        at(c,WarRoutes.capital(c,1));world(c).blocs.week(c);
        check(find(c,HUNT,2)!=null,"present for the hunt");
        return c;
    }
    private static int joining(Campaign c){
        int order=c.career.attached>=0?c.career.attached:c.career.join;
        check(order>=0&&c.career.canJoin(c,order),"posted to an active army");
        return order;
    }
    private static Campaign.Party join(Campaign c){
        int id=joining(c);var p=c.parties.get(id);
        c.x=p.x;c.y=p.y;c.here=c.nearestSite();c.command("enrol",id,0);
        check(c.career.attached==id&&c.career.support(c)>0&&!c.domain.enemy(c,p),"no friendly fire at rendezvous");
        return p;
    }
    private static void joinHunt()throws ReflectiveOperationException{
        for(boolean field:new boolean[]{false,true}){
            Campaign c=hunt(FREE,0,false);
            check(!find(c,HUNT,2).available()&&!c.domain.enemy(c,lord(c,0)),"a civilian has no oath");
            press(c,HUNT,1);int side=world(c).blocs.fieldSide(c);
            check(side>0&&c.domain.hostile(side,0)&&c.compact.standing[side]==8&&c.career.realm==FREE&&
                joining(c)>=0,"one pledge and no new oath");
            c=reload(c,field);var column=join(c);
            check(column.faction==side&&c.domain.enemy(c,lord(c,0))&&c.compact.standing[side]==8,"saved posting");
            for(var p:c.parties)if(p.kind==0||p.faction==side)check(!c.domain.enemy(c,p),"merchant or ally");
            var raider=c.parties.stream().filter(p->p.kind==1&&p.count>0).findFirst().orElseThrow();
            raider.x=c.x;raider.y=c.y;raider.count=1;c.meet(c.parties.indexOf(raider));
            c.command("auto",0,0);
            check(c.battles==1&&world(c).blocs.fieldSide(c)==side,"a bandit is not a battle of the hunt");
            var enemy=lord(c,0);enemy.x=c.x;enemy.y=c.y;enemy.count=1;
            c.meet(c.parties.indexOf(enemy));
            check(c.encounter>=0,"real enemy contact");
            int before=c.war.score(side,0);c=reload(c);
            if(field)c.finishBattle(true,new int[4],1,0,null,new FieldDeeds(0,0,0,0,-1,0));
            else c.command("auto",0,0);
            c=reload(c);
            check(c.war.score(side,0)==before+3&&c.battles==2&&c.career.realm==FREE&&
                c.career.attached<0&&world(c).blocs.fieldSide(c)==FREE&&!c.domain.enemy(c,lord(c,1)),"one battle, paid to the participating hunter");
            world(c).blocs.week(c);
            check(c.career.join<0&&c.career.attached<0&&c.compact.standing[side]==8,"no automatic second enlistment");
        }
        Campaign c=hunt(FREE,0,true);press(c,HUNT,1);
        check(c.career.join<0&&c.career.attached<0&&c.tracking<0&&world(c).blocs.fieldSide(c)==FREE&&
            !c.domain.enemy(c,lord(c,0))&&c.war.fighting(c,0)==0,"no invented war or target during truce");
        c=hunt(FREE,0,false);press(c,HUNT,1);var chief=join(c);int side=chief.faction;
        int site=WarRoutes.capital(c,0);at(c,site);chief.x=c.x;chief.y=c.y;chief.camp=site;chief.readyAt=c.time;
        c.sites.get(site).protectedUntil=0;c.sites.get(site).watch=new int[]{2,0,0,0};
        c.domain.commander(c,chief);
        check(c.encounter>=0&&c.parties.get(c.encounter).kind==GATE,"follow the actual assault");
        c=reload(c);c.command("auto",0,0);
        check(c.sites.get(site).faction==side&&c.sites.get(site).lord==chief.hero&&c.career.realm==FREE&&
            c.domain.lands(c,CROWN)==0&&c.career.attached<0,"no accidental independence in someone else's siege");
    }
    private static void defendHegemon()throws ReflectiveOperationException{
        Campaign c=hunt(1,2,false);
        check(!find(c,HUNT,2).available(),"not yet eligible");
        c.career.rank=3;int trust=c.audience.bonds[0].trust;
        press(c,HUNT,2);check(c.career.join==c.tracking&&c.career.join>=0,"seek the hegemon");
        c=reload(c);
        var column=join(c);var homeland=lord(c,3);var rival=lord(c,4);
        check(column.faction==0&&c.career.realm==1&&c.domain.hostile(1,0)&&c.domain.hostile(2,0)&&
            !c.domain.enemy(c,column)&&!c.domain.enemy(c,homeland)&&c.domain.enemy(c,rival)&&
            !c.career.canJoin(c,c.parties.indexOf(homeland))&&c.compact.standing[1]==-10&&
            c.audience.bonds[0].trust==trust+2,"temporary alignment, permanent oath and single standing effects");
        check(!c.domain.canAttack(c,WarRoutes.capital(c,0))&&!c.domain.canAttack(c,WarRoutes.capital(c,1)),"no friendly siege");
        int credit=c.career.merit,old=c.war.score(1,2),actual=c.war.score(0,2);
        rival.x=c.x;rival.y=c.y;rival.count=1;c.meet(c.parties.indexOf(rival));c.command("auto",0,0);
        check(c.war.score(1,2)==old&&c.war.score(0,2)==actual+3&&c.career.merit==credit&&
            world(c).blocs.fieldSide(c)==0&&c.career.attached>=0,"fight for the hegemon without deceiving the home army");
        homeland.x=c.x;homeland.y=c.y;
        c.domain.clashes(c);
        check(c.encounter<0,"a borrowed column cannot force combat with the player's homeland");
        c=reload(c);world(c).blocs.dissolve(c);
        check(world(c).blocs.fieldSide(c)==1&&c.career.attached<0&&c.career.join<0&&!c.career.canJoin(c,c.parties.indexOf(lord(c,0))),"disband restores oath");
        c=hunt(1,5,false);press(c,HUNT,2);int captain=joining(c);
        c.war.pause(c,0,1,28);c.war.peace(c,0,2,84);
        check(c.tracking<0&&c.career.join<0&&!c.career.canJoin(c,captain)&&world(c).blocs.fieldSide(c)==1,"truce cancels the pending march");
        c=hunt(1,5,false);press(c,HUNT,2);c.command("release",0,0);
        check(c.career.realm==FREE&&world(c).blocs.fieldSide(c)==FREE&&c.career.join<0,"changing oath cancels a posting");
        c=hunt(0,1,false);
        check(find(c,HUNT,1)==null&&find(c,HUNT,2).available(),"hegemon's own recruit can only defend");
        press(c,HUNT,2);join(c);days(c,140);
        check(world(c).blocs.hegemon<0&&c.career.attached>=0,"ordinary national service survives dissolution");
    }
    private static void summon(Campaign c){
        c.renown=60;
        for(int i=0;i<6;i++)c.compact.copy(i);
        press(c,HALL,1);
    }
    private static Campaign early(){
        Campaign c=fresh();summon(c);days(c,7);
        check(hall(c).sitting(c)&&world(c).attention(c),"chair present");return c;
    }
    private static void support(Campaign c,int count){
        for(int i=0;i<9;i++)c.war.nations[i].wear=i<count?90:0;
    }
    private static void debate(Campaign c,int borders,int ledger,int crowns){
        press(c,HALL,borders);days(c,1);press(c,HALL,ledger);days(c,1);press(c,HALL,crowns);days(c,1);
        check(hall(c).sitting(c)&&find(c,HALL,11)!=null,"poll on fourth day");
    }
    private static void eligibility(){
        Campaign c=fresh();c.renown=59;
        for(int i=0;i<6;i++)c.compact.copy(i);
        check(Council.page(c,HALL)==null,"renown 59");
        c.renown=60;c.war.burn(c,21,28);press(c,HALL,1);
        check(read(c,HALL).place()==19,"alternate village");
        c.war.burn(c,19,28);days(c,6);check(!hall(c).sitting(c),"seven-day notice");
        days(c,1);check(read(c,HALL).place()==30&&hall(c).sitting(c),"both crossings burned");
        check(!c.war.declare(c,0,3)&&!world(c).warAllowed(c,0,3),"no new offensives");
        c=fresh();support(c,5);week(c,32);check(Council.page(c,HALL)==null,"no natural start before week 33");
        week(c,33);check(read(c,HALL).place()==21,"natural summons");c.paused=false;days(c,7);
        check(find(c,HALL,3)==null&&!c.paused&&find(c,TESTIFY,1)==null,"absent civilian");
        days(c,4);check(c.compact.finalPeace()&&message(c,"白石渡散会了")&&read(c,MINUTES).subtitle().contains("5 国赞成"),"AI defaults");
        c=fresh();support(c,5);week(c,33);c.renown=80;press(c,HALL,2);days(c,7);
        check(find(c,HALL,3)!=null,"renown 80 assumes chair");
        c=fresh();support(c,0);week(c,33);
        check(Council.page(c,HALL)==null,"no cause to meet");
        for(int f=0;f<3;f++)c.war.peace(c,Council.WEST[f],Council.EAST[f],112);
        week(c,34);check(Council.page(c,HALL)!=null,"three signed fronts");
        c=fresh();
        for(int i=0;i<48;i++)if(c.sites.get(i).faction>=4)occupy(c,i,0);
        summon(c);
        check(hall(c).delegates(c)==15&&Council.page(c,HALL)==null&&message(c,"召书还没发出去")&&!message(c,"椅子摆好了"),"four seats cannot convene");
        c.war.nations[5].exile=c.day()+40;days(c,27);check(Council.page(c,HALL)==null,"four weeks to reissue");
        days(c,1);press(c,HALL,1);days(c,7);
        check(hall(c).sitting(c)&&read(c,SEAT+5).faction()==5,"exile provides fifth seat");
        c=fresh();summon(c);
        for(int i=0;i<48;i++)if(c.sites.get(i).faction>=4)occupy(c,i,0);
        c.war.nations[4].exile=c.day()+7;days(c,7);
        check(!hall(c).sitting(c)&&Council.page(c,SEAT)==null&&hall(c).failures==0,"expired court lost quorum");
    }
    private static void voting()throws ReflectiveOperationException{
        Campaign c=early();support(c,0);
        c.career.realm=0;c.career.rank=6;
        press(c,TESTIFY,1);check(find(c,TESTIFY,1)==null,"one outer testimony");
        press(c,TESTIFY,10);check(find(c,TESTIFY,10)==null,"one speech per motion");
        press(c,HALL,7);check(find(c,HALL,8)==null,"one domestic intervention");
        press(c,HALL,3);days(c,1);press(c,TESTIFY,10);
        c.gold=6*S-1;check(!find(c,HALL,6).available(),"personal granary cost");
        c.gold++;c.war.nations[2].food=20;int cash=c.war.nations[2].treasury;
        press(c,HALL,6);check(c.gold==0,"public granary funded exactly once");
        days(c,1);press(c,TESTIFY,10);c.war.nations[2].discord=50;c.war.nations[2].authority=90;
        press(c,HALL,5);days(c,1);
        check(lines(c,SEAT).contains(BookRows.line("证词与职位","17 点")),"four statements and vassal");
        c.compact.detain(c,0,2,7);c.war.nations[5].ruler=-1;
        check(read(c,SEAT).speaker()==9&&read(c,SEAT+5).speaker()==-1,"proxy votes");
        support(c,5);press(c,HALL,11);
        check(c.compact.finalPeace()&&c.war.nations[2].treasury==cash-S&&c.war.nations[2].food==40,"warehouse enacted");
        check(c.war.nations[2].discord==30&&c.war.nations[2].authority==80,"limits enacted");
        check(world(c).ending.world()==Afterword.NEW&&lines(c,MINUTES).contains("田里缺人"),"successor on record");
        press(c,MINUTES,1);press(c,MINUTES,1);c=reload(c);
        for(int i=2;i<8;i++){
            check(read(c,MINUTES).faction()==i,"roll-call order "+i);
            press(c,MINUTES,1);
        }
        String[] tally=read(c,MINUTES).lines();
        check(lines(c,MINUTES).contains("行会代理")&&tally.length==16,"full tally");
        for(int i=0;i<tally.length;i+=2)check((tally[i].endsWith("    支持")||tally[i].endsWith("    反对"))&&
            tally[i+1].startsWith("“")&&tally[i+1].endsWith("”"),"vote and speech must be separate "+i);
        String ledger=lines(c,MINUTES);c.compact.release(0);press(c,MINUTES,3);
        check(read(c,MINUTES).speaker()==9,"frozen representative");press(c,MINUTES,2);
        check(ledger.equals(lines(c,MINUTES)),"unmodified minutes");
        c.war.nations[2].authority=94;hall(c).week(c);check(c.war.nations[2].authority==80,"weekly authority cap");
    }

    private static void motions(){
        for(int motion=3;motion<=5;motion++){
            Campaign c=early();support(c,8);
            occupy(c,2,0);occupy(c,5,0);c.war.allegiance(2,-10);c.war.allegiance(5,-11);
            int cash=c.war.nations[0].treasury;
            c.war.points(0,2,10);c.war.points(1,3,12);c.war.nations[3].treasury=S;
            debate(c,motion,4,4);press(c,HALL,11);
            int strong=motion==4?2:0,weak=motion==3?0:2;
            check(c.sites.get(2).faction==strong&&c.sites.get(5).faction==weak&&
                world(c).legal(2)==strong&&world(c).legal(5)==weak,"frontier settlement "+motion);
            check(c.war.nations[0].treasury==cash+180&&c.war.nations[1].treasury==cash+180&&
                c.war.nations[2].treasury==cash-2*S&&c.war.nations[3].treasury==0,"balanced reparations");
            check(c.renown==65&&c.war.fighting(c,0)==0&&c.war.trading(c,0,2),"non-royal chair, trade and peace");
        }
        Campaign c=fresh();c.war.startWar(c,0,3);c.war.points(0,2,1);
        summon(c);days(c,7);debate(c,3,3,3);
        c.war.nations[0].wear=52;
        check(lines(c,SEAT).contains(BookRows.line("支持值","64 点"))&&lines(c,SEAT).contains("支持值达到 65 点")&&read(c,SEAT).subtitle().equals("倾向反对"),"64.85 rounds down");
        c.war.points(0,2,-1);check(read(c,SEAT).subtitle().equals("倾向支持"),"exactly 65");
        c.war.nations[0].discord=60;check(lines(c,SEAT).contains(BookRows.line("将相离心","−5 点"))&&read(c,SEAT).subtitle().equals("倾向反对"),"division");
    }
    private static void reparations()throws ReflectiveOperationException{
        Campaign c=fresh();c.war.peace(c,0,2,112);c.war.relate(4,1,-45);at(c,0);
        week(c,4);check(world(c).limited(4,1),"real limited war before talks");
        c.war.points(4,1,20);summon(c);days(c,7);support(c,8);debate(c,3,4,3);
        int winner=c.war.nations[4].treasury,loser=c.war.nations[1].treasury;
        int ticket=find(c,HALL,11).packet();
        c=reload(c);press(c,HALL,11);c=reload(c);c.command("council",HALL,ticket);
        check(c.compact.finalPeace()&&!world(c).limited(4,1)&&!c.domain.hostile(4,1)&&
            c.war.nations[4].treasury==winner+2*S&&c.war.nations[1].treasury==loser-2*S,
            "reparations include the settled limited war exactly once");
    }
    private static void exiledVotes()throws ReflectiveOperationException{
        Campaign c=fresh();
        for(int i=0;i<48;i++)if(c.sites.get(i).faction==0)c.domain.conquer(c,i,2,4,4);
        c.audience.bonds[0].trust=-10;c.audience.bonds[1].trust=20;
        summon(c);days(c,7);c=reload(c);
        check(c.war.nations[0].exile==113&&read(c,SEAT).speaker()==9&&lines(c,SEAT).contains(BookRows.line("代表交情","20（折 100）×30%"))&&
            read(c,SEAT).subtitle().equals("倾向支持"),"an exiled court votes through the general's bond");
        int prior=c.compact.standing[0];c.compact.standing[0]=50;
        c.compact.detain(c,1,2,20);
        check(read(c,SEAT).speaker()==-1&&!lines(c,SEAT).contains(Dominion.LORDS[0])&&
            !lines(c,SEAT).contains("行会代理")&&lines(c,SEAT).contains(BookRows.line("国家声誉","50×30%"))&&!lines(c,SEAT).contains("交情"),
            "no fallback to the exiled king or a foreign proxy");
        c.compact.standing[0]=prior;
        c.compact.release(1);support(c,8);debate(c,4,3,3);press(c,HALL,11);
        c=reload(c);
        check(c.domain.lands(c,0)==6&&c.war.nations[0].exile==0&&read(c,MINUTES).speaker()==9&&
            lines(c,MINUTES).contains("田里缺人"),"surviving court receives its lands but cannot rewrite the vote");
        c=fresh();
        for(int i=0;i<48;i++)if(c.sites.get(i).faction==0)c.war.cede(c,i,2);
        check(c.war.nations[0].exile==113&&!c.war.declare(c,0,4),"last peaceful cession begins exile");
        days(c,111);check((hall(c).delegates(c)&1)!=0,"last day of the exiled seat");
        days(c,1);check((hall(c).delegates(c)&1)==0,"exiled seat expires after sixteen weeks");
        summon(c);days(c,7);support(c,8);debate(c,4,3,3);press(c,HALL,11);
        check(c.domain.lands(c,0)==0,"no restoration of an extinct realm");
    }
    private static void foundation()throws ReflectiveOperationException{
        for(int motion=3;motion<=5;motion++){
            Campaign c=fresh();c.career.realm=0;c.career.rank=6;c.renown=90;c.gold=4800;c.cargo[0]=100;
            c.sites.get(0).lord=HOLDER;c.sites.get(1).lord=HOLDER;
            c.compact.decrees.rise(c,0,true);press(c,220,1);press(c,222,2);
            check(c.compact.decrees.foundingSite(1)&&world(c).legal(1)==0,"real foundation on pre-war land");
            c.war.allegiance(1,50-c.war.loyalty(1));c.war.allegiance(0,49-c.war.loyalty(0));
            summon(c);days(c,7);support(c,8);debate(c,motion,3,3);c=reload(c);press(c,HALL,11);c=reload(c);
            check(c.compact.finalPeace()&&c.sites.get(0).faction==CROWN&&c.sites.get(1).faction==CROWN&&
                world(c).legal(0)==(motion==3?CROWN:0)&&world(c).legal(1)==(motion==4?0:CROWN),
                "founding sites are retained; only ratified borders change legal title "+motion);
        }
    }
    private static void partial(){
        for(int votes=2;votes<=4;votes++){
            Campaign c=early();support(c,votes);debate(c,3,3,3);press(c,HALL,11);
            check(!c.compact.finalPeace()&&world(c).ending.world()==0&&read(c,MINUTES).subtitle().contains(votes+" 国赞成"),"no world pact");
            if(votes<3){
                check(hall(c).failures==1&&c.war.nations[0].wear==75&&c.domain.hostile(0,2),"failed talks");
            }else{
                check(hall(c).failures==0&&!c.domain.hostile(0,2)&&c.war.truce(0,2)==c.day()+224&&
                    c.domain.hostile(4,5)&&c.domain.hostile(1,3)==(votes<4),"regional armistice");
            }
            days(c,111);check(Council.page(c,HALL)==null,"no early rebooking");
            days(c,1);check(find(c,HALL,1)!=null,"sixteen-week rebooking");
        }
        Campaign c=early();support(c,3);c.war.pause(c,0,2,28);c.war.pause(c,1,3,28);
        debate(c,3,3,3);press(c,HALL,11);
        check(!c.war.suspended(0,2)&&c.war.truce(0,2)==c.day()+224,"regional pact settles a suspended war");
        check(c.war.suspended(1,3)&&c.war.truce(1,3)==c.day()+25,"one opponent retains the old hearing");
        days(c,25);c.war.lastWeek=WarCouncil.week(c);c.war.day(c);
        check(!c.domain.hostile(0,2)&&c.domain.hostile(1,3),"only the unratified front reopens");
    }
    private static void royalVote()throws ReflectiveOperationException{
        Campaign c=fresh();c.career.rank=7;c.career.realm=CROWN;occupy(c,0,CROWN);
        check(hall(c).delegates(c)==255,"no ninth seat without seal");
        var seal=Decrees.class.getDeclaredField("seal");seal.setAccessible(true);seal.setInt(c.compact.decrees,1);
        check(hall(c).delegates(c)==511,"ninth seal");
        summon(c);days(c,7);support(c,4);debate(c,3,3,3);
        check(read(c,SEAT+CROWN).subtitle().equals("倾向反对"),"uncommitted crown");
        press(c,HALL,9);check(read(c,SEAT+CROWN).subtitle().equals("倾向支持"),"direct royal vote");
        press(c,HALL,11);check(c.compact.finalPeace()&&read(c,MINUTES).subtitle().contains("5 国赞成"),"ninth voter is decisive");
        int bond=c.war.relation(0,CROWN);press(c,PACT,1);var stale=find(c,PACT,2);
        days(c,1);c.command("council",PACT,stale.packet());check(c.compact.finalPeace(),"expired confirmation");
        press(c,PACT,1);press(c,PACT,3);check(c.compact.finalPeace()&&c.compact.broken==0,"cancel");
        press(c,PACT,1);press(c,PACT,2);
        check(!c.compact.finalPeace()&&c.compact.broken==3&&c.war.relation(0,CROWN)==bond-40&&
            !c.war.trading(c,0,2)&&c.war.truce(0,2)==0&&world(c).ending.world()==Afterword.NEW,"tear keeps ending");
    }
    private static Campaign treaty(boolean lasting){
        Campaign c=early();
        if(lasting){
            for(int i=0;i<8;i++){c.compact.copy(i);c.compact.trace(i,2);}
            for(int i=0;i<3;i++)check(c.compact.publish(c,i),"evidence "+i);
        }
        support(c,8);debate(c,3,3,3);press(c,HALL,11);
        check(c.compact.finalPeace()&&world(c).ending.world()==(lasting?Afterword.TRUE:Afterword.NEW),"treaty kind");
        return c;
    }
    private static void relief(){
        for(boolean lasting:new boolean[]{false,true}){
            Campaign c=treaty(lasting);var n=c.war.nations;
            for(var court:n)court.food=50;
            n[0].food=90;n[1].food=5;n[2].food=15;c.war.relate(0,1,-100);
            hall(c).week(c);
            check(n[0].food==80&&n[1].food==(lasting?15:5)&&n[2].food==(lasting?15:25),"aid eligibility");
            days(c,27);hall(c).week(c);check(n[0].food==80,"donor cooldown");
            days(c,1);hall(c).week(c);check(n[0].food==70,"donor can help again");
            if(lasting){
                n[1].food=5;n[1].starving=3;
                hall(c).week(c);check(c.compact.finalPeace(),"short drought");
                n[1].starving++;hall(c).week(c);
                check(!c.compact.finalPeace()&&c.compact.broken==0&&world(c).ending.world()==Afterword.TRUE,"AI breaks only in famine");
            }
        }
    }
    private static void nextCouncil(Campaign c){
        c.time+=(7-(c.day()-1)%7)*PER_DAY;
        c.war.day(c);
        check(c.war.lastWeek==WarCouncil.week(c)&&world(c).valid(c),"real weekly diplomacy");
    }
    private static void claim(Campaign c){
        // One unguarded and unrecovered village. Every other border is uncontested.
        occupy(c,9,0);c.sites.get(9).watch=new int[4];
        c.war.nations[2].wear=0;
        for(var party:c.parties)if(party.faction==2&&party.kind==NOBLE)party.count=60;
        check(world(c).legal(9)==2&&c.war.ratio(c,2,9)>=1.2,"eligible to reconquer");
    }
    private static void deadlines()throws ReflectiveOperationException{
        Campaign c=treaty(false);int end=c.day()+448;
        check((end-1)%7!=0&&c.war.truce(0,2)==end,"signature does not coincide with weekly diplomacy");
        days(c,419);check(!message(c,"新约还有四周到期"),"no early warning");
        days(c,1);check(c.compact.finalPeace()&&message(c,"新约还有四周到期"),"exactly four weeks left");
        days(c,27);check(c.compact.finalPeace()&&c.war.trading(c,0,2),"last covered day");
        c=reload(c);claim(c);
        c.war.lastWeek=WarCouncil.week(c);c.time+=PER_DAY;c.war.day(c);
        check(!c.compact.finalPeace()&&message(c,"新约到期")&&c.day()==end&&c.war.truce(0,2)==end&&
            !c.war.trading(c,0,2)&&Council.page(c,PACT)==null,"64-week expiry before weekly diplomacy");
        nextCouncil(c);
        check(c.domain.hostile(0,2)&&c.war.goal(2,0)==9,"recovery possible on the next council");
        check(!c.domain.hostile(1,3)&&c.war.truce(1,3)==c.day()+56,"no claim, normal eight week extension");
        c=treaty(false);
        for(int i=0;i<8;i++)for(int j=i+1;j<8;j++)c.war.relate(i,j,20-c.war.relation(i,j));
        days(c,447);c=reload(c);
        c.war.lastWeek=WarCouncil.week(c);c.time+=PER_DAY;c.war.day(c);
        check(c.compact.finalPeace()&&read(c,PACT).subtitle().contains((end+224)+" 日")&&
            c.war.truce(0,2)==end+224&&c.war.trading(c,0,2),"20 average renews from the exact date");
        nextCouncil(c);
        check(c.war.truce(0,2)==end+224&&c.war.trading(c,0,2),"weekly diplomacy does not shift expiry");
        c.war.relate(0,2,-1);
        days(c,end+223-c.day());check(c.compact.finalPeace(),"last day of renewed pact");
        days(c,1);check(!c.compact.finalPeace()&&c.war.truce(0,2)==c.day()&&!c.war.trading(c,0,2),
            "one point below threshold fails to renew");
        c=treaty(true);claim(c);
        check(!c.war.suspended(0,2)&&c.war.truce(0,2)==0&&!c.war.declare(c,2,0),"true pact settles trial without a deadline");
        days(c,448);c=reload(c);nextCouncil(c);
        check(c.compact.finalPeace()&&!c.domain.hostile(0,2)&&c.war.truce(0,2)==0&&
            c.war.trading(c,0,2)&&!c.war.declare(c,2,0)&&!message(c,"新约还有四周到期"),"true pact outlasts 64 weeks");
        days(c,448);nextCouncil(c);
        check(c.compact.finalPeace()&&c.war.trading(c,0,2)&&c.war.truce(0,2)==0,"no rolling fictitious truce");
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        winter();provisions();coalitions();hegemony();joinHunt();defendHegemon();eligibility();voting();motions();
        reparations();exiledVotes();foundation();partial();royalVote();relief();deadlines();
        System.out.println("ASSEMBLY winter gifts, blocs, hegemon, summons, debates, votes, minutes, aid, renewal, revenge and rescission passed");
    }
}
