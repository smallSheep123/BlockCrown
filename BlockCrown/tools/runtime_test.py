"""Optional read-only SRG reference check with an installed Forge 47.4.10 client."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile
import local_build as local

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--libraries",type=Path,default=local.ROOT.parents[1]/".minecraft/libraries")
    parser.add_argument("--jar",type=Path,default=local.ROOT/"build/libs"/
                        (local.PROP["mod_id"]+"-"+local.PROP["mod_version"]+".jar"))
    options=parser.parse_args()
    local.libraries=options.libraries.resolve()
    jar=options.jar.resolve(strict=True)
    asm=local.artifact(local.ASM[0])
    cp=[asm,jar,local.artifact("net.minecraftforge:forge:"+local.FORGE,"-client.jar"),
        local.artifact("net.minecraft:client:"+local.MC,"-srg.jar"),
        local.artifact("net.minecraftforge:forge:"+local.FORGE,"-universal.jar")]
    cp.append(local.artifact("net.minecraftforge:mergetool:1.1.5","-api.jar"))
    cp.extend(local.artifact(name) for name in local.LIBS if name!=local.ASM[0])
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["javac","--release","17","-encoding","UTF-8","-proc:none","-cp",asm,
                        "-d",tmp,local.ROOT/"tools/CheckRuntime.java"],check=True)
        subprocess.run(["java","-Xmx512m","-cp",os.pathsep.join([tmp,*map(str,cp)]),
                        "CheckRuntime",jar],check=True)
if __name__=="__main__":
    main()
