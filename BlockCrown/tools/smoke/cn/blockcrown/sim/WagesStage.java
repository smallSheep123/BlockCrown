package cn.blockcrown.sim;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.MusterRoll.*;
import static cn.blockcrown.sim.Lineup.*;

/** Isolated preconditions for the GUI drill. Uses the ordinary dawn, the
 * named field ledger and the same assault settlement as the live campaign. */
public final class WagesStage {
    public static final int KEEP=8,LEAD=4,GUARD=5;
    public static final int CREDIT=0,TRAIN=1,ASSAULT=2,JUNIOR=3,MISSED=4,GRACE=5,DUE=6,LATE=7,RESTORE=8;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static Stories.Option option(Campaign c,int page,int answer){
        return Arrays.stream(Council.page(c,page).options()).filter(x->(x.packet()&31)==answer).findFirst().orElseThrow();
    }
    private static void recruit(Campaign c,int rank){
        check(c.here==0&&c.count()==3&&c.battles==0,"fresh home required");
        c.command("oath",0,0);c.command("council",OATH,option(c,OATH,1).packet());
        check(c.career.rank==1&&c.career.realm==0,"oath");
        c.career.rank=rank;c.gold=700;c.xp=170;c.sites.get(0).recruits=12;
    }
    private static void assault(Campaign c,boolean ours){
        c.setFoot(Realm.PLACES[KEEP].bx(),Realm.PLACES[KEEP].bz(),true);
        check(c.here==KEEP,"wrong fort");
        int size=c.count();
        c.command("invest",0,0);c.command("storm",0,0);
        check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"no assault");
        int[] ids=c.roster.people(c).stream().mapToInt(m->m.id).toArray(),kills=new int[ids.length];
        kills[LEAD-1]=1;
        c.roster.field(ids,new int[0],kills);
        c.finishBattle(true,new int[4],0,0,null,new FieldDeeds(0,0,0,0,-1,-1));
        var watch=c.sites.get(KEEP);
        check(c.encounter<0&&c.fieldRecord.won()&&c.fieldRecord.roll().size()==size,"bad award");
        check((watch.lord==Dominion.HOLDER)==ours&&watch.guards()==(ours?4:0)&&
            c.count()==size-watch.guards(),"soldiers missing at "+watch.name);
        if(ours){
            Roster.Man m=c.roster.get(c,LEAD);
            check(m.kills==4&&m.fights==4&&m.issued(c)&&c.lineup.leading(c,FOOT)==m,"captain lost");
            for(int id=GUARD;id<=8;id++)check(c.roster.get(c,id).post==KEEP,"wrong post "+id);
        }
    }
    public static void prepare(Campaign c,int step){
        switch(step){
            case CREDIT->recruit(c,5);
            case TRAIN->{
                check(c.count()==4,"need first recruit");
                c.command("promote",LEAD,1);c.command("issue",1,1);
                for(int i=0;i<3;i++){
                    c.roster.field(new int[]{LEAD},new int[0],new int[]{1});
                    c.roll.operationLoss(c,true,new int[4],0);c.battles++;
                }
                c.command("hire",4,0);
                var m=c.roster.get(c,LEAD);
                check(m.issued(c)&&m.role==1&&m.fights==3&&c.count()==8,"new squad");
            }
            case ASSAULT->assault(c,true);
            case JUNIOR->{recruit(c,3);c.command("hire",5,0);assault(c,false);}
            case MISSED->{
                c.gold=0;c.renown=24;c.morale=90;c.cargo[0]=23;
                c.spendHours(72);c.roll.camp(c);
                check(c.day()==4&&c.roll.owed()==9&&c.roll.paySheet()==ARREARS,"arrears petition "+c.roll.payStatus());
                c.gold=100;
            }
            case GRACE->{
                c.spendHours(48);
                check(c.gold==94&&c.roll.owed()==9,"early payroll "+c.gold+" / "+c.roll.owed());
            }
            case DUE->{
                c.spendHours(24);
                check(c.gold==82&&c.roll.owed()==0&&c.log.stream().anyMatch(s->s.contains("补发 9 银")),"due day");
            }
            case LATE->{
                c.gold=0;c.spendHours(24);c.gold=80;
                check(c.roll.owed()==3&&c.roll.paySheet()==SERVICE&&c.here==0,"second shortage");
            }
            case RESTORE->{}
            default->throw new AssertionError("unknown stage "+step);
        }
        check(c.paused&&c.encounter<0&&c.roster.valid(c)&&c.roll.valid(c)&&c.fieldRecord.valid(),"invalid stage "+step);
    }
}
