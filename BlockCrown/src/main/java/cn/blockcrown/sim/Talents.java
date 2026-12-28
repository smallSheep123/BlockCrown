package cn.blockcrown.sim;

import java.util.HashMap;
import java.util.Map;
import java.util.StringJoiner;

/** Personal proficiency is earned in the field. It is independent of the
 * spendable experience, coin and contracts of the company. */
public final class Talents {
    public static final int BLADE=0,BOW=1,RIDE=2,MARCH=3,COUNT=4;
    public static final int SPECIAL=2,TOP=4,RANGE=16,PER_ACTION=80,PER_FIGHT=6;
    public static final int HEAVY=4,REPLY=12,AIM=8,IMPACT=8,QUICK=5,PACE=3,LIMIT=2,PACK=4;
    public static final float DAMAGE_CAP=1.5f,THRESHOLD=.5f;
    private static final int[] NEED={0,8,20,42,72};
    private static final String[] NAMES={"近战","射术","骑枪","行军"};
    private static final String[][] CHOICES={{"强攻","回击"},{"近射","远射"},{"重突","回马"},{"疾行","统御"}};
    private int[] earned=new int[COUNT],chosen=new int[COUNT],last=new int[MARCH];
    private int lastDay,lastFight;
    private double distance;
    private int lastStep=-1;

    private static boolean track(int k){return k>=0&&k<COUNT;}
    public static String name(int k){return track(k)?NAMES[k]:"";}
    public static String name(int k,int pick){return track(k)&&pick>0&&pick<=2?CHOICES[k][pick-1]:"";}
    public static int need(int level){return NEED[Math.min(TOP,Math.max(0,level))];}
    public int points(int k){return track(k)?earned[k]:0;}
    public int selected(int k){return track(k)?chosen[k]:0;}
    public int level(int k){
        int n=0;while(n<TOP&&points(k)>=NEED[n+1])n++;return n;
    }
    public boolean ready(int k){return level(k)>=SPECIAL&&selected(k)==0;}
    public boolean available(){for(int k=0;k<COUNT;k++)if(ready(k))return true;return false;}
    public int lastGain(int k){return k>=0&&k<MARCH?last[k]:0;}
    public int lastDay(){return lastDay;}
    public String report(Campaign c){
        if(lastFight==0||lastFight!=c.battles)return "";
        var result=new StringJoiner("、" ,"。熟练度提升，","").setEmptyValue("");
        for(int k=0;k<MARCH;k++)if(last[k]>0)result.add(name(k)+" +"+last[k]);
        return result.toString();
    }
    public int distance(){return (int)distance;}
    public int ticket(int k,int pick){return ready(k)&&pick>0&&pick<=2?((16+k)*8+level(k))*4+pick:-1;}
    public void choose(Campaign c,int k,int packet){
        if(!track(k)||packet<0||c.encounter>=0||c.domain.siege>=0||c.mission.active())return;
        int pick=packet&3;
        if(packet!=ticket(k,pick))return;
        chosen[k]=pick;
        String note=name(k)+"专长已选定"+name(k,pick)+"，放弃"+name(k,3-pick);
        c.note(note);
        c.chronicle.add(c,0,"学会专长「"+name(k,pick)+"」",note);
    }

    /** Per-battle scratch space owned by Battle, never read from a client. */
    public static final class Sortie {
        private static final class Target {int at=-1;int[] counted=new int[MARCH];}
        private final Map<Integer,Target> targets=new HashMap<>();
        private final int[] score=new int[MARCH];
        private boolean spent;

