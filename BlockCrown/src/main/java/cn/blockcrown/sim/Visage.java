package cn.blockcrown.sim;

import java.util.SplittableRandom;

/** One appearance code shared by the editor, kit and field actors. Zero leaves the original skin alone. */
public final class Visage {
    private Visage(){}
    public static final int EYE=0,IRIS=1,BROW=2,FACE=3,SKIN=4,HAIR=5,DYE=6,BEARD=7,MARK=8;
    public static final int FIELDS=9,PRESETS=32;
    private static final int[] SHIFT={1,5,8,11,14,17,21,24,27};
    private static final String[] LABEL={"眼型","瞳色","眉形","脸型","肤色","发型","发色","胡须","细节"};
    private static final String[][] OPTIONS={
        {"朗目","细长","上挑","下垂","深窝","圆眸","凤眼","浓睫","窄缝","卧蚕","杏眼","凹眼","短圆","倦眼","剑目","含笑"},
        {"乌褐","琥珀","榛绿","湖蓝","灰蓝","苔绿","浅褐","烟灰"},
        {"平眉","剑眉","细弯","浓眉","八字","挑眉","断眉","短眉"},
        {"方颌","长脸","圆脸","高颧","窄颏","阔面","丰颊","风霜"},
        {"瓷白","浅麦","暖杏","赤铜","橄榄","古铜","深棕","乌木"},
        {"光头","寸发","短碎","左分","右分","齐刘海","卷发","后梳","额角后移","顶髻","马尾","双辫","披肩","中分","侧辫","蓬发"},
        {"墨黑","栗棕","麦金","铜红","暗棕","灰褐","银灰","雪白"},
        {"无须","胡茬","唇髭","山羊须","短络腮","长络腮","分叉须","鬓须"},
        {"素面","雀斑","横鼻疤","左眼疤","泪痣","晒红","皱纹","右颊疤"}
    };
    private static final String[] NAMES={
        "渡口新兵","风笛手","牧马人","榛林姑娘","磨坊学徒","采花人","猎鹰侍从","旅店歌手",
        "山径斥候","鹰眼游侠","船匠","织锦师","轻骑队长","银弓手","篝火铁匠","南岸剑客",
        "药草商","林间骑手","渡船长","港口领航","驿道刀客","短发哨兵","荒野猎户","远行诗人",
        "老旗手","灰发药师","领航长","白发使节","守门老兵","磨坊主人","巡山人","冬谷长者"
    };
    // Young adults, experienced travellers, elders. Each pair has two silhouettes.
    private static final int[] FACES={
        code( 0,0,0,0,1, 2,1,0,0),code(10,5,2,4,2,14,1,0,1),
        code( 2,1,1,3,3,10,0,0,5),code( 9,2,7,2,0,11,3,0,1),
        code(12,4,4,6,2, 5,2,0,1),code(15,0,0,6,6, 6,0,0,0),
        code( 1,6,3,1,5, 1,4,0,0),code( 7,3,5,4,1,12,2,0,4),

        code(14,7,6,3,4, 3,4,1,3),code( 6,0,1,1,2, 9,0,0,0),
        code( 4,3,3,0,1, 8,3,4,5),code( 5,1,2,2,5,13,4,0,4),
        code( 6,0,1,1,3, 7,0,2,0),code( 2,4,1,3,1,10,5,0,1),
        code(11,6,3,5,7, 0,0,5,2),code(14,2,5,0,4, 4,1,0,7),
        code( 3,2,4,4,2,13,1,3,0),code( 0,5,7,5,3,15,3,0,5),
        code( 8,4,0,7,3, 7,5,7,2),code(10,0,3,3,7,11,0,0,0),
        code(13,0,6,0,5, 9,0,1,7),code( 1,7,0,4,0, 2,4,0,3),
        code( 4,5,1,5,6,15,4,4,0),code(15,6,2,1,2,12,1,0,4),

        code(11,4,3,7,1, 8,6,6,6),code( 3,2,2,1,4, 9,6,0,6),
        code( 8,3,6,3,3, 0,7,4,7),code( 6,7,0,4,0,13,7,0,6),
        code(13,0,4,5,6, 1,5,1,6),code(15,1,4,6,2,14,5,0,5),
        code( 1,5,7,1,4, 4,6,5,6),code( 9,0,3,7,5, 7,7,0,6)
    };
    private static int code(int eye,int iris,int brow,int face,int skin,int hair,int dye,int beard,int mark){
        return 1|eye<<1|iris<<5|brow<<8|face<<11|skin<<14|hair<<17|dye<<21|beard<<24|mark<<27;
    }
    public static boolean valid(int code){return code==0||(code&0xc0000001)==1;}
    public static int count(int field){return field>=0&&field<FIELDS?OPTIONS[field].length:0;}
    public static String label(int field){return count(field)==0?"":LABEL[field];}
    public static String option(int field,int index){return index>=0&&index<count(field)?OPTIONS[field][index]:"";}
    public static String name(int index){return index>=0&&index<PRESETS?NAMES[index]:"原皮";}
    public static int preset(int index){return index>=0&&index<PRESETS?FACES[index]:0;}
    public static int get(int code,int field){
        if(count(field)==0)return 0;
        return ((code==0||!valid(code)?FACES[0]:code)>>>SHIFT[field])&(count(field)-1);
    }
    public static int set(int code,int field,int value){
        if(!valid(code))return 0;
        if(value<0||value>=count(field))return code;
        int shift=SHIFT[field],mask=(count(field)-1)<<shift;
        return ((code==0?FACES[0]:code)&~mask)|(value<<shift);
    }

