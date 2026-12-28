package cn.blockcrown.client;

import cn.blockcrown.sim.ReportLines;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Text room between fixed controls, in logical pixels relative to the card.
 * The last row retains the full remainder for the normal font fitter. */
record MarketReadout(String full,List<String> rows,int top,int step) {
    private static final int PITCH=14;

    static MarketReadout supply(String line,int w,int h,ToIntFunction<String> measure){
        if(h>=180){
            var rows=wrap(line,w-44,2,measure);
            return new MarketReadout(line,rows,rows.size()>1?16:23,12);
        }
        // In the small card keep both price rows above the delivery controls.
        if(h<124)return new MarketReadout(line,List.of(),1,12);
        int count=h<133?1:2;
        return new MarketReadout(line,wrap(line,w,count,measure),14,PITCH);
    }

    static MarketReadout dock(String line,int w,int h,boolean remote,ToIntFunction<String> measure){
        // Reserve every visible rig description and the two bottom buttons.
        int descriptions=remote?0:h>=226?3:h>=207?2:h>=188?1:0;
        int space=h-17-128;
        int limit=space/12-descriptions;
        if(limit<1||line.isEmpty())return new MarketReadout(line,List.of(),16,16);
        var rows=wrap(line,w,limit,measure);
        int last=descriptions==0?0:16+(descriptions-1)*17;
        int pitch=last+(rows.size()-1)*PITCH+13<=space?PITCH:
            Math.min(13,space/(descriptions+rows.size()));
        return new MarketReadout(line,rows,128,pitch);
    }

    static MarketReadout hold(String line,int w,int h,ToIntFunction<String> measure){
        if(h<159)return new MarketReadout(line,List.of(),2,13);
        int space=h-18-129-(h>=229?46:0);
        var rows=wrap(line,w,space/12,measure);
        int pitch=rows.isEmpty()?PITCH:Math.min(PITCH,space/rows.size());
        return new MarketReadout(line,rows,129,pitch);
    }

    int extra(){return Math.max(0,rows.size()-1)*step;}
    int rig(int i){
        return step==PITCH||rows.isEmpty()?144+17*i+extra():top+(rows.size()+i)*step;
    }
    int cargoCard(){return step==PITCH?148+extra():top+rows.size()*step+5;}
    int row(int i){return top+i*step;}
    int hoverTop(){return top-1;}
    int hoverHeight(){return Math.max(1,rows.size())*step;}

    @FunctionalInterface
    interface Pointer { boolean over(int x,int y,int w,int h); }
    boolean hovered(Pointer pointer,int x,int y,int w){
        return !full.isEmpty()&&pointer.over(x,y+hoverTop(),w,hoverHeight());
    }

    private static List<String> wrap(String line,int w,int count,ToIntFunction<String> measure){
        if(line.isEmpty())return List.of();
        if(count==1||measure.applyAsInt(line)<=w)return List.of(line);
        var fields=ReportLines.fields(line,w,measure);
        if(!fields.isEmpty()&&fields.size()<=count)return fields;
        // Prefer sentence and clause boundaries, but do not spend an extra
        // line on one if the remaining balance would then disappear.
        var rows=split(line,w,count,measure,true);
        return measure.applyAsInt(rows.get(rows.size()-1))<=w?rows:split(line,w,count,measure,false);
    }

    private static List<String> split(String line,int w,int count,ToIntFunction<String> measure,boolean clauses){
        var rows=new ArrayList<String>();
        while(rows.size()+1<count&&measure.applyAsInt(line)>w){
            int low=0,high=line.length();
            while(low+1<high){
                int mid=(low+high)/2;
                if(measure.applyAsInt(line.substring(0,mid))<=w)low=mid;
                else high=mid;
            }
            int stop=ReportLines.cut(line,low);
            if(stop==0)break;
            if(clauses){
                int end=line.lastIndexOf('。',stop-1)+1;
                if(end==0)end=line.lastIndexOf('，',stop-1)+1;
                if(end>0&&ReportLines.safe(line,end))stop=end;
            }
            rows.add(line.substring(0,stop));
            line=line.substring(stop);
        }
        rows.add(line);
        return rows;
    }
}
