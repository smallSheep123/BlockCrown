package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_HOUR;
import static cn.blockcrown.sim.Dominion.*;

/** Holding a wall through the end of the watch is neither a rout nor
 * annihilation. Both armies pay their real losses, including both wings. */
public final class ReliefWatchChecks {
    private static int checks;
    private static final int SITE=1;
    private static final FieldDeeds DEEDS=new FieldDeeds(2,1,0,0,-1,-1);
    private static void check(boolean ok,String why){
        checks++;
        if(!ok)throw new AssertionError(why);
    }
    private static Campaign muster(boolean second,boolean auxiliary){
        var c=Campaign.create(143748L);
        var s=Realm.PLACES[SITE];
        c.setFoot(s.bx(),s.bz(),true);
        c.career.enlist(c);
        check(c.career.realm==0,"realm");
        c.career.rank=6;c.career.detach();
        c.gold=841;c.renown=61;c.troops=new int[]{7,5,0,0};
        c.roster.people(c);
        c.tales.companion=1;
        var gate=c.sites.get(SITE);
        gate.lord=HOLDER;gate.watch=new int[]{0,1,0,0};gate.wall=78;gate.protectedUntil=0;
        c.command("garrison",1,1);c.command("garrison",1,1);
        check(gate.watch[1]==3&&c.troops[1]==3,"two posted men");
        c.domain.siegeTrain.stock(SITE);
        if(auxiliary){
            var friend=lord(c,0);friend.x=c.x;friend.y=c.y;friend.count=7;
            c.career.attached=c.parties.indexOf(friend);
        }
        var lead=lord(c,4);
        lead.x=c.x;lead.y=c.y;lead.count=6;lead.camp=SITE;lead.path.clear();lead.intent=Strategy.ORDER;lead.readyAt=c.time;
        var wing=lord(c,5);
        wing.count=5;wing.x=c.x+(second?0:2);wing.y=c.y;
        wing.path.clear();wing.destination=SITE;wing.intent=Strategy.STORM;
        var n=c.war.nations[2];n.policy=WarCouncil.SIEGE;n.general=4;n.wing=5;n.target=SITE;
        c.command("relieve",SITE,0);
        check(c.defence()==SITE&&c.opposition()==(second?11:6),"real relief "+c.message);
        return c;
    }
    private static Campaign.WallReport report(int lost,int wing,boolean breach){
        return new Campaign.WallReport(new int[]{0,1,0,0},breach?28:8,lost,breach,false,0,wing,true);
    }
    private static void hold(boolean wing,boolean breach,int leadLost,int wingLost){
        var c=muster(wing,true);
        var at=c.sites.get(SITE);int time=c.time,silver=c.gold,xp=c.xp,renown=c.renown;
        int casualties=c.war.nations[0].loss,enemy=c.war.nations[2].loss;
        var posted=c.roster.station(c,SITE);
        var dead=posted.get(0);var kept=posted.get(1);
        var all=new ArrayList<>(c.roster.people(c));all.addAll(posted);
        int[] ids=all.stream().mapToInt(m->m.id).toArray();
        int[] down=all.stream().filter(m->m.role==1&&m!=kept).mapToInt(m->m.id).toArray();
        check(down.length==4,"roster");
        c.roster.field(ids,down,new int[ids.length]);
        int loss=leadLost+wingLost,left=c.opposition()-loss;
        int[] cargo=c.cargo.clone();
        var r=report(loss,wingLost,breach);
        c.finishBattle(false,new int[]{0,3,0,0},Math.min(loss,2),2,r,DEEDS);
        check(c.time==time&&c.paused&&c.here==SITE&&at.lord==HOLDER&&at.faction==0&&c.encounter<0,"map and clock");
        check(c.gold==silver&&c.xp==xp&&c.renown==renown&&Arrays.equals(cargo,c.cargo)&&c.career.wounds==0,"no defeat costs or victory rewards");
        check(at.guards()==2&&at.wall==78-r.damage()&&!c.domain.siegeTrain.fortified(SITE),"watch stores and gate");
        check(c.war.nations[0].loss-casualties==6&&c.war.nations[2].loss-enemy==loss,"once per side");
        check(c.count()==7&&lord(c,0).count==5&&c.career.attached==c.parties.indexOf(lord(c,0)),"allied groups");
        check(dead.status==Roster.DEAD&&kept.status==Roster.POSTED&&kept.fights==1&&kept.post==SITE,"watch identities");
        check(6-leadLost==lord(c,4).count&&5-wingLost==lord(c,5).count,"retained wings");
        var leader=leadLost==6?lord(c,5):lord(c,4);
        check(leader.readyAt==time+6*PER_HOUR&&leader.camp==SITE&&c.domain.besieger(c,SITE)==c.parties.indexOf(leader),"reforming");
        check(c.battles==1&&c.victories==0&&c.roll.battles==1&&c.roll.sieges==1&&c.roll.rollPending(),"service");
        check(c.career.personalKills==Math.min(loss,2)&&c.career.parries==2,"deeds");
        var log=c.fieldRecord;
        check(log.repulsed()&&!log.won()&&log.title().equals("守住")&&log.valid()&&c.roster.valid(c)&&c.wagon.valid(c),"valid");
        check(c.battleNotice()&&c.message.contains("围军余 "+left+" 人")&&log.summary().stream().anyMatch(line->line.contains("围军剩余 "+left+" 人")),"survivors");
        check(c.chronicle.pages.get(0).key==0&&c.wagon.memory(c,1).isEmpty()&&!c.spoils.can(log),"no false memory or salvage");
        c.finishBattle(false,new int[]{0,3,0,0},1,2,r,DEEDS);
        c.command("relieve",SITE,0);c.meet(c.parties.indexOf(leader));
        if(wing&&leadLost<6)c.meet(c.parties.indexOf(lord(c,5)));
        check(c.battles==1&&c.encounter<0&&c.count()==7&&at.guards()==2,"duplicate report or immediate replay");
        c.time=time+6*PER_HOUR-1;c.command("relieve",SITE,0);
        check(c.encounter<0,"one tick early");
        c.time++;c.command("relieve",SITE,0);
        check(c.defence()==SITE&&c.opposition()==left,"next attack "+c.message);
        c.finishBattle(true,new int[4],1,0,new Campaign.WallReport(new int[4],0,left,breach),DEEDS);
        check(c.fieldRecord.won()&&!c.fieldRecord.repulsed()&&c.victories==1&&c.fieldRecord.valid(),"record did not reset");
        check(c.war.nations[2].loss-enemy==left+loss&&c.wagon.memory(c,1).isEmpty(),"next wave debit");
    }
    private static void clock(){
        var c=muster(false,false);
        var lead=lord(c,4);int start=c.time;
        // This scenario has only a single live expedition.
        c.war.nations[2].wing=-1;
        for(var p:c.parties)if(p!=lead&&(p.kind==NOBLE||p.kind==2)){
            p.count=0;p.readyAt=p.inactiveUntil=c.time+120;
        }
        c.finishBattle(false,new int[4],0,0,report(1,0,false),DEEDS);
        c.spendHours(5);
        check(c.time==start+50&&c.encounter==-1&&lead.count==5,"world advance "+c.message);
        c.spendHours(1);
        check(c.time==start+60&&c.encounter==c.parties.indexOf(lead)&&c.defence()==SITE,"sixth campaign hour "+c.message);
    }
    private static void invalid(){
        for(int i=0;i<6;i++){
            var c=muster(false,false);int old=c.encounter;
            var r=new Campaign.WallReport(new int[4],13,i==5?6:0,true,i==2,0,0,true);
            if(i==4)c.parties.get(old).camp=-1;
            c.finishBattle(i==0,new int[4],0,0,r,i==3?null:DEEDS,i==1);
            check(c.encounter==old&&c.battles==0&&c.sites.get(SITE).wall==78&&c.domain.siegeTrain.fortified(SITE),"invalid "+i);
        }
    }
    private static void archive() throws Exception{
        Class<?> codec;
        try{codec=Class.forName("com.google.gson.Gson");}catch(ClassNotFoundException optional){return;}
        var c=muster(false,false);c.finishBattle(false,new int[4],0,0,report(1,0,true),DEEDS);
        Object gson=codec.getConstructor().newInstance();
        String raw=(String)codec.getMethod("toJson",Object.class).invoke(gson,c);
        var read=(Campaign)codec.getMethod("fromJson",String.class,Class.class).invoke(gson,raw,Campaign.class);
        check(read.fieldRecord.repulsed()&&read.fieldRecord.valid()&&read.wagon.valid(read),"resume");
        read.command("relieve",SITE,0);
        check(read.encounter<0&&read.fieldRecord.summary().equals(c.fieldRecord.summary()),"resume cooldown");
        var prior=muster(false,false);prior.finishBattle(false,new int[4],0,0,new Campaign.WallReport(new int[4],5,1,false),DEEDS,true);
        raw=(String)codec.getMethod("toJson",Object.class).invoke(gson,prior.fieldRecord);
        raw=raw.replace("\"repulsed\":false,","");
        var old=(FieldRecord)codec.getMethod("fromJson",String.class,Class.class).invoke(gson,raw,FieldRecord.class);
        check(!old.repulsed()&&old.valid()&&old.title().equals("撤军")&&!prior.wagon.memory(prior,1).isEmpty(),"old withdrawal");
    }
    public static void main(String[] args)throws Exception{
        invalid();clock();archive();
        for(boolean breach:new boolean[]{false,true}){
            hold(false,breach,0,0);hold(false,breach,5,0);
            hold(true,breach,2,3);hold(true,breach,6,3);hold(true,breach,2,5);
        }
        System.out.println("RELIEF_WATCH_OK checks="+checks+" regroups=6h noSpoils=true noRout=true");
    }
}
