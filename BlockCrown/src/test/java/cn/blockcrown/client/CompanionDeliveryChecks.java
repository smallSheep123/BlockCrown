package cn.blockcrown.client;

import cn.blockcrown.sim.Aftermath;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.CrownMemoryChecks;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Tales;
import java.util.HashSet;

import static cn.blockcrown.client.CompanionDelivery.*;
import static cn.blockcrown.client.VisagePaint.*;

/** No level, Minecraft renderer or GPU. Read the signed stories through
 * real choices, then check what a companion can actually show on screen. */
public final class CompanionDeliveryChecks {
    private static int checks,visits,expired;
    private static final HashSet<String> covered=new HashSet<>();
    private static void check(boolean ok,String context){
        checks++;
        if(!ok)throw new AssertionError(context);
    }

    private static void sample(Campaign c,int id,String key,boolean over){
        var mood=current(c,id);
        if(over){
            check(mood==TALK,"old greeting held over into day eight "+key+" "+mood);
            expired++;
            return;
        }
        var expected=key.equals("OLD_WITNESS")?WITNESS:key.startsWith("OLD_DEAL_")?REGRET:
            key.startsWith("OLD_AMENDS_")?AMENDS:PUBLIC_MEMORY;
        check(mood==expected,key+" directed as "+mood);
        check(mood.quiet()==(expected!=PUBLIC_MEMORY),"wrong tone "+key);
        check((mood.motion==Motion.GREET)==(expected==PUBLIC_MEMORY),"gesture "+key);
        check(id!=0||expected!=WITNESS||mood.motion==Motion.CALM,"reproach sent a greeting");
        visits++;
        if(covered.add(key)&&id==0&&expected==PUBLIC_MEMORY)priority(c);
    }
    private static void priority(Campaign c){
        var link=c.tales.links[0];
        var old=link.aftermath;
        int food=c.cargo[0];
        try{
            c.cargo[0]=0;
            check(c.foodDays()<2&&current(c,0)==CARE,"supplies before rank");
            c.cargo[0]=food;
            var a=link.aftermath=new Aftermath();
            a.won=true;a.injured=1;
            check(c.tales.pending(0)&&current(c,0)==CARE,"first aid before celebration");
            a.dead=1;
            check(current(c,0)==LOSS,"unanswered casualty");
            a.choice=Tales.AID;a.answered=c.time;
            check(current(c,0)==TALK,"answer overshadowed by dedication");
            a.answered-=6*Campaign.PER_HOUR;
            check(current(c,0)==PUBLIC_MEMORY,"expired battle response");
        }finally{
            c.cargo[0]=food;
            link.aftermath=old;
        }
    }
    private static void endings(){
        Campaign still=CrownMemoryChecks.lastChoice(3,2);
        check(still.stories.silent(3)&&current(still,3)==SILENT&&SILENT.motion==Motion.CALM,
            "silent blacksmith gestured");
        Campaign gone=CrownMemoryChecks.lastChoice(2,3);
        check(gone.stories.vanished(2)&&current(gone,2)==SILENT,"missing scout spoke");
        Campaign estranged=CrownMemoryChecks.lastChoice(0,3);
        check(estranged.stories.estranged(0)&&current(estranged,0)==REGRET,"estrangement ignored");
        Campaign injured=CrownMemoryChecks.lastChoice(0,2);
        injured.time+=Campaign.PER_DAY;
        injured.career.rankDay=injured.day();injured.career.rank=7;
        int occupied=injured.company.occupied(injured);
        check(injured.troops[0]>0&&injured.company.injured(injured)==0,"militia fixture");
        injured.troops[0]--;injured.company.wounded[0]++;
        check(injured.company.injured(injured)>0&&current(injured,0)==CARE,"wound before coronation");
        check(injured.company.occupied(injured)==occupied,"casualty added a soldier");
    }
    private static int pixel(int[] image,int x,int y){return image[(16+y)*SIZE+16+x]&0xffffff;}
    private static int differences(int[] a,int[] b,int first,int last){
        int count=0;
        for(int y=first;y<=last;y++)for(int x=0;x<16;x++)if(pixel(a,x,y)!=pixel(b,x,y))count++;
        return count;
    }
    private static void faces(){
        var used=new HashSet<Long>();
        for(int face=24;face<=31;face++){
            for(int i=REST;i<=LOW_VOWEL;i++)check(used.add(cacheKey(-1-face,i)),"alias "+face+"/"+i);
            int[] closed=paintNamed(face,CONCERN),blink=paintNamed(face,QUIET_BLINK);
            int[] small=paintNamed(face,SOFT_REPLY),vowel=paintNamed(face,LOW_VOWEL);
            check(differences(closed,blink,7,9)>0&&differences(closed,blink,11,14)==0,"smiling blink "+face);
            check(differences(closed,small,11,14)>0&&differences(closed,vowel,11,14)>0
                &&differences(vowel,small,11,14)>0,"indistinct mouths "+face);
            for(int[] pose:new int[][]{blink,closed,small,vowel}){
                check(differences(closed,pose,4,5)==0,"brow jump "+face);
                for(int y=11;y<=14;y++)for(int x=4;x<=11;x++)
                    check(pixel(pose,x,y)!=0xffebcb,"teeth in grave pose "+face);
            }
        }
        for(var d:values())if(d.quiet()){
            check(d.pause(false)==CONCERN&&d.pause(true)==QUIET_BLINK,"smile in a pause "+d);
            for(int i=0;i<16;i++)check(d.syllable(i)==SOFT_REPLY||d.syllable(i)==LOW_VOWEL,
                "open grin "+d);
        }
    }
    public static void main(String[] args)throws Exception{
        CrownMemoryChecks.run(CompanionDeliveryChecks::sample);
        check(covered.size()==24&&visits==72&&expired==24,"incomplete branch coverage");
        endings();faces();
        System.out.println("COMPANION_DELIVERY_OK checks="+checks+" visits="+visits+
            " outcomes="+covered.size()+" expired="+expired+" faces=8");
    }
}
