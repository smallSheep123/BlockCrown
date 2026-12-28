"""Assemble a silent 20 fps excerpt from saved 1440x900 game ticks.

The source is a JSON list of chapters. Each chapter has name, note, and
a clips list. [scene, start, stop] selects [start, stop) from an unbroken
run. ["still", name, ticks] holds a screenshot. Requires ffmpeg, ffprobe.
Use --footwork --survey DIR instead of the edit list to compare AI reactions.
"""
import argparse
from pathlib import Path
import json
import hashlib
import os
import re
import shutil
import struct
import subprocess
import tempfile

FPS=20
CHAPTER_SCENES={
    "check": "duel", "brace": "duel", "volley": "duel", "horse": "duel",
    "battle": "field", "escort": "survey", "cover": "survey", "skirmish": "survey",
    "echoes": "survey", "ward": "survey", "captain": "survey"
}


def frames(args, clip):
    scene, first, last=clip
    if scene=="still":
        if args.survey is None or not isinstance(first,str) or not re.fullmatch("[a-z0-9-]+",first) or not 0<last<=20*FPS:
            raise ValueError(clip)
        return [(args.survey/f"v3-{first}.png",last)]
    if not 0<=first<last<=1000:
        raise ValueError(clip)
    group=CHAPTER_SCENES[scene]
    base=getattr(args,group)
    if not base:
        raise ValueError("Missing frame directory --"+group)
    pattern=("v3-" if group=="survey" else "")+"reel-"+scene
    return [(base/f"{pattern}-{i:03d}.png",1) for i in range(first,last)]


def make_captions(lines, start, stop):
    """Offsets are local to the cut, in captured frames. Keep cues inside it."""
    if not isinstance(lines,list):
        raise ValueError("Expected a list of [frame, subtitle] pairs")
    for i,(offset,words) in enumerate(lines):
        end=lines[i+1][0] if i+1<len(lines) else stop-start
        if (type(offset) is not int or type(end) is not int or not 0<=offset<end<=stop-start or
                not isinstance(words,str) or not words.strip() or any(x in words for x in ("\r","\n","<",">","\x00"))):
            raise ValueError("Check caption bounds and plain text")
        yield [start+offset,start+end,words]


def timed_text(rows,total,web=False):
    """Emit either an external SubRip file or a WebVTT track for the local viewer."""
    def stamp(frame):
        n=frame*1000//FPS
        h,n=divmod(n,3_600_000)
        m,n=divmod(n,60_000)
        s,ms=divmod(n,1000)
        sep="." if web else ","
        return f"{h:02}:{m:02}:{s:02}{sep}{ms:03}"
    output=["WEBVTT",""] if web else []
    previous=0
    for i,(a,b,line) in enumerate(rows,1):
        if type(a) is not int or type(b) is not int or not previous<=a<b<=total:
            raise ValueError("Overlapping or out-of-range captions")
        # Recheck imported captions when building a gallery from another directory.
        list(make_captions([[0,line]],a,b))
        output.extend((str(i),stamp(a)+" --> "+stamp(b),line.replace("&","&amp;") if web else line,""))
        previous=b
    return "\n".join(output)+"\n"


def encode(program, frameset, seek, path):
    cmd=[program,"-hide_banner","-loglevel","error","-f","image2pipe","-framerate",str(FPS),
         "-vcodec","png","-threads","2","-i","pipe:0","-an","-filter_threads","2",
         "-vf","scale=iw:ih:out_color_matrix=bt709:out_range=tv","-colorspace","bt709",
         "-color_primaries","bt709","-color_trc","bt709","-pix_fmt","yuv420p",
         "-c:v","libx264","-crf","16","-preset","fast","-threads","4","-g","40",
         "-force_key_frames",",".join(str(c["at"]) for c in seek),"-movflags","+faststart",
         "-metadata","title=方块与王冠 · 等他举起木剑",str(path)]
    with subprocess.Popen(cmd,stdin=subprocess.PIPE) as ff:
        try:
            for image,repeat in frameset:
                data=image.read_bytes()
                if not data.startswith(b"\x89PNG\r\n\x1a\n") or struct.unpack(">II",data[16:24])!=(1440,900):
                    raise ValueError("Expected a full resolution game frame at "+str(image))
                for _ in range(repeat):
                    ff.stdin.write(data)
        finally:
            ff.stdin.close()
        if ff.wait()!=0:
            raise RuntimeError("Video encoding failed")


def check(program,path,n,size=(1440,900)):
    info=json.loads(subprocess.check_output([program,"-v","error","-threads","2","-show_streams",
                "-count_frames","-of","json",str(path)]))
    stream,=info["streams"]
    if (stream["codec_name"]!="h264" or stream["pix_fmt"]!="yuv420p" or
        (stream["width"],stream["height"])!=size or
        stream["avg_frame_rate"]!=f"{FPS}/1" or int(stream["nb_read_frames"])!=n or
        abs(float(stream["duration"])-n/FPS)>.002):
        raise ValueError("Encoded media does not match the edit")


