package cn.blockcrown.sim;

/** Only called inside the named single-player survey. The two lords are
 * original campaign armies. Use the real arrival handler and order hooks. */
public final class ColumnStage{
    public static final int CITY=25,MAIN=10,OTHER=11;
    private ColumnStage(){}
    private static void require(boolean pass,String message){
        if(!pass)throw new AssertionError(message);
    }
    public static void prepare(Campaign c,boolean defend){
        prepare(c,defend,false);
    }
    /** Two lords reached the walls, but there is still time to order the assault by hand. */
    public static void muster(Campaign c){
        prepare(c,false,true);
    }
    private static void prepare(Campaign c,boolean defend,boolean early){
        require(c.seed==143748&&c.paused&&c.battles==(defend?1:0)&&c.encounter<0,"scratch campaign");
        var n=c.war.nations[5];var site=c.sites.get(CITY);
        require(site.town&&site.faction==4&&c.domain.hostile(4,5),"coastal war");
        c.renown=60;c.career.wounds=0;c.morale=70;c.career.detach();
        c.career.realm=defend?4:5;c.career.rank=defend?6:1;c.gear.color=c.career.realm;
        c.setFoot(Realm.PLACES[CITY].bx(),Realm.PLACES[CITY].bz(),true);
        if(defend)site.lord=Dominion.HOLDER;
        n.policy=WarCouncil.SIEGE;n.target=CITY;n.general=MAIN;n.wing=OTHER;n.muster=c.day();n.food=80;
        var lead=Dominion.lord(c,MAIN);var wing=Dominion.lord(c,OTHER);
        if(!defend)c.career.attached=c.parties.indexOf(lead);
        int count=c.domain.sieges;
        for(var q:new Campaign.Party[]{wing,lead}){
            q.count=q==lead?23:19;q.inactiveUntil=0;q.readyAt=c.time;q.camp=-1;q.destination=CITY;
            q.path.clear();q.x=site.x;q.y=site.y;q.intent=Strategy.STORM;
            c.domain.commander(c,q);
        }
        require(c.domain.sieges==count+1&&SiegeColumn.arrived(c,defend?wing:lead)==(defend?lead:wing),"missed assembly");
        if(early){
            c.career.rank=5;c.career.patron=MAIN;site.watch=new int[]{2,0,0,0};
            require(c.domain.campSupport(c,CITY)==24&&lead.readyAt>c.time,"no troops to support a storm");
        }else if(defend){
            c.command("relieve",CITY,0);
            require(c.defence()==CITY&&c.opposition()==42&&c.enemyWing()==lead,"no defensive interception");
        }else{
            c.time=lead.readyAt;c.domain.commander(c,lead);
            require(c.encounter>=0&&c.career.support(c)==24&&c.career.reinforcement(c)==wing,"no attached assault");
        }
    }
}
