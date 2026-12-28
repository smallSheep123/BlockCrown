package cn.blockcrown.sim;
import static cn.blockcrown.sim.NavalDuel.*;
import static cn.blockcrown.sim.Naval.*;
import static java.lang.Math.*;
/** Control matrix only. The actual interception and damage resolution are
 * always performed by the loaded campaign classes, unmodified at runtime. */
public final class SightStats {
    private static Campaign convoy(int count){
        var c=Campaign.create(143748);
        var p=Realm.PLACES[30];c.setFoot(p.bx(),p.bz(),true);
        c.command("speed",4,0);
        if(count==2){c.gold=520;c.command("hire",2,0);}
        for(int i=0;i<count+2;i++){
            int code=i==0?BUY:i<=count?NavalFleet.BUILD:sail(35,CONVOY);
            var q=c.naval.offer(c,code);if(!q.enabled())throw new AssertionError(q.block());
            c.command("naval",code,q.stamp());
        }
        while(!c.mission.active()&&c.naval.sailing()&&c.time<900)c.tick();
        if(c.mission.type!=FieldMission.NAVAL||c.naval.fleet.manned(c)!=count)throw new AssertionError("fixture");
        return c;
    }

    /** Independently evaluate the geometry at a reported fraction, including
     * motion since the start of the tick. A sunk guard is still testable here. */
    private static int surface(Hull h,Volley v,int age,double f){
        double back=age-f*v.flight(),sx=v.x(f)+h.vx()*back,sz=v.z(f)+h.vz()*back;
        double side=abs(h.cross(sx,sz))/NavalScreen.width(h.id);
        double fore=h.along(sx,sz)/NavalScreen.length(h.id),y=v.height(f)/NavalScreen.rise(h.id);
        if(side<=BEAM/2+.002&&abs(fore)<=HALF_LENGTH+.002&&y>=-1.75&&y<=1.9)return 1;
        if(side<=.262&&abs(fore-.72)<=.262&&y>=0&&y<=12.2)return 2;
        if(side<=4.802&&abs(fore-1.6)<=2.802&&y>=9.92-6.56*(.18+.82*h.trim())&&y<10.03)return 3;
        return 0;
    }
    static void audit(String name,int count,Campaign[] atSea,int mode){
        long start=System.nanoTime();
        int trial=0,shoot=0,depart=0,aboard=0,down=0,barge=0,ended=0,own=0,cut=0,guard=0,
         rigging=0,other=0,wrong=0,over=0,enemyHP=0,cargo=0,traders=0,first=0;
        int liveTicks=0;
        for(int i=0;i<count;i++)for(int wind=0;wind<8;wind++){
            int power=1+(wind+i)%3;
            boolean heavy=(i&1)!=0;
            var d=atSea==null?new NavalDuel(i,heavy,heavy?132:96,true,wind,power):new NavalDuel(atSea[i%atSea.length]);
            if(d.merchant.hp()>0)traders++;
            trial++;
            // 0 = reefed, 1 = aimed, 2 = late opening, 3 = passive helm.
            int wait=mode<2?0:(i*19+wind*7)%225;
            for(int t=1;t<=950&&!d.ended()&&!d.boarded();t++){
                double r=mode==3?sin(i*.211+t/(double)(wind*5+16)):
                    mode<2?0:t<wait?((i+wind)%3-1):abs(d.bearing())>21?signum(d.bearing()):0;
                int sail=mode==3?i%3==0?0:i%3==1?-1:1:mode==2&&t<wait?1:-1;
                for(int wing=0;wing<d.escorts();wing++)d.order(wing,2,(i+wing+t/88)%4);
                if(mode==1){
                    var h=d.own;
                    double dx=d.foe.x()-(h.x()-h.dz()*NavalWatch.EYE_SIDE-h.dx()*NavalWatch.EYE_AFT);
                    double dz=d.foe.z()-(h.z()+h.dx()*NavalWatch.EYE_SIDE-h.dz()*NavalWatch.EYE_AFT);
                    d.watch.inputs(true,toDegrees(atan2(-dx,dz)),toDegrees(atan2(NavalWatch.EYE_HEIGHT-.52,hypot(dx,dz))),2);
                }
                d.step(r,sail,mode!=3&&t>wait&&t%4==1,8);
                liveTicks++;
                for(var e:d.events()){
                    Volley v=e.shot();
                    if(v==null||v.source()!=RAIDER)continue;
                    if(e.kind()==Event.LOOSE)shoot++;
                    if(e.kind()!=Event.HIT)continue;
                    int age=t-v.launched();
                    if(e.ship()!=v.target()){
                        int type=surface(d.hull(e.ship()),v,age,e.fraction()>0?e.fraction():min(1,age/(double)v.flight()));
                        if(type==0)wrong++;else if(type>1)rigging++;
                        guard++;
                    }
                    if(e.ship()==MERCHANT)barge++;
                    if(e.ship()==OWN)own++;
                    if(e.ship()>=CUTTER)cut++;
                }
            }
            if(d.phase()==Phase.WON)depart++;else if(d.boarded())aboard++;else if(d.phase()==Phase.LOST)down++;else other++;
            if(d.merchant.hp()>0){ended++;cargo+=d.merchant.hp();}
            first+=d.own.hp();enemyHP+=d.foe.hp();
        }
        System.out.printf("%s%d n%d t%d shot%d hits%d/%d/%d inter%d high%d false%d won%d boarded%d dead%d unresolved%d hold%d/%d hp%d cargo%d foe%d sec%.2f%n",
          name,mode,trial,liveTicks,shoot,own,barge,cut,guard,rigging,wrong,depart,aboard,down,other,ended,traders,first,cargo,enemyHP,(System.nanoTime()-start)*1.e-9);
    }
    public static void main(String[]args){
        int count=Integer.parseInt(args[0]);
        Campaign[] atSea={convoy(1),convoy(2),NavalDeckChecks.patrol(2,0)};
        for(int mode=0;mode<=3;mode++){
            audit("wind",count,null,mode);
            audit("wing",count,atSea,mode);
        }
    }
}
