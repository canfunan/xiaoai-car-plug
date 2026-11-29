package io.mo.xiaoaiplug.amap;

import org.json.JSONObject;

/**
 * 高德 POI 模型 —— 对应 Jovi SDK 里的 `com.autonavi.data.service.model.PoiModel`。
 *
 * 字段名是 JSON 协议里的 key，不是 Java 字段名，所以单独写一份解析。
 */
public final class PoiModel {

    public String poiId = "";
    public String poiName = "";
    public int poiType = -1;
    public double lon = -1000.0d;
    public double lat = -1000.0d;
    /** 入口坐标，导航时用这个更准（有些 POI 入口和中心点差很远）。 */
    public double entryLon = -1000.0d;
    public double entryLat = -1000.0d;

    public boolean hasCoord() {
        return lon > -180 && lon < 180 && lat > -90 && lat < 90;
    }

    /** 导航优先用入口坐标，没有就退回中心点。 */
    public double navLat() { return entryLat > -90 && entryLat < 90 ? entryLat : lat; }
    public double navLon() { return entryLon > -180 && entryLon < 180 ? entryLon : lon; }

    public static PoiModel from(JSONObject o) {
        if (o == null) return null;
        PoiModel p = new PoiModel();
        p.poiId = o.optString("poiId", "");
        p.poiName = o.optString("poiName", o.optString("name", ""));
        p.poiType = o.optInt("poiType", -1);
        p.lon = o.optDouble("lon", -1000.0d);
        p.lat = o.optDouble("lat", -1000.0d);
        p.entryLon = o.optDouble("entry_lon", -1000.0d);
        p.entryLat = o.optDouble("entry_lat", -1000.0d);
        return p.poiName.isEmpty() && !p.hasCoord() ? null : p;
    }

    public String display() {
        return poiName.isEmpty() ? "(未命名)" : poiName;
    }
}
