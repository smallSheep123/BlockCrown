package cn.blockcrown.sim;

import java.util.List;
import java.util.function.ToIntFunction;

public final class ReportLinesChecks {
    private static int checks;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static int pixel(String text){
        return text.codePoints().map(c->c==' '?4:c>255?9:6).sum();
    }
    public static void main(String[] args){
        var examples=List.of("国库 720 银 · 王权 60 · 离心 20 · 忠诚 60",
            "白桦驿 · 兵力比 151% · 粮 8.0 周 · 厌战 10",
            "今日 06:30 · −126 银 · 接舷 22/48 · 折损 7 · 经验 +47");
        int total=0;
        for(ToIntFunction<String> width:List.<ToIntFunction<String>>of(ReportLinesChecks::pixel,s->s.length()*10)){
            for(String text:examples)for(int w=66;w<365;w++){
                List<String> lines=ReportLines.fields(text,w,width);
                boolean tooWide=false;
                for(String token:text.split(" · "))if(width.applyAsInt(token)>w)tooWide=true;
                check(lines.isEmpty()==tooWide,text+" fallback "+w);
                if(tooWide)continue;
                check(String.join(" · ",lines).equals(text),"data disappeared");
                for(String line:lines)check(width.applyAsInt(line)<=w&&!line.startsWith("·")&&!line.endsWith("·"),"divider "+line);
                total++;
            }
        }
        for(String value:List.of("125","8.0","−27","+999","151%","34/55","06:30","3,450","×27","4 点","5.5 小时","−12 银","30 分钟","2份","14人","2 面包")){
            String s="粮 "+value+" 周";
            for(int j=1;j<value.length();j++)
                check(ReportLines.cut(s,2+j)==2,"split "+value+" at "+j);
        }
        for(String s:List.of("旗上画着“鹿角”。","王权 100。","铎林，等等！","向北𠀋再走。","花了 1200 银。")){
            for(int i=1;i<=s.length();i++){
                int end=ReportLines.cut(s,i);
                check(end>0&&end<=i&&!Character.isHighSurrogate(s.charAt(end-1)),"bad cut "+i);
            }
        }
        check(ReportLines.fields("奥德里克：“这事 · 到此为止。”",80,String::length).isEmpty(),"split speech");
        check(ReportLines.cut("1200",2)==2,"too narrow");
        System.out.println("REPORT_LINES_OK checks="+checks+" layouts="+total);
    }
}
