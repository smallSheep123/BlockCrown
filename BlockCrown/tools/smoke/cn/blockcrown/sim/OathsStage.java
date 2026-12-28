package cn.blockcrown.sim;

/** Put the two real field columns face to face in a fresh, disposable campaign. */
public final class OathsStage {
    private OathsStage(){}
    public static void meet(Campaign c){
        if(c.career.realm!=2||!c.domain.hostile(0,2)||c.encounter>=0)throw new AssertionError("bad flags");
        var officer=Dominion.lord(c,1);
        officer.x=c.x;officer.y=c.y;officer.path.clear();
        officer.destination=officer.camp=-1;officer.readyAt=officer.inactiveUntil=0;
        officer.intent=Strategy.REST;
        c.intercept(c.parties.indexOf(officer));
    }
    public static boolean heard(Campaign c){return (c.roll.colours.seen&2)!=0;}
    public static String expected(){return ColoursText.get("old.1");}
}
