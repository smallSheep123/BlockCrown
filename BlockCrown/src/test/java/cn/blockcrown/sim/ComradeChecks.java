package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.HashSet;
import static cn.blockcrown.sim.ComradeLook.*;

/** The same roster is read by the journal, the small road party and the real field. */
public final class ComradeChecks {
    private static int checks;
    private static void check(boolean ok,String hint){checks++;if(!ok)throw new AssertionError(hint);}
    private static Campaign fresh(){
        var c=Campaign.create(143748L);
        c.gold=5000;c.xp=5000;
        check(c.here==0&&c.count()==3,"fresh campaign");
        return c;
    }
    private static void compare(Campaign c){
        int ready=0;
        var field=new HashSet<Slot>();
        var faces=new HashSet<Integer>();
        for(int i=0;i<COUNT;i++){
            if(present(c,i))ready|=1<<i;
            check(present(c,i)==(c.roll.status(i)==0),"active seat "+i);
            check(faces.add(visage(c.seed,i))&&face(c.seed,i)>=0&&face(c.seed,i)<8,"distinct ordinary face");
        }
        int mask=0;
        for(int r=0;r<4;r++)for(int i=0;i<c.troops[r];i++){
            Slot slot=slot(c,r,i);
            check(field.add(slot),"duplicate seat");
            if(slot.member()<0){
                check(slot.number()>COUNT,"anonymous man borrowed a comrade's face");
                continue;
            }
            int id=slot.member();
            check((mask&1<<id)==0&&slot.role()==role(c,id)&&slot.number()==id+1,"wrong field seat");
            check(equipped(c,id)==c.company.uses(r),"livery");
            mask|=1<<id;
        }
        check(mask==ready,"field roster");
        var road=retinue(c);
        check(road.size()==Math.min(c.count(),6)&&field.containsAll(road)&&
            new HashSet<>(road).size()==road.size(),"road seats");
        int close=0;
        for(var man:road)if(man.member()>=0)close|=1<<man.member();
        check(close==ready,"named troops hidden in the rear");
        for(int cap:new int[]{0,1,2,3,12,40,c.count()}){
            int[] brought=deployment(c,cap);
            check(Arrays.stream(brought).sum()==Math.min(c.count(),cap),"mission quota");
            int deployed=0;
            for(int r=0;r<4;r++){
                check(brought[r]>=0&&brought[r]<=c.troops[r],"mission strength");
                for(int i=0;i<brought[r];i++){
                    int id=member(c,r,i);
                    if(id>=0)deployed|=1<<id;
                }
            }
            check((deployed&~ready)==0&&Integer.bitCount(deployed)==Math.min(Integer.bitCount(ready),cap),
                "lost a comrade in a small detachment");
        }
    }
    private static void promotions(){
        var c=fresh();
        compare(c);
        int[] role={3,1,2};
        for(int i=0;i<COUNT;i++){
            check(name(i).equals(new String[]{"阿粟","石满","小杵"}[i]),"name");
            c.command("upgrade",role[i],1);c.command("issue",role[i],1);
            check(role(c,i)==role[i]&&equipped(c,i),"promotion "+i);
            check(visage(c.seed,i)==Visage.soldier(c.seed,-1,0,i+1)&&face(c.seed,i)==Terrain.hash(c.seed,-1,i+1)%8,
                "original face changed");
            compare(c);
        }
        c.command("issue",1,0);check(!equipped(c,1),"return armour");
        c.troops[3]+=12;c.troops[1]+=17;c.troops[0]+=6;
        compare(c);
        var before=retinue(c);
        c.command("council",351,Council.page(c,351).options()[0].packet());
        check(c.roll.status(1)==3,"sent home");
        compare(c);
        c.troops[3]-=12;c.troops[1]-=17;c.troops[0]-=6;
        c.command("council",351,Council.page(c,351).options()[0].packet());
        check(present(c,1)&&before.containsAll(retinue(c)),"recalled as someone else");
        compare(c);
    }
    private static void fieldLoss(){
        for(int mask=0;mask<8;mask++){
            var c=fresh();
            c.troops[0]+=4;
            var anonymous=slot(c,0,3);
            c.roll.operationLoss(c,false,new int[]{Integer.bitCount(mask)+1,0,0,0},mask);
            check(c.count()==6-Integer.bitCount(mask),"casualty count");
            check(anonymous.equals(slot(c,0,3-Integer.bitCount(mask))),"ordinary face shifted");
            for(int i=0;i<COUNT;i++)check(c.roll.status(i)==((mask>>i)&1),"wrong person wounded");
            compare(c);
            c.time+=6*240;c.roll.cohort.day(c);
            check(c.count()==6-Integer.bitCount(mask),"early recovery");
            c.time+=240;c.roll.cohort.day(c);
            check(c.count()==6&&c.roll.cohort.injured()==0,"return day");
            compare(c);
        }
    }
    private static void defeat(){
        // Outside the initial protection window this seed rolls capture, death
        // and injury. No one from any of those three categories may deploy.
        var c=fresh();
        c.command("upgrade",3,1);c.command("issue",3,1);
        int face=visage(c.seed,0);
        c.roll.fieldLoss(7);
        var lost=c.roll.cohort.casualties(c,false,new int[]{2,0,0,1},false);
        check(lost.captured()==1&&lost.dead()==1&&lost.injured()==1&&c.count()==0,"mixed casualties");
        check(c.roll.status(0)==2&&c.roll.status(1)==4&&c.roll.status(2)==1,"casualty identities");
        compare(c);
        for(var option:Council.page(c,350).options())if((option.packet()&31)==3){
            check(option.available(),"ransom");
            c.command("council",350,option.packet());break;
        }
        check(c.count()==1&&present(c,0)&&role(c,0)==3&&equipped(c,0)&&visage(c.seed,0)==face,"returned rider");
        c.time+=28*240;c.roll.cohort.day(c);
        check(c.count()==2&&present(c,2)&&!present(c,1)&&c.roll.status(1)==4,"no resurrection");
        compare(c);
        c=Campaign.create(143756L);
        c.roll.fieldLoss(7);
        lost=c.roll.cohort.casualties(c,false,new int[]{3,0,0,0},false);
        check(lost.dead()==1&&lost.injured()==2,"only one death even on three lethal rolls");
        compare(c);
    }
    private static void escorts(){
        var c=fresh();
        for(int arm=1;arm<=3;arm++)c.roster.recruit(c,arm,4,c.here,"征募");
        int[] before=deployment(c,6);
        check(Arrays.equals(retinue(c).stream().mapToInt(Slot::number).toArray(),new int[]{1,2,3,12,13,14}),"default escort");
        for(int arm=1;arm<=3;arm++){
            var chief=c.roster.slot(c,arm,3);
            chief.fights=10;
            c.lineup.command(c,chief.id,c.lineup.ticket(arm,Lineup.HOLD));
            check(c.lineup.leader(arm)==chief.id,"appointment "+arm);
        }
        compare(c);
        check(Arrays.equals(before,deployment(c,6)),"small mission changed");
        check(Arrays.equals(retinue(c).stream().mapToInt(Slot::number).toArray(),new int[]{1,2,3,7,11,15}),
            "named levies and captains must fit together");
        var reserve=c.roster.slot(c,2,2);
        reserve.fights=5;
        c.roster.wound(c,2,3);c.troops[2]--;c.company.wounded[2]++;
        compare(c);
        check(retinue(c).get(4).number()==reserve.id&&ServiceMarks.rank(ServiceMarks.design(c,reserve,2))==ServiceMarks.ACTING,
            "ready deputy is missing");
        check(c.roster.recoverOne(c,11)&&retinue(c).get(4).number()==11&&
            ServiceMarks.rank(ServiceMarks.design(c,reserve,2))==ServiceMarks.NONE,"deputy ignored returned officer");
        var first=c.roster.get(c,1);first.fights=6;
        c.lineup.command(c,first.id,c.lineup.ticket(Lineup.FOOT,Lineup.HOLD));
        check(c.lineup.leading(c,Lineup.FOOT)==first,"levy appointment");
        compare(c);
        check(Arrays.equals(retinue(c).stream().mapToInt(Slot::number).toArray(),new int[]{1,2,3,11,15,12}),
            "a comrade who is also captain may not take up a second slot");
    }
    public static void main(String[] args){
        promotions();fieldLoss();defeat();escorts();
        var c=fresh();c.troops[0]=1;
        check(present(c,0)&&!present(c,1)&&!present(c,2)&&retinue(c).size()==1,"missing fixture seats");
        System.out.println("ComradeChecks "+checks+" passed");
    }
}
