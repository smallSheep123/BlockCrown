package cn.blockcrown.sim;

import static cn.blockcrown.sim.SiegeTrain.*;

/** Test deployed inventory, live speakers, and one queue per real siege.
 * The text source remains the approved manuscript, including punctuation. */
public final class SiegeCallsChecks {
    private static int checks;
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        checks++;
    }
    private static void field(Campaign c){
        for(int gear=0;gear<16;gear++){
            var calls=new SiegeCalls(c,false,1);
            int mask=0,last=-100;
            for(int t=0;t<=500;t++){
                var line=calls.take(t,(gear&1)!=0,(gear&2)!=0?5:0,(gear&4)!=0,(gear&8)!=0?4:0,7);
                if(line==null)continue;
                int bit=1<<line.kit();
                check((gear&bit)!=0&&(mask&bit)==0,"missing or duplicate equipment");
                check(t>=10&&t-last>=30,"simultaneous calls");
                String actor=switch(line.kit()){case LADDERS->"石满";case POTS->"阿粟";default->"工匠";};
                check(line.by().equals(actor)&&line.text().equals(actor+"："+LandingWords.EQUIP[line.kit()]),"wrong speaker");
                mask|=bit;last=t;
            }
            check(mask==gear&&!calls.due(512),"undeployed or omitted equipment "+gear);
        }
        var lost=new SiegeCalls(c,false,1);
        check(lost.take(20,true,5,true,4,7).kit()==0,"ram");
        var other=lost.take(80,false,0,true,4,5);
        check(other.kit()==LADDERS&&other.by().equals("老卒"),"destroyed gun or fallen climber");
        check(lost.take(130,false,0,true,0,7)==null&&!lost.due(300),"restocked or repeated after destruction");
    }
    private static void stores(Campaign c){
        var train=c.domain.siegeTrain;
        String full="小杵：“送来石弹六枚，火罐四只。用一只划一只。”";
        check(LandingWords.EQUIP[MAGAZINE].contains("{石弹}")&&LandingWords.EQUIP[MAGAZINE].contains("{火罐}"),
            "missing stock fields");
        train.stock(1);
        check(new SiegeCalls(c,true,2).take(26,true,6,true,6,7)==null,"borrowed neighbour's magazine");
        for(int stones=0;stones<=6;stones++)for(int pots=0;pots<=6;pots++){
            var calls=new SiegeCalls(c,true,1);
            var line=calls.take(20,true,stones,true,pots,7);
            check((line!=null)==(stones>0&&pots>BASE_POTS),"no platform or missing supplies");
            if(line!=null)check(line.kit()==MAGAZINE&&line.text().equals(full
                    .replace("六枚","零一二三四五六".charAt(stones)+"枚").replace("四只","零一二三四".charAt(pots-BASE_POTS)+"只")),
                    "quoted stock did not match physical stock");
            if(stones==6&&pots==6)check(line.text().equals(full),"included the wall's old pots");
            check(!calls.due(100),"enemy siege engines or double issue");
            var delayed=new SiegeCalls(c,true,1);
            delayed.issued(WALL_STONES,BASE_POTS+WALL_POTS);
            delayed.issued(stones,pots);
            var after=delayed.take(92,true,stones,true,pots,7);
            check((after!=null)==(stones>0&&pots>BASE_POTS),"missing current equipment check");
            if(after!=null)check(after.text().equals(full),"discounted early shots from consignment");
        }
        var shortLoad=new SiegeCalls(c,true,1);
        shortLoad.issued(4,BASE_POTS+3);
        check(shortLoad.take(50,false,2,false,BASE_POTS+2,0).text().equals("老卒："+full
                .split("：",2)[1].replace("六枚","四枚").replace("四只","三只")),"partial shipment");
        var noPad=new SiegeCalls(c,true,1);
        noPad.issued(0,BASE_POTS+WALL_POTS);
        check(noPad.take(50,true,6,true,6,7)==null,"no platform at deployment");
        train.spent(1);
        check(new SiegeCalls(c,true,1).take(26,true,6,true,2,7)==null,"already spent magazine");
        train.stock(1,false);
        train.stock(1);
        check(!train.delivered(1)&&train.fortified(1)&&new SiegeCalls(c,true,1).take(26,true,6,true,6,7)==null,
                "credited public sale to player");
        train.spent(1);
    }
    private static SiegeCalls.Report cohort(Campaign c,int id,int mask){
        return new SiegeCalls(c,id==2,1).take(20,false,id==2?6:0,id==1,id==1?0:4,mask);
    }
    private static void speakers(Campaign c)throws ReflectiveOperationException{
        c.domain.siegeTrain.stock(1);
        for(int id=0;id<3;id++){
            check(cohort(c,id,7).by().equals(ComradeLook.name(id)),"ready speaker");
            check(cohort(c,id,7^(1<<id)).by().equals("老卒"),"fallen but not yet written to roll");
            for(int away=Cohort.WOUNDED;away<=Cohort.DEAD;away++){
                c.roll.cohort.status[id]=away;
                check(cohort(c,id,7).by().equals("老卒"),"unavailable speaker "+id+"/"+away);
            }
            c.roll.cohort.status[id]=Cohort.READY;
        }
        int[] saved=c.troops;c.troops=new int[4];
        for(int id=0;id<3;id++)check(cohort(c,id,7).by().equals("老卒"),"missing seat");
        c.troops=saved;
        c.tales.companion=0;c.tales.links[0].phase=Tales.FRIEND;
        c.tales.links[3].phase=Tales.FRIEND;
        check(new SiegeCalls(c,false,1).take(20,true,5,false,0,7).by().equals("工匠"),"friend not in party");
        c.tales.riders=1<<3;
        var calls=new SiegeCalls(c,false,1);
        check(calls.take(20,true,5,false,0,7).by().equals(Roadfolk.ALL[3].name()),"second travelling companion");
        check(calls.take(75,true,5,false,0,7).by().equals(Roadfolk.ALL[3].name()),"gun call");
        var ledger=Stories.class.getDeclaredField("ledger");ledger.setAccessible(true);
        var p=new Stories.Progress();
        ((Stories.Progress[])ledger.get(c.stories))[3]=p;
        p.completed=4;p.pick=new int[]{1,1,1,2};
        check(c.stories.silent(3)&&new SiegeCalls(c,false,1).take(20,true,5,false,0,7).by().equals("工匠"),"silent smith");
        p.pick[3]=1;p.retired=true;
        check(new SiegeCalls(c,false,1).take(20,false,5,false,0,7).by().equals("工匠"),"left party");
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        Campaign c=Campaign.create(143748);
        field(c);stores(c);speakers(c);
        System.out.println("SIEGE_CALLS_OK checks="+checks+" assault=16 guards=49 speakers=5");
    }
}
