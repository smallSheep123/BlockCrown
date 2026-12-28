package cn.blockcrown.sim;

/** A temporary mustering, never added to the campaign or its roster. */
public enum Practice {
    BLADE("盾前试刀","武装剑","教头会举刀重砍。正面抬盾，听见脆响就松盾还手。","重砍快落下时抬盾，架开就松盾还手。",
        0,new int[]{},new int[]{1}),
    VOLLEY("弓盾合练","长弓","前排结盾墙，你去侧翼找空当放箭。敌人贴近就换剑。","盾兵守住中路，你绕到侧面放箭。",
        3,new int[]{1,1,1,1,2,2},new int[]{1,1,0,1,0,2,2}),
    PASS("骑队穿阵","骑枪","右侧有马。上马直行蓄势，枪尖对准了再架枪。","从阵侧冲过去，拉开距离再掉头。",
        2,new int[]{1,1,0,1,1,2,2,3,3,3},new int[]{1,1,0,1,0,1,2,2,3,3,3});
    public static final String HEADER="演武　";
    public static String debrief(String report){
        if(report!=null){
            if(report.startsWith(HEADER))return report.substring(HEADER.length());
            if(report.startsWith("演武　"))return report.substring(3); // legacy-entry
            if(report.startsWith("演武 · "))return report.substring(5); // legacy-entry
        }
        return "";
    }
    public final String title,weapon,hint,cue;
    public final int blade;
    private final int[] ours,theirs;
    Practice(String title,String weapon,String hint,String cue,int blade,int[] ours,int[] theirs){
        this.title=title;this.weapon=weapon;this.hint=hint;this.cue=cue;
        this.blade=blade;this.ours=ours;this.theirs=theirs;
    }
    public static Practice get(int index){return index>=0&&index<values().length?values()[index]:null;}
    public static boolean allowed(Campaign c){return c.encounter<0&&c.domain.siege<0;}
    public int count(boolean friend){return (friend?ours:theirs).length;}
    public int role(boolean friend,int slot){return (friend?ours:theirs)[slot];}
    public Campaign.Party guest(int banner){
        var other=new Campaign.Party();
        other.kind=0;other.name=HEADER+title;other.count=theirs.length;
        other.faction=banner==1?0:1;
        return other;
    }
}
