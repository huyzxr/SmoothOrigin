"""Puts classes.dex and the LSPosed files into the APK that aapt2 made. Stored entries are aligned to 4 bytes."""
import os
import sys
import zipfile

source, dex, extra_root, target = sys.argv[1:5]


def entries():
    with zipfile.ZipFile(source) as z:
        for info in z.infolist():
            yield info.filename, z.read(info), info.filename == "resources.arsc"
    with open(dex, "rb") as f:
        yield "classes.dex", f.read(), False
    for folder, folders, names in os.walk(extra_root):
        folders.sort()
        for name in sorted(names):
            path = os.path.join(folder, name)
            with open(path, "rb") as f:
                yield os.path.relpath(path, extra_root).replace(os.sep, "/"), f.read(), False


with zipfile.ZipFile(target, "w") as out:
    for name, data, stored in entries():
        info = zipfile.ZipInfo(name, (2008, 1, 1, 0, 0, 0))
        info.external_attr = 0o644 << 16
        if stored:
            info.compress_type = zipfile.ZIP_STORED
            start = out.fp.tell() + 30 + len(name.encode())
            info.extra = b"\0" * (-start % 4)
        else:
            info.compress_type = zipfile.ZIP_DEFLATED
        out.writestr(info, data, compresslevel=9)
