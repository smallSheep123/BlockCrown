import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Original soldier skins. Run "java tools/CompanyArt.java" from the project root to regenerate. */
class CompanyArt {
    final BufferedImage im=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);
    final int cloth,hem,shadow,steel,leather=0x573B30;
    CompanyArt(boolean friend){
        cloth=friend?0x2F5D73:0x8F3F2B;
        hem=friend?0xD8C08A:0xCB7C46;
        shadow=friend?0x183748:0x502821;
        steel=friend?0x8A9C9C:0x776960;
        // Cap, steel brow, nasal guard and cheek plates.
        fill(0,0,32,16,steel);
        fill(0,10,32,1,hem);
        fill(0,11,32,5,shadow);
        fill(8,11,8,5,0x3F322E);
        fill(9,11,6,4,0xBC845C);
        fill(9,11,6,1,0x392921);
        fill(9,12,6,1,0xE0BD8B);
        fill(10,12,1,1,0x221F19); fill(13,12,1,1,0x221F19);
        fill(11,13,2,1,0x965D46);
        fill(8,10,1,5,steel); fill(15,10,1,5,steel);
        fill(10,14,4,1,0x472C23); fill(11,14,2,1,0xA66D4F);
        fill(11,8,2,3,hem);
        fill(0,15,32,1,cloth);
        // Tunic, mantle and belt.
        fill(16,16,24,16,cloth);
        fill(16,20,24,2,shadow);
        fill(16,22,24,1,hem);
        fill(16,28,24,2,leather);
        fill(23,28,2,2,hem);
        for (int i=0;i<2;i++){
            int x=21+i*12;
            fill(x+1,24,4,2,hem);
            fill(x+2,23,2,4,hem);
            fill(x+2,24,2,1,shadow);
        }
        // Gauntlets, shoulders, legs, boots.
        for(int k=0;k<2;k++) {
            int x=k==0?40:32, y=k==0?16:48;
            fill(x,y,16,16,steel); fill(x,y+6,16,1,hem);
            fill(x,y+7,16,4,cloth); fill(x,y+11,16,4,leather);
            fill(x,y+11,16,1,hem); fill(x,y+14,16,2,0xAC7853);
            x=k==0?0:16;
            fill(x,y,16,16,shadow); fill(x,y+4,16,2,cloth);
            fill(x,y+6,16,1,hem); fill(x,y+10,16,6,leather);
            fill(x,y+10,16,1,steel); fill(x,y+15,16,1,0x312522);
        }
    }
    CompanyArt(int page) {
        boolean trader=page==2;
        cloth=trader?0xB96C26:0x93452D;
        hem=trader?0xF3CA73:0xCB7642;
        shadow=trader?0x683822:0x552529;
        steel=0xC49752;
        int skin=trader?0xCB8859:0xDA9E72;
        int beard=0x46291E, linen=0xEDD2A0, boots=0x392622;
        // Face and hair. The expanded head layer only covers the cap or hood.
        fill(0,0,32,16,trader?beard:shadow);
        fill(9,10,6,6,skin);
        fill(9,11,2,1,beard); fill(13,11,2,1,beard);
        fill(9,12,2,1,linen); fill(13,12,2,1,linen);
        fill(10,12,1,1,0x2C3631); fill(13,12,1,1,0x2C3631);
        fill(11,13,2,1,0xB46B4B);
        fill(40,0,8,8,cloth);
        fill(32,8,32,2,cloth);
        if(trader) {
            fill(32,9,32,1,shadow);
            fill(32,10,32,1,hem);
            fill(44,9,2,2,steel);
            fill(44,9,1,1,0x468E76);
            fill(8,14,8,2,beard);
            fill(9,13,1,2,beard); fill(14,13,1,2,beard);
            fill(11,14,2,1,0x965D42);
            fill(10,15,1,1,0x80513B); fill(13,15,1,1,0x80513B);
        } else {
            fill(32,10,8,6,cloth); fill(48,10,16,6,cloth);
            fill(40,10,1,6,hem); fill(47,10,1,6,hem);
            fill(41,10,1,1,hem); fill(46,10,1,1,hem);
            fill(41,15,1,1,cloth); fill(46,15,1,1,cloth);
            fill(11,14,2,1,0x9B523D);
            fill(9,13,1,1,0xD3845D); fill(14,13,1,1,0xD3845D);
        }
        fill(16,16,24,16,cloth);
        fill(16,20,24,2,shadow); fill(16,22,24,1,hem);
        fill(16,27,24,2,leather); fill(23,27,2,2,steel);
        fill(16,31,24,1,shadow);
        if(trader) {
            // Linen apron with cross straps, reinforced seams, pocket and a brass coin.
            for(int x:new int[]{21,26}) fill(x,20,1,6,linen);
            fill(21,23,6,9,linen); fill(20,28,8,4,linen);
            fill(20,27,8,1,shadow); fill(21,27,1,1,steel);
            fill(22,29,4,2,0xCA995D); fill(22,29,4,1,0xA27441);
            fill(25,25,1,1,steel);
            for(int i=0;i<7;i++){
                fill(32+i,20+i,1,1,linen); fill(39-i,20+i,1,1,linen);
            }
        } else {
            // Diagonal sling continues over the shoulder to a wax-sealed mailbag.
            for(int i=0;i<8;i++) {
                fill(20+i,20+i,1,2,boots); fill(20+i,20+i,1,1,0xA06B44);
                fill(39-i,20+i,1,2,leather);
            }
            fill(22,22,2,1,steel);
            fill(24,26,6,5,boots); fill(25,27,4,3,0xB87642);
            fill(24,26,6,2,0xCD8950); fill(26,27,2,2,0x8C2922);
            fill(32,25,5,5,leather); fill(32,26,5,1,hem);
        }
        for(int k=0;k<2;k++){
            int x=k==0?40:32, y=k==0?16:48;
            fill(x,y,16,16,cloth);
            fill(x,y+5,16,1,hem); fill(x,y+10,16,4,trader?linen:leather);
            fill(x,y+13,16,1,shadow); fill(x,y+14,16,2,skin);
            x=k==0?0:16;
            fill(x,y,16,16,trader?cloth:0x545041);
            fill(x,y+5,16,1,hem); fill(x,y+10,16,6,leather);
            fill(x,y+10,16,1,boots); fill(x,y+15,16,1,boots);
        }
    }
    private void fill(int x,int y,int w,int h,int c){
        for(int j=y;j<y+h;j++) for(int i=x;i<x+w;i++){
            int offset=((j*719+i*47+i*j*31)&15)-8;
            im.setRGB(i,j,0xFF000000 | (c+offset*0x010101));
        }
    }
    public static void main(String[] args)throws Exception{
        var dir=new File("src/main/resources/assets/blockcrown/textures/entity");
        dir.mkdirs();
        ImageIO.write(new CompanyArt(true).im,"PNG",new File(dir,"company.png"));
        ImageIO.write(new CompanyArt(false).im,"PNG",new File(dir,"raider.png"));
        ImageIO.write(new CompanyArt(2).im,"PNG",new File(dir,"merchant.png"));
        ImageIO.write(new CompanyArt(3).im,"PNG",new File(dir,"courier.png"));
    }
}
