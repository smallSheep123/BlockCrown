package cn.blockcrown.client;

import cn.blockcrown.CrownSeat;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Realm;
import net.minecraft.client.gui.GuiGraphics;

/** Inlaid stones on the chart and a north-up rubbing of the sovereign's market square. */
final class CrownAtlas {
    private static final int INK=0xff3e291d,BRASS=0xffc59153,RUST=0xffb56b4c;
    private static final int[] IVORY={0xfff9deb1,0xfff3ca86,0xfffcf0d5,0xffece4d8,0xffffebbc,0xffead58b};
    private static final int[] BASALT={0xff42404a,0xff352e36,0xff201d25,0xff302834,0xff484554,0xff302f36};
    private final CampaignScreen book;
    private Campaign source;
    private int seat=-1,offered,seized;
    private final int[] local=new int[CrownSeat.SLOTS],inlaid=new int[CrownSeat.SLOTS];
    private String[] detail;
    CrownAtlas(CampaignScreen book){this.book=book;}

    void update(Campaign c){
        if(source==c)return;
        source=c;seat=CrownSeat.seat(c);offered=seized=0;detail=null;
        for(int i=0;i<local.length&&i<c.sites.size();i++){
            local[i]=c.compact.stone(i);
            inlaid[i]=CrownSeat.counted(c,i);
            if(inlaid[i]==1)offered++;
            if(inlaid[i]==2)seized++;
        }
    }
    private static int color(int site,int kind){
        return (kind==1?IVORY:BASALT)[Realm.PLACES[site].produce()];
    }
    private static String label(int kind){return kind==1?"献石":"夺石";}
    private void jewel(GuiGraphics g,int site,int x,int y,int size){
        boolean pale=local[site]==1,counts=inlaid[site]!=0;
        int rim=pale?INK:0xfff2c489;
        int stone=counts?color(site,local[site]):pale?0xffc8b9a4:0xff615857;
        g.fill(x,y,x+size,y+size,rim);
        g.fill(x+1,y+1,x+size-1,y+size-1,stone);
        if(size>=5){
            g.fill(x+1,y+size-2,x+size-1,y+size-1,pale?BRASS:RUST);
            if(!pale)g.fill(x+size/2,y+1,x+size/2+1,y+size/2+1,RUST);
            if(!counts)g.fill(x,y+size-1,x+size,y+size,0xff84705a);
        }
    }
    void mark(GuiGraphics g,int id,int x,int y,int size){
        if(id>=local.length)return;
        int left=x-size/2,end=y-size/2+size;
        // Stay inside the fort's existing reservation, clear of the siege flag,
        // the national shield and the route brackets, even at the first zoom step.
        if(id==seat&&size>=11){
            g.fill(x-3,end-3,x+4,end,INK);
            g.fill(x-2,end-2,x+3,end-1,0xffffd875);
        }
        if(local[id]!=0){
            int s=size>=21?7:size>=13?5:3;
            jewel(g,id,left,end-s,s);
        }
    }
    void index(GuiGraphics g,int id,int cx,int cy,int width){
        if(id>=local.length)return;
        int side=width/2-14;
        if(local[id]!=0){
            jewel(g,id,cx-side-4,cy-10,9);
            book.middle(g,label(local[id]),cx-side,cy+3,INK);
        }
        String note=id==seat?"王庭":inlaid[id]!=0?"入座":local[id]!=0?"暂存":"";
        if(!note.isEmpty())book.middle(g,note,cx+side,cy-4,INK);
    }
    String note(int id){
        if(id>=local.length)return "";
        String row=local[id]==0?"":label(local[id])+(inlaid[id]!=0?"已入座":"暂存");
        if(id==seat)return "王庭获献 "+offered+" 块，夺得 "+seized+" 块"+(row.isEmpty()?"":"，本地"+row);
        return row.isEmpty()?"":"本地"+row;
    }
    @SuppressWarnings("deprecation")
    private void pavement(GuiGraphics g,int center,int y,int step){
        int left=center-CrownSeat.WIDTH*step/2;
        g.drawManaged(()->{
            for(int r=0;r<CrownSeat.HEIGHT;r++)for(int col=0;col<CrownSeat.WIDTH;col++){
                int id=CrownSeat.socket(col,r);
                if(id<0)continue;
                int x=left+col*step,z=y+r*step,kind=inlaid[id];
                int face=kind==0?0xff956444:color(id,kind);
                g.fill(x,z,x+step,z+step,INK);
                g.fill(x+1,z+1,x+step,z+step,face);
                g.fill(x+1,z+1,x+step,z+2,kind==0?0xffb28460:kind==1?0xfffff2d4:RUST);
            }
        });
    }
    boolean margin(GuiGraphics g,int cx,int cy,int width){
        if(seat<0)return false;
        int span=width-8;
        String caption=source.sites.get(seat).name+"的冠座";
        book.middle(g,book.measure(caption)<=span?caption:"冠座",cx,cy-75,INK);
        pavement(g,cx,cy-63,Math.min(6,span/CrownSeat.WIDTH));
        String tally="献 "+offered+"  夺 "+seized;
        book.middle(g,book.measure(tally)<=span?tally:"献"+offered+" 夺"+seized,cx,cy-16,INK);
        return true;
    }
    // A narrow chart and the relief view have no side margin. Attach the same
    // rubbing to the court tooltip, never to a party or another control's hint.
    void inspect(int site,String[] tip){detail=site==seat?tip:null;}
    int inset(String[] tip){return detail!=null&&detail==tip?CrownSeat.HEIGHT*4+4:0;}
    void inset(GuiGraphics g,int cx,int y){pavement(g,cx,y,4);}
}
