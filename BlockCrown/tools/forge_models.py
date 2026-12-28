"""Bake the campaign's modular blades into the regular MC model atlas.

Each assembly is built around the same grip. Bit 0 is the head, bit 1
lengthens the haft and bit 2 adds a metal pommel or ferrule. No replacement
textures or overrides in the Minecraft namespace are required.
"""
from pathlib import Path
import json

ITEMS=Path(__file__).resolve().parents[1]/"src/main/resources/assets/blockcrown/models/item"
OUT=ITEMS/"workshop"
IRON,STEEL,EDGE,DARK,BRASS,HIDE,OAK,ASH,RED,BLUE,GREEN,PLUM=range(12)

def model(form):
    group=form//8
    heavy,long,rim=(bool(form & (1<<i)) for i in range(3))
    display=json.loads((ITEMS/"lance.json").read_text(encoding="utf8"))["display"]
    boxes=[]
    def box(x0,y0,z0,x1,y1,z1,tone,bright=None):
        def patch(tint):
            a,b=tint%4*4,tint//4*2
            return {"texture":"#metal","uv":[a+.25,b+.25,a+3.75,b+1.75]}
        first=[round(x0+8,3),round(y0,3),round(z0+8,3)]
        last=[round(x1+8,3),round(y1,3),round(z1+8,3)]
        assert all(-16<=x<y<=32 for x,y in zip(first,last))
        faces={side:patch(bright if side=="up" and bright is not None else tone)
               for side in ("down","up","north","south","west","east")}
        boxes.append({"from":first,"to":last,"faces":faces})
    def post(start,end,width,color,depth=None,shine=None):
        a,b=width/2,(depth if depth else width)/2
        box(-a,start,-b,a,end,b,color,shine)
    if group!=2:
        for side in ("righthand","lefthand"):
            display["thirdperson_"+side]={"rotation":[29,0,0],"translation":[0,2,1.5],"scale":[.97]*3}
            display["firstperson_"+side]={"rotation":[-30,3,7],"translation":[.5,.65,-.5],"scale":[.93]*3}
        display["gui"]={"rotation":[12,19,-40],"translation":[-1.45,-1.5,0],"scale":[.83 if long else .9]*3}
        display["fixed"]={"rotation":[0,0,-37],"translation":[0,-1.5,0],"scale":[.79]*3}
        display["ground"]={"rotation":[0,0,-73],"translation":[0,3,0],"scale":[.6]*3}
        low=1 if long else 2
        post(low,9,1.32,HIDE,1.16)
        for i in range(4):post(3.6+i*1.23,3.9+i*1.23,1.42,17 if i%2==0 else 21,1.26)
        post(low-.22,low+.3,1.55,BRASS if rim else DARK)
        if rim:
            post(low-1.6,low-.22,1.95,IRON,1.7)
            post(low-1.2,low-.92,2.04,BRASS,1.8)
            post(low-1.95,low-1.6,1.19,BRASS)
        elif group==0:
            post(low-1.72,low-.22,1.84,BRASS,1.35)
            post(low-1.42,low-.5,2.4,BRASS,1.15)
            post(low-1.3,low-.68,.82,RED,1.46)
        else:
            post(low-1.3,low-.22,1.29,OAK)
            post(low-.8,low-.44,1.43,HIDE)
    if group==0:
        y=10.7 if long else 9
        if long:post(9,y,1.34,HIDE)
        metal=BRASS if rim else IRON
        post(y-.4,y+.2,1.68,metal)
        post(y+.2,y+1,6.15,metal,1.42,STEEL)
        for sign in (-1,1):
            x=3.1*sign
            box(x-.42,y-.33,-.77,x+.42,y+.75,.77,metal,STEEL)
        post(y-.1,y+1.43,2.02,DARK,1.76)
        post(y+.19,y+1,.84,BRASS if rim else BLUE,1.97)
        y+=1
        end=y+(11.4 if heavy else 12.2)+(1 if long else 0)
        width=3.03 if heavy else 2.06
        post(y,end,width,IRON,.68)
        for sign in (-1,1):
            x=sign*(width/2-.18)
            box(x-.18,y,-.361,x+.18,end,.361,EDGE)
        post(y+.23,end-.44,.56 if heavy else .29,DARK if heavy else STEEL,.74)
        if heavy:post(y+1.3,y+1.9,1.04,BRASS,.81)
        post(end,end+1.3,width*.63,STEEL,.63)
        post(end+1.3,end+2.08,width*.28,EDGE,.59)
    if group==1:
        y=20.65 if long else 17.3
        post(9,y,1.33,OAK,1.4)
        post(9,9.58,1.53,HIDE)
        post(y-4,y-3.49,1.52,BRASS if rim else HIDE)
        if rim:post(y-3.49,y-2,1.43,DARK,1.49)
        post(y-2,y+1,2.2,IRON,2.2,STEEL)
        post(y+1,y+1.45,1.46,BRASS if rim else ASH,1.47)
        box(-2.9,y-1.45,-.91,-1.1,y+.42,.91,DARK,IRON)
        if heavy:
            box(-3.64,y-1.68,-1.11,-2.9,y+.68,1.11,STEEL,EDGE)
            box(1.1,y-2.07,-.89,3.22,y+1.12,.89,DARK,STEEL)
            box(3.22,y-3.26,-.72,4.53,y+1.86,.72,IRON,STEEL)
            box(4.53,y-4.37,-.57,5.93,y+2.18,.57,STEEL,EDGE)
            box(5.93,y-3.87,-.44,6.71,y+1.77,.44,EDGE)
            box(1.57,y-1.23,-.92,2.56,y-.23,.92,BRASS)
        else:
            box(1.1,y-1.22,-.85,3.1,y+.71,.85,IRON,STEEL)
            box(3.1,y-2.61,-.64,4.13,y+1.21,.64,IRON,STEEL)
            box(4.13,y-3.28,-.55,5.04,y+1.77,.55,STEEL,EDGE)
            box(5.04,y-2.9,-.38,5.7,y+1.32,.38,EDGE)
            box(2.44,y-3.22,-.46,4.13,y-2.61,.46,STEEL)
    if group==2:
        low=-10 if long else -6
        post(low,low+1.4,1.41,DARK)
        post(low+1.4,low+1.9,1.65,BRASS if rim else IRON)
        post(low+1.9,3.2,1.34,OAK)
        post(3.2,8.6,1.54,HIDE)
        post(8.6,9.38,2.35,BRASS if rim else HIDE)
        if rim:
            post(9.38,9.95,3.83,STEEL)
            post(9.95,10.78,2.97,DARK)
            post(10.78,11.36,2,BRASS)
        else:
            post(9.38,10.02,2.92,HIDE)
            post(10.02,11.36,1.87,17)
        y=24 if long else 20
        post(11.36,y,1.31,ASH if long else OAK)
        post(y,y+.84,1.63,BRASS if rim else IRON)
        post(y+.84,y+2.27,1.5,DARK)
        if heavy:
            post(y+1.7,y+2.6,5.05,IRON,1.13,STEEL)
            for x in (-2.3,2.3):box(x-.36,y+2.6,-.49,x+.36,y+3.34,.49,EDGE)
        post(y+2.27,y+4.28,3.17 if heavy else 2.3,IRON,.98)
        post(y+4.28,y+6.19,1.95 if heavy else 1.54,STEEL,.91)
        post(y+2.4,y+6.18,.52,EDGE,1.17)
        post(y+6.19,y+8,.79,EDGE,.82)
        cloth=BLUE if rim else RED
        box(.63,y-2.83,-.19,3.3,y-.36,.19,cloth)
        box(3.3,y-3.21,-.15,5.4,y-.82,.15,cloth)
        box(5.4,y-3.21,-.11,6.81,y-2.44,.11,BRASS)
        box(5.4,y-1.61,-.11,6.81,y-.82,.11,BRASS)
    return {"parent":"minecraft:block/block","textures":{"metal":"blockcrown:item/steel","particle":"blockcrown:item/steel"},
            "display":display,"elements":boxes}

if __name__=="__main__":
    OUT.mkdir(exist_ok=True)
    models=[json.dumps(model(n),ensure_ascii=True,separators=(",",":")) for n in range(24)]
    assert len(set(models))==24
    for n,data in enumerate(models):
        (OUT/f"steel_{n}.json").write_text(data+"\n",encoding="utf8",newline="\n")
    print("24 assemblies",sum(len(model(n)["elements"]) for n in range(24)),"cuboids")
