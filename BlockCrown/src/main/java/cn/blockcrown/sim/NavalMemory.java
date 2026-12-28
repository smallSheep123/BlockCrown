package cn.blockcrown.sim;

/**
 * One attested action plus the running count for each crew member.
 * An absent object means this save has no attribution for earlier battles.
 * Sealed losses, the ledger and the vessel are owned by Naval, never by this log.
 */
final class NavalMemory {
    private static final int SEATS=8+ComradeLook.COUNT;
    private final int[] battles;
    final int prior,arrows,trip,tick,from,to,aboard,outcome,damage,cargo,gained,lost,dead;
    final boolean joined,fled,timedOut,verified,aimed,struck,sunk;
    private int port=-1;

    NavalMemory(Campaign c,NavalMemory previous,int present,int result,boolean boarded,int harm,
                boolean escaped,boolean timeout,boolean evidence,boolean targeted,boolean hit,
                NavalSalvage.Lot rescued,int lostGoods,int fatalities){
        Naval n=c.naval;
        prior=previous==null?n.victories()+n.defeats()-1:previous.prior;
        trip=n.trips();tick=c.time;from=n.origin();to=c.mission.site;
        aboard=present;outcome=result;joined=boarded;fled=escaped;timedOut=timeout;
        damage=harm;sunk=n.hp()==0;lost=lostGoods;dead=fatalities;
        cargo=rescued==null?-1:rescued.item();
        gained=rescued==null?0:rescued.count();
        verified=evidence;aimed=evidence&&targeted;struck=evidence&&hit;
        battles=previous==null?new int[SEATS]:previous.battles.clone();
        for(int i=0;i<SEATS;i++)if(saw(i))battles[i]++;
        arrows=(previous==null?0:previous.arrows)+(saw(1)&&aimed?1:0);
    }
    boolean saw(int seat){return (aboard&(1<<seat))!=0;}
    int fought(int seat){return battles[seat];}
    int port(){return port;}
    void dock(int actual){if(port<0)port=actual;}

    // Only select an existing reading backed by this action. A negative
    // column delegates to the ordinary salute, without spending a dialogue.
    // This is the single hand-off for the next set of authored variants.
    int column(int seat,boolean won){
        if(!saw(seat)||port<0)return -1;
        if(seat>=8&&dead>0)return seat==9?-1:2;
        if(fled||outcome==FieldMission.WITHDRAW&&!sunk)return -1;
        int col=won?0:1;
        return switch(seat){
            case 0,2,5,8,10->col;
            case 1->{
                if(!won)yield !sunk&&damage>0?1:-1;
                if(!aimed)yield -1;
                yield arrows>1?2:prior==0?0:-1;
            }
            case 3->won?(struck?0:-1):damage>0?1:-1;
            case 4->!won&&lost>0?1:-1;
            // No instrument records a wind forecast, soaked bags, an
            // individual's boarding order, or the need to land when ashore.
            default->-1;
        };
    }
    boolean valid(Campaign c,int pending,int landed,boolean victory,boolean missing){
        var n=c.naval;
        long total=(long)n.victories()+n.defeats(),known=total-prior;
        if(prior<0||known<1||trip<total||trip>n.trips()||tick<0||tick>c.time||
            !Naval.port(from)||!Naval.port(to)||from==to||battles==null||battles.length!=SEATS||
            (aboard>>>SEATS)!=0||(pending&~aboard)!=0)return false;
        if(landed<0){
            if(port!=-1||!n.sailing()||n.trips()!=trip||n.origin()!=from)return false;
        }else if(landed<tick||port!=from&&port!=to)return false;
        for(int i=0;i<SEATS;i++)if(battles[i]<(saw(i)?1:0)||battles[i]>known-(saw(i)?0:1))return false;
        if(arrows<0||arrows>battles[1]||saw(1)&&(aimed?arrows==0:arrows==battles[1]))return false;
        if(outcome<FieldMission.WITHDRAW||outcome>FieldMission.SUCCESS||
            victory!=(outcome==FieldMission.SUCCESS&&!sunk)||victory&&n.victories()==0||
            !victory&&n.defeats()==0||missing!=(dead>0)||dead<0||dead>32||
            damage<0||damage>132||sunk&&damage==0||lost<0||lost>28||victory&&lost!=0||
            !verified&&(aimed||struck||fled||timedOut)||fled&&(joined||sunk||outcome!=FieldMission.WITHDRAW)||
            timedOut&&(sunk||victory||fled))return false;
        return gained==0?cargo==-1:victory&&joined&&gained>0&&gained<=4&&cargo>=0&&cargo<Campaign.GOODS.length;
    }
}
