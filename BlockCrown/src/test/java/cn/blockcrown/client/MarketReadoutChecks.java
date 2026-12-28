package cn.blockcrown.client;

import cn.blockcrown.sim.ReportLines;
import java.util.function.ToIntFunction;

/** The two real receipts from v3-fortsupply-offer and v3-transit-quay.
 * Probe the font callbacks at several widths without starting a renderer. */
public final class MarketReadoutChecks {
    private static final String SUPPLY="2 日后可从市场购料。估价 65 银，预算 80 银";
    private static final String VOYAGE="抵达霜镜城，本航现银从 112 银到 102 银（-10 银），船体耐久 96/96，余货 2 份在船";
    private static int screens,complete,shortened,hovers;

    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static int measure(String s,int glyph){
        int w=0;
        for(int i=0;i<s.length();i++){
            char ch=s.charAt(i);
            w+=ch==' '?4:ch<128?6:glyph;
        }
        return w;
    }
    private static boolean rows(MarketReadout r,String full,int width,ToIntFunction<String> measure){
        check(r.full().equals(full),"changed hover text");
        if(r.rows().isEmpty())return false;
        StringBuilder text=new StringBuilder();
        boolean fit=true;
        for(int i=0;i<r.rows().size();i++){
            var line=r.rows().get(i);
            check(!line.isEmpty()&&ReportLines.safe(full,text.length()),"split amount "+r);
            fit=measure.applyAsInt(line)<=width;
            check(fit||i==r.rows().size()-1,"premature cut");
            check(r.row(i)>=r.hoverTop()&&r.row(i)+10<=r.hoverTop()+r.hoverHeight(),"dead row");
            text.append(line);
        }
        check(text.toString().equals(full),"hidden suffix lost");
        if(fit)complete++;else shortened++;
        return fit;
    }

    private static void hover(MarketReadout r,int start,int end,int first,int limit){
        int top=r.hoverTop(),bottom=top+r.hoverHeight();
        check(start<end&&top>=first&&bottom<=limit,"another control covered "+r+" at "+first+".."+limit);
        int x0=43,y0=67;
        for(int x:new int[]{start-1,start,(start+end)/2,end-1,end})
            for(int y:new int[]{top-1,top,(top+bottom)/2,bottom-1,bottom}){
                int mx=x0+x,my=y0+y;
                boolean hit=r.hovered((u,v,w,h)->mx>=u&&mx<u+w&&my>=v&&my<v+h,x0+start,y0,end-start);
                boolean edge=x==start-1||x==end||y==top-1||y==bottom;
                check(hit!=edge&&(!hit||!r.full().isEmpty()),"hover edge");
                hovers++;
            }
    }

    private static void examine(int width,int height,int glyph){
        ToIntFunction<String> font=s->measure(s,glyph);
        int w=Math.min(254,Math.max(234,width/3)),h=Math.min(312,height-81);
        int fw=w-12,fh=h-49;
        var notice=MarketReadout.supply(SUPPLY,fw,fh,font);
        boolean plaque=fh>=180;
        boolean fit=rows(notice,SUPPLY,plaque?fw-44:fw,font);
        int cost=21+(plaque?44:notice.rows().size()*14)+14;
        check(cost+38<=fh-32,"market quotes cover buttons");
        if(plaque){
            check(fit,"budget clipped in plaque");
            hover(notice,40,fw-4,notice.rows().size()>1?14:18,40);
            if(notice.rows().size()>1)check(notice.rows().get(0).endsWith("。"),"split quote from budget");
        }else if(notice.rows().isEmpty()){
            check(fh<124,"no visible notice");
            hover(notice,0,fw,0,12);
        }else{
            check(fit||fh<133,"unnecessary budget cut");
            hover(notice,0,fw,12,cost-21);
        }
        int dw=w-14,dh=h-30;
        for(String text:new String[]{VOYAGE,VOYAGE.repeat(4)}){
            for(boolean away:new boolean[]{false,true}){
                var dock=MarketReadout.dock(text,dw,dh,away,font);
                boolean readable=rows(dock,text,dw,font);
                if(text.equals(VOYAGE)&&dh>=207)check(readable,"clipped voyage "+dock);
                if(dock.rows().isEmpty())hover(dock,0,dw,14,34);
                else{
                    int first=away||dh<188?dh-17:dock.rig(0);
                    hover(dock,0,dw,125,first);
                    if(!away&&dh>=188){
                        int last=dh>=226?2:dh>=207?1:0;
                        for(int i=0;i<last;i++)check(dock.rig(i)+12<=dock.rig(i+1),"rig rows overlap");
                        check(dock.rig(last)+12<=dh-17,"rig explanation covers buttons");
                    }
                }
            }
            var hold=MarketReadout.hold(text,dw,dh,font);
            boolean complete=rows(hold,text,dw,font);
            if(text.equals(VOYAGE)&&dh>=190)check(complete,"clipped balance in hold");
            if(hold.rows().isEmpty())hover(hold,0,dw-49,0,19);
            else{
                hover(hold,0,dw,122,dh>=229?hold.cargoCard():dh-18);
                if(dh>=229)check(hold.cargoCard()+40<=dh-18,"hold card overlaps controls");
            }
        }
        screens++;
    }
    public static void main(String[] args){
        for(int width:new int[]{320,427,480,720,960,1280,1920})for(int glyph:new int[]{8,9,10,11}){
            for(int height=240;height<=394;height++)examine(width,height,glyph);
            for(int height:new int[]{450,540,720,1080})examine(width,height,glyph);
        }
        check(complete>0&&shortened>0,"missing long-receipt coverage");
        System.out.println("MARKET_READOUT_OK layouts="+screens+" complete="+complete+
            " clippedWithFullHover="+shortened+" pointerChecks="+hovers);
    }
}
