package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Pixel widths come from the selected MC font. Indices are UTF-16 offsets
 * returned by the font cropper. Never discard glyphs to impose a line break. */
public final class ReportLines {
    private ReportLines(){}
    private static final String DIVIDER=" · ";
    private static boolean number(int cp){return cp>='0'&&cp<='9';}
    private static boolean joint(int cp){return cp=='.'||cp==':'||cp=='/'||cp==',';}
    public static boolean safe(String text,int end){
        if(end<=0||end>=text.length())return true;
        if(Character.isLowSurrogate(text.charAt(end))&&Character.isHighSurrogate(text.charAt(end-1)))return false;
        int a=text.codePointBefore(end),b=text.codePointAt(end);
        if("，。？！：、；’”）〕」》".indexOf(b)>=0||"‘“（〔「《".indexOf(a)>=0)return false;
        // Keep 4 点, 6 小时 and 30 分钟 together in both fonts. Ignore
        // leading labels so a narrow column may still wrap before a number.
        int left=end,right=end;
        if(a==' ')left--;
        if(b==' ')right++;
        if(left>0&&right<text.length()&&number(text.codePointBefore(left))&&
            ("银日天人名点个件份匹架枚艘格座斤旗次场步时分秒刻周阶级成支组袋套把轮箱岁年块".indexOf(text.codePointAt(right))>=0||
             text.startsWith("小时",right)||text.startsWith("面包",right)))return false;
        if(a=='小'&&b=='时'||a=='分'&&b=='钟'||a=='面'&&b=='包')return false;
        if(number(a)){
            if(number(b)||b=='%'||b=='％'||b=='×')return false;
            if(joint(b)&&end+1<text.length()&&number(text.charAt(end+1)))return false;
        }
        if(number(b)&&(joint(a)&&end>1&&number(text.charAt(end-2))||"+-−×".indexOf(a)>=0))return false;
        return true;
    }
    public static int cut(String text,int limit){
        if(limit<=0||limit>=text.length())return limit;
        int at=limit;
        while(at>0&&!safe(text,at))at=text.offsetByCodePoints(at,-1);
        // A whole price can be wider than an exceptionally small tooltip.
        if(at>0)return at;
        return Character.isLowSurrogate(text.charAt(limit))?limit-1:limit;
    }

    /** Preserve each statistic and its unit. Balance the fields between rows,
     * retaining the number of lines needed by ordinary greedy wrapping.
     * If one field alone is too wide, the caller uses its normal prose layout. */
    public static List<String> fields(String text,int max,ToIntFunction<String> width){
        if(!text.contains(DIVIDER)||text.contains("“")||text.contains("\n"))return List.of();
        if(width.applyAsInt(text)<=max)return List.of(text);
        List<String> blocks=new ArrayList<>();
        for(int a=0;;){
            int end=text.indexOf(DIVIDER,a);
            String item=end<0?text.substring(a):text.substring(a,end);
            if(item.isBlank()||blocks.size()>=32)return List.of();
            blocks.add(item);
            if(end<0)break;
            a=end+DIVIDER.length();
        }
        int count=blocks.size(),gap=width.applyAsInt(DIVIDER);
        int[] widths=new int[count],next=new int[count],rows=new int[count+1];
        long[] cost=new long[count+1];
        for(int i=count-1;i>=0;i--){
            widths[i]=width.applyAsInt(blocks.get(i));
            if(widths[i]>max)return List.of();
            rows[i]=Integer.MAX_VALUE;
            for(int j=i,used=0;j<count;j++){
                used+=widths[j]+(j==i?0:gap);
                if(used>max)break;
                int k=1+rows[j+1];
                long slack=max-used,score=slack*slack+cost[j+1];
                if(k<rows[i]||k==rows[i]&&score<=cost[i]){
                    rows[i]=k;cost[i]=score;next[i]=j+1;
                }
            }
        }
        List<String> result=new ArrayList<>(rows[0]);
        for(int i=0;i<count;i=next[i]){
            String line=String.join(DIVIDER,blocks.subList(i,next[i]));
            if(width.applyAsInt(line)>max)return List.of();
            result.add(line);
        }
        return result;
    }
}
