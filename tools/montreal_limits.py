"""Build-time helper: download Montréal's official speed limits (Ville de Montréal, CC BY 4.0)
and pack them into a small binary file the app reads offline.

Format (little-endian): b"MTL1", uint32 count, then per segment:
  uint8 limit_kmh, uint16 n_points, n x (int32 lat*1e5, int32 lon*1e5)
"""
import io, json, struct, sys, urllib.request, zipfile

import pyproj
import shapefile

RESOURCE = "579f1179-c7db-4453-adbb-0729db8d4764"
APIS = [
    "https://donnees.montreal.ca/api/3/action/resource_show?id=",
    "https://www.donneesquebec.ca/recherche/api/3/action/resource_show?id=",
]
UA = {"User-Agent": "CarDash-build (GitHub Actions)"}


def fetch(url, timeout=120):
    return urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=timeout).read()


def resource_url():
    for api in APIS:
        try:
            u = json.loads(fetch(api + RESOURCE))["result"]["url"]
            if u:
                print("resource url:", u)
                return u
        except Exception as e:
            print("API failed:", api, e)
    raise SystemExit("could not find download URL")


def main(out_path):
    z = zipfile.ZipFile(io.BytesIO(fetch(resource_url(), timeout=600)))
    names = z.namelist()
    shp = next(n for n in names if n.lower().endswith(".shp"))
    base = shp[:-4]

    def part(ext):
        for n in names:
            if n.lower() == (base + ext).lower():
                return z.read(n)
        return None

    r = shapefile.Reader(shp=io.BytesIO(z.read(shp)), dbf=io.BytesIO(part(".dbf")), shx=io.BytesIO(part(".shx")))
    prj = part(".prj")
    src = pyproj.CRS.from_wkt(prj.decode("utf-8", "ignore")) if prj else pyproj.CRS.from_epsg(32188)
    tr = pyproj.Transformer.from_crs(src, 4326, always_xy=True)

    fields = [f[0].lower() for f in r.fields[1:]]
    vi = fields.index("vitesse")
    body = bytearray()
    count = 0
    for sr in r.iterShapeRecords():
        try:
            v = int(float(sr.record[vi]))
        except (TypeError, ValueError):
            continue
        if not 5 <= v <= 130:
            continue
        pts = sr.shape.points
        parts = list(sr.shape.parts) + [len(pts)]
        for a, b in zip(parts[:-1], parts[1:]):
            seg = pts[a:b]
            if len(seg) < 2:
                continue
            lons, lats = tr.transform([p[0] for p in seg], [p[1] for p in seg])
            body += struct.pack("<BH", v, len(seg))
            for la, lo in zip(lats, lons):
                body += struct.pack("<ii", round(la * 1e5), round(lo * 1e5))
            count += 1
    with open(out_path, "wb") as f:
        f.write(b"MTL1" + struct.pack("<I", count) + body)
    print(f"wrote {count} segments, {len(body) // 1024} KB")


if __name__ == "__main__":
    main(sys.argv[1])