        /** A true result authorizes applying the proficiency modifier. The
         * scoring caps do not turn off a modifier halfway through a fight. */
        public boolean hit(int kind,int targetId,int tick,double distance,float actual){
            if(spent||kind<0||kind>=MARCH||tick<0||!Double.isFinite(distance)||distance<0||
               !Float.isFinite(actual)||actual<=0)return false;
            Target target=targets.computeIfAbsent(targetId,id->new Target());
            if(tick<=target.at)return false;
            target.at=tick;
            if(actual>=THRESHOLD&&target.counted[kind]<2){
                target.counted[kind]++;
                int gain=kind==RIDE||kind==BOW&&distance>=RANGE?2:1;
                score[kind]=Math.min(PER_FIGHT,score[kind]+gain);
            }
            return true;
        }
    }

    public void settle(Campaign c,Sortie s,FieldDeeds deeds){
        if(s==null||s.spent)return;
        s.spent=true;
        if(c.encounter<0||c.encounter>=c.parties.size()||c.mission.active()||deeds==null||lastFight>c.battles)return;
        s.score[BLADE]=Math.min(PER_FIGHT,s.score[BLADE]+Math.min(2,deeds.checks())+Math.min(2,deeds.answers()));
        s.score[RIDE]=Math.min(s.score[RIDE],Math.min(PER_FIGHT,deeds.lances())*2);
        lastDay=c.day();lastFight=c.battles+1;
        for(int k=0;k<MARCH;k++){
            last[k]=Math.min(NEED[TOP]-earned[k],s.score[k]);earned[k]+=last[k];
        }
    }

    /** Only the player's strategic path advance is billed. Waiting, walking
     * around a town, following a superior and fast entry do not call for credit. */
    public void march(Campaign c,double moved){
        if(c.time<=lastStep||c.paused||c.encounter>=0||c.domain.siege>=0||c.career.attached>=0||
           c.count()<1||c.naval.afloat()||!Double.isFinite(moved)||moved<=0||moved>4||earned[MARCH]>=NEED[TOP])return;
        lastStep=c.time;
        distance+=moved;
        if(distance>=PER_ACTION){
            distance-=PER_ACTION;earned[MARCH]++;
            if(earned[MARCH]==NEED[TOP])distance=0;
        }
    }

    public int percent(int kind,double range,boolean answer){
        int n=level(kind),p=selected(kind);
        return switch(kind){
            case BLADE->n+(p==1?HEAVY:p==2&&answer?REPLY:0);
            case BOW->n+(p==(range<RANGE?1:2)?AIM:0);
            case RIDE->n+(p==1?IMPACT:0);
            default->0;
        };
    }
    /** Additional post-armour damage only. Never multiply an earlier bonus
     * or add a flat amount to an otherwise cancelled hit. */
    public float bonus(int kind,float amount,double range,boolean answer){
        if(!Float.isFinite(amount)||amount<=0||!Double.isFinite(range)||range<0)return 0;
        return Math.min(DAMAGE_CAP,amount*(percent(kind,range,answer)*.01f));
    }
    public int recovery(){return LanceRun.RECOVERY-(selected(RIDE)==2?QUICK:0);}
    public double pace(){return 1+(level(MARCH)+(selected(MARCH)==1?2*PACE:0))*.005;}
    public int command(){return selected(MARCH)==2?LIMIT:0;}
    public int pack(Campaign c){
        int base=20+c.renown/10+c.career.rank*2;
        return PACK*Math.max(0,command()-Math.max(0,40-base));
    }
    public boolean valid(){
        if(earned==null||earned.length!=COUNT||chosen==null||chosen.length!=COUNT||last==null||last.length!=MARCH||
            !Double.isFinite(distance)||distance<0||distance>=PER_ACTION||lastStep< -1||lastDay<0||lastFight<0||
            (lastDay==0)!=(lastFight==0))return false;
        for(int i=0;i<COUNT;i++){
            if(earned[i]<0||earned[i]>NEED[TOP]||chosen[i]<0||chosen[i]>2||
                chosen[i]!=0&&level(i)<SPECIAL)return false;
            if(i<MARCH&&(last[i]<0||last[i]>PER_FIGHT||last[i]>earned[i]))return false;
        }
        return true;
    }
}
