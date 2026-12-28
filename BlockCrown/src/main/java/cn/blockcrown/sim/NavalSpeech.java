package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalDuel.*;

/** Signals for a single live action. No combat text or timing in the save. */
public final class NavalSpeech {
    public enum Cue {
        PATROL("海寇","巡缉"),
        WINDUP("海寇","抢舷"),
        DISTRESS("船主","求援"),
        STRUCK("船主","受击"),
        MISS_XIAO(10,"落空"),
        MISS_SAILOR("水手","落空"),
        WEN_ODD(1,"拢船单"),
        WEN_EVEN(1,"拢船双"),
        HAND_SHIMAN(9,"拢船"),
        HAND_SAILOR("水手","拢船"),
        FOE_ASU(8,"敌钩"),
        FOE_SHIMAN(9,"敌钩"),
        FOE_XIAO(10,"敌钩"),
        FOE_SAILOR("水手","敌钩");

        public final String speaker,words;
        Cue(int seat,String key){
            this.speaker=NavalText.speaker(seat);
            words=NavalText.onDeck(seat,key);
        }
        Cue(String speaker,String key){
            this.speaker=speaker;
            words=NavalText.line(speaker,key);
        }
        public int id(){return ordinal()+1;}
        public boolean hostile(){return this==PATROL||this==WINDUP;}
    }
    private static final Cue[] LINES=Cue.values();
    public static Cue decode(int id){return id>0&&id<=LINES.length?LINES[id-1]:null;}

    private static final int GAP=40, LIFE=70, LIMIT=4;
    private static final int OPENING=1, MERCHANT_HIT=2, PREPARE=4, MISSED=8, HAUL=16;
    private int seen,spoken,voice,last=-GAP;

    private void offer(int tick,int event,Cue line){
        if((seen&event)!=0)return;
        seen|=event; // The instant has passed, including if the previous cry won.
        if(spoken>=LIMIT||tick-last<GAP)return;
        voice=line.id();
        last=tick;spoken++;
    }
    static Cue haul(Campaign c,int by,int mates){
        if(by==OWN){
            if(NavalCalls.present(c,1))return (c.naval.trips()&1)==1?Cue.WEN_ODD:Cue.WEN_EVEN;
            return (mates&2)!=0?Cue.HAND_SHIMAN:Cue.HAND_SAILOR;
        }
        return (mates&1)!=0?Cue.FOE_ASU:(mates&2)!=0?Cue.FOE_SHIMAN:(mates&4)!=0?Cue.FOE_XIAO:Cue.FOE_SAILOR;
    }
    /** Called after physics, before disembarkation. mates is the mask of live
     * companions actually riding the flagship, not the campaign manifest. */
    public int step(Campaign c,NavalDuel d,int previousLeft,int mates){
        int t=d.now();
        if(d.ended())return 0;
        if(t==1){
            if(c.naval.responding())offer(t,OPENING,Cue.DISTRESS);
            else if(c.mission.action==Naval.PATROL&&c.naval.traffic.remembers(c.naval.contact()))
                offer(t,OPENING,Cue.PATROL);
        }
        if(d.hooks.left()==NavalHooks.WINDOW)offer(t,PREPARE,Cue.WINDUP);
        if(d.hooks.missed()&&previousLeft>=1&&previousLeft<=NavalHooks.FLIGHT)
            offer(t,MISSED,(mates&4)!=0?Cue.MISS_XIAO:Cue.MISS_SAILOR);
        for(Signal signal:d.events()){
            if(signal.kind()==Event.HOOK)offer(t,HAUL,haul(c,signal.ship(),mates));
            if(signal.kind()==Event.HIT&&signal.ship()==MERCHANT&&d.merchant.hp()>0)
                offer(t,MERCHANT_HIT,Cue.STRUCK);
        }
        return t-last<LIFE?voice:0;
    }
}
