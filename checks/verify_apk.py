"""Offline contract check for a supplied TikTok MC APK and the corresponding built MTP.

Reads only the package manifest and public DEX declarations. Does not execute app code.
Usage: python checks/verify_apk.py path/to/mod.apk [another.apk ...]
"""
import csv
import json
from pathlib import Path
import re
import struct
import sys
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
PLUGIN = "Lcom/ss/android/ugc/aweme/ttp/plugin/"
MODEL = "Lcom/ss/android/ugc/aweme/im/common/model/"
ACCOUNT = "Lcom/ss/android/ugc/aweme/IAccountUserService;"
REQUEST = "Lcom/facebook/imagepipeline/request/ImageRequest;"
STRING = "Ljava/lang/String;"
OBJECT = "Ljava/lang/Object;"


def require(ok, message):
    if not ok:
        raise ValueError(message)


class Binary:
    def __init__(self, data):
        self.data = data

    def u32(self, pos):
        return struct.unpack_from("<I", self.data, pos)[0]

    def u16(self, pos):
        return struct.unpack_from("<H", self.data, pos)[0]

    def leb(self, pos):
        value = 0
        for shift in range(0, 35, 7):
            byte = self.data[pos]
            pos += 1
            value |= (byte & 127) << shift
            if byte < 128:
                return value, pos
        raise ValueError("Invalid ULEB128")

    def manifest(self):
        pos = 8
        pool = []
        while pos < len(self.data):
            kind, size = self.u16(pos), self.u32(pos + 4)
            require(size >= 8 and pos + size <= len(self.data), "Invalid XML chunk")
            if kind == 1:  # RES_STRING_POOL_TYPE
                offsets = pos + self.u16(pos + 2)
                start = pos + self.u32(pos + 20)
                for i in range(self.u32(pos + 8)):
                    p = start + self.u32(offsets + 4 * i)
                    if self.u32(pos + 16) & 256:
                        for _ in range(2):
                            p += 1 + (self.data[p] >> 7)
                        text = self.data[p:self.data.index(b"\0", p)].decode(errors="replace")
                    else:
                        length = self.u16(p)
                        if length & 32768:
                            length = ((length & 32767) << 16) + self.u16(p + 2)
                            p += 2
                        text = self.data[p+2:p+2+2*length].decode("utf-16le", errors="replace")
                    pool.append(text)
            if kind == 258 and pool[self.u32(pos + 20)] == "manifest":
                attrs = {}
                p = pos + 16 + self.u16(pos + 24)
                for _ in range(self.u16(pos + 28)):
                    if self.data[p + 15] == 3:
                        attrs[pool[self.u32(p + 4)]] = pool[self.u32(p + 16)]
                    p += self.u16(pos + 26)
                return attrs["package"], attrs["versionName"]
            pos += size
        raise ValueError("No manifest")


class Dex(Binary):
    def __init__(self, data):
        super().__init__(data)
        require(data.startswith(b"dex\n"), "Not a DEX")
        self.strings, self.types, self.protos, self.fields, self.methods, self.classes = (
            self.u32(i) for i in range(60, 105, 8)
        )

    def string(self, index):
        _, pos = self.leb(self.u32(self.strings + 4 * index))
        return self.data[pos:self.data.index(b"\0", pos)].decode(errors="replace")

    def descriptor(self, index):
        return self.string(self.u32(self.types + 4 * index))

    def declarations(self):
        for i in range(self.u32(96)):
            pos = self.classes + i * 32
            yield self.descriptor(self.u32(pos)), pos

    def member(self, index, method):
        p = (self.methods if method else self.fields) + 8 * index
        name = self.string(self.u32(p + 4))
        if not method:
            return name + ":" + self.descriptor(self.u16(p + 2))
        proto = self.protos + 12 * self.u16(p + 2)
        args = self.u32(proto + 8)
        params = "".join(self.descriptor(self.u16(args + 4 + 2*i))
                         for i in range(self.u32(args) if args else 0))
        return name + "(" + params + ")" + self.descriptor(self.u32(proto + 4))

    def public(self, pos):
        require(self.u32(pos + 4) & 1, "Non-public class")
        p = self.u32(pos + 24)
        if not p:
            return
        counts = []
        for _ in range(4):
            n, p = self.leb(p)
            counts.append(n)
        for group, count in enumerate(counts):
            index = 0
            for _ in range(count):
                delta, p = self.leb(p)
                index += delta
                flags, p = self.leb(p)
                if group >= 2:
                    _, p = self.leb(p)
                if flags & 1:
                    yield ("static " if flags & 8 else "") + self.member(index, group >= 2)


