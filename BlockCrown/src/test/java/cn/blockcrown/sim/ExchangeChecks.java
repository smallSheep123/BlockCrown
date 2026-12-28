package cn.blockcrown.sim;

import static cn.blockcrown.sim.Exchange.*;
import static cn.blockcrown.sim.Motion.*;

/** A linked return is an aimed, blockable second action, never extra damage
 * on the first attack. These checks also run without the client or Forge. */
public final class ExchangeChecks {
    private static int total;
    private static void check(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
        total++;
    }
    private static void rhythm(){
        for(int role=0;role<4;role++)for(int flags=0;flags<8;flags++){
            boolean upgraded=(flags&1)!=0,officer=(flags&2)!=0,ally=(flags&4)!=0;
            int trained=Fencing.training(role,upgraded,officer);
            for(int face=0;face<24;face++)for(int seq=1;seq<=30;seq++){
                int first=strike(role,face,seq-1,false,false);
                int next=following(role,trained,seq,officer,first);
                boolean allowed=(role==1&&(upgraded||officer)||role==3&&officer)
                    &&seq%3==1&&first!=BASH;
                check((next!=CALM)==allowed,"untrained or repeated follow");
                if(!allowed)continue;
                check(first!=next&&delay(next)>0&&duration(next)>delay(next),"proper second motion");
                check(role!=3||next==JAB,"dismounted officer's short point");
                check(following(role,trained,seq+1,officer,next)==CALM,"third hit");
                int old=Fencing.tempo(role,trained,first,seq+face,ally);
                int pace=Fencing.tempo(role,trained,next,seq+1+face,ally);
                int handoff=delay(first)+LINK;
                check(handoff<duration(first)&&handoff<old,"empty gap before return");
                check(LINK+delay(next)>10,"second hit in vanilla immunity");
                check(recover(handoff,old,pace)>=old+pace+4,"free third attack");
                check(Fencing.canCheck(next,5,1)&&!Fencing.canCheck(next,13,1),"parry rules");
            }
        }
        for(int action:new int[]{BREAK,BASH,COUCH,RIPOSTE,LOOSE,GUARD,RECOIL,STAGGER,JAB})
            check(following(1,3,1,true,action)==CALM&&following(3,3,1,true,action)==CALM,"special chain");
        check(!close(CALM,4,1)&&!close(CUT,6.26,1)&&!close(JAB,7.3,1),"follow range");
        check(close(REVERSE,6.25,.67)&&close(JAB,7,.9)&&!close(JAB,4,.63),"follow facing");
        check(!close(CUT,Double.NaN,1)&&!close(CUT,5,Double.NaN),"invalid aim");
        check(!within(JAB,7.5,1)&&!within(JAB,5,.65)&&within(JAB,7.25,.8),"contact reach");
        long tag=stamp(0,10,JAB);
        check((tag&127)==JAB&&elapsedOnAttach(tag,18)==delay(JAB)&&
            elapsedOnAttach(tag,100)==duration(JAB),"join after start");
        Fencing.Window window=new Fencing.Window();
        window.reserve(20,THRUST);
        check(!window.lane(24,JAB)&&window.lane(25,JAB),"crowded player");
        check(window.check(27,9,JAB,6,1)&&window.answer(27,9,4)>0&&window.answer(27,9,4)==0,"one reply");
    }
    private static void bearings(){
        for(int yaw=-720;yaw<=720;yaw+=5){
            double a=Math.toRadians(yaw);
            var front=direction(-Math.sin(a),Math.cos(a),yaw,false);
            var left=direction(Math.cos(a)*.26,Math.sin(a)*.26,yaw,true);
            check(Math.abs(front.side())<1e-5&&front.front()>.999&&!front.projectile(),"front");
            check(Math.abs(left.front())<1e-5&&left.side()>.999&&left.projectile(),"local left");
        }
        check(direction(0,0,0,true)==UNKNOWN&&direction(Double.NaN,1,20,false)==UNKNOWN,"no actor");
        check(direction(2,1,Float.NaN,true)==UNKNOWN,"invalid body");
        for(int i=-20;i<=260;i++){
            float age=i*.05f,s=shock(age),block=shield(age,false),broken=shield(age,true);
            check(s>=0&&s<=1&&block>=-.25f&&block<=1&&broken>=0&&broken<=1,"bounded contact");
            if(age<=0||age>=10)check(s==0,"injury lingers");
            if(age<=0||age>=SHIELD_TIME)check(block==0,"shield lingers");
            if(age<=0||age>=BREAK_TIME)check(broken==0,"break lingers");
            check(Math.abs(block-shield(age-.05f,false))<.07f,"abrupt shield change");
        }
        check(shock(1.5f)>.99f&&shield(1.5f,false)>.95f&&shock(1.5f)>shock(4)&&shock(4)>shock(8),"impact before recovery");
        check(shield(5,false)<-.2f&&shield(5,true)>.8f,"held rebound vs broken guard");
    }
    public static void main(String[] args){
        rhythm();bearings();
        System.out.println("ExchangeChecks "+total+" assertions");
    }
}
