"""Replay the 0.3.6 paired helm controls. Requires JDK 17. Only temporary
copies of resolve() and contact() are restored to the prior rules."""
from hashlib import sha256
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
MAIN = ROOT / "src/main/java/cn/blockcrown/sim"
TEST = ROOT / "src/test/java/cn/blockcrown/sim"
BUILD = ROOT / ".localbuild"
OLD = {
    "NavalDuel": ("    private void resolve(){", "    private void burn(", """    private void resolve(){
        for(int i=air.size()-1;i>=0;i--){
            Volley v=air.get(i);
            int age=tick-v.launched;
            double t=min(1d,age/(double)v.flight);
            Hull target=fleet[v.target];
            if(v.source==RAIDER&&t>.30){
                if(v.target!=OWN&&own.contains(v.x(t),v.z(t),.35))target=own;
                for(int wing=0;target.id==v.target&&wing<escorts;wing++){
                    Hull escort=fleet[CUTTER+wing];
                    if(escort!=target&&escort.hp>0&&escort.contains(v.x(t),v.z(t),0))target=escort;
                }
            }
            if(v.source!=RAIDER&&age>0&&(merchant.hp>0||escorts>0)){
                double first=Double.POSITIVE_INFINITY;
                int ally=-1;
                for(int j=0;j<size();j++){
                    double hit=NavalScreen.contact(v,fleet[j],age);
                    if(hit<first){first=hit;ally=j;}
                }
                if(ally>=0){
                    air.remove(i);
                    if(v==crossing)crossing=null;
                    events.add(new Signal(Event.INTERPOSE,ally,v,first));
                    continue;
                }
            }
            double intercepted=guard.contact(v,foe,t);
            if(intercepted>=0){
                air.remove(i);
                if(v==crossing)crossing=null;
                if(v.source==OWN)guard.report(true);
                events.add(new Signal(Event.DEFLECT,RAIDER,v,intercepted));
                continue;
            }
            boolean sail=v.aim==NavalWatch.CANVAS;
            boolean cut=sail&&t>.60&&NavalWatch.sail(target,v.x(t),v.z(t),v.height(t));
            if(age<v.flight&&target.id==v.target&&!cut)continue;
            air.remove(i);
            boolean raked=v==crossing;
            if(raked)crossing=null;
            if(target.hp==0||!(sail?cut:target.contains(v.x(t),v.z(t),.45))){
                events.add(new Signal(Event.MISS,target.id,v));continue;
            }
            int damage=target==own&&reinforced?(3*v.harm+2)/4:v.harm;
            target.hp=max(0,target.hp-damage);
            if(raked)crossed=22;
            if(v.source==OWN)guard.report(false);
            if(fire.lit(v))fire.strike(target,v,t,cut);
            else watch.struck(target.id,cut,v.source==OWN);
            events.add(new Signal(Event.HIT,target.id,v));
            if(target.hp==0)events.add(new Signal(Event.WRECK,target.id,v));
        }
    }
"""),
    "NavalScreen": ("    static double contact(", "    static int blocking(", """    static double contact(Volley v,Hull h,int age){
        if(v.source()==RAIDER||h.id==RAIDER||h.id==v.source()||h.hp()<=0||age==0)return Double.POSITIVE_INFINITY;
        double lo=age<0?0:max(0,(age-1.)/v.flight()),hi=age<0?1:min(1,age/(double)v.flight());
        double ageNow=max(0,age);
        double ux=h.dx(),uz=h.dz(),vx=h.vx(),vz=h.vz();
        double ax=v.x()-h.x()+vx*ageNow,az=v.z()-h.z()+vz*ageNow;
        double sx=v.aimX()-v.x()-vx*v.flight(),sz=v.aimZ()-v.z()-vz*v.flight();
        double nearest=max(lo,min(hi,-(ax*sx+az*sz)/max(1e-9,sx*sx+sz*sz)));
        double px=ax+sx*nearest,pz=az+sz*nearest;
        if(px*px+pz*pz>72)return Double.POSITIVE_INFINITY;
        double scaleX=width(h.id),scaleY=rise(h.id),scaleZ=length(h.id);
        double x=(az*ux-ax*uz)/scaleX,z=(ax*ux+az*uz)/scaleZ;
        double dx=(sz*ux-sx*uz)/scaleX,dz=(sx*ux+sz*uz)/scaleZ;
        double floor=box(v,lo,hi,x,z,dx,dz,BEAM*.5,HALF_LENGTH,-1.74,1.89*scaleY);
        double post=box(v,lo,hi,x,z-.72,dx,dz,.26,.26,0,12.18*scaleY);
        double sheet=box(v,lo,hi,x,z-1.6,dx,dz,4.8,2.8,
            (9.93-6.56*(.18+.82*h.trim()))*scaleY,10.02*scaleY);
        return min(floor,min(post,sheet));
    }
"""),
}


def run(*cmd):
    print(">", cmd[0], cmd[-1], flush=True)
    subprocess.run(list(map(str, cmd)), check=True, cwd=ROOT)


def replay(out, gson):
    # Compile everything once. Overlay the two old methods on an isolated
    # class path. Do not use production classes left in build/ or any save.
    current = out / "current"
    previous = out / "previous"
    current.mkdir()
    previous.mkdir()
    old_files = []
    for name, (start, end, body) in OLD.items():
        text = (MAIN / (name + ".java")).read_text(encoding="utf-8-sig")
        print(name, sha256(text.encode()).hexdigest(), flush=True)
        assert text.count(start) == text.count(end) == 1
        a = text.index(start)
        b = text.index(end, a)
        target = previous / (name + ".java")
        target.write_text(text[:a] + body + text[b:], encoding="utf-8")
        old_files.append(target)
    build = ["javac", "-proc:none", "-J-XX:+UseSerialGC", "-J-XX:ActiveProcessorCount=1",
             "-J-Xmx198m", "--release", "17", "-encoding", "UTF-8"]
    sim = sorted(MAIN.glob("*.java"))
    # An argument file avoids the Windows command-line size limit.
    args = out / "sources.txt"
    args.write_text("\n".join('"' + f.relative_to(ROOT).as_posix() + '"' for f in sim),
                    encoding="ascii")
    run(*build, "-d", current, "-sourcepath", "src/test/java", "@" + str(args),
        TEST / "NavalDeckChecks.java", HERE / "SightStats.java")
    run(*build, "-cp", current, "-d", previous, *old_files)
    from os import pathsep
    if gson:
        run(*build, "-cp", str(current) + pathsep + str(gson), "-d", current, HERE / "RunFleets.java")
    for key, cp in [("before", str(previous) + pathsep + str(current)), ("after", str(current))]:
        print(key, flush=True)
        run("java", "-XX:+UseSerialGC", "-XX:ActiveProcessorCount=1",
            "-Xmx64m", "-cp", cp, "cn.blockcrown.sim.SightStats", "64")
        if gson:
            run("java", "-XX:+UseSerialGC", "-XX:ActiveProcessorCount=1", "-Xmx150m",
                "-cp", cp + pathsep + str(gson), "cn.blockcrown.sim.RunFleets", "22")


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("--gson", type=Path, help="Gson 2.10.1 jar for the optional campaign replay")
    args = parser.parse_args()
    gson = args.gson.resolve(strict=True) if args.gson else None
    BUILD.mkdir(exist_ok=True)
    with TemporaryDirectory(dir=BUILD, prefix="naval-accuracy-") as folder:
        replay(Path(folder), gson)