def contract(row):
    x = {name: "LX/" + code + ";" for name, code in row.items()}
    image = MODEL + "StickerImage;"
    context = PLUGIN + "PluginContext;"
    return {
        PLUGIN + "Plugin;": ["static API:I", "host()" + context, "attach(" + context + ")V",
                             "onStart(Landroid/content/Context;)V", "onStop()V"],
        context: ["prefs()Landroid/content/SharedPreferences;", "screen()Landroid/app/Activity;",
                  "addSettingsRow(" + STRING*2 + PLUGIN + "PluginContext$Tapped;)V"],
        PLUGIN + "PluginContext$Tapped;": ["tapped()V"],
        x["provider"]: ["static " + row["accessor"] + "()" + OBJECT],
        x["repository"]: ["getFavouriteStickersFlow()" + x["flow"]],
        x["flow"]: ["getValue()" + OBJECT],
        x["state"]: ["LIZ()" + OBJECT],
        x["account"]: ["static LJFF()" + ACCOUNT],
        ACCOUNT: ["getCurUserId()" + STRING],
        MODEL + "StickerItem;": ["stickerBase:" + MODEL + "StickerBase;", "currentImage()" + image,
                                 "currentThumbnail()" + image, "updateTime:Ljava/lang/Long;"],
        MODEL + "StickerBase;": ["id:Ljava/lang/Long;", "image:" + image, "thumbnail:" + image],
        image: ["urlList:Ljava/util/List;", "uri:" + STRING, "width:Ljava/lang/Integer;", "height:Ljava/lang/Integer;"],
        x["fresco"]: ["static LIZ()" + x["pipeline"]],
        x["pipeline"]: ["LJIIIIZZ:" + x["store"], "LJIIIZ:" + x["store"], "LJIIJJI:" + x["factory"]],
        REQUEST: ["static LIZ(Landroid/net/Uri;)" + REQUEST],
        x["factory"]: [row["encoded"] + "(" + REQUEST + OBJECT + ")"],
        x["key"]: [],
        x["store"]: ["LJFF(" + x["key"] + ")Z", "LJIIIIZZ(" + x["key"] + ")" + x["buffer"]],
        x["buffer"]: ["size()I", "read(I[BII)I", "close()V"],
    }


def check(path, profiles):
    with ZipFile(path) as apk:
        package, version = Binary(apk.read("AndroidManifest.xml")).manifest()
        require(package == "com.zhiliaoapp.musically" and version in profiles, "Unknown app or version")
        needed = contract(profiles[version])
        seen = set()
        for name in apk.namelist():
            if not re.fullmatch(r"classes\d*\.dex", name):
                continue
            dex = Dex(apk.read(name))
            for cls, pos in dex.declarations():
                if cls not in needed:
                    continue
                members = set(dex.public(pos))
                seen.add(cls)
                for item in needed[cls]:
                    ok = any(s.startswith(item) for s in members) if item.endswith(")") else item in members
                    require(ok, f"{version}: missing {cls} {item}")
                if cls == PLUGIN + "Plugin;":
                    offset = dex.u32(pos + 28)
                    require(dex.data[offset:offset+3] == bytes([1, 4, 3]), "Recheck Plugin.API")
        require(seen == needed.keys(), f"Missing classes: {needed.keys() - seen}")
    expected = json.loads((ROOT / "manifest.json").read_text(encoding="utf-8"))
    expected["tiktok"] = version
    with ZipFile(ROOT / "dist" / f"TT2TG-{version}.mtp") as mtp:
        require(sorted(mtp.namelist()) == ["classes.dex", "icon.png", "manifest.json"], "MTP contents")
        require(json.loads(mtp.read("manifest.json")) == expected, "MTP manifest")
        dex = Dex(mtp.read("classes.dex"))
        entries = dict(dex.declarations())
        require(all(c.startswith("Ldev/tt2tg/") for c in entries), "Non-plugin class in MTP")
        main = entries["Ldev/tt2tg/Main;"]
        require(dex.descriptor(dex.u32(main + 8)) == PLUGIN + "Plugin;", "Entry base")
        require("<init>()V" in dex.public(main), "Public entry constructor")
    print(f"OK: {version}, API 3, {len(seen)} public classes, MTP manifest and entry")


if __name__ == "__main__":
    with (ROOT / "targets.csv").open(encoding="utf-8") as source:
        profiles = {row["version"]: row for row in csv.DictReader(source)}
    require(len(sys.argv) > 1, "Supply the TikTok MC APK path")
    for path in sys.argv[1:]:
        check(path, profiles)
