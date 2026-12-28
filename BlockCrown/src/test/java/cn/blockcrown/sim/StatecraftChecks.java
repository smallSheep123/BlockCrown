package cn.blockcrown.sim;

import java.util.HashSet;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Statecraft.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** Real strategy, garrison and travel APIs. Use the public council envelope for
 * all operations, including stale signatures, poverty, a changed post and a siege. */
public final class StatecraftChecks {
    private StatecraftChecks(){}
    private static void check(boolean good,String why){if(!good)throw new AssertionError(why);}
    private static Campaign fresh(int rank){
        Campaign c=Campaign.create(143748);
        c.career.rank=rank;c.career.realm=rank==0?FREE:0;c.career.influence=18;
        c.war.day(c);
        check(c.war.valid(c)&&book(c).valid(c),"fresh ledger");return c;
    }
    private static Statecraft book(Campaign c){return c.compact.decrees.orders;}
    private static String text(Campaign c,int id){return String.join("\n",Council.page(c,id).lines());}
    private static Stories.Option find(Campaign c,int id,String label){
        var sheet=Council.page(c,id);check(sheet!=null,"missing item "+id);
        for(var opt:sheet.options())if(opt.label().startsWith(label))return opt;
        throw new AssertionError("missing "+label+" in "+sheet.title()+" · "+text(c,id));
    }
    private static void advance(Campaign c,int days){
        c.time+=days*Campaign.PER_DAY;book(c).day(c);
        check(book(c).valid(c),"date "+c.day());
    }
    private static void sign(Campaign c,int id,Stories.Option opt){
        check(opt.available(),opt.label()+" locked · "+opt.blocked());
        c.command("council",id,opt.packet());
        int gold=c.gold,influence=c.career.influence;
        c.command("council",id,opt.packet());
        check(c.gold==gold&&c.career.influence==influence&&book(c).valid(c),"duplicate "+opt.label());
    }
    private static Campaign reload(Campaign c)throws ReflectiveOperationException{
        Class<?> type;
        try{type=Class.forName("com.google.gson.Gson");}catch(ClassNotFoundException e){return c;}
        Object gson=type.getConstructor().newInstance();
        String json=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
        Campaign loaded=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
        check(book(loaded).valid(loaded)&&text(c,PROPOSAL).equals(text(loaded,PROPOSAL)),"military promise saved");
        return loaded;
    }
    private static void reports(){
        Campaign c=fresh(0);HashSet<Integer> ids=new HashSet<>();
        for(var item:Council.entries(c,1))if(item.id()>=FIRST&&item.id()<PROPOSAL){
            var sheet=Council.page(c,item.id());int side=item.id()-FIRST;
            check(ids.add(item.id())&&item.faction()==side&&sheet.faction()==side&&sheet.title().equals(item.title()),"nation");
            check(sheet.speaker()==8+c.war.nations[side].ruler&&sheet.place()==Council.CAPITAL[side],"court identity "+side);
            String words=text(c,item.id());
            check(words.contains("国库")&&words.contains("粮")&&words.contains("战争分")&&words.contains("盟国"),"reports");
            check(sheet.options().length<=12,"long menu");
        }
        check(ids.size()==8&&Council.page(c,PROPOSAL)==null&&Council.page(c,ARMY)==null,"civilian rights");
        c.war.nations[5].ruler=-1;
        check(Council.page(c,205).speaker()==-1&&text(c,205).contains("行会代理"),"regent");
        c.war.pause(c,0,2,28);check(text(c,FIRST).contains("停战 28 天"),"suspended conflict");
        c.career.realm=CROWN;c.career.rank=7;c.sites.get(1).faction=CROWN;
        check(Council.page(c,208).title().equals(c.compact.decrees.name())&&Council.page(c,208).place()==1,"royal seat");
    }
    private static void silver(){
        Campaign c=fresh(0);var n=c.war.nations[0];
        c.gold=S-1;int food=n.food;
        var hungry=find(c,FIRST,"买粮");
        check(!hungry.available()&&hungry.blocked().contains("1 银"),"grain shortage");
        c.command("council",FIRST,hungry.packet());check(c.gold==S-1&&n.food==food,"unfunded");
        c.gold=2*S;int before=n.morale;
        var old=find(c,FIRST,"垫军饷");
        sign(c,FIRST,find(c,FIRST,"买粮"));check(n.food==food+10&&c.gold==S,"grain lent once");
        c.command("council",FIRST,old.packet());check(n.morale==before&&c.gold==S,"old finance snapshot");
        sign(c,FIRST,find(c,FIRST,"垫军饷"));check(n.morale==before+10&&c.gold==0,"advance pay");
        c.gold=5*S;int support=c.compact.proposal(c,0,false),treasury=n.treasury;
        sign(c,FIRST,find(c,FIRST,"认购国债"));
        check(c.gold==0&&n.treasury==treasury+5*S&&c.compact.decrees.bond[0]==5*S&&
            c.compact.proposal(c,0,false)==support+10,"funded bond");
        for(var site:c.sites)if(site.faction==0)site.faction=1;
        n.exile=c.day()+112;advance(c,111);check(c.compact.decrees.bond[0]==5*S,"exile keeps debt");
        advance(c,1);check(c.compact.decrees.bond[0]==0&&c.compact.proposal(c,0,false)==support,"extinction clears debt");
        check(Council.page(c,200).options().length==0,"no funding an extinct nation");
    }
    private static void hostage(){
        Campaign c=fresh(0);var p=lord(c,1);int men=p.count;
        c.compact.detain(c,1,2,7);c.gold=S/2;
        check(p.count==0&&c.compact.absent(c,1),"named prisoner");
        var stale=find(c,FIRST,"赎回芮娜");
        c.compact.release(1);c.war.absent(c,p);c.compact.detain(c,1,3,7);
        c.command("council",FIRST,stale.packet());check(c.compact.absent(c,1)&&c.gold==S/2,"custody changed");
        int relation=c.war.relation(0,3);sign(c,FIRST,find(c,FIRST,"赎回芮娜"));
        check(c.gold==0&&p.count==men&&!c.compact.absent(c,1)&&c.war.relation(0,3)==relation+3,"single release");
    }
    private static void support(Campaign c,int value){
        c.renown=60;c.career.merit=0;
        while(c.compact.proposal(c,0,false)<value&&c.career.merit<300)c.career.merit++;
        check(c.compact.proposal(c,0,false)==value,"proposal threshold");
    }
    private static void proposalBasis(){
        Campaign c=fresh(0);var q=c.compact;
        var court=c.war.nations[5];var ruler=c.audience.bonds[court.ruler];
        ruler.trust=10;q.standing[5]=3;
        int score=q.proposal(c,5,false);
        check(q.proposalText(c,5,false).contains("交情 10（折 50）×35%"),"proposal uses the ruler's displayed trust");
        court.ruler=-1;q.standing[5]=50;
        check(q.proposal(c,5,false)==score&&q.proposalText(c,5,false).contains("国家声誉 50×35%")&&
            !q.proposalText(c,5,false).contains("交情"),"vacant throne must use reputation without changing scale");
        q.standing[5]=-10;
        check(q.proposal(c,5,false)==score-21&&q.proposalText(c,5,false).contains("国家声誉 -10×35%"),
            "negative reputation lost its sign or scaling");
    }
    private static String target(Campaign c){
        int site=c.war.nations[0].top[0];
        check(site>=0,"frontier objective");return c.sites.get(site).name;
    }
    private static void motions()throws ReflectiveOperationException{
        for(int score:new int[]{34,35,40,45,49,50}){
            Campaign c=fresh(4);support(c,score);String city=target(c);
            check(text(c,PROPOSAL).contains(String.join("\n",c.compact.proposalRows(c,0,false)))&&
                text(c,PROPOSAL).contains(BookRows.line("提案值",score+" 点")),"price breakdown");
            int charge=score<35||score>=50?0:score<40?360:score<45?240:120;
            String label=charge==0?"提议攻取":"出资攻取";
            if(charge>0){
                c.gold=charge-1;
                var shortfall=find(c,PROPOSAL,label+city);
                check(!shortfall.available(),"short fall "+score);
                c.command("council",PROPOSAL,shortfall.packet());check(c.gold==charge-1,"no false debit");
            }
            c.gold=charge;
            var n=c.war.nations[0];int site=n.top[0];
            sign(c,PROPOSAL,find(c,PROPOSAL,label+city));
            check(c.gold==0&&(score>=35?n.decreeSite==site:n.decreeSite==-1),"proposal "+score);
            c.gold=charge;
            advance(c,27);check(!find(c,PROPOSAL,label+city).available(),"cooldown");
            advance(c,1);var second=find(c,PROPOSAL,label+city);
            check(second.available(),"four weeks · "+second.blocked());
        }
        Campaign c=fresh(4);support(c,42);c.gold=0;
        var first=find(c,PROPOSAL,"军令状");int target=c.war.nations[0].top[0];
        c.war.nations[0].top[0]=-1;c.command("council",PROPOSAL,first.packet());
        check(c.war.nations[0].decreeSite==-1,"stale target");
        c.war.nations[0].top[0]=target;sign(c,PROPOSAL,find(c,PROPOSAL,"军令状"));
        c=reload(c);
        advance(c,27);check(c.career.influence==18&&c.gold==0,"not yet overdue");
        advance(c,1);advance(c,1);check(c.career.influence==8,"single failure penalty");
        c=fresh(4);support(c,45);target=c.war.nations[0].top[0];
        sign(c,PROPOSAL,find(c,PROPOSAL,"军令状"));
        c.war.cede(c,target,0);advance(c,1);advance(c,28);
        check(c.career.influence==23,"promise kept once, influence +5");
    }

