package cn.blockcrown.sim;

/** A short, battle-local equipment call. Campaign stocks determine ownership;
 * field crews provide the surviving equipment and the actual ammunition count. */
public final class SiegeCalls {
    private static final int RAM=0,ENGINE=SiegeTrain.ENGINE,LADDERS=SiegeTrain.LADDERS,
        POTS=SiegeTrain.POTS,STORE=SiegeTrain.MAGAZINE;
    private final Campaign campaign;
    private int pending;
    private int issuedStones=-1,issuedPots;
    private int next=14;

    public SiegeCalls(Campaign c,boolean defending,int site){
        campaign=c;
        // A bare wall has a few hand-thrown pots, not an issued magazine.
        pending=defending?(c.domain.siegeTrain.delivered(site)?1<<STORE:0):
                (1<<RAM)|(1<<ENGINE)|(1<<LADDERS)|(1<<POTS);
    }

    public record Report(int kit,String by,String words){
        public String text(){return by+"："+words;}
    }
    public boolean due(int tick){return pending!=0&&tick>=next;}
    /** Only a player's consignment counts. Capture deployed ammunition
     * before any shot, not the remaining balance after a delayed call. */
    public void issued(int stones,int totalPots){
        if(pending!=(1<<STORE)||issuedStones>=0)return;
        issuedStones=Math.max(0,Math.min(stones,SiegeTrain.WALL_STONES));
        issuedPots=Math.max(0,Math.min(totalPots-SiegeTrain.BASE_POTS,SiegeTrain.WALL_POTS));
    }
    static boolean smith(Campaign campaign){
        return campaign.tales.with(3)&&campaign.tales.links[3].phase==Tales.FRIEND&&
            !campaign.stories.silent(3)&&!campaign.stories.retired(3)&&!campaign.stories.vanished(3);
    }

    /** Gear is deployed once before the field clock starts. Slots can only
     * disappear afterwards. Re-check on each call so a lost engine, an empty
     * rack or a fallen speaker cannot leave a stale announcement behind. */
    public Report take(int tick,boolean ram,int stones,boolean folded,int pots,int alive){
        if(!due(tick))return null;
        // Only count this consignment. Two common pots are already on the
        // parapet in an unprovisioned garrison and were not in this crate.
        if(pending==(1<<STORE)){
            issued(stones,pots);
            stones=stones>0?issuedStones:0;
            pots=pots>SiegeTrain.BASE_POTS?issuedPots:0;
        }
        pending&=(ram?1<<RAM:0)|(stones>0?1<<ENGINE:0)|(folded?1<<LADDERS:0)|
                (pots>0?1<<POTS:0)|(stones>0&&pots>0?1<<STORE:0);
        if(pending==0)return null;
        int kit=Integer.numberOfTrailingZeros(pending);
        pending&=pending-1;
        next=tick+34;
        String raw=LandingWords.EQUIP[kit];
        String by;
        if(kit==RAM||kit==ENGINE){
            boolean smith=smith(campaign);
            by=smith?Roadfolk.ALL[3].name():"工匠";
        }else{
            int id=kit==LADDERS?1:kit==POTS?0:2;
            by=(alive&1<<id)!=0&&ComradeLook.present(campaign,id)?ComradeLook.name(id):"老卒";
            if(kit==STORE)raw=raw.replace("{石弹}",number(stones)).replace("{火罐}",number(pots));

        }
        return new Report(kit,by,raw);
    }
    private static String number(int count){
        return count<10?String.valueOf("零一二三四五六七八九".charAt(count)):Integer.toString(count);
    }
}
