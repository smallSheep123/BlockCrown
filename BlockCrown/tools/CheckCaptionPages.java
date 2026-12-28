package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Civic;
import java.util.List;
import java.util.function.ToIntFunction;

/** The renderers consume the very rows checked here. Two synthetic metrics
 * exercise wider CJK glyphs, Latin advances and supplementary characters
 * without opening a window or requiring an atlas. */
public final class CheckCaptionPages {
    private static int checks,turns;
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        checks++;
    }
    private static int pixels(String value,boolean serif){
        int size=0;
        for(int i=0;i<value.length();){
            int cp=value.codePointAt(i);
            size+=cp>65535?13:cp<128?6:serif?11:9;
            i+=Character.charCount(cp);
        }
        return size;
    }
    private static void complete(boolean relay,boolean serif,int w,int h,List<Net.Reply> lines){
        var sheet=new CaptionPages(relay);
        for(var line:lines)sheet.receive(line,50);
        ToIntFunction<String> font=s->pixels(s,serif);
        int tick=0;
        StringBuilder speech=new StringBuilder(),header=new StringBuilder();
        for(;;){
            var p=sheet.frame(50+tick,w,h,font,serif,font);
            if(p==null)break;
            check(p.end()>tick&&turns++<100000,"stalled page");
            check(!p.rows().isEmpty()&&p.width()<=sheet.limit(w),"caption width");
            check(p.width()+sheet.margin()<=w-(relay?14:24),"outside screen");
            int top=sheet.bottom(h)-(relay?7:14)-14*p.rows().size();
            check(top>=h/2+8&&sheet.bottom(h)<=h-51,"covered aim or hotbar");
            for(var row:p.rows()){
                check(row.indent()>=0&&row.indent()+font.applyAsInt(row.words())<=p.width(),"text out of bounds");
                check(font.applyAsInt(row.speaker())<=p.width(),"name out of bounds");
                if(!row.speaker().isEmpty()&&!row.words().isEmpty())
                    check(font.applyAsInt(row.speaker())+8<=row.indent(),"overlap");
                if(row.words().isEmpty())header.append(row.speaker());
                speech.append(row.words());
                for(String value:List.of(row.words(),row.speaker()))if(!value.isEmpty())
                    check(!Character.isLowSurrogate(value.charAt(0))&&
                        !Character.isHighSurrogate(value.charAt(value.length()-1)),"broken code point");
            }
            check(sheet.frame(50+p.end()-1,w,h,font,serif,s->{throw new AssertionError("per-frame reflow");})==p,
                "page changed early");
            tick=p.end();
        }
        var expected=new StringBuilder();
        for(var line:lines)expected.append(line.words().replaceAll("\\R",""));
        check(expected.toString().contentEquals(speech),"lost or reordered words");
        if(lines.size()==1&&pixels(lines.get(0).name(),serif)>Math.max(124,sheet.limit(w)/3))
            check(lines.get(0).name().contentEquals(header),"lost title");
        check(tick>0&&!sheet.heard(lines.get(0).words()),"uncleared caption");
    }
    private static void transitions(boolean relay,String name,String longLine){
        var sheet=new CaptionPages(relay);
        Object face=new Object();
        sheet.receive(new Net.Reply(0,name,longLine),71);
        var mc=sheet.frame(71,320,240,face,false,s->pixels(s,false));
        var book=sheet.frame(71,320,240,face,true,s->pixels(s,true));
        var wide=sheet.frame(71,720,450,face,true,s->pixels(s,true));
        check(mc!=null&&book!=null&&wide!=null&&mc!=book&&book!=wide,"font and resize invalidation");
        var shortLine=longLine.substring(0,6);
        sheet.receive(new Net.Reply(0,name,shortLine),75);
        check(!sheet.heard(longLine)&&sheet.heard(shortLine),"stale exchange");
        sheet.receive(new Net.Reply(0,name,shortLine),76);
        sheet.receive(new Net.Reply(0,name,shortLine),78);
        var group=sheet.frame(78,320,240,face,false,s->pixels(s,false));
        check(group.rows().size()==3,"three simultaneous calls");
        if(relay)check(group.end()==76,"changed ordinary relay timing");
        sheet.receive(new Net.Reply(0,name,longLine),78);
        check(sheet.heard(longLine)&&!sheet.heard(shortLine),"fourth line starts fresh");
        check(!sheet.active(55),"clock reset");
        sheet.receive(new Net.Reply(91,name,longLine),80);
        check(!sheet.heard(longLine),"unrelated actor");
        sheet.receive(new Net.Reply(0,name,longLine),81);
        sheet.clear();
        check(!sheet.active(81),"explicit clearing");
    }
    private static void walk(String ordinary,String full,String pair){
        // A normal name stays put. A very long title can turn without
        // moving the dialogue block, including the compact one-row ribbon.
        for(boolean serif:new boolean[]{false,true})for(boolean single:new boolean[]{false,true})
            for(int height:new int[]{22,32,42})for(int width:new int[]{287,351,464}){
                ToIntFunction<String> measure=s->pixels(s,serif);
                for(String label:List.of(ordinary,ordinary.repeat(9),full,pair.repeat(48))){
                    var sig=FieldReply.signature(label,width,height,single,measure);
                    check(sig.width()<=width&&sig.indent()<=width-54,"name obscures walking line");
                    check(String.join("",sig.parts()).equals(label),"elided walking title");
                    check(sig.lines()>=1&&sig.lines()<=2,"walking height");
                    if(height==22)check(sig.lines()==1&&sig.indent()>0,"walking one-line box");
                    if(height==32&&sig.indent()==0)check(sig.lines()==1,"dedicated name row");
                    if(label.equals(ordinary))check(sig.parts().size()==1,"ordinary name rotates");
                    check(sig.at(0,76).equals(sig.parts().get(0))&&
                        sig.at(75,76).equals(sig.parts().get(sig.parts().size()-1)),"name endpoint");
                    int t=0;
                    for(String part:sig.parts()){
                        check(measure.applyAsInt(part)<=sig.width(),"walking title off screen");
                        while(t<76&&!sig.at(t,76).equals(part))t++;
                        check(t++<76,"walking title turn missed");
                    }
                }
            }
        int[] phrase=(ordinary+pair+"\n"+pair).codePoints().toArray();
        int n=ordinary.codePointCount(0,ordinary.length()),cp=pair.codePointAt(0);
        check(FieldReply.syllable(phrase,n)==cp&&FieldReply.syllable(phrase,n+1)==-1&&
            FieldReply.syllable(phrase,n+2)==cp&&FieldReply.syllable(phrase,n+3)==-1,
            "lip clock split a code point or voiced a line break");
    }

    private static String crop(String s,int room,ToIntFunction<String> width){
        int stop=0;
        while(stop<s.length()){
            int end=s.offsetByCodePoints(stop,1);
            room-=width.applyAsInt(s.substring(stop,end));
            if(room<0)break;
            stop=end;
        }
        return s.substring(0,stop);
    }
    private static void walkingPages(String name,String longName,String words,String pair){
        var c=new cn.blockcrown.sim.Campaign();
        c.tales.links[0].phase=cn.blockcrown.sim.Tales.FRIEND;
        c.tales.links[0].outcome=cn.blockcrown.sim.Tales.SELL;
        c.tales.links[0].trust=2;
        var promise=cn.blockcrown.sim.Courtesy.answer(c,cn.blockcrown.sim.Courtesy.SALUTE,6,0,false);
        check(promise.motion()==cn.blockcrown.sim.Motion.PONDER&&!promise.words().isBlank(),"missing companion reply");
        for(boolean serif:new boolean[]{false,true}){
            ToIntFunction<String> measure=s->pixels(s,serif);
            for(int height:new int[]{22,32,42})for(int width:new int[]{287,351,464})
                for(String title:List.of(name,longName))for(String line:List.of(words,pair.repeat(256),
                    words.substring(0,254)+"\r\n"+words.substring(256),words.substring(0,9),promise.words())){
                    int length=measure.applyAsInt(line),ticks=Civic.replyTicks(line);
                    boolean single=length<=width;
                    var sign=FieldReply.signature(title,width,height,single,measure);
                    float scale=height==42&&single&&length*1.5f<=width?1.5f:1;
                    var text=FieldReply.compose(line,width,sign,scale,ticks,measure,(s,n)->crop(s,n,measure));
                    check(String.join("",text.rows()).equals(line.replaceAll("\\R","")),"lost walking dialogue");
                    check(text.width()<=width&&text.width()>=sign.width(),"walking page width");
                    int count=(text.rows().size()+sign.lines()-1)/sign.lines();
                    check(count==(text.turns()==null?1:text.turns().length+1),"walking turn count");
                    int last=0;
                    if(text.turns()!=null)for(int end:text.turns()){
                        check(end>last&&end<ticks,"invisible walking page");last=end;
                    }
                    for(int i=0;i<text.rows().size();i++){
                        String part=text.rows().get(i);
                        int x=i%sign.lines()==0?sign.indent():0;
                        check(x+measure.applyAsInt(part)*scale<=text.width(),"walking text overrun");
                        check(!Character.isLowSurrogate(part.charAt(0))&&
                            !Character.isHighSurrogate(part.charAt(part.length()-1)),"walking page cut pair");
                    }
                }
        }
    }
    public static void verify(String name,String words,String longName,String pair){
        walk(name,longName,pair);
        walkingPages(name,longName,words,pair);
        for(boolean relay:new boolean[]{false,true}){
            for(boolean serif:new boolean[]{false,true})
                for(int[] size:new int[][]{{320,240},{360,279},{372,280},{384,288},{480,300},{720,450},{1280,720}}){
                    int w=size[0],h=size[1];
                    complete(relay,serif,w,h,List.of(new Net.Reply(0,longName,words)));
                    complete(relay,serif,w,h,List.of(new Net.Reply(0,name,words),new Net.Reply(0,name,pair.repeat(256)),
                        new Net.Reply(0,name,words.substring(2,207)+"\r\n"+words.substring(209))));
                    complete(relay,serif,w,h,List.of(new Net.Reply(0,name,words.substring(0,20)),
                        new Net.Reply(0,name,words.substring(20,40)),new Net.Reply(0,name,words.substring(40,60))));
                    complete(relay,serif,w,h,List.of(new Net.Reply(0,name.repeat(3),words.charAt(0)+"\n"+words.substring(1,52))));
                }
            transitions(relay,name,words);
        }
        System.out.println("CAPTION_PAGES_OK checks="+checks+" turns="+turns);
    }
}
