package cn.blockcrown.sim;

import java.util.HashSet;
import static cn.blockcrown.sim.Lineup.*;
import static cn.blockcrown.sim.Deployment.*;

/** The client can choose among permitted orders only. Terrain, roles, leaders,
 * and one-shot deployment are derived from the authoritative engagement. */
public final class DeploymentChecks {
    private static int checks,layouts,loads;
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static Campaign troop(){
        var c=Campaign.create(143748L);c.troops=new int[]{3,6,4,4};
        c.company.issued=c.company.contracts=15;c.battles=21;c.renown=60;
        for(var m:c.roster.people(c))m.fights=m.together=3+m.id;
        c.command("lineup",1,c.lineup.ticket(FOOT,WALL));
        c.command("lineup",10,c.lineup.ticket(BOW,LOOSE));
        c.command("lineup",14,c.lineup.ticket(HORSE,WHEEL));
        check(c.lineup.leader(FOOT)==1&&c.lineup.leader(BOW)==10&&c.lineup.leader(HORSE)==14,"officers");
        return c;
    }
    private static Campaign field(Campaign c,boolean bridge){
        int x=7025,z=5236;
        if(bridge){
            var map=Terrain.atlas(c.seed);
            for(int y:Terrain.Atlas.FORDS){
                x=Terrain.blockX(map.crossingX(y));z=Terrain.blockZ(y);
                if(Realm.near(x,z)<0&&map.column(x,z).span())break;
            }
            check(Realm.near(x,z)<0&&map.column(x,z).span(),"no bridge");
        }
        c.setFoot(x,z,false);
        var foe=Dominion.lord(c,3);
        foe.count=19;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
        c.encounter=c.parties.indexOf(foe);
        check(c.here<0&&available(c)&&preview(c).field().choke()==bridge,"terrain");
        return c;
    }
    private static void seats(Campaign c,Order formation){
        var field=formation.field();
        var list=c.lineup.deploy(c,field.files(),c.count(),field.choke(),formation);
        var names=new HashSet<Integer>();
        int named=0,prior=0;
        for(int i=0;i<list.line().size();i++){
            var post=list.line().get(i);var soldier=c.roster.slot(c,post.role(),post.seat()-1);
            check(soldier!=null&&soldier.id==post.id()&&names.add(post.id()),"invalid billet");
            if(post.captain()){
                check(c.lineup.leading(c,Lineup.group(post.role())).id==post.id(),"wrong captain");named++;
            }
            if(formation.rear()){
                check((post.role()==0)==(i>=c.count()-c.troops[0]),"reserve entered front");
                if(post.role()==0)prior++;
            }
        }
        check(list.line().size()==c.count()&&named==3&&prior==(formation.rear()?c.troops[0]:0),"strength changed");
        check(list.foot()==formation.foot()&&list.bow()==formation.bow()&&list.horse()==formation.horse(),"wrong opening orders");
        layouts++;
    }
    private static void allOrders(boolean narrow){
        var c=field(troop(),narrow);long seed=c.random;
        var original=c.lineup.deploy(c,9,c.count(),false);
        var snap=preview(c);
        check(snap.equals(preview(c))&&seed==c.random,"unstable ground");
        check(snap.enemyArchers()==6&&snap.enemyHorse()==4&&snap.enemyFoot()==9,"enemy count");
        check(defaults(c,snap)==pack(WALL,LOOSE,narrow?HOLD:WHEEL,false),"wrong defaults");
        int total=0;
        for(int n=0;n<1024;n++){
            int s=ticket(c,snap,n);int horse=order(n,HORSE);
            boolean legal=allows(FOOT,order(n,FOOT))&&allows(BOW,order(n,BOW))&&allows(HORSE,horse)&&
                (!narrow||horse!=WHEEL);
            check(legal==(s>=0),"permitted "+n);
            if(!legal)continue;
            var selected=authorize(c,n,s);
            check(selected!=null&&selected.field().equals(snap.field()),"server disagreed");
            seats(c,selected);total++;
        }
        check(total==(narrow?120:160),"tactical variants "+total);
        check(c.lineup.deploy(c,9,c.count(),false).equals(original)&&c.random==seed&&c.roster.valid(c),"permanent changes");
    }
    private static void stale(){
        var c=field(troop(),false);var p=c.parties.get(c.encounter);
        int a=pack(HOLD,CHARGE,FOLLOW,true),seal=ticket(c,preview(c),a);
        check(authorize(c,a,seal)!=null,"fixture");
        for(int d:new int[]{1,2,4,8,16,32,64,128,256,512,1024,Integer.MIN_VALUE}){
            check(authorize(c,d^a,seal)==null&&authorize(c,a,d^seal)==null,"tampered order");
        }
        p.count++;check(authorize(c,a,seal)==null,"enemy changed");p.count--;
        p.x+=1;check(authorize(c,a,seal)==null,"enemy moved");p.x-=1;
        c.time++;check(authorize(c,a,seal)==null,"late ticket");c.time--;
        c.battles++;check(authorize(c,a,seal)==null,"settled");c.battles--;
        c.company.issued=0;check(authorize(c,a,seal)==null,"armour changed");c.company.issued=15;
        c.roster.wound(c,2,0);c.troops[2]--;c.company.wounded[2]++;
        check(authorize(c,a,seal)==null,"wounded officer");
        var newOrder=authorize(c,a,ticket(c,preview(c),a));
        seats(c,newOrder);
        check(c.lineup.leading(c,BOW).id!=10&&c.lineup.leader(BOW)==10,"acting office made permanent");
        c.mission.type=FieldMission.ESCORT;check(preview(c)==null,"mission");
        c.mission.type=FieldMission.NAVAL;check(preview(c)==null,"naval");c.mission.type=0;
        c.domain.siege=1;check(!available(c),"siege");c.domain.siege=-1;
        p.kind=Dominion.GATE;check(!available(c),"gate");
        p.kind=1;p.expedition=false;p.denUntil=c.time+Campaign.PER_DAY;
        check(!available(c),"camp battle");
        p.denUntil=0;c.raidWatch=true;c.time=20*Campaign.PER_HOUR;
        check(!available(c),"camp defence");c.raidWatch=false;
        c.encounter=-1;check(!available(c),"left encounter");
    }
    private static void sparse(){
        var c=field(Campaign.create(143748L),false);var snap=preview(c);
        check(ticket(c,snap,pack(HOLD,CHARGE,CHARGE,false))>=0,"militia-only order");
        check(ticket(c,snap,pack(HOLD,CHARGE,CHARGE,true))<0,"no infantry split");
        check(ticket(c,snap,pack(WALL,FOLLOW,CHARGE,false))<0,"empty archers");
        check(ticket(c,snap,pack(FOLLOW,CHARGE,WHEEL,false))<0,"empty cavalry");
        var enemy=c.parties.get(c.encounter);
        for(int kind:new int[]{1,2,Dominion.NOBLE})for(boolean expedition:new boolean[]{false,true}){
            enemy.kind=kind;enemy.expedition=expedition;enemy.count=24;
            var counts=preview(c);
            check(counts.enemyHorse()==(kind==Dominion.NOBLE?4:expedition?6:0),"horses");
            check(counts.enemyArchers()==(kind==Dominion.NOBLE?8:6),"archers");
        }
        var town=Realm.PLACES[1];c.setFoot(town.bx(),town.bz(),true);
        var plan=ground(Terrain.atlas(c.seed),town.bx(),town.bz(),enemy);
        check(plan.z()==town.bz()-72&&plan.x()==town.bx()&&plan.files()==8,"settlement ground");
        c.troops=new int[4];check(!available(c),"empty army");
    }
    private static void positions(){
        for(int f:new int[]{3,5,8,9}){
            var field=new FieldPlan(0,0,0,1,f,f==3);
            for(int count=2;count<=40;count++)for(int militia=1;militia<count;militia++){
                var distinct=new HashSet<Integer>();
                for(int i=count-militia;i<count;i++){
                    var at=fallback(field,i,count,militia);
                    int x=field.bx(at.lane(),at.along()),z=field.bz(at.lane(),at.along());
                    check(z<=-7&&Math.abs(x)<=f&&distinct.add(x+256*z),"overlapping rear "+f+"/"+count+"/"+militia);
                }
            }
        }
    }
    private static void roundTrip()throws Exception{
        try{
            var codec=Class.forName("com.google.gson.Gson");var gson=codec.getConstructor().newInstance();
            var write=codec.getMethod("toJson",Object.class);var read=codec.getMethod("fromJson",String.class,Class.class);
            for(boolean bridge:new boolean[]{false,true}){
                var c=field(troop(),bridge);String before=(String)write.invoke(gson,c);
                int draft=pack(HOLD,LOOSE,HOLD,true),seal=ticket(c,preview(c),draft);
                var saved=(Campaign)read.invoke(gson,before,Campaign.class);loads++;
                check(authorize(saved,draft,seal)!=null&&write.invoke(gson,saved).equals(before),"save mutation");
            }
        }catch(ClassNotFoundException ignored){}
    }
    public static void main(String[] args)throws Exception{
        check(!Deployment.warning(null)&&!Deployment.warning("战场")&&
            Deployment.warning(Deployment.STALE)&&Deployment.warning(Deployment.TOO_FAR),"wrong deployment notice");
        check(Practice.debrief(null).isEmpty()&&Practice.debrief("unrelated").isEmpty()&&
            Practice.debrief("演武 · a").equals("a")&&Practice.debrief("演武　b").equals("b")&&
            Practice.debrief(Practice.HEADER+"c").equals("c"),"obsolete drill prefix");
        allOrders(false);allOrders(true);stale();sparse();positions();roundTrip();
        System.out.println("DeploymentChecks OK checks="+checks+" layouts="+layouts+" saves="+loads);
    }
}