    private static final int[] IRIS_POOL={0,0,0,0,0,1,2,2,3,4,5,6,6,7};
    private static final int[] SKIN_POOL={0,1,1,2,2,3,3,4,4,5,5,6,7};
    private static final int[] DYE_POOL={0,0,0,0,1,1,1,2,3,4,4,4,5};
    private static final int[] BEARDS={0,0,0,1,1,2,3,4,4,5,6,7};
    private static final int[] DETAILS={0,0,0,0,0,0,1,1,4,5,5};
    private static final int[] SCARS={2,3,7};
    private static int choose(SplittableRandom rng,int[] choices){return choices[rng.nextInt(choices.length)];}
    public static int random(long seed){return draw(seed,false);}
    /** Use a private stream per person. A change of hairstyle never advances the campaign clock or RNG. */
    private static int draw(long seed,boolean martial){
        var rng=new SplittableRandom(seed);
        int age=rng.nextInt(100),start=age<24?0:age<(martial?96:83)?8:24;
        int cut=rng.nextInt(martial?6:2)==0?1:0;
        int pairs=start==8?8:4;
        int base=FACES[start+2*rng.nextInt(pairs)+cut],other=FACES[start+2*rng.nextInt(pairs)+cut];
        int hair=rng.nextBoolean()?get(base,HAIR):get(other,HAIR);
        int dye=start==24?get(base,DYE):choose(rng,DYE_POOL);
        int beard=cut==1||start==0?0:start==24?get(base,BEARD):choose(rng,BEARDS);
        int mark=start==24?get(base,MARK):martial&&rng.nextInt(6)==0?choose(rng,SCARS):choose(rng,DETAILS);
        int eye=rng.nextBoolean()?rng.nextInt(16):get(base,EYE);
        int brow=rng.nextBoolean()?rng.nextInt(8):get(other,BROW);
        return code(eye,choose(rng,IRIS_POOL),brow,get(other,FACE),choose(rng,SKIN_POOL),hair,dye,beard,mark);
    }
    // A different odd stride per street or formation tours all eight brows without putting
    // identical eye/brow pairs next to each other. No dependency on spawning order.
    private static int row(long key,int position,boolean martial){
        int turn=Long.hashCode(key*0xbf58476d1ce4e5b9L);
        int offset=turn&7,step=(turn>>>8&7)|1;
        int code=draw(key+0x94d049bb133111ebL*position,martial);
        return set(code,BROW,(offset+position*step)&7);
    }
    public static int soldier(long seed,int company,int role,int seat){
        return row(seed+0x9e3779b97f4a7c15L*company+0x632be59bd9b4e019L*role,seat,true);
    }
    public static int local(long seed,int site,int duty,int post,boolean guard){
        return row(seed+0x243f6a8885a308d3L+0x632be59bd9b4e019L*site+0x9e3779b97f4a7c15L*duty,post,guard);
    }
}