    private static void deployment(){
        Campaign c=fresh(5);int chief=commander(c);
        var n=c.war.nations[0];int site=n.top[0];
        check(chief>=0&&chief!=n.ruler&&site>=0,"available army");
        String city=target(c);
        var strike=find(c,ARMY,"破袭"+city);
        c.career.rank=4;c.command("council",ARMY,strike.packet());check(c.career.influence==18,"rank check");
        c.career.rank=5;sign(c,ARMY,find(c,ARMY,"破袭"+city));
        check(n.raid==site&&n.raider==chief&&n.decreeHero==chief&&c.career.influence==13,"single field army");
        check(!find(c,ARMY,"破袭"+city).available(),"duplicate order");
        c=fresh(6);n=c.war.nations[0];c.career.influence=4;
        check(!find(c,ARMY,"破袭").available(),"minimum influence");
        c.career.influence=5;
        String order=c.sites.get(n.top[0]).town?"围城":"夺点";
        sign(c,ARMY,find(c,ARMY,order));
        check(n.general==commander(c)&&n.general!=n.ruler&&c.career.influence==0,"vassal authority");
        c=fresh(5);c.war.nations[0].food=0;c.war.nations[0].treasury=0;
        check(!find(c,ARMY,"破袭").available(),"starvation");
    }
    private static void engagement(){
        Campaign c=fresh(2);
        sign(c,200,find(c,200,"随军"));
        check(c.career.attached>=0||c.career.join>=0&&c.career.join==c.tracking,"enrol in the real formation");
        c=fresh(2);
        sign(c,202,find(c,202,"截击"));
        check(c.tracking>=0&&c.parties.get(c.tracking).faction==2&&c.domain.enemy(c,c.parties.get(c.tracking)),"track a moving enemy");
        c=fresh(2);var village=c.sites.get(9);
        c.x=village.x;c.y=village.y;c.here=9;
        check(!find(c,202,"围攻").available(),"junior cannot besiege");
        c.career.rank=3;var order=find(c,202,"围攻");
        c.domain.war(0,2,false);c.command("council",202,order.packet());
        check(c.domain.siege<0,"stale war");
        c.domain.war(0,2,true);sign(c,202,find(c,202,"围攻"));
        check(c.domain.siege==9&&c.paused,"real siege");
    }
    private static void independentSieges(){
        String need="自行起兵需要 10 声望与 5 名部下";
        for(int rank:new int[]{-1,0,2,6}){
            Campaign c=fresh(0);
            if(rank>=0){c.career.rank=rank;c.career.realm=CROWN;}
            var s=c.sites.get(9);c.here=9;c.x=s.x;c.y=s.y;
            int id=FIRST+s.faction;
            c.renown=10;c.troops[0]=4;
            check(need.equals(find(c,id,"围攻").blocked()),"four troops permitted "+rank);
            c.command("invest",0,0);
            check(c.domain.siege<0&&need.equals(c.message),"server requires five troops "+rank);
            c.troops[0]=5;
            var order=find(c,id,"围攻");check(order.available(),"independent threshold "+rank);
            c.renown=9;
            c.command("council",id,order.packet());
            check(c.domain.siege<0&&need.equals(find(c,id,"围攻").blocked()),"stale renown on invest "+rank);
            c.command("invest",0,0);check(c.domain.siege<0&&need.equals(c.message),"server renown "+rank);
            c.renown=10;sign(c,id,find(c,id,"围攻"));
            check(c.domain.siege==9&&c.paused,"independent investment "+rank);
        }
    }
    private static void newFlags(){
        for(boolean cession:new boolean[]{true,false}){
            Campaign c=fresh(3);var s=c.sites.get(1);
            if(cession)c.war.cede(c,1,2);else c.domain.conquer(c,1,2,4,0);
            c.x=s.x;c.y=s.y;c.here=1;
            check(s.guards()==0&&s.protectedUntil==c.time+4*Campaign.PER_DAY,"protected empty town");
            int cash=c.gold;
            for(int hours:new int[]{96,1}){
                if(hours==1)c.time=s.protectedUntil-1;
                String lock=assaultDelay(c,1);
                var action=find(c,202,"围攻");
                check(lock.contains(" "+hours+" 小时")&&lock.equals(action.blocked()),"wrong countdown "+lock);
                c.command("council",202,action.packet());check(c.domain.siege<0,"council bypass");
                c.command("invest",0,0);
                check(c.domain.siege<0&&lock.equals(c.message),"personal bypass");
                c.command("storm",0,0);
                check(s.faction==2&&c.gold==cash&&c.encounter<0,"seized a protected town");
            }
            c.time=s.protectedUntil;sign(c,202,find(c,202,"围攻"));
            check(c.domain.siege==1,"town remained locked after expiry");
            c.command("storm",0,0);check(s.faction==0,"the empty town did not change hands");
        }
        // Waiting must not provoke a war or charge orders before the clock is up.
        Campaign c=fresh(0);var s=c.sites.get(9);c.x=s.x;c.y=s.y;c.here=9;
        c.renown=20;c.troops[0]=8;s.protectedUntil=c.time+Campaign.PER_HOUR;
        c.command("invest",0,0);check(c.domain.siege<0,"free company bypassed protection");
        c.career.realm=CROWN;c.command("invest",0,0);
        check(c.domain.siege<0&&!c.domain.hostile(CROWN,s.faction),"a blocked rebel broke the peace");
        c.career.rank=7;c.domain.war(CROWN,s.faction,true);
        var lord=Dominion.lord(c,1);lord.faction=CROWN;lord.count=12;
        int influence=c.career.influence;
        c.command("decree",9,0);
        check(c.career.influence==influence&&c.domain.armyOrder<0&&c.message.equals(assaultDelay(c,9)),
            "a protected target consumed influence");
        c.time=s.protectedUntil;c.command("decree",9,0);
        check(c.domain.armyOrder==9&&c.career.influence==influence-5,"order still blocked");
        // An earlier-version game may already be encamped with an unexpired timer.
        Campaign old=fresh(3);var t=old.sites.get(9);old.x=t.x;old.y=t.y;old.here=9;
        old.command("invest",0,0);check(old.domain.siege==9,"old investment");
        t.protectedUntil=old.time+3*Campaign.PER_DAY;
        old.domain.maintain(old);old.command("storm",0,0);
        check(old.encounter>=0&&old.parties.get(old.encounter).kind==GATE,"interrupted battle on load");
    }
    public static void main(String[] args)throws ReflectiveOperationException {
        reports();silver();hostage();proposalBasis();motions();deployment();engagement();independentSieges();newFlags();
        System.out.println("STATECRAFT reports, supplies, exile debts, ransoms, motions, command and field travel passed");
    }
}
