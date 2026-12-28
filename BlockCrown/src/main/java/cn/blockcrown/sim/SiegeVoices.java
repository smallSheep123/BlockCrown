package cn.blockcrown.sim;

/** Siege section of design/claude/36/攻守城与海战现场.md. The clock and
 * spent triggers belong to one field only, never to a campaign save. */
public final class SiegeVoices {
    public enum Cue { HAND, REPLACEMENT, DESTROYED, STONE_STOCK, GUARD, LANDING, SCATTER, DETOUR, FIRE, POT_STOCK }
    public record Line(Cue cue,String by,String words) {}
    public static final int GAP=60,LIMIT=4;
    private final Campaign c;
    private final boolean defending,provisioned;
    private boolean warnedPots;
    private int seen,next,said;

    static final String HELP="“好了，松手！下回早点过来搭把手。”";
    static final String REINFORCE="“那边没人了，我去！”";
    static final String SPLINTER="“散架了！能用的钉子先收好，别丢了！”";
    static final String LOST="“车没了。绞盘还能用，谁帮我抬一下？”";
    static final String STONES="“石弹打完了，一枚没剩。”";
    static final String TO_LADDER_MAN="“有梯子！这架我来推！”";
    static final String TO_LADDER_SU="“梯子上来了！谁跟我去？我一个人推不动！”";
    static final String TO_LADDER_CHU="“{西墙}有梯子！{西墙}的人听见没有，快过来！”";
    static final String TO_LADDER="“{西墙}有梯子！来个人搭把手！”";
    static final String INTRUDER="“他们上来一个！要往门楼跑，拦住！”";
    static final String WALL_FIRST="“我头一个上来了！后头快跟上！”";
    static final String WALL_BEHIND="“我也上来了！守住垛口，掩护后头的人！”";
    static final String STONE_SU="“就砸在我刚才站的地方，差一点！”";
    static final String STONE_MAN="“没砸着！快离开那一块，还要往下砸！”";
    static final String STONE_CHU="“木廊底下有孔，石头是从那儿掉的。别站孔底下。”";
    static final String STONE="“上头有孔！别站底下！”";
    static final String OIL_SU="“火！别往里踩，绕着走！”";
    static final String OIL="“地上着火了，绕开！”";
    static final String SAND_SMITH="“着火了！快拿沙子来，往火上倒！”";
    static final String SAND="“着了！快拿沙子来！”";
    static final String SAND_BATTERY="“车着了！沙子呢，快拿来！”";
    static final String POTS="“扔完了？那就赶紧退回来，换人补位。”";

    public SiegeVoices(Campaign c,boolean defending,int site){
        this.c=c;this.defending=defending;
        provisioned=defending&&c.domain.siegeTrain.delivered(site);
    }

    public int count(){return said;}
    public boolean spent(Cue cue){return (seen&1<<cue.ordinal())!=0;}
    public boolean ready(int now){return now>=next;}
    /** Stock is its own existing sequence. Every delivered report shares the
     * gap, but does not consume any of the four reactions. */
    public void report(int now,SiegeCalls.Report report){
        if(report.kit()==SiegeTrain.POTS&&ComradeLook.name(0).equals(report.by()))warnedPots=true;
        next=now+GAP;
    }
    private boolean first(int now,Cue cue){
        if(spent(cue))return false;
        seen|=1<<cue.ordinal();
        return said<LIMIT&&ready(now);
    }
    private Line say(int now,Cue cue,String by,String words){
        said++;next=now+GAP;
        return new Line(cue,by,words);
    }
    private String speaker(int actor,String fallback){
        return actor<0?fallback:ComradeLook.name(actor);
    }
    private boolean present(int actor){return actor<0||ComradeLook.present(c,actor);}
    public Line assist(int now){
        return first(now,Cue.HAND)?say(now,Cue.HAND,"投石手",HELP):null;
    }
    public Line relief(int now){
        return first(now,Cue.REPLACEMENT)?say(now,Cue.REPLACEMENT,"士兵",REINFORCE):null;
    }
    public Line destroyed(int now){
        if(defending||!first(now,Cue.DESTROYED))return null;
        boolean smith=SiegeCalls.smith(c);
        return say(now,Cue.DESTROYED,smith?Roadfolk.ALL[3].name():"工匠",smith?SPLINTER:LOST);
    }
    public Line emptyBattery(int now,boolean alive){
        if(!provisioned||!first(now,Cue.STONE_STOCK)||!alive||!present(2))return null;
        return say(now,Cue.STONE_STOCK,ComradeLook.name(2),STONES);
    }
    public Line guard(int now,int actor,boolean east){
        if(!defending||!first(now,Cue.GUARD)||!present(actor))return null;
        String line=switch(actor){
            case 0->TO_LADDER_SU;case 1->TO_LADDER_MAN;case 2->TO_LADDER_CHU;default->TO_LADDER;
        };
        return say(now,Cue.GUARD,speaker(actor,"守军"),line.replace("{西墙}",east?"东墙":"西墙"));
    }
    /** Record the very first soldier even when it cannot cause any line.
     * Being second does not become being first if the leader dies. */
    public Line landing(int now,int actor,boolean heroAhead,boolean lookout){
        if(!first(now,Cue.LANDING))return null;
        if(defending)return lookout?say(now,Cue.LANDING,"守军",INTRUDER):null;
        if(actor!=1||!present(1))return null;
        return say(now,Cue.LANDING,ComradeLook.name(1),heroAhead?WALL_BEHIND:WALL_FIRST);
    }
    public Line scatter(int now,int actor,boolean fatal,boolean playerInRing){
        if(defending||!first(now,Cue.SCATTER)||fatal||playerInRing||!present(actor))return null;
        String line=switch(actor){case 0->STONE_SU;case 1->STONE_MAN;case 2->STONE_CHU;default->STONE;};
        return say(now,Cue.SCATTER,speaker(actor,"士兵"),line);
    }
    public Line detour(int now,int actor){
        if(!first(now,Cue.DETOUR)||!present(actor))return null;
        return say(now,Cue.DETOUR,speaker(actor,"士兵"),actor==0?OIL_SU:OIL);
    }
    public Line ablaze(int now,boolean sand,boolean gunner){
        if(!first(now,Cue.FIRE)||!sand)return null;
        if(defending)return gunner?say(now,Cue.FIRE,"投石手",SAND_BATTERY):null;
        boolean smith=SiegeCalls.smith(c);
        return say(now,Cue.FIRE,smith?Roadfolk.ALL[3].name():"工匠",smith?SAND_SMITH:SAND);
    }
    public Line lastPot(int now,boolean alive){
        if(defending||!first(now,Cue.POT_STOCK)||!warnedPots||!alive||!present(0))return null;
        return say(now,Cue.POT_STOCK,ComradeLook.name(0),POTS);
    }
}
