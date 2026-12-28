package cn.blockcrown.sim;

/** Inventory of permanent campaign pieces, independent from the player's survival backpack. */
public final class Wardrobe {
    public static final String[] SLOTS={"头盔","身甲","护胫","披挂","兵刃"};
    public static final String[][] PIECES={
        {"露面","绗缝软帽","宽檐铁盔","护鼻战盔","翼饰重盔","金叶王冠"},
        {"素麻短衣","夹棉战袄","链甲罩袍","铜钉札甲","分片板甲","金边御甲"},
        {"行脚鞋","高筒皮靴","铁片护胫","板甲战靴"},
        {"皮带","猎人兜帽","戍卫长披","貂裘大氅"},
        {"武装剑","破盾斧","骑枪","紫杉长弓"}
    };
    public static final int[][] PRICE={
        {0,12,42,84,160,-1},{0,36,100,185,340,-1},{0,16,52,110},{0,25,95,240},{0,44,115,88}
    };
    public static final int[][] DEFENCE={
        {0,1,2,2,3,2},{0,3,5,6,8,8},{0,1,2,3},{0,2,4,5},{0,0,0,0}
    };
    public static final int[][] MASS={
        {0,1,2,2,4,1},{0,3,7,9,13,12},{0,1,2,3},{0,1,3,4},{1,2,3,1}
    };
    public static final String[] STYLES={"剑盾兼用","近战破盾","冲刺增伤","远程精射"};
    public int[] worn={0,1,1,0,0};
    public int[] own={1,3,3,1,1};
    public int color=Dominion.CROWN;
    public int visage; // Older campaigns and unedited heroes use the player's Minecraft skin.
    public static boolean valid(int slot,int i){return slot>=0&&slot<PIECES.length&&i>=0&&i<PIECES[slot].length;}
    public boolean owns(int slot,int i){return valid(slot,i)&&(own[slot]&(1<<i))!=0;}
    public int armor(){int n=0;for(int i=0;i<4;i++)n+=DEFENCE[i][worn[i]];return n;}
    public int weight(){int n=0;for(int i=0;i<worn.length;i++)n+=MASS[i][worn[i]];return n;}
    public boolean grant(int slot,int i){
        if(!valid(slot,i)||owns(slot,i))return false;
        own[slot]|=1<<i;return true;
    }
    public static String merchant(Campaign c){
        if(c.here<0)return "先到聚落拜访军械商";
        if(c.domain.hostile(c.career.realm,c.sites.get(c.here).faction))return "战时敌方军械商拒绝交易";
        return TradeGuide.block(c,c.here);
    }
    void equip(Campaign c,int slot,int id){
        if(!valid(slot,id))return;
        if(owns(slot,id)){
            if(slot==4)c.smithy.ordinary();
            worn[slot]=id;c.message="换上"+PIECES[slot][id];return;
        }
        int price=PRICE[slot][id];
        if(price<0){c.message="立国加冕时授予";return;}
        String why=merchant(c);
        if(!why.isEmpty()){c.message=why;return;}
        if(c.gold<price){c.message="还差 "+(price-c.gold)+" 银";return;}
        c.gold-=price;c.sites.get(c.here).cash+=price;
        grant(slot,id);worn[slot]=id;if(slot==4)c.smithy.ordinary();
        c.note("置办"+PIECES[slot][id]+"，付给军械商 "+price+" 银");
    }
    void salvage(Campaign c,int size) {
        int limit=Math.min(185,22+size*6+c.victories*5);
        for(int k=0;k<SLOTS.length;k++){
            int slot=(c.victories+k*3)%SLOTS.length;
            for(int i=1;i<PIECES[slot].length;i++)
                if(PRICE[slot][i]>0&&PRICE[slot][i]<=limit&&grant(slot,i)){
                    c.note("清点战利品，取回"+PIECES[slot][i]+"，可在行装中穿戴。");return;
                }
        }
    }
}
