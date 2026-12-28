package cn.blockcrown;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/** One crosshair test in a loaded survey level. All four actors stay detached. */
final class SurveyGreetingPick {
    private SurveyGreetingPick(){}
    private static Soldier actor(ClientLevel level,int face,int job,double x,double z){
        var s=BlockCrown.SOLDIER.get().create(level);
        if(s==null)throw new AssertionError("Cannot create greeting subject");
        s.setId(-16200-face);
        s.setNoAi(true);
        s.occupation(job);
        s.identity(face);
        s.setPos(x,70,z);
        return s;
    }
    private static void expect(List<Soldier> group,Vec3 aim,Soldier wanted,boolean exact){
        var pick=Journey.greetingHit(group,new Vec3(0,71.5,0),aim);
        if(wanted==null?pick!=null:pick==null||pick.actor()!=wanted||pick.exact()!=exact)
            throw new AssertionError("Greeting target expected "+wanted+" exact="+exact+", got "+pick);
    }
    static void check(ClientLevel level){
        var shop=actor(level,1,2,0,4);
        var friend=actor(level,24,6,.54,2);
        var guard=actor(level,2,0,0,3);
        var leader=actor(level,8,5,0,5);
        var ahead=new Vec3(0,0,1);
        // The old angle/distance score preferred the closer companion over the shopkeeper.
        expect(List.of(friend,shop),ahead,shop,true);
        friend.setPos(friend.getBbWidth()*.5+.06,70,2);
        expect(List.of(friend),ahead,friend,false);
        expect(List.of(friend,shop),ahead,shop,true);
        expect(List.of(shop,friend),ahead,shop,true);
        expect(List.of(leader,guard,friend),ahead,guard,true);
        expect(List.of(guard,friend,leader),ahead,guard,true);
        expect(List.of(friend,leader),ahead,leader,true);
        expect(List.of(leader,guard,friend,shop),ahead.scale(-1),null,false);
        leader.setPos(0,70,9);
        expect(List.of(leader),ahead,null,false);
        Survey.trace("GREETING_PICK direct=shop margin=true escort=guard leader=true back=false far=false");
    }
}
