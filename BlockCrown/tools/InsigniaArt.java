import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Original cutout equipment for BlockCrown. JDK 17, no source images.
 * java tools/InsigniaArt.java <pack-root>
 *
 * The fitting room samples 32 px sheets at 18 GUI units. Draw the shapes at
 * the smaller size, then register the folds and bevels to the 32 px texels.
 * The transparent margin and large colour breaks also survive a 16 px slot.
 */
public final class InsigniaArt {
    private static final int GRID=18,SIZE=32;
    private static final int[] MADDER={0x4b2022,0x752c29,0x9b382e,0xc04f36,0xde8054};
    private static final int[] OCHRE={0x4b2b22,0x6e3f2c,0x965932,0xb77945,0xd9a76b};
    private static final int[] WELD={0x283424,0x364f32,0x526d41,0x79905b,0xabb376};
    private static final int[] WOAD={0x1e2d40,0x2a425d,0x3c617f,0x63839c,0x93adbb};
    private static final int[] TEAL={0x173638,0x245554,0x2e706d,0x50958a,0x83b7a3};
    private static final int[] CLARET={0x391f29,0x582833,0x7e3341,0xa9454c,0xcd6f61};
    private static final int[] LINEN={0x6e503a,0x9a7952,0xc7ac80,0xe1d4b9,0xf4e8cf};
    private final Path items;
    private int count;

    private InsigniaArt(Path pack){items=pack.resolve("assets/blockcrown/textures/item");}

