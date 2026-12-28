package cn.blockcrown.sim;

/**
 * Persistent dry-dock ledger. A cutter draws two real roster seats for its
 * watch; there is no independent source of troops, salary, or saleable gear.
 */
public final class NavalFleet {
    public static final int BOW=20,BELT=21,BUILD=22,ROSTER=23;
    public static final int AUTO=30,SHIELDS=31,ARCHERS=32;
    public static final int LIMIT=2,FRAME=68,MINIMUM=22;
    private boolean bow,belt;
    // Absent on previous saves. Zero keeps the original field order.
    private int watch;
    public int watch(){return watch;}
    private int[] vessels={-1,-1};
    private boolean together=true;
    public boolean bow(){return bow;}
    public boolean belt(){return belt;}
    public boolean together(){return together;}
    public int count(){return vessels[0]<0?0:vessels[1]<0?1:2;}
    public int hull(int slot){return slot<0||slot>=LIMIT?-1:vessels[slot];}
    public int ready(){int n=0;for(int hp:vessels)if(hp>=MINIMUM)n++;return n;}
    public int manned(Campaign c){
        return !together?0:Math.min(ready(),Math.max(0,(c.count()-1)/2));
    }
    public int deckLimit(Campaign c){return c.naval.crewLimit()+2*manned(c);}
    public int aboard(Campaign c){return Math.min(c.count(),deckLimit(c));}
    /** A damaged cutter can stay with the tow and the next fit ship can sail. */
    public int slot(Campaign c,int rank){
        if(rank<0||rank>=manned(c))return -1;
        for(int i=0;i<vessels.length;i++)if(vessels[i]>=MINIMUM&&rank--==0)return i;
        return -1;
    }
    public int missing(){int n=0;for(int hp:vessels)if(hp>=0)n+=FRAME-hp;return n;}
    void repair(){for(int i=0;i<count();i++)vessels[i]=FRAME;}
    int restore(int amount){
        int left=amount;
        for(int i=0;i<count()&&left>0;i++){
            int piece=Math.min(left,FRAME-vessels[i]);
            vessels[i]+=piece;left-=piece;
        }
        return amount-left;
    }
    public int price(int action){
        return switch(action){
            case BOW->46;
            case BELT->38;
            case BUILD->84+count()*26;
            default->0;
        };
    }
    String blocked(int action){
        return switch(action){
            case BOW->bow?"已装绞盘弩":"";
            case BELT->belt?"已加固船舷":"";
            case BUILD->count()>=LIMIT?"僚舰已满编":"";
            case AUTO,SHIELDS,ARCHERS->watch==action-AUTO?"当前分派":"";
            case ROSTER->count()==0?"请先造一艘僚舰":"";
            default->"无此船坞操作";
        };
    }
    String apply(int action){
        return switch(action){
            case BOW->{bow=true;yield "已装绞盘弩";}
            case BELT->{belt=true;yield "加固船舷";}
            case BUILD->{commission(FRAME);yield "建成护卫艇，现有 "+count()+" 艘";}
            case AUTO,SHIELDS,ARCHERS->{watch=action-AUTO;yield "登舰次序改为"+NavalCrew.name(watch);}
            case ROSTER->{together=!together;yield together?"僚舰随行参战":"僚舰留在后队";}
            default->throw new IllegalArgumentException("Unknown shipyard command");
        };
    }
    void commission(int hp){
        if(count()>=LIMIT||hp<MINIMUM||hp>FRAME)throw new IllegalArgumentException("Invalid cutter");
        vessels[count()]=hp;
    }
    void damage(int slot,int hp){
        if(slot>=0&&slot<count())vessels[slot]=Math.max(0,Math.min(vessels[slot],hp));
    }
    boolean valid(){
        return watch>=0&&watch<=2&&vessels!=null&&vessels.length==LIMIT&&vessels[0]>=-1&&vessels[0]<=FRAME&&
            vessels[1]>=-1&&vessels[1]<=FRAME&&(vessels[1]<0||vessels[0]>=0);
    }
}
