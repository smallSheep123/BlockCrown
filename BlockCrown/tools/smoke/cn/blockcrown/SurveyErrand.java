package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.sim.ChapterBattle.*;

/** Real terrain, real guards, native key leases. Only the actor's route and
 * interaction requests are driven. Never writes a scene stage or its outcome. */
final class SurveyErrand {
    private int action,started,attempt;
    private boolean wrongTwice,dry;
    private String image="";
    private static void expect(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private void move(ErrandOperation op,Vec3 p,Vec3 look){
        Vec3 d=look.subtract(p);var hero=op.hero;
        float pitch=(float)Math.toDegrees(Math.atan2(1.49-d.y,Math.max(.18,d.horizontalDistance())));
        hero.teleportTo(op.level,p.x,p.y,p.z,TrailRoad.yaw(d),pitch);
        hero.setDeltaMovement(Vec3.ZERO);hero.fallDistance=0;
        expect(!hero.isInWall(),"embedded in terrain "+p);
    }
    private void place(ErrandOperation op,int step,Vec3 p,Vec3 aim){
        if(action==step)return;
        action=step;started=op.now;move(op,p,aim);op.battle.hold(false);
        trace("ERRAND_WALK code="+op.ch.code+" action="+step+" at="+p+" focus="+aim);
    }
    private int duration(ErrandOperation op){return op.now-started;}
    private void ledger(FerryBooks f,boolean second){
        if(f.stage==0){
            if(second&&!f.key){
                place(f,1,f.slot,f.yard.fixed(-4,7).add(0,1.3,0));f.battle.hold(true);
            }else if(f.key){
                place(f,2,f.door,f.landing);if(duration(f)>12)f.battle.bash();
            }else{
                place(f,1,f.window,f.yard.fixed(2,9).add(0,1.2,0));
                if(duration(f)>8)f.battle.hold(true);
                if(duration(f)==80)image="window";
            }
        }else if(f.stage==1){
            int k=(f.flags&1)==0||action==10&&duration(f)<53?0:
                (f.flags&4)==0||action==12&&duration(f)<53?2:1;
            if(second&&attempt==0&&f.flags==7)k=0;
            if(second&&attempt==1)k=wrongTwice?2:1;
            if(k==0)place(f,10,f.yard.at(-2,3),f.books[0]);
            if(k==2)place(f,12,f.yard.at(3,6),f.books[2]);
            if(k==1)place(f,11,f.yard.at(-1,6),f.books[1]);
            int t=duration(f);
            if(t==14)f.battle.bash();
            if(t==30)image="ledger-"+k;
            if(t>34&&(second&&attempt==0?k==0&&f.flags==7:k==(wrongTwice?2:1)))f.battle.hold(true);
            expect(t<165,"cannot take book "+k+" at "+f.hero.position()+" "+f.hint());
        }else if(f.stage==2){
            if(action!=20){place(f,20,f.exit.add(0,0,1.65),f.exit.add(0,1.2,0));attempt++;}
        }
    }
    private void ink(FerryBooks f,boolean second){
        if(f.stage<2){
            place(f,1,f.counter,f.clerk.position().add(0,1.19,0));
            if(duration(f)==106||duration(f)==309)f.battle.bash();
            if(duration(f)==163)image="question";
        }else if(f.stage==2){
            if(dry){if(f.now>=f.wet-42)image="dry";return;}
            if(action==1&&duration(f)<611)return;
            if(second){place(f,4,f.door,f.counter);return;}
            if(action!=3)place(f,3,f.yard.at(2,5),f.stamp);
            if(f.now>f.wet-1530)f.battle.bash();
        }else if(f.stage==3)image="seal";
    }
    private void inn(BirchInn f,boolean second){
        if(f.progress<3){
            int k=f.progress;
            if(k>0&&action==k&&duration(f)<236){
                if(duration(f)==60)image="memory-"+k;
                return;
            }
            var p=f.stops[k];
            place(f,k+1,p.add(-2,0,0),p.add(0,k==0?2.11:.9,0));
            if(duration(f)==17)f.battle.bash();
        }else if(f.stage==2){
            if(action!=5)place(f,5,f.hero.position(),f.focus.add(0,1.3,0));
            f.hero.setShiftKeyDown(second);
            if(duration(f)==35)f.battle.bash();
        }
        if(duration(f)==27)image="memory-"+f.progress;
    }
    private void loft(KeyHouse f,boolean second){
        if(f.stage==0){
            if(second){
                if(f.now<2430)return;
                place(f,1,f.door,f.landing);if(duration(f)>5)f.battle.bash();
            }else{
                place(f,1,f.slot,f.yard.fixed(-4,7).add(0,1.6,0));
                f.battle.hold(true);if(duration(f)==120)image="vent";
            }
        }else if(f.stage==1){
            int k=f.progress;
            if(k<3){
                Vec3 to=k==0?f.yard.at(-2,3):k==1?f.yard.at(2,4):f.yard.at(1,7);
                place(f,k+2,to,f.piles[k].add(0,.67,0));
                f.battle.hold(true);
                if(duration(f)==35)image="grain-"+k;
                expect(duration(f)<124,"sacks "+f.hint());
            }else{
                Vec3 p=second?f.yard.at(0,2):f.yard.at(-3,7);
                place(f,5,p,second?f.door:f.slot);
                if(duration(f)>42)f.battle.bash();
            }
        }else if(f.stage==2)place(f,6,f.exit.add(0,0,-2),f.exit);
    }
    private void keys(KeyHouse f,boolean second){
        if(f.progress==0){
            place(f,1,f.yard.at(2,-4),f.folk[0].position().add(0,1.3,0));
            if(duration(f)==23)image="assembly";
            if(duration(f)==55){f.hero.setShiftKeyDown(second);f.battle.bash();}
        }else{
            if(f.progress==2)place(f,2,f.yard.at(11,-3),f.folk[5].position().add(0,1.05,0));
            if(f.progress==4)image="keys";
            if(f.progress==9&&action!=3)place(f,3,f.yard.at(4,-4),f.door.add(0,1.1,0));
            if(f.stage==2)image="locks";
        }
    }
    int expected(String mode,int code){
        return switch(mode){
            case "alarm","captured"->FieldMission.FAILURE;
            case "warrants"->code==LEDGER||code==LOFT?FieldMission.FAILURE:FieldMission.SUCCESS;
            default->FieldMission.SUCCESS;
        };
    }
    private void runForBoat(FerryBooks f,boolean surrender){
        if(!f.alarm){
            place(f,71,f.slot,f.yard.fixed(-4,7).add(0,1.3,0));
            f.hero.setShiftKeyDown(false);
            if(duration(f)>8)f.battle.bash();
            expect(duration(f)<60,"watch did not wake");
            return;
        }
        expect(f.stage==4&&f.seconds>=f.now,"invalid pursuit");
        if(surrender){
            if(f.now>f.seconds-40)image="caught";
        }else if(f.now>f.seconds-851)place(f,72,f.bridge,f.exit);
        else image="alarm";
    }
    private void warn(KeyHouse f,boolean full){
        if(f.alarm){
            if(f.now>f.seconds-1150)place(f,74,f.exit.add(0,0,-2),f.exit);
            else image="alert";
            return;
        }
        if(full&&f.progress<3){loft(f,false);return;}
        var sentry=f.men.stream().filter(s->!s.friendly()&&s.isAlive()).findFirst().orElseThrow();
        place(f,73,sentry.position().add(0,0,.8),sentry.position().add(0,1,0));
        if(duration(f)==2)f.hero.attack(sentry);
        expect(duration(f)<70,"guards ignored attack");
    }
    static boolean viaFlag(String mode){
        return mode.equals("depart")||mode.equals("recalled")||mode.equals("blueflag");
    }
    String tick(ErrandOperation op,int t,String mode){
        if(t==1)trace("ERRAND_START id="+op.ch.code+" floor="+op.yard.y+" door="+op.door+" slot="+op.slot+" flag="+op.battle.chapter().banner);
        if(t<45||op.conclusion!=ChapterScene.RUNNING)return image;
        expect(t<3870,"slow errand "+op.ch.code+" "+op.hint());
        boolean second=mode.equals("crosscheck");
        op.hero.setShiftKeyDown(true);
        if(viaFlag(mode)){
            // Exercise the actual five-second recall. A right ledger and a wrong
            // one can both be carried, but only the right one completes the task.
            boolean go=action==81||switch(mode){
                case "depart"->op.ch.code!=KEYS||op.progress==8;
                case "recalled"->op.ch.code==KEYS||op.stage==2;
                default->op.ch.code==KEYS?op.progress==9:op.stage==2;
            };
            if(go){
                Vec3 blue=op.battle.chapter().banner;
                place(op,81,blue,blue.add(0,1.23,1));op.battle.hold(true);return "leave";
            }
        }
        if(mode.equals("warrants")){
            wrongTwice=op.ch.code==LEDGER;
            dry=op.ch.code==INK;
            if(op.ch.code==KEYS){
                expect(op.guests.size()==11&&op.stage<2,"occupation sentries or fifth lock");
                if(op.progress==9)image="scattered";
            }
        }
        if(expected(mode,op.ch.code)==FieldMission.FAILURE&&!wrongTwice){
            if(op.ch.code==LEDGER)runForBoat((FerryBooks)op,mode.equals("captured"));
            else warn((KeyHouse)op,mode.equals("alarm"));
            return image;
        }
        expect(!op.alarm,"alerted at "+t+" "+op.hint()+" "+op.hero.position());
        switch(op.ch.code){
            case LEDGER->ledger((FerryBooks)op,second||wrongTwice||mode.equals("recalled"));
            case INK->ink((FerryBooks)op,second);
            case INN->inn((BirchInn)op,second);
            case LOFT->loft((KeyHouse)op,second);
            case KEYS->keys((KeyHouse)op,second);
            default->throw new AssertionError("wrong errand");
        }
        return image;
    }
    void verify(Campaign c,ErrandOperation op,String mode){
        int code=op.ch.code;var receipt=op.ch;boolean second=mode.equals("crosscheck");
        expect(op.guests.isEmpty()&&op.companion.isRemoved(),"actors left");
        if(mode.equals("recalled")){
            expect(!receipt.alarm&&c.stories.busy(code/100)&&c.stories.stage(code/100)<code/10%10,"early recall");
            if(code==LEDGER){
                expect(receipt.stage==2&&op instanceof FerryBooks f&&f.picked==0,"decoy never carried");
                expect(receipt.progress==0&&c.stories.tasks.evidence(1)!=3,"decoy entered as evidence");
            }else expect(receipt.progress==0&&!c.stories.tasks.keys()&&c.tales.with(4)&&c.message.contains("一把还没发"),"no keys issued "+c.message);
            return;
        }
        if(mode.equals("blueflag")){
            expect(!receipt.alarm&&!c.stories.busy(code/100)&&c.stories.stage(code/100)==code/10%10,"objective lost at blue flag "+c.message);
            if(code==LEDGER||code==LOFT)expect(receipt.stage==2&&receipt.progress==3&&
                c.stories.tasks.evidence(code==LEDGER?1:4)==3,"no original evidence");
            if(code==LEDGER)expect(op instanceof FerryBooks f&&f.picked==1,"wrong book carried");
        }
        if(mode.equals("depart")){
            expect(c.stories.busy(code/100)&&c.stories.stage(code/100)<code/10%10,"lost promise");
            if(code==KEYS)expect(receipt.progress==8&&!c.stories.tasks.keys()&&c.tales.with(4),"premature handover");
            if(code==LOFT)expect(!c.stories.tasks.doubled(c),"quiet exit increased watch");
            return;
        }
        if(expected(mode,code)==FieldMission.FAILURE){
            expect(c.stories.stage(code/100)>=code/10%10,"failure not recorded");
            if(code==LEDGER){
                int event=wrongTwice?2:mode.equals("captured")?1:0;
                expect(receipt.alarm!=wrongTwice&&receipt.extra==event&&receipt.progress==0&&
                    c.stories.tasks.evidence(1)==2,"wrong ledger outcome "+receipt.extra);
            }else{
                int notes=mode.equals("alarm")?2:1;
                expect(receipt.alarm&&receipt.progress==(notes==1?0:3)&&
                    c.stories.tasks.evidence(4)==notes&&c.stories.tasks.doubled(c),"loft evidence");
            }
            return;
        }
        switch(code){
            case LEDGER->expect(receipt.progress==3&&receipt.flags==7&&c.stories.tasks.evidence(1)==3&&(!second||op instanceof FerryBooks f&&f.tried),"ledger");
            case INK->expect(receipt.progress==(second||dry?0:1)&&receipt.stage>=2&&(!dry||op instanceof FerryBooks f&&f.now>=f.wet),"stamp");
            case INN->expect(receipt.extra==(second?2:1)&&receipt.progress==3,"bereaved");
            case LOFT->expect(receipt.flags==7&&c.stories.tasks.doubled(c),"day watch");
            case KEYS->expect(receipt.progress==9&&c.stories.tasks.keys()&&!c.tales.with(4)&&
                c.tales.where(4)==(mode.equals("warrants")?27:24),"appointment");
        }
    }
}