def side_by_side(program,probe,folder,target):
    """Render four synchronized lanes from the footwork scenario, in reading order."""
    checks={}
    names=("novice","step","wall","counter")
    ticks=24
    cmd=[program,"-hide_banner","-loglevel","error","-filter_complex_threads","2"]
    filters=[]
    for i,case in enumerate(names):
        frame=f"v3-feet-{case}-"
        for t in range(ticks):
            name=frame+f"{t:02d}.png"
            data=(folder/name).read_bytes()
            if not data.startswith(b"\x89PNG\r\n\x1a\n") or struct.unpack(">II",data[16:24])!=(1440,900):
                raise ValueError("Expected a full frame at "+name)
            checks[name]=hashlib.sha256(data).hexdigest()
        cmd.extend(["-framerate",str(FPS),"-start_number","0","-threads","1","-i",str(folder/(frame+"%02d.png"))])
        filters.append(f"[{i}:v]scale=960:600:flags=lanczos:out_color_matrix=bt709:out_range=tv,setsar=1,format=yuv420p[q{i}]")
    filters.extend(["[q0][q1]hstack=inputs=2[top]", "[q2][q3]hstack=inputs=2[bottom]",
                    "[top][bottom]vstack=inputs=2[grid]"])
    cmd.extend(["-filter_complex",";".join(filters),"-map","[grid]","-an","-frames:v",str(ticks),
                "-colorspace","bt709","-color_primaries","bt709","-color_trc","bt709",
                "-c:v","libx264","-pix_fmt","yuv420p","-crf","15","-preset","fast","-threads","4",
                "-g","4","-movflags","+faststart","-metadata","title=方块与王冠 · 同一路口的四次交锋"])
    target.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target) as tmp:
        path=Path(tmp)/"footwork.mp4"
        subprocess.run([*cmd,str(path)],check=True)
        check(probe,path,ticks,(1920,1200))
        info=dict(frames=ticks,fps=FPS,lanes=names,inputs=checks,sha256=hashlib.sha256(path.read_bytes()).hexdigest())
        meta=Path(tmp)/"footwork.json"
        meta.write_text(json.dumps(info,indent=2)+"\n",encoding="utf-8")
        os.replace(path,target/path.name)
        os.replace(meta,target/meta.name)
        print(f"{len(names)} lanes / {ticks} frames / {ticks/FPS:g} s / {info['sha256']}")


def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument("edit",type=Path,nargs="?")
    cli.add_argument("--footwork",action="store_true",help="Compare four 24-tick exchanges in one silent clip")
    cli.add_argument("--out",type=Path,required=True)
    for group in ("duel","field","survey"):
        cli.add_argument("--"+group,type=Path)
    args=cli.parse_args()
    ff,probe=shutil.which("ffmpeg"),shutil.which("ffprobe")
    if not ff or not probe:
        cli.error("Install ffmpeg with libx264 and ffprobe to use this utility.")
    if args.footwork:
        if args.edit or not args.survey or args.field or args.duel:
            cli.error("Use --footwork with --survey and --out only")
        side_by_side(ff,probe,args.survey,args.out)
        return
    if not args.edit:
        cli.error("Supply the chapter list, or choose --footwork")
    cuts=json.loads(args.edit.read_text(encoding="utf-8"))
    if not cuts:
        cli.error("No film chapters")
    shots=[]
    chapters=[]
    captions=[]
    count=0
    for cut in cuts:
        if not cut["clips"] or not cut["name"] or not cut["note"]:
            cli.error("Incomplete chapter")
        start=count
        chapters.append(dict(at=count/FPS,name=cut["name"],note=cut["note"]))
        for clip in cut["clips"]:
            for path,n in frames(args,clip):
                if not path.is_file():
                    raise FileNotFoundError(path)
                count+=n
                shots.append((path,n))
        captions.extend(make_captions(cut.get("captions",[]),start,count))
    if count>FPS*600:
        cli.error("Edit exceeds ten minutes")
    args.out.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=args.out) as tmp:
        video=Path(tmp)/"field.mp4"
        encode(ff,shots,chapters,video)
        check(probe,video,count)
        sha=hashlib.sha256(video.read_bytes()).hexdigest()
        info=dict(duration=count/FPS,frames=count,fps=FPS,sha256=sha,chapters=chapters)
        if captions:
            info["captions"]=captions
            (Path(tmp)/"field.srt").write_bytes(timed_text(captions,count).encode("utf-8"))
        meta=Path(tmp)/"chapters.json"
        meta.write_text(json.dumps(info,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
        print(f"{len(cuts)} chapters / {count} frames / {count/FPS:g} s / {video.stat().st_size:,} bytes / {sha}")
        os.replace(video,args.out/video.name)
        if captions:
            os.replace(Path(tmp)/"field.srt",args.out/"field.srt")
        os.replace(meta,args.out/meta.name)


if __name__=="__main__":
    main()
