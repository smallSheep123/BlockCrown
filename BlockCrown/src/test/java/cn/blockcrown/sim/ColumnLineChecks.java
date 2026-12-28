package cn.blockcrown.sim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/** Compare the live lookup tables, not Java source literals, to the signed text. */
public final class ColumnLineChecks {
    private static int checks,voices;
    private static void check(boolean result,String why){
        if(!result)throw new AssertionError(why);
        checks++;
    }
    private static String speak(String who,String text){return who+"：“"+text+"”";}
    private static String[][] script(Path path) throws Exception {
        var c=Campaign.create(143748);
        var signed=SignedEdition.read(path,"ColumnLines");
        java.util.function.UnaryOperator<String> approved=original->signed.text("ColumnLines",original);
        String doc=Files.readString(path);
        String[] section=doc.substring(doc.indexOf("### 3. 粮道巡护"),doc.indexOf("### 5. 八国变策")).split("### 4. 队长接令");
        String[][] replies=new String[2][3];
        Pattern quote=Pattern.compile("“([^”]+)”");
        int lords=0,answers=0,orders=0;
        for(String row:section[0].lines().filter(line->line.startsWith("| ")&&line.contains("“")).toList()){
            var part=row.split("\\|");String key=part[1].trim();
            var line=quote.matcher(row);
            if(key.equals("胜")||key.equals("败")){
                int end=key.equals("胜")?0:1;
                c.roll.cohort.voice=0;
                for(int who=0;who<3;who++){
                    check(line.find(),"missing reply "+key+"/"+who);
                    replies[end][who]=speak(ComradeLook.name(who),approved.apply(line.group(1)));voices++;
                    check(ColumnLines.result(c,end==0).equals(replies[end][who]),"incorrect voice "+key+"/"+who);
                }
                check(!line.find(),"unexpected fourth reply");answers++;continue;
            }
            int hero=lords++;
            String name=Dominion.LORDS[hero],town=c.sites.get(0).name;
            check(name.endsWith(key)&&line.find(),"incorrect commander "+name);
            check(ColumnLines.departure(hero,town).equals(speak(name,approved.apply(line.group(1)).replace("{城}",town))),name);voices++;
        }
        // The signature covers the complete toast, including the separate
        // instruction after the scout's speech. Rebuild it from the first edition.
        var expiry=Pattern.compile("(斥候：“[^”]+”)后接：\\*\\*(今日可再领军令)\\*\\*").matcher(section[0]);
        check(expiry.find(),"missing original expiry");
        check(ColumnLines.EXPIRED.equals(approved.apply(expiry.group(1)+" "+expiry.group(2))),"expiry");
        // Preserve the manuscript terms separately from the new unit-labelled control.
        for(boolean expedition:new boolean[]{true,false}){
            String source="随军截击 · N 人 · 获胜 +"+Career.DUTY_PAY+" 银"+
                    (expedition?" · 打完计远征 1 次，胜败都算，撤离不算":"");
            check(section[0].contains("**"+source+"**"),"original order terms");
            check(ColumnLines.reminder(15,expedition).equals(approved.apply("随军截击敌军 ")+15+
                approved.apply(" 人，获胜可得 ")+Career.DUTY_PAY+approved.apply(" 银")+
                (expedition?approved.apply("。胜负均计远征 1 次，撤离不算。"):"")),"order count, payment and credit");
        }
        String[] code={"突击","跟随","盾墙","坚守","散阵","骑兵包抄","停手","复令"};
        for(String row:section[1].lines().filter(line->line.startsWith("| ")&&line.contains("“")).toList()){
            check(row.startsWith("| "+code[orders]+" |"),"order number "+orders);
            var line=quote.matcher(row);
            for(int speaker=-1;speaker<3;speaker++){
                check(line.find(),"missing caption "+orders+" / "+speaker);
                String finalLine=approved.apply(line.group(1));
                check(finalLine.equals(ColumnLines.relay(orders,speaker)),"caption "+orders+" / "+speaker);
                check(line.group(1).length()<=20&&finalLine.length()<=20,"long field line");
                voices++;
            }
            check(!line.find(),"unexpected fifth reply");orders++;
        }
        check(lords==16&&answers==2&&orders==8&&voices==54,"incomplete manuscript");
        signed.complete("ColumnLines");
        for(int id=0;id<3;id++){
            c.roll.cohort.status[id]=id+1;
            c.roll.cohort.voice=id;
            check(ColumnLines.result(c,true).equals(id<2?replies[0][id+1]:""),"absent speaker "+id);
        }
        c.roll.cohort.status[2]=4;
        check(ColumnLines.result(c,false).isEmpty(),"fallen speaker");
        return replies;
    }
    private static void relay(){
        for(int speaker=-1;speaker<3;speaker++)for(int order=0;order<8;order++){
            var voice=new ColumnLines.Voice();String word=ColumnLines.relay(order,speaker);
            check(voice.call(0,order,speaker,false,true).isEmpty(),"busy officer");
            check(voice.call(1,order,speaker,true,false).isEmpty(),"no listener");
            check(voice.call(2,-1,speaker,true,true).isEmpty(),"unrelated signal");
            check(voice.call(3,order,speaker,true,true).equals(word),"first call");
            for(int t=4;t<163;t++)check(voice.call(t,(order+1)%8,speaker,true,true).isEmpty(),"spam "+t);
            check(new ColumnLines.Voice().call(10,order,speaker,true,true).equals(word),"other captain blocked");
            check(voice.call(163,order,speaker,true,true).equals(word),"still blocked after 8s");
        }
    }
    private static void road(String[][] responses,boolean win,boolean major,boolean leave,int first){
        Campaign c=ServicePatrolChecks.company(0,major);
        var lead=c.parties.get(c.career.attached);
        c.domain.commander(c,lead);
        int duty=c.career.duty;
        String old=c.career.roadNotice(c);
        check(duty>=0&&old.startsWith(Dominion.LORDS[lead.hero]+"："),"no departure");
        c.roll.cohort.voice=first;
        if(leave){
            c.command("stop",0,0);
            c.command("patrol",0,0);
            check(c.career.attached<0&&c.career.duty==duty&&c.career.roadNotice(c).equals(old),"detached leader");
        }
        c.intercept(duty);
        c.finishBattle(false,new int[4],0,0,null,new FieldDeeds(0,0,0,0,-1,-1),true);
        check(c.career.duty==duty&&c.roll.sieges==0&&c.roll.battles==0&&
              c.roll.cohort.voice==first&&!c.message.contains(responses[1][first]),"withdrawal exhausted reply");
        c.intercept(duty);
        c.finishBattle(win,new int[4]);
        String expected=responses[win?0:1][first];
        check(c.message.contains(expected),"missing afterword "+c.message);
        check(c.chronicle.pages.stream().anyMatch(page->page.detail.contains(expected)),"missing record");
        check(c.career.duty<0&&c.career.roadNotice(c).isEmpty()&&c.roll.battles==1&&c.roll.sieges==(major?1:0),"wrong settlement");
        check(c.roll.cohort.voice==(first+1)%3,"wrong rotation");
        c.finishBattle(win,new int[4]);
        check(c.log.stream().filter(line->line.contains(expected)).count()==1&&c.roll.cohort.voice==(first+1)%3,"repeated settlement");
    }
    public static void main(String[] args)throws Exception{
        var lines=script(Path.of(args.length==0?"design/claude/36/军旅成长与人生.md":args[0]));
        relay();
        for(int i=0;i<24;i++)road(lines,(i&1)>0,(i&2)>0,(i&4)>0,i/8);
        System.out.println("COLUMN_LINES_CHECKS_OK assertions="+checks+" quotes="+(voices+1)+" hints=3 outcomes=24");
    }
}
