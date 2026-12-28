package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;
import static cn.blockcrown.sim.WarCouncil.week;
import static cn.blockcrown.sim.Compact.has;

/** X2 and X4. A coalition is a set of governments, not an extra nation or army. */
public final class Coalitions {
    private static final int NORTH=4|8|16,SOUTH=1|2|32;
    private static final String[] ALLIANCES={"寒约","粮印同盟"};
    private static final int[] ORIGIN={0,3,2,4},DEST={15,13,19,17},FOE={3,0,1,1};
    private static final String[] DECLARATIONS={
        "赤岭跟{敌}也打上了。赤岭的人说，头一个就要去荒钟堡。",
        "暮砧说只是去苇塘村借粮。木匠那边却在赶做攻城槌。",
        "银杉人在林子边上集合，说要去落帆村。村里已经有人把船推下了水。",
        "霜隘对{敌}宣了战。雪线那边正在点兵，鸦岭关已经叫人上墙了。"
    };
    private int[] groups=new int[2],eligible=new int[2],huntAfter=new int[9];
    private int meeting,formed,action,task=-1,add=-1,omit=-1;
    private int exitUntil;
    private int horse,contractUntil,letter;
    public int hegemon=-1;
    private int hunters,end,version,choice,quit,hold;
    // A field posting is not an oath. Older saves have only the choice and
    // can recover a participating side without replaying any of its rewards.
    private int banner=-1,oath=-2;
    private boolean extended,giving;
    private static int candidates(int i){return i==0?NORTH:SOUTH;}
    private static int swap(int mask,int side){
        return has(mask,side)?(mask&~(1<<side))|(1<<CROWN):mask;
    }
    void inherit(Campaign c,int side,int born){
        int flag=1<<CROWN;
        for(int i=0;i<2;i++){
            if(has(groups[i],side)){
                groups[1-i]&=~flag;
                groups[i]=swap(groups[i],side);
                exitUntil=born+7;
            }
            eligible[i]=swap(eligible[i],side);
        }
        if(side==add)add=CROWN;
        if(side==omit)omit=CROWN;
        if(side==hegemon)hegemon=CROWN;
        if(side==banner)banner=CROWN;
        if(side==oath)oath=CROWN;
        horse=swap(horse,side);hunters=swap(hunters,side);quit=swap(quit,side);
        huntAfter[CROWN]=Math.max(huntAfter[CROWN],huntAfter[side]);
        version++;
    }
    private int leave(Campaign c){
        if(exitUntil<=c.day()||!c.compact.decrees.succeeded()||c.career.rank!=7||c.career.realm!=CROWN)return -1;
        return has(groups[0],CROWN)?0:has(groups[1],CROWN)?1:-1;
    }
    private static boolean survives(Campaign c,int i){return i>=0&&i<9&&c.domain.lands(c,i)>0;}
    private static int live(Campaign c,int mask){
        int found=0;
        for(int i=0;i<9;i++)if(has(mask,i)&&survives(c,i))found|=1<<i;
        return found;
    }
    public boolean allied(int a,int b){
        if(a<0||b<0||a==b)return false;
        return (has(hunters,a)&&has(hunters,b))||
            !(a==hegemon&&has(hunters,b)||b==hegemon&&has(hunters,a))&&
                (has(groups[0],a)&&has(groups[0],b)||has(groups[1],a)&&has(groups[1],b));
    }
    public boolean allowed(int a,int b){
        if(hegemon<0)return true;
        return (a<0||!has(hunters,a)||b==hegemon)&&(b<0||!has(hunters,b)||a==hegemon);
    }
    public int cavalry(Campaign c,int side){return side>=0&&has(horse,side)&&contractUntil>c.day()?20:0;}
    private int venue(Campaign c,int i){
        int town=i==0?16:4;
        if(has(candidates(i),c.sites.get(town).faction))return town;
        for(int n=0;n<8;n++)if(has(candidates(i),n)&&survives(c,n))return WarRoutes.capital(c,n);
        return -1;
    }
    private boolean present(Campaign c){
        for(int i=0;i<2;i++)if(here(c,venue(c,i))||c.career.rank>=5&&c.career.realm>=0&&
            (has(candidates(i),c.career.realm)||c.career.rank==7))return true;
        return false;
    }
    private static boolean friendly(Campaign c,int n,int members,int minimum){
        for(int i=0;i<9;i++)if(i!=n&&has(members,i)&&c.war.relation(n,i)>=minimum)return true;
        return false;
    }
    private int roster(Campaign c,int i){
        int live=live(c,candidates(i)),set=0;
        if(omit>=0)live&=~(1<<omit);
        if(add>=0&&has(eligible[i],add))live|=1<<add;
        for(int n=0;n<9;n++)if(has(live,n)&&(n==add||friendly(c,n,live,0))&&
            (c.domain.enemies[n]&set)==0)set|=1<<n;
        return Integer.bitCount(set)<2?0:set;
    }
    private void form(Campaign c){
        meeting=0;formed=c.day();task=-1;
        for(int i=0;i<2;i++){
            groups[i]=roster(c,i);
            int site=venue(c,i);
            String text=i==0?(groups[i]==0?"北方的使者没谈成，各自回国了。家家都缺粮，谁也不肯先说能出多少。":"寒约已立：无粮者有权取粮。盟书送到时，落款上还结着霜。"):
                (groups[i]==0?"盟书写好了，只有一家肯盖印。粮印同盟没有结成。":"粮印同盟已立：无契者无权取粮。书吏怕人涂改，每一行都盖了印。");
            c.compact.news(c,-1,site,ALLIANCES[i],text);
            if(i==letter-1)for(int n=0;n<8;n++)if(has(groups[i],n))trust(c,c.war.nations[n].ruler,5);
        }
    }
    private void additional(Campaign c,int i){
        double best=-1;int at=-1;
        for(int k=0;k<4;k++){
            int a=ORIGIN[k],b=c.compact.decrees.effective(FOE[k]),site=DEST[k];
            if(!has(groups[i],a)||!has(groups[1-i],b)||c.war.nations[a].wear>=50||
               c.war.fighting(c,a)>=2||c.war.fighting(c,b)>=2||c.war.truce(a,b)>c.day()||
               c.domain.hostile(a,b)||c.sites.get(site).faction!=b||!allowed(a,b))continue;
            double ratio=c.war.ratio(c,a,site);
            if(ratio>best||ratio==best&&(at<0||a<ORIGIN[at])){best=ratio;at=k;}
        }
        if(at<0)return;
        int a=ORIGIN[at],b=c.compact.decrees.effective(FOE[at]);
        if(!c.war.declare(c,a,b))return;
        c.war.claim(a,b,DEST[at]);
        c.war.proposal(c,a,WarCouncil.TAKE,DEST[at],28);
        c.compact.news(c,a,DEST[at],ALLIANCES[i]+"开辟第二战线",DECLARATIONS[at].replace("{敌}",c.country(b)));
        c.compact.congress.crises.secondFront(c,a,b);
    }
    private void auction(Campaign c,int seller){
        if(!survives(c,seller))return;
        int pick=-1,price=seller==6?S:2*S,wealth=price-1;
        for(int n=0;n<9;n++)if(has(groups[0]|groups[1],n)&&!c.domain.hostile(n,seller)&&
            c.war.nations[n].treasury>wealth&&!c.compact.budgetFrozen(c,n)){
            wealth=c.war.nations[n].treasury;pick=n;
        }
        if(pick<0)return;
        var to=c.war.nations[pick];var from=c.war.nations[seller];
        if(seller==6){
            if(from.food<10)return;
            to.food+=10;from.food-=10;
        }else{horse=has(groups[0],pick)?groups[0]:groups[1];contractUntil=c.day()+28;}
        to.treasury-=price;from.treasury+=price;
        c.compact.news(c,seller,WarRoutes.capital(c,seller),seller==6?"琥砂售粮":"枫原受雇",seller==6?
            "琥砂的粮车出发了。他们不管买主入了哪个盟，付得起价就卖。":"枫原骑手点清银子，勒马出发了。这回雇他们的是哪一方，他们照着军令打就是。");
    }
    private void dissolve(Campaign c,int i){
        if(groups[i]==0)return;
        horse&=~groups[i];groups[i]=0;
        c.compact.news(c,-1,-1,ALLIANCES[i]+"解散",ALLIANCES[i]+"散了。盟书还锁在箱子里，各国的人已经回家。");
    }
    public void dissolve(Campaign c){
        dissolve(c,0);dissolve(c,1);
        meeting=0;task=-1;if(formed==0)formed=-1;
        close(c,"");
    }
    private int neighbours(Campaign c,int side){
        int set=0;for(int n=0;n<9;n++)if(n!=side&&survives(c,n)&&c.war.adjacent(c,side,n))set|=1<<n;
        return set;
    }
    private boolean attending(Campaign c){
        if(hegemon<0)return false;
        int side=c.career.realm;
        if(c.career.rank>=5&&(side==hegemon||side>=0&&has(hunters,side)))return true;
        for(int n=0;n<9;n++)if(has(hunters,n)&&here(c,WarRoutes.capital(c,n)))return true;
        return false;
    }
    private void open(Campaign c,int side){
        hunters=neighbours(c,side);
        if(hunters==0)return;
        hegemon=side;end=c.day()+84;extended=giving=false;version++;choice=quit=0;
        huntAfter[side]=c.day()+224;hold=attending(c)?c.day()+7:0;
        for(int a=0;a<9;a++)if(has(hunters,a))for(int b=a+1;b<9;b++)
            if(has(hunters,b))c.war.peace(c,a,b,84);
        c.compact.news(c,side,WarRoutes.capital(c,side),"围猎霸主",huntNotice(c,side));
        attack(c);
    }
    private static String huntNotice(Campaign c,int country){
        return c.country(country)+"占了"+c.domain.lands(c,country)+"处地方。邻国先停了彼此的仗，凑到一起商量怎么对付它。";
    }
    private void attack(Campaign c){
        if(hegemon<0||hold>c.day()||giving)return;
        for(int n=0;n<9;n++)if(has(hunters,n)&&n!=CROWN&&!c.domain.hostile(n,hegemon)){
            if(!c.war.declare(c,n,hegemon))continue;
            int objective=WarRoutes.capital(c,hegemon);
            for(int j=0;j<48;j++)if(c.sites.get(j).faction==hegemon&&c.compact.congress.legal(j)==n){objective=j;break;}
            if(objective>=0)c.war.claim(n,hegemon,objective);
        }
        rally(c);
    }
    private int fighting(Campaign c){
        if(hegemon<0||choice!=1&&choice!=2||c.compact.finalPeace()||
            oath!=-2&&oath!=c.career.realm||choice==1&&c.career.realm==hegemon||
            choice==2&&c.career.realm!=hegemon&&(c.career.realm<0||c.career.rank<3))return 0;
        return hunters&c.domain.enemies[hegemon];
    }
    private int contingent(Campaign c){
        int front=fighting(c);
        if(front==0)return -1;
        if(choice==2)return hegemon;
        if(banner>=0)return has(front,banner)?banner:-1;
        if(c.career.realm>=0&&has(front,c.career.realm))return c.career.realm;
        int best=Integer.numberOfTrailingZeros(front);
        double distance=Double.POSITIVE_INFINITY;
        for(Party p:c.parties)if(p.kind==NOBLE&&p.faction>=0&&has(front,p.faction)&&p.count>0&&!c.compact.absent(c,p.hero)){
            double d=Math.hypot(p.x-c.x,p.y-c.y);
            if(d<distance){distance=d;best=p.faction;}
        }
        return best;
    }
    int fieldSide(Campaign c){
        int side=contingent(c);
        return side<0?c.career.realm:side;
    }
    // A borrowed column must never draw its volunteer into a clash with
    // their own country, a bystander, or a hunter that has made peace.
    boolean permits(Campaign c,int other){
        if(contingent(c)<0)return true;
        return other>=0&&other!=c.career.realm&&(choice==1?other==hegemon:has(fighting(c),other));
    }
    private void rally(Campaign c){
        if(banner>=0||c.encounter>=0||c.domain.underArms()||c.mission.active())return;
        int side=contingent(c);
        if(side<0)return;
        banner=side;oath=c.career.realm;
        int leader=c.career.appointment(c);
        if(leader>=0)c.career.attach(c,leader);
        else{
            // An army may have lost both commanders. Do not spawn a new one.
            int target=-1;double distance=Double.POSITIVE_INFINITY;
            for(int i=0;i<c.parties.size();i++){
                Party p=c.parties.get(i);
                if((p.kind!=NOBLE&&p.kind!=2)||!c.domain.enemy(c,p))continue;
                double d=Math.hypot(p.x-c.x,p.y-c.y);
                if(d<distance){distance=d;target=i;}
            }
            if(target>=0)c.command("chase",target,0);
        }
    }
    private void dismiss(Campaign c){
        if(choice!=1&&choice!=2)return;
        int home=c.career.realm;
        if(c.career.join>=0&&c.parties.get(c.career.join).faction!=home)c.halt();
        if(c.resumeCompany>=0&&c.resumeCompany<c.parties.size()&&c.parties.get(c.resumeCompany).faction!=home)c.clearRoute();
        if(c.career.attached>=0&&c.parties.get(c.career.attached).faction!=home){
            c.career.detach();
            if(c.encounter<0)c.halt();
        }
        if(banner>=0&&banner!=home&&c.domain.underArms()&&c.encounter<0)c.domain.lift(c,false);
        banner=-1;oath=-2;choice=0;
    }
    void settled(Campaign c,Party foe){
        if(choice==1&&foe.faction==hegemon&&(foe.kind==NOBLE||foe.kind==2||foe.kind==GATE))dismiss(c);
    }
    void standDown(Campaign c){
        if(banner>=0&&contingent(c)<0)dismiss(c);
    }
    private void close(Campaign c,String line){
        if(hegemon>=0&&!line.isEmpty())c.compact.news(c,hegemon,-1,"围猎霸主",line);
        dismiss(c);
        hegemon=-1;hunters=hold=0;giving=false;version++;
    }
    private void reduce(Campaign c){
        if(hegemon<0||c.domain.lands(c,hegemon)>=12)return;
        if(giving){
            c.compact.kept++;for(int i=0;i<9;i++)if(has(hunters,i))c.war.relate(i,hegemon,10);
            Folio.reply(c,hegemon,-1,"归还土地","城门上换了旗，没有人动手。守军交了钥匙，背着铺盖走了。");
        }
        int target=hegemon,former=hunters;
        close(c,"霸主退了。邻国刚收了兵，又为彼此的边界吵了起来。");
        for(int i=0;i<9;i++)if(has(former,i)&&c.domain.hostile(target,i))c.war.peace(c,target,i,84);
    }
    void peace(Campaign c,int a,int b){
        if(hegemon>=0&&(a==hegemon||b==hegemon)&&has(hunters,a==hegemon?b:a)){
            version++;standDown(c);
        }
    }
    void arrived(Campaign c){
        if(task<0||meeting==0||c.here!=task)return;
        letter=action;task=-1;
        Folio.reply(c,-1,c.here,"两盟成形",letter==1?"信很短：带斧头来，也带上空粮袋。":"信很长，条款写了好几页。最后一页只有三个字：请守约。");
    }
    void day(Campaign c){
        if(meeting>0&&meeting<=c.day())form(c);
        if(formed>0&&c.day()==formed+7){additional(c,0);additional(c,1);}
        if(hegemon<0)return;
        reduce(c);
        if(hegemon<0)return;
        standDown(c);
        if(hold>0&&c.day()>=hold){hold=0;giving=false;attack(c);}
        if(c.day()>=end){
            if(!extended){
                int before=hunters;
                for(int n=0;n<9;n++)if(c.war.nations[n].wear>=60)hunters&=~(1<<n);
                standDown(c);
                if(hunters!=0){
                    extended=true;end+=56;
                    c.compact.news(c,hegemon,-1,"围猎霸主",before==hunters?"围猎还没完。邻国又凑了一轮粮，说再打八周。":
                        "围猎还没完。有几国打不动，先带兵回家了。");return;
                }
            }
            close(c,"联盟散了。"+c.country(hegemon)+"没有被打垮。邻国把兵撤了回去，哨兵倒比从前多派了几个。");
        }
    }
    void week(Campaign c){
        Congress world=c.compact.congress;
        if(world.pact||world.session(c))return;
        if(formed==0&&meeting==0&&WarCouncil.week(c)>=17&&world.ended(c)<=2){
            int wars=0;
            for(int f=0;f<4;f++)if(c.domain.hostile(FrontTreaties.a(c,f),FrontTreaties.b(c,f)))wars++;
            if(wars>=2){
                eligible[0]=NORTH;eligible[1]=SOUTH;
                c.compact.news(c,-1,-1,"两盟成形","北方在商量怎样取粮，南方在商量怎样不给。两边都在找人送信。");
                if(present(c))meeting=c.day()+7;else form(c);
            }
        }
        if(formed>0){
            for(int i=0;i<2;i++)if(groups[i]!=0){
                int kept=live(c,groups[i]);
                if(Integer.bitCount(kept)<2)dissolve(c,i);else groups[i]=kept;
            }
            if((c.day()-formed)%28==0&&c.day()>formed){auction(c,6);auction(c,7);}
        }
        if(hegemon<0)for(int side=0;side<9;side++){
            if(c.day()>=huntAfter[side]&&c.domain.lands(c,side)>=16){open(c,side);break;}
        }
        attack(c);
    }
    private int lift(Campaign c,int side){
        return side<0||side>=9?0:c.compact.proposal(c,side,false);
    }
    private int toll(Campaign c,int side){
        return lift(c,side)>=50?0:S;
    }
    private String price(Campaign c,int side){
        return lift(c,side)<35?"提案值须达 35 点":missing(c,toll(c,side));
    }
    private String names(Campaign c,int mask){
        StringBuilder b=new StringBuilder();
        for(int n=0;n<9;n++)if(has(mask,n))b.append(b.length()==0?"":"、").append(c.country(n));
        return b.length()==0?"无":b.toString();
    }
    boolean attention(Campaign c){return leave(c)>=0||meeting>0&&action==0&&present(c)||hold>c.day()&&attending(c);}
    void list(Campaign c,List<Entry> out){
        if(meeting>0||formed>0&&(groups[0]|groups[1])!=0)
            out.add(new Entry(621,"两盟成形",leave(c)>=0?"可退出，剩余 "+(exitUntil-c.day())+" 日":
                meeting>0?task>=0?"送信至"+Folio.site(c,task):"盟书未定":"寒约与粮印", -1,leave(c)>=0||meeting>0&&action==0&&present(c)));
        if(hegemon<0)return;
        out.add(new Entry(622,"围猎霸主",c.country(hegemon)+"，剩余 "+(end-c.day())+" 日",hegemon,hold>c.day()&&!giving));
        if(giving)for(int i=0;i<2;i++)out.add(new Entry(623+i,"归还土地 第 "+(i+1)+" 页","须减至不足 12 处领地",hegemon,true));
    }
    private Sheet alliances(Campaign c){
        if(meeting<=0&&formed<=0)return null;
        int home=c.career.realm;
        int site=task>=0?task:venue(c,home>=0&&has(SOUTH,c.compact.decrees.original(home))?1:0);
        var f=new Folio(621,meeting+action*31+exitUntil*211,"两盟成形",meeting>0?"距落印 "+(meeting-c.day())+" 天":"两份盟书",site,-1,-1)
            .line(meeting>0?"北方在商量怎样取粮，南方在商量怎样不给。两边都在找人送信。":
                "寒约和粮印同盟都有了结果。往后谁找谁借粮，先看盟书。");
        for(int i=0;i<2;i++)f.line(BookRows.line(ALLIANCES[i]+"会场",Folio.site(c,venue(c,i))))
            .line(BookRows.line(ALLIANCES[i]+(meeting>0?"拟加入国":"成员国"),names(c,meeting>0?roster(c,i):groups[i])));
        if(task>=0)f.line("将盟书送到"+Folio.site(c,task));
        int inherited=leave(c);
        if(inherited>=0)f.add(7,"退出"+ALLIANCES[inherited],"与各成员国关系 −10 点，剩余 "+(exitUntil-c.day())+" 日");
        if(meeting<=0||action!=0)return f.sheet();
        if(!present(c))return f.line("须到会场，或以当事国将军以上身份参与。").sheet();
        for(int i=0;i<2;i++){
            int d=venue(c,i);
            f.add(1+i,"替"+ALLIANCES[i]+"送信","前往"+Folio.site(c,d),d<0?"无接收方":"");
        }
        if(home>=0&&has(NORTH|SOUTH,home)&&c.career.rank>=3){
            for(String row:c.compact.proposalRows(c,home,false))f.line(row);
            String hint=toll(c,home)>0?"出资 120 银":"不需出资";
            f.add(3,"劝本国加入",hint,price(c,home)).add(4,"劝本国不加入",hint,price(c,home));
        }
        if(c.career.rank==7)for(int i=0;i<2;i++){
            int m=roster(c,i);
            f.add(5+i,"以君主身份加入"+ALLIANCES[i],"与另一盟各国关系 −15 点",
                (c.domain.enemies[home]&m)!=0?"与成员交战中":!friendly(c,home,m,20)?"须与一国关系达到 20 点":"");
        }
        return f.sheet();
    }
    private int legal(Campaign c,int i){return c.compact.congress.legal(i);}
    private int surrender(Campaign c,int i){
        if(i<0||i>=48||c.sites.get(i).faction!=hegemon)return -1;
        int side=legal(c,i);
        if(side==hegemon||side==CROWN&&c.career.rank!=7)return -1;
        return side;
    }
    private void retreat(Campaign c){
        for(int t=0;t<48&&c.domain.lands(c,hegemon)>=12;t++){
            int best=-1;
            for(int i=0;i<48;i++)if(surrender(c,i)>=0&&(best<0||c.war.occupiedWeeks(i)<c.war.occupiedWeeks(best)))best=i;
            if(best<0)return;
            c.war.cede(c,best,legal(c,best));
        }
    }
    private Sheet hunt(Campaign c,int id){
        if(hegemon<0||id<622||id>624)return null;
        int home=c.career.realm,capital=WarRoutes.capital(c,hegemon);
        boolean king=c.career.rank==7&&home==hegemon;
        var f=new Folio(id,version,"围猎霸主",c.country(hegemon)+"（霸主）",capital,hegemon,
            Stories.key(true,c.compact.actor(c,c.war.nations[hegemon].ruler)))
            .line(BookRows.line("霸主领地",c.domain.lands(c,hegemon)+" 处"))
            .line(BookRows.line("围猎各国",names(c,hunters))).line(BookRows.line("期限","第 "+end+" 日"));
        if(id!=622){
            if(!king||!giving)return null;
            int first=(id-623)*24;
            for(int site=first;site<first+24;site++){
                int side=surrender(c,site);if(side>=0)f.add(site-first+1,Folio.site(c,site),"归还"+c.country(side));
            }
            if(f.orders.isEmpty())f.line("此页没有可以归还的土地。");
            return f.sheet();
        }
        f.line(huntNotice(c,hegemon));
        int side=contingent(c);
        if(side>=0)f.line(BookRows.line(choice==1?"随军参加下一战":"为霸主而战",c.country(side)));
        if(hold<=c.day()||!attending(c))return f.sheet();
        f.line(BookRows.line("答复剩余",(hold-c.day())+" 天"));
        if(king){
            if(giving)return f.line("选择归还土地，直至少于十二地。").sheet();
            f.add(4,"迎战联盟","本国士气 +10 点，厌战 +5 点").add(5,"归还土地","逐地归还，须减至不足 12 处领地");
            for(int n=0;n<9;n++)if(has(hunters,n))
                f.add(6+n,"与"+c.country(n)+"议和","支付 240 银，停战 84 日",c.war.relation(home,n)<0?"两国关系须不低于 0 点":missing(c,2*S));
        }else{
            if(home!=hegemon)f.add(1,"加入围猎","联盟各国声誉 +8 点，参加下一战");
            f.add(2,"为霸主而战","霸主交情 +2 点，联盟各国声誉 −10 点",home==hegemon||home>=0&&c.career.rank>=3?"":"须投军并达队正");
            for(String row:c.compact.proposalRows(c,hegemon,false))f.line(row);
            f.add(3,"劝霸主还地",toll(c,hegemon)==0?"不需出资":"出资 120 银",c.renown<60?"声望须达 60 点":price(c,hegemon));
        }
        return f.sheet();
    }
    Sheet page(Campaign c,int id){return id==621?alliances(c):hunt(c,id);}
    private void chooseAlliance(Campaign c,int a){
        int side=c.career.realm;
        if(a==7){
            int i=leave(c);if(i<0)return;
            exitUntil=0;groups[i]&=~(1<<CROWN);horse&=~(1<<CROWN);
            for(int n=0;n<8;n++)if(has(groups[i],n))c.war.relate(CROWN,n,-10);
            if(Integer.bitCount(groups[i])<2)dissolve(c,i);
            c.note("退出"+ALLIANCES[i]+"，与各成员国关系 −10 点。");
            return;
        }
        action=a;
        if(a<=2){task=venue(c,a-1);arrived(c);return;}
        String line;
        if(a<=4){
            c.gold-=toll(c,side);
            if(a==3){add=side;line="你的国家决定入盟。有几国送来贺礼，另外几国把使者叫了回去。";}
            else{omit=side;var n=c.war.nations[side];n.wear=bound(n.wear-5);line="使者收起没盖印的盟书，当场告辞走了。";}
        }else{
            int i=a-5;
            eligible[i]|=1<<side;add=side;
            for(int n=0;n<8;n++)if(has(roster(c,1-i),n))c.war.relate(n,side,-15);
            line="你在盟书上盖了印。另一盟的使者起身就走，门关得很响。";
        }
        Folio.reply(c,side,c.here,"两盟成形",line);
    }
    void choose(Campaign c,int id,int a){
        if(id==621){chooseAlliance(c,a);return;}
        if(hegemon<0)return;
        version++;
        if(id!=622){
            int i=24*(id-623)+a-1,recipient=surrender(c,i);
            if(recipient>=0){c.war.cede(c,i,recipient);reduce(c);}return;
        }
        int target=hegemon;var n=c.war.nations[target];
        String line;
        switch(a){
            case 1,2->{
                boolean hunt=a==1;
                for(int i=0;i<9;i++)if(has(hunters,i))c.compact.reputation(i,hunt?8:-10);
                if(!hunt)trust(c,n.ruler,10);
                line=hunt?"火堆边的人互相看了看，往旁边挪了挪，给你腾了个位置。":"你摊开地图，四面插的都是敌旗。传令兵站在旁边，等着听你先往哪边派哨。";
            }
            case 3->{
                int before=c.domain.lands(c,target);
                c.gold-=toll(c,target);retreat(c);
                line=c.domain.lands(c,target)<before?c.country(target)+"答应交出几处地方。当晚，墙上的岗哨减了一半。":
                    "他们口头答应还地，可谈到地契归属，一夜都没定下一处。";
            }
            case 4->{n.morale=bound(n.morale+10);n.wear=bound(n.wear+5);line="你下令迎战。军官们围着地图标出四面敌军的动向，连夜传令布防。";}
            case 5->{giving=true;return;}
            default->{
                int other=a-6;
                hunters&=~(1<<other);quit|=1<<other;c.gold-=2*S;c.war.nations[other].treasury+=2*S;
                c.war.peace(c,target,other,84);
                Folio.reply(c,target,-1,"围猎霸主","使者谈妥条件，坐车出了城。围攻你的国家少了一个。");
                if(hunters==0)close(c,"");return;
            }
        }
        choice=a;hold=0;
        Folio.reply(c,target,-1,"围猎霸主",line);
        reduce(c);attack(c);
    }
    boolean valid(Campaign c){
        if(groups==null||eligible==null||huntAfter==null||groups.length!=2||eligible.length!=2||huntAfter.length!=9)return false;
        return exitUntil>=0&&((groups[0]|groups[1]|eligible[0]|eligible[1]|horse|hunters|quit)&~511)==0&&
            (groups[0]&groups[1])==0&&meeting>=0&&formed>=-1&&formed<=c.day()&&action>=0&&action<=6&&
            task>=-1&&task<48&&add>=-1&&add<=8&&omit>=-1&&omit<=8&&letter>=0&&letter<=2&&
            hegemon>=-1&&hegemon<=8&&end>=0&&version>=0&&choice>=0&&choice<=5&&hold>=0&&
            banner>=-1&&banner<=CROWN&&oath>=-2&&oath<=CROWN&&
            (hegemon>=0||hunters==0&&!giving);
    }
}
