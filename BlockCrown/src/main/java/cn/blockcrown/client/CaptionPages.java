package cn.blockcrown.client;

import cn.blockcrown.Net;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** One exchange, possibly several speakers. Time the entire exchange from
 * its last packet. Reflow on receipt, changing font or resizing, never per
 * glyph per frame. All coordinates here exclude the decorative margins. */
final class CaptionPages {
    record Row(String speaker,String words,int indent){}
    record Page(List<Row> rows,int width,int end){}
    private final ArrayList<Net.Reply> voices=new ArrayList<>(3);
    private final ArrayList<Page> pages=new ArrayList<>();
    private final boolean relay;
    private int first,received,duration,width,capacity;
    private boolean book;
    private Object type;

    CaptionPages(boolean relay){this.relay=relay;}

    void clear(){voices.clear();pages.clear();type=null;}
    void receive(Net.Reply line,int now){
        if(line.actorId()!=0)return;
        if(line.words().isBlank()){if(!relay)clear();return;}
        if(voices.isEmpty()||now<first||now-first>3||voices.size()==3){
            clear();first=now;
        }
        voices.add(line);pages.clear();received=now;
        int letters=0;boolean shortCall=relay;
        for(var item:voices){
            int n=count(item.words()),name=count(item.name());
            letters+=n+Math.max(0,name-12);
            if(n>20||name>20)shortCall=false;
        }
        duration=shortCall?40+12*voices.size():Math.max(88,28+4*letters);
    }
    boolean heard(String words){
        for(var line:voices)if(line.words().equals(words))return true;
        return false;
    }
    boolean active(int now){
        if(!voices.isEmpty()&&(now<received||now-received>=duration))clear();
        return !voices.isEmpty();
    }
    int bottom(int h){return h-(relay?(h<280?53:69):(h<280?51:75));}
    int margin(){return relay?24:26;}
    int limit(int w){return (relay?w-14:Math.min(397,w-24))-margin();}
    int capacity(int h){
        int room=bottom(h)-h/2-8-(relay?7:14);
        return Math.max(1,Math.min(relay?3:6,room/14));
    }
    Page frame(int now,int w,int h,Object font,boolean serif,ToIntFunction<String> measure){
        int span=limit(w),lines=capacity(h);
        if(span<64||!active(now))return null;
        if(pages.isEmpty()||width!=span||capacity!=lines||type!=font||book!=serif){
            width=span;capacity=lines;type=font;book=serif;
            reflow(measure);
        }
        for(Page page:pages)if(now-received<page.end)return page;
        return null;
    }

    private static int count(String s){return s.codePointCount(0,s.length());}

    private void reflow(ToIntFunction<String> measure){
        pages.clear();
        int gap=relay?8:10,shortest=width/3;
        // The usual three short formation orders share a name column. If
        // the longest answer cannot fit, wrap it instead of moving it left.
        int longLine=0,common=0;
        if(relay)for(var note:voices)longLine=Math.max(longLine,measure.applyAsInt(note.words()));
        int cap=relay?Math.min(124,Math.max(shortest,width-longLine-gap)):shortest;
        if(relay)for(var note:voices){
            int name=measure.applyAsInt(note.name());
            if(name<=cap)common=Math.max(common,name);
        }
        List<Row> rows=new ArrayList<>();
        for(var note:voices){
            int name=measure.applyAsInt(note.name());
            boolean header=name>cap||note.name().indexOf('\n')>=0||note.name().indexOf('\r')>=0;
            if(header)for(String part:wrap(note.name(),width,measure))rows.add(new Row(part,"",0));
            int indent=header?0:(relay?common:name)+gap;
            boolean start=true;
            for(String part:wrap(note.words(),width-indent,measure)){
                // Repeat a short signature on a continuation page. Very long
                // titles have their own rows, so even those are never elided.
                String signature=!header&&(start||rows.size()%capacity==0)?note.name():"";
                rows.add(new Row(signature,part,indent));start=false;
            }
        }
        int span=0;
        for(Row row:rows)span=Math.max(span,Math.max(measure.applyAsInt(row.speaker),
            row.indent+measure.applyAsInt(row.words)));
        int elapsed=0;
        for(int i=0;i<rows.size();i+=capacity){
            List<Row> page=List.copyOf(rows.subList(i,Math.min(i+capacity,rows.size())));
            int letters=0;
            for(Row row:page)letters+=count(row.words.isEmpty()?row.speaker:row.words);
            // Short calls keep the old timing. Multi-page dialogue gets
            // actual reading time and a pause even for a one-word final page.
            if(rows.size()<=capacity)elapsed=duration;
            else elapsed+=Math.max(40,12+4*letters);
            pages.add(new Page(page,span,elapsed));
        }
        duration=elapsed;
    }

    static List<String> wrap(String source,int width,ToIntFunction<String> measure){
        ArrayList<String> parts=new ArrayList<>();
        for(String line:source.split("\\R")){
            int start=0;
            while(start<line.length()){
                int end=start,pixels=0;
                while(end<line.length()){
                    int next=line.offsetByCodePoints(end,1);
                    pixels+=measure.applyAsInt(line.substring(end,next));
                    if(end>start&&pixels>width)break;
                    end=next;
                }
                if(end<line.length()){
                    int prev=line.offsetByCodePoints(end,-1);
                    if(prev>start&&("，。？！：、；’”）〕」》".indexOf(line.codePointAt(end))>=0||
                        "‘“（〔「《".indexOf(line.codePointAt(prev))>=0))end=prev;
                }
                parts.add(line.substring(start,end));
                start=end;
            }
        }
        return parts;
    }
}
