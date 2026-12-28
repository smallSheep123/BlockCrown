package cn.blockcrown.sim;

import java.util.Arrays;

/** All sides are debited from the same field once. A command simulation
 * (no witness) keeps its old estimate; a zero-loss field is not an estimate. */
public final class AttritionChecks {
    private static final FieldDeeds WITNESS=new FieldDeeds(0,0,0,0,-1,-1);
    private static int checks;
    private static void check(boolean ok,String why){
        checks++;
        if(!ok)throw new AssertionError(why);
    }
    private static Campaign fresh(){
        var c=Campaign.create(143748L);
        c.renown=80;c.gold=600;
        c.roster.recruit(c,1,7,0,"征兵");
        c.roster.recruit(c,2,3,0,"征兵");
        return c;
    }
    private static void field(int lost,boolean retire,boolean camp){
        var c=fresh();
        c.setFoot(7025,5236,false);
        var p=camp?c.parties.stream().filter(q->q.kind==1&&!q.expedition&&q.count>0).findFirst().orElseThrow():Dominion.lord(c,4);
        p.count=10;p.camp=-1;p.inactiveUntil=0;p.x=c.x;p.y=c.y;
        if(camp)p.denUntil=c.time+12*Campaign.PER_HOUR;
        int departure=p.denUntil;
        c.intercept(c.parties.indexOf(p));
        check(c.defence()==-1&&(!camp||Raid.mode(c)!=Raid.FIELD),"wrong encounter");
        int[] ids=c.roster.people(c).stream().filter(m->m.status==Roster.READY).mapToInt(m->m.id).toArray();
        int id=c.roster.people(c).stream().filter(m->m.role==1).findFirst().orElseThrow().id;
        int[] scores=new int[ids.length];int personal=lost>0?1:0;
        int other=Math.min(10,Math.max(0,lost))-personal;
        scores[0]=other;
        c.roster.field(ids,new int[]{id},scores);
        var observed=new Campaign.WallReport(new int[4],0,lost,false);
        c.finishBattle(false,new int[]{0,1,0,0},personal,0,observed,WITNESS,retire);
        var rec=c.fieldRecord;
        int survivors=10-other-personal;
        check(p.count==survivors,"enemies resurrected or charged twice: "+lost+" -> "+p.count);
        check(rec.valid()&&rec.personal()&&!rec.won()&&rec.opponents()==10&&rec.kills()==personal,
            "receipt should retain original strength and only the player's own kills");
        check(rec.roll().stream().mapToInt(FieldRecord.Soldier::kills).sum()==other,"company kills");
        check(rec.dead()+rec.wounded()+rec.captured()==1&&c.roster.get(c,id).status!=Roster.READY,"own soldier");
        check(c.encounter<0&&c.battles==1&&c.victories==0,"wrong battle state");
        if(survivors==0){
            check(p.inactiveUntil>=c.time+2*Campaign.PER_DAY+(camp?Raid.SCATTER:0)&&p.denUntil==0,"routed unit");
        }else{
            check(p.inactiveUntil==0&&p.denUntil==departure,"survivors lost their existing orders");
            if(camp)check(Raid.hours(c,p)>0,"abandoned an active camp");
        }
        int coins=c.gold;
        c.finishBattle(false,new int[4],0,0,observed,WITNESS,true);
        check(c.gold==coins&&p.count==survivors&&c.battles==1,"duplicate settlement");
    }
    private static void assault(boolean field,boolean contact){
        var c=fresh();
        var place=Realm.PLACES[0];
        c.setFoot(place.bx(),place.bz(),false);
        var site=c.sites.get(0);
        check(!site.town&&c.here==0,"village");
        site.watch=new int[]{4,3,2,0};
        int wall=site.wall;
        c.command("invest",0,0);c.command("storm",0,0);
        check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"storm "+c.message);
        var gate=c.parties.get(c.encounter);
        int[] watch=contact?new int[]{0,1,0,0}:new int[4];
        c.finishBattle(false,new int[4],0,0,field?new Campaign.WallReport(watch,0,0,false):null,field?WITNESS:null,true);
        if(field)check(Arrays.equals(site.watch,new int[]{4,contact?2:3,2,0})&&site.wall==wall,"wrong village watch");
        else check(site.guards()==9-c.count()/4,"command estimate changed");
        check(gate.count==0&&c.domain.siege<0&&c.encounter<0,"stale temporary party");
        check(c.fieldRecord.opponents()==9&&c.fieldRecord.summary().stream().noneMatch(t->t.contains("守军阵亡")),
            "opposing watch reported as allies");
    }
    private static void relief(){
        var c=fresh();
        c.career.realm=0;
        var place=Realm.PLACES[1];
        c.setFoot(place.bx(),place.bz(),false);
        var s=c.sites.get(1);
        var p=Dominion.lord(c,4);
        p.count=14;p.camp=1;p.x=c.x;p.y=c.y;
        s.watch=new int[]{5,4,3,0};
        c.command("relieve",1,0);
        check(c.defence()==1,"relief "+c.message);
        c.finishBattle(false,new int[4],0,0,new Campaign.WallReport(new int[]{0,0,1,0},0,3,false),WITNESS,true);
        check(p.count==11&&s.guards()==11&&s.watch[2]==2&&s.faction==0,"relief debited twice");
        check(c.fieldRecord.opponents()==14&&c.fieldRecord.summary().contains("守军阵亡 1 人"),"friendly watch");
    }
    private static Campaign villagers(){
        var c=fresh();
        c.career.realm=0;c.career.rank=6;
        var place=Realm.PLACES[0];
        c.setFoot(place.bx(),place.bz(),false);
        var village=c.sites.get(0);
        village.lord=Dominion.HOLDER;village.watch=new int[]{4,0,2,0};
        c.command("garrison",1,1);
        check(village.watch[1]==1&&c.roster.postedSlot(c,0,1,0)!=null,"guard never posted");
        var p=Dominion.lord(c,4);
        p.count=14;p.camp=0;p.x=c.x;p.y=c.y;
        c.command("relieve",0,0);
        check(c.defence()==0&&c.opposition()==14&&!Deployment.available(c),"village front "+c.message);
        return c;
    }
    private static void villageDefence(){
        for(int outcome=0;outcome<3;outcome++){
            var c=villagers();
            var p=Dominion.lord(c,4);
            var s=c.sites.get(0);
            int n=c.count(),wall=s.wall;
            var watch=c.roster.station(c,0).get(0);
            var loss=outcome==2?s.watch.clone():new int[]{0,1,0,0};
            c.roster.field(new int[]{watch.id},new int[]{watch.id},new int[]{1});
            c.finishBattle(outcome==0,new int[4],0,0,new Campaign.WallReport(loss,0,2,false),WITNESS,outcome>0);
            check(s.wall==wall&&c.count()==n&&c.fieldRecord.dead()==0&&c.fieldRecord.wounded()==0,"guard charged to company");
            check(watch.status==Roster.DEAD&&watch.fights==1&&watch.kills==1,"named watch casualty");
            if(outcome==0)check(p.count==0&&s.faction==0&&s.guards()==6,"village freed");
            if(outcome==1)check(p.count==12&&s.faction==0&&s.guards()==6&&p.camp==0&&c.here!=0,
                "village still resisting");
            if(outcome==2)check(s.faction==p.faction&&p.count+s.guards()==12&&s.guards()>0,"vacant village not taken");
        }
        var c=villagers();
        var s=c.sites.get(0);
        int wall=s.wall;
        Dominion.lord(c,4).count=2;
        c.command("auto",0,0);
        check(c.victories==1&&s.faction==0&&s.wall==wall&&c.fieldRecord.walled(),"village relief simulation");
    }
    private static void legacy(){
        var c=fresh();
        var p=Dominion.lord(c,4);
        c.intercept(c.parties.indexOf(p));
        int n=p.count;
        c.finishBattle(false,new int[4],4,0,null);
        check(p.count==n,"legacy count inferred from player score");
        c.intercept(c.parties.indexOf(p));
        int gold=c.gold,bonus=8+n*4+p.purse;
        c.finishBattle(true,new int[4],1,0,new Campaign.WallReport(new int[4],0,3,false),WITNESS);
        check(c.victories==1&&p.count==0&&c.gold==gold+bonus&&c.fieldRecord.opponents()==n,"wrong victory strength");
    }
    public static void main(String[] args){
        for(int n:new int[]{-1,0,1,4,9,10,15})
            for(int scenario=0;scenario<4;scenario++)field(n,(scenario&1)!=0,(scenario&2)!=0);
        assault(true,false);assault(true,true);assault(false,false);relief();villageDefence();legacy();
        System.out.println("ATTRITION_OK checks="+checks);
    }
}
