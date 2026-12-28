package cn.blockcrown.sim;

import static cn.blockcrown.sim.ChapterBattle.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.FieldMission.*;

/** Historical actors keep their identity. The same effective nation must own
 * the objective, supply the soldiers and receive any allegiance penalty. */
public final class FieldSuccessionChecks {
    private static int checked;
    private static void check(boolean ok,String detail){
        if(!ok)throw new AssertionError(detail);
        checked++;
    }
    private static Campaign fresh(){return Campaign.create(143748L);}
    private static Campaign crown(int side,boolean regent){
        return crown(fresh(),side,regent);
    }
    private static Campaign crown(Campaign c,int side,boolean regent){
        if(regent)c.compact.ruler(c,side,GENERAL[side]);
        c.career.rank=5;c.career.realm=c.gear.color=side;c.career.patron=KING[side];
        c.morale=75;
        var d=c.compact.decrees;
        d.support|=1<<side;
        var seat=Realm.PLACES[WarRoutes.capital(c,side)];
        c.setFoot(seat.bx(),seat.bz(),false);
        var offer=d.page(c,Decrees.FOUND);
        for(var o:offer.options())if((o.packet()&31)==3){
            check(o.available(),"succession unavailable "+side+" "+o.blocked());
            c.command("council",Decrees.FOUND,o.packet());
            break;
        }
        check(d.succeeded()&&d.effective(side)==CROWN&&d.original(CROWN)==side,"succession "+side);
        check(c.domain.lands(c,side)==0&&c.domain.lands(c,CROWN)>0,"land "+side);
        check(lord(c,KING[side]).faction==CROWN&&lord(c,GENERAL[side]).faction==CROWN,"officers "+side);
        check(c.compact.absent(c,KING[side])!=regent,"retirement "+side);
        return c;
    }
    private static void access(Campaign c,int code,boolean open){
        String lock=ChapterBattle.blocked(c,code);
        check(lock.isEmpty()==open,"campaign "+code+" open="+open+" "+lock);
        check(ChapterResults.blocked(c,code).isEmpty()==open,"confirmation "+code);
    }
    private static void banner(Campaign c,int code,int site,int historical,int actual){
        var ch=ChapterBattle.create(c,code,0);
        check(ch.side()==historical&&ch.copy().side()==historical,"rewrote history "+code);
        var mission=new FieldMission();
        mission.site=site;mission.chapter=ch.copy();
        check(mission.opposition(c)==actual,"wrong opponent "+code);
        check(ch.disloyal(c)==(historical>=0&&actual==c.career.realm),"wrong service "+code);
    }
    private static void field(Campaign c,int kind,int site,int expected){
        var m=new FieldMission();
        int before=c.parties.size();
        check(m.begin(c,kind,61,site)&&m.valid(c),"no field ticket "+kind);
        check(c.parties.get(c.encounter).faction==expected&&m.opposition(c)==expected,"wrong field colours "+kind);
        check(c.parties.size()==before+1&&m.slot==before,"reused an army");
    }
    private static void land(){
        int[][] table={{CONVOY,17,1},{GRAIN,11,0},{IRON,17,1},{STORE,29,4},{SEAL,37,6},{OAK,43,7}};
        for(int[] row:table){
            int code=row[0],site=row[1],side=row[2];
            var c=fresh();
            access(c,code,true);
            banner(c,code,site,side,side);
            c.war.cede(c,site,CROWN);
            access(c,code,false); // A conquest does not inherit the old country's identity.
            for(boolean regent:new boolean[]{false,true}){
                c=crown(side,regent);
                access(c,code,code!=SEAL); // The successor already holds the seal.
                banner(c,code,site,side,CROWN);
                if(code==CONVOY){
                    c.troops[0]=24;
                    var b=ChapterBattle.create(c,code,0);
                    check(b.peaceful(c),"own gate rejected parley");
                    c.career.realm=3;
                    check(c.domain.hostile(3,CROWN)&&!b.peaceful(c)&&!b.disloyal(c),"enemy gate surrendered");
                }
                c.war.cede(c,site,(side+1)%8);
                access(c,code,false);
            }
        }
    }
    private static void offices(){
        var c=fresh();
        access(c,IRON,true);
        c.compact.ruler(c,3,7);
        access(c,IRON,false); // A change of office can precede house arrest.
        for(boolean regent:new boolean[]{false,true}){
            c=crown(3,regent);
            check(c.domain.hostile(CROWN,1),"lost war");
            access(c,IRON,false);
            c=crown(2,regent);
            check(c.domain.hostile(CROWN,0)&&!c.domain.hostile(2,0),"not a transferred war");
            access(c,GRAIN,true);
            banner(c,GRAIN,11,0,0);
            c.war.pause(c,CROWN,0,28);
            access(c,GRAIN,false);
            c=crown(1,regent);
            access(c,IRON,true);
            c.war.peace(c,CROWN,3,35);
            access(c,IRON,false);
            c=crown(4,regent);
            access(c,STORE,true);
            c.compact.absentUntil(c,8,Compact.EXILE,14);
            access(c,STORE,false);
            c.compact.release(8);
            c.compact.detain(c,8,5,7);
            access(c,STORE,false);
            c.compact.release(8);
            lord(c,8).faction=5;
            access(c,STORE,false);
        }
        c=fresh();
        for(var site:c.sites)if(site.faction==3)site.faction=0;
        check(c.domain.lands(c,3)==0&&c.domain.hostile(1,3),"dissolution setup");
        access(c,IRON,false);
    }
    private static boolean prisoner(Campaign c){
        var result=new ChapterResults(SNARE,0);
        c.mission.serial++;
        c.mission.chapter=ChapterBattle.create(c,SNARE,0);
        c.mission.chapter.progress=1;
        check(result.settle(c,SUCCESS),"missing capture receipt");
        check(!result.settle(c,SUCCESS),"replayed capture receipt");
        return result.captive;
    }
    private static void custody(){
        check(!prisoner(fresh()),"regular handover failed");
        var c=crown(2,false);
        check(!prisoner(c),"inherited garrison refused handover");
        c.compact.absentUntil(c,5,Compact.EXILE,30);
        check(prisoner(c),"delivered to an exile");
        c.compact.release(5);
        c.war.cede(c,16,0);
        check(prisoner(c),"delivered to an enemy garrison");
    }
    private static void penalties(){
        for(int code:new int[]{CONVOY,GRAIN,IRON})for(boolean regent:new boolean[]{false,true}){
            int side=code==GRAIN?0:1;
            var c=crown(side,regent);
            var r=new ChapterResults(code,0);
            c.mission.serial++;
            var ticket=c.mission.chapter=ChapterBattle.create(c,code,0);
            ticket.breached=ticket.alarm=true;
            int[] ledger=code==CONVOY?c.compact.suspicion:c.compact.standing;
            int former=ledger[side],successor=ledger[CROWN];
            check(r.settle(c,FAILURE)&&!r.settle(c,FAILURE),"missing or double charge "+code);
            check(ledger[side]==former&&ledger[CROWN]==successor+(code==CONVOY?10:-10),"old account "+code);
        }
    }
    private static void deployment(){
        field(crown(0,false),TIMBER,9,2);
        field(crown(2,false),TIMBER,9,0);
        field(crown(2,true),RESCUE,9,0);
        field(crown(1,false),BELL,15,CROWN);
        field(crown(6,false),WATER,40,CROWN);
        field(crown(6,true),GATEHOUSE,40,CROWN);
        field(crown(7,true),HUNT,42,CROWN);
        for(int side:new int[]{1,3}){
            var c=crown(side,false);
            var m=new FieldMission();
            m.chapter=ChapterBattle.create(c,SHIP,0);
            check(m.escortSide(c)==(side==1?CROWN:1),"sailors");
            check(m.opposition(c)==-1,"pirates given a national banner");
            var glan=lord(c,7);
            var crossing=new FrontCrossing.Contact(c,glan,23,-1);
            m=new FieldMission();
            check(m.beginCrossing(c,FORD,1,23,crossing)&&m.valid(c),"crossing");
            check(m.escortSide(c)==glan.faction&&m.opposition(c)==c.sites.get(23).faction,"crossing colours");
        }
        for(int[] row:new int[][]{{LEDGER,19},{LOFT,24},{BELLTOWER,15}}){
            var c=fresh();
            int site=row[1];
            banner(c,row[0],site,-1,c.sites.get(site).faction);
            c.war.cede(c,site,CROWN);
            banner(c,row[0],site,-1,CROWN);
        }
    }
    private static final int[] A={4,3,5,3},B={1,7,6,0},SITE={24,14,39,11};
    private static SecondCrises crises(Campaign c){return c.compact.congress.crises;}
    private static void arrive(Campaign c,int place){
        var post=Realm.PLACES[place];c.setFoot(post.bx(),post.bz(),false);
        c.compact.congress.arrived(c);
    }
    private static void day(Campaign c,int day){
        c.time=(day-1)*Campaign.PER_DAY+60;crises(c).day(c);
    }
    private static Campaign incident(int i,int heir){
        var c=heir<0?fresh():crown(heir,false);
        var d=c.compact.decrees;
        int a=d.effective(A[i]),b=d.effective(B[i]);
        c.gold=1000;c.troops[0]=12;
        c.war.peace(c,d.effective(0),d.effective(2),112);
        c.war.relate(a,b,-80);
        if(i==1||i==2)c.war.nations[a].food=20;
        arrive(c,SITE[i]);day(c,22);crises(c).week(c,true);
        var sheet=Council.page(c,640+i);
        check(sheet!=null&&sheet.faction()==a&&crises(c).attention(c),"no meeting "+i+"/"+heir);
        return c;
    }
    private static void choose(Campaign c,int i,int id){
        for(var o:Council.page(c,640+i).options())if((o.packet()&31)==id){
            check(o.available(),"blocked "+i+"/"+id+" "+o.blocked());
            c.command("council",640+i,o.packet());
            check(crises(c).valid(c),"invalid event "+i+"/"+id);
            return;
        }
        throw new AssertionError("no option "+i+"/"+id);
    }
    private static void fight(Campaign c,int i,int id,int side){
        choose(c,i,id);
        int ticket=c.mission.action;
        check(c.mission.active()&&c.mission.valid(c)&&c.mission.opposition(c)==side&&
            c.parties.get(c.encounter).faction==side,"bad mission "+i+"/"+id);
        c.mission.settle(c,SUCCESS,0,false,new int[4],0);
        check(!c.mission.active()&&crises(c).valid(c),"invalid field return "+i+"/"+id);
        int renown=c.renown,cash=c.gold;
        crises(c).result(c,ticket,SUCCESS);
        check(c.renown==renown&&c.gold==cash,"replay "+i+"/"+id);
    }
    private static void switches(){
        // All eight crisis seats may change hands while the 56-day timer runs.
        for(int i=0;i<4;i++)for(int heir:new int[]{A[i],B[i]}){
            var c=incident(i,-1);
            day(c,29);int old=heir==A[i]?B[i]:A[i];
            check(c.compact.congress.limited(c,heir,old),"no limited war "+i);
            c.war.points(heir,old,20);
            day(c,41);crown(c,heir,true);
            check(!c.compact.congress.limited(c,heir,old)&&c.compact.congress.limited(c,old,CROWN)&&
                c.war.score(CROWN,old)==20,"wrong side inherited "+i);
            day(c,84);check(c.domain.hostile(CROWN,old),"closed early "+i);
            day(c,85);
            check(!crises(c).limited(c,CROWN,old)&&!c.domain.hostile(CROWN,old)&&
                c.war.truce(CROWN,old)==197,"new war or stale timer "+i);
            check(c.sites.get(SITE[i]).faction==CROWN&&(i!=0||c.sites.get(17).faction==CROWN),
                "objective ceded to a former nation "+i);
            check(crises(c).valid(c),"invalid inheritance "+i);
        }
    }
    private static void returns(){
        var c=incident(0,4);
        fight(c,0,4,CROWN);
        check(c.sites.get(24).faction==1&&!c.domain.hostile(1,CROWN),"pass transfer");
        c=incident(0,1);fight(c,0,3,CROWN);
        check(c.sites.get(17).faction==4,"raven transfer");
        c=incident(1,3);choose(c,1,1);
        arrive(c,15);arrive(c,42);
        choose(c,1,2);
        int cash=c.war.nations[7].treasury;
        day(c,29);crises(c).week(c,true);
        check(c.war.nations[7].treasury==cash+12&&c.war.nations[CROWN].food==22&&
            c.war.nations[3].food==0,"market paid former king");
        c=incident(1,7);
        c.compact.localAid(c,14,100);
        for(var o:Council.page(c,641).options())check((o.packet()&31)!=6,"duplicated crown option");
        choose(c,1,5);
        check(c.sites.get(14).faction==CROWN,"salt loyalty");
        c=incident(2,5);
        fight(c,2,2,-1);
        int capital=WarRoutes.capital(c,CROWN);
        check(Council.page(c,642).place()==capital,"no receiving capital");
        arrive(c,capital);
        check(c.war.nations[CROWN].food==40&&c.war.nations[5].food==0&&!c.war.palmRoad,"grain delivery");
        c=incident(2,6);
        int left=c.compact.standing[5],right=c.compact.standing[CROWN],prior=c.compact.standing[6];
        fight(c,2,4,-1);
        check(c.compact.standing[5]==left-10&&c.compact.standing[CROWN]==right-10&&
            c.compact.standing[6]==prior&&crises(c).limited(c,5,CROWN),"grain penalty");
        c=incident(3,0);
        int standing=c.compact.standing[CROWN],old=c.compact.standing[0];
        choose(c,3,2);
        check(c.compact.standing[CROWN]==standing+8&&c.compact.standing[0]==old,"debt credit");
        c=incident(3,0);fight(c,3,3,3);
        check(crises(c).limited(c,3,CROWN)&&c.war.score(CROWN,3)==10,"resistance");
        c=incident(3,3);
        for(var o:Council.page(c,643).options())if((o.packet()&15)==3)
            check(!o.available(),"attacker was allowed to defend the mill");
        c=incident(1,-1);
        c.career.realm=3;c.career.rank=5;choose(c,1,3);
        crown(c,3,false);arrive(c,14);int merit=c.career.merit;
        day(c,29);
        check(c.career.merit==merit+8&&c.sites.get(14).faction==CROWN,"guard lost during succession");
    }
    private static void lateMerge(){
        for(int heir:new int[]{0,2,3}){
            var c=fresh();
            check(c.war.declare(c,0,3),"second front");
            c.war.claim(0,3,15);c.war.points(0,3,13);
            crises(c).secondFront(c,0,3);
            crown(c,heir,false);
            var d=c.compact.decrees;
            int home=d.effective(0),west=d.effective(3),north=d.effective(2);
            c.war.pause(c,home,north,28);day(c,5);
            check(!crises(c).limited(c,home,west),"suspension merged the mill");
            c.war.peace(c,north,home,112);
            check(crises(c).limited(c,home,west)&&c.war.goal(home,west)==15&&c.war.score(home,west)==13&&
                crises(c).valid(c),"X2 war changed after inheritance "+heir);
        }
    }
    private static Roster.Man watch(Campaign c,int site){
        var post=c.sites.get(site);
        java.util.Arrays.fill(post.watch,0);
        c.roster.reinforce(c,site,1,1,post.name);
        var slot=c.roster.postedSlot(c,site,1,0);
        check(slot!=null&&post.guards()==1,"missing posted soldier "+site);
        return c.roster.get(c,slot.number());
    }
    private static void service(Campaign c,int site,Roster.Man soldier,boolean hit,int travelling){
        int n=hit?1:0;
        // Inspect before get()/history() trim stale posts as non-combat departures.
        check(soldier.status==(hit?Roster.DEAD:Roster.POSTED)&&soldier.post==(hit?-1:site)&&
            soldier.fights==n&&soldier.together==0&&soldier.wounds==0&&soldier.kills==0,"wrong service "+site);
        check(c.roster.get(c,soldier.id)==soldier&&c.roster.valid(c)&&c.sites.get(site).guards()==1-n&&
            c.count()==travelling,"wrong loss account "+site);
        if(hit){
            int old=c.sites.get(site).faction;
            c.gear.color=c.sites.get(site).faction=CROWN;
            check(soldier.hasUniform()&&soldier.uniformSide()==old,"lost garrison banner "+site);
        }
    }
    private static void garrisons(){
        for(int[] row:new int[][]{{CONVOY,17},{IRON,17},{STORE,29},{OAK,43}}){
            int code=row[0],site=row[1];
            for(int loss:new int[]{0,1,2}){
                var c=fresh();
                int travelling=c.count();
                var man=watch(c,site);
                var r=new ChapterResults(code,0);
                c.mission.serial++;
                var ticket=c.mission.chapter=ChapterBattle.create(c,code,0);
                ticket.alarm=loss>0;
                if(loss>0){
                    ticket.fallen=1;
                    ticket.losses[loss]=1; // Also exercise a reinforcement of a different arm.
                }
                check(r.settle(c,FAILURE)&&!r.settle(c,FAILURE),"chapter guard replay "+code);
                service(c,site,man,loss>0,travelling);
            }
        }
        for(int site:new int[]{23,19})for(int mode=0;mode<3;mode++){
            var c=fresh();
            c.career.realm=c.gear.color=3;c.career.rank=3;
            c.war.nations[3].discord=40;
            if(site==19)c.war.cede(c,23,3);
            arrive(c,site);
            int travelling=c.count();
            var man=watch(c,site);
            // The third run fights the relief column, leaving the post alone.
            for(var p:c.parties)if(p.faction==1||p==lord(c,7)){
                int dest=p.faction==3||mode==2&&p==lord(c,2)?site:4;
                var town=c.sites.get(dest);
                p.x=town.x;p.y=town.y;p.destination=-1;p.path.clear();p.readyAt=0;
            }
            c.fronts.week(c);
            int page=FrontEvents.BASE+FrontEvents.B3;
            for(var o:Council.page(c,page).options())if((o.packet()&31)==1){
                check(o.available(),"crossing blocked "+site+" "+o.blocked());
                c.command("council",page,o.packet());break;
            }
            check(c.mission.active()&&c.mission.site==site&&c.mission.watch()==(mode!=2),"bank "+site+"/"+mode);
            int[] losses={0,mode==0?0:1,0,0};
            int result=mode==0?FAILURE:SUCCESS;
            for(int attempt=0;attempt<2;attempt++)
                c.mission.settle(c,result,0,false,new int[4],0,0,losses);
            check(!c.mission.active(),"field still active "+site);
            service(c,site,man,mode==1,travelling);
        }
    }
    public static void main(String[] args){
        land();offices();custody();penalties();deployment();switches();returns();lateMerge();garrisons();
        System.out.println("FieldSuccessionChecks "+checked);
    }
}
