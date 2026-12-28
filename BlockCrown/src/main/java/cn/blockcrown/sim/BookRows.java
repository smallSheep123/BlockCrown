package cn.blockcrown.sim;

import java.util.function.ToIntFunction;

/** A plain label/value line in an otherwise free-form folio. The number is
 * right-aligned to within one space of the active font. Keep a single draw
 * call so the original text and its bounds remain available to readers. */
public final class BookRows {
    private static final String GAP="    ";
    private BookRows(){}
    public static String line(String name,String value){return name+GAP+value;}
    public static String plain(String line){return line.replace(GAP," ");}
    /** Leave enough unused space at the bottom of a leaf to move a whole
     * reply or its settlement to the next one. Oversize paragraphs must be
     * split normally. Padding never reaches the ledger or the server. */
    public static int padding(int first,int length,int capacity){
        if(first<0||capacity<=1||length<=1||length>capacity)return 0;
        int left=capacity-first%capacity;
        return length>left?left:0;
    }
    /** A single leaf can trade decorative spacing for room to compare the
     * replies and their consequences. Preserve the regular type size.
     * Return a negative value when the separate decision page is necessary. */
    public static int choicePitch(int available,int lines,int pitch,int choices){
        if(choices<1||choices>3||lines<0||pitch<11)return -1;
        int room=available-choiceStrip(choices);
        if(room<0)return -1;
        if(lines==0)return pitch;
        int step=Math.min(pitch,room/lines);
        return step>=11?step:-1;
    }
    public static int choiceStrip(int choices){return 25*choices+5;}
    public static String align(String text,int room,ToIntFunction<String> measure){
        int i=text.indexOf(GAP);
        if(i<=0||i+4>=text.length()||text.indexOf(GAP,i+1)>=0||
                text.indexOf('\n')>=0||text.indexOf('“')>=0||text.indexOf('”')>=0||
                text.indexOf('「')>=0||text.indexOf('」')>=0||text.indexOf('§')>=0)return text;
        // Leave oversized values unpadded for the normal per-font word
        // wrapper. Never ellipsize, cut a number or insert layout into saves.
        int spare=room-measure.applyAsInt(text);
        if(spare<=0)return text;
        int space=measure.applyAsInt(" ");
        if(space<=0||spare<space)return text;
        String left=text.substring(0,i),right=text.substring(i);
        int count=Math.min(160,spare/space);
        String padded=left+" ".repeat(count)+right;
        int gap=room-measure.applyAsInt(padded);
        if(gap>=0&&gap<space)return padded;
        // The book font advances by a fractional space. Font.width rounds
        // a single glyph up, so measure complete runs if the estimate drifted.
        int low=gap<0?0:count,high=gap<0?count-1:160;
        String best=gap<0?text:padded;
        while(low<high){
            int mid=(low+high+1)>>>1;
            String row=left+" ".repeat(mid)+right;
            int diff=room-measure.applyAsInt(row);
            if(diff<0)high=mid-1;
            else if(diff<space)return row;
            else{best=row;low=mid;}
        }
        return best;
    }
}
