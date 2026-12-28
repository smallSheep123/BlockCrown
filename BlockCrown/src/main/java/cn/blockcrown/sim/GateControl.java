package cn.blockcrown.sim;

/** Control is counted on the ground behind a breached gate, never from the wall walk. */
public final class GateControl {
    public static final int HOLD=240;
    public static final int WATCH_SECONDS=540;
    private int ticks;
    public boolean taken(){return ticks>=HOLD;}
    public int percent(){return ticks*100/HOLD;}
    public void step(boolean breached,int attackers,int defenders){
        if(taken())return;
        if(!breached)ticks=0;
        else if(defenders>0)ticks=Math.max(0,ticks-(attackers>0?1:3));
        else if(attackers>0)ticks++;
        else ticks=Math.max(0,ticks-2);
    }
}