    private static int pigment(char k,int[] dye){
        return switch(k){
            case '.' -> 0;
            case '#' -> 0x251f1d;
            // Iron, from recessed links to the cold edge of a plate.
            case 'p' -> 0x383e42;
            case 'i' -> 0x555f63;
            case 'm' -> 0x7e8888;
            case 's' -> 0xaeb8b4;
            case 'w' -> 0xe2e1d3;
            // Hide, worn leather, ash and undyed cloth.
            case 'o' -> 0x4d3024;
            case 'b' -> 0x79472d;
            case 't' -> 0xa66a3c;
            case 'a' -> 0xc9945c;
            case 'u' -> 0xc6a97c;
            case 'l' -> 0xe1cfad;
            case 'e' -> 0xf6e8ca;
            // Dark bronze through brass to the narrowest gilt edge.
            case 'k' -> 0x85562b;
            case 'g' -> 0xbc8940;
            case 'y' -> 0xe5bb68;
            case 'f' -> 0xffdf93;
            case '0','1','2','3','4' -> dye[k-'0'];
            default -> throw new IllegalArgumentException("Unknown pigment "+k);
        };
    }
    private static int channel(int value){return Math.max(0,Math.min(255,value));}
    private static int bevel(int c,int delta){
        return 0xff000000|channel((c>>16)+delta)<<16|channel((c>>8&255)+delta)<<8|channel((c&255)+delta);
    }
    // A pair of source texels normally forms one design cell. Split 8/9 and
    // 24/25 into single texels so the 18 px menu sees every cell and a 16 px
    // inventory slot drops the inner columns 4 and 13, preserving the rim.
    private static int register(int p){return p/2+(p>=9?1:0)+(p>=25?1:0);}
    private void draw(String name,int[] dye,String... rows)throws IOException{
        int width=0;
        for(String s:rows)width=Math.max(width,s.length());
        if(rows.length>GRID-2||width>GRID-2)throw new IllegalArgumentException(name+" map "+width+" x "+rows.length);
        int[][] grid=new int[GRID][GRID];
        int left=(GRID-width)/2,top=(GRID-rows.length)/2;
        for(int j=0;j<rows.length;j++)for(int i=0;i<rows[j].length();i++)
            grid[top+j][left+i]=pigment(rows[j].charAt(i),dye);
        var img=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++){
            int u=register(x),v=register(y),c=grid[v][u];
            if(c==0)continue;
            int delta=0;
            if(register(y-1)!=v&&grid[v-1][u]!=c)delta+=8;
            if(register(x-1)!=u&&grid[v][u-1]!=c)delta+=5;
            if(register(y+1)!=v&&grid[v+1][u]!=c)delta-=7;
            if(register(x+1)!=u&&grid[v][u+1]!=c)delta-=5;
            img.setRGB(x,y,bevel(c,delta));
        }
        if(!ImageIO.write(img,"png",items.resolve(name+".png").toFile()))throw new IOException(name);
        count++;
    }

    private void head()throws IOException{
        // 绗缝软帽. Padded channels, a bound brow and two long ear flaps.
        draw("kit_0_1",OCHRE,
            "....######",
            "..##uauauu##",
            ".#a43434232b#",
            ".#4332322121#",
            "#a34323221210#",
            "#323232121210#",
            "#bbbbtbtbbbbo#",
            "#oaaaauttatbo#",
            "#32o######b21#",
            "#32#......#21#",
            "#32#......#21#",
            "#a1#......#b0#",
            ".##........##");
        // 宽檐铁盔. A broad horizontal kettle brim above the dark leather lining.
        draw("kit_0_2",OCHRE,
            "......####",
            "....##swmi##",
            "...#swmsmimi#",
            "..#swmmwmiimp#",
            "..#smmmsmiimp#",
            "..#mmmimippip#",
            ".#swssssmmmmii#",
            "#wwsssssmmmmiip#",
            "#immiiiiiippppp#",
            ".##pooooboopp##",
            "...#b#....#o#",
            "...#t#....#b#",
            "....#......#");
        // 护鼻战盔. The bronze brow flows into a long central nasal.
        draw("kit_0_3",OCHRE,
            ".....##",
            "....#yg#",
            "...#swsm#",
            "..#wsmimi#",
            ".#wsmmimip#",
            "#ssmmsmiimp#",
            "#smmmsmiiip#",
            "#yyggffggkk#",
            "#kkkgygkkko#",
            "#mp##yg##pi#",
            "#sy##yg##ki#",
            "#sm##gk##mi#",
            "#imip##pimp#",
            ".#sm#..#mi#",
            "..##....##");
        // 翼饰重盔. Horsehair folds over the closed helm, with a barred bevor.
        draw("kit_0_4",MADDER,
            "......#######",
            ".....#3443332##",
            ".....#321122221#",
            ".....#21####121#",
            "....##gk##..#10#",
            "...#swwsmi#..##",
            "..#swssmmmi#",
            ".#swssmmmiip#",
            ".#smmmmmiiip#",
            ".#yyggfyggkk#",
            ".#k###yg###k#",
            ".#sp##gk##pi#",
            ".#wssmmmmiip#",
            "..#spspmipi#",
            "..#mpspmipp#",
            "...########");
        // 金叶王冠. An open circlet and three chased leaf points.
        draw("kit_0_5",MADDER,
            ".......##",
            "......#fy#",
            ".##..#yffg#..##",
            "#yf#.#gyyg#.#fy#",
            "#fyg#.#yg#.#ygg#",
            "#ygg###yg###ggk#",
            ".#yoookygkoook#",
            ".#gfyyyffyyygk#",
            ".#ywgg4332ggsk#",
            ".#ggyg3221gggk#",
            "..#kyyy11yygk#",
            "...##########");
    }

    private void body()throws IOException{
        // 素麻短衣. An open, notched neck, short sleeves and an unadorned hem.
        draw("kit_1_0",LINEN,
            "....###..###",
            "..##431##123##",
            ".#44343bb33232#",
            ".#43333oo33221#",
            "#43233342332211#",
            "#33213323322111#",
            "#22123233322101#",
            ".####323332####",
            "....#323321#",
            "....#bbygbb#",
            "....#oogooo#",
            "...#332332221#",
            "...#321332121#",
            "...#211222110#",
            "....########");
        // 夹棉战袄. Quilted sleeves crossed by a diagonal leather strap.
        draw("kit_1_1",MADDER,
            "....###..###",
            "...#u4l##ltb#",
            "..#3432uuabo1#",
            ".#342321tb1211#",
            ".#32323to12211#",
            "#321132yo221110#",
            "#321132o3211110#",
            "#211bao23211b10#",
            "#bo#bo232211#ob#",
            ".###b2323211###",
            "....#tbyggbo#",
            "....#oooyboo#",
            "...#323222121#",
            "...#232121211#",
            "...#bttttttbb#",
            "....########");
        // 链甲罩袍. A deep-dyed tabard leaves mail exposed on both arms and skirt.
        draw("kit_1_2",TEAL,
            "....###..###",
            "..##smi##ims##",
            ".#smmissmimimm#",
            "#wsmip3222pmiip#",
            "#iips#3421#simp#",
            "#msmi#3321#imip#",
            "#siim#3321#misp#",
            "#imis#3221#ipmp#",
            "#pio#332221#oip#",
            ".###otbyygbo###",
            "....#iookoop#",
            "...#sm3221imi#",
            "...#im3221mip#",
            "...#si3221isp#",
            "....#i2111ip#",
            ".....######");
        // 铜钉札甲. Paired hide suspension straps, overlapping strips and studs.
        draw("kit_1_3",OCHRE,
            "...####..####",
            "..#gabi##ibag#",
            ".#ygtb4332btag#",
            "#gtbkobbbbotbgk#",
            "#bgkoytytytokkb#",
            "#tbtobbbbbbotbt#",
            "#bgkotytytyokkb#",
            "#im#obbbbbbo#pi#",
            "#mi#oytytyto#im#",
            ".####b2222b####",
            "....#obgybo#",
            "....#ookkoo#",
            "...#atbtatbtb#",
            "...#booooooob#",
            "...#ttbtatbtb#",
            "....########");
        // 分片板甲. High gorget, overlapping shoulder lames and a bright breast ridge.
        draw("kit_1_4",WOAD,
            ".....######",
            "....#smipim#",
            "..##imwsssmi##",
            ".#wssmiimmismi#",
            "#ssmmwssssmmiip#",
            "#imm#wswmsm#iip#",
            "#smi#smwmmi#smi#",
            "#imp#mmwmip#imp#",
            "#mi#pissmip#pmi#",
            ".####pppppp####",
            "....#ssmmmi#",
            "....#piiiip#",
            "....#smmmii#",
            "...#oobyggbo#",
            "...#swsipmmi#",
            "....########");
        // 金边御甲. Gilt chevrons and a split crimson skirt frame a silver breast.
        draw("kit_1_5",CLARET,
            ".....######",
            "....#gyyyyg#",
            "..###miipim###",
            ".#ywwgyggygwsy#",
            "#yssmmyyggmmmsg#",
            "#ggg#wwfyws#ggg#",
            "#wsm#ssymsi#ism#",
            "#ygg#ssygmi#ggg#",
            "#sm#pimgkmip#mi#",
            ".####syyygg####",
            "....#ssmmmi#",
            "....#boyfgo#",
            "...#gygkooyg#",
            "...#ssg32gmi#",
            "..#gmg3221gmk#",
            "...###.##.###");
    }

    private void legs()throws IOException{
        // 高筒皮靴. Rolled cuffs, cinch straps and a little heel.
        draw("kit_2_1",OCHRE,
            ".........######",
            "..######.#uabb#",
            "..#uaat#.#tabb#",
            "..#tabb#.#ooob#",
            "..#booob#.#tbo#",
            "...#atbo#.#tbo#",
            "...#ttbo#.#abo#",
            "...#atbo##ygbb#",
            "...#ttbo#toooo#",
            "..#gytbo#attbb#",
            ".#tboooobboooo#",
            "#aattbbb#.####",
            "#tbbbooo#",
            "#oooooo##",
            ".#######");
        // 铁片护胫. Strapped plates above plain leather feet.
        draw("kit_2_2",OCHRE,
            "..........####",
            "...####..#smii#",
            "..#swsi#.#miip#",
            "..#msmi#.#kmgg#",
            "..#gygg#.#smip#",
            "...#wsi#.#smip#",
            "...#smi#.#imip#",
            "...#imi#.#gkkp#",
            "...#ygg##tbbop#",
            "..#smiip#aattb#",
            "..#tbbbo#ooooo#",
            ".#aattbb#.####",
            "#tbbbooo#",
            "#oooooo##",
            ".#######");
        // 板甲战靴. Raised knee cops and a pointed sabaton with stepped lames.
        draw("kit_2_3",WOAD,
            "..........####",
            "...####..#swsm#",
            "..#swsm#.#wsmi#",
            ".#wssmi#.#imip#",
            ".#imsmi#.#ssip#",
            "..#ssmi#.#wsip#",
            "..#wsmip.#msip#",
            "..#msip#.#ygkm#",
            "..#msip##msmii#",
            "..#yggp#wsimim#",
            ".#smsmi#iippip#",
            ".#smmsmp######",
            "#wsimsmi#",
            "#msimsmi#",
            "#ippppip#",
            ".########");
    }

    private void mantles()throws IOException{
        // 猎人兜帽. A deep opening, pointed hood and a short green mantle.
        draw("kit_3_1",WELD,
            "......####",
            "....##4432##",
            "...#43332211#",
            "...#33aatt21#",
            "..#43toooob21#",
            "..#32o####o21#",
            "..#32o####o21#",
            "..#320####011#",
            "...#32o##o21#",
            "..#4322122101#",
            ".#33321yy11211#",
            "#332112gk221100#",
            "#a22123322111tb#",
            ".#ta3221111atb#",
            "..##tttaatt##",
            "....#######");
        // 戍卫长披. A high clasp and long folds of woad under a bronze hem.
        draw("kit_3_2",WOAD,
            "......##..##",
            ".....#43##12#",
            "....#433ip212#",
            "...#43322gyg21#",
            "...#32221yfk21#",
            "...#32321kg121#",
            "..#k2332120112#",
            "..#g2321321121#",
            "..#g3212321011#",
            ".#g32123211012#",
            ".#g32123210121k#",
            "#g321232110122k#",
            "#g2212321011kgk#",
            "#g2123211ggykk#",
            ".#gyyyyyg####",
            "..#######");
        // 貂裘大氅. Ermine, a brass brooch and heavy claret folds.
        draw("kit_3_3",CLARET,
            "....###..###",
            "...#elu##ule#",
            "..#eeleoollel#",
            ".#elulellelule#",
            ".#ueeleylelelu#",
            ".#olubgygbulo#",
            "..#3210g01211#",
            "..#3221021211#",
            "..#3213021121#",
            ".#332131221211#",
            ".#321231212121#",
            ".#321231212121#",
            "#e212321212111u#",
            "#lel32111121lel#",
            ".#llelulullulu#",
            "..############");
    }
    private void lance()throws IOException{
        // The campaign icon faces up and right like the other handheld weapons.
        // The forked madder pennon hangs just below the steel socket.
        draw("lance",MADDER,
            ".............###",
            "...........##sw#",
            "..........#wswm#",
            ".........#wswm#",
            "..##....#mswm#",
            ".#32##..#ipp#",
            ".#4322##gyg#",
            "..#32221#g#",
            ".#21121#ab#",
            "..###1#at#",
            "....##at#",
            "....#gy#",
            "...#tb#",
            "..#to#",
            ".#gy#",
            ".###");
    }
    public static void main(String[] args)throws IOException{
        if(args.length!=1)throw new IllegalArgumentException("Expected a resource pack root");
        var art=new InsigniaArt(Path.of(args[0]));
        Files.createDirectories(art.items);
        art.head();
        art.body();
        art.legs();
        art.mantles();
        art.lance();
        System.out.println("InsigniaArt wrote "+art.count+" item icons.");
    }
}
